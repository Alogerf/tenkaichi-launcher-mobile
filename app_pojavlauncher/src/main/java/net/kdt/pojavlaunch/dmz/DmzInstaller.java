package net.kdt.pojavlaunch.dmz;

import android.content.Context;
import android.util.Log;

import com.kdt.mcgui.ProgressLayout;

import net.kdt.pojavlaunch.R;
import net.kdt.pojavlaunch.Tools;
import net.kdt.pojavlaunch.prefs.LauncherPreferences;
import net.kdt.pojavlaunch.progresskeeper.ProgressKeeper;
import net.kdt.pojavlaunch.value.launcherprofiles.LauncherProfiles;
import net.kdt.pojavlaunch.value.launcherprofiles.MinecraftLauncherProfiles;
import net.kdt.pojavlaunch.value.launcherprofiles.MinecraftProfile;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HashMap;
import java.util.Properties;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Fixed-version Tenkaichi pack support: locks the launcher to Forge 1.20.1,
 * unpacks bundled mods/config/Forge libraries/1.20.1 metadata, and repairs
 * corrupted or missing files automatically before launching.
 */
public final class DmzInstaller {
    private static final String TAG = "DmzInstaller";
    public static final String PROFILE_KEY = "d3a0b1c2-0000-4000-8000-00000000d0e1";
    public static final String VERSION_ID = "1.20.1-forge-47.4.10";
    private static final String PACK_ASSET = "dmz/pack.zip";
    private static final String VERSION_ASSET = "dmz/version.txt";
    private static final String MARKER = ".dmz_pack_version";
    private static final String REMOTE_MODS_MANIFEST = "https://github.com/Alogerf/tenkaichi-mods-mobile/releases/latest/download/modpack-manifest.json";
    private static final String REMOTE_MODS_SHA_FILE = ".remote_mods_sha.properties";
    private static final long PACK_APPROX_BYTES = 140_000_000L;
    private static volatile boolean sIsInstalling = false;
    private static volatile boolean sIsSyncingMods = false;

    private DmzInstaller() {}

    public static boolean isSyncingMods() {
        return sIsSyncingMods;
    }

    public static boolean isInstalling() {
        return sIsInstalling;
    }

    /** Forces the one and only profile (Forge 1.20.1) and selects it. */
    public static void lockProfile(Context ctx) {
        if (Tools.DIR_GAME_NEW == null && ctx != null) {
            Tools.initStorageConstants(ctx);
        }
        MinecraftProfile profile = new MinecraftProfile();
        profile.name = "Tenkaichi";
        profile.lastVersionId = VERSION_ID;
        MinecraftLauncherProfiles json = new MinecraftLauncherProfiles();
        json.profiles = new HashMap<>();
        json.profiles.put(PROFILE_KEY, profile);
        LauncherProfiles.mainProfileJson = json;
        try {
            LauncherProfiles.write();
        } catch (Throwable t) {
            Log.w(TAG, "Failed initial profile write: " + t.getMessage());
        }
        LauncherPreferences.DEFAULT_PREF.edit()
                .putString(LauncherPreferences.PREF_KEY_CURRENT_PROFILE, PROFILE_KEY)
                .apply();
    }

    /** Checks whether all required pack files exist and match the APK pack version. */
    public static boolean isPackHealthy(Context ctx) {
        if (ctx == null) return false;
        Context appCtx = ctx.getApplicationContext();
        if (Tools.DIR_GAME_NEW == null) {
            Tools.initStorageConstants(appCtx);
        }
        File gameDir = new File(Tools.DIR_GAME_NEW);
        File marker = new File(gameDir, MARKER);
        try {
            String expected = readAsset(appCtx, VERSION_ASSET).trim();
            if (!marker.exists() || !expected.equals(Tools.read(marker.getAbsolutePath()).trim())) {
                return false;
            }
        } catch (IOException e) {
            return false;
        }

        File forgeJson = new File(gameDir, "versions/1.20.1-forge-47.4.10/1.20.1-forge-47.4.10.json");
        File mcJson = new File(gameDir, "versions/1.20.1/1.20.1.json");
        File mcJar = new File(gameDir, "versions/1.20.1/1.20.1.jar");
        File modsDir = new File(gameDir, "mods");
        File libsDir = new File(gameDir, "libraries");

        if (!forgeJson.isFile() || forgeJson.length() == 0) return false;
        if (!mcJson.isFile() || mcJson.length() == 0) return false;
        if (!mcJar.isFile() || mcJar.length() == 0) return false;
        if (!libsDir.isDirectory()) return false;
        String[] libList = libsDir.list();
        if (libList == null || libList.length == 0) return false;

        if (!modsDir.isDirectory()) return false;
        File[] badMods = modsDir.listFiles((dir, name) -> (name.startsWith("reforgedplaymod-") || name.startsWith("dmzsuper")) && name.endsWith(".jar"));
        if (badMods != null && badMods.length > 0) return false;
        File[] jars = modsDir.listFiles((dir, name) -> name.endsWith(".jar"));
        return jars != null && jars.length > 0;
    }

