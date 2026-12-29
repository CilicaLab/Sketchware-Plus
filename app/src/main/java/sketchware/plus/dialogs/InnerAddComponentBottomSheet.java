package sketchware.plus.dialogs;

import android.content.Context;
import android.content.Intent;
import android.hardware.Sensor;
import android.net.Uri;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.view.inputmethod.InputMethodManager;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.besome.sketch.beans.ComponentBean;
import com.besome.sketch.beans.ProjectFileBean;
import com.besome.sketch.beans.ProjectLibraryBean;
import com.google.android.material.bottomsheet.BottomSheetDialogFragment;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.util.Arrays;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import a.a.a.GB;
import a.a.a.SB;
import a.a.a.ZB;
import a.a.a.bB;
import a.a.a.jC;
import a.a.a.mB;
import a.a.a.uq;
import mod.hey.studios.util.Helper;
import mod.hilal.saif.components.ComponentsHandler;
import sketchware.plus.R;
import sketchware.plus.ai.ComponentMatcher;
import sketchware.plus.databinding.LogicAddComponentDialogBinding;
import sketchware.plus.lib.DebouncedClickListener;

public class InnerAddComponentBottomSheet extends BottomSheetDialogFragment {
    private final AtomicInteger selectedMime = new AtomicInteger(0);
    private LogicAddComponentDialogBinding binding;
    private OnSaveClickListener onSaveClickListener;
    private String scId;
    private ComponentBean componentBean;
    private ProjectFileBean projectFileBean;

    private ZB componentNameValidator;
    private SB componentFileNameValidator;
    private SB componentFirebasePathValidator;
    private SB componentMimeTypeValidator;

