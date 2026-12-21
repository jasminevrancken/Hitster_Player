package app.hitsterdeezer;

import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.graphics.PixelFormat;
import android.media.AudioManager;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.SystemClock;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.os.VibratorManager;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.LayoutInflater;
import android.view.View;
import android.view.WindowManager;
import android.view.animation.LinearInterpolator;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

/**
 * Puts a full-screen cover over everything, then asks the music app to play the
 * song behind it. Optionally counts down and stops the music when time is up.
 * Tapping the cover brings this app back to the front.
 */
public class CoverService extends Service {

    static final String EXTRA_LINKS = "links", EXTRA_PACKAGE = "package", EXTRA_PLATFORM = "platform",
            EXTRA_CHALLENGE = "challenge", EXTRA_SECONDS = "seconds";
    private static final String CHANNEL = "cover";

    private final Handler handler = new Handler(Looper.getMainLooper());
    private WindowManager wm;
    private View cover;
    private TimerRingView ring;
    private ObjectAnimator spin;
    private long endAt;
    private int seconds;
    private boolean timeUp;

    static void play(Context ctx, Platform p, String[] links, Challenge challenge, int seconds) {
        Intent i = new Intent(ctx, CoverService.class)
                .putExtra(EXTRA_LINKS, links)
                .putExtra(EXTRA_PACKAGE, p.packageName)
                .putExtra(EXTRA_PLATFORM, p.name())
                .putExtra(EXTRA_CHALLENGE, challenge == null ? -1 : challenge.ordinal())
                .putExtra(EXTRA_SECONDS, seconds);
        ctx.startForegroundService(i);
    }

    @Override public IBinder onBind(Intent intent) { return null; }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        goForeground();
        if (intent == null) { stopSelf(); return START_NOT_STICKY; }
        String[] links = intent.getStringArrayExtra(EXTRA_LINKS);
        String pkg = intent.getStringExtra(EXTRA_PACKAGE);
        int ch = intent.getIntExtra(EXTRA_CHALLENGE, -1);
        seconds = intent.getIntExtra(EXTRA_SECONDS, 0);
        Platform platform = Platform.byName(intent.getStringExtra(EXTRA_PLATFORM));

