#!/usr/bin/env python3
"""
Build a local Hitster card database for one edition (default: aaaa0063,
Dutch "Battle of the Generations") and link every card to its Deezer track.

How it works
  1. Downloads Jumbo's official gameset file, which lists each card number
     with the Spotify track ID of its song.
  2. Reads artist, title, year and length of each song from Spotify's public
     embed page (no account needed).
  3. Searches the free Deezer API for the same song and picks the best match
     by artist, title and song length. Each match gets a confidence score;
     anything below 0.8 is flagged for a manual check.
  4. Looks up each song's ISRC (the worldwide recording code) on Deezer and,
     if you have TIDAL developer keys, finds the same recording on TIDAL.
  5. Writes hitster_<sku>.csv and hitster_<sku>.json next to this script,
     with links for Spotify, Deezer and TIDAL.

TIDAL links (optional): create a free app at https://developer.tidal.com,
then run with its keys in the environment, for example
    TIDAL_CLIENT_ID=xxx TIDAL_CLIENT_SECRET=yyy python3 build_hitster_db.py
Without them the TIDAL columns stay empty and everything else still works.

(Earlier versions used the song.link / Odesli API, but its free public API
was shut down in 2026.)

Only needs Python 3.8+ (no extra packages). Run:
    python3 build_hitster_db.py            # edition aaaa0063
    python3 build_hitster_db.py aaaa0001   # any other edition
About 420 cards take roughly 5 minutes. Lookups are cached in
lookup_cache.json, so you can stop and restart it at any time.
Hand corrections can go in overrides.json: {"00123": 123456789, ...}
(card number -> Deezer track id); they win over the automatic match.
"""
import csv, difflib, json, os, re, sys, time, unicodedata
import urllib.parse, urllib.request, urllib.error

SKU = sys.argv[1] if len(sys.argv) > 1 else "aaaa0063"
LANG_PATH = "nl"
COUNTRY = "BE"  # catalogue country for TIDAL
GAMESET_URL = "https://hitster.jumboplay.com/hitster-assets/gameset_database.json"
SPOTIFY_EMBED = "https://open.spotify.com/embed/track/{}"
DEEZER_SEARCH = "https://api.deezer.com/search?"
DEEZER_TRACK = "https://api.deezer.com/track/{}"
HERE = os.path.dirname(os.path.abspath(__file__))
CACHE_FILE = os.path.join(HERE, "lookup_cache.json")
OVERRIDES_FILE = os.path.join(HERE, "overrides.json")
UA = {"User-Agent": "Mozilla/5.0 (hitster-db-builder/2.0)"}
BAD_WORDS = ("karaoke", "instrumental", "tribute", "cover", "made famous",
             "in the style of", "originally performed", "8-bit", "lullaby",
             "slowed", "reverb", "sped up", "nightcore")

VERSION_RE = r"remix|re-edit|rework|\bmix\b|\blive\b|acoustic|unplugged|extended|12\"|12 inch|long version|club|dub|remake|re-recorded|rerecorded|vs\.|bootleg|piano|orchestral|version"


def fetch(url, tries=5):
    for attempt in range(tries):
        try:
            req = urllib.request.Request(url, headers=UA)
            with urllib.request.urlopen(req, timeout=60) as r:
                return r.read().decode("utf-8")
        except urllib.error.HTTPError as e:
            if e.code in (429, 500, 502, 503) and attempt < tries - 1:
                time.sleep(5 * (attempt + 1)); continue
            raise
        except urllib.error.URLError:
            if attempt < tries - 1:
                time.sleep(5 * (attempt + 1)); continue
            raise


def get_json(url):
    for attempt in range(5):
        d = json.loads(fetch(url))
        if isinstance(d, dict) and d.get("error", {}).get("code") == 4:  # Deezer quota
            time.sleep(5 * (attempt + 1)); continue
        return d
    return d


def load_cards():
    print("Downloading Jumbo gameset database ...")
    db = get_json(GAMESET_URL)
    for gs in db.get("gamesets", []):
        if gs.get("sku") == SKU:
            data = gs.get("gameset_data", {})
            print(f"Found {SKU}: {data.get('gameset_name')}, {len(data.get('cards', []))} cards")
            return data
    skus = ", ".join(sorted(g.get("sku", "?") for g in db.get("gamesets", [])))
    sys.exit(f"Edition {SKU} not found. Available: {skus}")


