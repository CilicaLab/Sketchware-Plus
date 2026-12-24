package sketchware.plus.feature.planner;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;

import java.io.File;
import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import a.a.a.wq;
import sketchware.plus.utility.FileUtil;

public class FeaturePlannerManager {

    public static class Task {
        public static final String STATUS_TODO = "TODO";
        public static final String STATUS_WORKING_ON = "WORKING_ON";
        public static final String STATUS_DONE = "DONE";

        private String id;
        private String title;
        private String status;
        private long createdAt;

        public Task() {
        }

        public Task(String title) {
            this.id = UUID.randomUUID().toString();
            this.title = title;
            this.status = STATUS_TODO;
            this.createdAt = System.currentTimeMillis();
        }

        public String getId() {
            return id;
        }

        public String getTitle() {
            return title;
        }

        public void setTitle(String title) {
            this.title = title;
        }

        public String getStatus() {
            return status != null ? status : STATUS_TODO;
        }

        public void setStatus(String status) {
            this.status = status;
        }

        public long getCreatedAt() {
            return createdAt;
        }

        public void cycleNextStatus() {
            if (STATUS_TODO.equals(status)) {
                status = STATUS_WORKING_ON;
            } else if (STATUS_WORKING_ON.equals(status)) {
                status = STATUS_DONE;
            } else {
                status = STATUS_TODO;
            }
        }
    }

    private static final Gson gson = new Gson();

    private static File getPlannerFile(String scId) {
        String projectDataPath = wq.d(scId);
        return new File(projectDataPath, "feature_planner.json");
    }

    public static synchronized List<Task> getTasks(String scId) {
        File file = getPlannerFile(scId);
        if (!file.exists()) {
            return new ArrayList<>();
        }
        try {
            String json = FileUtil.readFile(file.getAbsolutePath());
            Type listType = new TypeToken<ArrayList<Task>>() {}.getType();
            List<Task> tasks = gson.fromJson(json, listType);
            return tasks != null ? tasks : new ArrayList<>();
        } catch (Exception e) {
            return new ArrayList<>();
        }
    }

    public static synchronized void saveTasks(String scId, List<Task> tasks) {
        try {
            File file = getPlannerFile(scId);
            String json = gson.toJson(tasks);
            FileUtil.writeFile(file.getAbsolutePath(), json);
        } catch (Exception ignored) {
        }
    }

    public static synchronized Task addTask(String scId, String title) {
        if (title == null || title.trim().isEmpty()) {
            return null;
        }
        List<Task> tasks = getTasks(scId);
        Task newTask = new Task(title.trim());
        tasks.add(0, newTask);
        saveTasks(scId, tasks);
        return newTask;
    }

    public static synchronized void updateTaskStatus(String scId, String taskId, String newStatus) {
        List<Task> tasks = getTasks(scId);
        for (Task t : tasks) {
            if (t.getId().equals(taskId)) {
                t.setStatus(newStatus);
                break;
            }
        }
        saveTasks(scId, tasks);
    }

    public static synchronized void cycleTaskStatus(String scId, String taskId) {
        List<Task> tasks = getTasks(scId);
        for (Task t : tasks) {
            if (t.getId().equals(taskId)) {
                t.cycleNextStatus();
                break;
            }
        }
        saveTasks(scId, tasks);
    }

    public static synchronized void deleteTask(String scId, String taskId) {
        List<Task> tasks = getTasks(scId);
        tasks.removeIf(t -> t.getId().equals(taskId));
        saveTasks(scId, tasks);
    }
}
