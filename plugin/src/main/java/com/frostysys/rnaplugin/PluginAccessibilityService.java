package com.frostysys.rnaplugin;

import android.accessibilityservice.AccessibilityService;
import android.view.accessibility.AccessibilityEvent;

/**
 * Minimal optional AccessibilityService for failsafe recovery integration.
 */
public class PluginAccessibilityService extends AccessibilityService {

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        // Intentionally lightweight; zero background overhead on low-RAM TVs.
    }

    @Override
    public void onInterrupt() {
        // No active queued gestures to cancel.
    }
}