def spotify_meta(sid):
    html = fetch(SPOTIFY_EMBED.format(sid))
    m = re.search(r'<script id="__NEXT_DATA__" type="application/json">(.*?)</script>', html, re.S)
    e = json.loads(m.group(1))["props"]["pageProps"]["state"]["data"]["entity"]
    return {
        "title": e.get("name") or e.get("title", ""),
        "artists": [a["name"] for a in e.get("artists", [])],
        "year": (e.get("releaseDate") or {}).get("isoString", "")[:4],
        "duration": round((e.get("duration") or 0) / 1000),
    }


def norm(s):
    s = unicodedata.normalize("NFKD", s).encode("ascii", "ignore").decode().lower()
    s = re.sub(r"\(.*?\)|\[.*?\]", " ", s)
    s = re.split(r" - (?:remaster|\d{4} remaster|live|single|radio|mono|stereo|edit|from|original)", s)[0]
    s = s.replace("&", " and ")
    s = re.sub(r"\b(feat|ft|featuring)\b.*", " ", s)
    return re.sub(r"[^a-z0-9]+", " ", s).strip()


def sim(a, b):
    a, b = norm(a), norm(b)
    if not a or not b:
        return 0.0
    if a == b:
        return 1.0
    r = difflib.SequenceMatcher(None, a, b).ratio()
    if a in b or b in a:
        r = max(r, 0.85)
    return r


def score(meta, t):
    ts = sim(meta["title"], t.get("title", ""))
    dz_artist = t.get("artist", {}).get("name", "")
    as_ = max([sim(a, dz_artist) for a in meta["artists"]] + [0.0])
    if as_ < 0.6:  # Deezer sometimes joins artists: "A & B"
        as_ = max(as_, sim(" ".join(meta["artists"]), dz_artist))
    dd = abs((t.get("duration") or 0) - meta["duration"]) if meta["duration"] else 0
    ds = 1.0 if dd <= 3 else 0.9 if dd <= 10 else 0.7 if dd <= 30 else 0.4
    s = 0.45 * ts + 0.4 * as_ + 0.15 * ds
    blob = (t.get("title", "") + " " + t.get("album", {}).get("title", "")).lower()
    if any(w in blob for w in BAD_WORDS) and not any(w in meta["title"].lower() for w in BAD_WORDS):
        s -= 0.3
    extra = set(re.findall(VERSION_RE, t.get("title", "").lower())) - set(re.findall(VERSION_RE, meta["title"].lower()))
    if extra:  # remix / live / 12" mix etc. that the original card does not have
        s -= 0.15
    if t.get("readable") is False:
        s -= 0.1
    return round(s, 3)


def deezer_match(meta):
    artist = meta["artists"][0] if meta["artists"] else ""
    title = re.sub(r"\s+-\s+.*$", "", meta["title"])  # drop " - Remastered 2011" etc.
    title_short = re.sub(r"\(.*?\)|\[.*?\]", "", title).strip() or title
    queries = [f'artist:"{artist}" track:"{title_short}"',
               f"{artist} {title_short}",
               title_short]
    best, best_s = None, -1
    for q in queries:
        res = get_json(DEEZER_SEARCH + urllib.parse.urlencode({"q": q, "limit": 25}))
        for t in res.get("data", []):
            s = score(meta, t)
            if s > best_s:
                best, best_s = t, s
        if best_s >= 0.97:
            break
    if best_s < 0.9 and artist:
        # Deezer's search misses some tracks; fall back to the artist's own catalogue
        res = get_json(DEEZER_SEARCH.replace("/search?", "/search/artist?") + urllib.parse.urlencode({"q": artist, "limit": 5}))
        for a in [a for a in res.get("data", []) if sim(a.get("name", ""), artist) >= 0.9][:2]:
            pools = [get_json(f"https://api.deezer.com/artist/{a['id']}/top?limit=100").get("data", [])]
            albums = get_json(f"https://api.deezer.com/artist/{a['id']}/albums?limit=100").get("data", [])
            for al in albums[:60]:
                if best_s >= 0.97:
                    break
                tracks = get_json(f"https://api.deezer.com/album/{al['id']}/tracks?limit=100").get("data", [])
                for t in tracks:
                    t.setdefault("album", {"title": al.get("title", "")})
                pools.append(tracks)
                for t in tracks:
                    sc = score(meta, t)
                    if sc > best_s:
                        best, best_s = t, sc
            for t in pools[0]:
                sc = score(meta, t)
                if sc > best_s:
                    best, best_s = t, sc
    return best, best_s


