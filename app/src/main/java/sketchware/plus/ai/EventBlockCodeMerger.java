package sketchware.plus.ai;

import com.besome.sketch.beans.BlockBean;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import a.a.a.Fx;
import a.a.a.jq;

/**
 * Splits an event's BlockBean graph into top-level statement block subtrees,
 * computes each top-level block's exact generated Java code, and merges
 * user-edited Java code back so:
 *  - Every untouched original block stays a REAL visual UI block!
 *  - ONLY newly added or modified Java lines become "add source directly" blocks
 *    right at the exact position where the user wrote them!
 *  - Deleted block lines cleanly remove those blocks!
 */
public final class EventBlockCodeMerger {

    public static final class BlockSegment {
        public final BlockBean rootBean;
        public final ArrayList<BlockBean> subtree;
        public final String normalizedCode;
        public final String rawCode;

        public BlockSegment(BlockBean rootBean, ArrayList<BlockBean> subtree, String rawCode) {
            this.rootBean = rootBean;
            this.subtree = subtree;
            this.rawCode = rawCode != null ? rawCode.trim() : "";
            this.normalizedCode = normalizeCode(this.rawCode);
        }
    }

    private EventBlockCodeMerger() {
    }

    /**
     * Extracts ordered top-level statement block subtrees from {@code allBlocks}
     * and generates each block's isolated Java code using {@link Fx}.
     */
    public static List<BlockSegment> extractSegments(
            ArrayList<BlockBean> allBlocks,
            String activityName,
            jq jqVar,
            boolean isViewBindingEnabled,
            boolean isFragment
    ) {
        List<BlockSegment> segments = new ArrayList<>();
        if (allBlocks == null || allBlocks.isEmpty()) return segments;

        Map<Integer, BlockBean> byId = new HashMap<>();
        Set<Integer> referencedAsChild = new HashSet<>();

        for (BlockBean b : allBlocks) {
            try {
                byId.put(Integer.parseInt(b.id), b);
            } catch (Exception ignored) {
            }
        }
        for (BlockBean b : allBlocks) {
            if (b.subStack1 >= 0) referencedAsChild.add(b.subStack1);
            if (b.subStack2 >= 0) referencedAsChild.add(b.subStack2);
            if (b.nextBlock >= 0) referencedAsChild.add(b.nextBlock);
            if (b.parameters != null) {
                for (String p : b.parameters) {
                    if (p != null && p.startsWith("@")) {
                        try {
                            referencedAsChild.add(Integer.parseInt(p.substring(1)));
                        } catch (Exception ignored) {
                        }
                    }
                }
            }
        }

        // Find all top-level root blocks (not referenced as child or nextBlock of another block)
        List<BlockBean> topRoots = new ArrayList<>();
        for (BlockBean b : allBlocks) {
            try {
                int id = Integer.parseInt(b.id);
                if (!referencedAsChild.contains(id)) {
                    topRoots.add(b);
                }
            } catch (Exception ignored) {
            }
        }
        if (topRoots.isEmpty()) topRoots.add(allBlocks.get(0));

        Set<Integer> visitedChain = new HashSet<>();
        for (BlockBean root : topRoots) {
            BlockBean curr = root;
            while (curr != null) {
                int currId;
                try {
                    currId = Integer.parseInt(curr.id);
                } catch (Exception e) {
                    break;
                }
                if (!visitedChain.add(currId)) break;

                // Collect isolated subtree for this single top-level block (nextBlock = -1)
                ArrayList<BlockBean> subtree = new ArrayList<>();
                collectSubtree(curr, byId, subtree, new HashSet<>(), true);

                String code = new Fx(activityName, jqVar, subtree, isViewBindingEnabled).a();
                if (code == null) code = "";
                code = code.replaceAll("\\$className", activityName)
                        .replaceAll("\\$context", isFragment ? "getContext()" : activityName + ".this");

                segments.add(new BlockSegment(curr, subtree, code));
                curr = curr.nextBlock >= 0 ? byId.get(curr.nextBlock) : null;
            }
        }
        return segments;
    }

    /**
     * Merges user-edited Java code against the original {@code originalSegments}.
     * Untouched segments stay as their original visual BlockBean subtrees;
     * new/modified chunks become {@code addSourceDirectly} blocks at the exact position.
     */
    public static ArrayList<BlockBean> mergeEditedJavaWithBlocks(
            List<BlockSegment> originalSegments,
            String editedJavaCode,
            int startingBlockId
    ) {
        return mergeEditedJavaWithBlocks(originalSegments, editedJavaCode, startingBlockId, null, null, null);
    }

