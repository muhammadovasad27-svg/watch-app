package com.watchadb.app;

import android.app.ActivityManager;
import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.media.MediaScannerConnection;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Environment;
import android.os.StatFs;
import android.provider.MediaStore;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

public class CommandProcessor {

    private static final long ONE_HOUR_MS = 60L * 60L * 1000L;

    private static final Set<String> ALLOWED_SHELL_COMMANDS = new HashSet<>(Arrays.asList(
            "ls", "pwd", "id", "whoami", "uname", "date", "uptime",
            "df", "du", "ps", "top", "getprop", "dumpsys", "pm",
            "am", "cat", "grep", "echo", "ip", "ifconfig", "netstat",
            "ping", "logcat", "stat", "wc", "head", "tail"
    ));

    private final Context context;

    public CommandProcessor(Context context) {
        this.context = context.getApplicationContext();
    }

    public String execute(String rawCommand) {
        if (rawCommand == null) {
            return "ERROR: Empty command";
        }
        String trimmed = rawCommand.trim();
        if (trimmed.isEmpty()) {
            return "ERROR: Empty command";
        }

        String[] parts = trimmed.split("\\s+", 2);
        String cmd = parts[0].toUpperCase(Locale.US);
        String arg = parts.length > 1 ? parts[1].trim() : "";

        switch (cmd) {
            case "PING":
                return "PONG_WATCH_ONLINE";
            case "INFO":
                return getDeviceInfo();
            case "SHELL":
                return runShellCommand(arg);
            case "APPS":
                return listInstalledApps();
            case "LAUNCH":
                return launchApp(arg);
            case "CLEAN_RECENT":
                return cleanRecentMedia();
            case "PANIC":
                return executePanic();
            case "OPEN_SPACE":
                return openSecondSpace();
            case "KEY_INFO":
                return getHardwareKeyInfo();
            case "KEY_LIVE":
                return KeyMonitorService.getLiveKeyLog();
            case "SET_SPACE_PATTERN":
                return savePattern(KeyMonitorService.KEY_SPACE_PATTERN, arg);
            case "SET_PANIC_PATTERN":
                return savePattern(KeyMonitorService.KEY_PANIC_PATTERN, arg);
            default:
                return "ERROR: Unknown command '" + cmd + "'";
        }
    }

