package net.kdt.pojavlaunch;

import android.Manifest;
import android.app.NotificationManager;
import android.content.Context;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.PopupMenu;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentContainerView;
import androidx.fragment.app.FragmentManager;

import com.kdt.mcgui.ProgressLayout;

import net.kdt.pojavlaunch.authenticator.listener.DoneListener;
import net.kdt.pojavlaunch.authenticator.listener.ErrorListener;
import net.kdt.pojavlaunch.authenticator.listener.ProgressListener;
import net.kdt.pojavlaunch.authenticator.microsoft.PresentedException;
import net.kdt.pojavlaunch.authenticator.microsoft.MicrosoftBackgroundLogin;
import net.kdt.pojavlaunch.contracts.OpenDocumentWithExtension;
import net.kdt.pojavlaunch.dmz.DmzInstaller;
import net.kdt.pojavlaunch.extra.ExtraConstants;
import net.kdt.pojavlaunch.extra.ExtraCore;
import net.kdt.pojavlaunch.extra.ExtraListener;
import net.kdt.pojavlaunch.fragments.AuthGateFragment;
import net.kdt.pojavlaunch.fragments.MainMenuFragment;
import net.kdt.pojavlaunch.fragments.MicrosoftLoginFragment;
import net.kdt.pojavlaunch.fragments.TenkaichiAccountFragment;
import net.kdt.pojavlaunch.fragments.TenkaichiRulesFragment;
import net.kdt.pojavlaunch.fragments.TenkaichiSettingsFragment;
import net.kdt.pojavlaunch.fragments.TenkaichiSystemsFragment;
import net.kdt.pojavlaunch.lifecycle.ContextAwareDoneListener;
import net.kdt.pojavlaunch.lifecycle.ContextExecutor;
import net.kdt.pojavlaunch.modloaders.modpacks.ModloaderInstallTracker;
import net.kdt.pojavlaunch.modloaders.modpacks.imagecache.IconCacheJanitor;
import net.kdt.pojavlaunch.prefs.LauncherPreferences;
import net.kdt.pojavlaunch.progresskeeper.ProgressKeeper;
import net.kdt.pojavlaunch.progresskeeper.TaskCountListener;
import net.kdt.pojavlaunch.services.ProgressServiceKeeper;
import net.kdt.pojavlaunch.tasks.AsyncMinecraftDownloader;
import net.kdt.pojavlaunch.tasks.AsyncVersionList;
import net.kdt.pojavlaunch.tasks.MinecraftDownloader;
import net.kdt.pojavlaunch.tenkaichi.TenkaichiAccountStore;
import net.kdt.pojavlaunch.tenkaichi.TenkaichiAutoUpdater;
import net.kdt.pojavlaunch.utils.NotificationUtils;
import net.kdt.pojavlaunch.value.MinecraftAccount;
import net.kdt.pojavlaunch.value.launcherprofiles.LauncherProfiles;
import net.kdt.pojavlaunch.value.launcherprofiles.MinecraftProfile;

import java.lang.ref.WeakReference;

public class LauncherActivity extends BaseActivity {
    public static final String SETTING_FRAGMENT_TAG = "SETTINGS_FRAGMENT";

    public final ActivityResultLauncher<Object> modInstallerLauncher =
            registerForActivityResult(new OpenDocumentWithExtension("jar"), (data) -> {
                if (data != null) Tools.launchModInstaller(this, data);
            });

    private FragmentContainerView mFragmentView;
    private ProgressLayout mProgressLayout;
    private ProgressServiceKeeper mProgressServiceKeeper;
    private ModloaderInstallTracker mInstallTracker;
    private NotificationManager mNotificationManager;

    private View mProfileChip;
    private TextView mProfileName;
    private TextView mProfileBadge;
    private ImageButton mBackButton;
    private View mBottomNav;
    private View mBottomDivider;

    private String mActiveTab = "home";

    private View mNavHome, mNavSystems, mNavRules, mNavAccount, mNavSettings;
    private ImageView mNavHomeIcon, mNavSystemsIcon, mNavRulesIcon, mNavAccountIcon, mNavSettingsIcon;
    private TextView mNavHomeLabel, mNavSystemsLabel, mNavRulesLabel, mNavAccountLabel, mNavSettingsLabel;

