package a.a.a;

import android.app.Activity;
import android.content.Intent;
import android.content.res.Configuration;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuInflater;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.besome.sketch.beans.ProjectResourceBean;
import com.besome.sketch.editor.manage.sound.AddSoundActivity;
import com.besome.sketch.editor.manage.sound.ManageSoundActivity;

import java.io.File;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Locale;

import mod.hey.studios.util.Helper;
import mod.jbk.util.AudioMetadata;
import mod.jbk.util.SoundPlayingAdapter;
import sketchware.plus.R;
import sketchware.plus.databinding.FrManageSoundListBinding;
import sketchware.plus.databinding.ManageSoundBinding;
import sketchware.plus.databinding.ManageSoundListItemBinding;
import sketchware.plus.utility.FileUtil;
import sketchware.plus.utility.SketchwareUtil;

public class ow extends qA {

    public ArrayList<ProjectResourceBean> sounds;
    public boolean isSelecting = false;
    private String sc_id;
    private Adapter adapter;
    private String dirPath = "";

    private FrManageSoundListBinding binding;
    private ManageSoundBinding actBinding;

    private void updateNoSoundsTextVisibility() {
        if (sounds.isEmpty()) {
            binding.tvGuide.setVisibility(View.VISIBLE);
            binding.soundList.setVisibility(View.GONE);
        } else {
            binding.soundList.setVisibility(View.VISIBLE);
            binding.tvGuide.setVisibility(View.GONE);
        }
    }

    private void addSound() {
        stopPlayback();
        Intent intent = new Intent(getContext(), AddSoundActivity.class);
        intent.putExtra("sc_id", sc_id);
        intent.putExtra("dir_path", dirPath);
        intent.putExtra("sound_names", getSoundsNames());
        startActivityForResult(intent, 269);
    }

    private void editSound() {
        Intent intent = new Intent(getContext(), AddSoundActivity.class);
        intent.putExtra("sc_id", sc_id);
        intent.putExtra("dir_path", dirPath);
        intent.putExtra("sound_names", getSoundsNames());
        intent.putExtra("request_code", 270);
        intent.putExtra("project_resource", sounds.get(adapter.lastSelectedSound));
        startActivityForResult(intent, 270);
    }

    @Override
    public void onActivityCreated(Bundle savedInstanceState) {
        super.onActivityCreated(savedInstanceState);
        new oB().f(dirPath);
        sounds = new ArrayList<>();
        if (savedInstanceState == null) {
            sc_id = requireActivity().getIntent().getStringExtra("sc_id");
            dirPath = jC.d(sc_id).o();
            sketchware.plus.utility.ProjectResourceSyncManager.syncSounds(sc_id);
            ArrayList<ProjectResourceBean> arrayList = jC.d(sc_id).c;
            if (arrayList != null) {
                for (ProjectResourceBean projectResourceBean : arrayList) {
                    sounds.add(projectResourceBean.clone());
                }
            }
        } else {
            sc_id = savedInstanceState.getString("sc_id");
            dirPath = savedInstanceState.getString("dir_path");
            sketchware.plus.utility.ProjectResourceSyncManager.syncSounds(sc_id);
            sounds = savedInstanceState.getParcelableArrayList("sounds");
        }
        adapter.notifyDataSetChanged();
        updateNoSoundsTextVisibility();
    }

