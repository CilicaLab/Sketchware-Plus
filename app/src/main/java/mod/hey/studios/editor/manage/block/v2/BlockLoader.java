package mod.hey.studios.editor.manage.block.v2;

import static com.google.android.material.color.MaterialColors.harmonizeWithPrimary;

import android.content.Context;
import android.graphics.Color;
import android.os.Environment;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;

import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;

import dev.aldi.sayuti.block.ExtraBlockFile;
import mod.agus.jcoderz.editor.manage.block.palette.PaletteSelector;
import mod.hey.studios.editor.manage.block.ExtraBlockInfo;
import mod.jbk.util.LogUtil;
import sketchware.plus.R;
import sketchware.plus.SketchApplication;
import sketchware.plus.utility.FileUtil;
import sketchware.plus.utility.SketchwareUtil;

/**
 * An optimized Custom Blocks loader.
 *
 * @since v6.3.0
 */
public class BlockLoader {

    private static ArrayList<ExtraBlockInfo> blocks;
    private static HashMap<String, ExtraBlockInfo> blockMap;

    static {
        loadCustomBlocks();
    }

    public static ExtraBlockInfo getBlockInfo(String block_name) {
        if (blocks == null || blockMap == null) {
            loadCustomBlocks();
        }

        ExtraBlockInfo info = blockMap.get(block_name);
        if (info != null) {
            return info;
        }

        ExtraBlockInfo in = new ExtraBlockInfo();
        in.setName(block_name);
        in.isMissing = true;
        return in;
    }

    public static ExtraBlockInfo getBlockFromProject(String sc_id, String block_name) {
        File customBlocksConfig = new File(Environment.getExternalStorageDirectory(),
                ".sketchware/data/" + sc_id + "/custom_blocks");
        if (customBlocksConfig.exists()) {
            try {
                ArrayList<ExtraBlockInfo> extraBlocks = new Gson().fromJson(
                        FileUtil.readFile(customBlocksConfig.getAbsolutePath()),
                        new TypeToken<ArrayList<ExtraBlockInfo>>() {
                        }.getType());

                for (ExtraBlockInfo info : extraBlocks) {
                    if (block_name.equals(info.getName())) {
                        return info;
                    }
                }

            } catch (Exception e) {
                SketchwareUtil.toastError("Failed to get Custom Blocks for project " + sc_id + ": " + e.getMessage());
            }
        }

        ExtraBlockInfo in = new ExtraBlockInfo();
        in.setName(block_name);
        in.isMissing = true;
        return in;
    }

    private static synchronized void loadCustomBlocks() {
        ArrayList<HashMap<String, Object>> palettes = new PaletteSelector().getPaletteSelector();

        blocks = new ArrayList<>();
        blockMap = new HashMap<>();

        HashMap<Integer, Integer> paletteColorMap = new HashMap<>();
        for (int j = 0, palettesSize = palettes.size(); j < palettesSize; j++) {
            HashMap<String, Object> palette = palettes.get(j);
            Object paletteIndex = palette.get("index");
            Object paletteColor = palette.get("color");
            if (paletteIndex instanceof Integer && paletteColor instanceof Integer) {
                paletteColorMap.put((Integer) paletteIndex, (Integer) paletteColor);
            }
        }

        ArrayList<HashMap<String, Object>> arrList = ExtraBlockFile.getExtraBlockData();

        for (int i = 0; i < arrList.size(); i++) {
            HashMap<String, Object> map = arrList.get(i);

            if (!map.containsKey("name")) {
                continue;
            }

            ExtraBlockInfo info = new ExtraBlockInfo();

            Object name = map.get("name");

            if (name instanceof String) {
                info.setName((String) name);
            } else {
                info.setName("");
                continue;
            }

            if (map.containsKey("spec")) {
                Object spec = map.get("spec");

                if (spec instanceof String) {
                    info.setSpec((String) spec);
                }
            }

            if (map.containsKey("spec2")) {
                Object spec2 = map.get("spec2");

                if (spec2 instanceof String) {
                    info.setSpec2((String) spec2);
                }
            }

            if (map.containsKey("code")) {
                Object code = map.get("code");

                if (code instanceof String) {
                    info.setCode((String) code);
                }
            }

            if (map.containsKey("color")) {
                Object color = map.get("color");

                if (color instanceof String) {
                    try {
                        int parsedColor = Color.parseColor((String) color);
                        int harmonizedColor = parsedColor;
                        try {
                            Context context = SketchApplication.getContext();
                            if (context != null) {
                                harmonizedColor = harmonizeWithPrimary(context, parsedColor);
                            }
                        } catch (Throwable ignored) {
                            // Fallback to parsedColor if harmonize fails
                        }
                        info.setColor(harmonizedColor);
                    } catch (IllegalArgumentException e) {
                        continue;
                    }
                }
            } else if (map.containsKey("palette")) {
                Object mapPalette = map.get("palette");
                if (mapPalette instanceof String) {
                    try {
                        int mapPaletteNumber = Integer.parseInt((String) mapPalette);
                        Integer paletteColor = paletteColorMap.get(mapPaletteNumber);
                        if (paletteColor != null) {
                            info.setPaletteColor(paletteColor);
                        }
                    } catch (NumberFormatException ignored) {
                    }
                }
            }

            blocks.add(info);
            if (info.getName() != null && !info.getName().isEmpty()) {
                blockMap.put(info.getName(), info);
            }
        }
    }

    /**
     * Still used in {@link a.a.a.Rs}, so it must exist (for now).
     */
    public static void log(String message) {
        LogUtil.d("BlockLoader", message);
    }

    public static void refresh() {
        loadCustomBlocks();
    }
}