    private final FragmentManager.FragmentLifecycleCallbacks mFragmentCallbackListener =
            new FragmentManager.FragmentLifecycleCallbacks() {
                @Override
                public void onFragmentResumed(@NonNull FragmentManager fm, @NonNull Fragment f) {
                    updateChromeForFragment(f);
                }
            };

    private final ExtraListener<String> mBackPreferenceListener = (key, value) -> {
        if ("true".equals(value)) onBackPressed();
        return false;
    };

    private final ExtraListener<Boolean> mSelectAuthMethod = (key, value) -> {
        showAuthGate();
        return false;
    };

    private final ProgressListener mMsProgressListener = step -> {
        // ProgressLayout handles authentication progress automatically via ProgressKeeper
    };

    private final DoneListener mMsDoneListener = account -> {
        TenkaichiAccountStore.saveMicrosoftAccount(this, account);
        Tools.runOnUiThread(() -> {
            Toast.makeText(this, R.string.main_login_done, Toast.LENGTH_SHORT).show();
            onAuthCompleted();
        });
    };

    private final ErrorListener mMsErrorListener = errorMessage -> Tools.runOnUiThread(() -> {
        if (errorMessage instanceof PresentedException) {
            PresentedException ex = (PresentedException) errorMessage;
            Throwable cause = ex.getCause();
            if (cause == null) {
                Tools.dialog(this, getString(R.string.global_error), ex.toString(this));
            } else {
                Tools.showError(this, ex.toString(this), cause);
            }
        } else {
            Tools.showError(this, errorMessage);
        }
    });

    private final ExtraListener<Uri> mMicrosoftLoginListener = (key, value) -> {
        if (value == null) return false;
        String code = value.getQueryParameter("code");
        if (code == null || code.isEmpty()) return false;
        new MicrosoftBackgroundLogin(false, code).performLogin(
                mMsProgressListener, mMsDoneListener, mMsErrorListener
        );
        return false;
    };

    private final ExtraListener<Boolean> mLaunchGameListener = (key, value) -> {
        if (mProgressLayout.hasProcesses() || DmzInstaller.isInstalling() || DmzInstaller.isSyncingMods()) {
            Toast.makeText(this, R.string.tasks_ongoing, Toast.LENGTH_LONG).show();
            return false;
        }

        DmzInstaller.lockProfile(this);
        String selectedProfile = LauncherPreferences.DEFAULT_PREF.getString(LauncherPreferences.PREF_KEY_CURRENT_PROFILE, "");
        if (LauncherProfiles.mainProfileJson == null || !LauncherProfiles.mainProfileJson.profiles.containsKey(selectedProfile)) {
            Toast.makeText(this, R.string.error_no_version, Toast.LENGTH_LONG).show();
            return false;
        }
        MinecraftProfile prof = LauncherProfiles.mainProfileJson.profiles.get(selectedProfile);
        if (prof == null || prof.lastVersionId == null || "Unknown".equals(prof.lastVersionId)) {
            Toast.makeText(this, R.string.error_no_version, Toast.LENGTH_LONG).show();
            return false;
        }

        MinecraftAccount account = TenkaichiAccountStore.getActiveAccount(this);
        if (account == null) {
            Toast.makeText(this, R.string.no_saved_accounts, Toast.LENGTH_LONG).show();
            showAuthGate();
            return false;
        }

        warnIfSavedPasswordStale(account.username);

        String normalizedVersionId = AsyncMinecraftDownloader.normalizeVersionId(prof.lastVersionId);
        JMinecraftVersionList.Version mcVersion = AsyncMinecraftDownloader.getListedVersion(normalizedVersionId);

        if (!DmzInstaller.isPackHealthy(this)) {
            Toast.makeText(this, "Reorganizando arquivos do Tenkaichi...", Toast.LENGTH_SHORT).show();
            DmzInstaller.repairAndRun(this, () -> updateModsAndStart(mcVersion, normalizedVersionId, true));
        } else {
            updateModsAndStart(mcVersion, normalizedVersionId, true);
        }
        return false;
    };

