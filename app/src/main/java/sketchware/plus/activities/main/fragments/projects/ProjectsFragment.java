package sketchware.plus.activities.main.fragments.projects;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.view.HapticFeedbackConstants;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuInflater;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.RadioButton;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.widget.SearchView;
import androidx.core.view.MenuProvider;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.widget.NestedScrollView;
import androidx.fragment.app.FragmentActivity;
import androidx.recyclerview.widget.DiffUtil;

import com.besome.sketch.adapters.ProjectsAdapter;
import com.besome.sketch.design.DesignActivity;
import com.besome.sketch.editor.manage.library.ProjectComparator;
import com.besome.sketch.projects.MyProjectSettingActivity;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.floatingactionbutton.ExtendedFloatingActionButton;
import com.google.android.material.transition.MaterialFadeThrough;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.IntStream;

import a.a.a.DA;
import a.a.a.DB;
import a.a.a.lC;
import a.a.a.yB;
import dev.chrisbanes.insetter.Insetter;
import mod.hey.studios.project.ProjectTracker;
import mod.hey.studios.project.backup.BackupRestoreManager;
import sketchware.plus.R;
import sketchware.plus.activities.main.activities.MainActivity;
import sketchware.plus.databinding.MyprojectsBinding;
import sketchware.plus.databinding.SortProjectDialogBinding;
import sketchware.plus.utility.ProjectAppNameSyncManager;
import sketchware.plus.utility.UI;