        handler.removeCallbacksAndMessages(null);
        showCover(platform, ch >= 0 ? Challenge.values()[ch] : null);
        // Give the cover a moment to be drawn before the music app comes up behind it.
        handler.postDelayed(() -> openPlayer(links, pkg), 350);
        // If the music app only opened the song's page, press "play" for it.
        handler.postDelayed(this::pressPlayIfSilent, 3500);
        handler.postDelayed(this::pressPlayIfSilent, 6000);
        if (seconds > 0) {
            endAt = SystemClock.uptimeMillis() + 1500 + seconds * 1000L; // the song needs a moment to start
            handler.post(this::tick);
        }
        return START_NOT_STICKY;
    }

    private void goForeground() {
        NotificationManager nm = getSystemService(NotificationManager.class);
        if (nm.getNotificationChannel(CHANNEL) == null) {
            nm.createNotificationChannel(new NotificationChannel(CHANNEL, "Cover screen", NotificationManager.IMPORTANCE_MIN));
        }
        Notification n = new Notification.Builder(this, CHANNEL)
                .setSmallIcon(android.R.drawable.ic_media_play)
                .setContentTitle("Cover screen is on")
                .setOngoing(true)
                .build();
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        } else {
            startForeground(1, n);
        }
    }

    private void showCover(Platform platform, Challenge challenge) {
        removeCover();
        Style.init(this);
        wm = getSystemService(WindowManager.class);
        cover = LayoutInflater.from(this).inflate(R.layout.cover, null);
        Style.apply(cover);
        cover.setBackground(platform.background());
        cover.setOnClickListener(v -> {
            if (!timeUp) press(KeyEvent.KEYCODE_MEDIA_PAUSE); // stop the music right away
            backToApp();
        });

        TextView pill = cover.findViewById(R.id.coverChallenge);
        TextView sub = cover.findViewById(R.id.coverSub);
        if (challenge != null) {
            pill.setVisibility(View.VISIBLE);
            pill.setText(challenge.title);
            Style.neonText(pill, challenge.color);
            sub.setText(challenge.hint);
        }
        ring = cover.findViewById(R.id.coverTimer);
        ImageView vinyl = cover.findViewById(R.id.coverVinyl);
        timeUp = false;
        if (seconds > 0) {
            vinyl.setVisibility(View.GONE);
            ring.setVisibility(View.VISIBLE);
            ring.setTypeface(Style.titleFont());
            if (challenge != null) ring.setRingColor(challenge.color);
            ring.set(1f, format(seconds));
        } else {
            spin = ObjectAnimator.ofFloat(vinyl, View.ROTATION, 0f, 360f);
            spin.setDuration(1800);
            spin.setRepeatCount(ValueAnimator.INFINITE);
            spin.setInterpolator(new LinearInterpolator());
            spin.start();
        }

        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                        | WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON,
                PixelFormat.OPAQUE);
        lp.gravity = Gravity.TOP | Gravity.START;
        if (Build.VERSION.SDK_INT >= 28) {
            lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
        }
        wm.addView(cover, lp);
    }

    private void tick() {
        if (cover == null || timeUp) return;
        long left = endAt - SystemClock.uptimeMillis();
        if (left <= 0) {
            onTimeUp();
            return;
        }
        int secs = (int) Math.ceil(Math.min(left, seconds * 1000L) / 1000.0);
        ring.set(Math.min(1f, left / (seconds * 1000f)), format(secs));
        handler.postDelayed(this::tick, 100);
    }

    private void onTimeUp() {
        timeUp = true;
        ring.set(0f, "0:00");
        press(KeyEvent.KEYCODE_MEDIA_PAUSE);
        buzz();
        ((TextView) cover.findViewById(R.id.coverTitle)).setText("Time's up!");
    }

    private void buzz() {
        Vibrator v = Build.VERSION.SDK_INT >= 31
                ? getSystemService(VibratorManager.class).getDefaultVibrator()
                : getSystemService(Vibrator.class);
        if (v != null && v.hasVibrator()) {
            v.vibrate(VibrationEffect.createWaveform(new long[]{0, 400, 150, 400, 150, 600}, -1));
        }
    }

    private static String format(int s) {
        return (s / 60) + ":" + String.format("%02d", s % 60);
    }

    private void openPlayer(String[] links, String pkg) {
        for (String link : links) {
            try {
                startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(link))
                        .setPackage(pkg)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                return;
            } catch (ActivityNotFoundException ignored) { }
        }
        Toast.makeText(this, "The music app is not installed", Toast.LENGTH_LONG).show();
        backToApp();
    }

    private void pressPlayIfSilent() {
        if (cover == null || timeUp) return;
        AudioManager am = getSystemService(AudioManager.class);
        if (!am.isMusicActive()) press(KeyEvent.KEYCODE_MEDIA_PLAY);
    }

    private void press(int key) {
        AudioManager am = getSystemService(AudioManager.class);
        long t = SystemClock.uptimeMillis();
        am.dispatchMediaKeyEvent(new KeyEvent(t, t, KeyEvent.ACTION_DOWN, key, 0));
        am.dispatchMediaKeyEvent(new KeyEvent(t, t, KeyEvent.ACTION_UP, key, 0));
    }

    private void backToApp() {
        handler.removeCallbacksAndMessages(null);
        // Bring our own screen up first, so the music app is never shown in between.
        startActivity(new Intent(this, MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
                .putExtra(MainActivity.EXTRA_FROM_COVER, true));
        handler.postDelayed(() -> { removeCover(); stopSelf(); }, 600);
    }

    private void removeCover() {
        if (spin != null) { spin.cancel(); spin = null; }
        if (cover != null && wm != null) {
            try { wm.removeView(cover); } catch (Exception ignored) { }
        }
        cover = null;
    }

    @Override
    public void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        removeCover();
        super.onDestroy();
    }
}
