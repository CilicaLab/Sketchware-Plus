package sketchware.plus.ai;

import com.google.gson.Gson;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import a.a.a.yq;
import sketchware.plus.SketchApplication;
import sketchware.plus.utility.FilePathUtil;
import sketchware.plus.utility.FileResConfig;
import sketchware.plus.utility.FileUtil;

/**
 * Helper for managing Java and Kotlin files/folders in .sketchware/data/<sc_id>/files/java/.
 */
public final class JavaManagerAide {

    private static final String CLASS_TEMPLATE = """
            package %s;

            public class %s {

            }
            """;

    private static final String ACTIVITY_TEMPLATE = """
            package %s;

            import android.app.Activity;
            import android.os.Bundle;

            public class %s extends Activity {

                @Override
                protected void onCreate(Bundle savedInstanceState) {
                    super.onCreate(savedInstanceState);
                }
            }
            """;

    private static final String KT_CLASS_TEMPLATE = """
            package %s

            class %s {

            }
            """;

    private static final String KT_ACTIVITY_TEMPLATE = """
            package %s

            import android.app.Activity
            import android.os.Bundle

            class %s : Activity() {

                override fun onCreate(savedInstanceState: Bundle?) {
                    super.onCreate(savedInstanceState)
                }
            }
            """;

    private JavaManagerAide() {
    }

    public static File getJavaRootDir(String scId) {
        String rootPath = new FilePathUtil().getPathJava(scId);
        File rootDir = new File(rootPath);
        if (!rootDir.exists()) {
            boolean ignored = rootDir.mkdirs();
        }
        return rootDir;
    }

    public static File resolveJavaFile(String scId, String relativePath) throws SecurityException {
        File rootDir = getJavaRootDir(scId);
        String cleanRelPath = relativePath == null ? "" : relativePath.trim();
        while (cleanRelPath.startsWith("/") || cleanRelPath.startsWith("\\")) {
            cleanRelPath = cleanRelPath.substring(1);
        }
        File targetFile = cleanRelPath.isEmpty() ? rootDir : new File(rootDir, cleanRelPath);

        try {
            String canonicalRoot = rootDir.getCanonicalPath();
            String canonicalTarget = targetFile.getCanonicalPath();
            if (!canonicalTarget.equals(canonicalRoot) && !canonicalTarget.startsWith(canonicalRoot + File.separator)) {
                throw new SecurityException("Access denied: path is outside java directory (" + relativePath + ")");
            }
        } catch (SecurityException se) {
            throw se;
        } catch (Exception e) {
            throw new SecurityException("Invalid java file path: " + relativePath);
        }
        return targetFile;
    }

    public static String getRelativePath(File rootDir, File targetFile) {
        String rootPath = rootDir.getAbsolutePath();
        String targetPath = targetFile.getAbsolutePath();
        if (targetPath.startsWith(rootPath)) {
            String rel = targetPath.substring(rootPath.length());
            if (rel.startsWith(File.separator) || rel.startsWith("/")) {
                rel = rel.substring(1);
            }
            return rel.replace('\\', '/');
        }
        return targetFile.getName();
    }

    public static String calculatePackageName(String scId, String relativeFolder) {
        String basePkg = "com.my.app";
        try {
            yq codeGen = new yq(SketchApplication.getContext(), scId);
            if (codeGen.packageName != null && !codeGen.packageName.trim().isEmpty()) {
                basePkg = codeGen.packageName.trim();
            }
        } catch (Exception ignored) {
        }

        if (relativeFolder == null || relativeFolder.trim().isEmpty()) {
            return basePkg;
        }

        String clean = relativeFolder.trim().replace('\\', '/');
        while (clean.startsWith("/")) clean = clean.substring(1);
        while (clean.endsWith("/")) clean = clean.substring(0, clean.length() - 1);

        if (clean.isEmpty()) return basePkg;
        String subPkg = clean.replace('/', '.');
        return basePkg + "." + subPkg;
    }

