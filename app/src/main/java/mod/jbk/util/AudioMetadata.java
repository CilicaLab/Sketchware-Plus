package mod.jbk.util;

import android.app.Activity;
import android.media.AudioAttributes;
import android.media.MediaMetadataRetriever;
import android.widget.ImageView;

import com.bumptech.glide.Glide;

import java.io.IOException;
import java.nio.file.Path;

import sketchware.plus.R;
import sketchware.plus.utility.SketchwareUtil;

public class AudioMetadata {
    public static final AudioAttributes MEDIA_PLAYER_AUDIO_ATTRIBUTES = new AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
            .build();

    private final Path source;
    private final int durationInMs;
    private final byte[] embeddedPicture;

    public AudioMetadata(Path source, int durationInMs, byte[] embeddedPicture) {
        this.source = source;
        this.durationInMs = durationInMs;
        this.embeddedPicture = embeddedPicture;
    }

    public static AudioMetadata fromPath(Path audio) {
        if (audio == null) {
            return new AudioMetadata(audio, -1, null);
        }

        int durationInMs = -1;
        byte[] embeddedPicture = null;
        java.io.File file = audio.toFile();
        String absolutePath = file.getAbsolutePath();

        if (file.exists()) {
            MediaMetadataRetriever mediaMetadataRetriever = new MediaMetadataRetriever();
            try {
                mediaMetadataRetriever.setDataSource(absolutePath);
                String durStr = mediaMetadataRetriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION);
                if (durStr != null && !durStr.trim().isEmpty()) {
                    durationInMs = (int) Long.parseLong(durStr);
                }
                embeddedPicture = mediaMetadataRetriever.getEmbeddedPicture();
            } catch (Exception ignored) {
            } finally {
                try {
                    mediaMetadataRetriever.release();
                } catch (Exception ignored) {
                }
            }

            if (durationInMs <= 0) {
                try {
                    android.media.MediaPlayer mp = new android.media.MediaPlayer();
                    mp.setDataSource(absolutePath);
                    mp.prepare();
                    durationInMs = mp.getDuration();
                    mp.release();
                } catch (Exception ignored) {
                }
            }
        }

        return new AudioMetadata(audio, durationInMs, embeddedPicture);
    }

    public int getDurationInMs() {
        return durationInMs;
    }

    public boolean hasEmbeddedPicture() {
        return embeddedPicture != null;
    }

    public byte[] getEmbeddedPicture() {
        return embeddedPicture;
    }

    public Path getSource() {
        return source;
    }

    public void setEmbeddedPictureAsAlbumCover(Activity activity, ImageView imageView) {
        if (hasEmbeddedPicture()) {
            Glide.with(activity)
                    .load(getEmbeddedPicture())
                    .into(imageView);
        } else {
            imageView.setImageResource(R.drawable.ic_mtrl_sound_preview);
        }
    }
}
