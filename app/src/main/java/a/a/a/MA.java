package a.a.a;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import sketchware.plus.R;

import java.lang.ref.WeakReference;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicBoolean;

public abstract class MA {

    private static final ExecutorService EXECUTOR = Executors.newCachedThreadPool();
    private static final Handler MAIN_HANDLER = new Handler(Looper.getMainLooper());

    public enum Status {
        PENDING,
        RUNNING,
        FINISHED
    }

    public Context a;
    private final WeakReference<Context> contextRef;
    private final AtomicBoolean isCancelled = new AtomicBoolean(false);
    private volatile Status status = Status.PENDING;
    private Future<?> future;

    public MA(Context var1) {
        a = var1;
        contextRef = new WeakReference<>(var1);
    }

    public Context getContext() {
        return contextRef.get();
    }

    public boolean isCancelled() {
        return isCancelled.get();
    }

    public boolean cancel(boolean mayInterruptIfRunning) {
        isCancelled.set(true);
        if (future != null) {
            return future.cancel(mayInterruptIfRunning);
        }
        return true;
    }

    public Status getStatus() {
        return status;
    }

    public void onPreExecute() {
    }

    public void onProgressUpdate(String... values) {
    }

    public void onCancelled() {
    }

    public final void publishProgress(String... values) {
        if (!isCancelled.get()) {
            MAIN_HANDLER.post(() -> onProgressUpdate(values));
        }
    }

    public void execute() {
        execute((Void[]) null);
    }

    public void execute(Void... params) {
        status = Status.RUNNING;
        onPreExecute();
        future = EXECUTOR.submit(() -> {
            String result = "";
            try {
                if (!isCancelled.get()) {
                    b();
                }
            } catch (Exception e) {
                Log.e("MA", e.getMessage(), e);
                if (e instanceof By) {
                    result = e.getMessage();
                } else {
                    Context context = getContext();
                    if (context != null) {
                        result = context.getString(R.string.common_error_an_error_occurred) + "[" + e.getMessage() + "]";
                    } else {
                        result = "[" + e.getMessage() + "]";
                    }
                }
            }

            final String finalResult = result;
            MAIN_HANDLER.post(() -> {
                status = Status.FINISHED;
                if (isCancelled.get()) {
                    onCancelled();
                    return;
                }
                Context context = getContext();
                if (context == null) return;

                if (finalResult.isEmpty()) {
                    a();
                } else {
                    a(finalResult);
                    bB.b(context, finalResult, 1).show();
                }
            });
        });
    }

    public abstract void a();

    public abstract void a(String var1);

    public abstract void b() throws By;
}
