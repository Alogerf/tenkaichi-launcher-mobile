package net.kdt.pojavlaunch.tenkaichi;

import android.app.Activity;
import android.app.DownloadManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.util.Log;

import androidx.appcompat.app.AlertDialog;

import net.kdt.pojavlaunch.Tools;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

/**
 * Checks GitHub Releases for newer Tenkaichi Mobile APK versions and prompts the user to update.
 */
public final class TenkaichiAutoUpdater {
    private static final String TAG = "TenkaichiUpdater";
    private static final long RECHECK_MS = 10 * 60 * 1000L;
    private static long sLastCheck = 0L;
    private static java.lang.ref.WeakReference<AlertDialog> sDialog = new java.lang.ref.WeakReference<>(null);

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
            long now = android.os.SystemClock.elapsedRealtime();
            if (sLastCheck != 0L && now - sLastCheck < RECHECK_MS) return;
            sLastCheck = now;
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

                String apkUrl = "";
                long apkSize = 0;
                JSONArray assets = rel.optJSONArray("assets");
                if (assets != null) {
                    for (int i = 0; i < assets.length(); i++) {
                        JSONObject a = assets.optJSONObject(i);
                        if (a != null && a.optString("name", "").endsWith(".apk")) {
                            apkUrl = a.optString("browser_download_url", "");
                            apkSize = a.optLong("size", 0);
                            break;
                        }
                    }
                }
                if (apkUrl.isEmpty()) return;

                if (isDownloading(activity)) {
                    if (manual) toast(activity, "A atualização já está baixando. Veja a notificação.");
                    return;
                }

                final String finalUrl = apkUrl;
                final long finalSize = apkSize;
                final String notes = rel.optString("body", "Nova versão disponível com correções e melhorias.").trim();
                Tools.runOnUiThread(() -> {
                    if (activity.isFinishing() || activity.isDestroyed()) return;
                    AlertDialog open = sDialog.get();
                    if (open != null && open.isShowing()) return;
                    sDialog = new java.lang.ref.WeakReference<>(new AlertDialog.Builder(activity)
                            .setTitle("Atualização disponível (" + tag + ")")
                            .setMessage(notes.length() > 400 ? notes.substring(0, 400) + "..." : notes)
                            .setPositiveButton("Atualizar Agora", (d, w) -> download(activity, finalUrl, finalSize, tag))
                            .setNegativeButton("Depois", null)
                            .show());
                });
            } catch (Throwable t) {
                Log.w(TAG, "Update check skipped: " + t.getMessage());
                if (manual) toast(activity, "Falha ao verificar atualização. Verifique a internet.");
            }
        }, "TenkaichiUpdater").start();
    }

    /** O DownloadManager só lista os downloads deste app, e o único que ele faz é o APK. */
    private static boolean isDownloading(Context ctx) {
        DownloadManager dm = (DownloadManager) ctx.getSystemService(Context.DOWNLOAD_SERVICE);
        try (android.database.Cursor c = dm.query(new DownloadManager.Query().setFilterByStatus(
                DownloadManager.STATUS_PENDING | DownloadManager.STATUS_RUNNING | DownloadManager.STATUS_PAUSED))) {
            return c != null && c.getCount() > 0;
        }
    }

    /** Baixa pelo DownloadManager (retoma se a rede cair), confere o tamanho e abre o instalador. */
    private static void download(Activity activity, String url, long size, String tag) {
        Context app = activity.getApplicationContext();
        DownloadManager dm = (DownloadManager) app.getSystemService(Context.DOWNLOAD_SERVICE);
        String name = "Tenkaichi-" + tag + ".apk";
        File old = new File(app.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), name);
        if (old.exists() && !old.delete()) Log.w(TAG, "nao apagou " + old);
        long id = dm.enqueue(new DownloadManager.Request(Uri.parse(url))
                .setTitle("Tenkaichi " + tag)
                .setMimeType("application/vnd.android.package-archive")
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                .setDestinationInExternalFilesDir(app, Environment.DIRECTORY_DOWNLOADS, name));
        toast(activity, "Baixando " + tag + "... no fim, toque na notificação para instalar.");

        BroadcastReceiver done = new BroadcastReceiver() {
            @Override
            public void onReceive(Context c, Intent i) {
                if (i.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1) != id) return;
                app.unregisterReceiver(this);
                Uri uri = dm.getUriForDownloadedFile(id);
                if (uri == null || (size > 0 && old.length() != size)) {
                    toast(activity, "Download incompleto. Toque em Verificar atualização de novo.");
                    return;
                }
                app.startActivity(new Intent(Intent.ACTION_VIEW)
                        .setDataAndType(uri, "application/vnd.android.package-archive")
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_GRANT_READ_URI_PERMISSION));
            }
        };
        IntentFilter filter = new IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE);
        if (Build.VERSION.SDK_INT >= 33) app.registerReceiver(done, filter, Context.RECEIVER_EXPORTED);
        else app.registerReceiver(done, filter);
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
