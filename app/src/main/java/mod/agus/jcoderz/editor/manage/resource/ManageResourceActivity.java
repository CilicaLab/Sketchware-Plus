package mod.agus.jcoderz.editor.manage.resource;

import android.annotation.SuppressLint;
import android.content.DialogInterface;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.view.animation.OvershootInterpolator;
import android.widget.Button;
import android.widget.PopupMenu;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.besome.sketch.lib.base.BaseAppCompatActivity;
import com.bumptech.glide.Glide;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import org.jetbrains.annotations.NotNull;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import sketchware.plus.filepicker.FilePickerCallback;
import sketchware.plus.filepicker.FilePickerDialogFragment;
import sketchware.plus.filepicker.FilePickerOptions;
import sketchware.plus.filepicker.SelectionMode;
import mod.bobur.XmlToSvgConverter;
import mod.hey.studios.code.SrcCodeEditor;
import mod.hey.studios.util.Helper;
import sketchware.plus.R;
import sketchware.plus.databinding.DialogCreateNewFileLayoutBinding;
import sketchware.plus.databinding.DialogInputLayoutBinding;
import sketchware.plus.databinding.ManageFileBinding;
import sketchware.plus.databinding.ManageJavaItemHsBinding;
import sketchware.plus.utility.FilePathUtil;
import sketchware.plus.utility.FileResConfig;
import sketchware.plus.utility.FileUtil;
import sketchware.plus.utility.SketchwareUtil;

@SuppressLint("SetTextI18n")
public class ManageResourceActivity extends BaseAppCompatActivity {

    private CustomAdapter adapter;
    private FilePickerDialogFragment dialog;
    private FilePathUtil fpu;
    private FileResConfig frc;
    private String numProj;
    private String temp;

    private ManageFileBinding binding;

    public static String getLastDirectory(String path) {
        if (path == null) return "";
        String normalized = path.replace('\\', '/');
        int lastSlashIndex = normalized.lastIndexOf('/');
        if (lastSlashIndex == -1) return "";
        String parentPath = normalized.substring(0, lastSlashIndex);
        lastSlashIndex = parentPath.lastIndexOf('/');
        if (lastSlashIndex == -1) return parentPath;
        return parentPath.substring(lastSlashIndex + 1);
    }

    private static boolean isDrawableDirectory(String dirName) {
        if (dirName == null) return false;
        String lower = dirName.toLowerCase();
        return lower.equals("drawable") || lower.startsWith("drawable-");
    }

    private static boolean isXmlVectorImage(String path) {
        if (path == null || !path.endsWith(".xml")) return false;
        String dirName = getLastDirectory(path);
        if (isDrawableDirectory(dirName)) return true;
        try {
            String content = FileUtil.readFile(path);
            return content.contains("<vector") || content.contains("<animated-vector");
        } catch (Exception ignored) {
            return false;
        }
    }

    @Override
    public void onCreate(Bundle savedInstanceState) {
        enableEdgeToEdgeNoContrast();
        super.onCreate(savedInstanceState);
        binding = ManageFileBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        if (getIntent().hasExtra("sc_id")) {
            numProj = getIntent().getStringExtra("sc_id");
        }
        Helper.fixFileprovider();
        frc = new FileResConfig(numProj);
        fpu = new FilePathUtil();
        setupDialog();
        checkDir();
        initToolbar();
    }

    private void checkDir() {
        String resPath = fpu.getPathResource(numProj);
        FileUtil.makeDir(resPath);
        FileUtil.makeDir(resPath + "/anim");
        FileUtil.makeDir(resPath + "/drawable");
        FileUtil.makeDir(resPath + "/drawable-xhdpi");
        FileUtil.makeDir(resPath + "/layout");
        FileUtil.makeDir(resPath + "/menu");
        FileUtil.makeDir(resPath + "/values");
        FileUtil.makeDir(resPath + "/raw");
        FileUtil.makeDir(resPath + "/font");

        sketchware.plus.ai.ResourceManagerAide.ensureDefaultValuesFiles(numProj);
        sketchware.plus.utility.ProjectResourceSyncManager.syncAll(numProj);

        temp = resPath;
        handleAdapter(temp);
        handleFab();
    }

    private void handleAdapter(String str) {
        ArrayList<String> resourceFile = frc.getResourceFile(str);
        //noinspection Java8ListSort
        Collections.sort(resourceFile, String.CASE_INSENSITIVE_ORDER);
        adapter = new CustomAdapter(resourceFile);
        binding.filesListRecyclerView.setAdapter(adapter);

        binding.noContentLayout.setVisibility(resourceFile.isEmpty() ? View.VISIBLE : View.GONE);
    }