def load_isrcs(rows, cache):
    """Adds the ISRC of every matched Deezer track (cached in lookup_cache.json under 'isrc')."""
    isrc = cache.setdefault("_isrc", {})
    for r in rows:
        did = r["deezer_id"]
        if did and did not in isrc:
            try:
                isrc[did] = get_json(DEEZER_TRACK.format(did)).get("isrc", "")
            except Exception as e:
                print(f"  ISRC lookup failed for {r['card']}: {e}")
                continue
            time.sleep(0.12)
        r["isrc"] = isrc.get(did, "")
    with open(CACHE_FILE, "w", encoding="utf-8") as f:
        json.dump(cache, f, ensure_ascii=False, indent=1)


MB_UA = {"User-Agent": "hitster-db-builder/2.0 (personal project)", "Accept": "application/json"}
MB_SKIP = re.compile(r"\b(live|remix|mix|edit|version|acoustic|instrumental|karaoke|demo|re-?recorded|remaster(ed)?|mono|stereo|session|cover)\b", re.I)


def mb_get(path, params):
    url = "https://musicbrainz.org/ws/2/" + path + "?" + urllib.parse.urlencode({**params, "fmt": "json"})
    for attempt in range(8):
        time.sleep(1.1)  # MusicBrainz allows about one request per second
        try:
            with urllib.request.urlopen(urllib.request.Request(url, headers=MB_UA), timeout=60) as r:
                return json.load(r)
        except urllib.error.HTTPError as e:
            if e.code in (503, 429):
                time.sleep(1.0 + attempt); continue
            if e.code == 404:
                return {}
            raise
    return {}


def mb_year(r):
    """Earliest year MusicBrainz knows for this song: its ISRC's recordings, plus
    recordings by the same artist with the same title (not live, remix, ...)."""
    years = []
    title = re.sub(r"\s+-\s+.*$", "", r["title"])
    title = re.sub(r"\(.*?\)|\[.*?\]", "", title).strip() or title
    artist = r["artist"].split(",")[0].strip()
    clean = lambda x: re.sub(r'[\\"+\-!(){}\[\]^~*?:/]', " ", x)
    q = 'recording:"%s" AND artist:"%s"' % (clean(title), clean(artist))
    isrc = r.get("isrc", "").upper()
    if isrc:
        q = "isrc:%s OR (%s)" % (isrc, q)
    for rec in mb_get("recording", {"query": q, "limit": 60}).get("recordings", []):
        y = (rec.get("first-release-date") or "")[:4]
        if not y.isdigit():
            continue
        if isrc and isrc in [x.upper() for x in rec.get("isrcs", [])]:
            years.append(int(y))  # the very recording on the card
            continue
        credit = " ".join(a.get("name", "") + a.get("joinphrase", "") for a in rec.get("artist-credit", []))
        if norm(rec.get("title", "")) != norm(title) or sim(credit, artist) < 0.85:
            continue
        if MB_SKIP.search(rec.get("title", "") + " " + rec.get("disambiguation", "")):
            continue
        years.append(int(y))
    years = [y for y in years if 1900 < y <= 2030]
    return min(years) if years else 0


def deezer_year(r, albums):
    """Earliest release year of the same song (same artist and title, not live/remix/...) on Deezer."""
    title = re.sub(r"\s+-\s+.*$", "", r["title"])
    title = re.sub(r"\(.*?\)|\[.*?\]", "", title).strip() or title
    artist = r["artist"].split(",")[0].strip()
    years = []
    for q in (f'artist:"{artist}" track:"{title}"', f"{artist} {title}"):
        res = get_json(DEEZER_SEARCH + urllib.parse.urlencode({"q": q, "limit": 50}))
        for t in res.get("data", []):
            if norm(t.get("title", "")) != norm(title) or sim(t.get("artist", {}).get("name", ""), artist) < 0.85:
                continue
            if MB_SKIP.search(t.get("title", "") + " " + t.get("title_version", "")):
                continue
            aid = str(t.get("album", {}).get("id", ""))
            if aid and aid not in albums:
                albums[aid] = (get_json(f"https://api.deezer.com/album/{aid}").get("release_date") or "")[:4]
                time.sleep(0.12)
            y = albums.get(aid, "")
            if y.isdigit() and 1900 < int(y) <= 2030:
                years.append(int(y))
        if years:
            break
    return min(years) if years else 0


