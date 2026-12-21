package app.hitsterdeezer;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

/** Fonts and neon effects, applied after a layout is inflated. */
final class Style {
    private static Typeface inter, interBold, grotesk, groteskBold, neon;

    static Typeface titleFont() { return groteskBold; }
    static Typeface neonFont() { return neon; }

    static void init(Context ctx) {
        if (inter != null) return;
        inter = load(ctx, "fonts/Inter.ttf", "'wght' 400");
        interBold = load(ctx, "fonts/Inter.ttf", "'wght' 650");
        grotesk = load(ctx, "fonts/SpaceGrotesk.ttf", "'wght' 500");
        groteskBold = load(ctx, "fonts/SpaceGrotesk.ttf", "'wght' 700");
        neon = load(ctx, "fonts/TiltNeon.ttf", null);
    }

    private static Typeface load(Context ctx, String path, String variation) {
        try {
            Typeface.Builder b = new Typeface.Builder(ctx.getAssets(), path);
            if (variation != null) b.setFontVariationSettings(variation);
            Typeface t = b.build();
            return t != null ? t : Typeface.DEFAULT;
        } catch (Exception e) {
            return Typeface.DEFAULT;
        }
    }

    /** Walks a view tree and sets fonts from each TextView's tag and bold style. */
    static void apply(View v) {
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) apply(g.getChildAt(i));
        }
        if (!(v instanceof TextView)) return;
        TextView t = (TextView) v;
        Object tag = t.getTag();
        boolean bold = t.getTypeface() != null && t.getTypeface().isBold();
        if ("neon".equals(tag)) {
            t.setTypeface(neon);
            t.setShadowLayer(22f, 0, 0, 0xFF2EE6A8);
        } else if ("grotesk-bold".equals(tag)) {
            t.setTypeface(groteskBold);
        } else if ("grotesk".equals(tag)) {
            t.setTypeface(grotesk);
        } else {
            t.setTypeface(bold ? interBold : inter);
        }
    }

    /** Neon text: a pale centre with a coloured glow. */
    static void neonText(TextView t, int color) {
        t.setTextColor(mix(color, 0xFFFFFFFF, 0.7f));
        t.setShadowLayer(20f, 0, 0, color);
    }

    static int mix(int a, int b, float f) {
        int ar = (a >> 16) & 255, ag = (a >> 8) & 255, ab = a & 255;
        int br = (b >> 16) & 255, bg = (b >> 8) & 255, bb = b & 255;
        return 0xFF000000 | ((int) (ar + (br - ar) * f) << 16) | ((int) (ag + (bg - ag) * f) << 8) | (int) (ab + (bb - ab) * f);
    }

    static float dp(Context c, float v) {
        return v * c.getResources().getDisplayMetrics().density;
    }

    /** A dark rounded box with a glowing neon outline (inside and outside). */
    static final class NeonBox extends Drawable {
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final int color;
        private final float inset, radius, unit;

        NeonBox(Context ctx, int color) {
            this.color = color;
            inset = dp(ctx, 14);
            radius = dp(ctx, 24);
            unit = dp(ctx, 1);
            fill.setColor(0xFF1A1A22);
            line.setStyle(Paint.Style.STROKE);
        }

        @Override
        public void draw(Canvas c) {
            Rect b = getBounds();
            RectF r = new RectF(b.left + inset, b.top + inset, b.right - inset, b.bottom - inset);
            c.drawRoundRect(r, radius, radius, fill);
            // glow: soft rings fading outwards and inwards
            line.setStrokeWidth(unit * 1.6f);
            for (int i = 12; i >= 1; i--) {
                int alpha = (int) (110 * Math.pow(1 - i / 13f, 2));
                line.setColor((color & 0x00FFFFFF) | (alpha << 24));
                float d = i * unit * 1.1f;
                RectF o = new RectF(r.left - d, r.top - d, r.right + d, r.bottom + d);
                c.drawRoundRect(o, radius + d, radius + d, line);
                if (i <= 8) {
                    RectF in = new RectF(r.left + d, r.top + d, r.right - d, r.bottom - d);
                    c.drawRoundRect(in, Math.max(2, radius - d), Math.max(2, radius - d), line);
                }
            }
            // the tube itself: coloured edge with a white-hot core
            line.setStrokeWidth(unit * 3.5f);
            line.setColor(color);
            c.drawRoundRect(r, radius, radius, line);
            line.setStrokeWidth(unit * 1.4f);
            line.setColor(mix(color, 0xFFFFFFFF, 0.7f));
            c.drawRoundRect(r, radius, radius, line);
        }

        @Override public void setAlpha(int alpha) { }
        @Override public void setColorFilter(ColorFilter cf) { }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }
}
