package net.kdt.pojavlaunch.fragments;

import android.os.Bundle;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;

import net.kdt.pojavlaunch.R;
import net.kdt.pojavlaunch.Tools;
import net.kdt.pojavlaunch.tenkaichi.TenkaichiConfig;
import net.kdt.pojavlaunch.tenkaichi.TenkaichiContent;

public class TenkaichiRulesFragment extends Fragment {
    public static final String TAG = "TK_RULES_FRAGMENT";

    public TenkaichiRulesFragment() {
        super(R.layout.fragment_tk_rules);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        LinearLayout container = view.findViewById(R.id.tk_rules_list_container);
        int pad = dp(14);
        int gap = dp(10);

        for (TenkaichiContent.RuleItem rule : TenkaichiContent.SERVER_RULES) {
            LinearLayout card = new LinearLayout(requireContext());
            card.setOrientation(LinearLayout.VERTICAL);
            card.setBackgroundResource(R.drawable.tk_card);
            card.setPadding(pad, pad, pad, pad);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
            );
            lp.bottomMargin = gap;
            card.setLayoutParams(lp);

            TextView title = new TextView(requireContext());
            title.setText(rule.title);
            title.setTextColor(ContextCompat.getColor(requireContext(), R.color.tk_text_primary));
            title.setTextSize(14f);
            title.setTypeface(null, android.graphics.Typeface.BOLD);
            card.addView(title);

            TextView desc = new TextView(requireContext());
            desc.setText(rule.desc);
            desc.setTextColor(ContextCompat.getColor(requireContext(), R.color.tk_text_secondary));
            desc.setTextSize(12f);
            desc.setPadding(0, dp(4), 0, 0);
            card.addView(desc);

            container.addView(card);
        }

        view.findViewById(R.id.tk_rules_discord).setOnClickListener(v ->
                Tools.openURL(requireActivity(), TenkaichiConfig.LINK_DISCORD)
        );
        view.findViewById(R.id.tk_rules_wiki).setOnClickListener(v ->
                Tools.openURL(requireActivity(), TenkaichiConfig.LINK_WIKI)
        );
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