    /** Unpacks the pack on first run / after an APK update, in the background. */
    public static void installIfNeeded(final Context ctx) {
        final Context appCtx = ctx.getApplicationContext();
        if (Tools.DIR_GAME_NEW == null) {
            Tools.initStorageConstants(appCtx);
        }
        final File gameDir = new File(Tools.DIR_GAME_NEW);
        gameDir.mkdirs();
        installControlsIfNeeded(appCtx);
        if (isPackHealthy(appCtx)) {
            syncRemoteModsAsync(appCtx);
            return;
        }
        repairAndRun(appCtx, null);
    }

    /** Re-extracts the full modpack + versions + libraries and invokes onReady on the UI thread. */
    public static synchronized void repairAndRun(final Context ctx, final Runnable onReady) {
        if (sIsInstalling) return;
        final Context appCtx = ctx.getApplicationContext();
        if (Tools.DIR_GAME_NEW == null) {
            Tools.initStorageConstants(appCtx);
        }
        final File gameDir = new File(Tools.DIR_GAME_NEW);
        gameDir.mkdirs();
        final File marker = new File(gameDir, MARKER);
        final String packVersion;
        try {
            packVersion = readAsset(appCtx, VERSION_ASSET).trim();
        } catch (IOException e) {
            Log.e(TAG, "No pack version asset", e);
            return;
        }

        sIsInstalling = true;
        ProgressKeeper.submitProgress(ProgressLayout.INSTALL_MODPACK, 0, R.string.dmz_installing);
        new Thread(() -> {
            boolean ok = false;
            try {
                deleteBundledMods(new File(gameDir, "mods"));
                deleteRecursive(new File(gameDir, "versions/1.20.1-forge-47.4.10"));
                deleteRecursive(new File(gameDir, "versions/1.20.1"));
                deleteRecursive(new File(gameDir, "shaderpacks"));
                deleteRecursive(new File(gameDir, "config/DMZ Super"));
                new File(gameDir, "resourcepacks/DMZ HD Texturepack 2.1.zip").delete();
                new File(gameDir, "config/oculus.properties").delete();
                new File(gameDir, "config/embeddium-options.json").delete();
                new File(gameDir, "config/embeddium-mixins.properties").delete();
                new File(gameDir, "config/forgematica.json").delete();
                new File(gameDir, "config/dynamic_fps.json").delete();
                unpack(appCtx, gameDir);
                // Layout de botões do jogador sobrevive; só o marcador em installControlsIfNeeded troca o padrão.
                Tools.copyAssetFile(appCtx, "default.json", Tools.CTRLMAP_PATH, false);
                lockProfile(appCtx);
                Tools.write(marker.getAbsolutePath(), packVersion);
                syncRemoteModsBlocking(new File(gameDir, "mods"));
                ok = true;
            } catch (IOException e) {
                Log.e(TAG, "Pack install/repair failed", e);
                Tools.runOnUiThread(() -> Tools.showError(appCtx, e));
            } finally {
                sIsInstalling = false;
                ProgressKeeper.submitProgress(ProgressLayout.INSTALL_MODPACK, -1, -1);
                if (ok && onReady != null) {
                    Tools.runOnUiThread(onReady);
                }
            }
        }, "DmzInstaller").start();
    }

    private static void installControlsIfNeeded(Context ctx) {
        if (Tools.CTRLMAP_PATH == null) return;
        File ctrlDir = new File(Tools.CTRLMAP_PATH);
        if (!ctrlDir.exists()) ctrlDir.mkdirs();
        File marker = new File(ctrlDir, ".tk_controls_v7");
        if (marker.exists()) return;
        try {
            Tools.copyAssetFile(ctx, "default.json", Tools.CTRLMAP_PATH, true);
            Tools.write(marker.getAbsolutePath(), "1");
        } catch (IOException e) {
            Log.w(TAG, "Failed deploying Tenkaichi HUD default.json: " + e.getMessage());
        }
    }

