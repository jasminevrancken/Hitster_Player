package app.hitsterdeezer;

/** The five Bingo challenges, each with its own neon colour. */
enum Challenge {
    SONG("Guess the song", "Name the title of the song", 0xFF39FF88),
    YEAR("Guess the release year", "The exact year it came out", 0xFFFF4FD8),
    ARTIST("Guess the artist(s)", "Who is singing or playing?", 0xFFFFE53B),
    DECADE("Guess the decade", "Example: the 1980s", 0xFFB85CFF),
    ERA("Guess the era", "Vinyl (until 1984) · Cassette & CD (1985–2004) · Streams (2005–2025)", 0xFF29B6FF);

    final String title, hint;
    final int color;

    Challenge(String title, String hint, int color) {
        this.title = title;
        this.hint = hint;
        this.color = color;
    }

    /** The part of the answer this challenge asks for. */
    String answer(CardDatabase.Card c) {
        int y = c.yearNumber();
        switch (this) {
            case SONG: return c.title;
            case YEAR: return c.year;
            case ARTIST: return c.artist;
            case DECADE: return y > 0 ? (y / 10 * 10) + "s" : "?";
            default:
                if (y <= 0) return "?";
                if (y <= 1984) return "Vinyl era";
                if (y <= 2004) return "Cassette & CD era";
                return "Streams era";
        }
    }
}
