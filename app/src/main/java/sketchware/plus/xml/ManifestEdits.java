package sketchware.plus.xml;

import com.google.gson.Gson;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.Objects;

import a.a.a.wq;

/** The baseline and edit are committed together so a failed save cannot split the pair. */
public final class ManifestEdits {
    private static final Gson JSON = new Gson();
    public final String baseline;
    public final String edited;

    private ManifestEdits(String baseline, String edited) {
        this.baseline = baseline;
        this.edited = edited;
    }

    private static Path path(String project) {
        return Paths.get(wq.b(project), "Injection", "androidmanifest", "direct-edits.json");
    }

    public static String read(String project) throws IOException {
        try {
            return new String(Files.readAllBytes(path(project)), StandardCharsets.UTF_8);
        } catch (NoSuchFileException missing) {
            return null;
        }
    }

    public static ManifestEdits decode(String snapshot) throws IOException {
        ManifestEdits edits = JSON.fromJson(snapshot, ManifestEdits.class);
        if (edits == null || edits.baseline == null || edits.edited == null) {
            throw new IOException("Incomplete manifest edits file.");
        }
        return edits;
    }

    public static String apply(String snapshot, String generated) throws Exception {
        if (snapshot == null) return generated;
        ManifestEdits edits = decode(snapshot);
        return ManifestMerge.merge(edits.baseline, edits.edited, generated);
    }

    public static String forBuild(String project, String generated) {
        try {
            return apply(read(project), generated);
        } catch (Exception e) {
            throw new IllegalStateException("Cannot apply direct manifest edits. " + e.getMessage(), e);
        }
    }

    public static synchronized String save(String project, String expected, String baseline, String edited) throws Exception {
        ManifestMerge.validate(baseline);
        ManifestMerge.validate(edited);
        if (!Objects.equals(expected, read(project))) {
            throw new IOException("Saved edits changed in another editor. Reopen the manifest before saving.");
        }
        Path target = path(project);
        if (baseline.equals(edited)) {
            Files.deleteIfExists(target);
            return null;
        }
        String json = JSON.toJson(new ManifestEdits(baseline, edited));
        Files.createDirectories(target.getParent());
        Path temp = Files.createTempFile(target.getParent(), "manifest-", ".tmp");
        try {
            Files.write(temp, json.getBytes(StandardCharsets.UTF_8));
            Files.move(temp, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(temp);
        }
        return json;
    }

    public static synchronized void reset(String project) throws IOException {
        Files.deleteIfExists(path(project));
    }
}
