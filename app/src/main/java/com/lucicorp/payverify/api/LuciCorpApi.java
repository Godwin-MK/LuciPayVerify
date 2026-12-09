package com.lucicorp.payverify.api;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/** Minimal Java client for the LuciCorp FastAPI endpoints used by this app. */
public final class LuciCorpApi {

    private static final int TIMEOUT_MS = 15_000;
    private static final String SESSION_COOKIE = "pharmacore_session";
    private static final String CSRF_COOKIE = "pharmacore_csrf";

    private final SettingsStore settings;

    public LuciCorpApi(SettingsStore settings) {
        this.settings = settings;
    }

    public String testConnection() throws ApiException {
        JSONObject me = jsonObject(request("/auth/me", "GET", null));
        JSONObject user = me.optJSONObject("user");
        if (user != null && !user.optString("username", "").isEmpty()) {
            return user.optString("username");
        }
        return settings.getUsername();
    }

    public List<ExpectedPayment> getExpectedPayments() throws ApiException {
        List<ExpectedPayment> result = new ArrayList<>();
        int skip = 0;
        try {
            for (int page = 0; page < 100; page++) {
                JSONObject payload = jsonObject(request(
                        "/payments/expected?status=PENDING&method=MOBILE_MONEY&limit=200&skip="
                                + skip, "GET", null));
                JSONArray items = payload.optJSONArray("items");
                if (items == null || items.length() == 0) {
                    break;
                }
                for (int i = 0; i < items.length(); i++) {
                    result.add(new ExpectedPayment(items.getJSONObject(i)));
                }
                skip += items.length();
                if (skip >= payload.optInt("count", skip)) {
                    break;
                }
            }
        } catch (JSONException exc) {
            throw new ApiException("Invalid expected payments response", 0);
        }
        return result;
    }

    public VerificationResult verify(String transactionId,
                                     String amount,
                                     String payerPhoneMasked,
                                     String expectedReference) throws ApiException {
        JSONObject body = new JSONObject();
        try {
            body.put("transaction_id", transactionId);
            body.put("amount", amount);
            body.put("payer_phone_masked", payerPhoneMasked);
            body.put("expected_reference", expectedReference);
        } catch (Exception exc) {
            throw new ApiException("Unable to build verification request", 0);
        }
        return new VerificationResult(jsonObject(
                request("/payments/verify", "POST", body.toString())));
    }

    private static JSONObject jsonObject(String raw) throws ApiException {
        try {
            return new JSONObject(raw);
        } catch (JSONException exc) {
            throw new ApiException("Invalid JSON response from LuciCorp", 0);
        }
    }

    private String request(String path, String method, String body) throws ApiException {
        ensureLoggedIn();
        try {
            return requestOnce(path, method, body);
        } catch (ApiException exc) {
            if (exc.statusCode != 401) {
                throw exc;
            }
            settings.clearSession();
            ensureLoggedIn();
            return requestOnce(path, method, body);
        }
    }

    private String requestOnce(String path, String method, String body) throws ApiException {
        RawResponse response = raw(
                path,
                method,
                body,
                settings.getSessionCookie(),
                settings.getCsrfToken(),
                !isSafe(method));
        if (response.code >= 200 && response.code < 300) {
            return response.body;
        }
        throw new ApiException(errorDetail(response.body, response.code), response.code);
    }

    private void ensureLoggedIn() throws ApiException {
        if (settings.getBaseUrl().isEmpty()) {
            throw new ApiException("API base URL is not configured");
        }
        if (!settings.getSessionCookie().isEmpty()
                && settings.getSessionExpiresAt() > System.currentTimeMillis() + 30_000L) {
            return;
        }
        login();
    }

    private void login() throws ApiException {
        RawResponse preflight = raw("/config", "GET", null, null, null, false);
        if (preflight.code < 200 || preflight.code >= 300) {
            throw new ApiException(errorDetail(preflight.body, preflight.code), preflight.code);
        }
        String preflightCsrf = preflight.cookies.get(CSRF_COOKIE);
        if (preflightCsrf == null || preflightCsrf.isEmpty()) {
            throw new ApiException("LuciCorp did not return a CSRF cookie", 0);
        }

        JSONObject body = new JSONObject();
        try {
            body.put("username", settings.getUsername());
            body.put("password", settings.getPassword());
        } catch (Exception exc) {
            throw new ApiException("Unable to build login request", 0);
        }
        RawResponse login = raw("/auth/login", "POST", body.toString(), null, preflightCsrf, true);
        if (login.code < 200 || login.code >= 300) {
            throw new ApiException(errorDetail(login.body, login.code), login.code);
        }

        String session = login.cookies.get(SESSION_COOKIE);
        String csrf;
        String expiresAt;
        try {
            JSONObject json = new JSONObject(login.body);
            csrf = json.optString("csrf_token", "");
            expiresAt = json.optString("expires_at", "");
        } catch (Exception exc) {
            throw new ApiException("Invalid login response", 0);
        }
        if (session == null || session.isEmpty() || csrf.isEmpty()) {
            throw new ApiException("Login did not return session credentials", 0);
        }
        settings.setSessionCookie(session);
        settings.setCsrfToken(csrf);
        settings.setSessionExpiresAt(parseExpiry(expiresAt));
    }

