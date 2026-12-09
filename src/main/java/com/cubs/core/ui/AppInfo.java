package com.cubs.core.ui;

/** Single source of the product name and version used by the window title and the shell footer. */
public final class AppInfo {

    public static final String NAME = "CUBS";
    public static final String LONG_NAME = "Customer Billing System";
    public static final String VERSION = "0.9.17";

    private AppInfo() {
        // Constants only.
    }

    public static String displayVersion() {
        return NAME + " " + VERSION;
    }
}
