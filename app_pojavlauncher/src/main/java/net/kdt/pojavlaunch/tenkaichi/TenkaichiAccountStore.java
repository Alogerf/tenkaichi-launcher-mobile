package net.kdt.pojavlaunch.tenkaichi;

import android.content.Context;
import android.util.Base64;
import android.util.Log;

import net.kdt.pojavlaunch.PojavProfile;
import net.kdt.pojavlaunch.Tools;
import net.kdt.pojavlaunch.value.MinecraftAccount;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.DataInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Locale;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * Persists account metadata in Tools.DIR_DATA so both :launcher and :game processes
 * can read the active session safely without SharedPreferences multi-process drift.
 * Passwords are encrypted at rest with AES-256-GCM using a 0600 local vault key.
 */
public final class TenkaichiAccountStore {
    private static final String TAG = "TenkaichiAccountStore";
    private static final String META_FILE_NAME = "tenkaichi_account_meta.json";
    private static final String VAULT_KEY_NAME = ".tk_vault_key";
    private static final String ENC_PREFIX = "gcm1:";
    private static final SecureRandom RNG = new SecureRandom();

    public static final class AccountMeta {
        public String username = "";
        public String uuid = "";
        public String mode = "offline"; // "msa" or "offline"
        public String serverPassword = "";
        public String cloudToken = "";
        public boolean hasEmail = false;
        public String maskedEmail = "";
        public boolean twoFactorEnabled = false;
        public boolean active = false;
    }

    private TenkaichiAccountStore() {}

    private static File getDataDir(Context ctx) {
        if (Tools.DIR_DATA == null && ctx != null) {
            Tools.initStorageConstants(ctx.getApplicationContext());
        }
        File dir = new File(Tools.DIR_DATA);
        if (!dir.exists()) dir.mkdirs();
        return dir;
    }

    private static File getMetaFile(Context ctx) {
        return new File(getDataDir(ctx), META_FILE_NAME);
    }

    private static byte[] getOrCreateVaultKey(Context ctx) throws IOException {
        File keyFile = new File(getDataDir(ctx), VAULT_KEY_NAME);
        if (keyFile.exists() && keyFile.length() == 32) {
            byte[] key = new byte[32];
            try (DataInputStream dis = new DataInputStream(new FileInputStream(keyFile))) {
                dis.readFully(key);
                return key;
            }
        }
        byte[] key = new byte[32];
        RNG.nextBytes(key);
        try (FileOutputStream fos = new FileOutputStream(keyFile)) {
            fos.write(key);
        }
        keyFile.setReadable(false, false);
        keyFile.setReadable(true, true);
        keyFile.setWritable(false, false);
        keyFile.setWritable(true, true);
        return key;
    }

