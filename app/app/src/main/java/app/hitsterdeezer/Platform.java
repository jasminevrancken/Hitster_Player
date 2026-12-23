package app.hitsterdeezer;

import android.graphics.drawable.GradientDrawable;

/** The music apps the app can hand a song to. */
enum Platform {
    SPOTIFY("Spotify", 0xFF1DB954, "com.spotify.music", true),
    DEEZER("Deezer", 0xFFA238FF, "deezer.android.app", true),
    TIDAL("TIDAL", 0xFF000000, "com.aspiro.tidal", true);

    final String label;
    final int color;
    final String packageName;
    final boolean available;

    Platform(String label, int color, String packageName, boolean available) {
        this.label = label;
        this.color = color;
        this.packageName = packageName;
        this.available = available;
    }

    /** Links to try, in order, for a card. Empty when this card has no link for the platform. */
    String[] links(CardDatabase.Card c) {
        switch (this) {
            case SPOTIFY:
                if (c.spotifyId.isEmpty()) return new String[0];
                return new String[]{"spotify:track:" + c.spotifyId, "https://open.spotify.com/track/" + c.spotifyId};
            case DEEZER:
                if (c.deezerId.isEmpty()) return new String[0];
                return new String[]{"deezer://www.deezer.com/track/" + c.deezerId, "https://www.deezer.com/track/" + c.deezerId};
            default:
                if (c.tidalId.isEmpty()) return new String[0];
                // "?play=true" makes TIDAL start the song; without it TIDAL only opens the album page
                return new String[]{"tidal://track/" + c.tidalId + "?play=true",
                        "https://tidal.com/browse/track/" + c.tidalId + "?play=true"};
        }
    }

    GradientDrawable background() {
        return new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{color, 0xFF15BCE6, 0xFF15CF9A});
    }

    static Platform byName(String name) {
        try { return valueOf(name); } catch (Exception e) { return DEEZER; }
    }
}
