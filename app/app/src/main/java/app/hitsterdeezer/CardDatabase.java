package app.hitsterdeezer;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** All card databases bundled in assets/ (files named hitster_<sku>.json). */
final class CardDatabase {

    static final class Card {
        String sku, number, artist, title, year, spotifyId, deezerId, tidalId;
        boolean bonus; // extra card outside the edition: never used for Common Thread themes

        int yearNumber() {
            try { return Integer.parseInt(year.trim()); } catch (Exception e) { return 0; }
        }
    }

    // e.g. http://www.hitstergame.com/nl/aaaa0063/00350
    private static final Pattern QR = Pattern.compile("/([a-z]{4}\\d{4})/(\\d{1,5})\\b", Pattern.CASE_INSENSITIVE);

    private final Map<String, Card> cards = new HashMap<>();
    String editionName = "";

    CardDatabase(Context ctx) throws Exception {
        for (String name : ctx.getAssets().list("")) {
            if (!name.startsWith("hitster_") || !name.endsWith(".json")) continue;
            JSONObject root = new JSONObject(read(ctx.getAssets().open(name)));
            String sku = root.getString("sku").toLowerCase();
            boolean bonus = root.optBoolean("bonus");
            String edition = root.optString("name").replaceFirst("(?i)^hitster\\s+", "");
            if (!bonus) editionName = editionName.isEmpty() ? edition : editionName + " + " + edition;
            JSONArray arr = root.getJSONArray("cards");
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                Card c = new Card();
                c.sku = sku;
                c.bonus = bonus;
                c.number = o.getString("card");
                c.artist = o.optString("artist");
                c.title = o.optString("title").replaceFirst("\\s+-\\s+.*$", "");
                c.year = o.optString("year");
                c.spotifyId = o.optString("spotify_id");
                c.deezerId = o.optString("deezer_id");
                c.tidalId = o.optString("tidal_id");
                cards.put(key(sku, c.number), c);
            }
        }
    }

    int size() {
        int n = 0;
        for (Card c : cards.values()) if (!c.bonus) n++;
        return n;
    }

    java.util.Collection<Card> all() { return cards.values(); }

    Card byKey(String key) { return cards.get(key); }

    static String key(Card c) { return key(c.sku, c.number); }

    /** Returns the card for a scanned QR text, or null when it is not in the database. */
    Card find(String qrText) {
        if (qrText == null) return null;
        Matcher m = QR.matcher(qrText.trim());
        if (!m.find()) return null;
        return cards.get(key(m.group(1).toLowerCase(), m.group(2)));
    }

    private static String key(String sku, String number) {
        return sku + "/" + String.format("%05d", Integer.parseInt(number));
    }

    private static String read(InputStream in) throws Exception {
        try (InputStream is = in) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[16384];
            int n;
            while ((n = is.read(buf)) > 0) out.write(buf, 0, n);
            return out.toString("UTF-8");
        }
    }
}