    private static void unpack(Context ctx, File dest) throws IOException {
        String destPath = dest.getCanonicalPath() + File.separator;
        byte[] buf = new byte[1 << 16];
        long done = 0;
        int lastPct = -1;
        try (ZipInputStream zis = new ZipInputStream(new BufferedInputStream(ctx.getAssets().open(PACK_ASSET), 1 << 16))) {
            ZipEntry e;
            while ((e = zis.getNextEntry()) != null) {
                File out = new File(dest, e.getName());
                if (!out.getCanonicalPath().startsWith(destPath)) {
                    throw new IOException("Bad zip entry: " + e.getName());
                }
                if (e.isDirectory()) {
                    out.mkdirs();
                    continue;
                }
                // Ajustes de vídeo e teclas do jogador sobrevivem às atualizações.
                if ("options.txt".equals(e.getName()) && out.isFile()) {
                    ByteArrayOutputStream bos = new ByteArrayOutputStream();
                    int r;
                    while ((r = zis.read(buf)) > 0) bos.write(buf, 0, r);
                    Tools.write(out.getAbsolutePath(), restoreModKeys(Tools.read(out.getAbsolutePath()), bos.toString("UTF-8")));
                    continue;
                }
                File parent = out.getParentFile();
                if (parent != null) parent.mkdirs();
                try (OutputStream os = new FileOutputStream(out)) {
                    int n;
                    while ((n = zis.read(buf)) > 0) {
                        os.write(buf, 0, n);
                        done += n;
                    }
                }
                int pct = (int) Math.min(99, done * 100 / PACK_APPROX_BYTES);
                if (pct != lastPct) {
                    lastPct = pct;
                    ProgressKeeper.submitProgress(ProgressLayout.INSTALL_MODPACK, pct, R.string.dmz_installing);
                }
            }
        }
    }

    /**
     * Se o jogo abriu sem os mods, o Minecraft regrava o options.txt sem as teclas deles e o menu de
     * estilos volta para o V, em cima das estatísticas. Repõe só as teclas que faltam e esse conflito.
     */
    static String restoreModKeys(String player, String pack) {
        StringBuilder out = new StringBuilder();
        java.util.Set<String> has = new java.util.HashSet<>();
        String radial = "key_key.impact_combat.radial_menu";
        String packRadial = null;
        for (String l : pack.split("\\r?\\n")) if (l.startsWith(radial + ":")) packRadial = l;
        for (String l : player.split("\\r?\\n")) {
            if (l.isEmpty()) continue;
            if (packRadial != null && l.equals(radial + ":key.keyboard.v")) l = packRadial;
            int c = l.indexOf(':');
            has.add(c < 0 ? l : l.substring(0, c));
            out.append(l).append('\n');
        }
        for (String l : pack.split("\\r?\\n")) {
            int c = l.indexOf(':');
            if (c > 0 && l.startsWith("key_") && !has.contains(l.substring(0, c))) out.append(l).append('\n');
        }
        return out.toString();
    }

    private static String readAsset(Context ctx, String name) throws IOException {
        try (InputStream is = ctx.getAssets().open(name)) {
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            byte[] b = new byte[1024];
            int n;
            while ((n = is.read(b)) > 0) bos.write(b, 0, n);
            return bos.toString("UTF-8");
        }
    }

    /** Jars grandes que não vêm no APK: ficam no lugar e o sync confere/atualiza pelo sha256. */
    private static boolean isRemoteOnlyMod(String name) {
        return name.startsWith("tenkaichigeral-") || name.startsWith("dragonminez-")
                || name.startsWith("tenkaichi_wardrobe-") || name.equals(REMOTE_MODS_SHA_FILE);
    }

    private static void deleteBundledMods(File modsDir) {
        File[] children = modsDir.listFiles((dir, name) -> !isRemoteOnlyMod(name));
        if (children == null) return;
        for (File c : children) deleteRecursive(c);
    }

    private static void deleteRecursive(File f) {
        if (f == null || !f.exists()) return;
        File[] children = f.listFiles();
        if (children != null) {
            for (File c : children) deleteRecursive(c);
        }
        //noinspection ResultOfMethodCallIgnored
        f.delete();
    }