public class ProjectsFragment extends DA {
    private final ExecutorService executorService = Executors.newSingleThreadExecutor();
    private final AtomicBoolean isRefreshing = new AtomicBoolean(false);
    private final List<HashMap<String, Object>> projectsList = new ArrayList<>();
    private MyprojectsBinding binding;
    private ProjectsAdapter projectsAdapter;
    public final ActivityResultLauncher<Intent> openProjectSettings = registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
        if (result.getResultCode() == Activity.RESULT_OK) {
            Intent data = result.getData();
            if (data != null) {
                String sc_id = data.getStringExtra("sc_id");
                if (data.getBooleanExtra("is_new", false)) {
                    toDesignActivity(sc_id);
                    addProject(sc_id);
                } else {
                    updateProject(sc_id);
                }
            }
        }
    });
    private DB preference;
    private SearchView projectsSearchView;
    private MenuProvider menuProvider;
    private boolean isMenuAdded = false;

    private void addMenuProviderSafely() {
        FragmentActivity activity = getActivity();
        if (activity != null && menuProvider != null) {
            try {
                activity.removeMenuProvider(menuProvider);
            } catch (Exception ignored) {}
            try {
                activity.addMenuProvider(menuProvider);
                isMenuAdded = true;
            } catch (Exception ignored) {}
        }
    }

    private void removeMenuProviderSafely() {
        FragmentActivity activity = getActivity();
        if (activity != null && menuProvider != null) {
            try {
                activity.removeMenuProvider(menuProvider);
                isMenuAdded = false;
            } catch (Exception ignored) {}
        }
    }

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setEnterTransition(new MaterialFadeThrough());
        setReturnTransition(new MaterialFadeThrough());
        setExitTransition(new MaterialFadeThrough());
        setReenterTransition(new MaterialFadeThrough());
    }

    @Override
    public void b(int requestCode) {
    }

    public void toDesignActivity(String sc_id) {
        Context context = getContext();
        Activity activity = getActivity();
        if (context == null || activity == null) return;
        Intent intent = new Intent(context, DesignActivity.class);
        ProjectTracker.setScId(sc_id);
        intent.putExtra("sc_id", sc_id);
        intent.setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP);
        activity.startActivity(intent);
    }

    @Override
    public void c(int requestCode) {
        Context context = getContext();
        if (context == null) return;
        Intent intent = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
        intent.setData(Uri.parse("package:" + context.getPackageName()));
        startActivity(intent);
    }

    @Override
    public void d() {
        if (getActivity() instanceof MainActivity) {
            ((MainActivity) getActivity()).s();
        }
    }

    @Override
    public void e() {
        if (getActivity() instanceof MainActivity) {
            ((MainActivity) getActivity()).s();
        }
    }

    public void toProjectSettingsActivity() {
        Activity activity = getActivity();
        if (activity == null) return;
        Intent intent = new Intent(activity, MyProjectSettingActivity.class);
        intent.setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP);
        openProjectSettings.launch(intent);
    }

    public void restoreProject() {
        Activity activity = getActivity();
        if (activity == null) return;
        new BackupRestoreManager(activity, this).restore();
    }

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, ViewGroup parent, Bundle savedInstanceState) {
        binding = MyprojectsBinding.inflate(inflater, parent, false);
        return binding.getRoot();
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        removeMenuProviderSafely();
        binding = null; // avoid memory leaks
    }

    public void setupFab() {
        Activity activity = getActivity();
        if (activity == null || !isAdded() || isHidden()) return;

        boolean isGlass = sketchware.plus.utility.theme.ThemeManager.isProjectsGlassFabEnabled(activity)
                && android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU;

        ExtendedFloatingActionButton fab = activity.findViewById(R.id.create_new_project);
        androidx.compose.ui.platform.ComposeView glassFabContainer = activity.findViewById(R.id.compose_glass_fab_container);

        if (isGlass && glassFabContainer != null) {
            if (fab != null) fab.setVisibility(View.GONE);
            glassFabContainer.setVisibility(View.VISIBLE);
            Insetter.builder().margin(WindowInsetsCompat.Type.navigationBars()).applyToView(glassFabContainer);

            sketchware.plus.ui.glass.ProjectsGlassFabHelper.setupGlassFab(
                glassFabContainer,
                this::toProjectSettingsActivity,
                () -> {
                    Intent intent = new Intent(activity, sketchware.plus.activities.settings.SettingsActivity.class);
                    intent.putExtra(sketchware.plus.activities.settings.SettingsActivity.FRAGMENT_TAG_EXTRA, sketchware.plus.activities.settings.SettingsActivity.SETTINGS_APPEARANCE_FRAGMENT);
                    activity.startActivity(intent);
                }
            );
        } else {
            if (glassFabContainer != null) glassFabContainer.setVisibility(View.GONE);
            if (fab != null) {
                fab.setText("New project");
                fab.setIconResource(R.drawable.ic_mtrl_add);
                fab.setOnClickListener((v) -> {
                    v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
                    toProjectSettingsActivity();
                });
                Insetter.builder().margin(WindowInsetsCompat.Type.navigationBars()).applyToView(fab);
                fab.show();
                fab.extend();
            }
        }
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        preference = new DB(requireContext(), "project");

        setupFab();

        binding.swipeRefresh.setOnRefreshListener(this::refreshProjectsList);

        projectsAdapter = new ProjectsAdapter(this, projectsList);
        binding.myprojects.setAdapter(projectsAdapter);
        binding.myprojects.setHasFixedSize(true);

        binding.myprojects.post(this::refreshProjectsList); // wait for RecyclerView to be ready
        UI.addSystemWindowInsetToPadding(binding.specialActionContainer, true, false, true, false);
        UI.addSystemWindowInsetToPadding(binding.loadingContainer, true, false, true, true);
        UI.addSystemWindowInsetToPadding(binding.titleContainer, true, false, true, false);
        UI.addSystemWindowInsetToPadding(binding.myprojects, true, false, true, true);

        binding.nestedScroll.setOnScrollChangeListener((NestedScrollView.OnScrollChangeListener) (v, scrollX, scrollY, oldScrollX, oldScrollY) -> {
            Activity activity = getActivity();
            if (activity != null) {
                ExtendedFloatingActionButton fab = activity.findViewById(R.id.create_new_project);
                if (fab != null) {
                    if (scrollY > oldScrollY) {
                        fab.shrink();
                    } else if (scrollY < oldScrollY) {
                        fab.extend();
                    }
                }
            }
        });

        binding.iconSort.setOnClickListener(v -> showProjectSortingDialog());
        binding.specialAction.getRoot().setOnClickListener(v -> restoreProject());

        menuProvider = new MenuProvider() {
            @Override
            public void onCreateMenu(@NonNull Menu menu, @NonNull MenuInflater menuInflater) {
                menuInflater.inflate(R.menu.projects_fragment_menu, menu);
                projectsSearchView = (SearchView) menu.findItem(R.id.searchProjects).getActionView();
                if (projectsSearchView != null) {
                    projectsSearchView.setOnQueryTextListener(new SearchView.OnQueryTextListener() {
                        @Override
                        public boolean onQueryTextChange(String s) {
                            projectsAdapter.filterData(s);
                            return false;
                        }

                        @Override
                        public boolean onQueryTextSubmit(String s) {
                            return false;
                        }
                    });
                }
            }

            @Override
            public boolean onMenuItemSelected(@NonNull MenuItem menuItem) {
                return false;
            }
        };

        addMenuProviderSafely();
    }

    @Override
    public void onResume() {
        super.onResume();
        if (!isHidden()) {
            setupFab();
            refreshProjectsList();
        }
    }

    @Override
    public void onHiddenChanged(boolean hidden) {
        super.onHiddenChanged(hidden);
        if (getActivity() == null) return;
        if (hidden) {
            removeMenuProviderSafely();
            View glassFabContainer = getActivity().findViewById(R.id.compose_glass_fab_container);
            if (glassFabContainer != null) glassFabContainer.setVisibility(View.GONE);
            View fab = getActivity().findViewById(R.id.create_new_project);
            if (fab != null) fab.setVisibility(View.GONE);
        } else {
            addMenuProviderSafely();
            setupFab();
        }
    }

    public void refreshProjectsList() {
        // Check if the fragment is still attached to the activity
        if (!isAdded()) return;

        // Don't load project list without having permissions
        if (!c()) {
            if (binding != null && binding.swipeRefresh.isRefreshing()) {
                binding.swipeRefresh.setRefreshing(false);
            }
            Activity activity = getActivity();
            if (activity instanceof MainActivity) {
                ((MainActivity) activity).s(); // ask for permissions
            }
            return;
        }

        if (!isRefreshing.compareAndSet(false, true)) {
            return;
        }

        executorService.execute(() -> {
            try {
                List<HashMap<String, Object>> loadedProjects = lC.a();
                for (HashMap<String, Object> projectMap : loadedProjects) {
                    String scId = yB.c(projectMap, "sc_id");
                    if (!scId.isEmpty()) {
                        try {
                            ProjectAppNameSyncManager.sync(scId);
                            HashMap<String, Object> updatedMap = lC.b(scId);
                            if (updatedMap != null && updatedMap.containsKey("my_app_name")) {
                                projectMap.put("my_app_name", updatedMap.get("my_app_name"));
                            }
                        } catch (Exception ignored) {}

                        if (yB.c(projectMap, "sc_ver_code").isEmpty()) {
                            projectMap.put("sc_ver_code", "1");
                            projectMap.put("sc_ver_name", "1.0");
                            lC.b(scId, projectMap);
                        }
                        if (yB.b(projectMap, "sketchware_ver") <= 0) {
                            projectMap.put("sketchware_ver", 61);
                            lC.b(scId, projectMap);
                        }
                    }
                }

                loadedProjects.sort(new ProjectComparator(preference.d("sortBy")));

                Activity activity = getActivity();
                if (activity != null && isAdded()) {
                    activity.runOnUiThread(() -> {
                        try {
                            if (!isAdded() || binding == null) return;
                            if (binding.swipeRefresh.isRefreshing()) {
                                binding.swipeRefresh.setRefreshing(false);
                            }

                            boolean isFirstLoad = (binding.loadingContainer.getVisibility() == View.VISIBLE);

                            projectsList.clear();
                            projectsList.addAll(loadedProjects);

                            String query = (projectsSearchView != null) ? projectsSearchView.getQuery().toString() : "";
                            projectsAdapter.updateData(projectsList, query);

                            if (isFirstLoad) {
                                binding.myprojects.setAlpha(0f);
                                binding.myprojects.setVisibility(View.VISIBLE);
                                binding.myprojects.animate()
                                        .alpha(1f)
                                        .setDuration(250)
                                        .start();

                                binding.loadingContainer.animate()
                                        .alpha(0f)
                                        .setDuration(200)
                                        .withEndAction(() -> {
                                            if (binding != null) {
                                                binding.loadingContainer.setVisibility(View.GONE);
                                                binding.loadingContainer.setAlpha(1f);
                                            }
                                        })
                                        .start();
                            }
                        } finally {
                            isRefreshing.set(false);
                        }
                    });
                } else {
                    isRefreshing.set(false);
                }
            } catch (Exception e) {
                isRefreshing.set(false);
            }
        });
    }

    private void addProject(String sc_id) {
        executorService.execute(() -> {
            HashMap<String, Object> newProject = lC.b(sc_id);
            if (newProject != null) {
                Activity activity = getActivity();
                if (activity != null && isAdded()) {
                    activity.runOnUiThread(() -> {
                        if (!isAdded() || binding == null) return;
                        projectsList.add(0, newProject);
                        projectsAdapter.notifyDataSetChanged();
                        binding.myprojects.scrollToPosition(0);
                    });
                }
            }
        });
    }

    private void updateProject(String sc_id) {
        executorService.execute(() -> {
            HashMap<String, Object> updatedProject = lC.b(sc_id);
            if (updatedProject != null) {
                int index = IntStream.range(0, projectsList.size()).filter(i -> projectsList.get(i).get("sc_id").equals(sc_id)).findFirst().orElse(-1);
                if (index != -1) {
                    projectsList.set(index, updatedProject);
                } else {
                    projectsList.add(0, updatedProject);
                }
                Activity activity = getActivity();
                if (activity != null && isAdded()) {
                    activity.runOnUiThread(() -> {
                        if (!isAdded() || binding == null) return;
                        String query = (projectsSearchView != null) ? projectsSearchView.getQuery().toString() : "";
                        projectsAdapter.updateData(projectsList, query);
                    });
                }
            }
        });
    }

    private void showProjectSortingDialog() {
        Activity activity = getActivity();
        if (activity == null || !isAdded()) return;

        MaterialAlertDialogBuilder dialog = new MaterialAlertDialogBuilder(activity);
        dialog.setTitle("Sort options");

        SortProjectDialogBinding dialogBinding = SortProjectDialogBinding.inflate(LayoutInflater.from(activity));
        RadioButton sortByName = dialogBinding.sortByName;
        RadioButton sortByID = dialogBinding.sortByID;
        RadioButton sortOrderAsc = dialogBinding.sortOrderAsc;
        RadioButton sortOrderDesc = dialogBinding.sortOrderDesc;

        int storedValue = preference.a("sortBy", ProjectComparator.DEFAULT);
        if ((storedValue & ProjectComparator.SORT_BY_NAME) == ProjectComparator.SORT_BY_NAME) {
            sortByName.setChecked(true);
        } else if ((storedValue & ProjectComparator.SORT_BY_ID) == ProjectComparator.SORT_BY_ID) {
            sortByID.setChecked(true);
        }
        if ((storedValue & ProjectComparator.SORT_ORDER_ASCENDING) == ProjectComparator.SORT_ORDER_ASCENDING) {
            sortOrderAsc.setChecked(true);
        } else if ((storedValue & ProjectComparator.SORT_ORDER_DESCENDING) == ProjectComparator.SORT_ORDER_DESCENDING) {
            sortOrderDesc.setChecked(true);
        }

        dialog.setView(dialogBinding.getRoot());
        dialog.setPositiveButton("Save", (v, which) -> {
            int sortValue = 0;
            if (sortByName.isChecked()) {
                sortValue |= ProjectComparator.SORT_BY_NAME;
            }
            if (sortByID.isChecked()) {
                sortValue |= ProjectComparator.SORT_BY_ID;
            }
            if (sortOrderAsc.isChecked()) {
                sortValue |= ProjectComparator.SORT_ORDER_ASCENDING;
            }
            if (sortOrderDesc.isChecked()) {
                sortValue |= ProjectComparator.SORT_ORDER_DESCENDING;
            }
            preference.a("sortBy", sortValue, true);
            v.dismiss();
            refreshProjectsList();
        });
        dialog.setNegativeButton("Cancel", null);
        dialog.show();
    }

    private static class ProjectDiffCallback extends DiffUtil.Callback {
        private final List<HashMap<String, Object>> oldList;
        private final List<HashMap<String, Object>> newList;

        public ProjectDiffCallback(List<HashMap<String, Object>> oldList, List<HashMap<String, Object>> newList) {
            this.oldList = oldList;
            this.newList = newList;
        }

        @Override
        public int getOldListSize() {
            return oldList.size();
        }

        @Override
        public int getNewListSize() {
            return newList.size();
        }

        @Override
        public boolean areItemsTheSame(int oldItemPosition, int newItemPosition) {
            String oldId = (String) oldList.get(oldItemPosition).get("sc_id");
            String newId = (String) newList.get(newItemPosition).get("sc_id");
            return oldId.equals(newId);
        }

        @Override
        public boolean areContentsTheSame(int oldItemPosition, int newItemPosition) {
            HashMap<String, Object> oldItem = oldList.get(oldItemPosition);
            HashMap<String, Object> newItem = newList.get(newItemPosition);
            return oldItem.equals(newItem);
        }
    }
}