    private String savePattern(String prefKey, String pattern) {
        if (pattern.isEmpty() || !pattern.matches("\\d+(,\\d+){2,5}")) {
            return "ERROR: Format must be 3-6 comma-separated codes, e.g. 24,25,24";
        }
        context.getSharedPreferences(KeyMonitorService.PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(prefKey, pattern)
                .apply();
        return "PATTERN_SAVED: " + prefKey + " = " + pattern;
    }

    private String getHardwareKeyInfo() {
        StringBuilder sb = new StringBuilder();
        sb.append("Accessibility active: ").append(KeyMonitorService.isEnabled()).append("\n");
        sb.append("Saved Space Pattern: ")
                .append(KeyMonitorService.getSavedPattern(context, KeyMonitorService.KEY_SPACE_PATTERN))
                .append("\n");
        sb.append("Saved Panic Pattern: ")
                .append(KeyMonitorService.getSavedPattern(context, KeyMonitorService.KEY_PANIC_PATTERN))
                .append("\n\n--- Hardware Keylayouts (/system/usr/keylayout) ---\n");

        File klDir = new File("/system/usr/keylayout");
        File[] files = klDir.listFiles();
        if (files != null) {
            for (File f : files) {
                if (f.getName().endsWith(".kl")) {
                    sb.append("[").append(f.getName()).append("]\n");
                    try (BufferedReader br = new BufferedReader(new FileReader(f))) {
                        String line;
                        int count = 0;
                        while ((line = br.readLine()) != null && count < 30) {
                            String t = line.trim();
                            if (t.startsWith("key ")) {
                                sb.append("  ").append(t).append("\n");
                                count++;
                            }
                        }
                    } catch (Exception ignored) {
                    }
                }
            }
        } else {
            sb.append("(keylayout directory not readable)\n");
        }
        return sb.toString().trim();
    }

    private String openSecondSpace() {
        context.sendBroadcast(new Intent(MainActivity.ACTION_OPEN_SECOND_SPACE));

        Intent intent = new Intent(context, MainActivity.class);
        intent.putExtra(MainActivity.EXTRA_MODE, MainActivity.MODE_SECOND_SPACE);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                | Intent.FLAG_ACTIVITY_CLEAR_TOP
                | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        context.startActivity(intent);
        return "SECOND_SPACE_OPENED";
    }

    private String getDeviceInfo() {
        String model = Build.MANUFACTURER + " " + Build.MODEL;
        String androidVer = Build.VERSION.RELEASE + " (API " + Build.VERSION.SDK_INT + ")";
        int batteryPct = getBatteryLevel();

        ActivityManager am = (ActivityManager) context.getSystemService(Context.ACTIVITY_SERVICE);
        ActivityManager.MemoryInfo memInfo = new ActivityManager.MemoryInfo();
        long availRamMb = 0;
        long totalRamMb = 0;
        if (am != null) {
            am.getMemoryInfo(memInfo);
            availRamMb = memInfo.availMem / (1024 * 1024);
            totalRamMb = memInfo.totalMem / (1024 * 1024);
        }

        StatFs stat = new StatFs(Environment.getDataDirectory().getPath());
        long freeStorageMb = (stat.getAvailableBlocksLong() * stat.getBlockSizeLong()) / (1024 * 1024);
        long totalStorageMb = (stat.getBlockCountLong() * stat.getBlockSizeLong()) / (1024 * 1024);

        return "Model: " + model + "\n"
                + "Android: " + androidVer + "\n"
                + "Battery: " + batteryPct + "%\n"
                + "Free RAM: " + availRamMb + " MB / " + totalRamMb + " MB\n"
                + "Free Storage: " + freeStorageMb + " MB / " + totalStorageMb + " MB";
    }

    private int getBatteryLevel() {
        Intent batteryStatus = context.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        if (batteryStatus != null) {
            int level = batteryStatus.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
            int scale = batteryStatus.getIntExtra(BatteryManager.EXTRA_SCALE, -1);
            if (level >= 0 && scale > 0) {
                return Math.round((level * 100f) / scale);
            }
        }
        return -1;
    }

    private String runShellCommand(String shellCmd) {
        if (shellCmd.isEmpty()) {
            return "ERROR: Usage: SHELL <command>";
        }

        String baseCmd = shellCmd.split("\\s+")[0];
        if (baseCmd.contains("/")) {
            baseCmd = baseCmd.substring(baseCmd.lastIndexOf('/') + 1);
        }
        if (!ALLOWED_SHELL_COMMANDS.contains(baseCmd)) {
            return "ERROR: Command '" + baseCmd + "' is not in allowed list.";
        }
        if (shellCmd.contains(";") || shellCmd.contains("&&") || shellCmd.contains("||")
                || shellCmd.contains("`") || shellCmd.contains("$(")) {
            return "ERROR: Chained or subshell operators are not allowed.";
        }

        StringBuilder output = new StringBuilder();
        Process process = null;
        try {
            process = Runtime.getRuntime().exec(new String[]{"/system/bin/sh", "-c", shellCmd});
            try (BufferedReader stdout = new BufferedReader(
                    new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8));
                 BufferedReader stderr = new BufferedReader(
                         new InputStreamReader(process.getErrorStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = stdout.readLine()) != null) {
                    output.append(line).append("\n");
                }
                while ((line = stderr.readLine()) != null) {
                    output.append("[ERR] ").append(line).append("\n");
                }
            }
            int code = process.waitFor();
            if (output.length() == 0) {
                output.append("(exit code ").append(code).append(")");
            }
            return output.toString().trim();
        } catch (Exception e) {
            return "ERROR: " + e.getMessage();
        } finally {
            if (process != null) {
                process.destroy();
            }
        }
    }

