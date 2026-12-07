package com.watchadb.app;

import android.accessibilityservice.AccessibilityService;
import android.view.accessibility.AccessibilityEvent;

public class WatchAccessibilityService extends AccessibilityService {

    private static volatile WatchAccessibilityService instance;

    public static boolean isEnabled() {
        return instance != null;
    }

    public static void performHomeIfAvailable() {
        WatchAccessibilityService service = instance;
        if (service != null) {
            service.performGlobalAction(GLOBAL_ACTION_HOME);
        }
    }

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        instance = this;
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
