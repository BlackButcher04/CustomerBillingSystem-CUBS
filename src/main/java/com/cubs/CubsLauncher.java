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
        // A released installer once could not start because the trimmed runtime was missing a
        // module. This mode lets the build prove the shipped runtime before anyone ships it.
        if (args.length > 0 && "--self-test".equals(args[0])) {
            System.exit(com.cubs.core.diagnostics.RuntimeSelfTest.run());
        }

        CubsApplication.launchApp(args);
    }
}
