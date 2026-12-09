package com.lucicorp.payverify.api;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.security.crypto.EncryptedSharedPreferences;
import androidx.security.crypto.MasterKey;

/** Keeps LuciCorp credentials and session cookies in Keystore-backed storage. */
public final class SettingsStore {

    private static final String FILE_NAME = "lucipay_secure_prefs";

    private static final String KEY_BASE_URL = "base_url";
    private static final String KEY_USERNAME = "username";
    private static final String KEY_PASSWORD = "password";
    private static final String KEY_SYNC_MINUTES = "sync_minutes";
    private static final String KEY_SESSION_COOKIE = "session_cookie";
    private static final String KEY_CSRF = "csrf_token";
    private static final String KEY_SESSION_EXPIRES = "session_expires_at";
    private static final String KEY_LAST_SYNC_STATUS = "last_sync_status";
    private static final String KEY_LAST_SYNC_MILLIS = "last_sync_millis";

    private final SharedPreferences prefs;

    public SettingsStore(Context context) {
        Context app = context.getApplicationContext();
        try {
            MasterKey masterKey = new MasterKey.Builder(app)
                    .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                    .build();
            prefs = EncryptedSharedPreferences.create(
                    app,
                    FILE_NAME,
                    masterKey,
                    EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                    EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM);
        } catch (Exception exc) {
            throw new IllegalStateException("Unable to open secure settings", exc);
        }
    }

    public String getBaseUrl() {
        String value = prefs.getString(KEY_BASE_URL, "");
        if (value == null) {
            return "";
        }
        value = value.trim();
        while (value.endsWith("/")) {
            value = value.substring(0, value.length() - 1);
        }
        if (!value.isEmpty() && !value.startsWith("http://") && !value.startsWith("https://")) {
            value = "http://" + value;
        }
        return value;
    }

    public void setBaseUrl(String value) {
        prefs.edit().putString(KEY_BASE_URL, value == null ? "" : value.trim()).apply();
    }

    public String getUsername() {
        return value(KEY_USERNAME);
    }

    public void setUsername(String value) {
        put(KEY_USERNAME, value);
    }

    public String getPassword() {
        return value(KEY_PASSWORD);
    }

    public void setPassword(String value) {
        put(KEY_PASSWORD, value);
    }

    public int getSyncMinutes() {
        int minutes;
        try {
            minutes = Integer.parseInt(value(KEY_SYNC_MINUTES));
        } catch (NumberFormatException exc) {
            minutes = 15;
        }
        return Math.min(1440, Math.max(1, minutes));
    }

    public void setSyncMinutes(int minutes) {
        put(KEY_SYNC_MINUTES, Integer.toString(minutes));
    }

    public String getSessionCookie() {
        return value(KEY_SESSION_COOKIE);
    }

    public void setSessionCookie(String value) {
        put(KEY_SESSION_COOKIE, value);
    }

    public String getCsrfToken() {
        return value(KEY_CSRF);
    }

    public void setCsrfToken(String value) {
        put(KEY_CSRF, value);
    }

    public long getSessionExpiresAt() {
        return prefs.getLong(KEY_SESSION_EXPIRES, 0L);
    }

    public void setSessionExpiresAt(long millis) {
        prefs.edit().putLong(KEY_SESSION_EXPIRES, millis).apply();
    }

    public String getLastSyncStatus() {
        return value(KEY_LAST_SYNC_STATUS);
    }

    public void setLastSyncStatus(String value) {
        put(KEY_LAST_SYNC_STATUS, value);
    }

    public long getLastSyncMillis() {
        return prefs.getLong(KEY_LAST_SYNC_MILLIS, 0L);
    }

    public void setLastSyncMillis(long millis) {
        prefs.edit().putLong(KEY_LAST_SYNC_MILLIS, millis).apply();
    }

    public boolean isConfigured() {
        return !getBaseUrl().isEmpty()
                && !getUsername().isEmpty()
                && !getPassword().isEmpty();
    }

    public void clearSession() {
        prefs.edit()
                .remove(KEY_SESSION_COOKIE)
                .remove(KEY_CSRF)
                .remove(KEY_SESSION_EXPIRES)
                .apply();
    }

    private String value(String key) {
        String stored = prefs.getString(key, "");
        return stored == null ? "" : stored;
    }

    private void put(String key, String value) {
        prefs.edit().putString(key, value == null ? "" : value).apply();
    }
}