    /** Baixa só os jars novos/alterados do manifest do tenkaichi-mods-mobile, o pack próprio do celular. */
    public interface SyncListener {
        /** ok = false: sem internet ou algum jar não baixou. */
        void onSynced(boolean ok);
    }

    public static void syncRemoteModsAsync(final Context ctx) {
        syncRemoteModsAsync(ctx, null);
    }

    public static void syncRemoteModsAsync(final Context ctx, final SyncListener onDone) {
        if (sIsInstalling || sIsSyncingMods || ctx == null) return;
        final Context appCtx = ctx.getApplicationContext();
        if (Tools.DIR_GAME_NEW == null) {
            Tools.initStorageConstants(appCtx);
        }
        final File modsDir = new File(Tools.DIR_GAME_NEW, "mods");
        if (!modsDir.isDirectory()) {
            if (onDone != null) onDone.onSynced(false);
            return;
        }
        sIsSyncingMods = true;
        new Thread(() -> {
            boolean ok = false;
            try {
                for (int attempt = 1; !ok && attempt <= 3; attempt++) {
                    ok = syncRemoteModsBlocking(modsDir);
                    // publicação em andamento: dá tempo de a lista nova entrar no ar
                    if (!ok && attempt < 3) android.os.SystemClock.sleep(5000);
                }
            } finally {
                sIsSyncingMods = false;
                final boolean result = ok;
                if (onDone != null) Tools.runOnUiThread(() -> onDone.onSynced(result));
            }
        }, "DmzModSync").start();
    }

    private static boolean syncRemoteModsBlocking(File modsDir) {
        if (modsDir == null) return false;
        if (!modsDir.exists()) modsDir.mkdirs();
        File shaFile = new File(modsDir, REMOTE_MODS_SHA_FILE);
        Properties localShas = new Properties();
        if (shaFile.isFile()) {
            try (InputStream is = new FileInputStream(shaFile)) {
                localShas.load(is);
            } catch (IOException ignored) {}
        }
        try {
            HttpURLConnection conn = (HttpURLConnection) new URL(REMOTE_MODS_MANIFEST).openConnection();
            conn.setRequestMethod("GET");
            conn.setUseCaches(false);
            conn.setConnectTimeout(15000);
            conn.setReadTimeout(20000);
            conn.setRequestProperty("User-Agent", "TenkaichiMobileLauncher");
            if (conn.getResponseCode() != 200) {
                conn.disconnect();
                return false;
            }
            String body;
            try (InputStream is = conn.getInputStream()) {
                ByteArrayOutputStream bos = new ByteArrayOutputStream();
                byte[] b = new byte[4096];
                int n;
                while ((n = is.read(b)) > 0) bos.write(b, 0, n);
                body = bos.toString("UTF-8");
            } finally {
                conn.disconnect();
            }
            JSONArray arr = new JSONObject(body).getJSONArray("mods");
            // Só o pack oficial roda: qualquer outro jar colocado na pasta é apagado.
            java.util.Set<String> oficiais = new java.util.HashSet<>();
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o != null) oficiais.add(o.optString("fileName", ""));
            }
            File[] jars = modsDir.listFiles((dir, n) -> n.toLowerCase().endsWith(".jar"));
            if (jars != null && oficiais.size() >= 3) {
                for (File jar : jars) {
                    if (!oficiais.contains(jar.getName()) && !jar.delete()) return false;
                }
            }

