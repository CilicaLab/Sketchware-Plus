package sketchware.plus.activities.main.activities;

import android.Manifest;
import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.CountDownTimer;
import android.os.Environment;
import android.provider.Settings;
import android.util.Log;
import android.view.HapticFeedbackConstants;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.OvershootInterpolator;
import android.widget.ImageView;
import android.widget.Toast;

import androidx.activity.OnBackPressedCallback;
import androidx.annotation.IdRes;
import androidx.annotation.NonNull;
import androidx.appcompat.app.ActionBarDrawerToggle;
import androidx.core.app.ActivityCompat;
import androidx.core.splashscreen.SplashScreen;
import androidx.drawerlayout.widget.DrawerLayout;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentManager;
import androidx.fragment.app.FragmentTransaction;
import androidx.interpolator.view.animation.FastOutSlowInInterpolator;

import com.google.android.material.bottomnavigation.BottomNavigationView;

import com.besome.sketch.lib.base.BasePermissionAppCompatActivity;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.snackbar.Snackbar;
import com.google.firebase.FirebaseApp;
import com.google.firebase.analytics.FirebaseAnalytics;
import com.google.firebase.messaging.FirebaseMessaging;

import java.io.File;
import java.io.IOException;
import java.util.Objects;

import a.a.a.DB;
import a.a.a.GB;
import mod.hey.studios.project.backup.BackupFactory;
import mod.hey.studios.project.backup.BackupRestoreManager;
import mod.hey.studios.util.Helper;
import mod.hilal.saif.activities.tools.ConfigActivity;
import mod.tyron.backup.SingleCopyTask;
import sketchware.plus.R;
import sketchware.plus.activities.about.AboutActivity;
import sketchware.plus.activities.main.fragments.projects.ProjectsFragment;
import sketchware.plus.activities.main.fragments.explore.ExploreFragment;
import sketchware.plus.ai.mcp.McpServer;
import sketchware.plus.ai.mcp.McpService;
import sketchware.plus.ai.mcp.TunnelManager;
import sketchware.plus.databinding.MainBinding;
import sketchware.plus.lib.base.BottomSheetDialogView;
import sketchware.plus.store.activities.LoginActivity;
import sketchware.plus.store.activities.ProfileActivity;
import sketchware.plus.store.activities.UploadActivity;
import sketchware.plus.store.auth.SessionManager;
import sketchware.plus.store.repository.RepositoryProvider;
import sketchware.plus.utility.DataResetter;
import sketchware.plus.utility.FirebaseUtil;
import sketchware.plus.utility.FileUtil;
import sketchware.plus.utility.SketchwareUtil;
import sketchware.plus.utility.UI;

public class MainActivity extends BasePermissionAppCompatActivity {
    private static final String PROJECTS_FRAGMENT_TAG = "projects_fragment";
    private static final String EXPLORE_FRAGMENT_TAG = "explore_fragment";
    private ActionBarDrawerToggle drawerToggle;
    private DB u;
    private Snackbar storageAccessDenied;
    private MainBinding binding;
    private final OnBackPressedCallback closeDrawer = new OnBackPressedCallback(true) {
        @Override
        public void handleOnBackPressed() {
            setEnabled(false);
            binding.drawerLayout.closeDrawers();
        }
    };
    private ProjectsFragment projectsFragment;
    private ExploreFragment exploreFragment;
    private Fragment activeFragment;
    @IdRes
    private int currentNavItemId = R.id.item_projects;


    @Override
    // onRequestPermissionsResult but for Storage access only, and only when granted
    public void g(int i) {
        if (i == 9501) {
            allFilesAccessCheck();

            if (activeFragment instanceof ProjectsFragment) {
                projectsFragment.refreshProjectsList();
            }
        }
    }

    @Override
    public void h(int i) {
        Intent intent = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
        intent.setData(Uri.parse("package:" + getApplicationContext().getPackageName()));
        startActivityForResult(intent, i);
    }

    @Override
    public void l() {
    }

    @Override
    public void m() {
    }

    public void n() {
        if (activeFragment instanceof ProjectsFragment) {
            projectsFragment.refreshProjectsList();
        }
    }

