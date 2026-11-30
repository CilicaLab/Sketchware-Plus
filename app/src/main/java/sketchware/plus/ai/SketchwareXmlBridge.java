package sketchware.plus.ai;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.util.Pair;

import com.besome.sketch.beans.HistoryViewBean;
import com.besome.sketch.beans.ProjectFileBean;
import com.besome.sketch.beans.ViewBean;

import java.util.ArrayList;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import a.a.a.Ox;
import a.a.a.cC;
import a.a.a.eC;
import a.a.a.hC;
import a.a.a.iC;
import a.a.a.jC;
import a.a.a.yq;

import sketchware.plus.managers.inject.InjectRootLayoutManager;
import sketchware.plus.tools.ViewBeanParser;
import sketchware.plus.utility.relativelayout.CircularDependencyDetector;

public class SketchwareXmlBridge {

    public static String convertToAndroidStudioXml(Context context, String scId, ProjectFileBean projectFile) {
        return getRawXml(context, scId, projectFile);
    }

    public static String getRawXml(Context context, String scId, ProjectFileBean projectFile) {
        try {
            eC dataManager = jC.a(scId);
            hC fileManager = jC.b(scId);
            iC libraryManager = jC.c(scId);

            yq workspace = new yq(context, scId);
            workspace.a(libraryManager, fileManager, dataManager);
            workspace.N.g = false;

            String xmlName = projectFile.getXmlName();
            ArrayList<ViewBean> viewBeans = dataManager.d(xmlName);
            ViewBean viewFab = dataManager.h(xmlName);

            Ox ox = new Ox(workspace.N, projectFile);
            ox.setExcludeAppCompat(true);
            ox.a(eC.a(viewBeans), viewFab);

            return ox.b();
        } catch (Exception e) {
            Log.e("SketchwarePlusAI", "Error generating raw XML for " + (projectFile != null ? projectFile.getXmlName() : "unknown"), e);
            e.printStackTrace();
            return "<!-- Error generating raw XML: " + e.getMessage() + " -->";
        }
    }

