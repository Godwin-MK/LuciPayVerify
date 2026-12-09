package com.lucicorp.payverify.ui;

import android.os.Bundle;
import android.text.InputType;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.lucicorp.payverify.R;
import com.lucicorp.payverify.api.LuciCorpApi;
import com.lucicorp.payverify.api.SettingsStore;
import com.lucicorp.payverify.sync.SyncManager;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Screen for configuring the LuciCorp API connection stored in encrypted prefs. */
public class SettingsActivity extends AppCompatActivity {

    private final ExecutorService executor = Executors.newSingleThreadExecutor();

    private SettingsStore settings;
    private EditText baseUrlInput;
    private EditText usernameInput;
    private EditText passwordInput;
    private EditText syncMinutesInput;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_settings);

        androidx.appcompat.widget.Toolbar toolbar = findViewById(R.id.settingsToolbar);
        setSupportActionBar(toolbar);
        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        }

        settings = new SettingsStore(this);
        baseUrlInput = findViewById(R.id.baseUrlInput);
        usernameInput = findViewById(R.id.usernameInput);
        passwordInput = findViewById(R.id.passwordInput);
        syncMinutesInput = findViewById(R.id.syncMinutesInput);

        baseUrlInput.setText(settings.getBaseUrl());
        usernameInput.setText(settings.getUsername());
        syncMinutesInput.setText(Integer.toString(settings.getSyncMinutes()));

        ((CheckBox) findViewById(R.id.showPasswordCheckBox)).setOnCheckedChangeListener(
                (button, checked) -> {
                    int type = InputType.TYPE_CLASS_TEXT
                            | (checked ? InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
                            : InputType.TYPE_TEXT_VARIATION_PASSWORD);
                    passwordInput.setInputType(type);
                    passwordInput.setSelection(passwordInput.length());
                });

        findViewById(R.id.saveButton).setOnClickListener(v -> save(false));
        findViewById(R.id.testButton).setOnClickListener(v -> save(true));
    }

    private void save(boolean testAfterwards) {
        String baseUrl = baseUrlInput.getText().toString().trim();
        String username = usernameInput.getText().toString().trim();
        String password = passwordInput.getText().toString();
        int minutes;
        try {
            minutes = Integer.parseInt(syncMinutesInput.getText().toString().trim());
        } catch (NumberFormatException exc) {
            minutes = -1;
        }
        if (baseUrl.isEmpty() || username.isEmpty() || password.isEmpty()
                || minutes < 1 || minutes > 1440) {
            Toast.makeText(this, R.string.invalid_settings, Toast.LENGTH_LONG).show();
            return;
        }

        settings.setBaseUrl(baseUrl);
        settings.setUsername(username);
        settings.setPassword(password);
        settings.setSyncMinutes(minutes);
        settings.clearSession();

        SyncManager.get(this).restart();
        if (!testAfterwards) {
            Toast.makeText(this, R.string.settings_saved, Toast.LENGTH_SHORT).show();
            return;
        }

        Toast.makeText(this, R.string.settings_saved, Toast.LENGTH_SHORT).show();
        executor.execute(() -> {
            try {
                String user = new LuciCorpApi(settings).testConnection();
                runOnUiThread(() -> Toast.makeText(
                        this, getString(R.string.connection_ok, user), Toast.LENGTH_LONG).show());
            } catch (Exception exc) {
                String message = exc.getMessage() == null ? exc.getClass().getSimpleName() : exc.getMessage();
                runOnUiThread(() -> Toast.makeText(
                        this, getString(R.string.connection_failed, message), Toast.LENGTH_LONG).show());
            }
        });
    }

    @Override
    public boolean onSupportNavigateUp() {
        finish();
        return true;
    }

    @Override
    protected void onDestroy() {
        executor.shutdownNow();
        super.onDestroy();
    }
}