    /** Senha trocada por fora (link do e-mail, outro aparelho): avisa o jogador. */
    private void warnIfSavedPasswordStale(String username) {
        android.content.Context ctx = getApplicationContext();
        new Thread(() -> {
            try {
                net.kdt.pojavlaunch.tenkaichi.TenkaichiAccountStore.AccountMeta meta =
                        TenkaichiAccountStore.getMetaFor(ctx, username);
                if (meta == null || meta.serverPassword.isEmpty()) return;
                net.kdt.pojavlaunch.tenkaichi.TenkaichiCloudAuth.getSecurityStatus(meta.username, meta.serverPassword);
            } catch (net.kdt.pojavlaunch.tenkaichi.TenkaichiCloudAuth.CloudAuthException e) {
                if (e.status == 401) Tools.runOnUiThread(() -> Toast.makeText(ctx,
                        "A senha desta conta mudou. Saia da conta e entre de novo.", Toast.LENGTH_LONG).show());
            } catch (Exception ignored) {
                // sem internet: segue
            }
        }, "TkPassCheck").start();
    }

    /** O jogo só abre com os jars do manifest: sem internet ou com download falho, não abre. */
    private void updateModsAndStart(
            JMinecraftVersionList.Version mcVersion,
            String normalizedVersionId,
            boolean allowRepairRetry
    ) {
        DmzInstaller.syncRemoteModsAsync(this, ok -> {
            if (isFinishing()) return;
            if (ok) {
                startDownloadWithAutoRepair(mcVersion, normalizedVersionId, allowRepairRetry);
            } else {
                Toast.makeText(this, "Não foi possível atualizar os mods. Verifique a internet e toque em Jogar de novo.", Toast.LENGTH_LONG).show();
            }
        });
    }

    private void startDownloadWithAutoRepair(
            JMinecraftVersionList.Version mcVersion,
            String normalizedVersionId,
            boolean allowRepairRetry
    ) {
        ContextAwareDoneListener delegate = new ContextAwareDoneListener(this, normalizedVersionId);
        new MinecraftDownloader().start(
                this,
                mcVersion,
                normalizedVersionId,
                new AsyncMinecraftDownloader.DoneListener() {
                    @Override
                    public void onDownloadDone() {
                        delegate.onDownloadDone();
                    }

                    @Override
                    public void onDownloadFailed(Throwable throwable) {
                        if (allowRepairRetry) {
                            Tools.runOnUiThread(() -> {
                                Toast.makeText(LauncherActivity.this, "Arquivo incorreto detectado — reorganizando tudo...", Toast.LENGTH_LONG).show();
                                DmzInstaller.repairAndRun(LauncherActivity.this, () ->
                                        updateModsAndStart(mcVersion, normalizedVersionId, false)
                                );
                            });
                        } else {
                            delegate.onDownloadFailed(throwable);
                        }
                    }
                }
        );
    }

    private final TaskCountListener mDoubleLaunchPreventionListener = taskCount -> {
        if (taskCount > 0 && mNotificationManager != null) {
            Tools.runOnUiThread(() ->
                    mNotificationManager.cancel(NotificationUtils.NOTIFICATION_ID_GAME_START)
            );
        }
    };

    private ActivityResultLauncher<String> mRequestNotificationPermissionLauncher;
    private WeakReference<Runnable> mRequestNotificationPermissionRunnable;

    @Override
    protected boolean shouldIgnoreNotch() {
        return true;
    }

    @Override
    public boolean setFullscreen() {
        return false;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        DmzInstaller.lockProfile(this);
        setContentView(R.layout.activity_pojav_launcher);

        IconCacheJanitor.runJanitor();
        mRequestNotificationPermissionLauncher = registerForActivityResult(
                new ActivityResultContracts.RequestPermission(),
                isAllowed -> {
                    if (!isAllowed) handleNoNotificationPermission();
                    else {
                        Runnable runnable = Tools.getWeakReference(mRequestNotificationPermissionRunnable);
                        if (runnable != null) runnable.run();
                    }
                }
        );
        getWindow().setBackgroundDrawable(null);
        bindViews();
        setupNavListeners();
        checkNotificationPermission();

        mNotificationManager = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        ProgressKeeper.addTaskCountListener(mDoubleLaunchPreventionListener);
        ProgressKeeper.addTaskCountListener((mProgressServiceKeeper = new ProgressServiceKeeper(this)));
        ProgressKeeper.addTaskCountListener(mProgressLayout);

        ExtraCore.addExtraListener(ExtraConstants.BACK_PREFERENCE, mBackPreferenceListener);
        ExtraCore.addExtraListener(ExtraConstants.SELECT_AUTH_METHOD, mSelectAuthMethod);
        ExtraCore.addExtraListener(ExtraConstants.LAUNCH_GAME, mLaunchGameListener);
        ExtraCore.addExtraListener(ExtraConstants.MICROSOFT_LOGIN_TODO, mMicrosoftLoginListener);

        new AsyncVersionList().getVersionList(versions -> ExtraCore.setValue(ExtraConstants.RELEASE_TABLE, versions), false);
        mInstallTracker = new ModloaderInstallTracker(this);

        mProgressLayout.observe(ProgressLayout.DOWNLOAD_MINECRAFT);
        mProgressLayout.observe(ProgressLayout.UNPACK_RUNTIME);
        mProgressLayout.observe(ProgressLayout.INSTALL_MODPACK);
        mProgressLayout.observe(ProgressLayout.AUTHENTICATE_MICROSOFT);
        mProgressLayout.observe(ProgressLayout.DOWNLOAD_VERSION_LIST);

        if (savedInstanceState == null) {
            if (TenkaichiAccountStore.getActiveAccount(this) == null) {
                showAuthGate();
            } else {
                selectTab("home");
            }
        }
        refreshProfileChip();
        DmzInstaller.installIfNeeded(this);
    }

