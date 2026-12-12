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

    public static File getSketchwareResourceDir(String type, String scId) {
        return new File(FileUtil.getExternalStorageDir(), ".sketchware/resources/" + type + "/" + scId);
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
            File appAssetsDir = new File(gitRepoDir, "app/src/main/assets");
            File appJniLibsDir = new File(gitRepoDir, "app/src/main/jniLibs");
            File appLibsDir = new File(gitRepoDir, "app/libs");

            if (!gitRepoDir.exists()) gitRepoDir.mkdirs();
            if (!metadataDir.exists()) metadataDir.mkdirs();
            if (!appJavaDir.exists()) appJavaDir.mkdirs();
            if (!appResDir.exists()) appResDir.mkdirs();

            File dataDir = getSketchwareDataDir(scId);
            File myscDir = getSketchwareMyscDir(scId);

            // 1. Export Encrypted Metadata files (project, logic, view, library, resource, file, permission)
            oB ob = new oB();
            String[] metadataFiles = {"project", "logic", "view", "library", "resource", "file", "permission"};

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

            // 2. Export Config & Settings Files (excluded_library, included_library, local_library, build_config, project_config, etc.)
            String[] configFiles = {
                    "excluded_library", "included_library", "local_library",
                    "build_config", "project_config", "custom_blocks", "stringfog", "security_guard"
            };

            for (String configName : configFiles) {
                File configFile = new File(dataDir, configName);
                if (configFile.exists() && configFile.isFile()) {
                    String content = FileUtil.readFile(configFile.getAbsolutePath());
                    if (content != null && !content.trim().isEmpty()) {
                        String formatted = content;
                        try {
                            if (content.trim().startsWith("{")) {
                                formatted = new JSONObject(content).toString(2);
                            } else if (content.trim().startsWith("[")) {
                                formatted = new JSONArray(content).toString(2);
                            }
                        } catch (Exception ignored) {
                        }
                        FileUtil.writeFile(new File(metadataDir, configName + ".json").getAbsolutePath(), formatted);
                    }
                }
            }

            // 3. Export Java / Kotlin Source Files
            File filesJavaDir = new File(dataDir, "files/java");
            if (filesJavaDir.exists() && filesJavaDir.isDirectory()) {
                FileUtil.copyDirectory(filesJavaDir, appJavaDir);
            }

            File directJavaDir = new File(dataDir, "direct_java");
            if (directJavaDir.exists() && directJavaDir.isDirectory()) {
                FileUtil.copyDirectory(directJavaDir, appJavaDir);
            }

            // 4. Export Android Resource Files (layouts, values, drawables)
            File filesResDir = new File(dataDir, "files/resource");
            if (filesResDir.exists() && filesResDir.isDirectory()) {
                FileUtil.copyDirectory(filesResDir, appResDir);
            }

            // 5. Export Assets
            File filesAssetsDir = new File(dataDir, "files/assets");
            if (filesAssetsDir.exists() && filesAssetsDir.isDirectory()) {
                FileUtil.copyDirectory(filesAssetsDir, appAssetsDir);
            }

            // 6. Export Native Libraries (.so)
            File filesNativeLibsDir = new File(dataDir, "files/native_libs");
            if (filesNativeLibsDir.exists() && filesNativeLibsDir.isDirectory()) {
                FileUtil.copyDirectory(filesNativeLibsDir, appJniLibsDir);
            }

            // 7. Export Classpath Libraries (.jar / .aar)
            File filesClasspathDir = new File(dataDir, "files/classpath");
            if (filesClasspathDir.exists() && filesClasspathDir.isDirectory()) {
                FileUtil.copyDirectory(filesClasspathDir, appLibsDir);
            }

            // 8. Export Injection Files (Manifest / Activity injections)
            File injectionDir = new File(dataDir, "Injection");
            if (!injectionDir.exists()) {
                injectionDir = new File(dataDir, "injection");
            }
            if (injectionDir.exists() && injectionDir.isDirectory()) {
                File gitInjectionDir = new File(gitRepoDir, "injection");
                FileUtil.copyDirectory(injectionDir, gitInjectionDir);
            }

            // 9. Export Media Resources (images, fonts, sounds)
            String[] resourceTypes = {"images", "fonts", "sounds"};
            for (String rType : resourceTypes) {
                File srcResourceDir = getSketchwareResourceDir(rType, scId);
                if (srcResourceDir.exists() && srcResourceDir.isDirectory()) {
                    File targetResourceDir = new File(gitRepoDir, "app/src/main/resources/" + rType);
                    FileUtil.copyDirectory(srcResourceDir, targetResourceDir);
                }
            }

            // 10. Export ProGuard rules & configs
            File proguardFile = new File(dataDir, "proguard-rules.pro");
            if (proguardFile.exists()) {
                FileUtil.copyFile(proguardFile.getAbsolutePath(), new File(gitRepoDir, "app/proguard-rules.pro").getAbsolutePath());
            }
            File proguardConfig = new File(dataDir, "proguard");
            if (proguardConfig.exists() && proguardConfig.isFile()) {
                FileUtil.copyFile(proguardConfig.getAbsolutePath(), new File(metadataDir, "proguard.config").getAbsolutePath());
            }
            File proguardFmConfig = new File(dataDir, "proguard_fm");
            if (proguardFmConfig.exists() && proguardFmConfig.isFile()) {
                FileUtil.copyFile(proguardFmConfig.getAbsolutePath(), new File(metadataDir, "proguard_fm.config").getAbsolutePath());
            }

            // 11. Generate root build.gradle and settings.gradle if missing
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
            File appAssetsDir = new File(gitRepoDir, "app/src/main/assets");
            File appJniLibsDir = new File(gitRepoDir, "app/src/main/jniLibs");
            File appLibsDir = new File(gitRepoDir, "app/libs");
            File gitInjectionDir = new File(gitRepoDir, "injection");

            if (!gitRepoDir.exists() || !metadataDir.exists()) return false;

            File dataDir = getSketchwareDataDir(scId);
            if (!dataDir.exists()) dataDir.mkdirs();

            // 1. Import Metadata JSON files back by encrypting plain-text JSON into binary AES ciphertext
            String[] metadataFiles = {"project", "logic", "view", "library", "resource", "file", "permission"};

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

            // 2. Import Config & Settings Files back
            String[] configFiles = {
                    "excluded_library", "included_library", "local_library",
                    "build_config", "project_config", "custom_blocks", "stringfog", "security_guard"
            };

            for (String configName : configFiles) {
                File jsonFile = new File(metadataDir, configName + ".json");
                File targetFile = new File(dataDir, configName);
                if (jsonFile.exists()) {
                    String content = FileUtil.readFile(jsonFile.getAbsolutePath());
                    if (content != null && !content.isEmpty()) {
                        FileUtil.writeFile(targetFile.getAbsolutePath(), content);
                    }
                }
            }

            // 3. Import Java files back into files/java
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

            // 4. Import Resources back
            if (appResDir.exists() && appResDir.isDirectory()) {
                File filesResDir = new File(dataDir, "files/resource");
                if (filesResDir.exists()) FileUtil.deleteFile(filesResDir.getAbsolutePath());
                filesResDir.mkdirs();
                FileUtil.copyDirectory(appResDir, filesResDir);
            }

            // 5. Import Assets back
            if (appAssetsDir.exists() && appAssetsDir.isDirectory()) {
                File filesAssetsDir = new File(dataDir, "files/assets");
                if (filesAssetsDir.exists()) FileUtil.deleteFile(filesAssetsDir.getAbsolutePath());
                filesAssetsDir.mkdirs();
                FileUtil.copyDirectory(appAssetsDir, filesAssetsDir);
            }

            // 6. Import Native Libraries back
            if (appJniLibsDir.exists() && appJniLibsDir.isDirectory()) {
                File filesNativeLibsDir = new File(dataDir, "files/native_libs");
                if (filesNativeLibsDir.exists()) FileUtil.deleteFile(filesNativeLibsDir.getAbsolutePath());
                filesNativeLibsDir.mkdirs();
                FileUtil.copyDirectory(appJniLibsDir, filesNativeLibsDir);
            }

            // 7. Import Classpath Libraries back
            if (appLibsDir.exists() && appLibsDir.isDirectory()) {
                File filesClasspathDir = new File(dataDir, "files/classpath");
                if (filesClasspathDir.exists()) FileUtil.deleteFile(filesClasspathDir.getAbsolutePath());
                filesClasspathDir.mkdirs();
                FileUtil.copyDirectory(appLibsDir, filesClasspathDir);
            }

            // 8. Import Injection Files back
            if (gitInjectionDir.exists() && gitInjectionDir.isDirectory()) {
                File targetInjection = new File(dataDir, "Injection");
                if (targetInjection.exists()) FileUtil.deleteFile(targetInjection.getAbsolutePath());
                targetInjection.mkdirs();
                FileUtil.copyDirectory(gitInjectionDir, targetInjection);
            }

            // 9. Import Media Resources back (images, fonts, sounds)
            String[] resourceTypes = {"images", "fonts", "sounds"};
            for (String rType : resourceTypes) {
                File gitResourceDir = new File(gitRepoDir, "app/src/main/resources/" + rType);
                if (gitResourceDir.exists() && gitResourceDir.isDirectory()) {
                    File targetResourceDir = getSketchwareResourceDir(rType, scId);
                    if (targetResourceDir.exists()) FileUtil.deleteFile(targetResourceDir.getAbsolutePath());
                    targetResourceDir.mkdirs();
                    FileUtil.copyDirectory(gitResourceDir, targetResourceDir);
                }
            }

            // 10. Import ProGuard rules & configs back
            File gitProguard = new File(gitRepoDir, "app/proguard-rules.pro");
            if (gitProguard.exists()) {
                FileUtil.copyFile(gitProguard.getAbsolutePath(), new File(dataDir, "proguard-rules.pro").getAbsolutePath());
            }
            File gitProguardConfig = new File(metadataDir, "proguard.config");
            if (gitProguardConfig.exists()) {
                FileUtil.copyFile(gitProguardConfig.getAbsolutePath(), new File(dataDir, "proguard").getAbsolutePath());
            }
            File gitProguardFmConfig = new File(metadataDir, "proguard_fm.config");
            if (gitProguardFmConfig.exists()) {
                FileUtil.copyFile(gitProguardFmConfig.getAbsolutePath(), new File(dataDir, "proguard_fm").getAbsolutePath());
            }

            // 11. Reset internal Sketchware in-memory cache and refresh active canvas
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
