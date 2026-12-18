package com.besome.sketch.editor.manage.sound;

import android.content.Intent;
import android.media.AudioAttributes;
import android.media.MediaMetadataRetriever;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.SeekBar;
import android.widget.Toast;

import com.besome.sketch.beans.ProjectResourceBean;
import com.besome.sketch.lib.base.BaseAppCompatActivity;
import com.bumptech.glide.Glide;

import java.io.File;
import java.util.ArrayList;
import java.util.Locale;

import a.a.a.HB;
import a.a.a.Qp;
import a.a.a.WB;
import a.a.a.bB;
import a.a.a.uq;
import a.a.a.wq;
import a.a.a.yy;
import mod.hey.studios.util.Helper;
import sketchware.plus.R;
import sketchware.plus.databinding.ManageSoundAddBinding;
import sketchware.plus.utility.FileUtil;

public class AddSoundCollectionActivity extends BaseAppCompatActivity implements View.OnClickListener {

    private static final int REQUEST_CODE_PICK_SOUND = 218;

    private ManageSoundAddBinding binding;
    private MediaPlayer mediaPlayer;
    private final Handler progressHandler = new Handler(Looper.getMainLooper());
    private Runnable progressRunnable;

    private ArrayList<ProjectResourceBean> soundsList;
    private String sc_id;
    private ProjectResourceBean editTarget;
    private boolean isEditMode = false;
    private Uri pickedSoundUri = null;
    private WB soundNameValidator;
    private boolean isSeeking = false;

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        enableEdgeToEdgeNoContrast();
        binding = ManageSoundAddBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        Intent intent = getIntent();
        soundsList = intent.getParcelableArrayListExtra("sounds");
        if (soundsList == null) soundsList = new ArrayList<>();
        sc_id = intent.getStringExtra("sc_id");
        editTarget = intent.getParcelableExtra("edit_target");

        if (editTarget != null) {
            isEditMode = true;
        }

