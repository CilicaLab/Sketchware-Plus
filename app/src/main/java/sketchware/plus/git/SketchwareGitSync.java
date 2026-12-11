package sketchware.plus.git;

import android.content.Context;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.nio.charset.StandardCharsets;

import a.a.a.jC;
import a.a.a.oB;
import sketchware.plus.utility.FileUtil;

/**
 * Handles serializing Sketchware Plus binary/JSON project files into a clean
 * Git working directory structure, and deserializing them back after pull/checkout.
 */
public class SketchwareGitSync {

    private static final String TAG = "SketchwareGitSync";

    public static File getGitRepoDir(String scId) {
        return new File(FileUtil.getExternalStorageDir(), ".sketchware/git/" + scId);
    }

    public static File getSketchwareDataDir(String scId) {
        return new File(FileUtil.getExternalStorageDir(), ".sketchware/data/" + scId);
    }

    public static File getSketchwareMyscDir(String scId) {
        return new File(FileUtil.getExternalStorageDir(), ".sketchware/mysc/list/" + scId);
    }

    /**
     * Exports internal Sketchware project files into the local Git working repository directory
     * (`/.sketchware/git/<sc_id>/`).
     */
    public static boolean syncProjectToGitWorkingDir(Context context, String scId) {
        if (scId == null || scId.trim().isEmpty()) return false;

        try {
            File gitRepoDir = getGitRepoDir(scId);
            File metadataDir = new File(gitRepoDir, "metadata");
            File appJavaDir = new File(gitRepoDir, "app/src/main/java");
            File appResDir = new File(gitRepoDir, "app/src/main/res");

            if (!gitRepoDir.exists()) gitRepoDir.mkdirs();
            if (!metadataDir.exists()) metadataDir.mkdirs();
            if (!appJavaDir.exists()) appJavaDir.mkdirs();
            if (!appResDir.exists()) appResDir.mkdirs();

            File dataDir = getSketchwareDataDir(scId);
            File myscDir = getSketchwareMyscDir(scId);

            // 1. Export Metadata files (project, logic, view, library, resource)
            oB ob = new oB();
            String[] metadataFiles = {"project", "logic", "view", "library", "resource", "file"};

            for (String metaName : metadataFiles) {
                File sourceFile = new File(dataDir, metaName);
                if (!sourceFile.exists()) {
                    sourceFile = new File(myscDir, metaName);
                }
                if (sourceFile.exists()) {
                    String formattedJson = "";
                    try {
                        byte[] decrypted = ob.h(sourceFile.getAbsolutePath());
                        if (decrypted != null) {
                            String raw = ob.a(decrypted);
                            if (raw != null && !raw.trim().isEmpty()) {
                                if (raw.trim().startsWith("{")) {
                                    formattedJson = new JSONObject(raw).toString(2);
                                } else if (raw.trim().startsWith("[")) {
                                    formattedJson = new JSONArray(raw).toString(2);
                                } else {
                                    formattedJson = raw;
                                }
                            }
                        }
                    } catch (Exception e) {
                        // Fallback to plain text read
                        formattedJson = FileUtil.readFile(sourceFile.getAbsolutePath());
                    }

                    if (formattedJson != null && !formattedJson.isEmpty()) {
                        FileUtil.writeFile(new File(metadataDir, metaName + ".json").getAbsolutePath(), formattedJson);
                    }
                }
            }

            // 2. Export Java / Kotlin Source Files
            File filesJavaDir = new File(dataDir, "files/java");
            if (filesJavaDir.exists() && filesJavaDir.isDirectory()) {
                FileUtil.copyDirectory(filesJavaDir, appJavaDir);
            }

            File directJavaDir = new File(dataDir, "direct_java");
            if (directJavaDir.exists() && directJavaDir.isDirectory()) {
                FileUtil.copyDirectory(directJavaDir, appJavaDir);
            }

            // 3. Export Android Resource Files (layouts, values, drawables)
            File filesResDir = new File(dataDir, "files/resource");
            if (filesResDir.exists() && filesResDir.isDirectory()) {
                FileUtil.copyDirectory(filesResDir, appResDir);
            }

            // 4. Export ProGuard / Injection Configs
            File proguardFile = new File(dataDir, "proguard-rules.pro");
            if (proguardFile.exists()) {
                FileUtil.copyFile(proguardFile.getAbsolutePath(), new File(gitRepoDir, "app/proguard-rules.pro").getAbsolutePath());
            }

            // 5. Generate root build.gradle and settings.gradle if missing
            File settingsGradle = new File(gitRepoDir, "settings.gradle");
            if (!settingsGradle.exists()) {
                FileUtil.writeFile(settingsGradle.getAbsolutePath(), "include ':app'\nrootProject.name = 'SketchwareProject'\n");
            }

            File rootBuildGradle = new File(gitRepoDir, "build.gradle");
            if (!rootBuildGradle.exists()) {
                FileUtil.writeFile(rootBuildGradle.getAbsolutePath(),
                        "// Generated by Sketchware Plus Git Sync\n" +
                        "buildscript {\n" +
                        "    repositories {\n" +
                        "        google()\n" +
                        "        mavenCentral()\n" +
                        "    }\n" +
                        "}\n"
                );
            }

            Log.d(TAG, "Successfully synced project " + scId + " to Git directory: " + gitRepoDir.getAbsolutePath());
            return true;
        } catch (Exception e) {
            Log.e(TAG, "Failed to sync project to Git dir: " + e.getMessage(), e);
            return false;
        }
    }

