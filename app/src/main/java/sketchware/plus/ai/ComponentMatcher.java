package sketchware.plus.ai;

import com.besome.sketch.beans.ComponentBean;
import com.besome.sketch.beans.ProjectLibraryBean;
import mod.hilal.saif.components.ComponentsHandler;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;

import a.a.a.eC;
import a.a.a.iC;
import a.a.a.jC;

public class ComponentMatcher {

    public static class ComponentTypeMatch {
        public final int typeId;
        public final String name;
        public final String description;
        public final boolean isCustom;

        public ComponentTypeMatch(int typeId, String name, String description, boolean isCustom) {
            this.typeId = typeId;
            this.name = name;
            this.description = description;
            this.isCustom = isCustom;
        }

        @Override
        public String toString() {
            return "typeId: " + typeId + ", name: \"" + name + "\"" + (isCustom ? " (custom)" : "") + (description != null && !description.isEmpty() ? ", desc: \"" + description + "\"" : "");
        }
    }

    public static class ComponentInstanceMatch {
        public final ComponentBean component;
        public final String javaName;

        public ComponentInstanceMatch(ComponentBean component, String javaName) {
            this.component = component;
            this.javaName = javaName;
        }
    }

    /**
     * Resolves a query string to the best matching Component Type ID.
     * Returns -1 if no suitable match found.
     */
    public static int resolveComponentType(String query) {
        ComponentTypeMatch match = matchComponentType(query);
        return match != null ? match.typeId : -1;
    }

    /**
     * Matches a query string to the best ComponentTypeMatch (built-in or custom).
     */
    public static ComponentTypeMatch matchComponentType(String query) {
        if (query == null || query.trim().isEmpty()) return null;
        String q = query.trim().toLowerCase(Locale.ROOT);

        // 1. Try direct integer parsing if query is a numeric ID
        try {
            int numericType = Integer.parseInt(q);
            String typeName = ComponentBean.getComponentTypeName(numericType);
            if (typeName != null && !typeName.isEmpty()) {
                return new ComponentTypeMatch(numericType, typeName, "", false);
            }
        } catch (NumberFormatException ignored) {}

        List<ComponentTypeMatch> allTypes = getAllKnownComponentTypes();

        // 2. Exact match on name
        for (ComponentTypeMatch type : allTypes) {
            String lowerName = type.name.toLowerCase(Locale.ROOT);
            if (lowerName.equals(q) || lowerName.replaceAll("[^a-z0-9]", "").equals(q.replaceAll("[^a-z0-9]", ""))) {
                return type;
            }
        }

        // 3. Common aliases / shortcuts
        int aliasTypeId = matchAlias(q);
        if (aliasTypeId != -1) {
            for (ComponentTypeMatch type : allTypes) {
                if (type.typeId == aliasTypeId) return type;
            }
        }

        // 4. Prefix match
        for (ComponentTypeMatch type : allTypes) {
            String lowerName = type.name.toLowerCase(Locale.ROOT);
            if (lowerName.startsWith(q) || lowerName.replaceAll("[^a-z0-9]", "").startsWith(q.replaceAll("[^a-z0-9]", ""))) {
                return type;
            }
        }

        // 5. Contains match
        for (ComponentTypeMatch type : allTypes) {
            String lowerName = type.name.toLowerCase(Locale.ROOT);
            if (lowerName.contains(q)) {
                return type;
            }
        }

        return null;
    }

