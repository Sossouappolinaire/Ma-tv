package com.example.matv;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.os.SystemClock;
import android.view.View;

/** Progression façon téléchargement : pastille à flèche, barre aux couleurs du Bénin, pourcentage. */
final class Progression extends View {
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();
    private int max = 100, valeur;
    private boolean indetermine;
    private long dernier;
    private final float d;

    Progression(Context c) { super(c); d = getResources().getDisplayMetrics().density; }

    void setMax(int m) { max = Math.max(1, m); touche(); }
    void setProgress(int v) { valeur = v; indetermine = false; touche(); }
    void setIndeterminate(boolean b) { indetermine = b; touche(); }
    private void touche() { dernier = SystemClock.uptimeMillis(); invalidate(); }

    @Override
    protected void onMeasure(int w, int h) {
        setMeasuredDimension(MeasureSpec.getSize(w), Math.round(56 * d));
    }

    @Override
    protected void onDraw(Canvas c) {
        long t = SystemClock.uptimeMillis();
        float part = Math.max(0f, Math.min(1f, valeur / (float) max));
        boolean fini = !indetermine && part >= 1f;
        boolean actif = !fini && (indetermine || t - dernier < 5000);
        float w = getWidth(), cx = 22 * d, cy = getHeight() / 2f;

        p.setStyle(Paint.Style.FILL);
        p.setColor(0xFF008751);
        c.drawCircle(cx, cy, 20 * d, p);
        p.setColor(Color.WHITE);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(3 * d);
        p.setStrokeCap(Paint.Cap.ROUND);
        Path f = new Path();
        if (fini) {                       // coche
            f.moveTo(cx - 8 * d, cy);
            f.lineTo(cx - 2 * d, cy + 6 * d);
            f.lineTo(cx + 9 * d, cy - 6 * d);
        } else {                          // flèche qui descend
            float y = cy + (actif ? (t % 900) / 900f * 5 * d - 2.5f * d : 0);
            f.moveTo(cx, y - 9 * d);
            f.lineTo(cx, y + 6 * d);
            f.moveTo(cx - 6 * d, y);
            f.lineTo(cx, y + 6 * d);
            f.lineTo(cx + 6 * d, y);
        }
        c.drawPath(f, p);
        p.setStyle(Paint.Style.FILL);

        float g = 52 * d, haut = cy + 4 * d, bas = cy + 16 * d, l = w - g;
        p.setTextSize(15 * d);
        p.setTypeface(Typeface.DEFAULT_BOLD);
        p.setColor(0xFF1B1B1F);
        c.drawText(fini ? "Terminé" : indetermine ? "En cours…" : "Chargement", g, cy - 5 * d, p);
        if (!indetermine) {
            p.setTextAlign(Paint.Align.RIGHT);
            p.setColor(0xFF008751);
            c.drawText((int) (part * 100) + " %", w, cy - 5 * d, p);
            p.setTextAlign(Paint.Align.LEFT);
        }
        r.set(g, haut, w, bas);
        p.setColor(0xFFDDE3DF);
        c.drawRoundRect(r, 6 * d, 6 * d, p);

        float x1 = g, x2 = g + l * part;
        if (indetermine) {
            float a = (t % 1400) / 1400f * 1.4f - 0.4f;
            x1 = g + l * Math.max(0, a);
            x2 = g + l * Math.min(1, a + 0.4f);
        }
        if (x2 > x1) {
            c.save();
            Path forme = new Path();
            forme.addRoundRect(r, 6 * d, 6 * d, Path.Direction.CW);
            c.clipPath(forme);
            p.setShader(new LinearGradient(g, 0, w, 0,
                    new int[]{0xFF008751, 0xFFFCD116, 0xFFE8112D}, null, Shader.TileMode.CLAMP));
            c.drawRect(x1, haut, x2, bas, p);
            p.setShader(null);
            if (actif) {                  // rayures qui avancent
                c.clipRect(x1, haut, x2, bas);
                p.setColor(0x55FFFFFF);
                p.setStrokeWidth(5 * d);
                for (float x = g - 24 * d + (t % 600) / 600f * 14 * d; x < x2 + 14 * d; x += 14 * d)
                    c.drawLine(x, bas + 2 * d, x + 12 * d, haut - 2 * d, p);
            }
            c.restore();
        }
        if (actif) postInvalidateOnAnimation();
    }

    /** Reflet qui traverse un bouton occupé. */
    static final class Reflet extends Drawable {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final ValueAnimator anim = ValueAnimator.ofFloat(-0.5f, 1.5f);

        Reflet() {
            anim.setDuration(1100);
            anim.setRepeatCount(ValueAnimator.INFINITE);
            anim.addUpdateListener(a -> invalidateSelf());
            anim.start();
        }
        void stop() { anim.cancel(); }

        @Override
        public void draw(Canvas c) {
            Rect b = getBounds();
            float x = b.left + b.width() * (float) anim.getAnimatedValue(), l = b.width() * 0.25f;
            p.setShader(new LinearGradient(x - l, 0, x + l, 0,
                    new int[]{0, 0x66FFFFFF, 0}, null, Shader.TileMode.CLAMP));
            c.drawRect(b, p);
        }
        @Override public void setAlpha(int a) { p.setAlpha(a); }
        @Override public void setColorFilter(ColorFilter f) { p.setColorFilter(f); }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }
}