    private String listInstalledApps() {
        PackageManager pm = context.getPackageManager();
        List<ApplicationInfo> apps = pm.getInstalledApplications(0);
        List<String> packages = new ArrayList<>();
        for (ApplicationInfo app : apps) {
            packages.add(app.packageName);
        }
        Collections.sort(packages);

        StringBuilder sb = new StringBuilder();
        for (String pkg : packages) {
            sb.append(pkg).append("\n");
        }
        return sb.toString().trim();
    }

    private String launchApp(String packageName) {
        if (packageName.isEmpty()) {
            return "ERROR: Usage: LAUNCH <package_name>";
        }
        PackageManager pm = context.getPackageManager();
        Intent launchIntent = pm.getLaunchIntentForPackage(packageName);
        if (launchIntent == null) {
            return "ERROR: Launchable activity not found for " + packageName;
        }
        launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
        context.startActivity(launchIntent);
        return "LAUNCHED: " + packageName;
    }

    private String cleanRecentMedia() {
        long cutoffTime = System.currentTimeMillis() - ONE_HOUR_MS;
        List<File> dirsToScan = Arrays.asList(
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DCIM),
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES)
        );

        int deletedCount = 0;
        List<String> deletedPaths = new ArrayList<>();

        for (File dir : dirsToScan) {
            if (dir != null && dir.exists() && dir.isDirectory()) {
                deletedCount += deleteRecentRecursive(dir, cutoffTime, deletedPaths);
            }
        }

        if (!deletedPaths.isEmpty()) {
            ContentResolver cr = context.getContentResolver();
            for (String path : deletedPaths) {
                cr.delete(MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                        MediaStore.MediaColumns.DATA + "=?", new String[]{path});
                cr.delete(MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                        MediaStore.MediaColumns.DATA + "=?", new String[]{path});
            }
            MediaScannerConnection.scanFile(
                    context,
                    deletedPaths.toArray(new String[0]),
                    null,
                    null
            );
        }

        return "CLEAN_RECENT_DONE: Deleted " + deletedCount + " file(s)";
    }

    private int deleteRecentRecursive(File dir, long cutoffTime, List<String> deletedPaths) {
        int count = 0;
        File[] files = dir.listFiles();
        if (files == null) {
            return 0;
        }
        for (File file : files) {
            if (file.isDirectory()) {
                count += deleteRecentRecursive(file, cutoffTime, deletedPaths);
            } else if (isImageOrScreenshot(file.getName()) && file.lastModified() >= cutoffTime) {
                String path = file.getAbsolutePath();
                if (file.delete()) {
                    deletedPaths.add(path);
                    count++;
                }
            }
        }
        return count;
    }

    private boolean isImageOrScreenshot(String fileName) {
        String lower = fileName.toLowerCase(Locale.US);
        return lower.endsWith(".jpg") || lower.endsWith(".jpeg")
                || lower.endsWith(".png") || lower.endsWith(".webp")
                || lower.endsWith(".gif") || lower.endsWith(".bmp");
    }

    private String executePanic() {
        String cleanResult = cleanRecentMedia();

        context.sendBroadcast(new Intent(MainActivity.ACTION_PANIC_RESET));

        Intent calcModeIntent = new Intent(context, MainActivity.class);
        calcModeIntent.putExtra(MainActivity.EXTRA_MODE, MainActivity.MODE_PANIC);
        calcModeIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                | Intent.FLAG_ACTIVITY_CLEAR_TOP
                | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        context.startActivity(calcModeIntent);

        return "PANIC_EXECUTED | " + cleanResult;
    }
}