    public static String listJavaFiles(String scId, String relativeFolder, boolean recursive) {
        try {
            File rootDir = getJavaRootDir(scId);
            File targetFolder = resolveJavaFile(scId, relativeFolder);

            if (!targetFolder.exists()) {
                return "Error: Java directory does not exist: " + relativeFolder;
            }
            if (!targetFolder.isDirectory()) {
                return "Error: Target is not a directory: " + relativeFolder;
            }

            JSONArray list = new JSONArray();
            scanDirectory(rootDir, targetFolder, list, recursive);

            JSONObject result = new JSONObject();
            result.put("sc_id", scId);
            result.put("base_folder", getRelativePath(rootDir, targetFolder));
            result.put("count", list.length());
            result.put("java_files", list);
            return result.toString(2);
        } catch (Exception e) {
            return "Error listing Java files: " + e.getMessage();
        }
    }

    private static void scanDirectory(File rootDir, File folder, JSONArray resultList, boolean recursive) throws Exception {
        File[] files = folder.listFiles();
        if (files == null) return;

        ArrayList<File> fileList = new ArrayList<>();
        Collections.addAll(fileList, files);
        Collections.sort(fileList, (f1, f2) -> {
            if (f1.isDirectory() && !f2.isDirectory()) return -1;
            if (!f1.isDirectory() && f2.isDirectory()) return 1;
            return f1.getName().compareToIgnoreCase(f2.getName());
        });

        for (File f : fileList) {
            JSONObject item = new JSONObject();
            item.put("name", f.getName());
            item.put("path", getRelativePath(rootDir, f));
            item.put("type", getFileType(f));
            if (!f.isDirectory()) {
                item.put("size", f.length());
            }
            resultList.put(item);

            if (f.isDirectory() && recursive) {
                scanDirectory(rootDir, f, resultList, true);
            }
        }
    }

    private static String getFileType(File f) {
        if (f.isDirectory()) return "folder";
        String name = f.getName().toLowerCase();
        if (name.endsWith(".java")) {
            return name.contains("activity") ? "java_activity" : "java_class";
        } else if (name.endsWith(".kt")) {
            return name.contains("activity") ? "kt_activity" : "kt_class";
        }
        return "file";
    }

    public static String createJavaFolder(String scId, String relativePath) {
        try {
            if (relativePath == null || relativePath.trim().isEmpty()) {
                return "Error: Folder path cannot be empty.";
            }
            File target = resolveJavaFile(scId, relativePath);
            if (target.exists()) {
                if (target.isDirectory()) {
                    return "Folder already exists: " + relativePath;
                }
                return "Error: A file already exists at path: " + relativePath;
            }
            boolean created = target.mkdirs();
            if (created || target.exists()) {
                return "Successfully created Java folder: " + relativePath;
            } else {
                return "Error creating Java folder: " + relativePath;
            }
        } catch (Exception e) {
            return "Error creating Java folder: " + e.getMessage();
        }
    }

