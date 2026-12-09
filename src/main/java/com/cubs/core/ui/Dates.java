package com.cubs.core.ui;

import javafx.scene.control.DatePicker;
import javafx.util.StringConverter;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;

/**
 * Date fields read and write dd/MM/yyyy.
 *
 * <p>JavaFX asks the platform locale, which on this machine renders 12/8/2026 for the eighth of
 * December - ambiguous to anyone reading it. The screen and the printed page now agree, and the
 * field says what shape it wants.</p>
 */
public final class Dates {

    private static final DateTimeFormatter SHOWN = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final String HINT = "dd/MM/yyyy";

    private Dates() {
    }

    /** Makes the picker display and parse dd/MM/yyyy. */
    public static void apply(DatePicker picker) {
        if (picker == null) {
            return;
        }
        picker.setPromptText(HINT);
        picker.setConverter(new StringConverter<>() {
            @Override
            public String toString(LocalDate value) {
                return value == null ? "" : SHOWN.format(value);
            }

            @Override
            public LocalDate fromString(String text) {
                if (text == null || text.isBlank()) {
                    return null;
                }
                String trimmed = text.trim();
                for (DateTimeFormatter formatter : new DateTimeFormatter[]{SHOWN, DateTimeFormatter.ofPattern("d/M/yyyy")}) {
                    try {
                        return LocalDate.parse(trimmed, formatter);
                    } catch (DateTimeParseException wrongShape) {
                        // try the next shape
                    }
                }
                // an unreadable entry leaves the previous value alone rather than throwing inside a cell
                return picker.getValue();
            }
        });
    }
}
