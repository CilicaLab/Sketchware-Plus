package sketchware.plus.ai.mcp;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.IBinder;

import androidx.annotation.Nullable;
import androidx.core.app.NotificationCompat;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import sketchware.plus.R;

/**
 * Foreground Service keeping the Sketchware Plus AI Remote Bridge alive in background.
 */
public class McpService extends Service implements TunnelManager.Listener {

    public static final String ACTION_START = "sketchware.plus.ai.mcp.ACTION_START";
    public static final String ACTION_STOP = "sketchware.plus.ai.mcp.ACTION_STOP";
    public static final String ACTION_DISMISSED = "sketchware.plus.ai.mcp.ACTION_DISMISSED";
    public static final String EXTRA_SC_ID = "sc_id";
    public static final String EXTRA_PORT = "port";
    public static final String EXTRA_API_KEY = "api_key";

    private static final String CHANNEL_ID = "sketchware_mcp_server_channel";
    private static final int NOTIFICATION_ID = 8765;

    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private String activeScId;
    private int activePort = McpServer.DEFAULT_PORT;
    private long onlineStartTimeMs = 0L;

    @Override
    public void onCreate() {
        super.onCreate();
        ensureChannel();
        TunnelManager.getInstance().addListener(this);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && ACTION_STOP.equals(intent.getAction())) {
            onlineStartTimeMs = 0L;
            TunnelManager.getInstance().stop();
            McpServer.getInstance().stop();
            stopForeground(STOP_FOREGROUND_REMOVE);
            stopSelf();
            return START_NOT_STICKY;
        }

        if (intent != null && ACTION_DISMISSED.equals(intent.getAction())) {
            String publicUrl = TunnelManager.getInstance().getPublicMcpUrl();
            if (!publicUrl.isEmpty() || TunnelManager.getInstance().isRunning() || McpServer.getInstance().isRunning()) {
                updateNotification();
            }
            return START_NOT_STICKY;
        }

        android.content.SharedPreferences sp = getSharedPreferences("sw_mcp_service_state", MODE_PRIVATE);
        if (intent != null && intent.hasExtra(EXTRA_SC_ID)) {
            activeScId = intent.getStringExtra(EXTRA_SC_ID);
            activePort = intent.getIntExtra(EXTRA_PORT, McpServer.DEFAULT_PORT);
            String rawKey = intent.getStringExtra(EXTRA_API_KEY);
            String apiKey = rawKey != null ? rawKey : "";
            sp.edit().putString("sc_id", activeScId != null ? activeScId : "").putInt("port", activePort).putString("api_key", apiKey).apply();
        } else {
            activeScId = sp.getString("sc_id", McpServer.getInstance().getActiveScId());
            activePort = sp.getInt("port", McpServer.DEFAULT_PORT);
        }

        final String scId = activeScId;
        final int port = activePort;
        final String apiKey = sp.getString("api_key", McpServer.getInstance().getApiKey());

