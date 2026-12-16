package sketchware.plus.activities.resourceseditor.components.fragments;

import static sketchware.plus.utility.UI.animateLayoutChanges;

import android.content.Context;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Objects;

import mod.hey.studios.util.Helper;
import sketchware.plus.R;
import sketchware.plus.activities.resourceseditor.ResourcesEditorActivity;
import sketchware.plus.activities.resourceseditor.components.adapters.StringsAdapter;
import sketchware.plus.activities.resourceseditor.components.utils.StringsEditorManager;
import sketchware.plus.databinding.ResourcesEditorFragmentBinding;
import sketchware.plus.databinding.ViewStringEditorAddBinding;
import sketchware.plus.utility.FileUtil;
import sketchware.plus.utility.SketchwareUtil;
import sketchware.plus.utility.XmlUtil;

public class StringsEditor extends Fragment {
    private ResourcesEditorFragmentBinding binding;

    private ResourcesEditorActivity activity;

    public StringsAdapter adapter;

    public final ArrayList<HashMap<String, Object>> listmap = new ArrayList<>();
    private HashMap<Integer, String> notesMap = new HashMap<>();

    public boolean hasUnsavedChanges;
    public String filePath;

    public final StringsEditorManager stringsEditorManager = new StringsEditorManager();

    @Override
    public void onAttach(@NonNull Context context) {
        super.onAttach(context);
        if (context instanceof ResourcesEditorActivity) {
            activity = (ResourcesEditorActivity) context;
        }
    }

    public void setEditorActivity(ResourcesEditorActivity activity) {
        this.activity = activity;
    }

    public ResourcesEditorActivity getEditorActivity() {
        if (activity != null) {
            return activity;
        }
        if (getActivity() instanceof ResourcesEditorActivity) {
            activity = (ResourcesEditorActivity) getActivity();
            return activity;
        }
        if (getContext() instanceof ResourcesEditorActivity) {
            activity = (ResourcesEditorActivity) getContext();
            return activity;
        }
        return null;
    }

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        ResourcesEditorActivity act = getEditorActivity();
        if (act != null) {
            activity = act;
        }
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        binding = ResourcesEditorFragmentBinding.inflate(inflater, container, false);
        ResourcesEditorActivity act = getEditorActivity();
        if (act != null) {
            stringsEditorManager.sc_id = act.sc_id;
        }
        if (adapter != null) {
            binding.recyclerView.setAdapter(adapter);
        }
        updateNoContentLayout();
        return binding.getRoot();
    }

    public void updateStringsList(String filePath, int updateMode, boolean hasUnsavedChangesStatus) {
        this.filePath = filePath;
        hasUnsavedChanges = hasUnsavedChangesStatus;

        boolean isSkippingMode = updateMode == 1;
        boolean isMergeAndReplace = updateMode == 2;
        ResourcesEditorActivity act = getEditorActivity();
        if (act == null) return;

        stringsEditorManager.isDefaultVariant = act.variant == null || act.variant.isEmpty();

        ArrayList<HashMap<String, Object>> defaultStrings = new ArrayList<>();
        if ((act.variant == null || act.variant.isEmpty() || hasUnsavedChanges) && !FileUtil.isExistFile(filePath)) {
            String generatedContent = act.yq.getXMLString();
            stringsEditorManager.convertXmlStringsToListMap(generatedContent, defaultStrings);
        } else {
            stringsEditorManager.convertXmlStringsToListMap(FileUtil.readFileIfExist(filePath), defaultStrings);
        }
        notesMap = new HashMap<>(stringsEditorManager.notesMap);

        if (isSkippingMode) {
            HashSet<String> existingKeys = new HashSet<>();
            for (HashMap<String, Object> existingMap : listmap) {
                existingKeys.add((String) existingMap.get("key"));
            }

            for (HashMap<String, Object> stringMap : defaultStrings) {
                String key = (String) stringMap.get("key");
                if (existingKeys.add(key)) {
                    listmap.add(stringMap);
                }
            }
        } else {
            if (isMergeAndReplace) {
                HashSet<String> newKeys = new HashSet<>();
                for (HashMap<String, Object> stringMap : defaultStrings) {
                    newKeys.add((String) stringMap.get("key"));
                }

                listmap.removeIf(existingMap -> newKeys.contains((String) existingMap.get("key")));
            } else {
                listmap.clear();
            }
            listmap.addAll(defaultStrings);
        }

        act.runOnUiThread(() -> {
            adapter = new StringsAdapter(act, listmap, notesMap);
            if (binding != null) {
                binding.recyclerView.setAdapter(adapter);
                updateNoContentLayout();
            }
            act.checkForInvalidResources();
            if (hasUnsavedChanges) {
                this.filePath = act.stringsFilePath;
            }
        });
    }

    public void updateNoContentLayout() {
        if (listmap.isEmpty()) {
            binding.noContentLayout.setVisibility(View.VISIBLE);
            binding.noContentTitle.setText(String.format(Helper.getResString(R.string.resource_manager_no_list_title), "Strings"));
            binding.noContentBody.setText(String.format(Helper.getResString(R.string.resource_manager_no_list_body), "string"));
        } else {
            binding.noContentLayout.setVisibility(View.GONE);
        }
    }

    public void showAddStringDialog() {
        MaterialAlertDialogBuilder dialog = new MaterialAlertDialogBuilder(requireActivity());
        ViewStringEditorAddBinding binding = ViewStringEditorAddBinding.inflate(getLayoutInflater());
        dialog.setTitle("Create new string");
        binding.stringKeyInput.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                animateLayoutChanges(binding.getRoot());
                binding.importantNote.setVisibility(s.toString().equals("app_name") ? View.VISIBLE : View.GONE);
            }
        });
        dialog.setPositiveButton("Create", (d, which) -> {
            String key = Objects.requireNonNull(binding.stringKeyInput.getText()).toString();
            String value = Objects.requireNonNull(binding.stringValueInput.getText()).toString();

            if (key.isEmpty() || value.isEmpty()) {
                SketchwareUtil.toastError("Please fill in all fields");
                return;
            }

            if (stringsEditorManager.isXmlStringsExist(listmap, key)) {
                SketchwareUtil.toastError("\"" + key + "\" is already exist");
                return;
            }
            addString(key, value, Objects.requireNonNull(binding.stringHeaderInput.getText()).toString().trim());
            updateNoContentLayout();
        });
        dialog.setNegativeButton(getString(R.string.cancel), null);
        dialog.setView(binding.getRoot());
        dialog.show();
    }

    public void addString(final String key, final String text, String note) {
        hasUnsavedChanges = true;
        HashMap<String, Object> map = new HashMap<>();
        map.put("key", key);
        map.put("text", text);
        if (listmap.isEmpty()) {
            listmap.add(map);
            adapter.notifyItemInserted(0);
            if (!note.isEmpty()) {
                notesMap.put(0, note);
            }
            return;
        }
        listmap.add(map);
        int notifyPosition = listmap.size() - 1;
        if (!note.isEmpty()) {
            notesMap.put(notifyPosition, note);
        }
        adapter.notifyItemInserted(notifyPosition);
    }

    public void saveStringsFile() {
        if (hasUnsavedChanges) {
            XmlUtil.saveXml(filePath, stringsEditorManager.convertListMapToXmlStrings(listmap, notesMap));
            hasUnsavedChanges = false;
        }
    }
}
