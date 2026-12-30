package com.example.matv;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Grille de TV Célestin : chaque film a une heure de diffusion et n'est programmé qu'une fois.
 * Les programmes passés sont conservés par date. Une entrée : id, titre, c, d (secondes), h (début, ms).
 */
final class Planning {

    static List<JSONObject> tout(Context c) {
        List<JSONObject> l = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(c.getSharedPreferences("planning", 0).getString("grille", "[]"));
            for (int i = 0; i < a.length(); i++) l.add(a.getJSONObject(i));
        } catch (Exception ignore) { }
        Collections.sort(l, (x, y) -> Long.compare(x.optLong("h"), y.optLong("h")));
        return l;
    }

    private static void sauver(Context c, List<JSONObject> l) {
        c.getSharedPreferences("planning", 0).edit().putString("grille", new JSONArray(l).toString()).apply();
    }

    static long fin(JSONObject o) { return o.optLong("h") + o.optLong("d") * 1000; }

    static String heure(long h) { return new SimpleDateFormat("HH:mm", Locale.FRANCE).format(new Date(h)); }

    static String jour(long h) { return new SimpleDateFormat("dd/MM/yyyy", Locale.FRANCE).format(new Date(h)); }

    static JSONObject enCours(Context c) {
        long t = System.currentTimeMillis();
        for (JSONObject o : tout(c)) if (o.optLong("h") <= t && t < fin(o)) return o;
        return null;
    }

    private static List<JSONObject> videos(Context c) {
        List<JSONObject> l = new ArrayList<>();
        SharedPreferences p = c.getSharedPreferences("youtube", 0);
        try {
            JSONArray a = new JSONArray(p.getString("videos", "[]"));
            for (int i = 0; i < a.length(); i++) l.add(a.getJSONObject(i));
        } catch (Exception ignore) { }
        return l;
    }

    private static JSONObject entree(JSONObject v, long h) throws org.json.JSONException {
        int d = v.optInt("d");
        return new JSONObject().put("id", v.getString("id")).put("titre", v.optString("titre"))
                .put("c", v.optString("c", "Mes vidéos")).put("d", d > 0 ? d : 5400).put("h", h);
    }

    private static long libreApres(List<JSONObject> l) {
        long t = System.currentTimeMillis();
        for (JSONObject o : l) t = Math.max(t, fin(o));
        return t;
    }

    /** Ordre de passage : surtout des films, avec la Chine et l'IA. */
    private static final String[] ROTATION = {"Point d'accord", "Film Action", "En fon",
            "Film Afrique", "URHC Chants", "Film Chine", "Prédications LMTV", "Film IA", "Vidéos françaises",
            "Film Afrique", "En fon", "Film Action", "URHC TV", "Film", "Musique chrétienne", "Film Chine",
            "Vidéos Chine et IA", "Film Afrique", "Vidéos chrétiennes", "Film IA"};

    /** Genres que l'utilisateur peut cocher pour TV Célestin (noms utilisés par la rotation). */
    static final String[] GENRES = {"Point d'accord", "Prédications LMTV", "Vidéos chrétiennes",
            "Musique chrétienne", "URHC TV", "URHC Chants", "En fon", "Film Action", "Film Afrique",
            "Film Chine", "Film IA", "Film", "Vidéos Chine et IA", "Vidéos françaises"};

    /** Genres décochés. Vide au départ : tout est diffusé. */
    static Set<String> exclus(Context c) {
        return new HashSet<>(c.getSharedPreferences("celestin", 0)
                .getStringSet("genres_exclus", new HashSet<String>()));
    }

    /** Groupe d'une vidéo dans la rotation, ou null si sa durée ne convient pas. */
    private static String groupe(JSONObject v) {
        String c = v.optString("c");
        int d = v.optInt("d");
        if (d > 4 * 3600 || d < 150) return null;        // moins de 2 min 30 : « shorts »
        String unique = unique(v);
        if (unique != null) return unique;
        switch (c) {
            case "Musique chrétienne":
            case "Vidéos chrétiennes":
            case "URHC Chants":
            case "URHC TV":
            case "En fon":
            case "Vidéos françaises":
                return c;
            case "Action":
                return d >= 50 * 60 ? "Film Action" : null;
            case "Nigeria":
            case "Ghana":
            case "Burkina":
            case "Côte d'Ivoire":
            case "Gabon":
            case "Sénégal":
            case "Cameroun":
            case "Bénin":
            case "Togo":
                return d >= 50 * 60 ? "Film Afrique" : null;
            case "Chine":
            case "IA":
                if (d >= 50 * 60) return "Film " + c;
                return d >= 5 * 60 ? "Vidéos Chine et IA" : null;
            default:
                return d >= 50 * 60 ? "Film" : null;
        }
    }

    /** Émissions limitées à une seule diffusion par jour, ou null. */
    private static String unique(JSONObject o) {
        String titre = o.optString("titre").toLowerCase(Locale.ROOT).replace('’', '\'');
        String c = o.optString("c");
        if (c.equals("Point d'accord") || titre.contains("point d'accord")) return "Point d'accord";
        return c.equals("Prédications LMTV") ? c : null;
    }

    /** Remplit la journée en alternant les catégories, sans jamais reprogrammer une vidéo. */
    static void completer(Context c) {
        SharedPreferences regles = c.getSharedPreferences("planning", 0);
        if (!regles.getBoolean("regles2", false)) {      // ancienne grille : on refait la suite
            if (c.getSharedPreferences("celestin", 0).getBoolean("auto", true)) liberer(c);
            regles.edit().putBoolean("regles2", true).apply();
        }
        List<JSONObject> l = tout(c);
        Set<String> pris = new HashSet<>(), dejaAujourdHui = new HashSet<>();
        String aujourdHui = jour(System.currentTimeMillis());
        int duJour = 0;
        for (JSONObject o : l) {
            pris.add(o.optString("id"));
            if (!jour(o.optLong("h")).equals(aujourdHui)) continue;
            duJour++;
            if (unique(o) != null) dejaAujourdHui.add(unique(o));
        }
        Calendar minuit = Calendar.getInstance();
        minuit.add(Calendar.DAY_OF_MONTH, 1);
        minuit.set(Calendar.HOUR_OF_DAY, 0);
        minuit.set(Calendar.MINUTE, 0);
        minuit.set(Calendar.SECOND, 0);
        long t = libreApres(l);
        if (t >= minuit.getTimeInMillis()) return;

        Map<String, List<JSONObject>> reserve = new HashMap<>();
        List<JSONObject> videos = videos(c);
        Set<String> exclus = exclus(c);
        for (int passe = 0; passe < 2; passe++)                 // nouveautés d'abord
            for (JSONObject v : videos) {
                String g = groupe(v);
                if (g == null || exclus.contains(g) || v.optBoolean("n") != (passe == 0) || pris.contains(v.optString("id"))) continue;
                if (!reserve.containsKey(g)) reserve.put(g, new ArrayList<>());
                reserve.get(g).add(v);
            }

        for (List<JSONObject> r : reserve.values())              // français et fon d'abord
            Collections.sort(r, (x, y) -> Boolean.compare(y.optBoolean("fr"), x.optBoolean("fr")));

        boolean change = false;
        int vides = 0;
        for (int tour = duJour; t < minuit.getTimeInMillis() && vides < ROTATION.length; tour++) {
            String g = ROTATION[tour % ROTATION.length];
            List<JSONObject> r = reserve.get(g);
            if (dejaAujourdHui.contains(g)) r = null;                 // une seule fois par jour
            boolean chants = g.equals("Musique chrétienne") || g.equals("URHC Chants");
            int combien = chants ? 4 : 1;                             // quelques chants à la suite
            boolean ajoute = false;
            while (combien-- > 0 && r != null && !r.isEmpty() && t < minuit.getTimeInMillis()) {
                JSONObject v = r.remove(0);
                if (!pris.add(v.optString("id"))) continue;
                try {
                    l.add(entree(v, t));
                    t += v.optInt("d") * 1000L;
                    change = ajoute = true;
                    if (unique(v) != null) dejaAujourdHui.add(g);
                } catch (Exception ignore) { }
            }
            vides = ajoute ? 0 : vides + 1;
        }
        if (change) sauver(c, l);
    }

    /** Retire les films pas encore commencés (ils redeviennent disponibles). */
    static void liberer(Context c) {
        List<JSONObject> garde = new ArrayList<>();
        long t = System.currentTimeMillis();
        for (JSONObject o : tout(c)) if (o.optLong("h") <= t) garde.add(o);
        sauver(c, garde);
    }

    /** Programme choisi à la main. Renvoie le nombre de films refusés car déjà diffusés. */
    static int choisir(Context c, Iterable<String> ids) {
        liberer(c);
        List<JSONObject> l = tout(c), videos = videos(c);
        Set<String> pris = new HashSet<>();
        for (JSONObject o : l) pris.add(o.optString("id"));
        long t = libreApres(l);
        int refuses = 0;
        for (String id : ids) {
            if (!pris.add(id)) { refuses++; continue; }
            for (JSONObject v : videos)
                if (id.equals(v.optString("id"))) {
                    try {
                        JSONObject e = entree(v, t);
                        l.add(e);
                        t = fin(e);
                    } catch (Exception ignore) { }
                    break;
                }
        }
        sauver(c, l);
        return refuses;
    }

    /** La vidéo est finie (ou illisible) avant l'heure : les suivantes sont avancées. */
    static void terminer(Context c, String id) {
        List<JSONObject> l = tout(c);
        long t = System.currentTimeMillis();
        boolean apres = false;
        try {
            for (JSONObject o : l) {
                if (apres) {
                    o.put("h", t);
                    t = fin(o);
                } else if (o.optString("id").equals(id)) {
                    o.put("d", Math.max(0, (t - o.optLong("h")) / 1000));
                    apres = true;
                }
            }
        } catch (Exception ignore) { }
        sauver(c, l);
    }
}
