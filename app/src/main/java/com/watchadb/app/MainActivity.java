package com.watchadb.app;

import android.Manifest;
import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.os.Bundle;
import android.provider.Settings;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;

import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.util.Collections;
import java.util.Enumeration;

public class MainActivity extends Activity {

    private static final int REQ_STORAGE = 1001;

    private TextView tvStatus;
    private TextView tvIpPort;
    private Button btnToggleServer;
    private Button btnStoragePerm;
    private Button btnAccessibilityPerm;

    private final BroadcastReceiver statusReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            updateUi();
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        tvStatus = findViewById(R.id.tvStatus);
        tvIpPort = findViewById(R.id.tvIpPort);
        btnToggleServer = findViewById(R.id.btnToggleServer);
        btnStoragePerm = findViewById(R.id.btnStoragePerm);
        btnAccessibilityPerm = findViewById(R.id.btnAccessibilityPerm);

        btnToggleServer.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Intent serviceIntent = new Intent(MainActivity.this, WatchServerService.class);
                if (WatchServerService.isRunning()) {
                    stopService(serviceIntent);
                } else {
                    startForegroundService(serviceIntent);
                }
                tvStatus.postDelayed(new Runnable() {
                    @Override
                    public void run() {
                        updateUi();
                    }
                }, 250);
            }
        });

        btnStoragePerm.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (hasStoragePermission()) {
                    Toast.makeText(MainActivity.this, "Память уже разрешена", Toast.LENGTH_SHORT).show();
                } else {
                    requestPermissions(new String[]{
                            Manifest.permission.READ_EXTERNAL_STORAGE,
                            Manifest.permission.WRITE_EXTERNAL_STORAGE
                    }, REQ_STORAGE);
                }
            }
        });

        btnAccessibilityPerm.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Intent intent = new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS);
                startActivity(intent);
            }
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        registerReceiver(statusReceiver, new IntentFilter(WatchServerService.ACTION_STATUS_CHANGED));
        updateUi();
    }

    @Override
    protected void onPause() {
        super.onPause();
        unregisterReceiver(statusReceiver);
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        updateUi();
    }

    private void updateUi() {
        boolean running = WatchServerService.isRunning();
        if (running) {
            tvStatus.setText("Статус: Запущен");
            tvStatus.setTextColor(Color.parseColor("#00E676"));
            btnToggleServer.setText("Остановить сервер");
            btnToggleServer.setBackgroundColor(Color.parseColor("#D32F2F"));
        } else {
            tvStatus.setText("Статус: Остановлен");
            tvStatus.setTextColor(Color.parseColor("#FF5252"));
            btnToggleServer.setText("Запустить сервер");
            btnToggleServer.setBackgroundColor(Color.parseColor("#1E88E5"));
        }

        tvIpPort.setText(getLocalIpAddress() + ":" + WatchServerService.PORT);

        if (hasStoragePermission()) {
            btnStoragePerm.setText("Память: OK");
            btnStoragePerm.setBackgroundColor(Color.parseColor("#2E7D32"));
        } else {
            btnStoragePerm.setText("Доступ к памяти");
            btnStoragePerm.setBackgroundColor(Color.parseColor("#333333"));
        }

        if (WatchAccessibilityService.isEnabled()) {
            btnAccessibilityPerm.setText("Спец. возм.: OK");
            btnAccessibilityPerm.setBackgroundColor(Color.parseColor("#2E7D32"));
        } else {
            btnAccessibilityPerm.setText("Спец. возможности");
            btnAccessibilityPerm.setBackgroundColor(Color.parseColor("#333333"));
        }
    }

    private boolean hasStoragePermission() {
        return checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
                && checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED;
    }

    private String getLocalIpAddress() {
        try {
            Enumeration<NetworkInterface> interfaces = NetworkInterface.getNetworkInterfaces();
            for (NetworkInterface nif : Collections.list(interfaces)) {
                if (!nif.isUp() || nif.isLoopback()) {
                    continue;
                }
                for (InetAddress addr : Collections.list(nif.getInetAddresses())) {
                    if (!addr.isLoopbackAddress() && addr instanceof Inet4Address) {
                        return addr.getHostAddress();
                    }
                }
            }
        } catch (Exception ignored) {
        }
        return "0.0.0.0";
    }
}
