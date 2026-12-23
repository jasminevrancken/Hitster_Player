package app.hitsterdeezer;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Common Thread: themes made automatically from the card database.
 * A round is 5 songs where any 3 of them share only the chosen theme, and
 * (for title and artist themes) the 5 songs are not all from the same decade.
 */
final class ThemeEngine {

    enum Family {
        YEAR("Release year"), WORD("A word in the title"), SHAPE("The title"), ARTIST("Artist name");
        final String hint;
        Family(String hint) { this.hint = hint; }
    }

    static final class Theme {
        final Family family;
        final String label;      // shown on the reveal screen
        final Pattern highlight; // part of the title or artist to light up, or null
        final List<CardDatabase.Card> cards = new ArrayList<>();
        Theme(Family family, String label, Pattern highlight) {
            this.family = family; this.label = label; this.highlight = highlight;
        }
    }

    static final class Round {
        final Theme theme;
        final List<CardDatabase.Card> songs;
        Round(Theme theme, List<CardDatabase.Card> songs) { this.theme = theme; this.songs = songs; }
    }

    private static final int MIN_SONGS = 5;
    private static final String NUMBER = "\\b(\\d+|one|two|three|four|five|six|seven|eight|nine|ten|eleven|twelve|hundred|thousand|million)\\b";
    private static final String COLOUR = "\\b(red|blue|black|white|green|yellow|pink|purple|gold|golden|silver|orange|grey|gray)\\b";

    private final List<Theme> themes = new ArrayList<>();
    private final Map<CardDatabase.Card, Set<Theme>> themesOf = new java.util.HashMap<>();

    final Platform platform;

    /** Themes from the songs that the chosen music app can play. */
    ThemeEngine(CardDatabase db, Platform platform) {
        this.platform = platform;
        List<CardDatabase.Card> all = new ArrayList<>();
        for (CardDatabase.Card c : db.all()) if (!c.bonus && platform.links(c).length > 0) all.add(c);

        // 1. same release year
        Map<Integer, Theme> years = new java.util.TreeMap<>();
        for (CardDatabase.Card c : all) {
            int y = c.yearNumber();
            if (y <= 0) continue;
            Theme t = years.get(y);
            if (t == null) years.put(y, t = new Theme(Family.YEAR, "All released in " + y, null));
            t.cards.add(c);
        }
        for (Theme t : years.values()) keep(t);

        // 2. same word (or word family) in the title
        Map<String, String> words = new LinkedHashMap<>();
        words.put("\u201CLove\u201D in the title", "\\blov(e|er|ers|es|ing|ely)?\\b");
        words.put("\u201CNight\u201D or \u201CTonight\u201D in the title", "night");
        words.put("\u201CDance\u201D or \u201CDancing\u201D in the title", "\\bdanc");
        words.put("\u201CSay\u201D in the title", "\\bsay\\b");
        words.put("\u201CAgain\u201D in the title", "\\bagain\\b");
        words.put("\u201CLife\u201D in the title", "\\blife\\b");
        words.put("Sun, moon, stars or sky in the title", "\\b(sun|moon|stars?|sky)\\b");
        words.put("\u201CBoy\u201D or \u201CGirl\u201D in the title", "\\b(boy|girl)s?\\b");
        words.put("Song, music, radio, rock or disco in the title", "\\b(song|music|radio|rock|disco)\\b");
        for (Map.Entry<String, String> e : words.entrySet()) {
            Pattern p = Pattern.compile(e.getValue(), Pattern.CASE_INSENSITIVE);
            Theme t = new Theme(Family.WORD, e.getKey(), p);
            for (CardDatabase.Card c : all) if (p.matcher(c.title).find()) t.cards.add(c);
            keep(t);
        }

        // 3. shape of the title
        Theme one = new Theme(Family.SHAPE, "A one-word title", null);
        for (CardDatabase.Card c : all) if (cleanTitle(c).split("\\s+").length == 1) one.cards.add(c);
        keep(one);
        Pattern num = Pattern.compile(NUMBER, Pattern.CASE_INSENSITIVE);
        Theme number = new Theme(Family.SHAPE, "A number in the title", num);
        for (CardDatabase.Card c : all) if (num.matcher(cleanTitle(c)).find()) number.cards.add(c);
        keep(number);
        Pattern col = Pattern.compile(COLOUR, Pattern.CASE_INSENSITIVE);
        Theme colour = new Theme(Family.SHAPE, "A colour in the title", col);
        for (CardDatabase.Card c : all) if (col.matcher(cleanTitle(c)).find()) colour.cards.add(c);
        keep(colour);

        // 4. a shared name in the artist
        for (String n : new String[]{"John", "Paul", "James", "Jackson", "Michael", "George", "David", "Justin", "Taylor"}) {
            Pattern p = Pattern.compile("\\b" + n + "\\b", Pattern.CASE_INSENSITIVE);
            Theme t = new Theme(Family.ARTIST, "\u201C" + n + "\u201D in the artist name", p);
            for (CardDatabase.Card c : all) if (p.matcher(c.artist).find()) t.cards.add(c);
            keep(t);
        }

        for (Theme t : themes)
            for (CardDatabase.Card c : t.cards) {
                Set<Theme> s = themesOf.get(c);
                if (s == null) themesOf.put(c, s = new HashSet<>());
                s.add(t);
            }
    }

