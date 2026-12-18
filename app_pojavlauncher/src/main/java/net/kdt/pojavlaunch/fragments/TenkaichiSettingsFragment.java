package net.kdt.pojavlaunch.fragments;

import static net.kdt.pojavlaunch.Tools.openPath;
import static net.kdt.pojavlaunch.Tools.shareLog;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import net.kdt.pojavlaunch.CustomControlsActivity;
import net.kdt.pojavlaunch.R;
import net.kdt.pojavlaunch.Tools;
import net.kdt.pojavlaunch.prefs.screens.LauncherPreferenceFragment;

import java.io.File;

public class TenkaichiSettingsFragment extends Fragment {
    public static final String TAG = "TK_SETTINGS_FRAGMENT";

    public TenkaichiSettingsFragment() {
        super(R.layout.fragment_tk_settings);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        view.findViewById(R.id.tk_set_controls).setOnClickListener(v ->
                startActivity(new Intent(requireContext(), CustomControlsActivity.class))
        );
        view.findViewById(R.id.tk_set_folder).setOnClickListener(v ->
                openPath(requireContext(), new File(Tools.DIR_GAME_NEW), false)
        );
        view.findViewById(R.id.tk_set_logs).setOnClickListener(v ->
                shareLog(requireContext())
        );

        if (getChildFragmentManager().findFragmentById(R.id.tk_preferences_container) == null) {
            getChildFragmentManager().beginTransaction()
                    .replace(R.id.tk_preferences_container, new LauncherPreferenceFragment())
                    .commit();
        }
    }
}
