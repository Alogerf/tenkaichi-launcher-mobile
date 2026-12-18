package net.kdt.pojavlaunch.tenkaichi;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

public final class TenkaichiCloudAuth {
    private static final int TIMEOUT_MS = 10000;

    public static final class CloudAuthException extends Exception {
        public final int status;

        public CloudAuthException(String message, int status) {
            super(message);
            this.status = status;
        }
    }

    public static final class AuthResult {
        public String id = "";
        public String username = "";
        public String uuid = "";
        public String token = "";
        public boolean hasEmail = false;
        public boolean twoFactorEnabled = false;
        public boolean requires2fa = false;
        public String challengeId = "";
        public String maskedEmail = "";
    }

    public static final class SecurityStatus {
        public boolean hasEmail = false;
        public String maskedEmail = "";
        public boolean twoFactorEnabled = false;
    }

    public static final class SimpleResult {
        public boolean ok = false;
        public String message = "";
        public String maskedEmail = "";
        public boolean twoFactorEnabled = false;
    }

    private TenkaichiCloudAuth() {}

    private static JSONObject postJson(String endpoint, JSONObject body) throws Exception {
        String base = TenkaichiConfig.AUTH_API_URL.trim();
        while (base.endsWith("/")) base = base.substring(0, base.length() - 1);
        URL url = new URL(base + endpoint);
        HttpURLConnection conn = (HttpURLConnection) url.openConnection();
        conn.setRequestMethod("POST");
        conn.setConnectTimeout(TIMEOUT_MS);
        conn.setReadTimeout(TIMEOUT_MS);
        conn.setDoOutput(true);
        conn.setRequestProperty("Content-Type", "application/json; charset=UTF-8");
        conn.setRequestProperty("Accept", "application/json");

        byte[] payload = body.toString().getBytes(StandardCharsets.UTF_8);
        try (OutputStream os = conn.getOutputStream()) {
            os.write(payload);
        }

        int status = conn.getResponseCode();
        InputStream is = status >= 200 && status < 300 ? conn.getInputStream() : conn.getErrorStream();
        String raw = readAll(is);
        conn.disconnect();

        JSONObject json;
        try {
            json = raw.isEmpty() ? new JSONObject() : new JSONObject(raw);
        } catch (Exception e) {
            json = new JSONObject();
        }

        if (status < 200 || status >= 300) {
            String err = json.optString("error", "Falha na autenticação (" + status + ").");
            throw new CloudAuthException(err, status);
        }
        return json;
    }

    private static String readAll(InputStream is) throws Exception {
        if (is == null) return "";
        try (InputStream in = is; ByteArrayOutputStream bos = new ByteArrayOutputStream()) {
            byte[] buf = new byte[2048];
            int n;
            while ((n = in.read(buf)) > 0) {
                bos.write(buf, 0, n);
            }
            return new String(bos.toByteArray(), StandardCharsets.UTF_8);
        }
    }

    private static AuthResult parseAuthResult(JSONObject data, boolean defaultEmail) throws CloudAuthException {
        AuthResult r = new AuthResult();
        r.id = data.optString("id", "");
        r.username = data.optString("username", "");
        r.uuid = data.optString("uuid", "");
        r.token = data.optString("token", "");
        if (r.username.isEmpty() || r.uuid.isEmpty() || r.token.isEmpty() || r.id.isEmpty()) {
            throw new CloudAuthException("Resposta inválida do servidor de autenticação.", 502);
        }
        r.hasEmail = data.has("hasEmail") ? data.optBoolean("hasEmail", defaultEmail) : defaultEmail;
        r.twoFactorEnabled = data.optBoolean("twoFactorEnabled", false);
        r.maskedEmail = data.optString("maskedEmail", "");
        return r;
    }

    public static AuthResult register(String username, String password, String email) throws Exception {
        JSONObject body = new JSONObject();
        body.put("username", username.trim());
        body.put("password", password);
        String cleanEmail = email == null ? "" : email.trim();
        if (!cleanEmail.isEmpty()) body.put("email", cleanEmail);
        JSONObject data = postJson("/v1/auth/register", body);
        return parseAuthResult(data, !cleanEmail.isEmpty());
    }

    public static AuthResult login(String username, String password) throws Exception {
        JSONObject body = new JSONObject();
        body.put("username", username.trim());
        body.put("password", password);
        JSONObject data = postJson("/v1/auth/login", body);
        if (data.optBoolean("requires2fa", false) && !data.optString("challengeId", "").isEmpty()) {
            AuthResult r = new AuthResult();
            r.requires2fa = true;
            r.challengeId = data.optString("challengeId", "");
            r.maskedEmail = data.optString("maskedEmail", "***");
            r.username = username.trim();
            return r;
        }
        return parseAuthResult(data, false);
    }