    private boolean isInMainDirectory() {
        return temp.equals(fpu.getPathResource(numProj));
    }

    private void handleFab() {
        var optionsButton = binding.showOptionsButton;
        optionsButton.setText("Create or import");
        updateGlassFab();
    }

    private void initToolbar() {
        binding.topAppBar.setTitle("Resource Manager");
        binding.topAppBar.setNavigationOnClickListener(v -> onBackPressed());
        binding.showOptionsButton.setOnClickListener(view -> hideShowOptionsButton(false));
        binding.closeButton.setOnClickListener(view -> hideShowOptionsButton(true));
        binding.createNewButton.setOnClickListener(v -> {
            createNewDialog(isInMainDirectory());
            hideShowOptionsButton(true);
        });
        binding.importNewButton.setOnClickListener(v -> {
            dialog.show(getSupportFragmentManager(), "filePicker");
            hideShowOptionsButton(true);
        });

        updateGlassFab();
    }

    private void updateGlassFab() {
        boolean isGlass = sketchware.plus.utility.theme.ThemeManager.isMaterialGlassEnabled(this)
                && android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU;
        androidx.compose.ui.platform.ComposeView glassFabContainer = findViewById(R.id.compose_glass_fab_container);
        if (glassFabContainer != null) {
            if (isGlass) {
                binding.showOptionsButton.setVisibility(View.GONE);
                binding.optionsLayout.setVisibility(View.GONE);
                glassFabContainer.setVisibility(View.VISIBLE);
                dev.chrisbanes.insetter.Insetter.builder().margin(androidx.core.view.WindowInsetsCompat.Type.navigationBars()).applyToView(glassFabContainer);
                sketchware.plus.ui.glass.DesignGlassFabHelper.setupGlassFab(
                    glassFabContainer,
                    () -> createNewDialog(isInMainDirectory()),
                    () -> dialog.show(getSupportFragmentManager(), "filePicker"),
                    "Create " + (isInMainDirectory() ? "folder" : "file"),
                    "Import resource"
                );
            } else {
                glassFabContainer.setVisibility(View.GONE);
                binding.showOptionsButton.setVisibility(View.VISIBLE);
            }
        }
    }

    private void hideShowOptionsButton(boolean isHide) {
        binding.optionsLayout.animate()
                .translationY(isHide ? 300 : 0)
                .alpha(isHide ? 0 : 1)
                .setInterpolator(new OvershootInterpolator());

        binding.showOptionsButton.animate()
                .translationY(isHide ? 0 : 300)
                .alpha(isHide ? 1 : 0)
                .setInterpolator(new OvershootInterpolator());
    }

    @Override
    public void onResume() {
        super.onResume();
        if (numProj != null) {
            sketchware.plus.utility.ProjectResourceSyncManager.syncAll(numProj);
        }
        if (binding != null && binding.filesListRecyclerView != null && binding.filesListRecyclerView.getAdapter() != null) {
            binding.filesListRecyclerView.getAdapter().notifyDataSetChanged();
        }
        updateGlassFab();
    }

    @Override
    public void onBackPressed() {
        if (!isInMainDirectory() && temp != null) {
            File parent = new File(temp).getParentFile();
            if (parent != null && parent.getAbsolutePath().contains("resource")) {
                temp = parent.getAbsolutePath();
                handleAdapter(temp);
                handleFab();
                return;
            }
        }
        setResult(RESULT_OK);
        super.onBackPressed();
    }

    private void createNewDialog(boolean isFolder) {
        DialogCreateNewFileLayoutBinding dialogBinding = DialogCreateNewFileLayoutBinding.inflate(getLayoutInflater());
        var inputText = dialogBinding.inputText;

        var dialog = new MaterialAlertDialogBuilder(this)
                .setView(dialogBinding.getRoot())
                .setTitle(isFolder ? "Create a new folder" : "Create a new file")
                .setMessage("Enter a name for the new " + (isFolder ? "folder" : "file"))
                .setNegativeButton("Cancel", (dialogInterface, i) -> dialogInterface.dismiss())
                .setPositiveButton("Create", null)
                .create();

        dialogBinding.chipGroupTypes.setVisibility(View.GONE);
        if (!isFolder) {
            dialogBinding.inputText.setText(".xml");
        }

        dialog.setOnShowListener(dialogInterface -> {
            Button positiveButton = ((androidx.appcompat.app.AlertDialog) dialogInterface).getButton(DialogInterface.BUTTON_POSITIVE);
            positiveButton.setOnClickListener(view -> {
                if (Helper.getText(inputText).isEmpty()) {
                    SketchwareUtil.toastError("Invalid name");
                    return;
                }

                String name = Helper.getText(inputText);
                String path;
                if (isFolder) {
                    path = fpu.getPathResource(numProj) + "/" + name;
                } else {
                    path = new File(temp + File.separator + name).getAbsolutePath();
                }

                if (FileUtil.isExistFile(path)) {
                    SketchwareUtil.toastError("File exists already");
                    return;
                }
                if (isFolder) {
                    FileUtil.makeDir(path);
                } else {
                    FileUtil.writeFile(path, "<?xml version=\"1.0\" encoding=\"utf-8\"?>");
                }
                handleAdapter(temp);
                SketchwareUtil.toast("Created file successfully");
                dialog.dismiss();
            });

            dialog.setView(dialogBinding.getRoot());
            dialog.show();

            dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE);
            inputText.requestFocus();

            if (!isFolder) {
                inputText.setSelection(0);
            }
        });

