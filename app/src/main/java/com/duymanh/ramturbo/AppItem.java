package com.duymanh.ramturbo;

import android.graphics.drawable.Drawable;

public class AppItem {
    public final String name;
    public final String packageName;
    public final Drawable icon;
    public boolean whitelisted;

    public AppItem(String name, String packageName, Drawable icon, boolean whitelisted) {
        this.name = name;
        this.packageName = packageName;
        this.icon = icon;
        this.whitelisted = whitelisted;
    }
}