    private void bindViews() {
        mFragmentView = findViewById(R.id.container_fragment);
        mProgressLayout = findViewById(R.id.progress_layout);
        mProfileChip = findViewById(R.id.tk_profile_chip);
        mProfileName = findViewById(R.id.tk_profile_name);
        mProfileBadge = findViewById(R.id.tk_profile_badge);
        mBackButton = findViewById(R.id.tk_back_button);
        mBottomNav = findViewById(R.id.tk_bottom_nav);
        mBottomDivider = findViewById(R.id.tk_bottom_divider);

        mNavHome = findViewById(R.id.nav_home);
        mNavSystems = findViewById(R.id.nav_systems);
        mNavRules = findViewById(R.id.nav_rules);
        mNavAccount = findViewById(R.id.nav_account);
        mNavSettings = findViewById(R.id.nav_settings);

        mNavHomeIcon = findViewById(R.id.nav_home_icon);
        mNavSystemsIcon = findViewById(R.id.nav_systems_icon);
        mNavRulesIcon = findViewById(R.id.nav_rules_icon);
        mNavAccountIcon = findViewById(R.id.nav_account_icon);
        mNavSettingsIcon = findViewById(R.id.nav_settings_icon);

        mNavHomeLabel = findViewById(R.id.nav_home_label);
        mNavSystemsLabel = findViewById(R.id.nav_systems_label);
        mNavRulesLabel = findViewById(R.id.nav_rules_label);
        mNavAccountLabel = findViewById(R.id.nav_account_label);
        mNavSettingsLabel = findViewById(R.id.nav_settings_label);
    }

    private void setupNavListeners() {
        mNavHome.setOnClickListener(v -> selectTab("home"));
        mNavSystems.setOnClickListener(v -> selectTab("systems"));
        mNavRules.setOnClickListener(v -> selectTab("rules"));
        mNavAccount.setOnClickListener(v -> selectTab("account"));
        mNavSettings.setOnClickListener(v -> selectTab("settings"));

        mBackButton.setOnClickListener(v -> {
            if (TenkaichiAccountStore.getActiveAccount(this) == null) {
                showAuthGate();
            } else {
                selectTab("home");
            }
        });

        mProfileChip.setOnClickListener(v -> showProfileMenu(v));
    }

    private void showProfileMenu(View anchor) {
        PopupMenu popup = new PopupMenu(this, anchor);
        popup.getMenu().add(0, 1, 0, "Gerenciar Conta");
        popup.getMenu().add(0, 2, 1, "Trocar Conta");
        popup.getMenu().add(0, 3, 2, "Sair da Conta");
        popup.setOnMenuItemClickListener(item -> {
            if (item.getItemId() == 1) {
                selectTab("account");
                return true;
            } else if (item.getItemId() == 2) {
                showAuthGate();
                return true;
            } else if (item.getItemId() == 3) {
                TenkaichiAccountStore.logoutActive(this);
                showAuthGate();
                return true;
            }
            return false;
        });
        popup.show();
    }

    public void showAuthGate() {
        getSupportFragmentManager().popBackStack(null, FragmentManager.POP_BACK_STACK_INCLUSIVE);
        getSupportFragmentManager().beginTransaction()
                .setReorderingAllowed(true)
                .replace(R.id.container_fragment, new AuthGateFragment(), AuthGateFragment.TAG)
                .commit();
        mBottomNav.setVisibility(View.GONE);
        mBottomDivider.setVisibility(View.GONE);
        mProfileChip.setVisibility(View.GONE);
        mBackButton.setVisibility(View.GONE);
    }