    /**
     * Common component aliases/shortcuts for user/AI queries.
     */
    private static int matchAlias(String q) {
        String clean = q.replaceAll("[^a-z0-9]", "");
        switch (clean) {
            case "pref":
            case "prefs":
            case "sharedpref":
            case "sharedpreferences":
            case "sp":
            case "file":
                return ComponentBean.COMPONENT_TYPE_SHAREDPREF;
            case "fdb":
            case "firebasedb":
            case "firebasedatabase":
            case "database":
                return ComponentBean.COMPONENT_TYPE_FIREBASE;
            case "fauth":
            case "firebaseauth":
            case "auth":
                return ComponentBean.COMPONENT_TYPE_FIREBASE_AUTH;
            case "storage":
            case "firebasestorage":
            case "fstorage":
                return ComponentBean.COMPONENT_TYPE_FIREBASE_STORAGE;
            case "timer":
            case "timertask":
                return ComponentBean.COMPONENT_TYPE_TIMERTASK;
            case "net":
            case "req":
            case "network":
            case "requestnetwork":
            case "http":
                return ComponentBean.COMPONENT_TYPE_REQUEST_NETWORK;
            case "cam":
            case "camera":
                return ComponentBean.COMPONENT_TYPE_CAMERA;
            case "picker":
            case "filepicker":
                return ComponentBean.COMPONENT_TYPE_FILE_PICKER;
            case "anim":
            case "animator":
            case "objectanimator":
                return ComponentBean.COMPONENT_TYPE_OBJECTANIMATOR;
            case "ad":
            case "interstitial":
            case "interstitialad":
                return ComponentBean.COMPONENT_TYPE_INTERSTITIAL_AD;
            case "reward":
            case "rewarded":
            case "rewardedad":
                return ComponentBean.COMPONENT_TYPE_REWARDED_VIDEO_AD;
            case "tts":
            case "texttospeech":
                return ComponentBean.COMPONENT_TYPE_TEXT_TO_SPEECH;
            case "stt":
            case "speechtotext":
            case "speech":
                return ComponentBean.COMPONENT_TYPE_SPEECH_TO_TEXT;
            case "bt":
            case "blue":
            case "bluetooth":
            case "bluetoothconnect":
                return ComponentBean.COMPONENT_TYPE_BLUETOOTH_CONNECT;
            case "loc":
            case "location":
            case "locationmanager":
            case "gps":
                return ComponentBean.COMPONENT_TYPE_LOCATION_MANAGER;
            case "dialog":
                return ComponentBean.COMPONENT_TYPE_DIALOG;
            case "firestore":
            case "ffirestore":
                return ComponentBean.COMPONENT_TYPE_FIREBASE_FIRESTORE;
        }
        return -1;
    }

    /**
     * Searches known component types by query and returns a lightweight list (max results).
     */
    public static List<ComponentTypeMatch> searchComponentTypes(String query, int maxResults) {
        List<ComponentTypeMatch> matches = new ArrayList<>();
        if (query == null) query = "";
        String q = query.trim().toLowerCase(Locale.ROOT);

        List<ComponentTypeMatch> all = getAllKnownComponentTypes();
        if (q.isEmpty()) {
            int count = Math.min(all.size(), Math.max(1, maxResults));
            for (int i = 0; i < count; i++) {
                matches.add(all.get(i));
            }
            return matches;
        }

        // Filter by exact/prefix/contains
        for (ComponentTypeMatch type : all) {
            String lowerName = type.name.toLowerCase(Locale.ROOT);
            String lowerDesc = type.description != null ? type.description.toLowerCase(Locale.ROOT) : "";
            if (lowerName.contains(q) || lowerDesc.contains(q) || String.valueOf(type.typeId).equals(q)) {
                matches.add(type);
                if (matches.size() >= maxResults) break;
            }
        }
        return matches;
    }

    /**
     * Matches an existing component instance in a specific activity by query or ID.
     */
    public static ComponentInstanceMatch matchExistingComponent(eC dataManager, String javaName, String query) {
        if (dataManager == null || javaName == null || query == null || query.trim().isEmpty()) {
            return null;
        }
        ArrayList<ComponentBean> components = dataManager.e(javaName);
        if (components == null || components.isEmpty()) return null;

        String q = query.trim().toLowerCase(Locale.ROOT);

        // 1. Exact match on componentId
        for (ComponentBean cb : components) {
            if (cb != null && cb.componentId != null && cb.componentId.equalsIgnoreCase(q)) {
                return new ComponentInstanceMatch(cb, javaName);
            }
        }

        // 2. Contains / prefix match on componentId
        for (ComponentBean cb : components) {
            if (cb != null && cb.componentId != null && cb.componentId.toLowerCase(Locale.ROOT).startsWith(q)) {
                return new ComponentInstanceMatch(cb, javaName);
            }
        }

        // 3. Match by component type name
        for (ComponentBean cb : components) {
            if (cb != null) {
                String typeName = ComponentBean.getComponentTypeName(cb.type);
                if (typeName != null && typeName.toLowerCase(Locale.ROOT).contains(q)) {
                    return new ComponentInstanceMatch(cb, javaName);
                }
            }
        }

        return null;
    }