        dialog.show();
    }

    private void setupDialog() {
        FilePickerOptions options = new FilePickerOptions();
        options.setSelectionMode(SelectionMode.BOTH);
        options.setMultipleSelection(true);
        options.setTitle("Select resource files");

        FilePickerCallback callback = new FilePickerCallback() {
            @Override
            public void onFilesSelected(@NotNull List<? extends File> files) {
                if (files.isEmpty()) {
                    SketchwareUtil.toastError("No files selected");
                    return;
                }
                for (File file : files) {
                    try {
                        FileUtil.copyDirectory(file, new File(temp + File.separator + file.getName()));
                    } catch (IOException e) {
                        SketchwareUtil.toastError("Couldn't import resource! [" + e.getMessage() + "]");
                    }
                }
                handleAdapter(temp);
                handleFab();
            }
        };

        dialog = new FilePickerDialogFragment(options, callback);
    }

    private void showRenameDialog(String path) {
        DialogInputLayoutBinding dialogBinding = DialogInputLayoutBinding.inflate(getLayoutInflater());

        var inputText = dialogBinding.inputText;

        var dialog = new MaterialAlertDialogBuilder(this)
                .setTitle("Rename")
                .setView(dialogBinding.getRoot())
                .setNegativeButton("Cancel", (dialogInterface, i) -> dialogInterface.dismiss())
                .setPositiveButton("Rename", (dialogInterface, i) -> {
                    if (!Helper.getText(inputText).isEmpty()) {
                        if (FileUtil.renameFile(path, path.substring(0, path.lastIndexOf("/")) + "/" + Helper.getText(inputText))) {
                            SketchwareUtil.toast("Renamed successfully");
                        } else {
                            SketchwareUtil.toastError("Renaming failed");
                        }
                        handleAdapter(temp);
                        handleFab();
                    }
                    dialogInterface.dismiss();
                })
                .create();


        try {
            inputText.setText(path.substring(path.lastIndexOf("/") + 1));
        } catch (IndexOutOfBoundsException e) {
            inputText.setText(path);
        }

        dialog.setView(dialogBinding.getRoot());
        dialog.show();

        dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE);
        inputText.requestFocus();
    }

    private void showDeleteDialog(int position) {
        new MaterialAlertDialogBuilder(this)
                .setTitle("Delete " + Uri.fromFile(new File(adapter.getItem(position))).getLastPathSegment() + "?")
                .setMessage("Are you sure you want to delete this " + (FileUtil.isDirectory(adapter.getItem(position)) ? "folder" : "file") + "? "
                        + "This action cannot be undone.")
                .setPositiveButton(R.string.common_word_delete, (dialog, which) -> {
                    FileUtil.deleteFile(frc.listFileResource.get(position));
                    handleAdapter(temp);
                    SketchwareUtil.toast("Deleted");
                })
                .setNegativeButton(R.string.common_word_cancel, null)
                .create()
                .show();
    }

    private void goEdit(int position) {
        if (frc.listFileResource.get(position).endsWith("xml")) {
            Intent intent = new Intent();
            intent.setClass(getApplicationContext(), SrcCodeEditor.class);
            intent.putExtra("title", Uri.parse(frc.listFileResource.get(position)).getLastPathSegment());
            intent.putExtra("content", frc.listFileResource.get(position));
            intent.putExtra("xml", "");
            if (getIntent().hasExtra("sc_id")) {
                intent.putExtra("sc_id", getIntent().getStringExtra("sc_id"));
            }
            startActivity(intent);
        } else {
            SketchwareUtil.toast("Only XML files can be edited");
        }
    }

    private void goEdit2(int position) {
        if (frc.listFileResource.get(position).endsWith("xml")) {
            Intent intent = new Intent();
            intent.setClass(getApplicationContext(), SrcCodeEditor.class);
            intent.putExtra("title", Uri.parse(frc.listFileResource.get(position)).getLastPathSegment());
            intent.putExtra("content", frc.listFileResource.get(position));
            intent.putExtra("xml", "");
            startActivity(intent);
        } else {
            SketchwareUtil.toast("Only XML files can be edited");
        }
    }

    private class CustomAdapter extends RecyclerView.Adapter<CustomAdapter.ViewHolder> {

        private final ArrayList<String> data;

        public CustomAdapter(ArrayList<String> arrayList) {
            data = arrayList;
        }

        @NonNull
        @Override
        public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            ManageJavaItemHsBinding binding = ManageJavaItemHsBinding.inflate(LayoutInflater.from(parent.getContext()), parent, false);
            return new ViewHolder(binding);
        }

        @Override
        public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
            String path = data.get(position);
            var binding = holder.binding;

            binding.more.setVisibility(FileUtil.isDirectory(path) ? View.GONE : View.VISIBLE);
            binding.title.setText(Uri.parse(path).getLastPathSegment());

            if (FileUtil.isDirectory(path)) {
                binding.icon.setImageResource(R.drawable.ic_mtrl_folder);
            } else {
                boolean loaded = false;
                try {
                    if (FileUtil.isImageFile(path)) {
                        Glide.with(ManageResourceActivity.this).load(new File(path)).into(binding.icon);
                        loaded = true;
                    } else if (path.endsWith(".xml") && isXmlVectorImage(path)) {
                        new XmlToSvgConverter().setImageVectorFromFile(binding.icon, path);
                        loaded = true;
                    }
                } catch (Exception ignored) {
                }

                if (!loaded) {
                    if (path.endsWith(".xml")) {
                        String parentDir = getLastDirectory(path).toLowerCase();
                        if (parentDir.startsWith("layout")) {
                            binding.icon.setImageResource(R.drawable.ic_mtrl_design);
                        } else if (parentDir.startsWith("values")) {
                            binding.icon.setImageResource(R.drawable.ic_mtrl_code);
                        } else {
                            binding.icon.setImageResource(R.drawable.ic_mtrl_code);
                        }
                    } else {
                        binding.icon.setImageResource(R.drawable.ic_mtrl_file);
                    }
                }
            }

            binding.more.setOnClickListener(v -> {
                PopupMenu popupMenu = new PopupMenu(ManageResourceActivity.this, v);
                popupMenu.inflate(R.menu.popup_menu_double);
                popupMenu.getMenu().getItem(0).setVisible(false);
                popupMenu.setOnMenuItemClickListener(item -> {
                    switch (item.getTitle().toString()) {
                        case "Edit with..." -> {
                            if (frc.listFileResource.get(position).endsWith("xml")) {
                                Intent intent = new Intent(Intent.ACTION_VIEW);
                                intent.setDataAndType(Uri.fromFile(new File(frc.listFileResource.get(position))), "text/plain");
                                startActivity(intent);
                            } else {
                                SketchwareUtil.toast("Only XML files can be edited");
                            }
                        }
                        case "Edit" -> goEdit2(position);
                        case "Delete" -> showDeleteDialog(position);
                        case "Rename" -> showRenameDialog(frc.listFileResource.get(position));
                        default -> {
                            return false;
                        }
                    }
                    return true;
                });
                popupMenu.show();
            });

            binding.getRoot().setOnLongClickListener(v -> {
                if (FileUtil.isDirectory(frc.listFileResource.get(position))) {
                    PopupMenu popupMenu = new PopupMenu(ManageResourceActivity.this, binding.more);
                    popupMenu.getMenu().add("Delete");
                    popupMenu.setOnMenuItemClickListener(item -> {
                        showDeleteDialog(position);
                        return true;
                    });
                    popupMenu.show();
                } else {
                    binding.more.performClick();
                }
                return true;
            });
            binding.getRoot().setOnClickListener(view -> {
                if (FileUtil.isDirectory(frc.listFileResource.get(position))) {
                    temp = frc.listFileResource.get(position);
                    handleAdapter(temp);
                    handleFab();
                    return;
                }
                goEdit(position);
            });
        }

        public String getItem(int position) {
            return data.get(position);
        }

        @Override
        public int getItemCount() {
            return data.size();
        }

        class ViewHolder extends RecyclerView.ViewHolder {
            private final ManageJavaItemHsBinding binding;

            public ViewHolder(ManageJavaItemHsBinding binding) {
                super(binding.getRoot());
                this.binding = binding;
            }
        }
    }
}