    public void onAuthCompleted() {
        refreshProfileChip();
        selectTab("home");
    }

    public void selectTab(String tab) {
        mActiveTab = tab;
        Fragment target;
        String tag;
        switch (tab) {
            case "systems":
                target = new TenkaichiSystemsFragment();
                tag = TenkaichiSystemsFragment.TAG;
                break;
            case "rules":
                target = new TenkaichiRulesFragment();
                tag = TenkaichiRulesFragment.TAG;
                break;
            case "account":
                target = new TenkaichiAccountFragment();
                tag = TenkaichiAccountFragment.TAG;
                break;
            case "settings":
                target = new TenkaichiSettingsFragment();
                tag = TenkaichiSettingsFragment.TAG;
                break;
            default:
                mActiveTab = "home";
                target = new MainMenuFragment();
                tag = MainMenuFragment.TAG;
                break;
        }
        getSupportFragmentManager().popBackStack(null, FragmentManager.POP_BACK_STACK_INCLUSIVE);
        getSupportFragmentManager().beginTransaction()
                .setReorderingAllowed(true)
                .replace(R.id.container_fragment, target, tag)
                .commit();
        updateBottomNavTint();
        refreshProfileChip();
    }

    private void updateBottomNavTint() {
        int active = ContextCompat.getColor(this, R.color.tk_accent);
        int idle = ContextCompat.getColor(this, R.color.tk_text_secondary);

        setTabStyle(mNavHomeIcon, mNavHomeLabel, "home".equals(mActiveTab), active, idle);
        setTabStyle(mNavSystemsIcon, mNavSystemsLabel, "systems".equals(mActiveTab), active, idle);
        setTabStyle(mNavRulesIcon, mNavRulesLabel, "rules".equals(mActiveTab), active, idle);
        setTabStyle(mNavAccountIcon, mNavAccountLabel, "account".equals(mActiveTab), active, idle);
        setTabStyle(mNavSettingsIcon, mNavSettingsLabel, "settings".equals(mActiveTab), active, idle);
    }

    private void setTabStyle(ImageView icon, TextView label, boolean selected, int active, int idle) {
        icon.setColorFilter(selected ? active : idle);
        label.setTextColor(selected ? active : idle);
        label.setTypeface(null, selected ? android.graphics.Typeface.BOLD : android.graphics.Typeface.NORMAL);
    }

    private void updateChromeForFragment(Fragment f) {
        boolean isAuth = f instanceof AuthGateFragment;
        boolean isMsLogin = f instanceof MicrosoftLoginFragment;
        if (isAuth) {
            mBottomNav.setVisibility(View.GONE);
            mBottomDivider.setVisibility(View.GONE);
            mProfileChip.setVisibility(View.GONE);
            mBackButton.setVisibility(View.GONE);
        } else if (isMsLogin) {
            mBottomNav.setVisibility(View.GONE);
            mBottomDivider.setVisibility(View.GONE);
            mProfileChip.setVisibility(View.GONE);
            mBackButton.setVisibility(View.VISIBLE);
        } else {
            mBottomNav.setVisibility(View.VISIBLE);
            mBottomDivider.setVisibility(View.VISIBLE);
            mProfileChip.setVisibility(View.VISIBLE);
            mBackButton.setVisibility(View.GONE);
            refreshProfileChip();
            updateBottomNavTint();
        }
    }

    private void refreshProfileChip() {
        TenkaichiAccountStore.AccountMeta meta = TenkaichiAccountStore.getActiveMeta(this);
        if (meta == null) {
            mProfileName.setText("Entrar");
            mProfileBadge.setVisibility(View.GONE);
            return;
        }
        mProfileName.setText(meta.username);
        mProfileBadge.setVisibility(View.VISIBLE);
        boolean isMsa = "msa".equals(meta.mode);
        mProfileBadge.setText(isMsa ? "ORIG" : "PIRATA");
        mProfileBadge.setBackgroundResource(isMsa ? R.drawable.tk_badge_emerald : R.drawable.tk_badge_amber);
        mProfileBadge.setTextColor(ContextCompat.getColor(this, isMsa ? R.color.tk_emerald : R.color.tk_accent));
    }

