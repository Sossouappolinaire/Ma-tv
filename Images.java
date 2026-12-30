package com.example.matv;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;
import android.widget.ImageView;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Chargement des images de l'accueil (logos et vignettes), avec mémoire cache. */
final class Images {

    private static final ExecutorService FILE = Executors.newFixedThreadPool(4);
    private static final Handler ECRAN = new Handler(Looper.getMainLooper());
    private static final LruCache<String, Bitmap> CACHE = new LruCache<String, Bitmap>(12 * 1024 * 1024) {
        @Override protected int sizeOf(String k, Bitmap b) { return b.getByteCount(); }
    };

    static void charger(ImageView vue, String adresse) {
        vue.setTag(adresse);
        Bitmap b = adresse.isEmpty() ? null : CACHE.get(adresse);
        vue.setImageBitmap(b);
        if (b != null || adresse.isEmpty()) return;
        FILE.execute(() -> {
            if (!adresse.equals(vue.getTag())) return;     // carte déjà réutilisée
            Bitmap lue = lire(adresse);
            if (lue == null) return;
            CACHE.put(adresse, lue);
            ECRAN.post(() -> { if (adresse.equals(vue.getTag())) vue.setImageBitmap(lue); });
        });
    }

    private static Bitmap lire(String adresse) {
        HttpURLConnection c = null;
        try {
            c = (HttpURLConnection) new URL(adresse).openConnection();
            c.setConnectTimeout(8000);
            c.setReadTimeout(10000);
            ByteArrayOutputStream tout = new ByteArrayOutputStream();
            try (InputStream in = c.getInputStream()) {
                byte[] buf = new byte[8192];
                int n;
                while (tout.size() < 2000000 && (n = in.read(buf)) > 0) tout.write(buf, 0, n);
            }
            byte[] d = tout.toByteArray();
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            BitmapFactory.decodeByteArray(d, 0, d.length, o);
            o.inSampleSize = 1;
            while (Math.max(o.outWidth, o.outHeight) / o.inSampleSize > 360) o.inSampleSize *= 2;
            o.inJustDecodeBounds = false;
            return BitmapFactory.decodeByteArray(d, 0, d.length, o);
        } catch (Exception e) {
            return null;
        } finally {
            if (c != null) c.disconnect();
        }
    }
}
