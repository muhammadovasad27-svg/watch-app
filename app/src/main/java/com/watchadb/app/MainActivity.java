package com.watchadb.app;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.os.Bundle;
import android.provider.Settings;
import android.view.KeyEvent;
import android.view.View;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.EditText;
import android.widget.GridLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Enumeration;
import java.util.List;

public class MainActivity extends Activity {

    public static final String ACTION_PANIC_RESET = "com.watchadb.app.PANIC_RESET";
    public static final String ACTION_OPEN_SECOND_SPACE = "com.watchadb.app.OPEN_SECOND_SPACE";
    public static final String EXTRA_MODE = "extra_mode";
    public static final String MODE_PANIC = "panic";
    public static final String MODE_SECOND_SPACE = "second_space";

    private static final String PIN_WEBVIEW = "1234";
    private static final String PIN_SETTINGS = "0000";
    private static final String TARGET_URL = "https://chatgpt.com";
    private static final String KEY_SPACE_NOTE = "space_note";

    private static final int REQ_STORAGE = 1001;
    private static final int MAX_LOG_ITEMS = 6;
    private static final int MIN_PATTERN_LEN = 3;
    private static final int MAX_PATTERN_LEN = 6;

    private static final String[] CALC_BUTTONS = {
            "7", "8", "9", "/",
            "4", "5", "6", "*",
            "1", "2", "3", "-",
            "C", "0", "=", "+"
    };

    private LinearLayout layoutCalculator;
    private ScrollView layoutSecondSpace;
    private LinearLayout layoutWebView;
    private ScrollView layoutSettings;

    private TextView tvCalcDisplay;
    private EditText etSpaceNotes;
    private WebView webView;

    private TextView tvStatus;
    private TextView tvIpPort;
    private TextView tvKeyMonitor;
    private TextView tvSpacePatternInfo;
    private TextView tvPatternInfo;
    private Button btnToggleServer;
    private Button btnRecordSpacePattern;
    private Button btnRecordPattern;
    private Button btnSavePattern;
    private Button btnStoragePerm;
    private Button btnAccessibilityPerm;

    private String currentInput = "0";
    private double firstOperand = 0;
    private String pendingOp = "";
    private boolean resetOnNextDigit = false;

    private final List<String> keyHistory = new ArrayList<>();
    private final List<Integer> recordedCodes = new ArrayList<>();
    private String recordTarget = ""; // "panic" или "space"