    @Override
    protected void onResume() {
        super.onResume();
        ContextExecutor.setActivity(this);
        mInstallTracker.attach();
        refreshProfileChip();
        // o app fica dias aberto em segundo plano: ao voltar, procura versão nova de novo
        TenkaichiAutoUpdater.checkForUpdates(this);
    }

    @Override
    protected void onPause() {
        super.onPause();
        ContextExecutor.clearActivity();
        mInstallTracker.detach();
    }

    @Override
    protected void onStart() {
        super.onStart();
        getSupportFragmentManager().registerFragmentLifecycleCallbacks(mFragmentCallbackListener, true);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        mProgressLayout.cleanUpObservers();
        ProgressKeeper.removeTaskCountListener(mProgressLayout);
        ProgressKeeper.removeTaskCountListener(mProgressServiceKeeper);
        ExtraCore.removeExtraListenerFromValue(ExtraConstants.BACK_PREFERENCE, mBackPreferenceListener);
        ExtraCore.removeExtraListenerFromValue(ExtraConstants.SELECT_AUTH_METHOD, mSelectAuthMethod);
        ExtraCore.removeExtraListenerFromValue(ExtraConstants.LAUNCH_GAME, mLaunchGameListener);
        ExtraCore.removeExtraListenerFromValue(ExtraConstants.MICROSOFT_LOGIN_TODO, mMicrosoftLoginListener);
        getSupportFragmentManager().unregisterFragmentLifecycleCallbacks(mFragmentCallbackListener);
    }

    @Override
    public void onBackPressed() {
        MicrosoftLoginFragment ms = (MicrosoftLoginFragment) getVisibleFragment(MicrosoftLoginFragment.TAG);
        if (ms != null) {
            if (ms.canGoBack()) {
                ms.goBack();
                return;
            }
            super.onBackPressed();
            return;
        }
        Fragment current = getSupportFragmentManager().findFragmentById(mFragmentView.getId());
        if (current instanceof MainMenuFragment || current instanceof AuthGateFragment) {
            finish();
            return;
        }
        if (TenkaichiAccountStore.getActiveAccount(this) != null && !(current instanceof MainMenuFragment)) {
            selectTab("home");
            return;
        }
        super.onBackPressed();
    }

    @Override
    public void onAttachedToWindow() {
        LauncherPreferences.computeNotchSize(this);
    }

    private Fragment getVisibleFragment(String tag) {
        Fragment fragment = getSupportFragmentManager().findFragmentByTag(tag);
        if (fragment != null && fragment.isVisible()) return fragment;
        return null;
    }

    private void checkNotificationPermission() {
        if (LauncherPreferences.PREF_SKIP_NOTIFICATION_PERMISSION_CHECK || checkForNotificationPermission()) {
            return;
        }
        if (ActivityCompat.shouldShowRequestPermissionRationale(this, Manifest.permission.POST_NOTIFICATIONS)) {
            showNotificationPermissionReasoning();
            return;
        }
        askForNotificationPermission(null);
    }

    private void showNotificationPermissionReasoning() {
        new AlertDialog.Builder(this)
                .setTitle(R.string.notification_permission_dialog_title)
                .setMessage(R.string.notification_permission_dialog_text)
                .setPositiveButton(android.R.string.ok, (d, w) -> askForNotificationPermission(null))
                .setNegativeButton(android.R.string.cancel, (d, w) -> handleNoNotificationPermission())
                .show();
    }

    private void handleNoNotificationPermission() {
        LauncherPreferences.PREF_SKIP_NOTIFICATION_PERMISSION_CHECK = true;
        LauncherPreferences.DEFAULT_PREF.edit()
                .putBoolean(LauncherPreferences.PREF_KEY_SKIP_NOTIFICATION_CHECK, true)
                .apply();
        Toast.makeText(this, R.string.notification_permission_toast, Toast.LENGTH_LONG).show();
    }

    public boolean checkForNotificationPermission() {
        return Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(
                this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_DENIED;
    }

    public void askForNotificationPermission(Runnable onSuccessRunnable) {
        if (Build.VERSION.SDK_INT < 33) return;
        if (onSuccessRunnable != null) {
            mRequestNotificationPermissionRunnable = new WeakReference<>(onSuccessRunnable);
        }
        mRequestNotificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS);
    }
}