    @Override
    public void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode == RESULT_OK) {
            switch (requestCode) {
                case 105:
                    DataResetter.a(this, data.getBooleanExtra("onlyConfig", true));
                    break;

                case 111:
                    invalidateOptionsMenu();
                    break;

                case 113:
                    if (data != null && data.getBooleanExtra("not_show_popup_anymore", false)) {
                        u.a("U1I2", (Object) false);
                    }
                    break;

                case 212:
                    if (!(data.getStringExtra("save_as_new_id") == null ? "" : data.getStringExtra("save_as_new_id")).isEmpty() && isStoragePermissionGranted()) {
                        if (activeFragment instanceof ProjectsFragment) {
                            projectsFragment.refreshProjectsList();
                        }
                    }
                    break;
            }
        }
    }

    @Override
    public void onConfigurationChanged(@NonNull Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        drawerToggle.onConfigurationChanged(newConfig);
    }

    @Override
    public void onCreate(Bundle savedInstanceState) {
        SplashScreen.installSplashScreen(this);
        super.onCreate(savedInstanceState);
        enableEdgeToEdgeNoContrast();

        binding = MainBinding.inflate(getLayoutInflater());

        setContentView(binding.getRoot());
        setSupportActionBar(binding.toolbar);

        binding.statusBarOverlapper.setMinimumHeight(UI.getStatusBarHeight(this));
        UI.addSystemWindowInsetToPadding(binding.appbar, true, false, true, false);

        u = new DB(getApplicationContext(), "U1");
        int u1I0 = u.a("U1I0", -1);
        long u1I1 = u.e("U1I1");
        if (u1I1 <= 0) {
            u.a("U1I1", System.currentTimeMillis());
        }
        if (System.currentTimeMillis() - u1I1 > /* (a day) */ 1000 * 60 * 60 * 24) {
            u.a("U1I0", Integer.valueOf(u1I0 + 1));
        }

        Objects.requireNonNull(getSupportActionBar()).setDisplayHomeAsUpEnabled(true);
        getSupportActionBar().setTitle(null);

        drawerToggle = new ActionBarDrawerToggle(this, binding.drawerLayout, R.string.app_name, R.string.app_name);
        binding.drawerLayout.addDrawerListener(drawerToggle);
        binding.drawerLayout.addDrawerListener(new DrawerLayout.DrawerListener() {
            @Override
            public void onDrawerSlide(@NonNull View drawerView, float slideOffset) {
            }

            @Override
            public void onDrawerOpened(@NonNull View drawerView) {
                closeDrawer.setEnabled(true);
                getOnBackPressedDispatcher().addCallback(closeDrawer);
            }

            @Override
            public void onDrawerClosed(@NonNull View drawerView) {
            }

            @Override
            public void onDrawerStateChanged(int newState) {
            }
        });

        if (Intent.ACTION_VIEW.equals(getIntent().getAction())) {
            Uri data = getIntent().getData();
            if (data != null) {
                new SingleCopyTask(this, new SingleCopyTask.CallBackTask() {
                    @Override
                    public void onCopyPreExecute() {
                    }

                    @Override
                    public void onCopyProgressUpdate(int progress) {
                    }

                    @Override
                    public void onCopyPostExecute(@NonNull String path, boolean wasSuccessful, @NonNull String reason) {
                        if (wasSuccessful) {
                            BackupRestoreManager manager = new BackupRestoreManager(MainActivity.this, projectsFragment);

                            if (BackupFactory.zipContainsFile(path, "local_libs")) {
                                new MaterialAlertDialogBuilder(MainActivity.this)
                                        .setTitle("Warning")
                                        .setMessage(BackupRestoreManager.getRestoreIntegratedLocalLibrariesMessage(false, -1, -1, null))
                                        .setPositiveButton("Copy", (dialog, which) -> manager.doRestore(path, true))
                                        .setNegativeButton("Don't copy", (dialog, which) -> manager.doRestore(path, false))
                                        .setNeutralButton(R.string.common_word_cancel, null)
                                        .show();
                            } else {
                                manager.doRestore(path, true);
                            }

                            // Clear intent so it doesn't duplicate
                            getIntent().setData(null);
                        } else {
                            SketchwareUtil.toastError("Failed to copy backup file to temporary location: " + reason, Toast.LENGTH_LONG);
                        }
                    }
                }).copyFile(data);
            }
        } else if (!ConfigActivity.isSettingEnabled(ConfigActivity.SETTING_CRITICAL_UPDATE_REMINDER)) {
            BottomSheetDialogView bottomSheetDialog = getBottomSheetDialogView();
            bottomSheetDialog.setPositiveButtonText("View changes");
            bottomSheetDialog.getPositiveButton().setEnabled(true);

            bottomSheetDialog.setOnDismissListener(dialog -> {
                boolean hasStorageAccess = isStoragePermissionGranted();
                if (!hasStorageAccess) {
                    showNoticeNeedStorageAccess();
                } else {
                    allFilesAccessCheck();
                }
            });

            if (!isFinishing()) bottomSheetDialog.show();
        } else {
            boolean hasStorageAccess = isStoragePermissionGranted();
            if (!hasStorageAccess) {
                showNoticeNeedStorageAccess();
            }
            if (hasStorageAccess) {
                allFilesAccessCheck();
            }
        }

        binding.bottomNav.setOnItemSelectedListener(item -> {
            int id = item.getItemId();
            performTabHapticAndAnimation(id);
            if (id == R.id.item_projects) {
                navigateToProjectsFragment();
                return true;
            } else if (id == R.id.item_explore) {
                navigateToExploreFragment();
                return true;
            }
            return false;
        });

        binding.bottomNav.setOnItemReselectedListener(item -> {
            int id = item.getItemId();
            performTabHapticAndAnimation(id);
            if (id == R.id.item_explore && exploreFragment != null) {
                exploreFragment.refresh();
            }
        });

        if (savedInstanceState != null) {
            projectsFragment = (ProjectsFragment) getSupportFragmentManager().findFragmentByTag(PROJECTS_FRAGMENT_TAG);
            exploreFragment = (ExploreFragment) getSupportFragmentManager().findFragmentByTag(EXPLORE_FRAGMENT_TAG);
            currentNavItemId = savedInstanceState.getInt("selected_tab_id");
            Fragment current = getFragmentForNavId(currentNavItemId);
            if (current instanceof ProjectsFragment) {
                navigateToProjectsFragment();
            } else if (current instanceof ExploreFragment) {
                navigateToExploreFragment();
            }

            checkAndStartAutoStartNgrok();
            return;
        }

        navigateToProjectsFragment();
        checkAndStartAutoStartNgrok();
    }

    private void checkAndStartAutoStartNgrok() {
        if (TunnelManager.getInstance().shouldAutoStartNgrok(this, TunnelManager.AUTOSTART_APP)) {
            Intent serviceIntent = new Intent(this, McpService.class);
            serviceIntent.setAction(McpService.ACTION_START);
            serviceIntent.putExtra(McpService.EXTRA_SC_ID, "system");
            serviceIntent.putExtra(McpService.EXTRA_PORT, McpServer.DEFAULT_PORT);
            String key = TunnelManager.getInstance().getOrCreateBearerKeyDecrypted(this);
            serviceIntent.putExtra(McpService.EXTRA_API_KEY, key);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                startForegroundService(serviceIntent);
            } else {
                startService(serviceIntent);
            }
        }
    }

    private Fragment getFragmentForNavId(int navItemId) {
        if (navItemId == R.id.item_projects) {
            return projectsFragment;
        } else if (navItemId == R.id.item_explore) {
            return exploreFragment;
        }
        throw new IllegalArgumentException();
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putInt("selected_tab_id", currentNavItemId);
    }

    private void navigateToProjectsFragment() {
        if (projectsFragment == null) {
            projectsFragment = new ProjectsFragment();
        }

        binding.appbar.setVisibility(View.VISIBLE);
        binding.projectsHeaderContainer.setVisibility(View.VISIBLE);
        binding.exploreHeaderContainer.setVisibility(View.GONE);
        setSupportActionBar(binding.toolbar);
        Objects.requireNonNull(getSupportActionBar()).setDisplayHomeAsUpEnabled(true);
        getSupportActionBar().setTitle(null);

        boolean shouldShow = true;
        FragmentManager fm = getSupportFragmentManager();
        FragmentTransaction transaction = fm.beginTransaction();

        if (activeFragment != null) transaction.hide(activeFragment);
        if (fm.findFragmentByTag(PROJECTS_FRAGMENT_TAG) == null) {
            shouldShow = false;
            transaction.add(binding.container.getId(), projectsFragment, PROJECTS_FRAGMENT_TAG);
        }
        if (shouldShow) transaction.show(projectsFragment);
        transaction.commit();

        if (projectsFragment.isAdded()) {
            projectsFragment.setupFab();
        }

        activeFragment = projectsFragment;
        currentNavItemId = R.id.item_projects;
        updateGlassBottomNav();
    }

    private void navigateToExploreFragment() {
        if (exploreFragment == null) {
            exploreFragment = new ExploreFragment();
        }

        binding.appbar.setVisibility(View.VISIBLE);
        binding.projectsHeaderContainer.setVisibility(View.GONE);
        binding.exploreHeaderContainer.setVisibility(View.VISIBLE);
        setSupportActionBar(binding.exploreToolbar);
        Objects.requireNonNull(getSupportActionBar()).setDisplayHomeAsUpEnabled(true);
        getSupportActionBar().setTitle(null);

        boolean shouldShow = true;
        FragmentManager fm = getSupportFragmentManager();
        FragmentTransaction transaction = fm.beginTransaction();

        if (activeFragment != null) transaction.hide(activeFragment);
        if (fm.findFragmentByTag(EXPLORE_FRAGMENT_TAG) == null) {
            shouldShow = false;
            transaction.add(binding.container.getId(), exploreFragment, EXPLORE_FRAGMENT_TAG);
        }
        if (shouldShow) transaction.show(exploreFragment);
        transaction.commit();

        if (exploreFragment != null) {
            exploreFragment.refresh();
            if (exploreFragment.isAdded()) {
                exploreFragment.setupMainFab();
            }
        }

        activeFragment = exploreFragment;
        currentNavItemId = R.id.item_explore;
        updateGlassBottomNav();
    }

    private void performTabHapticAndAnimation(int itemId) {
        binding.bottomNav.performHapticFeedback(
                HapticFeedbackConstants.KEYBOARD_TAP,
                HapticFeedbackConstants.FLAG_IGNORE_GLOBAL_SETTING
        );

        View iconView = findNavigationIconView(binding.bottomNav, itemId);
        if (iconView != null) {
            iconView.animate().cancel();
            iconView.setScaleX(0.75f);
            iconView.setScaleY(0.75f);
            iconView.animate()
                    .scaleX(1.2f)
                    .scaleY(1.2f)
                    .setDuration(150)
                    .setInterpolator(new FastOutSlowInInterpolator())
                    .withEndAction(() -> {
                        iconView.animate()
                                .scaleX(1.0f)
                                .scaleY(1.0f)
                                .setDuration(120)
                                .setInterpolator(new OvershootInterpolator(2.0f))
                                .start();
                    })
                    .start();
        }
    }

    private View findNavigationIconView(BottomNavigationView bottomNav, int itemId) {
        try {
            ViewGroup menuView = (ViewGroup) bottomNav.getChildAt(0);
            if (menuView != null) {
                for (int i = 0; i < menuView.getChildCount(); i++) {
                    View itemView = menuView.getChildAt(i);
                    if (itemView.getId() == itemId) {
                        int iconContainerId = getResources().getIdentifier("navigation_bar_item_icon_container", "id", getPackageName());
                        int iconViewId = getResources().getIdentifier("navigation_bar_item_icon_view", "id", getPackageName());
                        View iconView = iconContainerId != 0 ? itemView.findViewById(iconContainerId) : null;
                        if (iconView == null && iconViewId != 0) {
                            iconView = itemView.findViewById(iconViewId);
                        }
                        if (iconView == null) {
                            iconView = findImageView(itemView);
                        }
                        return iconView != null ? iconView : itemView;
                    }
                }
            }
        } catch (Exception e) {
            Log.e("MainActivity", "Error finding navigation icon view", e);
        }
        return null;
    }

    private View findImageView(View parent) {
        if (parent instanceof ImageView) return parent;
        if (parent instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) parent;
            for (int i = 0; i < group.getChildCount(); i++) {
                View res = findImageView(group.getChildAt(i));
                if (res != null) return res;
            }
        }
        return null;
    }

    @NonNull
    private BottomSheetDialogView getBottomSheetDialogView() {
        BottomSheetDialogView bottomSheetDialog = new BottomSheetDialogView(this);
        bottomSheetDialog.setTitle("What's New in v7.0.7");
        bottomSheetDialog.setDescription("""
                Meet Sketchware Plus v7.0.7!\
                Featuring stability improvements and bug fixes.""");

        bottomSheetDialog.setPositiveButton("View changes", (dialog, which) -> {
            ConfigActivity.setSetting(ConfigActivity.SETTING_CRITICAL_UPDATE_REMINDER, true);
            Intent launcher = new Intent(this, AboutActivity.class);
            launcher.putExtra("select", "changelog");
            startActivity(launcher);
        });
        bottomSheetDialog.setCancelable(false);
        return bottomSheetDialog;
    }

    @Override
    public boolean onOptionsItemSelected(@NonNull MenuItem item) {
        if (drawerToggle.onOptionsItemSelected(item)) {
            return true;
        }
        int id = item.getItemId();
        if (id == R.id.action_profile) {
            ProfileActivity.start(this);
            return true;
        } else if (id == R.id.action_login) {
            LoginActivity.start(this);
            return true;
        } else {
            return super.onOptionsItemSelected(item);
        }
    }

    @Override
    public void onPostCreate(Bundle savedInstanceState) {
        super.onPostCreate(savedInstanceState);
        drawerToggle.syncState();
        if (FirebaseUtil.isFirebaseInitialized(this)) {
            FirebaseMessaging.getInstance().subscribeToTopic("all");
        }
    }

    @Override
    public void onResume() {
        super.onResume();
        /* Check if the device is running low on storage space */
        long freeMegabytes = GB.c();
        if (freeMegabytes < 100 && freeMegabytes > 0) {
            showNoticeNotEnoughFreeStorageSpace();
        }
        if (isStoragePermissionGranted() && storageAccessDenied != null && storageAccessDenied.isShown()) {
            storageAccessDenied.dismiss();
        }
        Bundle bundle = new Bundle();
        bundle.putString(FirebaseAnalytics.Param.SCREEN_NAME, "MainActivity");
        bundle.putString(FirebaseAnalytics.Param.SCREEN_CLASS, "MainActivity");
        if (mAnalytics != null) {
            mAnalytics.logEvent(FirebaseAnalytics.Event.SCREEN_VIEW, bundle);
        }
        updateGlassBottomNav();
    }

    public void updateGlassBottomNav() {
        boolean isGlass = sketchware.plus.utility.theme.ThemeManager.isMaterialGlassEnabled(this)
                && android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU;
        androidx.compose.ui.platform.ComposeView glassBottomNavContainer = findViewById(R.id.compose_glass_bottom_nav_container);
        View bottomNavParent = (View) binding.bottomNav.getParent();

        if (glassBottomNavContainer != null) {
            if (isGlass) {
                if (bottomNavParent != null) bottomNavParent.setVisibility(View.GONE);
                if (binding.createNewProject != null) binding.createNewProject.setVisibility(View.GONE);
                glassBottomNavContainer.setVisibility(View.VISIBLE);
                dev.chrisbanes.insetter.Insetter.builder().margin(androidx.core.view.WindowInsetsCompat.Type.navigationBars()).applyToView(glassBottomNavContainer);

                int selectedTab = (currentNavItemId == R.id.item_explore) ? 1 : 0;

                Runnable primaryAction;
                Runnable secondaryAction = null;

                if (selectedTab == 0) {
                    primaryAction = () -> {
                        if (projectsFragment != null) projectsFragment.toProjectSettingsActivity();
                    };
                    secondaryAction = () -> {
                        Intent intent = new Intent(MainActivity.this, sketchware.plus.activities.settings.SettingsActivity.class);
                        intent.putExtra(sketchware.plus.activities.settings.SettingsActivity.FRAGMENT_TAG_EXTRA, sketchware.plus.activities.settings.SettingsActivity.SETTINGS_APPEARANCE_FRAGMENT);
                        startActivity(intent);
                    };
                } else {
                    primaryAction = () -> {
                        if (exploreFragment != null) exploreFragment.handleUploadPackClick();
                    };
                }

                sketchware.plus.ui.glass.MainGlassBottomNavHelper.setupMainGlassUi(
                    glassBottomNavContainer,
                    selectedTab,
                    tabIndex -> {
                        if (tabIndex == 0) {
                            if (currentNavItemId != R.id.item_projects) {
                                navigateToProjectsFragment();
                            }
                        } else if (tabIndex == 1) {
                            if (currentNavItemId != R.id.item_explore) {
                                navigateToExploreFragment();
                            } else if (exploreFragment != null) {
                                exploreFragment.refresh();
                            }
                        }
                    },
                    primaryAction,
                    secondaryAction
                );
            } else {
                glassBottomNavContainer.setVisibility(View.GONE);
                if (bottomNavParent != null) bottomNavParent.setVisibility(View.VISIBLE);
            }
        }
    }

    private void allFilesAccessCheck() {
        if (Build.VERSION.SDK_INT > 29) {
            File optOutFile = new File(getFilesDir(), ".skip_all_files_access_notice");
            boolean granted = Environment.isExternalStorageManager();

            if (!optOutFile.exists() && !granted) {
                MaterialAlertDialogBuilder dialog = new MaterialAlertDialogBuilder(this);
                dialog.setIcon(R.drawable.ic_expire_48dp);
                dialog.setTitle("Android 11 storage access");
                dialog.setMessage("Starting with Android 11, Sketchware Plus needs a new permission to avoid " + "taking ages to build projects. Don't worry, we can't do more to storage than " + "with current granted permissions.");
                dialog.setPositiveButton(Helper.getResString(R.string.common_word_settings), (v, which) -> {
                    FileUtil.requestAllFilesAccessPermission(this);
                    v.dismiss();
                });
                dialog.setNegativeButton("Skip", null);
                dialog.setNeutralButton("Don't show anymore", (v, which) -> {
                    try {
                        if (!optOutFile.createNewFile())
                            throw new IOException("Failed to create file " + optOutFile);
                    } catch (IOException e) {
                        Log.e("MainActivity", "Error while trying to create " + "\"Don't show Android 11 hint\" dialog file: " + e.getMessage(), e);
                    }
                    v.dismiss();
                });
                dialog.show();
            }
        }
    }

    private void showNoticeNeedStorageAccess() {
        MaterialAlertDialogBuilder dialog = new MaterialAlertDialogBuilder(this);
        dialog.setTitle(Helper.getResString(R.string.common_message_permission_title_storage));
        dialog.setIcon(R.drawable.color_about_96);
        dialog.setMessage(Helper.getResString(R.string.common_message_permission_need_load_project));
        dialog.setPositiveButton(Helper.getResString(R.string.common_word_ok), (v, which) -> {
            v.dismiss();
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                FileUtil.requestAllFilesAccessPermission(this);
            }
            if (Build.VERSION.SDK_INT >= 33) {
                ActivityCompat.requestPermissions(this, new String[]{
                        Manifest.permission.READ_MEDIA_IMAGES,
                        Manifest.permission.READ_MEDIA_VIDEO,
                        Manifest.permission.READ_MEDIA_AUDIO,
                        Manifest.permission.WRITE_EXTERNAL_STORAGE,
                        Manifest.permission.READ_EXTERNAL_STORAGE,
                        Manifest.permission.POST_NOTIFICATIONS
                }, 9501);
            } else {
                ActivityCompat.requestPermissions(this, new String[]{Manifest.permission.WRITE_EXTERNAL_STORAGE, Manifest.permission.READ_EXTERNAL_STORAGE}, 9501);
            }
        });
        dialog.show();
    }

    private void showNoticeNotEnoughFreeStorageSpace() {
        MaterialAlertDialogBuilder dialog = new MaterialAlertDialogBuilder(this);
        dialog.setTitle(Helper.getResString(R.string.common_message_insufficient_storage_space_title));
        dialog.setIcon(R.drawable.high_priority_96_red);
        dialog.setMessage(Helper.getResString(R.string.common_message_insufficient_storage_space));
        dialog.setPositiveButton(Helper.getResString(R.string.common_word_ok), null);
        dialog.show();
    }

    public void s() {
        if (storageAccessDenied == null || !storageAccessDenied.isShown()) {
            storageAccessDenied = Snackbar.make(binding.layoutCoordinator, Helper.getResString(R.string.common_message_permission_denied), Snackbar.LENGTH_INDEFINITE);
            storageAccessDenied.setAction(Helper.getResString(R.string.common_word_settings), v -> {
                storageAccessDenied.dismiss();
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    FileUtil.requestAllFilesAccessPermission(this);
                }
                if (Build.VERSION.SDK_INT >= 33) {
                    ActivityCompat.requestPermissions(this, new String[]{
                            Manifest.permission.READ_MEDIA_IMAGES,
                            Manifest.permission.READ_MEDIA_VIDEO,
                            Manifest.permission.READ_MEDIA_AUDIO,
                            Manifest.permission.WRITE_EXTERNAL_STORAGE,
                            Manifest.permission.READ_EXTERNAL_STORAGE,
                            Manifest.permission.POST_NOTIFICATIONS
                    }, 9501);
                } else {
                    ActivityCompat.requestPermissions(this, new String[]{Manifest.permission.WRITE_EXTERNAL_STORAGE, Manifest.permission.READ_EXTERNAL_STORAGE}, 9501);
                }
            });
            storageAccessDenied.setActionTextColor(Color.YELLOW);
            storageAccessDenied.show();
        }
    }

}
