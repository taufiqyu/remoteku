package com.remoteku.tv;

import android.accessibilityservice.AccessibilityService;
import android.view.accessibility.AccessibilityEvent;

public class Acc extends AccessibilityService {
    static volatile Acc me;
    @Override protected void onServiceConnected() { me = this; }
    @Override public void onAccessibilityEvent(AccessibilityEvent e) {}
    @Override public void onInterrupt() {}
    @Override public void onDestroy() { me = null; super.onDestroy(); }
}
