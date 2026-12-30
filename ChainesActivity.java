package com.example.matv;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.Spinner;
import android.widget.TextView;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class ChainesActivity extends Activity {

    private static final String ALL = "Toutes les catégories";

    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final List<M3uParser.Channel> channels = new ArrayList<>();
    private final List<M3uParser.Channel> shown = new ArrayList<>();
    private final List<String> names = new ArrayList<>();
    private ArrayAdapter<String> adapter;
    private Spinner categories;
    private EditText search;
    private TextView status;
    private Button reload;
    private String loadedSources;
    private int generation;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setFitsSystemWindows(true);
        root.setPadding(24, 24, 24, 24);

        Button settings = Ui.bouton(this, "⚙ Paramètres", Ui.TXT);
        settings.setOnClickListener(v -> startActivity(new Intent(this, SettingsActivity.class)));
        reload = Ui.bouton(this, "🔄 Actualiser", Ui.VIOLET);
        reload.setOnClickListener(v -> load());
        LinearLayout bar = new LinearLayout(this);
        bar.addView(settings, new LinearLayout.LayoutParams(0, -2, 1));
        bar.addView(reload, new LinearLayout.LayoutParams(0, -2, 1));

        search = new EditText(this);
        search.setHint("Rechercher une chaîne");
        search.setSingleLine();
        search.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            public void onTextChanged(CharSequence s, int a, int b, int c) { filter(); }
            public void afterTextChanged(Editable s) {}
        });

        categories = new Spinner(this);
        categories.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            public void onItemSelected(AdapterView<?> p, View v, int pos, long id) { filter(); }
            public void onNothingSelected(AdapterView<?> p) {}
        });

        status = new TextView(this);
        ListView list = new ListView(this);
        adapter = new ArrayAdapter<>(this, android.R.layout.simple_list_item_1, names);
        list.setAdapter(adapter);
        list.setOnItemClickListener((p, v, pos, id) -> {
            M3uParser.Channel c = shown.get(pos);
            startActivity(new Intent(this, PlayerActivity.class)
                    .putExtra("url", c.url)
                    .putExtra("name", c.name));
        });

        root.addView(Ui.retour(this));
        root.addView(bar);
        root.addView(search);
        root.addView(categories);
        root.addView(status);
        root.addView(list, new LinearLayout.LayoutParams(-1, 0, 1));
        setContentView(root);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (!sources().equals(loadedSources)) load();
    }

    @Override
    protected void onDestroy() {
        executor.shutdownNow();
        super.onDestroy();
    }

    private String sources() {
        return getSharedPreferences("matv", MODE_PRIVATE).getString("sources", "");
    }

    private void load() {
        final String sources = sources();
        final int current = ++generation;
        loadedSources = sources;
        channels.clear();
        updateCategories();
        if (sources.trim().isEmpty()) {
            Ui.libre(reload);
            status.setText("Ajoutez une playlist dans Paramètres.");
            return;
        }
        status.setText("Chargement...");
        Ui.occupe(reload, "Chargement…");
        executor.execute(() -> {
            List<M3uParser.Channel> result = new ArrayList<>();
            int errors = 0;
            for (String link : sources.split("\\s+")) {
                if (link.isEmpty()) continue;
                HttpURLConnection http = null;
                try {
                    http = (HttpURLConnection) new URL(link).openConnection();
                    http.setConnectTimeout(15000);
                    http.setReadTimeout(30000);
                    if (http.getResponseCode() != 200) throw new Exception("HTTP");
                    try (BufferedReader r = new BufferedReader(new InputStreamReader(
                            http.getInputStream(), StandardCharsets.UTF_8))) {
                        result.addAll(M3uParser.parse(r));
                    }
                } catch (Exception e) {
                    errors++;
                } finally {
                    if (http != null) http.disconnect();
                }
            }
            final int failed = errors;
            runOnUiThread(() -> {
                if (current != generation || isDestroyed()) return;
                Ui.libre(reload);
                channels.addAll(result);
                updateCategories();
                status.setText(result.size() + " chaînes"
                        + (failed > 0 ? " - " + failed + " lien(s) en erreur" : ""));
            });
        });
    }

    private void updateCategories() {
        TreeSet<String> groups = new TreeSet<>();
        for (M3uParser.Channel c : channels) groups.add(c.group);
        List<String> items = new ArrayList<>();
        items.add(ALL);
        items.addAll(groups);
        ArrayAdapter<String> a = new ArrayAdapter<>(this,
                android.R.layout.simple_spinner_item, items);
        a.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        categories.setAdapter(a);
        filter();
    }

    private void filter() {
        if (adapter == null) return;
        String query = search.getText().toString().toLowerCase();
        Object selected = categories.getSelectedItem();
        String group = selected == null ? ALL : selected.toString();
        shown.clear();
        names.clear();
        for (M3uParser.Channel c : channels) {
            if ((group.equals(ALL) || group.equals(c.group))
                    && c.name.toLowerCase().contains(query)) {
                shown.add(c);
                names.add(c.name);
            }
        }
        adapter.notifyDataSetChanged();
    }
}