    private static String encryptSecret(Context ctx, String plain) {
        if (plain == null || plain.isEmpty()) return "";
        try {
            byte[] key = getOrCreateVaultKey(ctx);
            byte[] iv = new byte[12];
            RNG.nextBytes(iv);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(key, "AES"), new GCMParameterSpec(128, iv));
            byte[] ct = cipher.doFinal(plain.getBytes(StandardCharsets.UTF_8));
            byte[] combined = new byte[iv.length + ct.length];
            System.arraycopy(iv, 0, combined, 0, iv.length);
            System.arraycopy(ct, 0, combined, iv.length, ct.length);
            return ENC_PREFIX + Base64.encodeToString(combined, Base64.NO_WRAP);
        } catch (Throwable t) {
            Log.w(TAG, "Encrypt fallback: " + t.getMessage());
            return plain;
        }
    }

    private static String decryptSecret(Context ctx, String stored) {
        if (stored == null || stored.isEmpty()) return "";
        if (!stored.startsWith(ENC_PREFIX)) return stored; // legacy plaintext fallback
        try {
            byte[] combined = Base64.decode(stored.substring(ENC_PREFIX.length()), Base64.NO_WRAP);
            if (combined.length <= 12) return "";
            byte[] iv = new byte[12];
            byte[] ct = new byte[combined.length - 12];
            System.arraycopy(combined, 0, iv, 0, 12);
            System.arraycopy(combined, 12, ct, 0, ct.length);
            byte[] key = getOrCreateVaultKey(ctx);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(key, "AES"), new GCMParameterSpec(128, iv));
            return new String(cipher.doFinal(ct), StandardCharsets.UTF_8);
        } catch (Throwable t) {
            Log.w(TAG, "Decrypt failed: " + t.getMessage());
            return "";
        }
    }

    private static JSONObject readRoot(Context ctx) {
        File f = getMetaFile(ctx);
        if (!f.exists()) return new JSONObject();
        try {
            String raw = Tools.read(f.getAbsolutePath());
            if (raw == null || raw.trim().isEmpty()) return new JSONObject();
            return new JSONObject(raw);
        } catch (Exception e) {
            Log.w(TAG, "Failed reading meta file: " + e.getMessage());
            return new JSONObject();
        }
    }

    private static void writeRoot(Context ctx, JSONObject root) {
        File f = getMetaFile(ctx);
        try {
            Tools.write(f.getAbsolutePath(), root.toString());
            f.setReadable(false, false);
            f.setReadable(true, true);
        } catch (IOException e) {
            Log.e(TAG, "Failed writing meta file", e);
        }
    }

    private static String keyFor(String username) {
        return username == null ? "" : username.trim().toLowerCase(Locale.ROOT);
    }

    public static synchronized void saveCloudAccount(
            Context ctx,
            String username,
            String uuid,
            String serverPassword,
            String cloudToken,
            boolean hasEmail,
            String maskedEmail,
            boolean twoFactorEnabled
    ) {
        if (Tools.DIR_ACCOUNT_NEW == null) {
            Tools.initStorageConstants(ctx.getApplicationContext());
        }
        String cleanName = username.trim();
        MinecraftAccount acc = new MinecraftAccount();
        acc.username = cleanName;
        acc.profileId = (uuid != null && !uuid.isEmpty()) ? uuid : "00000000-0000-0000-0000-000000000000";
        acc.accessToken = "0";
        acc.clientToken = "0";
        acc.isMicrosoft = false;
        acc.selectedVersion = "1.20.1-forge-47.4.10";
        try {
            acc.save();
        } catch (IOException e) {
            Log.e(TAG, "Failed saving MinecraftAccount", e);
        }
        PojavProfile.setCurrentProfile(ctx, cleanName);

        JSONObject root = readRoot(ctx);
        try {
            JSONObject accounts = root.optJSONObject("accounts");
            if (accounts == null) accounts = new JSONObject();

            JSONObject entry = accounts.optJSONObject(keyFor(cleanName));
            if (entry == null) entry = new JSONObject();
            entry.put("username", cleanName);
            entry.put("uuid", acc.profileId);
            entry.put("mode", "offline");
            if (serverPassword != null) entry.put("serverPassword", encryptSecret(ctx, serverPassword));
            if (cloudToken != null) entry.put("cloudToken", cloudToken);
            entry.put("hasEmail", hasEmail);
            if (maskedEmail != null) entry.put("maskedEmail", maskedEmail);
            entry.put("twoFactorEnabled", twoFactorEnabled);

            accounts.put(keyFor(cleanName), entry);
            root.put("accounts", accounts);
            root.put("activeKey", keyFor(cleanName));
            writeRoot(ctx, root);
        } catch (JSONException e) {
            Log.e(TAG, "JSON error saving cloud account", e);
        }
    }

    public static synchronized void saveMicrosoftAccount(Context ctx, MinecraftAccount acc) {
        if (acc == null || acc.username == null || acc.username.trim().isEmpty()) return;
        String cleanName = acc.username.trim();
        PojavProfile.setCurrentProfile(ctx, cleanName);

        JSONObject root = readRoot(ctx);
        try {
            JSONObject accounts = root.optJSONObject("accounts");
            if (accounts == null) accounts = new JSONObject();

            JSONObject entry = new JSONObject();
            entry.put("username", cleanName);
            entry.put("uuid", acc.profileId != null ? acc.profileId : "");
            entry.put("mode", "msa");
            entry.put("serverPassword", "");
            entry.put("cloudToken", "");
            entry.put("hasEmail", false);
            entry.put("maskedEmail", "");
            entry.put("twoFactorEnabled", false);

            accounts.put(keyFor(cleanName), entry);
            root.put("accounts", accounts);
            root.put("activeKey", keyFor(cleanName));
            writeRoot(ctx, root);
        } catch (JSONException e) {
            Log.e(TAG, "JSON error saving Microsoft account", e);
        }
    }

    public static synchronized void updateSecurityMeta(
            Context ctx,
            String username,
            boolean hasEmail,
            String maskedEmail,
            boolean twoFactorEnabled
    ) {
        JSONObject root = readRoot(ctx);
        JSONObject accounts = root.optJSONObject("accounts");
        if (accounts == null) return;
        JSONObject entry = accounts.optJSONObject(keyFor(username));
        if (entry == null) return;
        try {
            entry.put("hasEmail", hasEmail);
            entry.put("maskedEmail", maskedEmail != null ? maskedEmail : "");
            entry.put("twoFactorEnabled", twoFactorEnabled);
            accounts.put(keyFor(username), entry);
            root.put("accounts", accounts);
            writeRoot(ctx, root);
        } catch (JSONException e) {
            Log.e(TAG, "Failed updating security meta", e);
        }
    }

    public static synchronized void updateSavedPassword(Context ctx, String username, String newPassword) {
        JSONObject root = readRoot(ctx);
        JSONObject accounts = root.optJSONObject("accounts");
        if (accounts == null) return;
        JSONObject entry = accounts.optJSONObject(keyFor(username));
        if (entry == null) return;
        try {
            entry.put("serverPassword", encryptSecret(ctx, newPassword));
            accounts.put(keyFor(username), entry);
            root.put("accounts", accounts);
            writeRoot(ctx, root);
        } catch (JSONException e) {
            Log.e(TAG, "Failed updating saved password", e);
        }
    }

    public static synchronized void removeAccount(Context ctx, String username) {
        if (username == null || username.trim().isEmpty()) return;
        if (Tools.DIR_ACCOUNT_NEW == null) {
            Tools.initStorageConstants(ctx.getApplicationContext());
        }
        String cleanName = username.trim();
        File accFile = new File(Tools.DIR_ACCOUNT_NEW, cleanName + ".json");
        if (accFile.exists()) {
            //noinspection ResultOfMethodCallIgnored
            accFile.delete();
        }
        PojavProfile.setCurrentProfile(ctx, null);

        JSONObject root = readRoot(ctx);
        JSONObject accounts = root.optJSONObject("accounts");
        if (accounts != null) {
            accounts.remove(keyFor(cleanName));
            try {
                root.put("accounts", accounts);
            } catch (JSONException ignored) {}
        }
        try {
            root.put("activeKey", "");
        } catch (JSONException ignored) {}
        writeRoot(ctx, root);
    }

    public static synchronized AccountMeta getMetaFor(Context ctx, String username) {
        if (username == null || username.trim().isEmpty()) return null;
        JSONObject root = readRoot(ctx);
        JSONObject accounts = root.optJSONObject("accounts");
        if (accounts == null) return null;
        JSONObject entry = accounts.optJSONObject(keyFor(username));
        if (entry == null) return null;
        AccountMeta meta = new AccountMeta();
        meta.username = entry.optString("username", username);
        meta.uuid = entry.optString("uuid", "");
        meta.mode = entry.optString("mode", "offline");
        meta.serverPassword = decryptSecret(ctx, entry.optString("serverPassword", ""));
        meta.cloudToken = entry.optString("cloudToken", "");
        meta.hasEmail = entry.optBoolean("hasEmail", false);
        meta.maskedEmail = entry.optString("maskedEmail", "");
        meta.twoFactorEnabled = entry.optBoolean("twoFactorEnabled", false);
        meta.active = keyFor(username).equals(root.optString("activeKey", ""));
        return meta;
    }

    public static synchronized AccountMeta getActiveMeta(Context ctx) {
        MinecraftAccount acc = getActiveAccount(ctx);
        if (acc == null) return null;
        AccountMeta meta = getMetaFor(ctx, acc.username);
        if (meta != null) return meta;
        AccountMeta fallback = new AccountMeta();
        fallback.username = acc.username;
        fallback.uuid = acc.profileId != null ? acc.profileId : "";
        fallback.mode = acc.isMicrosoft ? "msa" : "offline";
        fallback.active = true;
        return fallback;
    }

    public static MinecraftAccount getActiveAccount(Context ctx) {
        if (ctx == null) return null;
        if (Tools.DIR_ACCOUNT_NEW == null) {
            Tools.initStorageConstants(ctx.getApplicationContext());
        }
        String name = PojavProfile.getCurrentProfileName(ctx);
        if (name == null || name.trim().isEmpty()) return null;
        return MinecraftAccount.load(name);
    }

    public static synchronized void logoutActive(Context ctx) {
        PojavProfile.setCurrentProfile(ctx, null);
        JSONObject root = readRoot(ctx);
        try {
            root.put("activeKey", "");
            writeRoot(ctx, root);
        } catch (JSONException ignored) {}
    }
}
