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
            default:
                return "ERROR: Unknown command '" + cmd + "'";
        }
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

        WatchAccessibilityService.performHomeIfAvailable();
        Intent homeIntent = new Intent(Intent.ACTION_MAIN);
        homeIntent.addCategory(Intent.CATEGORY_HOME);
        homeIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        context.startActivity(homeIntent);

        boolean openedSystemCalc = tryOpenSystemCalculator();
        if (!openedSystemCalc) {
            Intent fallbackCalc = new Intent(context, CalculatorActivity.class);
            fallbackCalc.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            context.startActivity(fallbackCalc);
        }

        return "PANIC_EXECUTED | " + cleanResult
                + " | Calculator: " + (openedSystemCalc ? "SYSTEM" : "BUILTIN");
    }

    private boolean tryOpenSystemCalculator() {
        try {
            Intent calcIntent = Intent.makeMainSelectorActivity(
                    Intent.ACTION_MAIN, Intent.CATEGORY_APP_CALCULATOR);
            calcIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            if (calcIntent.resolveActivity(context.getPackageManager()) != null) {
                context.startActivity(calcIntent);
                return true;
            }
        } catch (Exception ignored) {
        }

        String[] knownPackages = {"com.android.calculator2", "com.google.android.calculator"};
        PackageManager pm = context.getPackageManager();
        for (String pkg : knownPackages) {
            Intent i = pm.getLaunchIntentForPackage(pkg);
            if (i != null) {
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
                context.startActivity(i);
                return true;
            }
        }
        return false;
    }
}
