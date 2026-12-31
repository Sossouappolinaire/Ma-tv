package com.example.matv;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Programme : on coche des vidéos (l'ordre des coches = ordre de passage), puis on valide. */
public class ProgrammeActivity extends Activity {


    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        SharedPreferences prog = getSharedPreferences("celestin", MODE_PRIVATE);
        List<String> ids = new ArrayList<>(), titres = new ArrayList<>();
        Map<String, String> choix = new LinkedHashMap<>();
        try {
            JSONArray a = new JSONArray(getSharedPreferences("youtube", MODE_PRIVATE).getString("videos", "[]"));
            for (int i = 0; i < a.length(); i++) {
                ids.add(a.getJSONObject(i).getString("id"));
                titres.add(a.getJSONObject(i).getString("titre"));
            }
            JSONArray p = new JSONArray(prog.getString("programme", "[]"));
            for (int i = 0; i < p.length(); i++)
                choix.put(p.getJSONObject(i).getString("id"), p.getJSONObject(i).getString("titre"));
        } catch (Exception ignore) { }
        choix.keySet().retainAll(ids);

        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setFitsSystemWindows(true);

        ListView liste = new ListView(this);
        liste.setChoiceMode(ListView.CHOICE_MODE_MULTIPLE);
        liste.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_list_item_multiple_choice, titres));
        for (int i = 0; i < ids.size(); i++) liste.setItemChecked(i, choix.containsKey(ids.get(i)));
        liste.setOnItemClickListener((p, v, pos, id) -> {
            if (liste.isItemChecked(pos)) choix.put(ids.get(pos), titres.get(pos));
            else choix.remove(ids.get(pos));
        });

        Button valider = Ui.bouton(this, "✅ Valider le programme", Ui.VIOLET);
        valider.setOnClickListener(v -> {
            if (choix.isEmpty()) {
                Toast.makeText(this, "Cochez au moins une vidéo.", Toast.LENGTH_LONG).show();
                return;
            }
            try {
                JSONArray a = new JSONArray();
                for (Map.Entry<String, String> e : choix.entrySet())
                    a.put(new JSONObject().put("id", e.getKey()).put("titre", e.getValue()));
                prog.edit().putString("programme", a.toString()).putBoolean("auto", false).apply();
                int refuses = Planning.choisir(this, choix.keySet());
                if (refuses > 0)
                    Toast.makeText(this, refuses + " film(s) déjà diffusé(s), non reprogrammé(s).", Toast.LENGTH_LONG).show();
                startActivity(new Intent(this, CelestinActivity.class));
                finish();
            } catch (Exception e) {
                Toast.makeText(this, "Enregistrement impossible.", Toast.LENGTH_LONG).show();
            }
        });

        page.addView(Ui.retour(this));
        page.addView(Ui.texte(this, ids.isEmpty() ? "Importez d'abord vos vidéos dans « YouTube », puis « Mes films »."
                : "Cochez les vidéos du programme", 18, Ui.TXT, true));
        page.addView(liste, new LinearLayout.LayoutParams(-1, 0, 1));
        page.addView(valider);
        Button auto = Ui.bouton(this, "🔄 Programme automatique", Ui.TXT);
        auto.setOnClickListener(v -> {
            prog.edit().putBoolean("auto", true).apply();
            Planning.liberer(this);
            startActivity(new Intent(this, CelestinActivity.class));
            finish();
        });
        page.addView(auto);
        Button dates = Ui.bouton(this, "📅 Voir les programmes par date", Ui.TXT);
        dates.setOnClickListener(v -> historique());
        page.addView(dates);
        setContentView(page);
    }

    private void historique() {
        Map<String, StringBuilder> jours = new LinkedHashMap<>();
        for (JSONObject o : Planning.tout(this)) {
            String j = Planning.jour(o.optLong("h"));
            if (!jours.containsKey(j)) jours.put(j, new StringBuilder());
            jours.get(j).append(Planning.heure(o.optLong("h"))).append("  ").append(o.optString("titre")).append("\n\n");
        }
        if (jours.isEmpty()) {
            android.widget.Toast.makeText(this, "Aucun programme enregistré.", android.widget.Toast.LENGTH_SHORT).show();
            return;
        }
        List<String> dates = new ArrayList<>(jours.keySet());
        Collections.reverse(dates);
        new android.app.AlertDialog.Builder(this)
                .setTitle("Programmes par date")
                .setItems(dates.toArray(new String[0]), (d, i) -> new android.app.AlertDialog.Builder(this)
                        .setTitle(dates.get(i))
                        .setMessage(jours.get(dates.get(i)))
                        .setPositiveButton("← Retour", (x, y) -> historique())
                        .show())
                .setNegativeButton("Fermer", null)
                .show();
    }
}