    public static boolean applyAiXmlToSketchware(Context context, String scId, String xmlName, String aiXml) throws Exception {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            final boolean[] result = new boolean[1];
            final Exception[] exception = new Exception[1];
            CountDownLatch latch = new CountDownLatch(1);
            new Handler(Looper.getMainLooper()).post(() -> {
                try {
                    result[0] = applyAiXmlToSketchwareInternal(context, scId, xmlName, aiXml, null);
                } catch (Exception e) {
                    exception[0] = e;
                } finally {
                    latch.countDown();
                }
            });
            boolean awaited = latch.await(10, TimeUnit.SECONDS);
            if (!awaited) {
                throw new RuntimeException("Timeout applying AI XML on main thread");
            }
            if (exception[0] != null) throw exception[0];
            return result[0];
        }
        return applyAiXmlToSketchwareInternal(context, scId, xmlName, aiXml, null);
    }

    static boolean applyAiXmlToSketchwareInternal(Context context, String scId, String xmlName, String aiXml,
                                                  Set<String> unchangedIds) throws Exception {
        Log.i("SketchwarePlusAI", "applyAiXmlToSketchwareInternal - Starting layout update for xmlName: " + xmlName + ", scId: " + scId);
        String sanitizedXml = sanitizeAiXmlInput(aiXml);
        String stableXml = unchangedIds == null ? reRootWithOriginalConfig(scId, xmlName, sanitizedXml) : aiXml;

        ViewBeanParser parser = new ViewBeanParser(stableXml);
        parser.setSkipRoot(true);
        parser.setRejectDuplicateIds(true);

        ArrayList<ViewBean> newBeans;
        try {
            newBeans = parser.parse();
        } catch (Exception parseEx) {
            Log.e("SketchwarePlusAI", "Failed to parse AI XML for " + xmlName + ": " + parseEx.getMessage(), parseEx);
            throw parseEx;
        }

        if (newBeans == null) {
            Log.e("SketchwarePlusAI", "Failed to parse AI XML into valid ViewBeans: newBeans is null for " + xmlName);
            throw new IllegalArgumentException("Failed to parse AI XML into valid ViewBeans.");
        }

        eC dataManager = jC.a(scId);
        ArrayList<ViewBean> filteredBeans = new ArrayList<>();
        ViewBean fabBean = null;
        for (ViewBean b : newBeans) {
            if (b.id != null && (b.id.equals("_fab") || b.type == ViewBean.VIEW_TYPE_WIDGET_FAB || "FloatingActionButton".equals(ViewBean.getViewTypeName(b.type)))) {
                if (fabBean != null) throw new IllegalArgumentException("Only one activity FAB is supported.");
                fabBean = b;
                AiViewTreeManager.log("Detected FAB bean in parsed XML: " + b.id);
            } else {
                filteredBeans.add(b);
            }
        }
        newBeans = filteredBeans;
        ArrayList<ViewBean> oldBeans = dataManager.d(xmlName);
        // XML IDs are referenced by logic blocks. Never infer identity from sibling position.
        if (unchangedIds != null) {
            var originals = new java.util.HashMap<String, ViewBean>();
            for (ViewBean bean : oldBeans) originals.put(bean.id, bean);
            for (int i = 0; i < newBeans.size(); i++) {
                ViewBean parsed = newBeans.get(i);
                ViewBean old = originals.get(parsed.id);
                if (old != null && unchangedIds.contains(parsed.id) && java.util.Objects.equals(old.parent, parsed.parent)
                        && old.parentType == parsed.parentType) {
                    ViewBean copy = old.clone();
                    copy.index = parsed.index;
                    newBeans.set(i, copy);
                }
            }
        }
        for (ViewBean viewBean : newBeans) {
            CircularDependencyDetector detector = new CircularDependencyDetector(newBeans, viewBean);
            for (String attr : viewBean.parentAttributes.keySet()) {
                String targetId = viewBean.parentAttributes.get(attr);
                if (!detector.isLegalAttribute(targetId, attr)) {
                    String err = "Circular dependency found in \"" + viewBean.name + "\" for attribute " + attr + " targeting " + targetId;
                    Log.e("SketchwarePlusAI", err);
                    throw new IllegalArgumentException("Circular dependency found in \"" + viewBean.name + "\"\nPlease resolve the issue before saving");
                }
            }
        }

        if (fabBean != null) {
            dataManager.j.put(xmlName, fabBean);
            ProjectFileBean pf = jC.b(scId).b(xmlName);
            if (pf != null) {
                pf.options |= ProjectFileBean.OPTION_ACTIVITY_FAB;
                jC.b(scId).j();
            }
        }

        Pair<String, Map<String, String>> root = parser.getRootAttributes();
        InjectRootLayoutManager rootLayoutManager = new InjectRootLayoutManager(scId);
        rootLayoutManager.set(xmlName, InjectRootLayoutManager.toRoot(root));

        HistoryViewBean historyBean = new HistoryViewBean();
        historyBean.actionOverride(newBeans, oldBeans);

        cC historyManager = cC.c(scId);
        if (!historyManager.c.containsKey(xmlName)) {
            historyManager.e(xmlName);
        }
        historyManager.a(xmlName);
        historyManager.a(xmlName, historyBean);

        dataManager.c.put(xmlName, newBeans);

        yq workspace = new yq(context, scId);
        dataManager.n(workspace.projectMyscPath + "view");

        return true;
    }

    public static String reRootWithOriginalConfig(String scId, String xmlName, String aiXml) throws Exception {
        InjectRootLayoutManager.Root root = new InjectRootLayoutManager(scId).getLayoutByFileName(xmlName);
        return LayoutXmlEdit.prepare(aiXml, root.getClassName(), root.getAttributes());
    }

    public static String sanitizeAiXmlInput(String aiResponse) {
        if (aiResponse == null) return "";

        String trimmed = aiResponse.trim();

        trimmed = trimmed.replaceAll("(?s)<\\?xml.*?[?]>", "").trim();
        trimmed = trimmed.replaceAll("(?s)<!--.*?-->", "").trim();

        if (trimmed.contains("```")) {
            Pattern pattern = Pattern.compile("```(?:xml)?\\s*([\\s\\S]*?)\\s*```", Pattern.CASE_INSENSITIVE);
            Matcher matcher = pattern.matcher(trimmed);
            if (matcher.find()) {
                trimmed = matcher.group(1).trim();
            }
        }

        trimmed = trimmed.replaceAll("(?s)<\\?xml.*?[?]>", "").trim();
        trimmed = trimmed.replaceAll("(?s)<!--.*?-->", "").trim();

        int start = trimmed.indexOf("<");
        int end = trimmed.lastIndexOf(">");
        if (start != -1 && end > start) {
            return trimmed.substring(start, end + 1).trim();
        }

        return trimmed;
    }
}
