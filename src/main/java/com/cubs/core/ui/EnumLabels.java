package com.cubs.core.ui;

import javafx.util.StringConverter;

import java.util.function.Function;

/**
 * Shows a readable label in a non-editable {@code ComboBox} instead of the enum constant name.
 *
 * <p>Without this, a picker reads {@code MONTHLY} or {@code USER}; the specification and the
 * design both use "Monthly" and "User".</p>
 */
public final class EnumLabels {

    private EnumLabels() {
    }

    public static <E extends Enum<E>> StringConverter<E> of(Function<E, String> labeller) {
        return new StringConverter<>() {
            @Override
            public String toString(E value) {
                return value == null ? "" : labeller.apply(value);
            }

            @Override
            public E fromString(String text) {
                // These pickers are not editable; nothing parses back from text.
                return null;
            }
        };
    }

    /**
     * For a picker whose items are enum <em>names</em> held as strings, such as a status filter
     * that also offers an "All statuses" entry.
     */
    public static StringConverter<String> forName(Function<String, String> labeller) {
        return new StringConverter<>() {
            @Override
            public String toString(String value) {
                if (value == null) {
                    return "";
                }
                try {
                    return labeller.apply(value);
                } catch (RuntimeException unknown) {
                    return value;
                }
            }

            @Override
            public String fromString(String text) {
                return null;
            }
        };
    }
}