    public static AuthResult verifyTwoFactor(String challengeId, String code) throws Exception {
        JSONObject body = new JSONObject();
        body.put("challengeId", challengeId.trim());
        body.put("code", code.trim());
        JSONObject data = postJson("/v1/auth/verify-2fa", body);
        AuthResult r = parseAuthResult(data, true);
        r.twoFactorEnabled = true;
        return r;
    }

    public static SecurityStatus getSecurityStatus(String username, String password) throws Exception {
        JSONObject body = new JSONObject();
        body.put("username", username.trim());
        body.put("password", password);
        JSONObject data = postJson("/v1/auth/account-security", body);
        SecurityStatus s = new SecurityStatus();
        s.hasEmail = data.optBoolean("hasEmail", false);
        s.maskedEmail = data.optString("maskedEmail", "");
        s.twoFactorEnabled = data.optBoolean("twoFactorEnabled", false);
        return s;
    }

    public static AuthResult linkEmail(String username, String password, String email) throws Exception {
        JSONObject body = new JSONObject();
        body.put("username", username.trim());
        body.put("password", password);
        body.put("email", email.trim());
        JSONObject data = postJson("/v1/auth/link-email", body);
        return parseAuthResult(data, true);
    }

    public static SimpleResult requestEmailChange(String username, String password, String newEmail) throws Exception {
        JSONObject body = new JSONObject();
        body.put("username", username.trim());
        body.put("password", password);
        body.put("newEmail", newEmail.trim());
        JSONObject data = postJson("/v1/auth/request-email-change", body);
        SimpleResult r = new SimpleResult();
        r.ok = data.optBoolean("ok", false);
        r.maskedEmail = data.optString("maskedEmail", newEmail.trim());
        return r;
    }

    public static SimpleResult confirmEmailChange(String username, String password, String newEmail, String code) throws Exception {
        JSONObject body = new JSONObject();
        body.put("username", username.trim());
        body.put("password", password);
        body.put("newEmail", newEmail.trim());
        body.put("code", code.trim());
        JSONObject data = postJson("/v1/auth/confirm-email-change", body);
        SimpleResult r = new SimpleResult();
        r.ok = data.optBoolean("ok", false);
        r.maskedEmail = data.optString("maskedEmail", newEmail.trim());
        return r;
    }

    public static SimpleResult toggleTwoFactor(String username, String password, boolean enabled) throws Exception {
        JSONObject body = new JSONObject();
        body.put("username", username.trim());
        body.put("password", password);
        body.put("enabled", enabled);
        JSONObject data = postJson("/v1/auth/toggle-2fa", body);
        SimpleResult r = new SimpleResult();
        r.ok = data.optBoolean("ok", false);
        r.twoFactorEnabled = data.optBoolean("twoFactorEnabled", enabled);
        return r;
    }

    public static SimpleResult requestPasswordReset(String email) throws Exception {
        JSONObject body = new JSONObject();
        body.put("email", email.trim());
        JSONObject data = postJson("/v1/auth/request-reset", body);
        SimpleResult r = new SimpleResult();
        r.ok = data.optBoolean("ok", false);
        r.message = data.optString("message", "Se o e-mail estiver cadastrado, enviamos um código de 6 dígitos.");
        return r;
    }

    public static AuthResult confirmPasswordReset(String email, String code, String newPassword) throws Exception {
        JSONObject body = new JSONObject();
        body.put("email", email.trim());
        body.put("code", code.trim());
        body.put("newPassword", newPassword);
        JSONObject data = postJson("/v1/auth/confirm-reset", body);
        return parseAuthResult(data, true);
    }

    public static SimpleResult changePassword(String username, String currentPassword, String newPassword) throws Exception {
        JSONObject body = new JSONObject();
        body.put("username", username.trim());
        body.put("currentPassword", currentPassword);
        body.put("newPassword", newPassword);
        JSONObject data = postJson("/v1/auth/change-password", body);
        SimpleResult r = new SimpleResult();
        r.ok = data.optBoolean("ok", false);
        return r;
    }

    public static SimpleResult deleteAccount(String username, String password, String confirmUsername) throws Exception {
        JSONObject body = new JSONObject();
        body.put("username", username.trim());
        body.put("password", password);
        body.put("confirmUsername", confirmUsername.trim());
        JSONObject data = postJson("/v1/auth/delete-account", body);
        SimpleResult r = new SimpleResult();
        r.ok = data.optBoolean("ok", false);
        return r;
    }
}