def load_years(rows, cache):
    """Original release year: the earliest of Spotify's, Deezer's (same song on any album)
    and MusicBrainz's year (cached under '_dzy' and '_mb'; MusicBrainz only where it already ran,
    because it is very slow from shared servers: run with MB_YEARS=1 to look up all)."""
    mb = cache.setdefault("_mb", {})
    dzy = cache.setdefault("_dzy", {})
    albums = cache.setdefault("_albums", {})
    for i, r in enumerate(rows, 1):
        key = r["spotify_id"]
        if key not in dzy:
            try:
                dzy[key] = deezer_year(r, albums)
            except Exception as e:
                print(f"  Deezer year lookup failed for {r['card']}: {e}")
            if i % 50 == 0:
                print(f"  Deezer years: {i}/{len(rows)}")
        if key not in mb and os.environ.get("MB_YEARS"):
            try:
                mb[key] = mb_year(r)
            except Exception as e:
                print(f"  MusicBrainz lookup failed for {r['card']}: {e}")
                continue
            if i % 20 == 0:
                print(f"  years: {i}/{len(rows)}")
                with open(CACHE_FILE, "w", encoding="utf-8") as f:
                    json.dump(cache, f, ensure_ascii=False, indent=1)
        r["spotify_year"] = r["year"]
        sy = int(r["year"]) if str(r["year"]).isdigit() else 0
        r["musicbrainz_year"] = str(mb.get(key) or "")
        r["deezer_year"] = str(dzy.get(key) or "")
        y = min([v for v in (sy, mb.get(key, 0), dzy.get(key, 0)) if v] or [0])
        r["year"] = str(y) if y else r["year"]
    with open(CACHE_FILE, "w", encoding="utf-8") as f:
        json.dump(cache, f, ensure_ascii=False, indent=1)


def tidal_token():
    cid, secret = os.environ.get("TIDAL_CLIENT_ID"), os.environ.get("TIDAL_CLIENT_SECRET")
    if not cid or not secret:
        return None
    import base64
    req = urllib.request.Request(
        "https://auth.tidal.com/v1/oauth2/token", data=b"grant_type=client_credentials",
        headers={"Authorization": "Basic " + base64.b64encode(f"{cid}:{secret}".encode()).decode(),
                 "Content-Type": "application/x-www-form-urlencoded"})
    with urllib.request.urlopen(req, timeout=60) as r:
        return json.load(r)["access_token"]


def load_tidal(rows, cache):
    """Finds the TIDAL track for each ISRC (cached under '_tidal'; overrides.json can hold "t00123": id)."""
    tidal = cache.setdefault("_tidal", {})
    todo = sorted({r["isrc"] for r in rows if r.get("isrc") and r["isrc"] not in tidal})
    token = tidal_token() if todo else None
    if todo and not token:
        print("No TIDAL keys set: TIDAL links left as they were (see the top of this script).")
    for i in range(0, len(todo) if token else 0, 20):
        batch = todo[i:i + 20]
        q = urllib.parse.urlencode([("countryCode", COUNTRY)] + [("filter[isrc]", x) for x in batch])
        req = urllib.request.Request("https://openapi.tidal.com/v2/tracks?" + q,
                                     headers={"Authorization": "Bearer " + token,
                                              "Accept": "application/vnd.api+json"})
        try:
            with urllib.request.urlopen(req, timeout=60) as r:
                res = json.load(r)
        except urllib.error.HTTPError as e:
            print(f"  TIDAL lookup failed ({e.code}): {e.read()[:300]!r}")
            if e.code == 429:
                time.sleep(10)
            continue
        for t in res.get("data", []):
            code = (t.get("attributes") or {}).get("isrc", "").upper()
            if code and code not in tidal:
                tidal[code] = str(t.get("id", ""))
        for x in batch:
            tidal.setdefault(x, "")  # not on TIDAL
        time.sleep(0.6)
    with open(CACHE_FILE, "w", encoding="utf-8") as f:
        json.dump(cache, f, ensure_ascii=False, indent=1)
    for r in rows:
        r["tidal_id"] = tidal.get(r.get("isrc", "").upper(), "") if r.get("isrc") else ""


