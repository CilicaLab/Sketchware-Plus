package sketchware.plus.utility;

import com.besome.sketch.beans.ProjectResourceBean;

import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import a.a.a.jC;
import a.a.a.wq;

public class ProjectResourceSyncManager {

    /**
     * Performs bi-directional synchronization between Sound Manager files/metadata
     * and the project resource `raw` directory.
     *
     * @param scId Project ID
     */
    public static synchronized void syncSounds(String scId) {
        if (scId == null || scId.trim().isEmpty()) return;

        try {
            String soundDataDirPath = wq.b(scId) + File.separator + "files" + File.separator + "resource" + File.separator + "sound" + File.separator + "data";
            String rawDirPath = wq.b(scId) + File.separator + "files" + File.separator + "resource" + File.separator + "raw";

            FileUtil.makeDir(soundDataDirPath);
            FileUtil.makeDir(rawDirPath);

            File soundDataDir = new File(soundDataDirPath);
            File rawDir = new File(rawDirPath);

            File[] soundDataFiles = soundDataDir.listFiles();
            File[] rawFiles = rawDir.listFiles();

            Map<String, File> soundDataMap = new HashMap<>();
            if (soundDataFiles != null) {
                for (File f : soundDataFiles) {
                    if (f.isFile() && !f.getName().startsWith(".")) {
                        soundDataMap.put(f.getName(), f);
                    }
                }
            }

            Map<String, File> rawMap = new HashMap<>();
            if (rawFiles != null) {
                for (File f : rawFiles) {
                    if (f.isFile() && !f.getName().startsWith(".")) {
                        rawMap.put(f.getName(), f);
                    }
                }
            }

            Set<String> allNames = new HashSet<>();
            allNames.addAll(soundDataMap.keySet());
            allNames.addAll(rawMap.keySet());

            for (String name : allNames) {
                File inSoundData = soundDataMap.get(name);
                File inRaw = rawMap.get(name);

                if (inSoundData != null && inRaw == null) {
                    File dest = new File(rawDir, name);
                    FileUtil.copyFile(inSoundData.getAbsolutePath(), dest.getAbsolutePath());
                } else if (inRaw != null && inSoundData == null) {
                    File dest = new File(soundDataDir, name);
                    FileUtil.copyFile(inRaw.getAbsolutePath(), dest.getAbsolutePath());
                } else if (inSoundData != null) {
                    if (inSoundData.lastModified() > inRaw.lastModified()) {
                        FileUtil.copyFile(inSoundData.getAbsolutePath(), inRaw.getAbsolutePath());
                    } else if (inRaw.lastModified() > inSoundData.lastModified()) {
                        FileUtil.copyFile(inRaw.getAbsolutePath(), inSoundData.getAbsolutePath());
                    }
                }
            }

            // Sync metadata beans list in jC.d(scId).c
            if (jC.d(scId) != null) {
                ArrayList<ProjectResourceBean> sounds = jC.d(scId).c;
                if (sounds == null) {
                    sounds = new ArrayList<>();
                }

                File[] currentSoundFiles = soundDataDir.listFiles();
                Set<String> activeFileNames = new HashSet<>();
                if (currentSoundFiles != null) {
                    for (File f : currentSoundFiles) {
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
     * Performs bi-directional synchronization between Font Manager files/metadata
     * and the project resource `font` directory.
     *
     * @param scId Project ID
     */
    public static synchronized void syncFonts(String scId) {
        if (scId == null || scId.trim().isEmpty()) return;

        try {
            String fontDataDirPath = wq.b(scId) + File.separator + "files" + File.separator + "resource" + File.separator + "font" + File.separator + "data";
            String fontDirPath = wq.b(scId) + File.separator + "files" + File.separator + "resource" + File.separator + "font";

            FileUtil.makeDir(fontDataDirPath);
            FileUtil.makeDir(fontDirPath);

            File fontDataDir = new File(fontDataDirPath);
            File fontDir = new File(fontDirPath);

            File[] fontDataFiles = fontDataDir.listFiles();
            File[] fontFiles = fontDir.listFiles();

            Map<String, File> fontDataMap = new HashMap<>();
            if (fontDataFiles != null) {
                for (File f : fontDataFiles) {
                    if (f.isFile() && !f.getName().startsWith(".")) {
                        fontDataMap.put(f.getName(), f);
                    }
                }
            }

            Map<String, File> fontMap = new HashMap<>();
            if (fontFiles != null) {
                for (File f : fontFiles) {
                    if (f.isFile() && !f.getName().startsWith(".")) {
                        fontMap.put(f.getName(), f);
                    }
                }
            }

            Set<String> allNames = new HashSet<>();
            allNames.addAll(fontDataMap.keySet());
            allNames.addAll(fontMap.keySet());

            for (String name : allNames) {
                File inFontData = fontDataMap.get(name);
                File inFont = fontMap.get(name);

                if (inFontData != null && inFont == null) {
                    File dest = new File(fontDir, name);
                    FileUtil.copyFile(inFontData.getAbsolutePath(), dest.getAbsolutePath());
                } else if (inFont != null && inFontData == null) {
                    File dest = new File(fontDataDir, name);
                    FileUtil.copyFile(inFont.getAbsolutePath(), dest.getAbsolutePath());
                } else if (inFontData != null) {
                    if (inFontData.lastModified() > inFont.lastModified()) {
                        FileUtil.copyFile(inFontData.getAbsolutePath(), inFont.getAbsolutePath());
                    } else if (inFont.lastModified() > inFontData.lastModified()) {
                        FileUtil.copyFile(inFont.getAbsolutePath(), inFontData.getAbsolutePath());
                    }
                }
            }

            // Sync metadata beans list in jC.d(scId).d
            if (jC.d(scId) != null) {
                ArrayList<ProjectResourceBean> fonts = jC.d(scId).d;
                if (fonts == null) {
                    fonts = new ArrayList<>();
                }

                File[] currentFontFiles = fontDataDir.listFiles();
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
}
