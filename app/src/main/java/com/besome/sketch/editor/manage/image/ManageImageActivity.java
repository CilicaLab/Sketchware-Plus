package com.besome.sketch.editor.manage.image;

import android.app.Activity;
import android.content.Context;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;

import androidx.activity.OnBackPressedCallback;
import androidx.annotation.NonNull;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentManager;
import androidx.fragment.app.FragmentPagerAdapter;
import androidx.viewpager.widget.ViewPager;

import com.besome.sketch.lib.base.BaseAppCompatActivity;

import java.lang.ref.WeakReference;

import a.a.a.MA;
import a.a.a.Op;
import a.a.a.fu;
import a.a.a.mB;
import a.a.a.pu;
import sketchware.plus.R;
import sketchware.plus.databinding.ManageImageBinding;

public class ManageImageActivity extends BaseAppCompatActivity implements ViewPager.OnPageChangeListener {
    private String sc_id;
    private pu projectImagesFragment;
    private fu collectionImagesFragment;
    private ManageImageBinding binding;

    public static int getImageGridColumnCount(Context context) {
        var displayMetrics = context.getResources().getDisplayMetrics();
        return (int) (displayMetrics.widthPixels / displayMetrics.density) / 100;
    }

    @Override
    public void onPageScrollStateChanged(int state) {
    }

    @Override
    public void onPageScrolled(int position, float positionOffset, int positionOffsetPixels) {
    }

    public void f(int i) {
        binding.viewPager.setCurrentItem(i);
    }

    public fu l() {
        return collectionImagesFragment;
    }

    public pu m() {
        return projectImagesFragment;
    }

    @Override
    public void onBackPressed() {
        getOnBackPressedDispatcher().onBackPressed();
    }

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ManageImageBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                if (projectImagesFragment != null && projectImagesFragment.isSelecting) {
                    projectImagesFragment.a(false);
                } else if (collectionImagesFragment != null && collectionImagesFragment.isSelecting()) {
                    collectionImagesFragment.unselectAll();
                    binding.layoutBtnImport.setVisibility(View.GONE);
                } else {
                    k();
                    new Handler(Looper.getMainLooper()).postDelayed(() -> new SaveImagesAsyncTask(ManageImageActivity.this).execute(), 500L);
                }
            }
        });

        if (!super.isStoragePermissionGranted()) {
            finish();
        }

        setSupportActionBar(binding.topAppBar);
        binding.topAppBar.setTitle(R.string.design_actionbar_title_manager_image);
        binding.topAppBar.setNavigationOnClickListener(v -> {
            if (!mB.a()) {
                onBackPressed();
            }
        });
        if (savedInstanceState == null) {
            sc_id = getIntent().getStringExtra("sc_id");
        } else {
            sc_id = savedInstanceState.getString("sc_id");
        }

        binding.viewPager.setAdapter(new PagerAdapter(getSupportFragmentManager()));
        binding.viewPager.setOffscreenPageLimit(2);
        binding.viewPager.addOnPageChangeListener(this);
        binding.tabLayout.setupWithViewPager(binding.viewPager);
    }

    @Override
    public void onResume() {
        super.onResume();
        if (!super.isStoragePermissionGranted()) {
            finish();
        }
    }

    @Override
    public void onSaveInstanceState(Bundle outState) {
        outState.putString("sc_id", sc_id);
        super.onSaveInstanceState(outState);
    }

    @Override
    public void onPageSelected(int position) {
        binding.layoutBtnGroup.setVisibility(View.GONE);
        binding.layoutBtnImport.setVisibility(View.GONE);

        boolean isGlass = sketchware.plus.utility.theme.ThemeManager.isManagementGlassFabEnabled(this)
                && android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU;
        if (binding.composeGlassFabContainer != null) {
            binding.composeGlassFabContainer.setVisibility(isGlass && position == 0 ? View.VISIBLE : View.GONE);
            if (isGlass && position == 0) {
                dev.chrisbanes.insetter.Insetter.builder().margin(androidx.core.view.WindowInsetsCompat.Type.navigationBars()).applyToView(binding.composeGlassFabContainer);
                sketchware.plus.ui.glass.ManagementGlassFabHelper.setupGlassFab(
                    binding.composeGlassFabContainer,
                    () -> binding.fab.performClick(),
                    () -> {
                        android.content.Intent intent = new android.content.Intent(this, sketchware.plus.activities.settings.SettingsActivity.class);
                        intent.putExtra(sketchware.plus.activities.settings.SettingsActivity.FRAGMENT_TAG_EXTRA, sketchware.plus.activities.settings.SettingsActivity.SETTINGS_APPEARANCE_FRAGMENT);
                        startActivity(intent);
                    },
                    "Add Image"
                );
                collectionImagesFragment.unselectAll();
            } else if (position != 0) {
                projectImagesFragment.a(false);
            }
        }
        if (isGlass) {
            binding.fab.setVisibility(View.GONE);
        } else {
            if (position == 0) {
                binding.fab.setVisibility(View.VISIBLE);
                binding.fab.animate().translationY(0F).setDuration(200L).start();
                binding.fab.show();
                collectionImagesFragment.unselectAll();
            } else {
                binding.fab.animate().translationY(400F).setDuration(200L).start();
                binding.fab.hide();
                projectImagesFragment.a(false);
            }
        }
    }

    private static class SaveImagesAsyncTask extends MA {
        private final WeakReference<ManageImageActivity> activity;

        public SaveImagesAsyncTask(ManageImageActivity activity) {
            super(activity);
            this.activity = new WeakReference<>(activity);
            activity.a(this);
        }

        @Override
        public void a() {
            var activity = this.activity.get();
            if (activity != null) {
                activity.h();
                activity.setResult(Activity.RESULT_OK);
                activity.finish();
            }
            Op.g().d();
        }

        @Override
        public void b() {
            var activity = this.activity.get();
            if (activity != null) {
                activity.projectImagesFragment.saveImages();
            }
        }

        @Override
        public void a(String str) {
            var activity = this.activity.get();
            if (activity != null) {
                activity.h();
            }
        }
    }

    private class PagerAdapter extends FragmentPagerAdapter {
        private final String[] labels;

        public PagerAdapter(FragmentManager manager) {
            super(manager);
            labels = new String[2];
            labels[0] = getString(R.string.design_manager_tab_title_this_project);
            labels[1] = getString(R.string.design_manager_tab_title_my_collection);
        }

        @Override
        public int getCount() {
            return 2;
        }

        @Override
        @NonNull
        public Object instantiateItem(@NonNull ViewGroup container, int position) {
            Fragment fragment = (Fragment) super.instantiateItem(container, position);
            if (position == 0) {
                projectImagesFragment = (pu) fragment;
            } else {
                collectionImagesFragment = (fu) fragment;
            }
            return fragment;
        }

        @Override
        @NonNull
        public Fragment getItem(int position) {
            if (position != 0) {
                return new fu();
            }
            return new pu();
        }

        @Override
        public CharSequence getPageTitle(int position) {
            return labels[position];
        }
    }
}