    /**
     * Gets all known built-in and custom component types.
     */
    public static List<ComponentTypeMatch> getAllKnownComponentTypes() {
        List<ComponentTypeMatch> list = new ArrayList<>();

        // Built-in component types (1 to 33)
        for (int i = 1; i <= 33; i++) {
            if (i == 29) continue; // Unused slot in Sketchware
            String typeName = ComponentBean.getComponentTypeName(i);
            if (typeName != null && !typeName.isEmpty()) {
                list.add(new ComponentTypeMatch(i, typeName, "", false));
            }
        }

        // Custom component types
        try {
            ArrayList<HashMap<String, Object>> customComps = ComponentsHandler.getCustomComponents();
            if (customComps != null) {
                for (HashMap<String, Object> comp : customComps) {
                    Object typeNameObj = comp.get("typeName");
                    Object descObj = comp.get("description");
                    if (typeNameObj instanceof String typeName) {
                        int id = ComponentsHandler.id(typeName);
                        if (id != -1) {
                            String desc = descObj instanceof String ? (String) descObj : "";
                            list.add(new ComponentTypeMatch(id, typeName, desc, true));
                        }
                    }
                }
            }
        } catch (Exception ignored) {}

        return list;
    }

    /**
     * Checks whether the given component type ID is a Firebase component.
     */
    public static boolean isFirebaseComponent(int typeId) {
        return typeId == ComponentBean.COMPONENT_TYPE_FIREBASE ||
               typeId == ComponentBean.COMPONENT_TYPE_FIREBASE_AUTH ||
               typeId == ComponentBean.COMPONENT_TYPE_FIREBASE_STORAGE ||
               typeId == ComponentBean.COMPONENT_TYPE_FIREBASE_AUTH_PHONE ||
               typeId == ComponentBean.COMPONENT_TYPE_FIREBASE_CLOUD_MESSAGE ||
               typeId == ComponentBean.COMPONENT_TYPE_FIREBASE_AUTH_GOOGLE_LOGIN ||
               typeId == ComponentBean.COMPONENT_TYPE_FIREBASE_FIRESTORE ||
               typeId == ComponentBean.COMPONENT_TYPE_FIREBASE_CRASHLYTICS;
    }

    /**
     * Checks whether Firebase library is enabled (turned ON) for the given project SC ID.
     */
    public static boolean isFirebaseOn(String scId) {
        if (scId == null || scId.trim().isEmpty()) return false;
        try {
            iC libraryManager = jC.c(scId);
            if (libraryManager == null) return false;
            ProjectLibraryBean firebaseLib = libraryManager.d();
            if (firebaseLib == null) return false;
            if (ProjectLibraryBean.LIB_USE_Y.equalsIgnoreCase(firebaseLib.useYn)) return true;
            String r1 = firebaseLib.reserved1 != null ? firebaseLib.reserved1.trim() : "";
            String r2 = firebaseLib.reserved2 != null ? firebaseLib.reserved2.trim() : "";
            String data = firebaseLib.data != null ? firebaseLib.data.trim() : "";
            String appId = firebaseLib.appId != null ? firebaseLib.appId.trim() : "";
            return !r1.isEmpty() || !r2.isEmpty() || !data.isEmpty() || !appId.isEmpty();
        } catch (Exception e) {
            return false;
        }
    }
}