    public static ArrayList<BlockBean> mergeEditedJavaWithBlocks(
            List<BlockSegment> originalSegments,
            String editedJavaCode,
            int startingBlockId,
            String scId,
            String activityJavaName,
            List<String> createdMoreBlockNames
    ) {
        ArrayList<BlockBean> finalBlocks = new ArrayList<>();
        if (editedJavaCode == null || editedJavaCode.trim().isEmpty()) {
            return finalBlocks;
        }

        JavaToBlockConverter converter = new JavaToBlockConverter(Math.max(10, startingBlockId));

        // Fast path: no original visual blocks -> smart Java-to-Block + MoreBlock conversion
        if (originalSegments == null || originalSegments.isEmpty()) {
            return converter.convertJavaChunk(editedJavaCode, scId, activityJavaName, createdMoreBlockNames);
        }

        // Normalize edited code lines while keeping original formatting for ASD emission
        String[] rawLines = editedJavaCode.replace("\r\n", "\n").split("\n", -1);
        List<String> normLines = new ArrayList<>(rawLines.length);
        for (String line : rawLines) {
            normLines.add(line.trim());
        }

        // Match original segments sequentially against edited lines
        List<Object> orderedItems = new ArrayList<>(); // either BlockSegment or String (custom ASD code)
        int cursor = 0;

        for (BlockSegment seg : originalSegments) {
            if (seg.rawCode.isEmpty()) continue;
            List<String> segNormLines = splitNonEmptyTrimmed(seg.rawCode);
            if (segNormLines.isEmpty()) continue;

            int matchStart = findSubsequence(normLines, segNormLines, cursor);
            if (matchStart >= 0) {
                int matchEnd = findMatchEndIndex(normLines, segNormLines, matchStart);
                // Anything between cursor and matchStart is extra/edited code -> ASD block
                String extraBefore = joinSliceTrimmed(rawLines, cursor, matchStart);
                if (!extraBefore.isEmpty()) {
                    orderedItems.add(extraBefore);
                }
                // Keep the original visual block!
                orderedItems.add(seg);
                cursor = matchEnd;
            }
        }

        // Any trailing lines after the last matched visual block -> ASD block
        String trailing = joinSliceTrimmed(rawLines, cursor, rawLines.length);
        if (!trailing.isEmpty()) {
            orderedItems.add(trailing);
        }

        // Re-assign clean IDs and wire nextBlock chain across all ordered items
        int nextId = Math.max(10, startingBlockId);
        BlockBean prevTopLevel = null;

        for (Object item : orderedItems) {
            if (item instanceof BlockSegment seg) {
                Map<Integer, Integer> idRemap = new HashMap<>();
                for (BlockBean orig : seg.subtree) {
                    idRemap.put(Integer.parseInt(orig.id), nextId++);
                }
                BlockBean clonedRoot = null;
                for (int i = 0; i < seg.subtree.size(); i++) {
                    BlockBean orig = seg.subtree.get(i);
                    BlockBean copy = cloneWithRemap(orig, idRemap, i == 0);
                    if (i == 0) clonedRoot = copy;
                    finalBlocks.add(copy);
                }
                if (clonedRoot != null) {
                    if (prevTopLevel != null) {
                        prevTopLevel.nextBlock = Integer.parseInt(clonedRoot.id);
                    }
                    prevTopLevel = clonedRoot;
                }
            } else if (item instanceof String customCode) {
                JavaToBlockConverter chunkConverter = new JavaToBlockConverter(nextId);
                ArrayList<BlockBean> converted = chunkConverter.convertJavaChunk(
                        customCode, scId, activityJavaName, createdMoreBlockNames);
                nextId = chunkConverter.getNextId();
                if (!converted.isEmpty()) {
                    // Find roots of converted top-level chain (first block is head, walk nextBlock to tail)
                    BlockBean chunkHead = converted.get(0);
                    if (prevTopLevel != null) {
                        prevTopLevel.nextBlock = Integer.parseInt(chunkHead.id);
                    }
                    finalBlocks.addAll(converted);
                    Map<Integer, BlockBean> convById = new HashMap<>();
                    for (BlockBean cb : converted) {
                        try { convById.put(Integer.parseInt(cb.id), cb); } catch (Exception ignored) {}
                    }
                    BlockBean tail = chunkHead;
                    Set<Integer> seenTail = new HashSet<>();
                    while (tail != null && tail.nextBlock >= 0 && seenTail.add(tail.nextBlock)) {
                        BlockBean nxt = convById.get(tail.nextBlock);
                        if (nxt == null) break;
                        tail = nxt;
                    }
                    prevTopLevel = tail;
                }
            }
        }

        return finalBlocks;
    }

    private static BlockBean createAsdBlock(int id, String code) {
        BlockBean asd = new BlockBean(
                String.valueOf(id),
                "add source directly %s.inputOnly",
                " ",
                "",
                "addSourceDirectly"
        );
        asd.parameters.add(code);
        return asd;
    }

