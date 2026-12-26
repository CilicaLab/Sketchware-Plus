package sketchware.plus.fragments.settings.appearance;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.google.android.material.card.MaterialCardView;

import a.a.a.qA;
import sketchware.plus.R;
import sketchware.plus.databinding.FragmentSettingsAppearanceBinding;
import sketchware.plus.utility.AppIconManager;
import sketchware.plus.utility.AssistantPatternManager;
import sketchware.plus.utility.HapticManager;
import sketchware.plus.utility.theme.ThemeManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.recyclerview.widget.GridLayoutManager;
import android.widget.ImageView;
import android.widget.TextView;
import java.util.List;

public class SettingsAppearanceFragment extends qA {
    private FragmentSettingsAppearanceBinding binding;
    private MaterialCardView selectedThemeCard;

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, ViewGroup container, Bundle savedInstanceState) {
        binding = FragmentSettingsAppearanceBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        setupToolbar();
        initializeThemeSettings();
        initializeGlassSettings();
        initializeIconSettings();
        initializePatternSettings();
        setupClickListeners();

        {
            View view1 = binding.content;
            int left = view1.getPaddingLeft();
            int top = view1.getPaddingTop();
            int right = view1.getPaddingRight();
            int bottom = view1.getPaddingBottom();

            ViewCompat.setOnApplyWindowInsetsListener(view1, (v, i) -> {
                Insets insets = i.getInsets(WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
                v.setPadding(left + insets.left, top, right + insets.right, bottom + insets.bottom);
                return i;
            });
        }
    }

    private void setupToolbar() {
        binding.toolbar.setNavigationOnClickListener(v -> {
            if (requireActivity().getSupportFragmentManager().getBackStackEntryCount() > 0) {
                requireActivity().getSupportFragmentManager().popBackStack();
            } else {
                requireActivity().onBackPressed();
            }
        });

        {
            View view1 = binding.appBarLayout;
            int left = view1.getPaddingLeft();
            int top = view1.getPaddingTop();
            int right = view1.getPaddingRight();
            int bottom = view1.getPaddingBottom();

            ViewCompat.setOnApplyWindowInsetsListener(view1, (v, i) -> {
                Insets insets = i.getInsets(WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
                v.setPadding(left + insets.left, top + insets.top, right + insets.right, bottom);
                return i;
            });
        }
    }

    private void initializeThemeSettings() {
        boolean isSystemTheme = ThemeManager.isSystemTheme(requireContext());
        binding.switchSystem.setChecked(isSystemTheme);

        updateThemeCardSelection(ThemeManager.getCurrentTheme(requireContext()));

        setThemeCardsEnabled(!isSystemTheme);
    }

    private void initializeGlassSettings() {
        boolean isSupported = android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU;
        boolean isGlassEnabled = ThemeManager.isMaterialGlassEnabled(requireContext());
        boolean isProjectsFabEnabled = ThemeManager.isProjectsGlassFabEnabled(requireContext());
        boolean isExploreFabEnabled = ThemeManager.isExploreGlassFabEnabled(requireContext());
        boolean isDesignFabEnabled = ThemeManager.isDesignGlassFabEnabled(requireContext());
        boolean isEventComponentFabEnabled = ThemeManager.isEventComponentGlassFabEnabled(requireContext());
        boolean isManagementFabEnabled = ThemeManager.isManagementGlassFabEnabled(requireContext());

        binding.switchMaterialGlass.setChecked(isGlassEnabled && isSupported);
        binding.switchMaterialGlass.setEnabled(isSupported);
        binding.cardMaterialGlass.setEnabled(isSupported);

        boolean subSwitchesEnabled = isSupported && isGlassEnabled;
        binding.switchProjectsGlassFab.setChecked(isProjectsFabEnabled && subSwitchesEnabled);
        binding.switchProjectsGlassFab.setEnabled(subSwitchesEnabled);
        binding.cardProjectsGlassFab.setEnabled(subSwitchesEnabled);

        binding.switchExploreGlassFab.setChecked(isExploreFabEnabled && subSwitchesEnabled);
        binding.switchExploreGlassFab.setEnabled(subSwitchesEnabled);
        binding.cardExploreGlassFab.setEnabled(subSwitchesEnabled);

        binding.switchDesignGlassFab.setChecked(isDesignFabEnabled && subSwitchesEnabled);
        binding.switchDesignGlassFab.setEnabled(subSwitchesEnabled);
        binding.cardDesignGlassFab.setEnabled(subSwitchesEnabled);

        binding.switchEventComponentGlassFab.setChecked(isEventComponentFabEnabled && subSwitchesEnabled);
        binding.switchEventComponentGlassFab.setEnabled(subSwitchesEnabled);
        binding.cardEventComponentGlassFab.setEnabled(subSwitchesEnabled);

        binding.switchManagementGlassFab.setChecked(isManagementFabEnabled && subSwitchesEnabled);
        binding.switchManagementGlassFab.setEnabled(subSwitchesEnabled);
        binding.cardManagementGlassFab.setEnabled(subSwitchesEnabled);

        if (!isSupported) {
            binding.textMaterialGlassDesc.setText("Requires Android 13+ (API 33) for AGSL runtime glass shaders");
        }
    }

    private void setupClickListeners() {
        binding.themeSystem.setOnClickListener(v -> binding.switchSystem.setChecked(!binding.switchSystem.isChecked()));

        binding.switchSystem.setOnCheckedChangeListener((buttonView, isChecked) -> {
            HapticManager.vibrateSwitch(buttonView);
            unselectSelectedThemeCard();
            setThemeCardsEnabled(!isChecked);
            if (isChecked) {
                ThemeManager.applyTheme(requireContext(), ThemeManager.THEME_SYSTEM);
                return;
            }
            int theme = ThemeManager.getSystemAppliedTheme(requireContext());
            ThemeManager.applyTheme(requireContext(), theme);
            updateThemeCardSelection(theme);
        });

        binding.themeLight.setOnClickListener(v -> {
            if (!binding.switchSystem.isChecked()) {
                updateThemeCardSelection(ThemeManager.THEME_LIGHT);
                ThemeManager.applyTheme(requireContext(), ThemeManager.THEME_LIGHT);
            }
        });

        binding.themeDark.setOnClickListener(v -> {
            if (!binding.switchSystem.isChecked()) {
                updateThemeCardSelection(ThemeManager.THEME_DARK);
                ThemeManager.applyTheme(requireContext(), ThemeManager.THEME_DARK);
            }
        });

        binding.cardMaterialGlass.setOnClickListener(v -> {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                binding.switchMaterialGlass.setChecked(!binding.switchMaterialGlass.isChecked());
            }
        });

        binding.switchMaterialGlass.setOnCheckedChangeListener((buttonView, isChecked) -> {
            HapticManager.vibrateSwitch(buttonView);
            ThemeManager.setMaterialGlassEnabled(requireContext(), isChecked);
            boolean subSwitchesEnabled = (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) && isChecked;
            binding.switchProjectsGlassFab.setEnabled(subSwitchesEnabled);
            binding.cardProjectsGlassFab.setEnabled(subSwitchesEnabled);
            binding.switchExploreGlassFab.setEnabled(subSwitchesEnabled);
            binding.cardExploreGlassFab.setEnabled(subSwitchesEnabled);
            binding.switchDesignGlassFab.setEnabled(subSwitchesEnabled);
            binding.cardDesignGlassFab.setEnabled(subSwitchesEnabled);
            binding.switchEventComponentGlassFab.setEnabled(subSwitchesEnabled);
            binding.cardEventComponentGlassFab.setEnabled(subSwitchesEnabled);
            binding.switchManagementGlassFab.setEnabled(subSwitchesEnabled);
            binding.cardManagementGlassFab.setEnabled(subSwitchesEnabled);
        });

        binding.cardProjectsGlassFab.setOnClickListener(v -> {
            if (binding.cardProjectsGlassFab.isEnabled()) {
                binding.switchProjectsGlassFab.setChecked(!binding.switchProjectsGlassFab.isChecked());
            }
        });

        binding.switchProjectsGlassFab.setOnCheckedChangeListener((buttonView, isChecked) -> {
            HapticManager.vibrateSwitch(buttonView);
            ThemeManager.setProjectsGlassFabEnabled(requireContext(), isChecked);
        });

        binding.cardExploreGlassFab.setOnClickListener(v -> {
            if (binding.cardExploreGlassFab.isEnabled()) {
                binding.switchExploreGlassFab.setChecked(!binding.switchExploreGlassFab.isChecked());
            }
        });

        binding.switchExploreGlassFab.setOnCheckedChangeListener((buttonView, isChecked) -> {
            HapticManager.vibrateSwitch(buttonView);
            ThemeManager.setExploreGlassFabEnabled(requireContext(), isChecked);
        });

        binding.cardDesignGlassFab.setOnClickListener(v -> {
            if (binding.cardDesignGlassFab.isEnabled()) {
                binding.switchDesignGlassFab.setChecked(!binding.switchDesignGlassFab.isChecked());
            }
        });

        binding.switchDesignGlassFab.setOnCheckedChangeListener((buttonView, isChecked) -> {
            HapticManager.vibrateSwitch(buttonView);
            ThemeManager.setDesignGlassFabEnabled(requireContext(), isChecked);
        });

        binding.cardEventComponentGlassFab.setOnClickListener(v -> {
            if (binding.cardEventComponentGlassFab.isEnabled()) {
                binding.switchEventComponentGlassFab.setChecked(!binding.switchEventComponentGlassFab.isChecked());
            }
        });

        binding.switchEventComponentGlassFab.setOnCheckedChangeListener((buttonView, isChecked) -> {
            HapticManager.vibrateSwitch(buttonView);
            ThemeManager.setEventComponentGlassFabEnabled(requireContext(), isChecked);
        });

        binding.cardManagementGlassFab.setOnClickListener(v -> {
            if (binding.cardManagementGlassFab.isEnabled()) {
                binding.switchManagementGlassFab.setChecked(!binding.switchManagementGlassFab.isChecked());
            }
        });

        binding.switchManagementGlassFab.setOnCheckedChangeListener((buttonView, isChecked) -> {
            HapticManager.vibrateSwitch(buttonView);
            ThemeManager.setManagementGlassFabEnabled(requireContext(), isChecked);
        });
    }

    private void updateThemeCardSelection(int theme) {
        unselectSelectedThemeCard();

        MaterialCardView newSelection = switch (theme) {
            case ThemeManager.THEME_LIGHT -> binding.themeLight;
            case ThemeManager.THEME_DARK -> binding.themeDark;
            default -> null;
        };

        if (newSelection != null && !binding.switchSystem.isChecked()) {
            newSelection.setChecked(true);
            selectedThemeCard = newSelection;
        }
    }

    private void unselectSelectedThemeCard() {
        if (selectedThemeCard != null) {
            selectedThemeCard.setChecked(false);
            selectedThemeCard = null;
        }
    }

    private void setThemeCardsEnabled(boolean enabled) {
        binding.themeLight.setEnabled(enabled);
        binding.themeDark.setEnabled(enabled);

        float alpha = enabled ? 1.0f : 0.5f;
        binding.themeLight.animate().alpha(alpha).start();
        binding.themeDark.animate().alpha(alpha).start();
    }

    private void initializeIconSettings() {
        int selectedIcon = AppIconManager.getSelectedIcon(requireContext());
        AppIconAdapter adapter = new AppIconAdapter(selectedIcon);
        binding.iconRecycler.setLayoutManager(new GridLayoutManager(requireContext(), 4));
        binding.iconRecycler.setAdapter(adapter);
    }

    private class AppIconAdapter extends RecyclerView.Adapter<AppIconAdapter.ViewHolder> {
        private int selectedIndex;

        AppIconAdapter(int selectedIndex) {
            this.selectedIndex = selectedIndex;
        }

        @NonNull
        @Override
        public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_app_icon_selection, parent, false);
            return new ViewHolder(view);
        }

        @Override
        public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
            int pos = holder.getBindingAdapterPosition();
            if (pos == RecyclerView.NO_POSITION) return;

            holder.icon.setImageResource(AppIconManager.ICON_DRAWABLES[pos]);
            holder.name.setText(AppIconManager.ICON_NAMES[pos]);
            holder.card.setChecked(pos == selectedIndex);
            holder.itemView.setOnClickListener(v -> {
                int currentPos = holder.getBindingAdapterPosition();
                if (currentPos != RecyclerView.NO_POSITION && selectedIndex != currentPos) {
                    int oldIndex = selectedIndex;
                    selectedIndex = currentPos;
                    notifyItemChanged(oldIndex);
                    notifyItemChanged(selectedIndex);
                    AppIconManager.switchIcon(requireContext(), currentPos);
                }
            });
        }

        @Override
        public int getItemCount() {
            return AppIconManager.ICON_NAMES.length;
        }

        class ViewHolder extends RecyclerView.ViewHolder {
            MaterialCardView card;
            ImageView icon;
            TextView name;

            ViewHolder(View itemView) {
                super(itemView);
                card = (MaterialCardView) itemView;
                icon = itemView.findViewById(R.id.icon);
                name = itemView.findViewById(R.id.name);
            }
        }
    }

    private void initializePatternSettings() {
        int selectedPattern = AssistantPatternManager.getSelectedPattern(requireContext());
        PatternAdapter adapter = new PatternAdapter(selectedPattern);
        binding.patternRecycler.setLayoutManager(new GridLayoutManager(requireContext(), 2));
        binding.patternRecycler.setAdapter(adapter);
    }

    private class PatternAdapter extends RecyclerView.Adapter<PatternAdapter.ViewHolder> {
        private int selectedIndex;

        PatternAdapter(int selectedIndex) {
            this.selectedIndex = selectedIndex;
        }

        @NonNull
        @Override
        public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_pattern_selection, parent, false);
            return new ViewHolder(view);
        }

        @Override
        public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
            int pos = holder.getBindingAdapterPosition();
            if (pos == RecyclerView.NO_POSITION) return;

            int drawableRes = AssistantPatternManager.PATTERN_DRAWABLES[pos];
            if (drawableRes != 0) {
                holder.icon.setImageResource(drawableRes);
                holder.icon.setVisibility(View.VISIBLE);
            } else {
                holder.icon.setVisibility(View.INVISIBLE);
            }
            holder.name.setText(AssistantPatternManager.PATTERN_NAMES[pos]);
            holder.card.setChecked(pos == selectedIndex);
            holder.itemView.setOnClickListener(v -> {
                int currentPos = holder.getBindingAdapterPosition();
                if (currentPos != RecyclerView.NO_POSITION && selectedIndex != currentPos) {
                    int oldIndex = selectedIndex;
                    selectedIndex = currentPos;
                    notifyItemChanged(oldIndex);
                    notifyItemChanged(selectedIndex);
                    AssistantPatternManager.setSelectedPattern(requireContext(), currentPos);
                }
            });
        }

        @Override
        public int getItemCount() {
            return AssistantPatternManager.PATTERN_NAMES.length;
        }

        class ViewHolder extends RecyclerView.ViewHolder {
            MaterialCardView card;
            ImageView icon;
            TextView name;

            ViewHolder(View itemView) {
                super(itemView);
                card = (MaterialCardView) itemView;
                icon = itemView.findViewById(R.id.icon);
                name = itemView.findViewById(R.id.name);
            }
        }
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}