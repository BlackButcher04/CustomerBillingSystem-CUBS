package com.cubs;

import javafx.application.Application;

/**
 * Plain launcher used by NetBeans and by the JavaFX Maven plugin.
 *
 * <p>Launching through a class that does not extend {@link Application} keeps
 * the project non-modular and lets JavaFX run from the normal classpath, which
 * is what makes Run/Debug in NetBeans straightforward.</p>
 */
public final class Launcher {

    private Launcher() {
    }

    public static void main(String[] args) {
        Application.launch(CubApplication.class, args);
    }
}
