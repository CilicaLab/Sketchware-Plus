package sketchware.plus.activities.about;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Bundle;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.viewpager2.adapter.FragmentStateAdapter;
import androidx.viewpager2.widget.ViewPager2;

import com.besome.sketch.lib.base.BaseAppCompatActivity;
import com.google.android.material.tabs.TabLayoutMediator;
import com.google.gson.Gson;

import mod.hey.studios.util.Helper;
import sketchware.plus.R;
import sketchware.plus.activities.about.fragments.BetaChangesFragment;
import sketchware.plus.activities.about.fragments.ChangeLogFragment;
import sketchware.plus.activities.about.fragments.TeamFragment;
import sketchware.plus.activities.about.models.AboutAppViewModel;
import sketchware.plus.activities.about.models.AboutResponseModel;
import sketchware.plus.databinding.ActivityAboutAppBinding;
import sketchware.plus.utility.Network;

public class AboutActivity extends BaseAppCompatActivity {

    private final Network network = new Network();
    public AboutAppViewModel aboutAppData;
    private ActivityAboutAppBinding binding;
    private SharedPreferences sharedPref;

    @Override
    public void onCreate(Bundle savedInstanceState) {
        enableEdgeToEdgeNoContrast();
        super.onCreate(savedInstanceState);

        binding = ActivityAboutAppBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        binding.toolbar.setNavigationOnClickListener(v -> finish());

        aboutAppData = new ViewModelProvider(this).get(AboutAppViewModel.class);
        sharedPref = getSharedPreferences("AppData", Activity.MODE_PRIVATE);

        initViews();
        initData();
    }

    private void initViews() {
        binding.toolbar.setNavigationOnClickListener(Helper.getBackPressedClickListener(this));
        binding.discordButton.setOnClickListener(v -> {
            String remoteLink = aboutAppData.getDiscordInviteLink().getValue();
            String fallbackLink = Helper.getResString(R.string.link_discord_invite);

            String discordLink = (binding.viewPager.getCurrentItem() == 2 || remoteLink == null || remoteLink.isEmpty())
                    ? fallbackLink
                    : remoteLink;

            if (!discordLink.isEmpty()) {
                startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(discordLink)));
            }
        });
        AboutAdapter adapter = new AboutAdapter(this);
        binding.viewPager.setOffscreenPageLimit(3);
        binding.viewPager.setAdapter(adapter);

        String[] tabTitles = new String[]{
                Helper.getResString(R.string.about_team_title),
                Helper.getResString(R.string.about_changelog_title),
                Helper.getResString(R.string.about_beta_changes_title)
        };

        new TabLayoutMediator(binding.tabLayout, binding.viewPager, (tab, position) -> tab.setText(tabTitles[position])).attach();

        binding.viewPager.registerOnPageChangeCallback(new ViewPager2.OnPageChangeCallback() {
            @Override
            public void onPageSelected(int position) {
                if (position == 0) {
                    binding.discordButton.extend();
                } else {
                    binding.discordButton.shrink();
                }
            }
        });

        String toSelect = getIntent().getStringExtra("select");
        if (toSelect != null) {
            if ("changelog".equals(toSelect)) {
                binding.viewPager.setCurrentItem(1);
            } else if ("betaChanges".equals(toSelect)) {
                binding.viewPager.setCurrentItem(2);
            }
        }
    }

    private void initData() {
        network.get(Helper.getResString(R.string.link_about_team), networkResponse -> {
            String dataToParse = (networkResponse != null)
                    ? networkResponse
                    : sharedPref.getString("aboutData", null);

            if (networkResponse != null) {
                sharedPref.edit().putString("aboutData", networkResponse).apply();
            }

            if (dataToParse == null) return;

            try {
                Gson gson = new Gson();
                AboutResponseModel aboutResponseModel = gson.fromJson(dataToParse, AboutResponseModel.class);
                aboutAppData.setDiscordInviteLink(aboutResponseModel.getDiscordInviteLink());
                aboutAppData.setTeamMembers(aboutResponseModel.getTeam());
                aboutAppData.setChangelog(aboutResponseModel.getChangelog());
            } catch (Exception e) {
                e.printStackTrace();
            }
        });
    }

    // ----------------- classes ----------------- //

    public static class AboutAdapter extends FragmentStateAdapter {
        public AboutAdapter(AppCompatActivity activity) {
            super(activity);
        }

        @NonNull
        @Override
        public Fragment createFragment(int position) {
            return switch (position) {
                case 1 -> new ChangeLogFragment();
                case 2 -> new BetaChangesFragment();
                default -> new TeamFragment();
            };
        }

        @Override
        public int getItemCount() {
            return 3;
        }
    }
}
