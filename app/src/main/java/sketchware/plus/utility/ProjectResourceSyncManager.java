package sketchware.plus.utility;

import com.besome.sketch.beans.ProjectResourceBean;

import java.io.File;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Set;

import a.a.a.jC;
import a.a.a.wq;

public class ProjectResourceSyncManager {

    /**
     * Moves sound files from legacy `sound/data` folder to `raw` directory to avoid duplicate storage,
     * and synchronizes sound resource metadata with the `raw` directory.
     *
     * @param scId Project ID
     */
    public static synchronized void syncSounds(String scId) {
        if (scId == null || scId.trim().isEmpty()) return;

        try {
            String soundDataDirPath = wq.b(scId) + File.separator + "files" + File.separator + "resource" + File.separator + "sound" + File.separator + "data";
            String rawDirPath = wq.b(scId) + File.separator + "files" + File.separator + "resource" + File.separator + "raw";

            FileUtil.makeDir(rawDirPath);

            File soundDataDir = new File(soundDataDirPath);
            File rawDir = new File(rawDirPath);

            // Step 1: Migrate legacy sound files from sound/data to res/raw/
            if (soundDataDir.exists() && soundDataDir.isDirectory()) {
                File[] soundDataFiles = soundDataDir.listFiles();
                if (soundDataFiles != null) {
                    for (File f : soundDataFiles) {
                        if (f.isFile() && !f.getName().startsWith(".")) {
                            File dest = new File(rawDir, f.getName());
                            if (!dest.exists() || dest.length() != f.length() || dest.lastModified() < f.lastModified()) {
                                FileUtil.copyFile(f.getAbsolutePath(), dest.getAbsolutePath());
                            }
                            FileUtil.deleteFile(f.getAbsolutePath());
                        }
                    }
                }
            }

            // Step 2: Sync metadata beans list in jC.d(scId).c with files in res/raw/
            ArrayList<ProjectResourceBean> sounds = jC.d(scId) != null ? jC.d(scId).c : null;
            if (sounds == null) {
                sounds = new ArrayList<>();
            }

            if (jC.d(scId) != null) {
                File[] currentRawFiles = rawDir.listFiles();
                Set<String> activeFileNames = new HashSet<>();
                if (currentRawFiles != null) {
                    for (File f : currentRawFiles) {
                        if (f.isFile() && !f.getName().startsWith(".")) {
                            activeFileNames.add(f.getName());
                        }
                    }
                }

                for (int i = sounds.size() - 1; i >= 0; i--) {
                    ProjectResourceBean bean = sounds.get(i);
                    if (bean.resFullName != null && !activeFileNames.contains(bean.resFullName)) {
                        sounds.remove(i);
                    }
                }

                for (String fileName : activeFileNames) {
                    String resName = FileUtil.getFileNameNoExtension(fileName);
                    boolean exists = false;
                    for (ProjectResourceBean bean : sounds) {
                        if (resName.equalsIgnoreCase(bean.resName)) {
                            bean.resFullName = fileName;
                            exists = true;
                            break;
                        }
                    }
                    if (!exists) {
                        sounds.add(new ProjectResourceBean(ProjectResourceBean.PROJECT_RES_TYPE_FILE, resName, fileName));
                    }
                }

                jC.d(scId).c(sounds);
                jC.d(scId).y();
                if (jC.a(scId) != null) {
                    jC.a(scId).c(jC.d(scId));
                    jC.a(scId).k();
                }
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    /**
     * Moves font files from legacy `font/data` folder to `font` directory to avoid duplicate storage,
     * and synchronizes font resource metadata with the `font` directory.
     *
     * @param scId Project ID
     */
    public static synchronized void syncFonts(String scId) {
        if (scId == null || scId.trim().isEmpty()) return;

        try {
            String fontDataDirPath = wq.b(scId) + File.separator + "files" + File.separator + "resource" + File.separator + "font" + File.separator + "data";
            String fontDirPath = wq.b(scId) + File.separator + "files" + File.separator + "resource" + File.separator + "font";

            FileUtil.makeDir(fontDirPath);

            File fontDataDir = new File(fontDataDirPath);
            File fontDir = new File(fontDirPath);

            // Step 1: Migrate legacy font files from font/data to res/font/
            if (fontDataDir.exists() && fontDataDir.isDirectory()) {
                File[] fontDataFiles = fontDataDir.listFiles();
                if (fontDataFiles != null) {
                    for (File f : fontDataFiles) {
                        if (f.isFile() && !f.getName().startsWith(".")) {
                            File dest = new File(fontDir, f.getName());
                            if (!dest.exists() || dest.length() != f.length() || dest.lastModified() < f.lastModified()) {
                                FileUtil.copyFile(f.getAbsolutePath(), dest.getAbsolutePath());
                            }
                            FileUtil.deleteFile(f.getAbsolutePath());
                        }
                    }
                }
            }

            // Step 2: Sync metadata beans list in jC.d(scId).d with files in res/font/
            ArrayList<ProjectResourceBean> fonts = jC.d(scId) != null ? jC.d(scId).d : null;
            if (fonts == null) {
                fonts = new ArrayList<>();
            }

            if (jC.d(scId) != null) {
                File[] currentFontFiles = fontDir.listFiles();
                Set<String> activeFileNames = new HashSet<>();
                if (currentFontFiles != null) {
                    for (File f : currentFontFiles) {
                        if (f.isFile() && !f.getName().startsWith(".")) {
                            activeFileNames.add(f.getName());
                        }
                    }
                }

                for (int i = fonts.size() - 1; i >= 0; i--) {
                    ProjectResourceBean bean = fonts.get(i);
                    if (bean.resFullName != null && !activeFileNames.contains(bean.resFullName)) {
                        fonts.remove(i);
                    }
                }

                for (String fileName : activeFileNames) {
                    String resName = FileUtil.getFileNameNoExtension(fileName);
                    boolean exists = false;
                    for (ProjectResourceBean bean : fonts) {
                        if (resName.equalsIgnoreCase(bean.resName)) {
                            bean.resFullName = fileName;
                            exists = true;
                            break;
                        }
                    }
                    if (!exists) {
                        fonts.add(new ProjectResourceBean(ProjectResourceBean.PROJECT_RES_TYPE_FILE, resName, fileName));
                    }
                }

                jC.d(scId).a(fonts);
                jC.d(scId).y();
                if (jC.a(scId) != null) {
                    jC.a(scId).a(jC.d(scId));
                    jC.a(scId).k();
                }
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    /**
     * Performs bi-directional synchronization for both sounds and fonts.
     *
     * @param scId Project ID
     */
    public static synchronized void syncAll(String scId) {
        syncSounds(scId);
        syncFonts(scId);
    }

    /**
     * Resolves absolute file path of a font resource from project's `files/resource/font` directory.
     *
     * @param scId Project ID
     * @param fontName Font resource name or full name
     * @return Absolute file path to font file
     */
    public static String getFontFilePath(String scId, String fontName) {
        if (scId == null || fontName == null || fontName.trim().isEmpty()) return "";
        String fontDirPath = wq.b(scId) + File.separator + "files" + File.separator + "resource" + File.separator + "font";

        File directFile = new File(fontDirPath, fontName);
        if (directFile.exists()) return directFile.getAbsolutePath();

        String[] commonExts = new String[]{"", ".ttf", ".otf"};
        for (String ext : commonExts) {
            File fFont = new File(fontDirPath, fontName + ext);
            if (fFont.exists()) return fFont.getAbsolutePath();
        }

        if (jC.d(scId) != null && jC.d(scId).d != null) {
            for (ProjectResourceBean bean : jC.d(scId).d) {
                if (fontName.equalsIgnoreCase(bean.resName) || fontName.equalsIgnoreCase(bean.resFullName)) {
                    if (bean.resFullName != null) {
                        File fBean = new File(fontDirPath, bean.resFullName);
                        if (fBean.exists()) return fBean.getAbsolutePath();
                    }
                }
            }
        }

        String fontDataDirPath = wq.b(scId) + File.separator + "files" + File.separator + "resource" + File.separator + "font" + File.separator + "data";
        for (String ext : commonExts) {
            File fData = new File(fontDataDirPath, fontName + ext);
            if (fData.exists()) {
                FileUtil.makeDir(fontDirPath);
                File dest = new File(fontDirPath, fontName + ext);
                FileUtil.copyFile(fData.getAbsolutePath(), dest.getAbsolutePath());
                FileUtil.deleteFile(fData.getAbsolutePath());
                return dest.getAbsolutePath();
            }
        }

        if (jC.d(scId) != null) {
            try {
                String kcPath = jC.d(scId).d(fontName);
                if (kcPath != null && new File(kcPath).exists()) return kcPath;
            } catch (Exception ignored) {}
        }

        return fontDirPath + File.separator + fontName;
    }

    /**
     * Resolves absolute file path of a sound resource from project's `files/resource/raw` directory.
     *
     * @param scId Project ID
     * @param soundName Sound resource name or full name
     * @return Absolute file path to sound file
     */
    public static String getSoundFilePath(String scId, String soundName) {
        if (scId == null || soundName == null || soundName.trim().isEmpty()) return "";
        String rawDirPath = wq.b(scId) + File.separator + "files" + File.separator + "resource" + File.separator + "raw";

        File directFile = new File(rawDirPath, soundName);
        if (directFile.exists()) return directFile.getAbsolutePath();

        String[] commonExts = new String[]{"", ".mp3", ".wav", ".ogg", ".m4a", ".aac", ".flac", ".3gp", ".amr", ".mid", ".opus", ".wma"};
        for (String ext : commonExts) {
            File fRaw = new File(rawDirPath, soundName + ext);
            if (fRaw.exists()) return fRaw.getAbsolutePath();
        }

        if (jC.d(scId) != null && jC.d(scId).c != null) {
            for (ProjectResourceBean bean : jC.d(scId).c) {
                if (soundName.equalsIgnoreCase(bean.resName) || soundName.equalsIgnoreCase(bean.resFullName)) {
                    if (bean.resFullName != null) {
                        File fBean = new File(rawDirPath, bean.resFullName);
                        if (fBean.exists()) return fBean.getAbsolutePath();
                    }
                }
            }
        }

        String soundDataDirPath = wq.b(scId) + File.separator + "files" + File.separator + "resource" + File.separator + "sound" + File.separator + "data";
        for (String ext : commonExts) {
            File fData = new File(soundDataDirPath, soundName + ext);
            if (fData.exists()) {
                FileUtil.makeDir(rawDirPath);
                File dest = new File(rawDirPath, soundName + ext);
                FileUtil.copyFile(fData.getAbsolutePath(), dest.getAbsolutePath());
                FileUtil.deleteFile(fData.getAbsolutePath());
                return dest.getAbsolutePath();
            }
        }

        if (jC.d(scId) != null) {
            try {
                String kcPath = jC.d(scId).i(soundName);
                if (kcPath != null && new File(kcPath).exists()) return kcPath;
            } catch (Exception ignored) {}
        }

        return rawDirPath + File.separator + soundName;
    }
}
