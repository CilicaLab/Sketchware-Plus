package sketchware.plus.ai;

import android.util.Base64;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;

import sketchware.plus.utility.FilePathUtil;
import sketchware.plus.utility.FileUtil;

/**
 * Backend helper for managing project resources in .sketchware/data/<sc_id>/files/resource.
 */
public final class ResourceManagerAide {

    private ResourceManagerAide() {
    }

    public static File getResourceRootDir(String scId) {
        String rootPath = new FilePathUtil().getPathResource(scId);
        File rootDir = new File(rootPath);
        if (!rootDir.exists()) {
            boolean ignored = rootDir.mkdirs();
        }
        ensureDefaultValuesFiles(scId);
        return rootDir;
    }

    public static void ensureDefaultValuesFiles(String scId) {
        if (scId == null || scId.trim().isEmpty()) return;
        try {
            String valuesDirPath = new FilePathUtil().getPathResource(scId) + File.separator + "values";
            File valuesDir = new File(valuesDirPath);
            if (!valuesDir.exists()) {
                boolean ignored = valuesDir.mkdirs();
            }

            File stringsFile = new File(valuesDir, "strings.xml");
            File colorsFile = new File(valuesDir, "colors.xml");
            File stylesFile = new File(valuesDir, "styles.xml");

            a.a.a.yq codeGen = new a.a.a.yq(sketchware.plus.SketchApplication.getContext(), scId);

            if (!stringsFile.exists() || stringsFile.length() == 0) {
                String stringsContent = codeGen.getXMLString();
                if (stringsContent != null && !stringsContent.trim().isEmpty()) {
                    FileUtil.writeFile(stringsFile.getAbsolutePath(), stringsContent);
                }
            }

            if (!colorsFile.exists() || colorsFile.length() == 0) {
                String colorsContent = codeGen.getXMLColor();
                if (colorsContent != null && !colorsContent.trim().isEmpty()) {
                    FileUtil.writeFile(colorsFile.getAbsolutePath(), colorsContent);
                }
            }

            if (!stylesFile.exists() || stylesFile.length() == 0) {
                String stylesContent = codeGen.getXMLStyle();
                if (stylesContent != null && !stylesContent.trim().isEmpty()) {
                    FileUtil.writeFile(stylesFile.getAbsolutePath(), stylesContent);
                }
            }
        } catch (Exception ignored) {
        }
    }

