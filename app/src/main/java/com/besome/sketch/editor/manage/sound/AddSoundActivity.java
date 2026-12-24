package com.besome.sketch.editor.manage.sound;

import android.app.Activity;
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
import mod.hey.studios.util.Helper;
import sketchware.plus.R;
import sketchware.plus.databinding.ManageSoundAddBinding;
import sketchware.plus.utility.FileUtil;
import sketchware.plus.utility.SketchwareUtil;

public class AddSoundActivity extends BaseAppCompatActivity implements View.OnClickListener {

    private static final int REQUEST_CODE_SOUND_PICKER = 218;

    private ManageSoundAddBinding binding;
    private MediaPlayer mediaPlayer;
    private final Handler progressHandler = new Handler(Looper.getMainLooper());
    private Runnable progressRunnable;

    private ArrayList<String> existingSoundNames;
    private String sc_id;
    private String soundsDirectory;
    private ProjectResourceBean projectResourceBean;
    private Uri soundUri = null;
    private WB soundNameValidator;
    private boolean isSeeking = false;
    private boolean isEditing = false;

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        enableEdgeToEdgeNoContrast();
        binding = ManageSoundAddBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        Intent intent = getIntent();
        existingSoundNames = intent.getStringArrayListExtra("sound_names");
        if (existingSoundNames == null) existingSoundNames = new ArrayList<>();
        sc_id = intent.getStringExtra("sc_id");
        soundsDirectory = intent.getStringExtra("dir_path");
        int requestCode = intent.getIntExtra("request_code", -1);
        projectResourceBean = intent.getParcelableExtra("project_resource");

        if (requestCode == 270 && projectResourceBean != null) {
            isEditing = true;
        }

        setupUI();
    }

    private void setupUI() {
        binding.getRoot().setOnClickListener(v -> finish());
        binding.dialogCard.setOnClickListener(v -> {}); // prevent backdrop click inside card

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

        if (isEditing) {
            binding.dialogTitle.setText(R.string.design_manager_sound_title_edit_sound);
            binding.selectFile.setVisibility(View.GONE);
            binding.chkCollection.setVisibility(View.GONE);
            binding.edInput.setText(projectResourceBean.resName);
            binding.edInput.setEnabled(true);
            binding.fileName.setText(projectResourceBean.resFullName);

            if (existingSoundNames != null && projectResourceBean.resName != null) {
                existingSoundNames.remove(projectResourceBean.resName);
            }
            soundNameValidator = new WB(this, binding.tiInput, uq.b, existingSoundNames);

            String soundPath;
            if (projectResourceBean.isNew) {
                soundPath = projectResourceBean.resFullName;
            } else {
                soundPath = getSoundFilePath(projectResourceBean);
            }

            if (soundPath != null && new File(soundPath).exists()) {
                loadAndPlayAudio(Uri.fromFile(new File(soundPath)));
            } else {
                binding.layoutControl.setVisibility(View.GONE);
            }
        } else {
            binding.dialogTitle.setText(R.string.design_manager_sound_title_add_sound);
            binding.layoutControl.setVisibility(View.GONE);
            binding.selectFile.setVisibility(View.VISIBLE);
            binding.chkCollection.setVisibility(View.VISIBLE);

            soundNameValidator = new WB(this, binding.tiInput, uq.b, existingSoundNames);
        }
    }

    private String getSoundFilePath(ProjectResourceBean bean) {
        if (bean == null || bean.resFullName == null) return "";
        String str = bean.resFullName;
        int lastDot = str.lastIndexOf(".");
        String ext = lastDot >= 0 ? str.substring(lastDot) : "";
        if (sc_id != null && !sc_id.isEmpty()) {
            String rawDirPath = wq.b(sc_id) + File.separator + "files" + File.separator + "resource" + File.separator + "raw";
            File rawFile = new File(rawDirPath, bean.resFullName);
            if (rawFile.exists()) return rawFile.getAbsolutePath();
            File rawFileNoExt = new File(rawDirPath, bean.resName + ext);
            if (rawFileNoExt.exists()) return rawFileNoExt.getAbsolutePath();
        }
        return soundsDirectory + File.separator + bean.resName + ext;
    }

    private void pickAudioFile() {
        Intent intent = new Intent(Intent.ACTION_GET_CONTENT);
        intent.setType("audio/*");
        startActivityForResult(Intent.createChooser(intent, getString(R.string.common_word_choose)), REQUEST_CODE_SOUND_PICKER);
    }

    @Override
    public void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQUEST_CODE_SOUND_PICKER && resultCode == RESULT_OK && data != null && data.getData() != null) {
            soundUri = data.getData();
            loadAndPlayAudio(soundUri);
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

                if (!isEditing && soundUri != null) {
                    String fileName = getFilenameOfPickedFile(soundUri);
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
            if (!isEditing) {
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
            if (isEditing) {
                retriever.setDataSource(uri.getPath());
            } else {
                retriever.setDataSource(getContentResolver().openFileDescriptor(uri, "r").getFileDescriptor());
            }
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

    private String getFilenameOfPickedFile(Uri input) {
        String path = HB.a(this, input);
        if (path != null && path.contains("/")) {
            return path.substring(path.lastIndexOf("/") + 1);
        }
        return input.getLastPathSegment() != null ? input.getLastPathSegment() : "audio_file";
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

        if (isEditing) {
            projectResourceBean.resName = inputName;
            projectResourceBean.isEdited = true;
            Intent resultIntent = new Intent();
            resultIntent.putExtra("project_resource", projectResourceBean);
            setResult(Activity.RESULT_OK, resultIntent);
            finish();
            return;
        }

        if (soundUri == null) {
            bB.a(this, "Please select an audio file first", Toast.LENGTH_SHORT).show();
            return;
        }

        String ext = FileUtil.getFileExtension(getFilenameOfPickedFile(soundUri));

        SketchwareUtil.copySafDocumentToTempFile(soundUri, this, ext,
                tempFile -> {
                    String soundFilePath = tempFile.getAbsolutePath();
                    ProjectResourceBean bean = new ProjectResourceBean(ProjectResourceBean.PROJECT_RES_TYPE_FILE, inputName, soundFilePath);
                    bean.savedPos = 1;
                    bean.isNew = true;

                    if (binding.chkCollection.isChecked()) {
                        try {
                            Qp.g().a(sc_id, bean);
                            bB.a(this, getString(R.string.design_manager_message_add_complete), Toast.LENGTH_SHORT).show();
                        } catch (Exception e) {
                            bB.a(this, "Error adding to collection: " + e.getMessage(), bB.TOAST_WARNING).show();
                        }
                    }

                    Intent resultIntent = new Intent();
                    resultIntent.putExtra("project_resource", bean);
                    setResult(Activity.RESULT_OK, resultIntent);
                    finish();
                },
                e -> SketchwareUtil.toastError("Error loading sound: " + e.getMessage())
        );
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
