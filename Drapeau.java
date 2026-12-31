package com.example.matv;

import android.content.Context;
import android.graphics.*;
import android.view.View;

/** Bannière d'accueil : le drapeau du Bénin qui flotte, avec le nom de l'application. */
final class Drapeau extends View {
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float d;

    Drapeau(Context c) {
        super(c);
        d = getResources().getDisplayMetrics().density;
        setContentDescription("Ma TV, drapeau du Bénin");
    }

    @Override
    protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight();
        double temps = android.os.SystemClock.uptimeMillis() / 450.0;
        Path coins = new Path();
        coins.addRoundRect(new RectF(0, 0, w, h), 26 * d, 26 * d, Path.Direction.CW);
        c.clipPath(coins);
        int bandes = 60;
        float pas = w / bandes;
        for (int i = 0; i < bandes; i++) {
            float x = i * pas, force = i / (float) bandes;
            double phase = i / 6.0 - temps;
            float onde = (float) Math.sin(phase) * 7 * d * force;
            boolean vert = x < w * 0.4f;
            p.setColor(vert ? 0xFF008751 : 0xFFFCD116);
            c.drawRect(x, -10 * d, x + pas + 1, h / 2 + onde, p);
            p.setColor(vert ? 0xFF008751 : 0xFFE8112D);
            c.drawRect(x, h / 2 + onde, x + pas + 1, h + 10 * d, p);
            int ombre = (int) (Math.cos(phase) * 40 * force);   // plis du tissu
            p.setColor(ombre > 0 ? Color.argb(ombre, 255, 255, 255) : Color.argb(-ombre, 0, 0, 0));
            c.drawRect(x, 0, x + pas, h, p);
        }
        p.setShader(new LinearGradient(0, h * 0.4f, 0, h, 0, 0xCC000000, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, p);
        p.setShader(null);
        p.setColor(Color.WHITE);
        p.setTypeface(Typeface.create("serif", Typeface.BOLD));
        p.setTextSize(38 * d);
        p.setShadowLayer(6 * d, 0, 2 * d, 0xAA000000);
        c.drawText("Ma TV", 18 * d, h - 38 * d, p);
        p.setTypeface(Typeface.DEFAULT);
        p.setTextSize(15 * d);
        c.drawText("La télévision, depuis le Bénin", 18 * d, h - 16 * d, p);
        p.clearShadowLayer();
        postInvalidateDelayed(33);
    }
}
