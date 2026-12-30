package com.example.matv;

import android.app.Activity;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

public class SettingsActivity extends Activity {

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setFitsSystemWindows(true);
        root.setPadding(24, 24, 24, 24);

        TextView help = new TextView(this);
        help.setText("Liens de vos playlists M3U autorisées (un par ligne) :");

        EditText input = new EditText(this);
        input.setInputType(InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_VARIATION_URI
                | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        input.setMinLines(5);
        input.setGravity(Gravity.TOP);
        input.setHint("https://exemple.com/playlist.m3u");
        input.setText(getSharedPreferences("matv", MODE_PRIVATE).getString("sources", ""));

        Button save = Ui.bouton(this, "💾 Enregistrer et importer", Ui.VIOLET);
        save.setOnClickListener(v -> {
            getSharedPreferences("matv", MODE_PRIVATE).edit()
                    .putString("sources", input.getText().toString().trim())
                    .apply();
            android.widget.Toast.makeText(this, "✅ Enregistré", android.widget.Toast.LENGTH_SHORT).show();
            finish();
        });

        root.addView(help);
        root.addView(input);
        root.addView(save);
        setContentView(root);
    }
}
