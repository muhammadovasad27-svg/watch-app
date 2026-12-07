package com.watchadb.app;

import android.accessibilityservice.AccessibilityService;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.view.KeyEvent;
import android.view.accessibility.AccessibilityEvent;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class KeyMonitorService extends AccessibilityService {

    public static final String PREFS_NAME = "watch_adb_prefs";
    public static final String KEY_PANIC_PATTERN = "panic_pattern";
    public static final String KEY_SPACE_PATTERN = "space_pattern";
    public static final String ACTION_KEY_PRESSED = "com.watchadb.app.KEY_PRESSED";
    public static final String EXTRA_KEY_CODE = "key_code";
    public static final String EXTRA_KEY_LABEL = "key_label";

    private static final long RESET_TIMEOUT_MS = 1500L;
    private static final int MAX_BUFFER_SIZE = 12;
    private static final int MAX_LIVE_LOG = 25;

    private static volatile KeyMonitorService instance;
    private static volatile boolean recordingMode = false;

    private static final List<Integer> keyBuffer = new ArrayList<>();
    private static final List<String> liveKeyLog = new ArrayList<>();
    private static long lastKeyTimeMs = 0L;

    public static boolean isEnabled() {
        return instance != null;
    }

    public static void setRecordingMode(boolean enabled) {
        recordingMode = enabled;
        clearBuffer();
    }

    public static synchronized void clearBuffer() {
        keyBuffer.clear();
        lastKeyTimeMs = 0L;
    }

    public static synchronized String getLiveKeyLog() {
        if (liveKeyLog.isEmpty()) {
            return "NO_KEYS_YET";
        }
        StringBuilder sb = new StringBuilder();
        for (String entry : liveKeyLog) {
            sb.append(entry).append("\n");
        }
        return sb.toString().trim();
    }

    public static void recordExternalKeyEvent(Context ctx, int keyCode) {
        processKey(ctx, keyCode);
    }

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        instance = this;
    }

    @Override
    protected boolean onKeyEvent(KeyEvent event) {
        if (event.getAction() == KeyEvent.ACTION_DOWN) {
            processKey(this, event.getKeyCode());
        }
        return false;
    }

    private static synchronized void processKey(Context ctx, int keyCode) {
        String label = formatKeyLabel(keyCode);
        String actionDesc = describeKeyAction(keyCode);
        String timeStr = new SimpleDateFormat("HH:mm:ss", Locale.US).format(new Date());

        liveKeyLog.add(timeStr + " | code=" + keyCode + " | " + label + " | " + actionDesc);
        if (liveKeyLog.size() > MAX_LIVE_LOG) {
            liveKeyLog.remove(0);
        }

        Intent broadcast = new Intent(ACTION_KEY_PRESSED);
        broadcast.putExtra(EXTRA_KEY_CODE, keyCode);
        broadcast.putExtra(EXTRA_KEY_LABEL, label);
        ctx.sendBroadcast(broadcast);

        if (recordingMode) {
            return;
        }

        long now = System.currentTimeMillis();
        if (now - lastKeyTimeMs > RESET_TIMEOUT_MS) {
            keyBuffer.clear();
        }
        lastKeyTimeMs = now;

        keyBuffer.add(keyCode);
        if (keyBuffer.size() > MAX_BUFFER_SIZE) {
            keyBuffer.remove(0);
        }

        String panicPattern = getSavedPattern(ctx, KEY_PANIC_PATTERN);
        if (matchesTail(panicPattern)) {
            keyBuffer.clear();
            final Context appCtx = ctx.getApplicationContext();
            new Thread(new Runnable() {
                @Override
                public void run() {
                    new CommandProcessor(appCtx).execute("PANIC");
                }
            }).start();
            return;
        }

        String spacePattern = getSavedPattern(ctx, KEY_SPACE_PATTERN);
        if (matchesTail(spacePattern)) {
            keyBuffer.clear();
            final Context appCtx = ctx.getApplicationContext();
            new Thread(new Runnable() {
                @Override
                public void run() {
                    new CommandProcessor(appCtx).execute("OPEN_SPACE");
                }
            }).start();
        }
    }

    private static boolean matchesTail(String savedPattern) {
        if (savedPattern == null || savedPattern.isEmpty()) {
            return false;
        }
        String[] targetParts = savedPattern.split(",");
        if (targetParts.length < 3 || keyBuffer.size() < targetParts.length) {
            return false;
        }
        int offset = keyBuffer.size() - targetParts.length;
        for (int i = 0; i < targetParts.length; i++) {
            try {
                int expected = Integer.parseInt(targetParts[i].trim());
                if (keyBuffer.get(offset + i) != expected) {
                    return false;
                }
            } catch (NumberFormatException e) {
                return false;
            }
        }
        return true;
    }

    public static String getSavedPattern(Context ctx, String key) {
        SharedPreferences prefs = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        return prefs.getString(key, "");
    }

    public static String formatKeyLabel(int keyCode) {
        switch (keyCode) {
            case KeyEvent.KEYCODE_VOLUME_UP:
                return "VOL_UP";
            case KeyEvent.KEYCODE_VOLUME_DOWN:
                return "VOL_DOWN";
            case KeyEvent.KEYCODE_BACK:
                return "BACK";
            case KeyEvent.KEYCODE_HOME:
                return "HOME";
            case KeyEvent.KEYCODE_POWER:
                return "POWER";
            case KeyEvent.KEYCODE_MENU:
                return "MENU";
            case KeyEvent.KEYCODE_DPAD_UP:
                return "UP";
            case KeyEvent.KEYCODE_DPAD_DOWN:
                return "DOWN";
            case KeyEvent.KEYCODE_DPAD_CENTER:
                return "CENTER";
            case KeyEvent.KEYCODE_ENTER:
                return "ENTER";
            case KeyEvent.KEYCODE_CAMERA:
                return "CAMERA";
            case KeyEvent.KEYCODE_STEM_PRIMARY:
                return "STEM_MAIN";
            case KeyEvent.KEYCODE_STEM_1:
                return "STEM_1";
            case KeyEvent.KEYCODE_STEM_2:
                return "STEM_2";
            case KeyEvent.KEYCODE_STEM_3:
                return "STEM_3";
            default:
                return KeyEvent.keyCodeToString(keyCode).replace("KEYCODE_", "");
        }
    }

    public static String describeKeyAction(int keyCode) {
        switch (keyCode) {
            case KeyEvent.KEYCODE_VOLUME_UP:
                return "Громкость + / Прокрутка вверх";
            case KeyEvent.KEYCODE_VOLUME_DOWN:
                return "Громкость - / Прокрутка вниз";
            case KeyEvent.KEYCODE_BACK:
                return "Назад (системная кнопка)";
            case KeyEvent.KEYCODE_HOME:
                return "Домой (главный экран)";
            case KeyEvent.KEYCODE_POWER:
                return "Питание / Блокировка";
            case KeyEvent.KEYCODE_MENU:
                return "Меню";
            case KeyEvent.KEYCODE_DPAD_UP:
                return "Колесико / Крестовина вверх";
            case KeyEvent.KEYCODE_DPAD_DOWN:
                return "Колесико / Крестовина вниз";
            case KeyEvent.KEYCODE_DPAD_CENTER:
            case KeyEvent.KEYCODE_ENTER:
                return "Нажатие / Подтверждение";
            case KeyEvent.KEYCODE_CAMERA:
                return "Кнопка камеры / Быстрое действие";
            case KeyEvent.KEYCODE_STEM_PRIMARY:
            case KeyEvent.KEYCODE_STEM_1:
            case KeyEvent.KEYCODE_STEM_2:
            case KeyEvent.KEYCODE_STEM_3:
                return "Боковая кнопка / Коронка часов";
            default:
                return "Системная клавиша #" + keyCode;
        }
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
    }

    @Override
    public void onInterrupt() {
    }

    @Override
    public void onDestroy() {
        instance = null;
        super.onDestroy();
    }
}