    public static String createJavaFile(String scId, String relativeFolder, String name, String fileType, String customContent) {
        try {
            if (name == null || name.trim().isEmpty()) {
                return "Error: File name cannot be empty.";
            }

            String cleanName = name.trim();
            String kind = fileType == null ? "class" : fileType.trim().toLowerCase();

            String extension = ".java";
            if ("kt_class".equals(kind) || "kt_activity".equals(kind) || cleanName.endsWith(".kt")) {
                extension = ".kt";
            }

            String fileNameWithExt = cleanName;
            if (!fileNameWithExt.endsWith(".java") && !fileNameWithExt.endsWith(".kt")) {
                fileNameWithExt = cleanName + extension;
            }
            String classNameOnly = FileUtil.getFileNameNoExtension(fileNameWithExt);

            String relPath = (relativeFolder == null || relativeFolder.trim().isEmpty())
                    ? fileNameWithExt
                    : relativeFolder.trim() + "/" + fileNameWithExt;

            File target = resolveJavaFile(scId, relPath);
            if (target.exists()) {
                return "Error: Java file already exists: " + relPath;
            }

            File parent = target.getParentFile();
            if (parent != null && !parent.exists()) {
                boolean ignored = parent.mkdirs();
            }

            String pkgName = calculatePackageName(scId, relativeFolder);

            String content;
            if (customContent != null && !customContent.trim().isEmpty()) {
                content = customContent;
                if (!content.contains("package ")) {
                    content = "package " + pkgName + (fileNameWithExt.endsWith(".java") ? ";" : "") + "\n\n" + content;
                }
            } else {
                content = switch (kind) {
                    case "java_activity", "activity" -> String.format(ACTIVITY_TEMPLATE, pkgName, classNameOnly);
                    case "kt_class" -> String.format(KT_CLASS_TEMPLATE, pkgName, classNameOnly);
                    case "kt_activity" -> String.format(KT_ACTIVITY_TEMPLATE, pkgName, classNameOnly);
                    default -> String.format(CLASS_TEMPLATE, pkgName, classNameOnly);
                };
            }

            FileUtil.writeFile(target.getAbsolutePath(), content);

            // If created as activity, register in Java manifest tracking
            if ("java_activity".equals(kind) || "activity".equals(kind) || "kt_activity".equals(kind)) {
                registerActivityInManifestList(scId, classNameOnly);
            }

            return "Successfully created Java/Kotlin file: " + relPath;
        } catch (Exception e) {
            return "Error creating Java/Kotlin file: " + e.getMessage();
        }
    }

    public static String writeJavaFile(String scId, String relativePath, String content) {
        try {
            if (relativePath == null || relativePath.trim().isEmpty()) {
                return "Error: File path cannot be empty.";
            }
            File target = resolveJavaFile(scId, relativePath);
            if (target.isDirectory()) {
                return "Error: Target path is a directory: " + relativePath;
            }

            File parent = target.getParentFile();
            if (parent != null && !parent.exists()) {
                boolean ignored = parent.mkdirs();
            }

            FileUtil.writeFile(target.getAbsolutePath(), content == null ? "" : content);
            return "Successfully saved Java/Kotlin file: " + relativePath;
        } catch (Exception e) {
            return "Error writing Java/Kotlin file: " + e.getMessage();
        }
    }

    public static String readJavaFile(String scId, String relativePath) {
        try {
            if (relativePath == null || relativePath.trim().isEmpty()) {
                return "Error: File path cannot be empty.";
            }
            File target = resolveJavaFile(scId, relativePath);
            if (!target.exists()) {
                return "Error: Java file does not exist: " + relativePath;
            }
            if (target.isDirectory()) {
                return "Error: Target path is a directory: " + relativePath;
            }

            String content = FileUtil.readFile(target.getAbsolutePath());
            JSONObject res = new JSONObject();
            res.put("path", relativePath);
            res.put("size", target.length());
            res.put("content", content);
            return res.toString(2);
        } catch (Exception e) {
            return "Error reading Java file: " + e.getMessage();
        }
    }

    public static String modifyJavaFile(String scId, String relativePath, String find, String replacement) {
        try {
            if (relativePath == null || relativePath.trim().isEmpty()) {
                return "Error: File path cannot be empty.";
            }
            if (find == null || find.isEmpty()) {
                return "Error: 'find' snippet cannot be empty.";
            }
            File target = resolveJavaFile(scId, relativePath);
            if (!target.exists() || target.isDirectory()) {
                return "Error: Java file does not exist or is a directory: " + relativePath;
            }

            String currentContent = FileUtil.readFile(target.getAbsolutePath());
            if (!currentContent.contains(find)) {
                return "Error: Could not find exact snippet in " + relativePath + ":\n" + find;
            }

            String newContent = currentContent.replace(find, replacement == null ? "" : replacement);
            FileUtil.writeFile(target.getAbsolutePath(), newContent);
            return "Successfully modified Java/Kotlin file: " + relativePath;
        } catch (Exception e) {
            return "Error modifying Java file: " + e.getMessage();
        }
    }

