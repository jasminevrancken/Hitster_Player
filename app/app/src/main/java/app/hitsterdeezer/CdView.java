package app.hitsterdeezer;

import android.content.Context;
import android.graphics.BlurMaskFilter;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.View;

/** Common Thread tiles: a CD case (closed, playing, opened) or the hint lightbulb (locked, open). */
final class CdView extends View {

    enum State { CLOSED, PLAYING, PLAYED, HINT_LOCKED, HINT_READY, HINT_OPEN }

    private static final int GREEN = 0xFF2EE6A8, PINK = 0xFFFF4FD8, YELLOW = 0xFFFFE53B;

    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glow = new Paint(Paint.ANTI_ALIAS_FLAG);
    private State state = State.CLOSED;
    private String number = "";

    CdView(Context ctx) {
        super(ctx);
        setLayerType(LAYER_TYPE_SOFTWARE, null); // needed for the blur glow
        glow.setStyle(Paint.Style.STROKE);
    }

    void set(State s, int n) {
        state = s;
        number = n > 0 ? String.valueOf(n) : "";
        invalidate();
    }

    @Override
    protected void onMeasure(int w, int h) {
        int size = MeasureSpec.getSize(w);
        setMeasuredDimension(size, size);
    }

    @Override
    protected void onDraw(Canvas c) {
        float u = getWidth() / 100f; // drawing in a 100 x 100 box
        c.save();
        c.scale(u, u);
        switch (state) {
            case CLOSED: caseClosed(c, 0xFF4A4A5C, false); break;
            case PLAYING: caseClosed(c, PINK, true); break;
            case PLAYED: caseOpen(c); break;
            case HINT_LOCKED: bulb(c, false, false); break;
            case HINT_READY: bulb(c, false, true); break;
            case HINT_OPEN: bulb(c, true, true); break;
        }
        c.restore();
    }

    private void neonStroke(Canvas c, RectF r, float rad, int color) {
        glow.setColor(color);
        glow.setStrokeWidth(6);
        glow.setMaskFilter(new BlurMaskFilter(6, BlurMaskFilter.Blur.NORMAL));
        c.drawRoundRect(r, rad, rad, glow);
        glow.setMaskFilter(null);
    }

    private void caseClosed(Canvas c, int edge, boolean playing) {
        RectF box = new RectF(10, 10, 90, 90);
        if (playing) neonStroke(c, box, 7, edge);
        p.setStyle(Paint.Style.FILL);
        p.setColor(0xFF1A1A22);
        c.drawRoundRect(box, 7, 7, p);
        p.setColor((edge & 0x00FFFFFF) | 0x73000000);
        c.drawRoundRect(new RectF(10, 10, 21, 90), 4, 4, p);
        p.setColor(0xFF232330);
        c.drawRoundRect(new RectF(27, 17, 84, 83), 3, 3, p);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(2.5f);
        p.setColor(edge);
        c.drawRoundRect(box, 7, 7, p);
        p.setStyle(Paint.Style.FILL);
        if (playing) {
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(1.5f);
            p.setColor((PINK & 0x00FFFFFF) | 0x99000000);
            c.drawCircle(55.5f, 50, 24, p);
            c.drawCircle(55.5f, 50, 17, p);
            p.setStyle(Paint.Style.FILL);
            p.setColor(PINK);
            c.drawCircle(55.5f, 50, 7, p);
            p.setColor(0xFF1A1A22);
            c.drawCircle(55.5f, 50, 2.5f, p);
        } else {
            text(c, number, 55.5f, 61, 32, 0xFFEFEFF5);
        }
    }

    private void caseOpen(Canvas c) {
        // the disc slides out to the right, with a rainbow shine
        p.setStyle(Paint.Style.FILL);
        p.setColor(0xFFD8DCE6);
        c.drawCircle(66, 50, 30, p);
        p.setShader(new LinearGradient(36, 20, 96, 80, new int[]{0x59FF4FD8, 0x4029B6FF, 0x5939FF88}, null, Shader.TileMode.CLAMP));
        c.drawCircle(66, 50, 30, p);
        p.setShader(null);
        p.setColor(0xFF9AA0AE);
        c.drawCircle(66, 50, 9, p);
        p.setColor(0xFF1A1A22);
        c.drawCircle(66, 50, 3, p);
        RectF box = new RectF(8, 14, 64, 86);
        c.drawRoundRect(box, 5, 5, p);
        p.setColor(0x592EE6A8);
        c.drawRoundRect(new RectF(8, 14, 17, 86), 3, 3, p);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(2.5f);
        p.setColor(GREEN);
        c.drawRoundRect(box, 5, 5, p);
        text(c, number, 38, 58, 24, GREEN);
        p.setStrokeWidth(3);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeJoin(Paint.Join.ROUND);
        Path tick = new Path();
        tick.moveTo(44, 74); tick.lineTo(48, 78); tick.lineTo(56, 69);
        c.drawPath(tick, p);
        p.setStyle(Paint.Style.FILL);
    }

    private void bulb(Canvas c, boolean on, boolean unlocked) {
        int col = unlocked ? YELLOW : 0xFF6A6A7A;
        if (on) {
            glow.setColor(YELLOW);
            glow.setStrokeWidth(5);
            glow.setMaskFilter(new BlurMaskFilter(6, BlurMaskFilter.Blur.NORMAL));
            c.drawCircle(50, 50, 40, glow);
            glow.setMaskFilter(null);
        }
        p.setStyle(Paint.Style.FILL);
        p.setColor(0xFF1A1A22);
        c.drawCircle(50, 50, 40, p);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(2.5f);
        p.setColor(col);
        if (!unlocked) p.setPathEffect(new android.graphics.DashPathEffect(new float[]{5, 4}, 0));
        c.drawCircle(50, 50, 40, p);
        p.setPathEffect(null);
        Path b = new Path();
        b.moveTo(50, 26);
        b.cubicTo(36, 26, 30, 44, 41, 53);
        b.cubicTo(43, 54.6f, 44, 56.6f, 44, 59);
        b.lineTo(44, 61); b.lineTo(56, 61); b.lineTo(56, 59);
        b.cubicTo(56, 56.6f, 57, 54.6f, 59, 53);
        b.cubicTo(70, 44, 64, 26, 50, 26);
        b.close();
        p.setStrokeJoin(Paint.Join.ROUND);
        if (on) { p.setStyle(Paint.Style.FILL_AND_STROKE); }
        c.drawPath(b, p);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        c.drawLine(45, 66, 55, 66, p);
        c.drawLine(46, 71, 54, 71, p);
        if (!unlocked) { // padlock
            p.setStyle(Paint.Style.FILL);
            p.setColor(0xFFB8B8C4);
            c.drawRoundRect(new RectF(62, 62, 84, 80), 4, 4, p);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(3);
            c.drawArc(new RectF(66, 50, 80, 64), 180, 180, false, p);
            c.drawLine(66, 57, 66, 62, p);
            c.drawLine(80, 57, 80, 62, p);
        }
        p.setStyle(Paint.Style.FILL);
    }

    private void text(Canvas c, String s, float x, float y, float size, int color) {
        p.setStyle(Paint.Style.FILL);
        p.setTextAlign(Paint.Align.CENTER);
        p.setTextSize(size);
        p.setTypeface(Style.neonFont());
        p.setColor(color);
        c.drawText(s, x, y, p);
    }
}
