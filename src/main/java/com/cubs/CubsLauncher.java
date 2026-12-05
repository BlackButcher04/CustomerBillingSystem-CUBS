package com.cubs;

/**
 * Process entry point.
 *
 * <p>This class must not extend {@code javafx.application.Application}. A main class that
 * extends {@code Application} is treated specially by the JVM launcher, which makes a
 * packaged build (jpackage, or a fat jar) fail with "JavaFX runtime components are
 * missing". Keeping {@code main} in a plain class and launching the JavaFX application
 * from here avoids that class of packaging failure entirely.</p>
 */
public final class CubsLauncher {

    private CubsLauncher() {
        // Static entry point only.
    }

    public static void main(String[] args) {
        CubsApplication.launchApp(args);
    }
}
