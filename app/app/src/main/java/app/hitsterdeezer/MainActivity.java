package app.hitsterdeezer;

import android.Manifest;
import android.animation.AnimatorSet;
import android.animation.ObjectAnimator;
import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import com.google.zxing.integration.android.IntentIntegrator;
import com.google.zxing.integration.android.IntentResult;

import java.security.SecureRandom;

public class MainActivity extends Activity {

    static final String EXTRA_FROM_COVER = "from_cover";
    private static final int[] PRESETS = {30, 45, 60, 90, 120};

    private enum Screen { HOME, SETTINGS, SETUP, PLAY, THREAD }
    private enum Phase { SPIN, CHALLENGE, PLAYED, REVEALED }

    private final SecureRandom random = new SecureRandom();
    private SharedPreferences prefs;
    private CardDatabase db;
    private String dbError;

    private Screen screen = Screen.HOME;
    private boolean bingo;
    private boolean onTheGo; // Bingo without cards: the app picks a random song
    private Phase phase = Phase.SPIN;
    private Challenge challenge;
    private CardDatabase.Card lastCard;
    private boolean coverPending;

    // Common Thread
    private boolean thread;
    private ThemeEngine themes;
    private ThemeEngine.Round round;
    private int roundNo;
    private final boolean[] played = new boolean[5];
    private int playingIdx = -1;
    private boolean threadRevealed;
    private boolean hintOpen;
    private final java.util.Set<ThemeEngine.Theme> usedThemes = new java.util.HashSet<>();
    private final java.util.Set<CardDatabase.Card> usedSongs = new java.util.HashSet<>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = getSharedPreferences("settings", MODE_PRIVATE);
        Style.init(this);
        try {
            db = new CardDatabase(this);
        } catch (Exception e) {
            dbError = e.getMessage();
        }
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1);
        }
        if (Build.VERSION.SDK_INT >= 33) {
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                    android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT, this::goBack);
        }
        showHome();
    }

    // ---------- settings stored on the phone ----------

    private Platform platform() {
        Platform p = Platform.byName(prefs.getString("platform", Platform.DEEZER.name()));
        return p.available ? p : Platform.DEEZER;
    }
    private boolean timerOn() { return prefs.getBoolean("timer_on", true); }
    private int timerSeconds() { return prefs.getInt("timer_seconds", 60); }

    private View show(int layout, Screen s) {
        screen = s;
        View root = getLayoutInflater().inflate(layout, null);
        Style.apply(root);
        if (s != Screen.SETTINGS) root.setBackground(platform().background());
        setContentView(root);
        return root;
    }

    // ---------- home ----------

    private void showHome() {
        View v = show(R.layout.screen_home, Screen.HOME);
        ((TextView) v.findViewById(R.id.platform)).setText(platform().label);
        TextView edition = v.findViewById(R.id.edition);
        edition.setText(db != null ? db.editionName + " · " + db.size() + " cards" : "Card database could not load: " + dbError);
        v.findViewById(R.id.settings).setOnClickListener(x -> showSettings());
        v.findViewById(R.id.gameOriginal).setOnClickListener(x -> { bingo = false; onTheGo = false; thread = false; showSetup(); });
        v.findViewById(R.id.gameBingo).setOnClickListener(x -> { bingo = true; onTheGo = false; thread = false; showSetup(); });
        v.findViewById(R.id.gameOnTheGo).setOnClickListener(x -> { bingo = true; onTheGo = true; thread = false; showSetup(); });
        v.findViewById(R.id.gameThread).setOnClickListener(x -> { bingo = false; onTheGo = false; thread = true; showSetup(); });
        TextView hint = v.findViewById(R.id.permissionHint);
        hint.setVisibility(Settings.canDrawOverlays(this) ? View.GONE : View.VISIBLE);
        hint.setOnClickListener(x -> askOverlay());
    }

    private void askOverlay() {
        startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + getPackageName())));
    }

    // ---------- settings: which music app ----------

    private void showSettings() {
        View v = show(R.layout.screen_settings, Screen.SETTINGS);
        v.findViewById(R.id.back).setOnClickListener(x -> showHome());
        LinearLayout options = v.findViewById(R.id.options);
        Platform current = platform();
        for (Platform p : Platform.values()) {
            View row = getLayoutInflater().inflate(R.layout.row_platform, options, false);
            Style.apply(row);
            ((TextView) row.findViewById(R.id.name)).setText(p.label);
            row.findViewById(R.id.swatch).getBackground().mutate().setTint(p.color);
            TextView soon = row.findViewById(R.id.soon);
            soon.setVisibility(p.available ? View.GONE : View.VISIBLE);
            boolean selected = p == current;
            row.setSelected(selected);
            row.findViewById(R.id.dot).setVisibility(selected ? View.VISIBLE : View.INVISIBLE);
            row.setAlpha(p.available ? 1f : 0.5f);
            row.setEnabled(p.available);
            row.setOnClickListener(x -> {
                prefs.edit().putString("platform", p.name()).apply();
                showSettings();
            });
            options.addView(row);
        }
    }

    // ---------- game settings: timer ----------

    private void showSetup() {
        View v = show(R.layout.screen_setup, Screen.SETUP);
        ((TextView) v.findViewById(R.id.modeLabel)).setText(modeLabel());
        v.findViewById(R.id.back).setOnClickListener(x -> showHome());
        Switch sw = v.findViewById(R.id.timerSwitch);
        View box = v.findViewById(R.id.timerBox);
        sw.setChecked(timerOn());
        box.setAlpha(timerOn() ? 1f : 0.35f);
        sw.setOnCheckedChangeListener((b, on) -> {
            prefs.edit().putBoolean("timer_on", on).apply();
            box.setAlpha(on ? 1f : 0.35f);
        });
        renderTimer(v);
        v.findViewById(R.id.minus).setOnClickListener(x -> setSeconds(v, timerSeconds() - 5));
        v.findViewById(R.id.plus).setOnClickListener(x -> setSeconds(v, timerSeconds() + 5));
        v.findViewById(R.id.start).setOnClickListener(x -> startGame());
        View themesCard = v.findViewById(R.id.themesCard);
        themesCard.setVisibility(thread ? View.VISIBLE : View.GONE);
        TextView themesValue = v.findViewById(R.id.themesValue);
        themesValue.setText(String.valueOf(themeCount()));
        v.findViewById(R.id.themesMinus).setOnClickListener(x -> {
            prefs.edit().putInt("themes", Math.max(1, themeCount() - 1)).apply();
            themesValue.setText(String.valueOf(themeCount()));
        });
        v.findViewById(R.id.themesPlus).setOnClickListener(x -> {
            prefs.edit().putInt("themes", Math.min(30, themeCount() + 1)).apply();
            themesValue.setText(String.valueOf(themeCount()));
        });
    }

    private int themeCount() { return prefs.getInt("themes", 10); }

    private void setSeconds(View v, int s) {
        s = Math.max(10, Math.min(600, s));
        prefs.edit().putInt("timer_seconds", s).putBoolean("timer_on", true).apply();
        ((Switch) v.findViewById(R.id.timerSwitch)).setChecked(true);
        renderTimer(v);
    }

    private void renderTimer(View v) {
        ((TextView) v.findViewById(R.id.timeValue)).setText(format(timerSeconds()));
        LinearLayout row1 = v.findViewById(R.id.chips1), row2 = v.findViewById(R.id.chips2);
        row1.removeAllViews();
        row2.removeAllViews();
        for (int i = 0; i < PRESETS.length; i++) {
            int s = PRESETS[i];
            TextView chip = new TextView(this);
            chip.setText(s % 60 == 0 ? (s / 60) + " min" : s < 60 ? s + " s" : format(s));
            chip.setTextSize(16);
            chip.setGravity(Gravity.CENTER);
            boolean on = s == timerSeconds();
            chip.setTextColor(on ? 0xFF0E0E12 : 0xFFFFFFFF);
            chip.setBackgroundResource(on ? R.drawable.chip_on : R.drawable.chip_off);
            Style.apply(chip);
            if (on) chip.setTypeface(chip.getTypeface(), android.graphics.Typeface.BOLD);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, (int) Style.dp(this, 48), 1f);
            lp.setMarginEnd((int) Style.dp(this, 10));
            chip.setOnClickListener(x -> setSeconds(v, s));
            (i < 3 ? row1 : row2).addView(chip, lp);
        }
        // keep the second row's chips the same width as the first row's
        View filler = new View(this);
        row2.addView(filler, new LinearLayout.LayoutParams(0, 1, 1f));
    }

    private String modeLabel() {
        return thread ? "COMMON THREAD" : onTheGo ? "BINGO ON THE GO" : bingo ? "BINGO" : "ORIGINAL";
    }

    private static String format(int s) {
        return (s / 60) + ":" + String.format("%02d", s % 60);
    }

    // ---------- playing ----------

    private void startGame() {
        if (!Settings.canDrawOverlays(this)) {
            Toast.makeText(this, "First allow the cover screen, so nobody can see the song title.", Toast.LENGTH_LONG).show();
            askOverlay();
            return;
        }
        phase = bingo ? Phase.SPIN : Phase.CHALLENGE;
        challenge = null;
        lastCard = null;
        if (thread) {
            if (db == null) return;
            if (themes == null || themes.platform != platform()) themes = new ThemeEngine(db, platform());
            usedThemes.clear();
            usedSongs.clear();
            roundNo = 0;
            nextTheme();
            return;
        }
        showPlay();
    }

    private void showPlay() {
        View v = show(R.layout.screen_play, Screen.PLAY);
        ((TextView) v.findViewById(R.id.modeLabel)).setText(modeLabel());
        ((TextView) v.findViewById(R.id.timerLabel)).setText(timerOn() ? "Timer " + format(timerSeconds()) : "No timer");
        v.findViewById(R.id.back).setOnClickListener(x -> showHome());
        v.findViewById(R.id.scan).setOnClickListener(x -> { if (onTheGo) playRandom(); else startScan(); });
        if (onTheGo) {
            ((ImageView) v.findViewById(R.id.scanIcon)).setImageResource(R.drawable.ic_play);
            ((TextView) v.findViewById(R.id.scanLabel)).setText("Play song");
            v.findViewById(R.id.scan).setContentDescription("Play a random song");
        }

        View original = v.findViewById(R.id.originalBox);
        View spin = v.findViewById(R.id.spinBox);
        View chBox = v.findViewById(R.id.challengeBox);
        View scan = v.findViewById(R.id.scan);
        View next = v.findViewById(R.id.nextRound);
        View spacerTop = v.findViewById(R.id.spacerTop), spacerBottom = v.findViewById(R.id.spacerBottom);

        if (!bingo) {
            original.setVisibility(View.VISIBLE);
            spin.setVisibility(View.GONE);
            chBox.setVisibility(View.GONE);
            ((TextView) v.findViewById(R.id.platform)).setText(platform().label);
            ((TextView) v.findViewById(R.id.edition)).setText(db != null ? db.editionName + " · " + db.size() + " cards" : "");
            scan.setVisibility(phase == Phase.CHALLENGE ? View.VISIBLE : View.GONE);
            next.setVisibility(phase == Phase.PLAYED || phase == Phase.REVEALED ? View.VISIBLE : View.GONE);
            ((Button) next).setText("Next card");
            next.setOnClickListener(x -> { phase = Phase.CHALLENGE; showPlay(); });
            Button reveal = v.findViewById(R.id.origReveal);
            reveal.setVisibility(phase == Phase.PLAYED ? View.VISIBLE : View.GONE);
            reveal.setOnClickListener(x -> { phase = Phase.REVEALED; showPlay(); });
            if (phase == Phase.REVEALED && lastCard != null) {
                int color = eraColor(lastCard.yearNumber());
                View box = v.findViewById(R.id.origNeonBox);
                box.setVisibility(View.VISIBLE);
                box.setBackground(new Style.NeonBox(this, color));
                ((TextView) v.findViewById(R.id.origEra)).setText(Challenge.ERA.answer(lastCard).toUpperCase());
                TextView year = v.findViewById(R.id.origYear);
                year.setText(lastCard.year);
                Style.neonText(year, color);
                TextView artist = v.findViewById(R.id.origArtist);
                artist.setText(lastCard.artist);
                Style.neonText(artist, color);
                ((TextView) v.findViewById(R.id.origTitle)).setText(lastCard.title);
            }
            return;
        }

        original.setVisibility(View.GONE);
        spin.setVisibility(phase == Phase.SPIN ? View.VISIBLE : View.GONE);
        chBox.setVisibility(phase == Phase.SPIN ? View.GONE : View.VISIBLE);
        scan.setVisibility(phase == Phase.CHALLENGE ? View.VISIBLE : View.GONE);
        next.setVisibility(phase == Phase.PLAYED || phase == Phase.REVEALED ? View.VISIBLE : View.GONE);
        spacerTop.setVisibility(phase == Phase.SPIN ? View.GONE : View.VISIBLE);
        spacerBottom.setVisibility(phase == Phase.SPIN ? View.GONE : View.VISIBLE);
        next.setOnClickListener(x -> { phase = Phase.SPIN; challenge = null; showPlay(); });

        if (phase == Phase.SPIN) {
            ImageView ball = v.findViewById(R.id.bigBall);
            ball.setOnClickListener(x -> spinBall(ball));
            return;
        }

        View neonBox = v.findViewById(R.id.neonBox);
        neonBox.setBackground(new Style.NeonBox(this, challenge.color));
        TextView title = v.findViewById(R.id.challengeTitle);
        title.setText(challenge.title);
        Style.neonText(title, challenge.color);
        ((TextView) v.findViewById(R.id.challengeSub)).setText(challenge.hint);

        Button reveal = v.findViewById(R.id.bingoReveal);
        TextView main = v.findViewById(R.id.bingoAnswerMain), full = v.findViewById(R.id.bingoAnswerFull);
        reveal.setVisibility(phase == Phase.PLAYED ? View.VISIBLE : View.GONE);
        reveal.setOnClickListener(x -> { phase = Phase.REVEALED; showPlay(); });
        if (phase == Phase.REVEALED && lastCard != null) {
            main.setVisibility(View.VISIBLE);
            full.setVisibility(View.VISIBLE);
            main.setText(challenge.answer(lastCard));
            Style.neonText(main, challenge.color);
            full.setText(lastCard.artist + " · " + lastCard.title + " · " + lastCard.year
                    + (onTheGo ? "\nCard " + lastCard.number : ""));
        }
    }

    /** Original game: pink until 1984, green 1985–2004, yellow from 2005. */
    private static int eraColor(int year) {
        if (year <= 0) return 0xFFFFFFFF;
        if (year <= 1984) return 0xFFFF4FD8;
        if (year <= 2004) return 0xFF39FF88;
        return 0xFFFFE53B;
    }

    private void spinBall(ImageView ball) {
        ball.setClickable(false);
        ObjectAnimator turn = ObjectAnimator.ofFloat(ball, View.ROTATION, 0f, 1080f);
        turn.setDuration(1800);
        turn.setInterpolator(new DecelerateInterpolator(1.6f));
        ObjectAnimator sx = ObjectAnimator.ofFloat(ball, View.SCALE_X, 0.85f, 1f);
        ObjectAnimator sy = ObjectAnimator.ofFloat(ball, View.SCALE_Y, 0.85f, 1f);
        sx.setInterpolator(new OvershootInterpolator());
        sy.setInterpolator(new OvershootInterpolator());
        sx.setDuration(600);
        sy.setDuration(600);
        AnimatorSet set = new AnimatorSet();
        set.playTogether(turn, sx, sy);
        set.addListener(new android.animation.AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(android.animation.Animator a) {
                challenge = Challenge.values()[random.nextInt(Challenge.values().length)];
                phase = Phase.CHALLENGE;
                showPlay();
            }
        });
        set.start();
    }

    // ---------- Common Thread ----------

    private static final int[][] POINTS = {{2, 10}, {3, 5}, {4, 3}, {5, 2}, {6, 1}}; // 6 = after the hint
    private static final int RED = 0xFFFF3B3B, NEON_GREEN = 0xFF39FF88, NEON_YELLOW = 0xFFFFE53B;

    private void nextTheme() {
        if (roundNo >= themeCount()) { showHome(); return; }
        ThemeEngine.Round r = themes.next(random, usedThemes, usedSongs);
        if (r == null) { // every theme used: allow repeats
            usedThemes.clear();
            r = themes.next(random, usedThemes, usedSongs);
        }
        if (r == null) {
            Toast.makeText(this, "No themes could be made from this card set", Toast.LENGTH_LONG).show();
            showHome();
            return;
        }
        round = r;
        usedThemes.add(r.theme);
        usedSongs.addAll(r.songs);
        roundNo++;
        java.util.Arrays.fill(played, false);
        playingIdx = -1;
        threadRevealed = false;
        hintOpen = false;
        showThread();
    }

    private int playedCount() {
        int n = 0;
        for (boolean b : played) if (b) n++;
        return n;
    }

    private void showThread() {
        View v = show(R.layout.screen_thread, Screen.THREAD);
        v.findViewById(R.id.back).setOnClickListener(x -> showHome());
        ((TextView) v.findViewById(R.id.timerLabel)).setText(timerOn() ? "Timer " + format(timerSeconds()) : "No timer");
        ((TextView) v.findViewById(R.id.roundLabel)).setText("Theme " + roundNo + " of " + themeCount());
        Button button = v.findViewById(R.id.threadButton);
        boolean allPlayed = playedCount() == 5;

        if (threadRevealed) {
            v.findViewById(R.id.playBox).setVisibility(View.GONE);
            v.findViewById(R.id.revealBox).setVisibility(View.VISIBLE);
            v.findViewById(R.id.themeBox).setBackground(new Style.NeonBox(this, NEON_GREEN));
            TextView theme = v.findViewById(R.id.themeText);
            theme.setText(round.theme.label);
            Style.neonText(theme, NEON_GREEN);
            LinearLayout list = v.findViewById(R.id.songList);
            for (int i = 0; i < 5; i++) list.addView(songRow(round.songs.get(i), i + 1));
            LinearLayout scores = v.findViewById(R.id.scoreRow);
            for (int[] pt : POINTS) {
                TextView t = chip(pt[1] + " pts\n" + stepLabel(pt[0]), 0x8C1A1A22, 0xFFFFFFFF, 11);
                scores.addView(t, weighted(5));
            }
            boolean last = roundNo >= themeCount();
            button.setText(last ? "Finish game" : "Next theme");
            button.setOnClickListener(x -> nextTheme());
            return;
        }

        // points ladder: after 2, 3, 4, 5 songs
        LinearLayout ladder = v.findViewById(R.id.ladder);
        int n = hintOpen ? 6 : playedCount();
        for (int[] pt : POINTS) {
            boolean on = pt[0] == n;
            boolean done = pt[0] < n;
            TextView t = chip(pt[1] + "\n" + stepLabel(pt[0]),
                    on ? 0xFFFFFFFF : done ? 0x591A1A22 : 0xB31A1A22,
                    on ? 0xFF1A1A22 : done ? 0xFF8A8A99 : 0xFFFFFFFF, 11);
            android.text.SpannableString ss = new android.text.SpannableString(t.getText());
            int cut = String.valueOf(pt[1]).length();
            ss.setSpan(new android.text.style.RelativeSizeSpan(1.8f), 0, cut, 0);
            ss.setSpan(new android.text.style.StyleSpan(android.graphics.Typeface.BOLD), 0, cut, 0);
            t.setText(ss);
            ladder.addView(t, weighted(5));
        }

        // CDs 1-5 and the hint
        LinearLayout row1 = v.findViewById(R.id.row1), row2 = v.findViewById(R.id.row2);
        for (int i = 0; i < 6; i++) {
            final int idx = i;
            LinearLayout tile = new LinearLayout(this);
            tile.setOrientation(LinearLayout.VERTICAL);
            tile.setGravity(Gravity.CENTER_HORIZONTAL);
            tile.setBackgroundResource(R.drawable.tile_dark);
            int pad = (int) Style.dp(this, 8);
            tile.setPadding(pad, pad, pad, pad);
            CdView cd = new CdView(this);
            TextView label = new TextView(this);
            label.setTextColor(0xFFE6E6EE);
            label.setTextSize(12);
            label.setGravity(Gravity.CENTER);
            if (i < 5) {
                CdView.State st = played[i] ? CdView.State.PLAYED : CdView.State.CLOSED;
                cd.set(st, i + 1);
                label.setText(played[i] ? "Played" : "Tap to play");
                tile.setContentDescription("Song " + (i + 1));
                tile.setOnClickListener(x -> {
                    playingIdx = idx;
                    playCard(round.songs.get(idx));
                    if (!coverPending) playingIdx = -1;
                });
            } else {
                cd.set(hintOpen ? CdView.State.HINT_OPEN : allPlayed ? CdView.State.HINT_READY : CdView.State.HINT_LOCKED, 0);
                label.setText(hintOpen ? "Hint" : allPlayed ? "Tap for hint" : "After song 5");
                tile.setContentDescription(hintOpen ? "Hint" : allPlayed ? "Show the hint" : "Hint, unlocks after all 5 songs");
                if (allPlayed && !hintOpen) tile.setOnClickListener(x -> { hintOpen = true; showThread(); });
            }
            tile.addView(cd, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
            tile.addView(label);
            Style.apply(tile);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            if (i % 3 != 2) lp.setMarginEnd((int) Style.dp(this, 10));
            (i < 3 ? row1 : row2).addView(tile, lp);
        }

        View hintBox = v.findViewById(R.id.hintBox);
        if (allPlayed) v.findViewById(R.id.help).setVisibility(View.GONE);
        if (hintOpen) {
            hintBox.setVisibility(View.VISIBLE);
            hintBox.setBackground(new Style.NeonBox(this, NEON_YELLOW));
            TextView h = v.findViewById(R.id.hintText);
            h.setText(round.theme.family.hint);
            Style.neonText(h, NEON_YELLOW);
        }
        button.setText("Reveal the theme");
        button.setEnabled(allPlayed);
        button.setAlpha(allPlayed ? 1f : 0.4f);
        button.setOnClickListener(x -> { threadRevealed = true; showThread(); });
    }

    private static String stepLabel(int step) {
        return step == 6 ? "with hint" : "after " + step + " songs";
    }

    private LinearLayout.LayoutParams weighted(int marginDp) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        lp.setMarginEnd((int) Style.dp(this, marginDp));
        return lp;
    }

    private TextView chip(String text, int bg, int fg, int sp) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextColor(fg);
        t.setTextSize(sp);
        t.setGravity(Gravity.CENTER);
        int pad = (int) Style.dp(this, 7);
        t.setPadding(0, pad, 0, pad);
        android.graphics.drawable.GradientDrawable d = new android.graphics.drawable.GradientDrawable();
        d.setColor(bg);
        d.setCornerRadius(Style.dp(this, 14));
        t.setBackground(d);
        Style.apply(t);
        return t;
    }

    private View songRow(CardDatabase.Card c, int n) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        int pad = (int) Style.dp(this, 7);
        row.setPadding(0, pad, 0, pad);
        CdView cd = new CdView(this);
        cd.set(CdView.State.PLAYED, n);
        int size = (int) Style.dp(this, 38);
        row.addView(cd, new LinearLayout.LayoutParams(size, size));
        LinearLayout text = new LinearLayout(this);
        text.setOrientation(LinearLayout.VERTICAL);
        text.setPadding((int) Style.dp(this, 12), 0, 0, 0);
        TextView title = new TextView(this);
        title.setTextColor(0xFFFFFFFF);
        title.setTextSize(16);
        title.setTypeface(null, android.graphics.Typeface.BOLD);
        TextView sub = new TextView(this);
        sub.setTextColor(0xFFB8B8C4);
        sub.setTextSize(13);
        ThemeEngine.Theme t = round.theme;
        String clean = ThemeEngine.cleanTitle(c);
        String artistYear = c.artist + " · " + c.year;
        boolean titleTheme = t.family == ThemeEngine.Family.WORD || t.family == ThemeEngine.Family.SHAPE;
        title.setText(titleTheme ? lit(clean, t.highlight, t.highlight == null) : clean);
        if (t.family == ThemeEngine.Family.ARTIST) sub.setText(lit(artistYear, t.highlight, false));
        else if (t.family == ThemeEngine.Family.YEAR) sub.setText(lit(artistYear, java.util.regex.Pattern.compile(java.util.regex.Pattern.quote(c.year) + "$"), false));
        else sub.setText(artistYear);
        text.addView(title);
        text.addView(sub);
        row.addView(text, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        Style.apply(row);
        return row;
    }

    /** Lights up the part of the text that the theme is about (or all of it). */
    private CharSequence lit(String s, java.util.regex.Pattern p, boolean whole) {
        android.text.SpannableString ss = new android.text.SpannableString(s);
        if (whole) {
            ss.setSpan(new android.text.style.ForegroundColorSpan(NEON_GREEN), 0, s.length(), 0);
        } else if (p != null) {
            java.util.regex.Matcher m = p.matcher(s);
            while (m.find()) {
                ss.setSpan(new android.text.style.ForegroundColorSpan(NEON_GREEN), m.start(), m.end(), 0);
                ss.setSpan(new android.text.style.StyleSpan(android.graphics.Typeface.BOLD), m.start(), m.end(), 0);
            }
        }
        return ss;
    }

    private void startScan() {
        if (db == null) return;
        IntentIntegrator ii = new IntentIntegrator(this);
        ii.setDesiredBarcodeFormats(IntentIntegrator.QR_CODE);
        ii.setPrompt("Point the camera at the QR code on the card");
        ii.setBeepEnabled(false);
        ii.setOrientationLocked(true);
        // Hitster cards print the QR code white on black: look for both normal and inverted codes
        ii.addExtra(com.google.zxing.client.android.Intents.Scan.SCAN_TYPE,
                com.google.zxing.client.android.Intents.Scan.MIXED_SCAN);
        ii.initiateScan();
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        IntentResult r = IntentIntegrator.parseActivityResult(requestCode, resultCode, data);
        if (r == null) { super.onActivityResult(requestCode, resultCode, data); return; }
        if (r.getContents() == null) return; // cancelled

        CardDatabase.Card card = db.find(r.getContents());
        if (card == null) {
            Toast.makeText(this, "This card is not in the database:\n" + r.getContents(), Toast.LENGTH_LONG).show();
            return;
        }
        playCard(card);
    }

    private void playCard(CardDatabase.Card card) {
        Platform p = platform();
        String[] links = p.links(card);
        if (links.length == 0) {
            Toast.makeText(this, "Sorry, this song is not on " + p.label + ". Take another card.", Toast.LENGTH_LONG).show();
            return;
        }
        lastCard = card;
        coverPending = true;
        CoverService.play(this, p, links, bingo && !thread ? challenge : null, timerOn() ? timerSeconds() : 0);
    }

    /** Bingo on the Go: a random song that has not come up since the last full round of all songs. */
    private void playRandom() {
        if (db == null) return;
        Platform p = platform();
        java.util.ArrayList<String> deck = new java.util.ArrayList<>();
        for (String k : prefs.getString("deck", "").split(",")) {
            CardDatabase.Card c = k.isEmpty() ? null : db.byKey(k);
            if (c != null && p.links(c).length > 0) deck.add(k);
        }
        if (deck.isEmpty()) { // everything heard (or first time): start a new shuffled round
            for (CardDatabase.Card c : db.all()) if (p.links(c).length > 0) deck.add(CardDatabase.key(c));
            if (deck.isEmpty()) {
                Toast.makeText(this, "No songs with a " + p.label + " link", Toast.LENGTH_LONG).show();
                return;
            }
            java.util.Collections.shuffle(deck, random);
        }
        String pick = deck.remove(deck.size() - 1);
        prefs.edit().putString("deck", String.join(",", deck)).apply();
        playCard(db.byKey(pick));
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        if (intent.getBooleanExtra(EXTRA_FROM_COVER, false) && coverPending) {
            coverPending = false;
            if (thread && screen == Screen.THREAD) {
                if (playingIdx >= 0) played[playingIdx] = true;
                playingIdx = -1;
                showThread();
                return;
            }
            if (phase == Phase.CHALLENGE) phase = Phase.PLAYED;
            showPlay();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (screen == Screen.HOME) showHome(); // refresh the cover-permission hint
    }

    private void goBack() {
        if (screen == Screen.HOME) finish();
        else showHome();
        // (Common Thread progress is kept until a new game starts)
    }

    @Override
    @SuppressWarnings("deprecation")
    @android.annotation.SuppressLint("GestureBackNavigation")
    public void onBackPressed() { goBack(); } // Android 12 and older
}
