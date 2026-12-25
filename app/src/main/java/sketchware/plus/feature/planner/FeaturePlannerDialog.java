package sketchware.plus.feature.planner;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Paint;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.chip.Chip;

import java.util.ArrayList;
import java.util.List;

import sketchware.plus.R;
import sketchware.plus.utility.HapticManager;
import sketchware.plus.utility.ThemeUtils;

public class FeaturePlannerDialog {

    public static void show(@NonNull Context context, @NonNull String scId) {
        BottomSheetDialog dialog = new BottomSheetDialog(context);
        View dialogView = LayoutInflater.from(context).inflate(R.layout.dialog_feature_planner, null);
        dialog.setContentView(dialogView);

        TextView tvProgressSummary = dialogView.findViewById(R.id.tv_progress_summary);
        EditText etTaskInput = dialogView.findViewById(R.id.et_task_input);
        MaterialButton btnAddTask = dialogView.findViewById(R.id.btn_add_task);
        RecyclerView rvTasks = dialogView.findViewById(R.id.rv_tasks);
        LinearLayout layoutEmptyState = dialogView.findViewById(R.id.layout_empty_state);

        rvTasks.setLayoutManager(new LinearLayoutManager(context));
        final TaskAdapter[] adapterHolder = new TaskAdapter[1];
        TaskAdapter adapter = new TaskAdapter(context, scId, new ArrayList<>(), () ->
                updateTasksList(scId, rvTasks, adapterHolder[0], tvProgressSummary, layoutEmptyState)
        );
        adapterHolder[0] = adapter;
        rvTasks.setAdapter(adapter);

        updateTasksList(scId, rvTasks, adapter, tvProgressSummary, layoutEmptyState);

        View.OnClickListener addAction = v -> {
            String title = etTaskInput.getText() != null ? etTaskInput.getText().toString().trim() : "";
            if (title.isEmpty()) {
                Toast.makeText(context, "Please enter a feature name or task", Toast.LENGTH_SHORT).show();
                return;
            }
            HapticManager.vibrateSave(v);
            FeaturePlannerManager.addTask(scId, title);
            etTaskInput.setText("");
            updateTasksList(scId, rvTasks, adapter, tvProgressSummary, layoutEmptyState);
            rvTasks.scrollToPosition(0);
        };

        btnAddTask.setOnClickListener(addAction);

        etTaskInput.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                addAction.onClick(v);
                return true;
            }
            return false;
        });

        dialog.show();
    }

    private static void updateTasksList(String scId, RecyclerView rvTasks, TaskAdapter adapter, TextView tvProgressSummary, LinearLayout layoutEmptyState) {
        List<FeaturePlannerManager.Task> tasks = FeaturePlannerManager.getTasks(scId);
        adapter.setTasks(tasks);

        int total = tasks.size();
        int completed = 0;
        for (FeaturePlannerManager.Task t : tasks) {
            if (FeaturePlannerManager.Task.STATUS_DONE.equals(t.getStatus())) {
                completed++;
            }
        }

        tvProgressSummary.setText(completed + " of " + total + " Completed");

        if (tasks.isEmpty()) {
            layoutEmptyState.setVisibility(View.VISIBLE);
            rvTasks.setVisibility(View.GONE);
        } else {
            layoutEmptyState.setVisibility(View.GONE);
            rvTasks.setVisibility(View.VISIBLE);
        }
    }

    private static class TaskAdapter extends RecyclerView.Adapter<TaskAdapter.TaskViewHolder> {

        interface OnTaskChangeListener {
            void onTaskChanged();
        }

        private final Context context;
        private final String scId;
        private final List<FeaturePlannerManager.Task> tasks;
        private final OnTaskChangeListener listener;

        TaskAdapter(Context context, String scId, List<FeaturePlannerManager.Task> tasks, OnTaskChangeListener listener) {
            this.context = context;
            this.scId = scId;
            this.tasks = tasks;
            this.listener = listener;
        }

        void setTasks(List<FeaturePlannerManager.Task> newTasks) {
            this.tasks.clear();
            if (newTasks != null) {
                this.tasks.addAll(newTasks);
            }
            notifyDataSetChanged();
        }

        @NonNull
        @Override
        public TaskViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View view = LayoutInflater.from(context).inflate(R.layout.item_feature_planner_task, parent, false);
            return new TaskViewHolder(view);
        }

        @Override
        public void onBindViewHolder(@NonNull TaskViewHolder holder, int position) {
            FeaturePlannerManager.Task task = tasks.get(position);
            holder.tvTitle.setText(task.getTitle());

            String status = task.getStatus();

            if (FeaturePlannerManager.Task.STATUS_DONE.equals(status)) {
                holder.chipStatus.setText("DONE");
                holder.chipStatus.setChipBackgroundColor(ColorStateList.valueOf(ThemeUtils.getColor(context, R.attr.colorSurfaceContainerHigh)));
                holder.chipStatus.setTextColor(ThemeUtils.getColor(context, R.attr.colorOutline));
                holder.tvTitle.setPaintFlags(holder.tvTitle.getPaintFlags() | Paint.STRIKE_THRU_TEXT_FLAG);
                holder.tvTitle.setAlpha(0.5f);
            } else if (FeaturePlannerManager.Task.STATUS_WORKING_ON.equals(status)) {
                holder.chipStatus.setText("WORKING ON");
                holder.chipStatus.setChipBackgroundColor(ColorStateList.valueOf(ThemeUtils.getColor(context, R.attr.colorPrimaryContainer)));
                holder.chipStatus.setTextColor(ThemeUtils.getColor(context, R.attr.colorOnPrimaryContainer));
                holder.tvTitle.setPaintFlags(holder.tvTitle.getPaintFlags() & (~Paint.STRIKE_THRU_TEXT_FLAG));
                holder.tvTitle.setAlpha(1.0f);
            } else {
                holder.chipStatus.setText("TODO");
                holder.chipStatus.setChipBackgroundColor(ColorStateList.valueOf(ThemeUtils.getColor(context, R.attr.colorSurfaceContainerHighest)));
                holder.chipStatus.setTextColor(ThemeUtils.getColor(context, R.attr.colorOnSurfaceVariant));
                holder.tvTitle.setPaintFlags(holder.tvTitle.getPaintFlags() & (~Paint.STRIKE_THRU_TEXT_FLAG));
                holder.tvTitle.setAlpha(1.0f);
            }

            holder.chipStatus.setOnClickListener(v -> {
                if (FeaturePlannerManager.Task.STATUS_WORKING_ON.equals(task.getStatus())) {
                    HapticManager.vibrateAssistantDone();
                } else {
                    HapticManager.vibrateSwitch(v, true);
                }
                FeaturePlannerManager.cycleTaskStatus(scId, task.getId());
                if (listener != null) listener.onTaskChanged();
            });

            holder.btnDelete.setOnClickListener(v -> {
                HapticManager.vibrateStop(v);
                FeaturePlannerManager.deleteTask(scId, task.getId());
                if (listener != null) listener.onTaskChanged();
            });
        }

        @Override
        public int getItemCount() {
            return tasks.size();
        }

        static class TaskViewHolder extends RecyclerView.ViewHolder {
            final Chip chipStatus;
            final TextView tvTitle;
            final ImageButton btnDelete;

            TaskViewHolder(@NonNull View itemView) {
                super(itemView);
                chipStatus = itemView.findViewById(R.id.chip_status);
                tvTitle = itemView.findViewById(R.id.tv_task_title);
                btnDelete = itemView.findViewById(R.id.btn_delete_task);
            }
        }
    }
}