    public static File resolveResourceFile(String scId, String relativePath) throws SecurityException {
        File rootDir = getResourceRootDir(scId);
        String cleanRelPath = relativePath == null ? "" : relativePath.trim();
        while (cleanRelPath.startsWith("/") || cleanRelPath.startsWith("\\")) {
            cleanRelPath = cleanRelPath.substring(1);
        }
        File targetFile = cleanRelPath.isEmpty() ? rootDir : new File(rootDir, cleanRelPath);

        try {
            String canonicalRoot = rootDir.getCanonicalPath();
            String canonicalTarget = targetFile.getCanonicalPath();
            if (!canonicalTarget.equals(canonicalRoot) && !canonicalTarget.startsWith(canonicalRoot + File.separator)) {
                throw new SecurityException("Access denied: path is outside resource directory (" + relativePath + ")");
            }
        } catch (SecurityException se) {
            throw se;
        } catch (Exception e) {
            throw new SecurityException("Invalid resource path: " + relativePath);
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

    public static String listResources(String scId, String relativeFolder, boolean recursive) {
        try {
            File rootDir = getResourceRootDir(scId);
            File targetFolder = resolveResourceFile(scId, relativeFolder);

            if (!targetFolder.exists()) {
                return "Error: Resource directory does not exist: " + relativeFolder;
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
            result.put("resources", list);
            return result.toString(2);
        } catch (Exception e) {
            return "Error listing resources: " + e.getMessage();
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
            item.put("type", f.isDirectory() ? "folder" : "file");
            if (!f.isDirectory()) {
                item.put("size", f.length());
                String name = f.getName();
                int idx = name.lastIndexOf('.');
                item.put("extension", idx > 0 ? name.substring(idx + 1) : "");
            }
            resultList.put(item);

            if (f.isDirectory() && recursive) {
                scanDirectory(rootDir, f, resultList, true);
            }
        }
    }

    public static String createFolder(String scId, String relativePath) {
        try {
            if (relativePath == null || relativePath.trim().isEmpty()) {
                return "Error: Folder path cannot be empty.";
            }
            File target = resolveResourceFile(scId, relativePath);
            if (target.exists()) {
                if (target.isDirectory()) {
                    return "Folder already exists: " + relativePath;
                }
                return "Error: A file already exists at path: " + relativePath;
            }
            boolean created = target.mkdirs();
            if (created || target.exists()) {
                return "Successfully created resource folder: " + relativePath;
            } else {
                return "Error creating resource folder: " + relativePath;
            }
        } catch (Exception e) {
            return "Error creating resource folder: " + e.getMessage();
        }
    }

    public static String writeResourceFile(String scId, String relativePath, String content, String encoding) {
        try {
            if (relativePath == null || relativePath.trim().isEmpty()) {
                return "Error: File path cannot be empty.";
            }
            File target = resolveResourceFile(scId, relativePath);
            if (target.isDirectory()) {
                return "Error: Target path is a directory: " + relativePath;
            }

            File parent = target.getParentFile();
            if (parent != null && !parent.exists()) {
                parent.mkdirs();
            }

            byte[] bytes;
            if ("base64".equalsIgnoreCase(encoding)) {
                bytes = Base64.decode(content, Base64.DEFAULT);
            } else {
                bytes = content == null ? new byte[0] : content.getBytes(StandardCharsets.UTF_8);
            }

            try (FileOutputStream fos = new FileOutputStream(target)) {
                fos.write(bytes);
                fos.flush();
            }

            return "Successfully saved resource file: " + relativePath + " (" + bytes.length + " bytes)";
        } catch (Exception e) {
            return "Error writing resource file: " + e.getMessage();
        }
    }

    public static String readResourceFile(String scId, String relativePath) {
        try {
            if (relativePath == null || relativePath.trim().isEmpty()) {
                return "Error: File path cannot be empty.";
            }
            File target = resolveResourceFile(scId, relativePath);
            if (!target.exists()) {
                return "Error: Resource file does not exist: " + relativePath;
            }
            if (target.isDirectory()) {
                return "Error: Target path is a directory, not a file: " + relativePath;
            }

            long len = target.length();
            if (len > 5 * 1024 * 1024) {
                return "Error: Resource file is too large to read (" + len + " bytes).";
            }

            byte[] bytes = new byte[(int) len];
            try (FileInputStream fis = new FileInputStream(target)) {
                int readBytes = 0;
                while (readBytes < bytes.length) {
                    int r = fis.read(bytes, readBytes, bytes.length - readBytes);
                    if (r == -1) break;
                    readBytes += r;
                }
            }

            boolean isBinary = false;
            for (byte b : bytes) {
                if (b == 0) {
                    isBinary = true;
                    break;
                }
            }

            JSONObject res = new JSONObject();
            res.put("path", relativePath);
            res.put("size", len);
            if (isBinary) {
                res.put("encoding", "base64");
                res.put("content", Base64.encodeToString(bytes, Base64.NO_WRAP));
            } else {
                res.put("encoding", "text");
                res.put("content", new String(bytes, StandardCharsets.UTF_8));
            }
            return res.toString(2);
        } catch (Exception e) {
            return "Error reading resource file: " + e.getMessage();
        }
    }

    public static String modifyResourceFile(String scId, String relativePath, String find, String replacement) {
        try {
            if (relativePath == null || relativePath.trim().isEmpty()) {
                return "Error: File path cannot be empty.";
            }
            if (find == null || find.isEmpty()) {
                return "Error: 'find' snippet cannot be empty.";
            }
            File target = resolveResourceFile(scId, relativePath);
            if (!target.exists() || target.isDirectory()) {
                return "Error: Resource file does not exist or is a directory: " + relativePath;
            }

            String currentContent = FileUtil.readFile(target.getAbsolutePath());
            if (!currentContent.contains(find)) {
                return "Error: Could not find exact snippet in " + relativePath + ":\n" + find;
            }

            String newContent = currentContent.replace(find, replacement == null ? "" : replacement);
            FileUtil.writeFile(target.getAbsolutePath(), newContent);
            return "Successfully modified resource file: " + relativePath;
        } catch (Exception e) {
            return "Error modifying resource file: " + e.getMessage();
        }
    }

    public static String renameResource(String scId, String relativePath, String newName) {
        try {
            if (relativePath == null || relativePath.trim().isEmpty()) {
                return "Error: Source relative path cannot be empty.";
            }
            if (newName == null || newName.trim().isEmpty()) {
                return "Error: New name cannot be empty.";
            }
            File target = resolveResourceFile(scId, relativePath);
            if (!target.exists()) {
                return "Error: Resource target does not exist: " + relativePath;
            }

            File parent = target.getParentFile();
            File newTarget = new File(parent, newName.trim());

            File rootDir = getResourceRootDir(scId);
            String canonicalRoot = rootDir.getCanonicalPath();
            String canonicalNewTarget = newTarget.getCanonicalPath();
            if (!canonicalNewTarget.equals(canonicalRoot) && !canonicalNewTarget.startsWith(canonicalRoot + File.separator)) {
                return "Error: New target path is outside resource directory.";
            }

            if (newTarget.exists()) {
                return "Error: Target path already exists: " + newTarget.getName();
            }

            boolean renamed = target.renameTo(newTarget);
            if (renamed) {
                return "Successfully renamed " + relativePath + " to " + getRelativePath(rootDir, newTarget);
            } else {
                return "Error: Failed to rename " + relativePath;
            }
        } catch (Exception e) {
            return "Error renaming resource: " + e.getMessage();
        }
    }

    public static String deleteResource(String scId, String relativePath) {
        try {
            if (relativePath == null || relativePath.trim().isEmpty()) {
                return "Error: Relative path cannot be empty for delete.";
            }
            File target = resolveResourceFile(scId, relativePath);
            File rootDir = getResourceRootDir(scId);
            if (target.getCanonicalPath().equals(rootDir.getCanonicalPath())) {
                return "Error: Cannot delete root resource directory.";
            }
            if (!target.exists()) {
                return "Error: Target resource path does not exist: " + relativePath;
            }

            deleteRecursively(target);
            return "Successfully deleted resource: " + relativePath;
        } catch (Exception e) {
            return "Error deleting resource: " + e.getMessage();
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
