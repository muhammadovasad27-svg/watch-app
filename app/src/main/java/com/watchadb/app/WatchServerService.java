package com.watchadb.app;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.net.wifi.WifiManager;
import android.os.IBinder;
import android.os.PowerManager;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class WatchServerService extends Service {

    public static final int PORT = 8888;
    public static final String END_MARKER = "<<END>>";
    public static final String ACTION_STATUS_CHANGED = "com.watchadb.app.STATUS_CHANGED";

    private static final String CHANNEL_ID = "watch_adb_channel";
    private static final int NOTIFICATION_ID = 101;

    private static volatile boolean running = false;

    private ServerSocket serverSocket;
    private Thread acceptThread;
    private ExecutorService clientPool;
    private CommandProcessor commandProcessor;
    private PowerManager.WakeLock wakeLock;
    private WifiManager.WifiLock wifiLock;

    public static boolean isRunning() {
        return running;
    }

    @Override
    public void onCreate() {
        super.onCreate();
        commandProcessor = new CommandProcessor(this);
        clientPool = Executors.newCachedThreadPool();

        PowerManager pm = (PowerManager) getSystemService(Context.POWER_SERVICE);
        if (pm != null) {
            wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "WatchADB::ServerWakeLock");
            wakeLock.acquire();
        }

        WifiManager wm = (WifiManager) getApplicationContext().getSystemService(Context.WIFI_SERVICE);
        if (wm != null) {
            wifiLock = wm.createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, "WatchADB::WifiLock");
            wifiLock.acquire();
        }
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        createNotificationChannel();
        Notification notification = new Notification.Builder(this, CHANNEL_ID)
                .setContentTitle("WatchADB")
                .setContentText("TCP-сервер активен на порту " + PORT)
                .setSmallIcon(android.R.drawable.stat_sys_data_bluetooth)
                .setOngoing(true)
                .build();

        startForeground(NOTIFICATION_ID, notification);

        if (!running) {
            running = true;
            sendBroadcast(new Intent(ACTION_STATUS_CHANGED));
            startServer();
        }
        return START_STICKY;
    }

    private void createNotificationChannel() {
        NotificationChannel channel = new NotificationChannel(
                CHANNEL_ID,
                "WatchADB Server",
                NotificationManager.IMPORTANCE_LOW
        );
        NotificationManager nm = getSystemService(NotificationManager.class);
        if (nm != null) {
            nm.createNotificationChannel(channel);
        }
    }

    private void startServer() {
        acceptThread = new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    serverSocket = new ServerSocket(PORT);
                    serverSocket.setReuseAddress(true);

                    while (running) {
                        final Socket client = serverSocket.accept();
                        clientPool.execute(new Runnable() {
                            @Override
                            public void run() {
                                handleClient(client);
                            }
                        });
                    }
                } catch (IOException ignored) {
                }
            }
        });
        acceptThread.start();
    }

    private void handleClient(Socket client) {
        try (
                Socket socket = client;
                BufferedReader reader = new BufferedReader(
                        new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
                BufferedWriter writer = new BufferedWriter(
                        new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8))
        ) {
            String line;
            while (running && (line = reader.readLine()) != null) {
                String response = commandProcessor.execute(line);
                writer.write(response);
                writer.write("\n" + END_MARKER + "\n");
                writer.flush();
            }
        } catch (IOException ignored) {
        }
    }

    @Override
    public void onDestroy() {
        running = false;
        sendBroadcast(new Intent(ACTION_STATUS_CHANGED));

        if (serverSocket != null) {
            try {
                serverSocket.close();
            } catch (IOException ignored) {
            }
        }
        if (clientPool != null) {
            clientPool.shutdownNow();
        }
        if (wakeLock != null && wakeLock.isHeld()) {
            wakeLock.release();
        }
        if (wifiLock != null && wifiLock.isHeld()) {
            wifiLock.release();
        }
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