    /**
     * Encrypts a plain-text JSON string into Sketchware's native AES-encrypted binary metadata format.
     */
    public static byte[] encryptMetadata(String jsonContent) {
        if (jsonContent == null || jsonContent.trim().isEmpty()) return null;
        try {
            javax.crypto.Cipher cipher = javax.crypto.Cipher.getInstance("AES/CBC/PKCS5Padding");
            byte[] key = "sketchwaresecure".getBytes(StandardCharsets.UTF_8);
            cipher.init(javax.crypto.Cipher.ENCRYPT_MODE, new javax.crypto.spec.SecretKeySpec(key, "AES"), new javax.crypto.spec.IvParameterSpec(key));
            return cipher.doFinal(jsonContent.trim().getBytes(StandardCharsets.UTF_8));
        } catch (Exception e) {
            Log.e(TAG, "Failed to encrypt metadata: " + e.getMessage(), e);
            return null;
        }
    }

    /**
     * Imports files from Git working directory back into Sketchware Plus project data structure.
     */
    public static boolean syncGitWorkingDirToProject(Context context, String scId) {
        if (scId == null || scId.trim().isEmpty()) return false;

        try {
            File gitRepoDir = getGitRepoDir(scId);
            File metadataDir = new File(gitRepoDir, "metadata");
            File appJavaDir = new File(gitRepoDir, "app/src/main/java");
            File appResDir = new File(gitRepoDir, "app/src/main/res");

            if (!gitRepoDir.exists() || !metadataDir.exists()) return false;

            File dataDir = getSketchwareDataDir(scId);
            if (!dataDir.exists()) dataDir.mkdirs();

            // 1. Import Metadata JSON files back by encrypting plain-text JSON into binary AES ciphertext
            String[] metadataFiles = {"project", "logic", "view", "library", "resource", "file"};

            for (String metaName : metadataFiles) {
                File jsonFile = new File(metadataDir, metaName + ".json");
                File targetFile = new File(dataDir, metaName);
                if (jsonFile.exists()) {
                    String jsonContent = FileUtil.readFile(jsonFile.getAbsolutePath());
                    if (jsonContent != null && !jsonContent.isEmpty()) {
                        byte[] encrypted = encryptMetadata(jsonContent);
                        if (encrypted != null) {
                            FileUtil.writeBytes(targetFile, encrypted);
                        }
                    }
                } else if (targetFile.exists()) {
                    targetFile.delete();
                }
            }

            // 2. Import Java files back into files/java
            if (appJavaDir.exists() && appJavaDir.isDirectory()) {
                File filesJavaDir = new File(dataDir, "files/java");
                if (filesJavaDir.exists()) FileUtil.deleteFile(filesJavaDir.getAbsolutePath());
                filesJavaDir.mkdirs();
                FileUtil.copyDirectory(appJavaDir, filesJavaDir);
            }
            File directJavaDir = new File(dataDir, "direct_java");
            if (directJavaDir.exists()) {
                FileUtil.deleteFile(directJavaDir.getAbsolutePath());
            }

            // 3. Import Resources back
            if (appResDir.exists() && appResDir.isDirectory()) {
                File filesResDir = new File(dataDir, "files/resource");
                if (filesResDir.exists()) FileUtil.deleteFile(filesResDir.getAbsolutePath());
                filesResDir.mkdirs();
                FileUtil.copyDirectory(appResDir, filesResDir);
            }

            // 4. Import ProGuard rules back
            File gitProguard = new File(gitRepoDir, "app/proguard-rules.pro");
            if (gitProguard.exists()) {
                FileUtil.copyFile(gitProguard.getAbsolutePath(), new File(dataDir, "proguard-rules.pro").getAbsolutePath());
            }

            // 5. Reset internal Sketchware in-memory cache and refresh active canvas
            jC.a();
            com.besome.sketch.design.DesignActivity.refreshCurrentCanvas(scId);

            Log.d(TAG, "Successfully restored project " + scId + " from Git directory.");
            return true;
        } catch (Exception e) {
            Log.e(TAG, "Failed to restore project from Git dir: " + e.getMessage(), e);
            return false;
        }
    }
}
