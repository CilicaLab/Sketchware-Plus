package sketchware.plus.utility.theme;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;

import androidx.appcompat.app.AppCompatDelegate;

public class ThemeManager {

    public static final int THEME_SYSTEM = 0;
    public static final int THEME_LIGHT = 1;
    public static final int THEME_DARK = 2;
    private static final String THEME_PREF = "themedata";
    private static final String THEME_KEY = "idetheme";

    public static void applyTheme(Context context, int type) {
        saveTheme(context, type);

        switch (type) {
            case THEME_LIGHT:
                AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_NO);
                break;
            case THEME_DARK:
                AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_YES);
                break;
            default:
                AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM);
        }
    }

    public static int getCurrentTheme(Context context) {
        return getPreferences(context).getInt(THEME_KEY, THEME_SYSTEM);
    }

    public static boolean isSystemTheme(Context context) {
        return getCurrentTheme(context) == THEME_SYSTEM;
    }

    public static int getSystemAppliedTheme(Context context) {
        int nightModeFlags = context.getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK;

        return switch (nightModeFlags) {
            case Configuration.UI_MODE_NIGHT_NO -> THEME_LIGHT;
            case Configuration.UI_MODE_NIGHT_YES -> THEME_DARK;
            default -> THEME_SYSTEM;
        };
    }

    private static void saveTheme(Context context, int theme) {
        getPreferences(context).edit().putInt(THEME_KEY, theme).apply();
    }

    public static final String KEY_MATERIAL_GLASS_ENABLED = "material_glass_enabled";
    public static final String KEY_PROJECTS_GLASS_FAB_ENABLED = "projects_glass_fab_enabled";
    public static final String KEY_EXPLORE_GLASS_FAB_ENABLED = "explore_glass_fab_enabled";
    public static final String KEY_DESIGN_GLASS_FAB_ENABLED = "design_glass_fab_enabled";
    public static final String KEY_EVENT_COMPONENT_GLASS_FAB_ENABLED = "event_component_glass_fab_enabled";
    public static final String KEY_MANAGEMENT_GLASS_FAB_ENABLED = "management_glass_fab_enabled";

    public static boolean isMaterialGlassEnabled(Context context) {
        return getPreferences(context).getBoolean(KEY_MATERIAL_GLASS_ENABLED, true);
    }

    public static void setMaterialGlassEnabled(Context context, boolean enabled) {
        getPreferences(context).edit().putBoolean(KEY_MATERIAL_GLASS_ENABLED, enabled).apply();
    }

    public static boolean isProjectsGlassFabEnabled(Context context) {
        return isMaterialGlassEnabled(context) && getPreferences(context).getBoolean(KEY_PROJECTS_GLASS_FAB_ENABLED, true);
    }

    public static void setProjectsGlassFabEnabled(Context context, boolean enabled) {
        getPreferences(context).edit().putBoolean(KEY_PROJECTS_GLASS_FAB_ENABLED, enabled).apply();
    }

    public static boolean isExploreGlassFabEnabled(Context context) {
        return isMaterialGlassEnabled(context) && getPreferences(context).getBoolean(KEY_EXPLORE_GLASS_FAB_ENABLED, true);
    }

    public static void setExploreGlassFabEnabled(Context context, boolean enabled) {
        getPreferences(context).edit().putBoolean(KEY_EXPLORE_GLASS_FAB_ENABLED, enabled).apply();
    }

    public static boolean isDesignGlassFabEnabled(Context context) {
        return isMaterialGlassEnabled(context) && getPreferences(context).getBoolean(KEY_DESIGN_GLASS_FAB_ENABLED, true);
    }

    public static void setDesignGlassFabEnabled(Context context, boolean enabled) {
        getPreferences(context).edit().putBoolean(KEY_DESIGN_GLASS_FAB_ENABLED, enabled).apply();
    }

    public static boolean isEventComponentGlassFabEnabled(Context context) {
        return isMaterialGlassEnabled(context) && getPreferences(context).getBoolean(KEY_EVENT_COMPONENT_GLASS_FAB_ENABLED, true);
    }

    public static void setEventComponentGlassFabEnabled(Context context, boolean enabled) {
        getPreferences(context).edit().putBoolean(KEY_EVENT_COMPONENT_GLASS_FAB_ENABLED, enabled).apply();
    }

    public static boolean isManagementGlassFabEnabled(Context context) {
        return isMaterialGlassEnabled(context) && getPreferences(context).getBoolean(KEY_MANAGEMENT_GLASS_FAB_ENABLED, true);
    }

    public static void setManagementGlassFabEnabled(Context context, boolean enabled) {
        getPreferences(context).edit().putBoolean(KEY_MANAGEMENT_GLASS_FAB_ENABLED, enabled).apply();
    }

    private static SharedPreferences getPreferences(Context context) {
        return context.getSharedPreferences(THEME_PREF, Context.MODE_PRIVATE);
    }
}