package net.kdt.pojavlaunch.tenkaichi;

import android.content.Context;
import android.util.Log;

import net.kdt.pojavlaunch.Tools;
import net.kdt.pojavlaunch.value.MinecraftAccount;

import org.json.JSONObject;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * Generates the exact HMAC-SHA256 ephemeral session file expected by TenkaichiGeral's
 * LauncherBridgeConfig / TenkaichiLauncherSession.
 */
public final class TenkaichiBridge {
    private static final String TAG = "TenkaichiBridge";
    private static final long MAX_STALE_MS = 5 * 60 * 1000L;
    private static final SecureRandom RNG = new SecureRandom();

    private TenkaichiBridge() {}

    public static String computeBridgeToken(String username, String mode, long timestampSeconds, String secret) throws Exception {
        String payload = "tenkaichi:"
                + username.trim().toLowerCase(Locale.ROOT)
                + ":"
                + mode.trim().toLowerCase(Locale.ROOT)
                + ":"
                + timestampSeconds;
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        byte[] digest = mac.doFinal(payload.getBytes(StandardCharsets.UTF_8));
        StringBuilder hex = new StringBuilder(digest.length * 2);
        for (byte b : digest) {
            hex.append(String.format(Locale.ROOT, "%02x", b & 0xff));
        }
        return hex.toString();
    }

    public static List<String> createSessionJvmArgs(Context ctx, MinecraftAccount account) {
        if (ctx == null || account == null || account.username == null) {
            return Collections.emptyList();
        }
        try {
            File cacheDir = ctx.getCacheDir();
            cleanupOldSessions(cacheDir);

            TenkaichiAccountStore.AccountMeta meta = TenkaichiAccountStore.getMetaFor(ctx, account.username);
            String mode = (meta != null && meta.mode != null && !meta.mode.isEmpty())
                    ? meta.mode
                    : (account.isMicrosoft ? "msa" : "offline");
            String password = (meta != null && meta.serverPassword != null) ? meta.serverPassword : "";
            String uuid = (account.profileId != null && !account.profileId.isEmpty())
                    ? account.profileId
                    : "00000000-0000-0000-0000-000000000000";

            long timestamp = System.currentTimeMillis() / 1000L;
            String token = computeBridgeToken(account.username, mode, timestamp, TenkaichiConfig.BRIDGE_SECRET);

            JSONObject payload = new JSONObject();
            payload.put("mode", mode);
            payload.put("username", account.username);
            payload.put("uuid", uuid);
            payload.put("password", password);
            payload.put("autoRegister", true);
            payload.put("token", token);
            payload.put("timestamp", timestamp);

            byte[] rnd = new byte[8];
            RNG.nextBytes(rnd);
            StringBuilder suffix = new StringBuilder(16);
            for (byte b : rnd) suffix.append(String.format(Locale.ROOT, "%02x", b & 0xff));

            File sessionFile = new File(cacheDir, "tenkaichi_session_" + suffix + ".json");
            Tools.write(sessionFile.getAbsolutePath(), payload.toString());
            sessionFile.setReadable(true, true);

            List<String> args = new ArrayList<>(2);
            args.add("-Dtenkaichi.launcher=true");
            args.add("-Dtenkaichi.launcher.sessionFile=" + sessionFile.getAbsolutePath());
            Log.i(TAG, "Bridge session prepared for " + account.username + " (" + mode + ")");
            return args;
        } catch (Throwable t) {
            Log.e(TAG, "Failed creating Tenkaichi bridge session", t);
            return Collections.emptyList();
        }
    }

    private static void cleanupOldSessions(File cacheDir) {
        if (cacheDir == null || !cacheDir.isDirectory()) return;
        File[] files = cacheDir.listFiles();
        if (files == null) return;
        long now = System.currentTimeMillis();
        for (File f : files) {
            String name = f.getName();
            if (name.startsWith("tenkaichi_session_") && name.endsWith(".json")) {
                if (now - f.lastModified() > MAX_STALE_MS) {
                    //noinspection ResultOfMethodCallIgnored
                    f.delete();
                }
            }
        }
    }
}
