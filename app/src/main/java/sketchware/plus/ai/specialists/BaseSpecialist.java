package sketchware.plus.ai.specialists;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import org.json.JSONException;
import org.json.JSONObject;

import com.besome.sketch.beans.ProjectFileBean;
import sketchware.plus.SketchApplication;
import sketchware.plus.ai.SkAssistantFragment;

public abstract class BaseSpecialist {
    protected final SkAssistantFragment fragment;

    public BaseSpecialist(SkAssistantFragment fragment) {
        this.fragment = fragment;
    }

    protected String getScId() {
        return fragment != null ? fragment.scId : "";
    }

    protected ProjectFileBean getProjectFile() {
        return fragment != null ? fragment.projectFile : null;
    }

    public abstract void process(String prompt, String reasoning);

    public abstract void handleAction(JSONObject action) throws JSONException;

    protected void log(String msg) {
        if (fragment != null) fragment.log(msg);
    }

    protected void setStatus(String status) {
        if (fragment != null) fragment.setStatus(status);
    }

    protected Context getContext() {
        return (fragment != null && fragment.getContext() != null)
                ? fragment.getContext()
                : SketchApplication.getContext();
    }

    protected void runOnUi(Runnable r) {
        if (r == null) return;
        if (fragment != null && fragment.getActivity() != null) {
            fragment.getActivity().runOnUiThread(r);
        } else {
            new Handler(Looper.getMainLooper()).post(r);
        }
    }
}
