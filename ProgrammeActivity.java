package com.example.matv;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Programme : on coche des vidéos (l'ordre des coches = ordre de passage), puis on valide. */
public class ProgrammeActivity extends Activity {

    static final String PUB = "Si tu as besoin de gravier et que tu es à Parakou, appelle ce numéro : +229 97 80 88 85";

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

        EditText pub = new EditText(this);
        pub.setHint("Publications (une par ligne)");
        pub.setMaxLines(3);
        pub.setText(prog.getString("pub", PUB));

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
                prog.edit().putString("programme", a.toString()).putString("pub", pub.getText().toString().trim()).putBoolean("auto", false).apply();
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
        page.addView(Ui.texte(this, ids.isEmpty() ? "Importez d'abord vos vidéos dans « Films YouTube »."
                : "Cochez les vidéos du programme", 18, Ui.TXT, true));
        page.addView(liste, new LinearLayout.LayoutParams(-1, 0, 1));
        page.addView(pub);
        page.addView(valider);
        Button auto = Ui.bouton(this, "🔄 Programme automatique", Ui.TXT);
        auto.setOnClickListener(v -> {
            prog.edit().putBoolean("auto", true).putString("pub", pub.getText().toString().trim()).apply();
            Planning.liberer(this);
            startActivity(new Intent(this, CelestinActivity.class));
            finish();
        });
        page.addView(auto);
        setContentView(page);
    }
}
