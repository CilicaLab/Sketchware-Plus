package sketchware.plus.ai;

import android.content.Context;
import android.util.Log;

import org.json.JSONObject;

import java.io.File;

import a.a.a.ProjectBuilder;
import a.a.a.jC;
import a.a.a.kC;
import a.a.a.yq;
import a.a.a.wq;
import a.a.a.zy;
import mod.hey.studios.compiler.kotlin.KotlinCompilerBridge;
import mod.hey.studios.project.proguard.ProguardHandler;
import mod.hey.studios.project.stringfog.StringfogHandler;
import sketchware.plus.security.SecurityGuardHandler;
import sketchware.plus.utility.FileUtil;
import mod.jbk.build.BuildProgressReceiver;
import mod.jbk.build.BuiltInLibraries;
import mod.jbk.diagnostic.MissingFileException;

public class ProjectRunnerAide {

    private static final String TAG = "ProjectRunnerAide";

    public static String runProject(Context context, String scId) {
        JSONObject result = new JSONObject();
        try {
            if (scId == null || scId.isEmpty()) {
                result.put("success", false);
                result.put("error", "Project ID (scId) is missing or invalid.");
                return result.toString();
            }

            yq q = new yq(context, scId);

            // Delete temp files & prepare build environment
            FileUtil.deleteFile(q.projectMyscPath);
            q.c(context);
            q.a();
            q.a(context, wq.e("600"));

            kC kCInst = jC.d(scId);
            kCInst.b(q.resDirectoryPath + File.separator + "drawable-xhdpi");
            kCInst = jC.d(scId);
            kCInst.c(q.resDirectoryPath + File.separator + "raw");
            kCInst = jC.d(scId);
            kCInst.a(q.assetsPath + File.separator + "fonts");

            BuildProgressReceiver progressReceiver = (progress, step) -> {
                Log.d(TAG, "Build step " + step + ": " + progress);
            };

            ProjectBuilder builder = new ProjectBuilder(progressReceiver, context, q);

            var fileManager = jC.b(scId);
            var dataManager = jC.a(scId);
            var libraryManager = jC.c(scId);
            q.a(libraryManager, fileManager, dataManager);
            builder.buildBuiltInLibraryInformation();
            q.b(fileManager, dataManager, libraryManager, builder.getBuiltInLibraryManager());
            q.f();
            q.e();

            builder.maybeExtractAapt2();
            BuiltInLibraries.extractCompileAssets(progressReceiver);
            builder.compileResources();
            builder.generateViewBinding();

            KotlinCompilerBridge.compileKotlinCodeIfPossible(progressReceiver, builder);
            builder.compileJavaCode();

            new SecurityGuardHandler(scId).reportProgress(progressReceiver, 11);
            new StringfogHandler(scId).start(progressReceiver, builder);
            new ProguardHandler(scId).start(progressReceiver, builder);

            builder.createDexFilesFromClasses();
            builder.getDexFilesReady();
            builder.buildApk();
            builder.signDebugApk();

            result.put("success", true);
            result.put("message", "Project built successfully! All resources, Java code, and DEX files compiled without errors.");
        } catch (MissingFileException e) {
            try {
                result.put("success", false);
                File missing = e.getMissingFile();
                String msg = "Missing file error: " + (missing != null ? missing.getName() : e.getMessage());
                result.put("error", truncateError(msg));
            } catch (Exception ignored) {}
        } catch (zy e) {
            try {
                result.put("success", false);
                String msg = e.getMessage();
                result.put("error", truncateError(msg != null && !msg.isEmpty() ? msg : "Compilation failed with compiler exception."));
            } catch (Exception ignored) {}
        } catch (Throwable e) {
            try {
                result.put("success", false);
                String msg = e.getMessage();
                result.put("error", truncateError(msg != null && !msg.isEmpty() ? msg : e.getClass().getSimpleName()));
            } catch (Exception ignored) {}
        }
        return result.toString();
    }

    private static String truncateError(String error) {
        if (error == null) return "Unknown error";
        if (error.length() > 1000) {
            return error.substring(0, 1000) + "\n... [error truncated to avoid token limit] ...";
        }
        return error;
    }
}