        setupUI();
    }

    private void setupUI() {
        // Dialog backdrop click closes dialog
        binding.getRoot().setOnClickListener(v -> finish());
        binding.dialogCard.setOnClickListener(v -> {}); // prevent clicks inside card from closing

        binding.btnClose.setOnClickListener(v -> finish());
        binding.btnCancel.setOnClickListener(v -> finish());
        binding.btnSave.setOnClickListener(v -> saveSound());
        binding.play.setOnClickListener(this);
        binding.selectFile.setOnClickListener(this);

        binding.play.setEnabled(false);

        binding.seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (fromUser) {
                    binding.currentTime.setText(formatTime(progress));
                }
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
                isSeeking = true;
                stopProgressUpdater();
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
                isSeeking = false;
                if (mediaPlayer != null) {
                    mediaPlayer.seekTo(seekBar.getProgress());
                    binding.currentTime.setText(formatTime(seekBar.getProgress()));
                    if (mediaPlayer.isPlaying()) {
                        startProgressUpdater();
                    }
                } else {
                    seekBar.setProgress(0);
                }
            }
        });

        if (isEditMode) {
            binding.dialogTitle.setText(R.string.design_manager_sound_title_edit_sound_name);
            binding.selectFile.setVisibility(View.GONE);
            binding.edInput.setText(editTarget.resName);
            binding.fileName.setText(editTarget.resFullName);

            soundNameValidator = new WB(this, binding.tiInput, uq.b, getExistingNamesList(), editTarget.resName);

            String soundPath = wq.a() + File.separator + "sound" + File.separator + "data" + File.separator + editTarget.resFullName;
            loadAndPlayAudio(Uri.fromFile(new File(soundPath)));
        } else {
            binding.dialogTitle.setText(R.string.design_manager_sound_title_add_sound);
            binding.layoutControl.setVisibility(View.GONE);
            binding.selectFile.setVisibility(View.VISIBLE);

            soundNameValidator = new WB(this, binding.tiInput, uq.b, getExistingNamesList());
        }
    }

    private ArrayList<String> getExistingNamesList() {
        ArrayList<String> names = new ArrayList<>();
        names.add("app_icon");
        for (ProjectResourceBean bean : soundsList) {
            if (bean != null && bean.resName != null) {
                names.add(bean.resName);
            }
        }
        return names;
    }

    private void pickAudioFile() {
        Intent intent = new Intent(Intent.ACTION_GET_CONTENT);
        intent.setType("audio/*");
        startActivityForResult(Intent.createChooser(intent, getString(R.string.common_word_choose)), REQUEST_CODE_PICK_SOUND);
    }

    @Override
    public void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQUEST_CODE_PICK_SOUND && resultCode == RESULT_OK && data != null && data.getData() != null) {
            pickedSoundUri = data.getData();
            loadAndPlayAudio(pickedSoundUri);
        }
    }

    private void loadAndPlayAudio(Uri uri) {
        releaseMediaPlayer();

        try {
            mediaPlayer = new MediaPlayer();
            mediaPlayer.setAudioAttributes(new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build());

            mediaPlayer.setOnPreparedListener(mp -> {
                binding.play.setEnabled(true);
                binding.play.setImageResource(R.drawable.ic_mtrl_circle_pause);
                int duration = mp.getDuration();
                binding.seek.setMax(duration);
                binding.seek.setProgress(0);
                binding.fileLength.setText(formatTime(duration));
                binding.currentTime.setText("0:00");

                if (!isEditMode && pickedSoundUri != null) {
                    String fileName = getFileName(pickedSoundUri);
                    binding.fileName.setText(fileName);
                    if (binding.edInput.getText() == null || binding.edInput.getText().toString().trim().isEmpty()) {
                        binding.edInput.setText(FileUtil.getFileNameNoExtension(fileName));
                    }
                }

                loadAlbumArt(uri);
                binding.layoutControl.setVisibility(View.VISIBLE);
                binding.selectFile.setVisibility(View.GONE);

                mp.start();
                startProgressUpdater();
            });

            mediaPlayer.setOnCompletionListener(mp -> {
                stopProgressUpdater();
                binding.play.setImageResource(R.drawable.ic_mtrl_circle_play);
                binding.seek.setProgress(0);
                binding.currentTime.setText("0:00");
            });

            mediaPlayer.setDataSource(this, uri);
            mediaPlayer.prepareAsync();

        } catch (Exception e) {
            e.printStackTrace();
            bB.a(this, "Failed to load audio file", Toast.LENGTH_SHORT).show();
            binding.layoutControl.setVisibility(View.GONE);
            if (!isEditMode) {
                binding.selectFile.setVisibility(View.VISIBLE);
            }
        }
    }

    private void togglePlayPause() {
        if (mediaPlayer == null) return;

        if (mediaPlayer.isPlaying()) {
            mediaPlayer.pause();
            binding.play.setImageResource(R.drawable.ic_mtrl_circle_play);
            stopProgressUpdater();
        } else {
            mediaPlayer.start();
            binding.play.setImageResource(R.drawable.ic_mtrl_circle_pause);
            startProgressUpdater();
        }
    }

    private void startProgressUpdater() {
        stopProgressUpdater();
        progressRunnable = new Runnable() {
            @Override
            public void run() {
                if (mediaPlayer != null && mediaPlayer.isPlaying() && !isSeeking) {
                    int currentPos = mediaPlayer.getCurrentPosition();
                    binding.seek.setProgress(currentPos);
                    binding.currentTime.setText(formatTime(currentPos));
                    progressHandler.postDelayed(this, 100);
                }
            }
        };
        progressHandler.post(progressRunnable);
    }

    private void stopProgressUpdater() {
        if (progressRunnable != null) {
            progressHandler.removeCallbacks(progressRunnable);
            progressRunnable = null;
        }
    }

    private void loadAlbumArt(Uri uri) {
        MediaMetadataRetriever retriever = new MediaMetadataRetriever();
        try {
            retriever.setDataSource(this, uri);
            byte[] picture = retriever.getEmbeddedPicture();
            if (picture != null) {
                Glide.with(this).load(picture).centerCrop().into(binding.imgAlbum);
            } else {
                binding.imgAlbum.setImageResource(R.drawable.ic_mtrl_sound_preview);
            }
            retriever.release();
        } catch (Exception e) {
            binding.imgAlbum.setImageResource(R.drawable.ic_mtrl_sound_preview);
        }
    }

    private String getFileName(Uri uri) {
        String path = HB.a(this, uri);
        if (path != null && path.contains("/")) {
            return path.substring(path.lastIndexOf("/") + 1);
        }
        return uri.getLastPathSegment() != null ? uri.getLastPathSegment() : "audio_file";
    }

    private String formatTime(int positionMs) {
        int totalSeconds = positionMs / 1000;
        int minutes = totalSeconds / 60;
        int seconds = totalSeconds % 60;
        return String.format(Locale.US, "%d:%02d", minutes, seconds);
    }

    private void saveSound() {
        if (soundNameValidator == null || !soundNameValidator.b()) {
            return;
        }

        String inputName = Helper.getText(binding.edInput).trim();

        if (isEditMode) {
            try {
                Qp.g().a(editTarget, inputName, true);
                bB.a(this, getString(R.string.design_manager_message_edit_complete), Toast.LENGTH_SHORT).show();
                setResult(RESULT_OK);
                finish();
            } catch (Exception e) {
                e.printStackTrace();
                bB.a(this, "Error updating sound: " + e.getMessage(), Toast.LENGTH_SHORT).show();
            }
        } else {
            if (pickedSoundUri == null) {
                bB.a(this, "Please select an audio file first", Toast.LENGTH_SHORT).show();
                return;
            }

            String realPath = HB.a(this, pickedSoundUri);
            if (realPath == null) {
                bB.a(this, "Invalid audio file location", Toast.LENGTH_SHORT).show();
                return;
            }

            ProjectResourceBean bean = new ProjectResourceBean(ProjectResourceBean.PROJECT_RES_TYPE_FILE, inputName, realPath);
            bean.savedPos = 1;
            bean.isNew = true;

            try {
                Qp.g().a(sc_id, bean);
                bB.a(this, getString(R.string.design_manager_message_add_complete), Toast.LENGTH_SHORT).show();
                setResult(RESULT_OK);
                finish();
            } catch (Exception e) {
                String msg = e.getMessage() != null ? e.getMessage() : "";
                int messageId = 0;
                if ("duplicate_name".equals(msg)) messageId = R.string.collection_duplicated_name;
                else if ("file_no_exist".equals(msg)) messageId = R.string.collection_no_exist_file;
                else if ("fail_to_copy".equals(msg)) messageId = R.string.collection_failed_to_copy;

                if (messageId != 0) {
                    bB.a(this, getString(messageId), bB.TOAST_WARNING).show();
                } else {
                    bB.a(this, "Error adding sound", bB.TOAST_WARNING).show();
                }
            }
        }
    }

    @Override
    public void onClick(View v) {
        int id = v.getId();
        if (id == binding.play.getId()) {
            togglePlayPause();
        } else if (id == binding.selectFile.getId()) {
            pickAudioFile();
        }
    }

    private void releaseMediaPlayer() {
        stopProgressUpdater();
        if (mediaPlayer != null) {
            try {
                if (mediaPlayer.isPlaying()) {
                    mediaPlayer.stop();
                }
                mediaPlayer.release();
            } catch (Exception ignored) {}
            mediaPlayer = null;
        }
    }

    @Override
    public void onPause() {
        super.onPause();
        if (mediaPlayer != null && mediaPlayer.isPlaying()) {
            mediaPlayer.pause();
            binding.play.setImageResource(R.drawable.ic_mtrl_circle_play);
            stopProgressUpdater();
        }
    }

    @Override
    public void onDestroy() {
        releaseMediaPlayer();
        super.onDestroy();
    }
}