    private RawResponse raw(String path,
                            String method,
                            String body,
                            String session,
                            String csrf,
                            boolean sendCsrfHeader) throws ApiException {
        HttpURLConnection connection = null;
        try {
            URL url = new URL(settings.getBaseUrl() + path);
            connection = (HttpURLConnection) url.openConnection();
            connection.setRequestMethod(method);
            connection.setConnectTimeout(TIMEOUT_MS);
            connection.setReadTimeout(TIMEOUT_MS);
            connection.setRequestProperty("Accept", "application/json");
            connection.setRequestProperty("X-Request-ID", UUID.randomUUID().toString());
            if (body != null) {
                connection.setRequestProperty("Content-Type", "application/json; charset=utf-8");
            }

            List<String> cookieParts = new ArrayList<>();
            if (session != null && !session.isEmpty()) {
                cookieParts.add(SESSION_COOKIE + "=" + session);
            }
            if (csrf != null && !csrf.isEmpty()) {
                cookieParts.add(CSRF_COOKIE + "=" + csrf);
            }
            if (!cookieParts.isEmpty()) {
                connection.setRequestProperty("Cookie", String.join("; ", cookieParts));
            }
            if (sendCsrfHeader && csrf != null && !csrf.isEmpty()) {
                connection.setRequestProperty("X-CSRF-Token", csrf);
            }

            if (body != null) {
                connection.setDoOutput(true);
                OutputStream output = connection.getOutputStream();
                try {
                    output.write(body.getBytes(StandardCharsets.UTF_8));
                } finally {
                    output.close();
                }
            }

            int code = connection.getResponseCode();
            String responseBody = readBody(connection);
            return new RawResponse(code, responseBody, cookies(connection));
        } catch (IOException exc) {
            throw new ApiException("Network error: " + exc.getMessage(), 0);
        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }
    }

    private static boolean isSafe(String method) {
        String upper = method.toUpperCase(Locale.US);
        return "GET".equals(upper) || "HEAD".equals(upper) || "OPTIONS".equals(upper);
    }

    private static String readBody(HttpURLConnection connection) throws IOException {
        InputStream stream = connection.getErrorStream();
        if (stream == null) {
            stream = connection.getInputStream();
        }
        if (stream == null) {
            return "";
        }
        StringBuilder text = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(stream, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                text.append(line);
            }
        }
        return text.toString();
    }

    private static Map<String, String> cookies(HttpURLConnection connection) {
        Map<String, String> result = new HashMap<>();
        Map<String, List<String>> headers = connection.getHeaderFields();
        for (Map.Entry<String, List<String>> entry : headers.entrySet()) {
            if (entry.getKey() == null || !"Set-Cookie".equalsIgnoreCase(entry.getKey())) {
                continue;
            }
            for (String header : entry.getValue()) {
                String pair = header.split(";", 2)[0].trim();
                int separator = pair.indexOf('=');
                if (separator > 0) {
                    result.put(pair.substring(0, separator).trim(), pair.substring(separator + 1).trim());
                }
            }
        }
        return result;
    }

    private static String errorDetail(String body, int code) {
        if (body != null && !body.isEmpty()) {
            try {
                String detail = new JSONObject(body).optString("detail", "");
                if (!detail.isEmpty()) {
                    return detail;
                }
            } catch (Exception ignored) {
                // Fall through to the generic HTTP message.
            }
        }
        return "HTTP " + code;
    }

    private static long parseExpiry(String value) {
        long fallback = System.currentTimeMillis() + 12L * 60L * 60L * 1000L;
        if (value == null || value.isEmpty()) {
            return fallback;
        }
        try {
            return OffsetDateTime.parse(value).toInstant().toEpochMilli();
        } catch (Exception ignored) {
            return fallback;
        }
    }

    private static final class RawResponse {
        final int code;
        final String body;
        final Map<String, String> cookies;

        RawResponse(int code, String body, Map<String, String> cookies) {
            this.code = code;
            this.body = body;
            this.cookies = cookies;
        }
    }
}