    public static String renameJavaFile(String scId, String relativePath, String newName, boolean renameOccurrences) {
        try {
            if (relativePath == null || relativePath.trim().isEmpty()) {
                return "Error: Source relative path cannot be empty.";
            }
            if (newName == null || newName.trim().isEmpty()) {
                return "Error: New name cannot be empty.";
            }
            File target = resolveJavaFile(scId, relativePath);
            if (!target.exists()) {
                return "Error: Java target does not exist: " + relativePath;
            }

            File parent = target.getParentFile();
            File newTarget = new File(parent, newName.trim());

            File rootDir = getJavaRootDir(scId);
            String canonicalRoot = rootDir.getCanonicalPath();
            String canonicalNewTarget = newTarget.getCanonicalPath();
            if (!canonicalNewTarget.equals(canonicalRoot) && !canonicalNewTarget.startsWith(canonicalRoot + File.separator)) {
                return "Error: New target path is outside java directory.";
            }

            if (newTarget.exists()) {
                return "Error: Target path already exists: " + newTarget.getName();
            }

            String oldClassName = FileUtil.getFileNameNoExtension(target.getName());
            String newClassName = FileUtil.getFileNameNoExtension(newName.trim());

            if (!target.isDirectory() && renameOccurrences && !oldClassName.isEmpty() && !newClassName.isEmpty()) {
                String fileContent = FileUtil.readFile(target.getAbsolutePath());
                fileContent = fileContent.replaceAll(oldClassName, newClassName);
                FileUtil.writeFile(target.getAbsolutePath(), fileContent);
            }

            // Sync custom activity tracking
            unregisterActivityFromManifestList(scId, oldClassName);

            boolean renamed = target.renameTo(newTarget);
            if (renamed) {
                return "Successfully renamed " + relativePath + " to " + getRelativePath(rootDir, newTarget);
            } else {
                return "Error: Failed to rename " + relativePath;
            }
        } catch (Exception e) {
            return "Error renaming Java file: " + e.getMessage();
        }
    }

    public static String deleteJavaFile(String scId, String relativePath) {
        try {
            if (relativePath == null || relativePath.trim().isEmpty()) {
                return "Error: Relative path cannot be empty for delete.";
            }
            File target = resolveJavaFile(scId, relativePath);
            File rootDir = getJavaRootDir(scId);
            if (target.getCanonicalPath().equals(rootDir.getCanonicalPath())) {
                return "Error: Cannot delete root java directory.";
            }
            if (!target.exists()) {
                return "Error: Target java path does not exist: " + relativePath;
            }

            String className = FileUtil.getFileNameNoExtension(target.getName());
            unregisterActivityFromManifestList(scId, className);

            deleteRecursively(target);
            return "Successfully deleted Java target: " + relativePath;
        } catch (Exception e) {
            return "Error deleting Java target: " + e.getMessage();
        }
    }

    private static void registerActivityInManifestList(String scId, String className) {
        try {
            FileResConfig frc = new FileResConfig(scId);
            FilePathUtil fpu = new FilePathUtil();
            ArrayList<String> manifestList = frc.getJavaManifestList();
            if (!manifestList.contains(className)) {
                manifestList.add(className);
                FileUtil.writeFile(fpu.getManifestJava(scId), new Gson().toJson(manifestList));
            }
        } catch (Exception ignored) {
        }
    }

    private static void unregisterActivityFromManifestList(String scId, String className) {
        try {
            FileResConfig frc = new FileResConfig(scId);
            FilePathUtil fpu = new FilePathUtil();
            ArrayList<String> manifestList = frc.getJavaManifestList();
            if (manifestList.contains(className)) {
                manifestList.remove(className);
                FileUtil.writeFile(fpu.getManifestJava(scId), new Gson().toJson(manifestList));
            }
        } catch (Exception ignored) {
        }
    }

    private static void deleteRecursively(File file) {
        if (file.isDirectory()) {
            File[] children = file.listFiles();
            if (children != null) {
                for (File child : children) {
                    deleteRecursively(child);
                }
            }
        }
        boolean ignored = file.delete();
    }
}
