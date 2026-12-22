package net.kdt.pojavlaunch.tenkaichi;

import android.app.Activity;
import android.util.Log;

import androidx.appcompat.app.AlertDialog;

import net.kdt.pojavlaunch.Tools;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

/**
 * Checks GitHub Releases for newer Tenkaichi Mobile APK versions and prompts the user to update.
 */
public final class TenkaichiAutoUpdater {
    private static final String TAG = "TenkaichiUpdater";
    private static boolean sCheckedThisSession = false;

    private TenkaichiAutoUpdater() {}

    public static void checkForUpdates(Activity activity) {
        check(activity, false);
    }

    /** Botão "Atualizar": ignora o cache da sessão e informa o resultado. */
    public static void checkForUpdatesManual(Activity activity) {
        check(activity, true);
    }

    private static void toast(Activity a, String msg) {
        Tools.runOnUiThread(() -> {
            if (!a.isFinishing() && !a.isDestroyed()) android.widget.Toast.makeText(a, msg, android.widget.Toast.LENGTH_LONG).show();
        });
    }

    private static void check(Activity activity, boolean manual) {
        if (activity == null) return;
        if (!manual) {
            if (sCheckedThisSession) return;
            sCheckedThisSession = true;
        } else {
            toast(activity, "Verificando atualizações...");
        }

        new Thread(() -> {
            try {
                String apiUrl = "https://api.github.com/repos/" + TenkaichiConfig.GITHUB_REPO + "/releases/latest";
                HttpURLConnection conn = (HttpURLConnection) new URL(apiUrl).openConnection();
                conn.setRequestMethod("GET");
                conn.setConnectTimeout(8000);
                conn.setReadTimeout(8000);
                conn.setRequestProperty("Accept", "application/vnd.github+json");
                conn.setRequestProperty("User-Agent", "TenkaichiMobile/" + TenkaichiConfig.APP_VERSION);

                int code = conn.getResponseCode();
                if (code != 200) {
                    conn.disconnect();
                    if (manual) toast(activity, "Não foi possível verificar (HTTP " + code + ").");
                    return;
                }

                String raw;
                try (InputStream is = conn.getInputStream(); ByteArrayOutputStream bos = new ByteArrayOutputStream()) {
                    byte[] buf = new byte[2048];
                    int n;
                    while ((n = is.read(buf)) > 0) bos.write(buf, 0, n);
                    raw = new String(bos.toByteArray(), StandardCharsets.UTF_8);
                }
                conn.disconnect();

                JSONObject rel = new JSONObject(raw);
                String tag = rel.optString("tag_name", "").trim();
                String cleanRemote = tag.startsWith("v") || tag.startsWith("V") ? tag.substring(1) : tag;
                if (!isNewerVersion(cleanRemote, TenkaichiConfig.APP_VERSION)) {
                    if (manual) toast(activity, "Você já está na última versão (" + TenkaichiConfig.APP_VERSION + ").");
                    return;
                }

                String apkUrl = rel.optString("html_url", "");
                JSONArray assets = rel.optJSONArray("assets");
                if (assets != null) {
                    for (int i = 0; i < assets.length(); i++) {
                        JSONObject a = assets.optJSONObject(i);
                        if (a != null && a.optString("name", "").endsWith(".apk")) {
                            apkUrl = a.optString("browser_download_url", apkUrl);
                            break;
                        }
                    }
                }
                if (apkUrl.isEmpty()) return;

                final String finalUrl = apkUrl;
                final String notes = rel.optString("body", "Nova versão disponível com correções e melhorias.").trim();
                Tools.runOnUiThread(() -> {
                    if (activity.isFinishing() || activity.isDestroyed()) return;
                    new AlertDialog.Builder(activity)
                            .setTitle("Atualização disponível (" + tag + ")")
                            .setMessage(notes.length() > 400 ? notes.substring(0, 400) + "..." : notes)
                            .setPositiveButton("Atualizar Agora", (d, w) -> Tools.openURL(activity, finalUrl))
                            .setNegativeButton("Depois", null)
                            .show();
                });
            } catch (Throwable t) {
                Log.w(TAG, "Update check skipped: " + t.getMessage());
                if (manual) toast(activity, "Falha ao verificar atualização. Verifique a internet.");
            }
        }, "TenkaichiUpdater").start();
    }

    static boolean isNewerVersion(String remote, String current) {
        if (remote == null || remote.isEmpty()) return false;
        String[] r = remote.split("\\.");
        String[] c = current.split("\\.");
        int len = Math.max(r.length, c.length);
        for (int i = 0; i < len; i++) {
            int rv = i < r.length ? parseIntSafe(r[i]) : 0;
            int cv = i < c.length ? parseIntSafe(c[i]) : 0;
            if (rv > cv) return true;
            if (rv < cv) return false;
        }
        return false;
    }

    private static int parseIntSafe(String s) {
        try {
            return Integer.parseInt(s.replaceAll("[^0-9].*$", ""));
        } catch (Exception e) {
            return 0;
        }
    }
}