def main():
    data = load_cards()
    cache = json.load(open(CACHE_FILE, encoding="utf-8")) if os.path.exists(CACHE_FILE) else {}
    overrides = json.load(open(OVERRIDES_FILE, encoding="utf-8")) if os.path.exists(OVERRIDES_FILE) else {}
    rows = []
    cards = sorted(data["cards"], key=lambda c: int(str(c.get("CardNumber", 0))))
    for i, card in enumerate(cards, 1):
        num = f"{int(str(card['CardNumber'])):05d}"
        sid = str(card.get("Spotify", "")).split(":")[-1].split("/")[-1]
        info = cache.get(sid)
        if info is None and sid:
            try:
                meta = spotify_meta(sid)
                t, s = deezer_match(meta)
                info = {"artist": ", ".join(meta["artists"]), "title": meta["title"],
                        "year": meta["year"], "duration": meta["duration"],
                        "deezer_id": str(t["id"]) if t else "",
                        "deezer_artist": t["artist"]["name"] if t else "",
                        "deezer_title": t["title"] if t else "",
                        "deezer_duration": t.get("duration") if t else "",
                        "confidence": s if t else 0}
                cache[sid] = info
                with open(CACHE_FILE, "w", encoding="utf-8") as f:
                    json.dump(cache, f, ensure_ascii=False, indent=1)
                time.sleep(0.3)
            except Exception as e:  # leave it empty; a re-run retries
                print(f"  lookup failed for {num}: {e}")
                info = None
        info = dict(info or {})
        if num in overrides:
            dz = get_json(DEEZER_TRACK.format(overrides[num]))
            info.update(deezer_id=str(dz.get("id", overrides[num])), deezer_artist=dz.get("artist", {}).get("name", ""),
                        deezer_title=dz.get("title", ""), deezer_duration=dz.get("duration", ""), confidence=1.0)
        did = info.get("deezer_id", "")
        conf = info.get("confidence", 0)
        if conf < 0.75:  # too unsure: better no link than the wrong song
            did = ""
        note = ""
        if not did:
            note = "no Deezer match"
        elif conf < 0.8:
            note = "low confidence"
        elif num in overrides:
            note = ""  # checked by hand
        elif info.get("duration") and info.get("deezer_duration") and \
                abs(int(info["deezer_duration"]) - int(info["duration"])) > 30:
            note = f"length differs ({info['duration']}s vs {info['deezer_duration']}s on Deezer)"
        rows.append({
            "card": num,
            "qr_url": f"http://www.hitstergame.com/{LANG_PATH}/{SKU}/{num}",
            "artist": info.get("artist", ""),
            "title": info.get("title", ""),
            "year": info.get("year", ""),
            "spotify_id": sid,
            "deezer_id": did,
            "deezer_artist": info.get("deezer_artist", "") if did else "",
            "deezer_title": info.get("deezer_title", "") if did else "",
            "confidence": conf,
            "check": note,
            "deezer_url": f"https://www.deezer.com/track/{did}" if did else "",
            "deezer_app_link": f"deezer://www.deezer.com/track/{did}" if did else "",
        })
        r = rows[-1]
        print(f"[{i}/{len(cards)}] {num} {r['artist']} - {r['title']} ({r['year']}) -> "
              f"{r['deezer_artist']} - {r['deezer_title']} [{conf}] {r['check']}")
    load_isrcs(rows, cache)
    load_years(rows, cache)
    for r in rows:  # hand-checked years win: overrides.json can hold "y00123": 1975
        if overrides.get("y" + r["card"]):
            r["year"] = str(overrides["y" + r["card"]])
        if overrides.get("c" + r["card"]):  # a note to check this card by hand
            r["check"] = overrides["c" + r["card"]]
    load_tidal(rows, cache)
    for r in rows:
        tov = overrides.get("t" + r["card"])
        if tov:
            r["tidal_id"] = str(tov)
        sid, tid = r["spotify_id"], r["tidal_id"]
        r["spotify_url"] = f"https://open.spotify.com/track/{sid}" if sid else ""
        r["spotify_app_link"] = f"spotify:track:{sid}" if sid else ""
        r["tidal_url"] = f"https://tidal.com/browse/track/{tid}" if tid else ""
        r["tidal_app_link"] = f"tidal://track/{tid}" if tid else ""
    base = os.path.join(HERE, f"hitster_{SKU}")
    with open(base + ".csv", "w", newline="", encoding="utf-8") as f:
        w = csv.DictWriter(f, fieldnames=list(rows[0].keys()))
        w.writeheader(); w.writerows(rows)
    with open(base + ".json", "w", encoding="utf-8") as f:
        json.dump({"sku": SKU, "name": data.get("gameset_name"), "cards": rows}, f, ensure_ascii=False, indent=1)
    flagged = [r["card"] for r in rows if r["check"]]
    print(f"\nDone: {len(rows)} cards written to {base}.csv/.json")
    if flagged:
        print(f"{len(flagged)} cards to check by hand:")
        for r in rows:
            if r["check"]:
                print(f"  {r['card']} {r['artist']} - {r['title']}: {r['check']}")


if __name__ == "__main__":
    main()
