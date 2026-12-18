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
import net.kdt.pojavlaunch.tenkaichi.TenkaichiContent;

public class TenkaichiSystemsFragment extends Fragment {
    public static final String TAG = "TK_SYSTEMS_FRAGMENT";

    public TenkaichiSystemsFragment() {
        super(R.layout.fragment_tk_systems);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        LinearLayout newsContainer = view.findViewById(R.id.tk_news_list_container);
        LinearLayout systemsContainer = view.findViewById(R.id.tk_systems_list_container);
        int pad = dp(14);
        int gap = dp(10);

        for (TenkaichiContent.NewsSlide slide : TenkaichiContent.HERO_NEWS_SLIDES) {
            LinearLayout card = makeCard(pad, gap);
            TextView badge = new TextView(requireContext());
            badge.setText(slide.badge + " · " + slide.date);
            badge.setTextColor(ContextCompat.getColor(requireContext(), R.color.tk_accent));
            badge.setTextSize(10f);
            badge.setTypeface(null, android.graphics.Typeface.BOLD);
            card.addView(badge);

            TextView title = new TextView(requireContext());
            title.setText(slide.title);
            title.setTextColor(ContextCompat.getColor(requireContext(), R.color.tk_text_primary));
            title.setTextSize(14f);
            title.setTypeface(null, android.graphics.Typeface.BOLD);
            title.setPadding(0, dp(4), 0, dp(4));
            card.addView(title);

            TextView desc = new TextView(requireContext());
            desc.setText(slide.description);
            desc.setTextColor(ContextCompat.getColor(requireContext(), R.color.tk_text_secondary));
            desc.setTextSize(12f);
            card.addView(desc);

            newsContainer.addView(card);
        }

        for (TenkaichiContent.SystemItem sys : TenkaichiContent.GAME_SYSTEMS) {
            LinearLayout card = makeCard(pad, gap);
            TextView tag = new TextView(requireContext());
            tag.setText(sys.tag);
            tag.setTextColor(ContextCompat.getColor(requireContext(), R.color.tk_emerald));
            tag.setTextSize(10f);
            tag.setTypeface(null, android.graphics.Typeface.BOLD);
            card.addView(tag);

            TextView name = new TextView(requireContext());
            name.setText(sys.name);
            name.setTextColor(ContextCompat.getColor(requireContext(), R.color.tk_text_primary));
            name.setTextSize(14f);
            name.setTypeface(null, android.graphics.Typeface.BOLD);
            name.setPadding(0, dp(4), 0, dp(4));
            card.addView(name);

            TextView desc = new TextView(requireContext());
            desc.setText(sys.desc);
            desc.setTextColor(ContextCompat.getColor(requireContext(), R.color.tk_text_secondary));
            desc.setTextSize(12f);
            card.addView(desc);

            systemsContainer.addView(card);
        }
    }

    private LinearLayout makeCard(int pad, int bottomMargin) {
        LinearLayout card = new LinearLayout(requireContext());
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackgroundResource(R.drawable.tk_card);
        card.setPadding(pad, pad, pad, pad);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
        lp.bottomMargin = bottomMargin;
        card.setLayoutParams(lp);
        return card;
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