            int totalToDownload = 0;
            boolean shaCacheChanged = false;
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o == null) continue;
                String name = o.optString("fileName", "");
                String sha = o.optString("sha256", "");
                long size = o.optLong("size", -1L);
                if (!name.endsWith(".jar") || sha.isEmpty() || name.startsWith("reforgedplaymod-") || name.startsWith("dmzsuper") || name.startsWith("worldedit-mod-")) continue;
                File target = new File(modsDir, name);
                if (target.isFile() && target.length() == size) {
                    if (sha.equals(localShas.getProperty(name))) continue;
                    // jar que veio dentro do APK: conferir o conteúdo antes de baixar de novo
                    if (sha.equals(sha256(target))) {
                        localShas.setProperty(name, sha);
                        shaCacheChanged = true;
                        continue;
                    }
                }
                totalToDownload++;
            }
            if (totalToDownload == 0) {
                if (shaCacheChanged) saveShas(shaFile, localShas);
                return true;
            }

            int downloaded = 0;
            boolean updatedAny = false;
            boolean failed = false;
            ProgressKeeper.submitProgress(ProgressLayout.INSTALL_MODPACK, 0, R.string.dmz_installing);
            try {
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject o = arr.optJSONObject(i);
                    if (o == null) continue;
                    String name = o.optString("fileName", "");
                    String sha = o.optString("sha256", "");
                    String dlUrl = o.optString("url", "");
                    long size = o.optLong("size", -1L);
                    if (!name.endsWith(".jar") || sha.isEmpty() || dlUrl.isEmpty() || name.contains("/") || name.contains("..") || name.startsWith("reforgedplaymod-") || name.startsWith("dmzsuper") || name.startsWith("worldedit-mod-")) {
                        continue;
                    }
                    File target = new File(modsDir, name);
                    if (target.isFile() && target.length() == size && sha.equals(localShas.getProperty(name))) {
                        continue;
                    }
                    File tmp = new File(modsDir, name + ".tmp");
                    if (downloadFile(dlUrl, tmp) && sha.equals(sha256(tmp))) {
                        if (target.exists()) target.delete();
                        if (tmp.renameTo(target)) {
                            localShas.setProperty(name, sha);
                            updatedAny = true;
                        } else {
                            tmp.delete();
                            failed = true;
                        }
                    } else {
                        tmp.delete();
                        failed = true;
                    }
                    downloaded++;
                    int pct = Math.min(99, (downloaded * 100) / Math.max(1, totalToDownload));
                    ProgressKeeper.submitProgress(ProgressLayout.INSTALL_MODPACK, pct, R.string.dmz_installing);
                }
            } finally {
                ProgressKeeper.submitProgress(ProgressLayout.INSTALL_MODPACK, -1, -1);
            }
            if (updatedAny || shaCacheChanged) saveShas(shaFile, localShas);
            return !failed;
        } catch (Throwable t) {
            Log.w(TAG, "Remote mod sync failed: " + t.getMessage());
            return false;
        }
    }

    private static void saveShas(File shaFile, Properties shas) {
        try (OutputStream os = new FileOutputStream(shaFile)) {
            shas.store(os, "Tenkaichi remote mod SHAs");
        } catch (IOException ignored) {}
    }

    private static String sha256(File file) {
        try (InputStream is = new BufferedInputStream(new FileInputStream(file), 1 << 15)) {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] buf = new byte[1 << 15];
            int n;
            while ((n = is.read(buf)) > 0) md.update(buf, 0, n);
            StringBuilder hex = new StringBuilder(64);
            for (byte b : md.digest()) hex.append(String.format("%02x", b & 0xff));
            return hex.toString();
        } catch (IOException | NoSuchAlgorithmException e) {
            return "";
        }
    }

    /** Baixa retomando de onde parou se a rede cair no meio. */
    private static boolean downloadFile(String urlStr, File dest) {
        //noinspection ResultOfMethodCallIgnored
        dest.delete();
        for (int attempt = 1; attempt <= 6; attempt++) {
            HttpURLConnection conn = null;
            try {
                long have = dest.length();
                conn = (HttpURLConnection) new URL(urlStr).openConnection();
                conn.setRequestMethod("GET");
                conn.setConnectTimeout(10000);
                conn.setReadTimeout(30000);
                conn.setInstanceFollowRedirects(true);
                conn.setRequestProperty("User-Agent", "TenkaichiMobileLauncher");
                conn.setRequestProperty("Accept-Encoding", "identity");
                if (have > 0) conn.setRequestProperty("Range", "bytes=" + have + "-");
                int code = conn.getResponseCode();
                if (code == 416) return true; // já estava completo; o sha256 confere depois
                if (code != 200 && code != 206) {
                    android.os.SystemClock.sleep(2000);
                    continue;
                }
                long left = conn.getContentLengthLong();
                try (InputStream is = new BufferedInputStream(conn.getInputStream(), 1 << 15);
                     OutputStream os = new FileOutputStream(dest, code == 206)) {
                    byte[] buf = new byte[1 << 15];
                    int n;
                    while ((n = is.read(buf)) > 0) {
                        os.write(buf, 0, n);
                        left -= n;
                    }
                }
                if (left <= 0 && dest.length() > 0) return true;
            } catch (IOException e) {
                Log.w(TAG, "Failed downloading " + urlStr + " (" + attempt + "): " + e.getMessage());
            } finally {
                if (conn != null) conn.disconnect();
            }
        }
        return false;
    }
}