        Notification notification = buildNotification(scId);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE);
        } else {
            startForeground(NOTIFICATION_ID, notification);
        }

        executor.execute(() -> {
            try {
                McpServer.getInstance().init(getApplicationContext());
                McpServer.getInstance().start(scId, port, apiKey);
                TunnelManager.getInstance().start(this, port);
            } catch (Exception e) {
                TunnelManager.getInstance().stop();
                McpServer.getInstance().stop();
                stopForeground(STOP_FOREGROUND_REMOVE);
                stopSelf();
            }
        });

        return START_STICKY;
    }

    @Override
    public void onTaskRemoved(Intent rootIntent) {
        super.onTaskRemoved(rootIntent);
        TunnelManager.getInstance().stop();
        McpServer.getInstance().stop();
        stopForeground(STOP_FOREGROUND_REMOVE);
        stopSelf();
    }

    @Override
    public void onTimeout(int startId) {
        super.onTimeout(startId);
        TunnelManager.getInstance().stop();
        McpServer.getInstance().stop();
        stopForeground(STOP_FOREGROUND_REMOVE);
        stopSelf(startId);
    }

    @Override
    public void onTimeout(int startId, int fgsType) {
        super.onTimeout(startId, fgsType);
        onTimeout(startId);
    }

    @Override
    public void onDestroy() {
        TunnelManager.getInstance().removeListener(this);
        TunnelManager.getInstance().stop();
        McpServer.getInstance().stop();
        executor.shutdownNow();
        super.onDestroy();
    }

    @Override
    public void onTunnelStateChanged(boolean running, String statusText, String publicBaseUrl) {
        if (!running) {
            onlineStartTimeMs = 0L;
            McpServer.getInstance().stop();
            stopForeground(STOP_FOREGROUND_REMOVE);
            stopSelf();
        } else {
            if (onlineStartTimeMs == 0L && publicBaseUrl != null && !publicBaseUrl.isEmpty()) {
                onlineStartTimeMs = System.currentTimeMillis();
            }
            updateNotification();
        }
    }

    private void updateNotification() {
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (nm != null) {
            nm.notify(NOTIFICATION_ID, buildNotification(activeScId));
        }
    }

    @Nullable
    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    private void ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(
                    CHANNEL_ID,
                    "AI Remote Bridge (MCP)",
                    NotificationManager.IMPORTANCE_LOW
            );
            channel.setDescription("Keeps the AI Remote Bridge server running in background for Gemini, Claude, Cursor, & Windsurf.");
            NotificationManager nm = getSystemService(NotificationManager.class);
            if (nm != null) {
                nm.createNotificationChannel(channel);
            }
        }
    }

    private Notification buildNotification(String scId) {
        Intent openIntent = new Intent(this, McpManagerActivity.class);
        if (scId != null) openIntent.putExtra("sc_id", scId);
        openIntent.addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        int piFlags = PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE;
        PendingIntent contentPi = PendingIntent.getActivity(this, 0, openIntent, piFlags);

        Intent stopIntent = new Intent(this, McpService.class);
        stopIntent.setAction(ACTION_STOP);
        PendingIntent stopPi = PendingIntent.getService(this, 1, stopIntent, piFlags);

        Intent dismissIntent = new Intent(this, McpService.class);
        dismissIntent.setAction(ACTION_DISMISSED);
        PendingIntent dismissPi = PendingIntent.getService(this, 2, dismissIntent, piFlags);

        String publicUrl = TunnelManager.getInstance().getPublicMcpUrl();
        boolean isOnline = !publicUrl.isEmpty();
        boolean renewed = TunnelManager.getInstance().isDomainRenewed();

        if (isOnline) {
            if (onlineStartTimeMs == 0L) {
                onlineStartTimeMs = System.currentTimeMillis();
            }
        } else {
            onlineStartTimeMs = 0L;
        }

        String title = isOnline
                ? (renewed ? "AI Remote Bridge (New Endpoint URL)" : "AI Remote Bridge (Online)")
                : "AI Remote Bridge (Connecting...)";
        String contentText = isOnline ? publicUrl : "Establishing Secure Tunnel...";

        String bigText = isOnline
                ? (renewed ? "NEW Endpoint URL Generated:\n" + publicUrl + "\n\nTap to open manager & copy new config." : "Public Endpoint:\n" + publicUrl + "\n\nConnected & ready for Gemini, Claude, Cursor, or Windsurf.")
                : "Connecting secure tunnel for AI Remote Bridge...\nProject: " + (scId != null ? scId : "Global");

        NotificationCompat.Builder builder = new NotificationCompat.Builder(this, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_mcp_server)
                .setContentTitle(title)
                .setContentText(contentText)
                .setStyle(new NotificationCompat.BigTextStyle().bigText(bigText))
                .setOngoing(true)
                .setContentIntent(contentPi)
                .setDeleteIntent(dismissPi)
                .addAction(0, "Open Manager", contentPi)
                .addAction(0, "Stop Bridge", stopPi);

        if (isOnline && onlineStartTimeMs > 0L) {
            builder.setWhen(onlineStartTimeMs)
                    .setUsesChronometer(true)
                    .setShowWhen(true);
        }

        return builder.build();
    }
}