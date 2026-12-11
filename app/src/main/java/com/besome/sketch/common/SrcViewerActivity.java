package com.besome.sketch.common;

import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.BaseAdapter;
import android.widget.LinearLayout;
import android.widget.NumberPicker;

import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.besome.sketch.beans.SrcCodeBean;
import com.besome.sketch.ctrls.CommonSpinnerItem;
import com.besome.sketch.lib.base.BaseAppCompatActivity;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.util.ArrayList;

import a.a.a.ProjectBuilder;
import a.a.a.bB;
import a.a.a.jC;
import a.a.a.yq;
import mod.hey.studios.util.Helper;
import sketchware.plus.R;
import sketchware.plus.databinding.SrcViewerBinding;
import sketchware.plus.utility.EditorUtils;

public class SrcViewerActivity extends BaseAppCompatActivity {

    private SrcViewerBinding binding;
    private String sc_id;
    private ArrayList<SrcCodeBean> sourceCodeBeans;

    private String currentFileName = "";
    private int editorFontSize = 12;

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = SrcViewerBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        currentFileName = getIntent().hasExtra("current") ? getIntent().getStringExtra("current") : "";
        if (currentFileName == null) currentFileName = "";
        sc_id = savedInstanceState != null ? savedInstanceState.getString("sc_id") : getIntent().getStringExtra("sc_id");

        if (sc_id == null || sc_id.isEmpty()) {
            bB.b(getApplicationContext(), Helper.getResString(R.string.common_error_unknown), bB.TOAST_NORMAL).show();
            finish();
            return;
        }

