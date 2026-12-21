package app.hitsterdeezer;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;

/** Countdown: a dark disc with a white ring that empties, and the time left in the middle. */
public class TimerRingView extends View {
    private final Paint disc = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint track = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private float fraction = 1f;
    private String label = "";

    public TimerRingView(Context c, AttributeSet a) {
        super(c, a);
        disc.setColor(0xFF1A1A22);
        track.setStyle(Paint.Style.STROKE);
        track.setColor(0x40FFFFFF);
        ring.setStyle(Paint.Style.STROKE);
        ring.setColor(0xFFFFFFFF);
        ring.setStrokeCap(Paint.Cap.ROUND);
        text.setColor(0xFFFFFFFF);
        text.setTextAlign(Paint.Align.CENTER);
    }

    void set(float fraction, String label) {
        this.fraction = Math.max(0, Math.min(1, fraction));
        this.label = label;
        invalidate();
    }

    void setTypeface(android.graphics.Typeface t) { text.setTypeface(t); }

    /** Colour of the moving ring, with a soft glow in the same colour. */
    void setRingColor(int color) {
        ring.setColor(color);
        track.setColor((color & 0x00FFFFFF) | 0x40000000);
        if (color != 0xFFFFFFFF) {
            setLayerType(LAYER_TYPE_SOFTWARE, null); // needed for the glow
            ring.setShadowLayer(18f, 0, 0, color);
        }
        invalidate();
    }

    @Override
    protected void onDraw(Canvas c) {
        float s = Math.min(getWidth(), getHeight());
        float stroke = s * 0.06f;
        float r = s / 2f - stroke;
        float cx = getWidth() / 2f, cy = getHeight() / 2f;
        c.drawCircle(cx, cy, r, disc);
        track.setStrokeWidth(stroke);
        ring.setStrokeWidth(stroke);
        RectF o = new RectF(cx - r, cy - r, cx + r, cy + r);
        c.drawArc(o, 0, 360, false, track);
        c.drawArc(o, -90, 360 * fraction, false, ring);
        text.setTextSize(s * 0.22f);
        c.drawText(label, cx, cy - (text.descent() + text.ascent()) / 2f, text);
    }
}