    private final BroadcastReceiver statusReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            updateSettingsUi();
        }
    };

    private final BroadcastReceiver keyReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            int code = intent.getIntExtra(KeyMonitorService.EXTRA_KEY_CODE, -1);
            String label = intent.getStringExtra(KeyMonitorService.EXTRA_KEY_LABEL);
            if (code != -1 && label != null) {
                onKeyCaptured(code, label);
            }
        }
    };

    private final BroadcastReceiver panicReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            switchToCalculatorMode();
        }
    };

    private final BroadcastReceiver spaceReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            openSecondSpaceMode();
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        layoutCalculator = findViewById(R.id.layoutCalculator);
        layoutSecondSpace = findViewById(R.id.layoutSecondSpace);
        layoutWebView = findViewById(R.id.layoutWebView);
        layoutSettings = findViewById(R.id.layoutSettings);

        tvCalcDisplay = findViewById(R.id.tvCalcDisplay);
        etSpaceNotes = findViewById(R.id.etSpaceNotes);
        webView = findViewById(R.id.webView);

        tvStatus = findViewById(R.id.tvStatus);
        tvIpPort = findViewById(R.id.tvIpPort);
        tvKeyMonitor = findViewById(R.id.tvKeyMonitor);
        tvSpacePatternInfo = findViewById(R.id.tvSpacePatternInfo);
        tvPatternInfo = findViewById(R.id.tvPatternInfo);
        btnToggleServer = findViewById(R.id.btnToggleServer);
        btnRecordSpacePattern = findViewById(R.id.btnRecordSpacePattern);
        btnRecordPattern = findViewById(R.id.btnRecordPattern);
        btnSavePattern = findViewById(R.id.btnSavePattern);
        btnStoragePerm = findViewById(R.id.btnStoragePerm);
        btnAccessibilityPerm = findViewById(R.id.btnAccessibilityPerm);

        setupCalculatorGrid();
        setupSecondSpace();
        setupWebView();
        setupSettingsButtons();

        startForegroundService(new Intent(this, WifiCommandService.class));
        handleIntentMode(getIntent());
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleIntentMode(intent);
    }

    private void handleIntentMode(Intent intent) {
        if (intent == null) return;
        String mode = intent.getStringExtra(EXTRA_MODE);
        if (MODE_PANIC.equals(mode)) {
            switchToCalculatorMode();
        } else if (MODE_SECOND_SPACE.equals(mode)) {
            openSecondSpaceMode();
        }
    }

    private void setupCalculatorGrid() {
        GridLayout grid = findViewById(R.id.calcGrid);
        for (int i = 0; i < CALC_BUTTONS.length; i++) {
            final String label = CALC_BUTTONS[i];
            Button btn = new Button(this);
            btn.setText(label);
            btn.setTextSize(16f);
            btn.setTextColor(Color.WHITE);
            btn.setBackgroundColor(isOperator(label)
                    ? Color.parseColor("#FF9800")
                    : Color.parseColor("#262626"));

            GridLayout.LayoutParams params = new GridLayout.LayoutParams();
            params.width = 0;
            params.height = 0;
            params.columnSpec = GridLayout.spec(i % 4, 1f);
            params.rowSpec = GridLayout.spec(i / 4, 1f);
            params.setMargins(2, 2, 2, 2);
            btn.setLayoutParams(params);

            btn.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    onCalcButtonPressed(label);
                }
            });
            grid.addView(btn);
        }
    }

    private boolean isOperator(String s) {
        return "/".equals(s) || "*".equals(s) || "-".equals(s) || "+".equals(s) || "=".equals(s);
    }

    private void onCalcButtonPressed(String key) {
        if ("C".equals(key)) {
            resetCalculatorState();
        } else if ("0123456789".contains(key)) {
            if (resetOnNextDigit || "0".equals(currentInput)) {
                currentInput = key;
                resetOnNextDigit = false;
            } else {
                currentInput += key;
            }
        } else if ("=".equals(key)) {
            if (pendingOp.isEmpty() && PIN_WEBVIEW.equals(currentInput)) {
                resetCalculatorState();
                openWebViewMode();
                return;
            }
            if (pendingOp.isEmpty() && PIN_SETTINGS.equals(currentInput)) {
                resetCalculatorState();
                openSettingsMode();
                return;
            }
            if (!pendingOp.isEmpty()) {
                double second = Double.parseDouble(currentInput);
                double res = calculate(firstOperand, second, pendingOp);
                currentInput = formatNumber(res);
                pendingOp = "";
                resetOnNextDigit = true;
            }
        } else {
            firstOperand = Double.parseDouble(currentInput);
            pendingOp = key;
            resetOnNextDigit = true;
        }
        tvCalcDisplay.setText(currentInput);
    }

    private void resetCalculatorState() {
        currentInput = "0";
        firstOperand = 0;
        pendingOp = "";
        resetOnNextDigit = false;
        tvCalcDisplay.setText(currentInput);
    }

    private double calculate(double a, double b, String op) {
        switch (op) {
            case "+":
                return a + b;
            case "-":
                return a - b;
            case "*":
                return a * b;
            case "/":
                return b == 0 ? 0 : a / b;
            default:
                return b;
        }
    }

    private String formatNumber(double value) {
        if (value == (long) value) {
            return String.valueOf((long) value);
        }
        return String.valueOf(value);
    }

    private void setupSecondSpace() {
        SharedPreferences prefs = getSharedPreferences(KeyMonitorService.PREFS_NAME, MODE_PRIVATE);
        etSpaceNotes.setText(prefs.getString(KEY_SPACE_NOTE, ""));

        findViewById(R.id.btnSpaceBrowser).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openWebViewMode();
            }
        });

        findViewById(R.id.btnSpaceSaveNote).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                getSharedPreferences(KeyMonitorService.PREFS_NAME, MODE_PRIVATE)
                        .edit()
                        .putString(KEY_SPACE_NOTE, etSpaceNotes.getText().toString())
                        .apply();
                Toast.makeText(MainActivity.this, "Заметка сохранена", Toast.LENGTH_SHORT).show();
            }
        });

        findViewById(R.id.btnSpaceSettings).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openSettingsMode();
            }
        });

        findViewById(R.id.btnSpaceExit).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                switchToCalculatorMode();
            }
        });
    }

    @SuppressLint("SetJavaScriptEnabled")
    private void setupWebView() {
        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        webView.setWebViewClient(new WebViewClient());

        findViewById(R.id.btnWebBack).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                switchToCalculatorMode();
            }
        });
    }

    private void openSecondSpaceMode() {
        layoutCalculator.setVisibility(View.GONE);
        layoutWebView.setVisibility(View.GONE);
        layoutSettings.setVisibility(View.GONE);
        layoutSecondSpace.setVisibility(View.VISIBLE);
    }

    private void openWebViewMode() {
        layoutCalculator.setVisibility(View.GONE);
        layoutSecondSpace.setVisibility(View.GONE);
        layoutSettings.setVisibility(View.GONE);
        layoutWebView.setVisibility(View.VISIBLE);
        webView.loadUrl(TARGET_URL);
    }

    private void openSettingsMode() {
        layoutCalculator.setVisibility(View.GONE);
        layoutSecondSpace.setVisibility(View.GONE);
        layoutWebView.setVisibility(View.GONE);
        layoutSettings.setVisibility(View.VISIBLE);
        updateSettingsUi();
        updatePatternUi();
    }

    private void switchToCalculatorMode() {
        webView.stopLoading();
        webView.loadUrl("about:blank");
        layoutSecondSpace.setVisibility(View.GONE);
        layoutWebView.setVisibility(View.GONE);
        layoutSettings.setVisibility(View.GONE);
        layoutCalculator.setVisibility(View.VISIBLE);
        resetCalculatorState();
    }

    private void setupSettingsButtons() {
        btnToggleServer.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Intent serviceIntent = new Intent(MainActivity.this, WifiCommandService.class);
                if (WifiCommandService.isRunning()) {
                    stopService(serviceIntent);
                } else {
                    startForegroundService(serviceIntent);
                }
                tvStatus.postDelayed(new Runnable() {
                    @Override
                    public void run() {
                        updateSettingsUi();
                    }
                }, 250);
            }
        });

        btnRecordSpacePattern.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                toggleRecording("space");
            }
        });

        btnRecordPattern.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                toggleRecording("panic");
            }
        });

        btnSavePattern.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (recordTarget.isEmpty()) {
                    Toast.makeText(MainActivity.this, "Сначала выберите запись паттерна", Toast.LENGTH_SHORT).show();
                    return;
                }
                if (recordedCodes.size() < MIN_PATTERN_LEN) {
                    Toast.makeText(MainActivity.this,
                            "Нужно минимум " + MIN_PATTERN_LEN + " нажатия", Toast.LENGTH_SHORT).show();
                    return;
                }
                StringBuilder sb = new StringBuilder();
                for (int i = 0; i < recordedCodes.size(); i++) {
                    if (i > 0) sb.append(",");
                    sb.append(recordedCodes.get(i));
                }
                String prefKey = "space".equals(recordTarget)
                        ? KeyMonitorService.KEY_SPACE_PATTERN
                        : KeyMonitorService.KEY_PANIC_PATTERN;

                getSharedPreferences(KeyMonitorService.PREFS_NAME, MODE_PRIVATE)
                        .edit()
                        .putString(prefKey, sb.toString())
                        .apply();

                recordTarget = "";
                KeyMonitorService.setRecordingMode(false);
                Toast.makeText(MainActivity.this, "Паттерн сохранен", Toast.LENGTH_SHORT).show();
                updatePatternUi();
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
                startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
            }
        });

        findViewById(R.id.btnSettingsBack).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                switchToCalculatorMode();
            }
        });
    }

    private void toggleRecording(String target) {
        if (target.equals(recordTarget)) {
            recordTarget = "";
            KeyMonitorService.setRecordingMode(false);
        } else {
            recordTarget = target;
            recordedCodes.clear();
            KeyMonitorService.setRecordingMode(true);
            Toast.makeText(this, "Нажмите 3-6 кнопок", Toast.LENGTH_SHORT).show();
        }
        updatePatternUi();
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (!KeyMonitorService.isEnabled()) {
            KeyMonitorService.recordExternalKeyEvent(this, keyCode);
        }
        return super.onKeyDown(keyCode, event);
    }

    private void onKeyCaptured(int keyCode, String label) {
        keyHistory.add(keyCode + " (" + label + ")");
        if (keyHistory.size() > MAX_LOG_ITEMS) {
            keyHistory.remove(0);
        }

        StringBuilder log = new StringBuilder("Нажато: ");
        for (int i = 0; i < keyHistory.size(); i++) {
            if (i > 0) log.append(" -> ");
            log.append(keyHistory.get(i));
        }
        tvKeyMonitor.setText(log.toString());

        if (!recordTarget.isEmpty() && recordedCodes.size() < MAX_PATTERN_LEN) {
            recordedCodes.add(keyCode);
            updatePatternUi();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        registerReceiver(statusReceiver, new IntentFilter(WifiCommandService.ACTION_STATUS_CHANGED));
        registerReceiver(keyReceiver, new IntentFilter(KeyMonitorService.ACTION_KEY_PRESSED));
        registerReceiver(panicReceiver, new IntentFilter(ACTION_PANIC_RESET));
        registerReceiver(spaceReceiver, new IntentFilter(ACTION_OPEN_SECOND_SPACE));
        updateSettingsUi();
        updatePatternUi();
    }

    @Override
    protected void onPause() {
        super.onPause();
        unregisterReceiver(statusReceiver);
        unregisterReceiver(keyReceiver);
        unregisterReceiver(panicReceiver);
        unregisterReceiver(spaceReceiver);
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        updateSettingsUi();
    }

    private void updateSettingsUi() {
        boolean running = WifiCommandService.isRunning();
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

        tvIpPort.setText(getLocalIpAddress() + ":" + WifiCommandService.PORT);

        if (hasStoragePermission()) {
            btnStoragePerm.setText("Память: OK");
            btnStoragePerm.setBackgroundColor(Color.parseColor("#2E7D32"));
        } else {
            btnStoragePerm.setText("Доступ к памяти");
            btnStoragePerm.setBackgroundColor(Color.parseColor("#333333"));
        }

        if (KeyMonitorService.isEnabled()) {
            btnAccessibilityPerm.setText("Спец. возм.: OK");
            btnAccessibilityPerm.setBackgroundColor(Color.parseColor("#2E7D32"));
        } else {
            btnAccessibilityPerm.setText("Спец. возможности");
            btnAccessibilityPerm.setBackgroundColor(Color.parseColor("#333333"));
        }
    }

    private void updatePatternUi() {
        StringBuilder rec = new StringBuilder();
        for (int i = 0; i < recordedCodes.size(); i++) {
            if (i > 0) rec.append(",");
            rec.append(recordedCodes.get(i));
        }

        if ("space".equals(recordTarget)) {
            btnRecordSpacePattern.setText("Отмена записи Space");
            btnRecordSpacePattern.setBackgroundColor(Color.parseColor("#F57C00"));
            tvSpacePatternInfo.setText("Запись Space (" + recordedCodes.size() + "/" + MAX_PATTERN_LEN + "): " + rec);
            tvSpacePatternInfo.setTextColor(Color.parseColor("#FFD54F"));
        } else {
            btnRecordSpacePattern.setText("Записать паттерн 2-го простр.");
            btnRecordSpacePattern.setBackgroundColor(Color.parseColor("#1565C0"));
            String savedSpace = KeyMonitorService.getSavedPattern(this, KeyMonitorService.KEY_SPACE_PATTERN);
            tvSpacePatternInfo.setText(savedSpace.isEmpty() ? "2-е простр.: не задан" : "2-е простр.: " + savedSpace);
            tvSpacePatternInfo.setTextColor(Color.parseColor("#64B5F6"));
        }

        if ("panic".equals(recordTarget)) {
            btnRecordPattern.setText("Отмена записи PANIC");
            btnRecordPattern.setBackgroundColor(Color.parseColor("#F57C00"));
            tvPatternInfo.setText("Запись PANIC (" + recordedCodes.size() + "/" + MAX_PATTERN_LEN + "): " + rec);
            tvPatternInfo.setTextColor(Color.parseColor("#FFD54F"));
        } else {
            btnRecordPattern.setText("Записать PANIC паттерн");
            btnRecordPattern.setBackgroundColor(Color.parseColor("#455A64"));
            String savedPanic = KeyMonitorService.getSavedPattern(this, KeyMonitorService.KEY_PANIC_PATTERN);
            tvPatternInfo.setText(savedPanic.isEmpty() ? "PANIC: не задан" : "PANIC: " + savedPanic);
            tvPatternInfo.setTextColor(Color.parseColor("#80CBC4"));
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