        ViewCompat.setOnApplyWindowInsetsListener(binding.getRoot(), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(v.getPaddingLeft(), systemBars.top, v.getPaddingRight(), systemBars.bottom);
            return insets;
        });

        configureEditor();

        binding.changeFontSize.setOnClickListener(v -> showChangeFontSizeDialog());

        binding.filesListSpinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                if (sourceCodeBeans != null && position >= 0 && position < sourceCodeBeans.size()) {
                    SrcCodeBean bean = sourceCodeBeans.get(position);
                    String newFileName = bean.srcFileName != null ? bean.srcFileName : "";
                    boolean wasXml = currentFileName.endsWith(".xml");
                    boolean isXml = newFileName.endsWith(".xml");

                    if (bean.source != null && !binding.editor.getText().toString().equals(bean.source)) {
                        binding.editor.setText(bean.source);
                    }

                    if (currentFileName.isEmpty() || wasXml != isXml) {
                        if (isXml) {
                            EditorUtils.loadXmlConfig(binding.editor);
                        } else {
                            EditorUtils.loadJavaConfig(binding.editor);
                        }
                    }
                    currentFileName = newFileName;
                }
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {
            }
        });

        k(); // show loading

        new Thread(() -> {
            try {
                var yq = new yq(getBaseContext(), sc_id);
                var fileManager = jC.b(sc_id);
                var dataManager = jC.a(sc_id);
                var libraryManager = jC.c(sc_id);

                if (fileManager == null || dataManager == null || libraryManager == null) {
                    runOnUiThread(() -> {
                        if (isFinishing() || isDestroyed()) return;
                        h();
                        bB.b(getApplicationContext(), Helper.getResString(R.string.common_error_unknown), bB.TOAST_NORMAL).show();
                        finish();
                    });
                    return;
                }

                yq.a(libraryManager, fileManager, dataManager, a.a.a.yq.ExportType.SOURCE_CODE_VIEWING);
                ProjectBuilder builder = new ProjectBuilder(this, yq);
                builder.buildBuiltInLibraryInformation();
                try {
                    sourceCodeBeans = yq.a(fileManager, dataManager, builder.getBuiltInLibraryManager());
                } catch (Exception error) {
                    runOnUiThread(() -> {
                        if (isFinishing() || isDestroyed()) return;
                        h();
                        new MaterialAlertDialogBuilder(this).setTitle("Could not generate source")
                                .setMessage(error.getMessage() != null ? error.getMessage() : "Failed to generate source code")
                                .setPositiveButton(android.R.string.ok, null)
                                .setOnDismissListener(d -> finish()).show();
                    });
                    return;
                }

                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    if (sourceCodeBeans == null || sourceCodeBeans.isEmpty()) {
                        h();
                        bB.b(getApplicationContext(), Helper.getResString(R.string.common_error_unknown), bB.TOAST_NORMAL).show();
                    } else {
                        binding.filesListSpinner.setAdapter(new FilesListSpinnerAdapter());
                        for (SrcCodeBean src : sourceCodeBeans) {
                            if (src.srcFileName != null && src.srcFileName.equals(currentFileName)) {
                                binding.filesListSpinner.setSelection(sourceCodeBeans.indexOf(src));
                                break;
                            }
                        }
                        int selectedPosition = binding.filesListSpinner.getSelectedItemPosition();
                        if (selectedPosition >= 0 && selectedPosition < sourceCodeBeans.size()) {
                            SrcCodeBean initialBean = sourceCodeBeans.get(selectedPosition);
                            if (initialBean.source != null && !binding.editor.getText().toString().equals(initialBean.source)) {
                                binding.editor.setText(initialBean.source);
                            }
                        }
                        h(); // hide loading
                    }
                });
            } catch (Exception e) {
                e.printStackTrace();
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    h();
                    bB.b(getApplicationContext(), Helper.getResString(R.string.common_error_unknown), bB.TOAST_NORMAL).show();
                    finish();
                });
            }
        }).start();
    }

    private void configureEditor() {
        binding.editor.setTypefaceText(EditorUtils.getTypeface(this));
        binding.editor.setEditable(false);
        binding.editor.setTextSize(editorFontSize);
        binding.editor.setPinLineNumber(true);

        if (currentFileName.endsWith(".xml")) {
            EditorUtils.loadXmlConfig(binding.editor);
        } else {
            EditorUtils.loadJavaConfig(binding.editor);
        }
    }

    @Override
    public void onSaveInstanceState(Bundle outState) {
        outState.putString("sc_id", sc_id);
        super.onSaveInstanceState(outState);
    }

    private void showChangeFontSizeDialog() {
        NumberPicker picker = new NumberPicker(this);
        picker.setMinValue(8);
        picker.setMaxValue(30);
        picker.setWrapSelectorWheel(false);
        picker.setValue(editorFontSize);

        LinearLayout layout = new LinearLayout(this);
        layout.addView(picker, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER));

        new MaterialAlertDialogBuilder(this)
                .setTitle("Select font size")
                .setIcon(R.drawable.ic_mtrl_formattext)
                .setView(layout)
                .setPositiveButton("Apply", (dialog, which) -> {
                    editorFontSize = picker.getValue();
                    binding.editor.setTextSize(editorFontSize);
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    public class FilesListSpinnerAdapter extends BaseAdapter {

        private View getCustomSpinnerView(int position, View view, boolean isCurrentlyViewingFile) {
            CommonSpinnerItem spinnerItem = view != null ? (CommonSpinnerItem) view :
                    new CommonSpinnerItem(SrcViewerActivity.this);
            if (sourceCodeBeans != null && position >= 0 && position < sourceCodeBeans.size()) {
                spinnerItem.a(sourceCodeBeans.get(position).srcFileName, isCurrentlyViewingFile);
            }
            return spinnerItem;
        }

        @Override
        public int getCount() {
            return sourceCodeBeans != null ? sourceCodeBeans.size() : 0;
        }

        @Override
        public View getDropDownView(int position, View convertView, ViewGroup parent) {
            boolean isCheckmarkVisible = binding.filesListSpinner.getSelectedItemPosition() == position;
            return getCustomSpinnerView(position, convertView, isCheckmarkVisible);
        }

        @Override
        public Object getItem(int position) {
            return (sourceCodeBeans != null && position >= 0 && position < sourceCodeBeans.size()) ? sourceCodeBeans.get(position) : null;
        }

        @Override
        public long getItemId(int position) {
            return position;
        }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            return getCustomSpinnerView(position, convertView, false);
        }
    }
}