    @Override
    public void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == 269 && resultCode == Activity.RESULT_OK) {
            sounds.add(data.getParcelableExtra("project_resource"));
            SketchwareUtil.toast(Helper.getResString(R.string.design_manager_message_add_complete));

            adapter.notifyDataSetChanged();
            updateNoSoundsTextVisibility();
            ((ManageSoundActivity) requireActivity()).collectionSounds.loadProjectSounds();
        } else if (requestCode == 270 && resultCode == Activity.RESULT_OK) {
            sounds.set(adapter.lastSelectedSound, data.getParcelableExtra("project_resource"));
            SketchwareUtil.toast(Helper.getResString(R.string.design_manager_message_edit_complete));
            adapter.notifyDataSetChanged();
            updateNoSoundsTextVisibility();
            ((ManageSoundActivity) requireActivity()).collectionSounds.loadProjectSounds();
        }
    }

    @Override
    public void onConfigurationChanged(@NonNull Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
    }

    @Override
    public void onCreateOptionsMenu(@NonNull Menu menu, @NonNull MenuInflater inflater) {
        super.onCreateOptionsMenu(menu, inflater);
        inflater.inflate(R.menu.manage_sound_menu, menu);
        menu.findItem(R.id.menu_sound_delete).setVisible(!isSelecting);
    }

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, ViewGroup container, Bundle savedInstanceState) {
        setHasOptionsMenu(true);

        actBinding = ((ManageSoundActivity) requireActivity()).binding;
        binding = FrManageSoundListBinding.inflate(inflater, container, false);

        actBinding.btnDelete.setOnClickListener(view -> {
            if (sounds.isEmpty()) {
                SketchwareUtil.toast(Helper.getResString(R.string.common_message_no_item_delete));
            } else if (!mB.a() && isSelecting) {
                String rawDirPath = wq.b(sc_id) + File.separator + "files" + File.separator + "resource" + File.separator + "raw";
                for (int i = sounds.size() - 1; i >= 0; i--) {
                    ProjectResourceBean projectResourceBean = sounds.get(i);
                    projectResourceBean.curSoundPosition = 0;
                    if (projectResourceBean.isSelected) {
                        String soundPath = getFilePathFromResource(projectResourceBean);
                        FileUtil.deleteFile(soundPath);
                        if (projectResourceBean.resFullName != null) {
                            FileUtil.deleteFile(dirPath + File.separator + projectResourceBean.resFullName);
                            FileUtil.deleteFile(rawDirPath + File.separator + projectResourceBean.resFullName);
                        }
                        if (projectResourceBean.resName != null) {
                            FileUtil.deleteFile(dirPath + File.separator + projectResourceBean.resName);
                            FileUtil.deleteFile(rawDirPath + File.separator + projectResourceBean.resName);
                        }
                        sounds.remove(i);
                    }
                }
                adapter.notifyDataSetChanged();
                adapter.stopPlayback();
                saveSounds();
                SketchwareUtil.toast(Helper.getResString(R.string.common_message_complete_delete));
            }
            setSelecting(false);
            updateNoSoundsTextVisibility();
        });

        actBinding.btnCancel.setOnClickListener(view -> setSelecting(false));
        adapter = new Adapter(binding.soundList);
        binding.soundList.setAdapter(adapter);
        actBinding.fab.setOnClickListener(v -> {
            if (!mB.a()) {
                setSelecting(false);
                addSound();
            }
        });
        return binding.getRoot();
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        int itemId = item.getItemId();
        if (itemId == R.id.menu_sound_add) {
            setSelecting(false);
            addSound();
        } else if (itemId == R.id.menu_sound_delete) {
            setSelecting(!isSelecting);
        }
        return super.onOptionsItemSelected(item);
    }

    @Override
    public void onSaveInstanceState(Bundle outState) {
        outState.putString("sc_id", sc_id);
        outState.putString("dir_path", dirPath);
        outState.putParcelableArrayList("sounds", sounds);
        super.onSaveInstanceState(outState);
    }

    public void stopPlayback() {
        adapter.stopPlayback();
    }

    private void unselectAll() {
        for (ProjectResourceBean projectResourceBean : sounds) {
            projectResourceBean.isSelected = false;
        }
    }

    public void saveSounds() {
        String rawDirPath = wq.b(sc_id) + File.separator + "files" + File.separator + "resource" + File.separator + "raw";
        FileUtil.makeDir(rawDirPath);

        for (ProjectResourceBean sound : sounds) {
            if (sound.isNew) {
                File tempFile = new File(sound.resFullName);
                String srcPath = tempFile.exists() ? sound.resFullName : getFilePathFromName(sound.resFullName);
                String extension = FileUtil.getFileExtension(srcPath);
                String targetFileName = sound.resName + (extension.isEmpty() ? "" : "." + extension);
                String targetPath = rawDirPath + File.separator + targetFileName;

                FileUtil.deleteFile(targetPath);
                FileUtil.copyFile(srcPath, targetPath);
                sound.resFullName = targetFileName;
                sound.isNew = false;
            } else if (sound.isEdited) {
                String oldFilePath = rawDirPath + File.separator + sound.resFullName;
                String extension = FileUtil.getFileExtension(sound.resFullName);
                String targetFileName = sound.resName + (extension.isEmpty() ? "" : "." + extension);
                String targetPath = rawDirPath + File.separator + targetFileName;

                if (!sound.resFullName.equals(targetFileName)) {
                    FileUtil.deleteFile(targetPath);
                    if (new File(oldFilePath).exists()) {
                        FileUtil.copyFile(oldFilePath, targetPath);
                        FileUtil.deleteFile(oldFilePath);
                    } else {
                        String srcPath = getFilePathFromName(sound.resFullName);
                        FileUtil.copyFile(srcPath, targetPath);
                    }
                    sound.resFullName = targetFileName;
                }
                sound.isEdited = false;
            }
        }
        for (int i = 0; i < sounds.size(); i++) {
            ProjectResourceBean projectResourceBean = sounds.get(i);
            if (projectResourceBean.resFullName == null || projectResourceBean.resFullName.isEmpty()) {
                projectResourceBean.resFullName = projectResourceBean.resName;
            }
        }
        jC.d(sc_id).c(sounds);
        jC.d(sc_id).y();
        jC.a(sc_id).c(jC.d(sc_id));
        jC.a(sc_id).k();
        sketchware.plus.utility.ProjectResourceSyncManager.syncSounds(sc_id);
    }

    private boolean isResourceUnavailable(String str) {
        for (ProjectResourceBean projectResourceBean : sounds) {
            if (projectResourceBean.resName.equals(str)) {
                return true;
            }
        }
        return false;
    }

    public void setSelecting(boolean state) {
        isSelecting = state;
        requireActivity().invalidateOptionsMenu();
        unselectAll();
        if (isSelecting) {
            stopPlayback();
            boolean isGlass = sketchware.plus.utility.theme.ThemeManager.isMaterialGlassEnabled(requireContext())
                    && android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU;
            if (!isGlass) actBinding.fab.hide();
            actBinding.layoutBtnGroup.setVisibility(View.VISIBLE);
        } else {
            boolean isGlass = sketchware.plus.utility.theme.ThemeManager.isMaterialGlassEnabled(requireContext())
                    && android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU;
            if (!isGlass) actBinding.fab.show();
            actBinding.layoutBtnGroup.setVisibility(View.GONE);
        }
        adapter.notifyDataSetChanged();
    }

    private ArrayList<String> getSoundsNames() {
        ArrayList<String> arrayList = new ArrayList<>();
        arrayList.add("app_icon");
        for (ProjectResourceBean projectResourceBean : sounds) {
            arrayList.add(projectResourceBean.resName);
        }
        return arrayList;
    }

    public void handleImportedResources(ArrayList<ProjectResourceBean> resourceList) {
        ArrayList<ProjectResourceBean> newResources = new ArrayList<>();
        ArrayList<String> unavailableResourceNames = new ArrayList<>();

        for (ProjectResourceBean resource : resourceList) {
            if (isResourceUnavailable(resource.resName)) {
                unavailableResourceNames.add(resource.resName);
            } else {
                ProjectResourceBean newResource = new ProjectResourceBean(
                        ProjectResourceBean.PROJECT_RES_TYPE_FILE, resource.resName, resource.resFullName
                );
                newResource.isNew = true;
                newResources.add(newResource);
            }
        }

        if (!unavailableResourceNames.isEmpty()) {
            StringBuilder unavailableNames = new StringBuilder();
            for (String name : unavailableResourceNames) {
                if (unavailableNames.length() > 0) {
                    unavailableNames.append(", ");
                }
                unavailableNames.append(name);
            }
            SketchwareUtil.toast(Helper.getResString(R.string.common_message_name_unavailable) + "\n[" + unavailableNames + "]");
        } else {
            SketchwareUtil.toast(Helper.getResString(R.string.design_manager_message_import_complete));
            sounds.addAll(newResources);
            adapter.notifyDataSetChanged();
        }

        updateNoSoundsTextVisibility();
    }

    private String getFilePathFromName(String str) {
        return dirPath + File.separator + str;
    }

    private String getFilePathFromResource(ProjectResourceBean projectResourceBean) {
        if (projectResourceBean == null) return "";
        if (projectResourceBean.isNew && projectResourceBean.resFullName != null && new File(projectResourceBean.resFullName).exists()) {
            return projectResourceBean.resFullName;
        }
        String rawDirPath = wq.b(sc_id) + File.separator + "files" + File.separator + "resource" + File.separator + "raw";
        if (projectResourceBean.resFullName != null) {
            File directFile = new File(projectResourceBean.resFullName);
            if (directFile.exists()) {
                return directFile.getAbsolutePath();
            }
            File inRaw = new File(rawDirPath, projectResourceBean.resFullName);
            if (inRaw.exists()) {
                return inRaw.getAbsolutePath();
            }
            File inData = new File(dirPath, projectResourceBean.resFullName);
            if (inData.exists()) {
                FileUtil.makeDir(rawDirPath);
                File dest = new File(rawDirPath, projectResourceBean.resFullName);
                FileUtil.copyFile(inData.getAbsolutePath(), dest.getAbsolutePath());
                FileUtil.deleteFile(inData.getAbsolutePath());
                return dest.getAbsolutePath();
            }
        }
        if (projectResourceBean.resName != null) {
            String[] commonExts = new String[]{"", ".mp3", ".wav", ".ogg", ".m4a", ".aac", ".flac", ".3gp", ".amr", ".mid", ".opus", ".wma"};
            for (String ext : commonExts) {
                File fRaw = new File(rawDirPath, projectResourceBean.resName + ext);
                if (fRaw.exists()) return fRaw.getAbsolutePath();
                File fData = new File(dirPath, projectResourceBean.resName + ext);
                if (fData.exists()) {
                    FileUtil.makeDir(rawDirPath);
                    File dest = new File(rawDirPath, projectResourceBean.resName + ext);
                    FileUtil.copyFile(fData.getAbsolutePath(), dest.getAbsolutePath());
                    FileUtil.deleteFile(fData.getAbsolutePath());
                    return dest.getAbsolutePath();
                }
            }
        }
        String fallbackName = projectResourceBean.resFullName != null ? projectResourceBean.resFullName : projectResourceBean.resName;
        return rawDirPath + File.separator + fallbackName;
    }

    private class Adapter extends SoundPlayingAdapter<Adapter.ViewHolder> {
        private final LayoutInflater inflater;
        private int lastSelectedSound = -1;

        public Adapter(RecyclerView recyclerView) {
            super(requireActivity());
            inflater = LayoutInflater.from(requireActivity());
            if (recyclerView.getLayoutManager() instanceof LinearLayoutManager) {
                recyclerView.addOnScrollListener(new RecyclerView.OnScrollListener() {
                    @Override
                    public void onScrolled(@NonNull RecyclerView recyclerView, int dx, int dy) {
                        super.onScrolled(recyclerView, dx, dy);
                        boolean isGlass = sketchware.plus.utility.theme.ThemeManager.isMaterialGlassEnabled(requireContext())
                                && android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU;
                        if (!isGlass) {
                            if (dy > 2 && actBinding.fab.isEnabled()) {
                                actBinding.fab.hide();
                            } else if (dy < -2 && actBinding.fab.isEnabled()) {
                                actBinding.fab.show();
                            }
                        }
                    }
                });
            }
        }

        @Override
        public ProjectResourceBean getData(int position) {
            return sounds.get(position);
        }

        @Override
        public Path getAudio(int position) {
            var bean = sounds.get(position);
            return Paths.get(getFilePathFromResource(bean));
        }

        @Override
        public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
            sketchware.plus.utility.SegmentedListHelper.applySegmentedCard(holder.binding.layoutItem, position, getItemCount());
            ProjectResourceBean bean = sounds.get(position);

            if (!isSelecting) {
                var audioMetadata = holder.audioMetadata;
                var audio = getAudio(position);
                if (audioMetadata == null || !audioMetadata.getSource().equals(audio)) {
                    audioMetadata = holder.audioMetadata = AudioMetadata.fromPath(audio);
                    bean.totalSoundDuration = audioMetadata.getDurationInMs();
                    audioMetadata.setEmbeddedPictureAsAlbumCover(requireActivity(), holder.binding.imgAlbum);
                }
                holder.binding.imgAlbum.setVisibility(View.VISIBLE);
                holder.binding.deleteImgContainer.setVisibility(View.GONE);
            } else {
                holder.binding.imgAlbum.setVisibility(View.GONE);
                holder.binding.deleteImgContainer.setVisibility(View.VISIBLE);
            }

            holder.binding.imgDelete.setImageResource(bean.isSelected ? R.drawable.ic_checkmark_green_48dp : R.drawable.ic_trashcan_white_48dp);

            int positionInS = Math.max(0, bean.curSoundPosition / 1000);
            int totalDurationInS = Math.max(0, bean.totalSoundDuration / 1000);
            holder.binding.tvCurrenttime.setText(String.format(Locale.US, "%d:%02d", positionInS / 60, positionInS % 60));
            holder.binding.tvEndtime.setText(String.format(Locale.US, "%d:%02d", totalDurationInS / 60, totalDurationInS % 60));

            holder.binding.chkSelect.setChecked(bean.isSelected);
            holder.binding.tvSoundName.setText(bean.resName);

            boolean playing = position == soundPlayer.getNowPlayingPosition() && soundPlayer.isPlaying();
            holder.binding.imgPlay.setImageResource(playing ? R.drawable.ic_mtrl_circle_pause : R.drawable.ic_mtrl_circle_play);
            holder.binding.progPlaytime.setMax(Math.max(1, bean.totalSoundDuration));
            holder.binding.progPlaytime.setProgress(bean.curSoundPosition);
            setupSeekBar(holder, position);
        }

        @Override
        @NonNull
        public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            ManageSoundListItemBinding binding = ManageSoundListItemBinding.inflate(inflater, parent, false);
            return new ViewHolder(binding);
        }

        @Override
        public int getItemCount() {
            return sounds.size();
        }

        private class ViewHolder extends SoundPlayingAdapter.ViewHolder {
            private final ManageSoundListItemBinding binding;
            private AudioMetadata audioMetadata;

            public ViewHolder(@NonNull ManageSoundListItemBinding binding) {
                super(binding.getRoot());
                this.binding = binding;

                binding.chkSelect.setVisibility(View.GONE);

                binding.imgPlay.setOnClickListener(v -> {
                    if (!mB.a()) {
                        lastSelectedSound = getLayoutPosition();
                        if (!isSelecting) {
                            soundPlayer.onPlayPressed(lastSelectedSound);
                        }
                    }
                });

                binding.layoutItem.setOnClickListener(v -> {
                    if (!mB.a()) {
                        lastSelectedSound = getLayoutPosition();
                    }
                    if (isSelecting) {
                        binding.chkSelect.setChecked(!binding.chkSelect.isChecked());
                        sounds.get(lastSelectedSound).isSelected = binding.chkSelect.isChecked();
                        notifyItemChanged(lastSelectedSound);
                    } else {
                        stopPlayback();
                        editSound();
                    }
                });

                binding.layoutItem.setOnLongClickListener(v -> {
                    setSelecting(true);
                    lastSelectedSound = getLayoutPosition();
                    binding.chkSelect.setChecked(!binding.chkSelect.isChecked());
                    sounds.get(lastSelectedSound).isSelected = binding.chkSelect.isChecked();
                    return true;
                });
            }

            @Override
            protected TextView getCurrentPosition() {
                return binding.tvCurrenttime;
            }

            @Override
            protected ProgressBar getPlaybackProgress() {
                return binding.progPlaytime;
            }
        }
    }
}
