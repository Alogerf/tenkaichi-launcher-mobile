package net.kdt.pojavlaunch.fragments;

import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;

import net.kdt.pojavlaunch.CustomControlsActivity;
import net.kdt.pojavlaunch.LauncherActivity;
import net.kdt.pojavlaunch.R;
import net.kdt.pojavlaunch.Tools;
import net.kdt.pojavlaunch.dmz.DmzInstaller;
import net.kdt.pojavlaunch.extra.ExtraConstants;
import net.kdt.pojavlaunch.extra.ExtraCore;
import net.kdt.pojavlaunch.tenkaichi.TenkaichiConfig;
import net.kdt.pojavlaunch.tenkaichi.TenkaichiContent;
import net.kdt.pojavlaunch.tenkaichi.TenkaichiServerPing;

public class MainMenuFragment extends Fragment {
    public static final String TAG = "MainMenuFragment";

    private final Handler mHandler = new Handler(Looper.getMainLooper());
    private int mNewsIndex = 0;
    private boolean mPinging = false;

    private View mStatusDot;
    private TextView mStatusText;
    private TextView mStatusVersion;
    private TextView mInstallingNotice;
    private View mPlayButton;
    private TextView mPlayLabel;
    private TextView mNewsBadge;
    private TextView mNewsTitle;

    private final Runnable mNewsTicker = new Runnable() {
        @Override
        public void run() {
            if (!isAdded()) return;
            mNewsIndex = (mNewsIndex + 1) % TenkaichiContent.HERO_NEWS_SLIDES.length;
            bindNewsSlide();
            mHandler.postDelayed(this, 6500);
        }
    };

    private final Runnable mInstallWatcher = new Runnable() {
        @Override
        public void run() {
            if (!isAdded()) return;
            updateInstallState();
            mHandler.postDelayed(this, 1000);
        }
    };

    public MainMenuFragment() {
        super(R.layout.fragment_launcher);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        mStatusDot = view.findViewById(R.id.tk_status_dot);
        mStatusText = view.findViewById(R.id.tk_status_text);
        mStatusVersion = view.findViewById(R.id.tk_status_version);
        mInstallingNotice = view.findViewById(R.id.tk_installing_notice);
        mPlayButton = view.findViewById(R.id.tk_play_button);
        mPlayLabel = view.findViewById(R.id.tk_play_button_label);
        mNewsBadge = view.findViewById(R.id.tk_news_badge);
        mNewsTitle = view.findViewById(R.id.tk_news_title);

        View statusChip = view.findViewById(R.id.tk_server_status_chip);
        View btnStore = view.findViewById(R.id.tk_btn_store);
        View btnDiscord = view.findViewById(R.id.tk_btn_discord);
        View btnControls = view.findViewById(R.id.tk_btn_controls);
        View newsCard = view.findViewById(R.id.tk_news_card);
        View btnUpdate = view.findViewById(R.id.tk_btn_update);
        btnUpdate.setOnClickListener(v -> net.kdt.pojavlaunch.tenkaichi.TenkaichiAutoUpdater.checkForUpdatesManual(requireActivity()));

        statusChip.setOnClickListener(v -> refreshServerStatus());
        mPlayButton.setOnClickListener(v -> {
            if (DmzInstaller.isInstalling()) return;
            ExtraCore.setValue(ExtraConstants.LAUNCH_GAME, true);
        });
        btnStore.setOnClickListener(v -> Tools.openURL(requireActivity(), TenkaichiConfig.LINK_STORE));
        btnDiscord.setOnClickListener(v -> Tools.openURL(requireActivity(), TenkaichiConfig.LINK_DISCORD));
        btnControls.setOnClickListener(v -> startActivity(new Intent(requireContext(), CustomControlsActivity.class)));
        newsCard.setOnClickListener(v -> {
            if (getActivity() instanceof LauncherActivity) {
                ((LauncherActivity) getActivity()).selectTab("systems");
            }
        });

        bindNewsSlide();
        updateInstallState();
        refreshServerStatus();
    }

    private void bindNewsSlide() {
        if (mNewsBadge == null || mNewsTitle == null) return;
        TenkaichiContent.NewsSlide slide = TenkaichiContent.HERO_NEWS_SLIDES[mNewsIndex];
        mNewsBadge.setText(slide.badge);
        mNewsTitle.setText(slide.title);
    }

    private void updateInstallState() {
        boolean installing = DmzInstaller.isInstalling();
        if (mInstallingNotice != null) {
            mInstallingNotice.setVisibility(installing ? View.VISIBLE : View.GONE);
        }
        if (mPlayButton != null) {
            mPlayButton.setEnabled(!installing);
        }
        if (mPlayLabel != null) {
            mPlayLabel.setText(installing ? "PREPARANDO PACK..." : "JOGAR AGORA");
        }
    }

    private void refreshServerStatus() {
        if (mPinging || !isAdded()) return;
        mPinging = true;
        if (mStatusText != null) mStatusText.setText("Verificando...");
        if (mStatusDot != null) mStatusDot.setBackgroundResource(R.drawable.tk_badge_amber);

        TenkaichiServerPing.pingAsync(status -> {
            mPinging = false;
            if (!isAdded() || mStatusText == null) return;
            if (status.online) {
                mStatusText.setText("Online");
                mStatusText.setTextColor(ContextCompat.getColor(requireContext(), R.color.tk_text_primary));
                mStatusDot.setBackgroundResource(R.drawable.tk_badge_emerald);
                mStatusVersion.setText(TenkaichiConfig.MC_VERSION);
            } else {
                mStatusText.setText("Offline");
                mStatusText.setTextColor(ContextCompat.getColor(requireContext(), R.color.tk_rose));
                mStatusDot.setBackgroundResource(R.drawable.tk_badge_rose);
                mStatusVersion.setText(TenkaichiConfig.MC_VERSION);
            }
        });
    }

    @Override
    public void onResume() {
        super.onResume();
        mHandler.postDelayed(mNewsTicker, 6500);
        mHandler.post(mInstallWatcher);
    }

    @Override
    public void onPause() {
        super.onPause();
        mHandler.removeCallbacks(mNewsTicker);
        mHandler.removeCallbacks(mInstallWatcher);
    }
}
