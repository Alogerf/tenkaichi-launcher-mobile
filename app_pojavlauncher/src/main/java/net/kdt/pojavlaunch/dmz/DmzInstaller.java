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
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.HashMap;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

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
    private static final long PACK_APPROX_BYTES = 306_000_000L;
    private static volatile boolean sIsInstalling = false;

    private DmzInstaller() {}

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
        File[] badMods = modsDir.listFiles((dir, name) -> name.startsWith("reforgedplaymod-") && name.endsWith(".jar"));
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
        if (isPackHealthy(appCtx)) return;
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
                deleteRecursive(new File(gameDir, "mods"));
                deleteRecursive(new File(gameDir, "versions/1.20.1-forge-47.4.10"));
                deleteRecursive(new File(gameDir, "versions/1.20.1"));
                deleteRecursive(new File(gameDir, "shaderpacks"));
                new File(gameDir, "resourcepacks/DMZ HD Texturepack 2.1.zip").delete();
                new File(gameDir, "config/oculus.properties").delete();
                new File(gameDir, "config/embeddium-options.json").delete();
                new File(gameDir, "config/embeddium-mixins.properties").delete();
                new File(gameDir, "config/forgematica.json").delete();
                new File(gameDir, "config/dynamic_fps.json").delete();
                unpack(appCtx, gameDir);
                Tools.copyAssetFile(appCtx, "default.json", Tools.CTRLMAP_PATH, true);
                lockProfile(appCtx);
                Tools.write(marker.getAbsolutePath(), packVersion);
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
        File marker = new File(ctrlDir, ".tk_controls_v4");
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

    private static String readAsset(Context ctx, String name) throws IOException {
        try (InputStream is = ctx.getAssets().open(name)) {
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            byte[] b = new byte[1024];
            int n;
            while ((n = is.read(b)) > 0) bos.write(b, 0, n);
            return bos.toString("UTF-8");
        }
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
}
