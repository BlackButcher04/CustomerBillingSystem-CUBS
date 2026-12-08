package com.cubs.core.diagnostics;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Checks that the runtime the application is actually running on can load everything it needs.
 *
 * <p>This exists because of a real release failure: the trimmed runtime built by jlink was one
 * module short ({@code java.scripting}), every test passed on the development JDK, and the shipped
 * installer died at start-up with "Failed to launch JVM". A test suite that runs on a full JDK
 * cannot see that class of defect.</p>
 *
 * <p>Each entry is a class the application genuinely uses, named by the module or library that
 * provides it. It is deliberately tiny and free of side effects: classes are loaded without being
 * initialised, so nothing starts, connects or writes.</p>
 */
public final class RuntimeSelfTest {

    /** A class to look for, and why it matters. */
    private record Probe(String what, String className) {
    }

    private static final Probe[] PROBES = {
            // JDK modules that jlink can leave out, and the reason each is needed.
            new Probe("java.scripting    (FXML loads through javax.script)",
                    "javax.script.ScriptEngineManager"),
            new Probe("java.net.http     (HTTP client for mail and updates)",
                    "java.net.http.HttpClient"),
            new Probe("java.security.sasl(mail authentication)",
                    "javax.security.sasl.Sasl"),
            new Probe("java.desktop      (AWT, used by OpenPDF)",
                    "java.awt.Desktop"),
            new Probe("java.sql          (JDBC)",
                    "java.sql.DriverManager"),
            new Probe("java.naming       (JNDI, used by Hibernate)",
                    "javax.naming.Context"),

            // Libraries that arrive as jars, present in a full build but worth proving shipped.
            new Probe("JavaFX            (the user interface)",
                    "javafx.application.Application"),
            new Probe("OpenPDF           (printed documents)",
                    "com.lowagie.text.Document"),
            new Probe("PDFBox            (printing and preview raster)",
                    "org.apache.pdfbox.pdmodel.PDDocument"),
            new Probe("Jakarta Mail      (credential e-mail)",
                    "jakarta.mail.Session"),
            new Probe("Apache POI        (Excel export)",
                    "org.apache.poi.xssf.usermodel.XSSFWorkbook"),
            new Probe("Firebird JDBC     (the database)",
                    "org.firebirdsql.jdbc.FBDriver"),
            new Probe("BCrypt            (password hashing)",
                    "org.springframework.security.crypto.bcrypt.BCrypt"),
            new Probe("Spring Boot       (the application container)",
                    "org.springframework.boot.SpringApplication"),
    };

    private RuntimeSelfTest() {
    }

    /**
     * Runs every probe and prints one line each.
     *
     * @return 0 when everything loads, 1 otherwise
     */
    public static int run() {
        ClassLoader loader = Thread.currentThread().getContextClassLoader();
        Map<String, Boolean> results = new LinkedHashMap<>();
        int failures = 0;

        System.out.println();
        System.out.println("Runtime self-test");
        System.out.println("  java.home : " + System.getProperty("java.home"));
        System.out.println("  version   : " + System.getProperty("java.version"));
        System.out.println();

        for (Probe probe : PROBES) {
            boolean found;
            try {
                Class.forName(probe.className(), false, loader);
                found = true;
            } catch (Throwable missing) {
                found = false;
            }
            results.put(probe.what(), found);
            if (!found) {
                failures++;
            }
            System.out.printf("  %-4s %s%n", found ? "OK" : "FAIL", probe.what());
        }

        System.out.println();
        if (failures == 0) {
            System.out.println("  All " + PROBES.length + " checks passed.");
            return 0;
        }
        System.out.println("  " + failures + " of " + PROBES.length
                + " checks FAILED - this runtime cannot run the application.");
        return 1;
    }
}