    private static void collectSubtree(
            BlockBean node,
            Map<Integer, BlockBean> byId,
            ArrayList<BlockBean> out,
            Set<Integer> visited,
            boolean isTopRoot
    ) {
        int id;
        try {
            id = Integer.parseInt(node.id);
        } catch (Exception e) {
            return;
        }
        if (!visited.add(id)) return;

        BlockBean copy = shallowCopy(node);
        if (isTopRoot) {
            copy.nextBlock = -1;
        }
        out.add(copy);

        if (node.parameters != null) {
            for (String p : node.parameters) {
                if (p != null && p.startsWith("@")) {
                    try {
                        BlockBean paramBean = byId.get(Integer.parseInt(p.substring(1)));
                        if (paramBean != null) {
                            collectSubtree(paramBean, byId, out, visited, false);
                        }
                    } catch (Exception ignored) {
                    }
                }
            }
        }
        if (node.subStack1 >= 0) {
            BlockBean sub1 = byId.get(node.subStack1);
            if (sub1 != null) collectSubtree(sub1, byId, out, visited, false);
        }
        if (node.subStack2 >= 0) {
            BlockBean sub2 = byId.get(node.subStack2);
            if (sub2 != null) collectSubtree(sub2, byId, out, visited, false);
        }
        if (!isTopRoot && node.nextBlock >= 0) {
            BlockBean nxt = byId.get(node.nextBlock);
            if (nxt != null) collectSubtree(nxt, byId, out, visited, false);
        }
    }

    private static BlockBean shallowCopy(BlockBean src) {
        BlockBean b = new BlockBean(src.id, src.spec, src.type, src.typeName, src.opCode);
        b.color = src.color;
        b.nextBlock = src.nextBlock;
        b.subStack1 = src.subStack1;
        b.subStack2 = src.subStack2;
        if (src.parameters != null) {
            b.parameters = new ArrayList<>(src.parameters);
        }
        return b;
    }

    private static BlockBean cloneWithRemap(BlockBean src, Map<Integer, Integer> remap, boolean isTopRoot) {
        int newId = remap.get(Integer.parseInt(src.id));
        BlockBean b = new BlockBean(String.valueOf(newId), src.spec, src.type, src.typeName, src.opCode);
        b.color = src.color;
        b.nextBlock = isTopRoot ? -1 : (src.nextBlock >= 0 && remap.containsKey(src.nextBlock) ? remap.get(src.nextBlock) : -1);
        b.subStack1 = src.subStack1 >= 0 && remap.containsKey(src.subStack1) ? remap.get(src.subStack1) : -1;
        b.subStack2 = src.subStack2 >= 0 && remap.containsKey(src.subStack2) ? remap.get(src.subStack2) : -1;
        b.parameters = new ArrayList<>();
        if (src.parameters != null) {
            for (String p : src.parameters) {
                if (p != null && p.startsWith("@")) {
                    try {
                        int oldRef = Integer.parseInt(p.substring(1));
                        b.parameters.add(remap.containsKey(oldRef) ? "@" + remap.get(oldRef) : p);
                    } catch (Exception e) {
                        b.parameters.add(p);
                    }
                } else {
                    b.parameters.add(p);
                }
            }
        }
        return b;
    }

    private static List<String> splitNonEmptyTrimmed(String s) {
        List<String> out = new ArrayList<>();
        for (String line : s.replace("\r\n", "\n").split("\n")) {
            String t = line.trim();
            if (!t.isEmpty()) out.add(t);
        }
        return out;
    }

    private static int findSubsequence(List<String> haystack, List<String> needle, int fromIndex) {
        int n = haystack.size();
        int m = needle.size();
        for (int i = fromIndex; i < n; i++) {
            if (!haystack.get(i).equals(needle.get(0))) continue;
            int hi = i;
            int ni = 0;
            while (hi < n && ni < m) {
                if (haystack.get(hi).isEmpty()) {
                    hi++;
                    continue;
                }
                if (haystack.get(hi).equals(needle.get(ni))) {
                    hi++;
                    ni++;
                } else {
                    break;
                }
            }
            if (ni == m) return i;
        }
        return -1;
    }

    private static int findMatchEndIndex(List<String> haystack, List<String> needle, int matchStart) {
        int hi = matchStart;
        int ni = 0;
        while (hi < haystack.size() && ni < needle.size()) {
            if (haystack.get(hi).isEmpty()) {
                hi++;
                continue;
            }
            hi++;
            ni++;
        }
        return hi;
    }

    private static String joinSliceTrimmed(String[] lines, int start, int end) {
        int s = start;
        int e = end;
        while (s < e && lines[s].trim().isEmpty()) s++;
        while (e > s && lines[e - 1].trim().isEmpty()) e--;
        if (s >= e) return "";
        StringBuilder sb = new StringBuilder();
        for (int i = s; i < e; i++) {
            if (i > s) sb.append('\n');
            sb.append(lines[i]);
        }
        return sb.toString();
    }

    private static String normalizeCode(String s) {
        return s.replace("\r\n", "\n").trim();
    }
}