    public static InnerAddComponentBottomSheet newInstance(String scId, ProjectFileBean projectFileBean, ComponentBean componentBean, OnSaveClickListener onSaveClickListener) {
        InnerAddComponentBottomSheet sheet = new InnerAddComponentBottomSheet();
        sheet.setOnSaveClickListener(onSaveClickListener);

        Bundle args = new Bundle();
        args.putString("sc_id", scId);
        args.putParcelable("project_file_bean", projectFileBean);
        args.putParcelable("component_bean", componentBean);
        sheet.setArguments(args);
        return sheet;
    }

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        Bundle args = getArguments();
        scId = args.getString("sc_id");
        componentBean = args.getParcelable("component_bean");
        projectFileBean = args.getParcelable("project_file_bean");
    }

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, ViewGroup container, Bundle savedInstanceState) {
        binding = LogicAddComponentDialogBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        switch (componentBean.type) {
            case ComponentBean.COMPONENT_TYPE_SHAREDPREF:
                binding.tiInputFilename.setVisibility(View.VISIBLE);
                break;

            case ComponentBean.COMPONENT_TYPE_FIREBASE:
            case ComponentBean.COMPONENT_TYPE_FIREBASE_STORAGE:
                binding.tiInputFirebasePath.setVisibility(View.VISIBLE);
                break;

            case ComponentBean.COMPONENT_TYPE_GYROSCOPE:
                if (!GB.b(getContext(), Sensor.TYPE_GYROSCOPE)) {
                    binding.cardWarning.setVisibility(View.VISIBLE);
                    binding.warning.setText(Helper.getResString(R.string.message_device_not_support));
                }
                break;

            case ComponentBean.COMPONENT_TYPE_FILE_PICKER:
                binding.tiInputFilePicker.setVisibility(View.VISIBLE);
                break;
        }

        binding.title.setText(ComponentBean.getComponentName(getContext(), componentBean.type));
        binding.icon.setImageResource(ComponentBean.getIconResource(componentBean.type));
        binding.description.setText(ComponentsHandler.description(componentBean.type));

        binding.btnSave.setText(Helper.getResString(R.string.common_word_add));
        binding.btnReadDocs.setText(Helper.getResString(R.string.component_add_docs_button_title_go_to_docs));

        binding.tiInput.setHint(Helper.getResString(R.string.component_hint_enter_name));
        binding.tiInputFilename.setHint(Helper.getResString(R.string.component_file_hint_enter_file_name));
        binding.tiInputFirebasePath.setHint(Helper.getResString(R.string.design_library_firebase_hint_enter_data_location));
        binding.tiInputFilePicker.setHint(Helper.getResString(R.string.component_file_picker_hint_mime_type));

        binding.tiInputFirebasePath.setHelperText(Helper.getResString(R.string.design_library_firebase_guide_path_example));
        binding.tiInputFilePicker.setHelperText(Helper.getResString(R.string.component_description_file_picker_guide_mime_type_example));

        binding.tiInputFilePicker.setEndIconOnClickListener(v -> showFilePickerMimeTypeSelectionDialog());

        binding.edInput.setOnClickListener(this::showKeyboard);
        binding.edInput.setOnFocusChangeListener((v, hasFocus) -> {
            if (hasFocus) showKeyboard(v);
        });
        binding.edInputFilename.setOnClickListener(this::showKeyboard);
        binding.edInputFilename.setOnFocusChangeListener((v, hasFocus) -> {
            if (hasFocus) showKeyboard(v);
        });
        binding.edInputFirebasePath.setOnClickListener(this::showKeyboard);
        binding.edInputFirebasePath.setOnFocusChangeListener((v, hasFocus) -> {
            if (hasFocus) showKeyboard(v);
        });
        binding.edInputFilePicker.setOnClickListener(this::showKeyboard);
        binding.edInputFilePicker.setOnFocusChangeListener((v, hasFocus) -> {
            if (hasFocus) showKeyboard(v);
        });

        componentNameValidator = new ZB(getContext(), binding.tiInput, uq.b, uq.a(), jC.a(scId).a(projectFileBean));
        componentFileNameValidator = new SB(getContext(), binding.tiInputFilename, 1, 20);
        componentFirebasePathValidator = new SB(getContext(), binding.tiInputFirebasePath, 0, 100);
        componentMimeTypeValidator = new SB(getContext(), binding.tiInputFilePicker, 1, 50);

        binding.btnReadDocs.setOnClickListener(v -> {
            if (!mB.a()) {
                String componentDocsUrlByTypeName = ComponentBean.getComponentDocsUrlByTypeName(componentBean.type);
                if (componentDocsUrlByTypeName.isEmpty()) {
                    bB.a(getContext(), Helper.getResString(R.string.component_add_message_docs_updated_soon), bB.TOAST_NORMAL).show();
                    return;
                }
                try {
                    Intent intent = new Intent(Intent.ACTION_VIEW);
                    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    intent.setData(Uri.parse(componentDocsUrlByTypeName));
                    intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    intent.addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
                    intent.addFlags(Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
                    startActivity(intent);
                } catch (Exception unused) {
                    showInstallBrowserDialog();
                }
            }
        });

        binding.btnCancel.setOnClickListener(v -> dismiss());
        binding.btnSave.setOnClickListener(new DebouncedClickListener() {
            @Override
            protected void onDebouncedClick(View v) {
                if (checks() && getContext() != null) {
                    bB.a(requireContext(), Helper.getResString(R.string.component_message_component_block_added), bB.TOAST_WARNING).show();
                    mB.a(requireContext(), binding.edInput);
                    onSaveClickListener.onSaveClick(InnerAddComponentBottomSheet.this);
                }
            }
        });
    }

    @Override
    public void onStart() {
        super.onStart();
        if (getDialog() != null && getDialog().getWindow() != null) {
            getDialog().getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        }
    }

    private void showKeyboard(View view) {
        if (view == null) return;
        view.requestFocus();
        view.post(() -> {
            if (getContext() != null) {
                InputMethodManager imm = (InputMethodManager) getContext().getSystemService(Context.INPUT_METHOD_SERVICE);
                if (imm != null) {
                    imm.showSoftInput(view, InputMethodManager.SHOW_IMPLICIT);
                }
            }
        });
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
        onSaveClickListener = null;
    }

    private void setOnSaveClickListener(OnSaveClickListener onSaveClickListener) {
        this.onSaveClickListener = onSaveClickListener;
    }

    private void showFilePickerMimeTypeSelectionDialog() {
        AtomicInteger selectedChoice = new AtomicInteger(selectedMime.get());

        List<String> mimeTypes = Arrays.asList("*/*", "image/*", "audio/*", "text/*");
        List<String> mimeTypeLabels = Arrays.asList(
                getString(R.string.component_file_picker_title_select_mime_type_all_files),
                getString(R.string.component_file_picker_title_select_mime_type_image_files),
                getString(R.string.component_file_picker_title_select_mime_type_audio_files),
                getString(R.string.component_file_picker_title_select_mime_type_text_files)
        );

        new MaterialAlertDialogBuilder(getContext())
                .setTitle(R.string.component_file_picker_title_select_mime_type)
                .setSingleChoiceItems(mimeTypeLabels.toArray(new String[0]), selectedMime.get(), (dialog, which) -> selectedChoice.set(which))
                .setPositiveButton(R.string.common_word_select, (dialog, which) -> {
                    String selectedMimeType = mimeTypes.get(selectedChoice.get());
                    selectedMime.set(selectedChoice.get());
                    binding.edInputFilePicker.setText(selectedMimeType);
                })
                .setNegativeButton(R.string.common_word_cancel, (dialog, which) -> dialog.dismiss())
                .show();
    }

    private boolean checks() {
        int componentType = componentBean.type;
        String componentId = Helper.getText(binding.edInput);
        if (!componentNameValidator.b()) {
            return false;
        }
        switch (componentType) {
            case ComponentBean.COMPONENT_TYPE_SHAREDPREF:
                if (!componentFileNameValidator.b()) {
                    return false;
                }
                jC.a(scId).a(projectFileBean.getJavaName(), componentType, componentId, Helper.getText(binding.edInputFilename));
                break;

            case ComponentBean.COMPONENT_TYPE_FIREBASE:
            case ComponentBean.COMPONENT_TYPE_FIREBASE_STORAGE:
                if (!componentFirebasePathValidator.b()) {
                    return false;
                }
                if (!ComponentMatcher.isFirebaseOn(scId)) {
                    bB.b(getContext(), Helper.getResString(R.string.design_library_guide_setup_first), bB.TOAST_WARNING).show();
                    return false;
                }
                jC.a(scId).a(projectFileBean.getJavaName(), componentType, componentId, Helper.getText(binding.edInputFirebasePath));
                break;

            case ComponentBean.COMPONENT_TYPE_FIREBASE_AUTH:
                if (!ComponentMatcher.isFirebaseOn(scId)) {
                    bB.b(getContext(), Helper.getResString(R.string.design_library_guide_setup_first), bB.TOAST_WARNING).show();
                    return false;
                } else if (jC.c(scId).d() == null || jC.c(scId).d().reserved2 == null || jC.c(scId).d().reserved2.trim().isEmpty()) {
                    bB.b(getContext(), Helper.getResString(R.string.design_library_firebase_guide_setup_first), bB.TOAST_WARNING).show();
                    return false;
                } else {
                    jC.a(scId).a(projectFileBean.getJavaName(), componentType, componentId, Helper.getText(binding.edInputFirebasePath));
                }
                break;

            case ComponentBean.COMPONENT_TYPE_FRAGMENT_ADAPTER:
                if (jC.c(scId).c().useYn.equals(ProjectLibraryBean.LIB_USE_N)) {
                    bB.b(getContext(), Helper.getResString(R.string.design_library_guide_setup_first), bB.TOAST_WARNING).show();
                    return false;
                }
                jC.a(scId).a(projectFileBean.getJavaName(), componentType, componentId);
                break;

            case ComponentBean.COMPONENT_TYPE_INTERSTITIAL_AD:
            case ComponentBean.COMPONENT_TYPE_REWARDED_VIDEO_AD:
                if (jC.c(scId).b().useYn.equals(ProjectLibraryBean.LIB_USE_N)) {
                    bB.b(getContext(), Helper.getResString(R.string.design_library_admob_component_setup_first), bB.TOAST_WARNING).show();
                    return false;
                }
                jC.a(scId).a(projectFileBean.getJavaName(), componentType, componentId);
                break;

            case ComponentBean.COMPONENT_TYPE_FILE_PICKER:
                if (Helper.getText(binding.edInputFilePicker).isEmpty() || !componentMimeTypeValidator.b()) {
                    return false;
                }
                jC.a(scId).a(projectFileBean.getJavaName(), componentType, componentId, Helper.getText(binding.edInputFilePicker));
                break;

            default:
                jC.a(scId).a(projectFileBean.getJavaName(), componentType, componentId);
        }
        jC.a(scId).k();
        return true;
    }

    /**
     * Show dialog about installing Google Chrome.
     */
    public void showInstallBrowserDialog() {
        MaterialAlertDialogBuilder dialog = new MaterialAlertDialogBuilder(getContext());
        dialog.setIcon(R.drawable.chrome_96);
        dialog.setTitle(Helper.getResString(R.string.title_compatible_chrome_browser));
        dialog.setMessage(Helper.getResString(R.string.message_compatible_chrome_brower));
        dialog.setPositiveButton(Helper.getResString(R.string.common_word_ok), (v, which) -> {
            if (!mB.a()) {
                Intent intent = new Intent(Intent.ACTION_VIEW);
                intent.setData(Uri.parse("market://details?id=com.android.chrome"));
                startActivity(intent);
                v.dismiss();
            }
        });
        dialog.setNegativeButton(Helper.getResString(R.string.common_word_cancel), null);
        dialog.show();
    }

    public interface OnSaveClickListener {
        void onSaveClick(InnerAddComponentBottomSheet sheet);
    }
}
