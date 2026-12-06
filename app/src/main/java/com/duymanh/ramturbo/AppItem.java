package com.duymanh.ramturbo;

import android.graphics.drawable.Drawable;

public class AppItem {
    public String packageName;
    public String appName;
    public Drawable icon;
    public int ramMb;
    public boolean isRunning;
    public boolean isLocked;
    public boolean isSelected;

    public AppItem(String packageName, String appName, Drawable icon, int ramMb, boolean isRunning, boolean isLocked) {
        this.packageName = packageName;
        this.appName = appName;
        this.icon = icon;
        this.ramMb = ramMb;
        this.isRunning = isRunning;
        this.isLocked = isLocked;
        this.isSelected = isRunning && !isLocked;
    }
}