    /** Titles in the database are already stripped of " - Remastered" etc.; drop "(…)" parts too. */
    static String cleanTitle(CardDatabase.Card c) {
        return c.title.replaceAll("\\s*[\\(\\[].*?[\\)\\]]", "").trim();
    }

    private void keep(Theme t) {
        if (t.cards.size() >= MIN_SONGS) themes.add(t);
    }

    int size() { return themes.size(); }

    /**
     * Picks a family at random, then a theme not used yet, then 5 songs that pass the rules.
     * Songs in {@code usedSongs} are avoided when possible. Returns null if nothing fits.
     */
    Round next(Random random, Set<Theme> usedThemes, Set<CardDatabase.Card> usedSongs) {
        List<Family> families = new ArrayList<>(java.util.Arrays.asList(Family.values()));
        Collections.shuffle(families, random);
        for (Family f : families) {
            List<Theme> pool = new ArrayList<>();
            for (Theme t : themes) if (t.family == f && !usedThemes.contains(t)) pool.add(t);
            Collections.shuffle(pool, random);
            for (Theme t : pool) {
                List<CardDatabase.Card> songs = draw(t, random, usedSongs);
                if (songs == null) songs = draw(t, random, Collections.emptySet());
                if (songs != null) return new Round(t, songs);
            }
        }
        return null;
    }

    private List<CardDatabase.Card> draw(Theme t, Random random, Set<CardDatabase.Card> avoid) {
        List<CardDatabase.Card> pool = new ArrayList<>();
        for (CardDatabase.Card c : t.cards) if (!avoid.contains(c)) pool.add(c);
        if (pool.size() < 5) return null;
        for (int attempt = 0; attempt < 400; attempt++) {
            Collections.shuffle(pool, random);
            List<CardDatabase.Card> five = new ArrayList<>(pool.subList(0, 5));
            if (valid(t, five)) return five;
        }
        return null;
    }

    private boolean valid(Theme t, List<CardDatabase.Card> five) {
        if (t.family != Family.YEAR) {
            Set<Integer> decades = new HashSet<>();
            for (CardDatabase.Card c : five) decades.add(c.yearNumber() / 10);
            if (decades.size() == 1) return false;
        }
        for (int a = 0; a < 5; a++)
            for (int b = a + 1; b < 5; b++)
                for (int c = b + 1; c < 5; c++) {
                    Set<Theme> shared = new HashSet<>(themesOf.get(five.get(a)));
                    shared.retainAll(themesOf.get(five.get(b)));
                    shared.retainAll(themesOf.get(five.get(c)));
                    if (shared.size() != 1) return false;
                }
        return true;
    }
}
