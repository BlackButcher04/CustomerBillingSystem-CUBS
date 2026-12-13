package com.cubs.core.ui;

import javafx.beans.value.ObservableValue;
import javafx.collections.FXCollections;
import javafx.collections.transformation.FilteredList;
import javafx.geometry.Pos;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.layout.VBox;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Supplier;

/**
 * Filter controls inside the column headers, the way a trade package offers them.
 *
 * <p>Every text column gets a box under its heading, a date column a date picker, and a status
 * column a list of the values actually present with "All" first. Filtering runs on the rows already
 * loaded — the lists are complete, not paged — which keeps it instant and leaves the service
 * queries alone.</p>
 *
 * <p>Usage is two calls: {@link #install} once after the FXML is loaded, and {@link #setItems} in
 * place of {@code table.setItems(...)}. Active filters survive a refresh, because the predicate is
 * rebuilt against whatever rows are put in, and a status list is refreshed to the values the new
 * rows contain.</p>
 */
public final class TableFilters {

    private static final String PROPERTY = "cubs.columnFilters";
    private static final String CHOICES = "cubs.columnChoices";
    private static final String ALL = "All statuses";


    private TableFilters() {
    }

    /** Adds a filter control under each column heading. Call once, after the table is built. */
    public static <T> void install(TableView<T> table) {
        List<Filter<T>> filters = new ArrayList<>();
        List<Choice<T>> choices = new ArrayList<>();

        for (TableColumn<T, ?> column : table.getColumns()) {
            String heading = column.getText();
            if (heading == null || heading.isBlank()) {
                continue;   // the empty tick column, and anything else not meant to be filtered
            }

            VBox header = new VBox(2);
            header.setAlignment(Pos.CENTER_LEFT);
            header.getChildren().add(new Label(heading));

            String lower = heading.toLowerCase(Locale.ROOT);
            Filter<T> filter;

            if (lower.contains("status")) {
                ComboBox<String> combo = new ComboBox<>();
                combo.getItems().add(ALL);
                combo.setValue(ALL);
                combo.setMaxWidth(Double.MAX_VALUE);
                header.getChildren().add(combo);
                filter = new Filter<>(column, () -> ALL.equals(combo.getValue()) ? "" : combo.getValue(), true);
                choices.add(new Choice<>(column, combo));
                combo.valueProperty().addListener((observable, previous, next) -> apply(table, filters));
            } else if (lower.contains("date")) {
                DatePicker picker = new DatePicker();
                picker.setPromptText("dd/MM/yyyy");
                picker.setFocusTraversable(false);
                // Fill the heading like the text boxes do; a fixed width left the cell's background
                // showing round the control, which read as a wrapper around it.
                picker.setMaxWidth(Double.MAX_VALUE);
                header.getChildren().add(picker);
                filter = new Filter<>(column,
                        () -> picker.getValue() == null ? "" : Formats.date(picker.getValue()), true);
                picker.valueProperty().addListener((observable, previous, next) -> apply(table, filters));
            } else {
                TextField field = new TextField();
                field.setPromptText("Filter");
                field.setMaxWidth(Double.MAX_VALUE);
                header.getChildren().add(field);
                filter = new Filter<>(column,
                        () -> field.getText() == null ? "" : field.getText().trim(), false);
                field.textProperty().addListener((observable, previous, next) -> apply(table, filters));
            }

            // The heading moves into the graphic so the control can sit under it.
            column.setText(null);
            column.setGraphic(header);
            filters.add(filter);
        }

        table.getProperties().put(PROPERTY, filters);
        table.getProperties().put(CHOICES, choices);
    }

    /** Replaces the rows, keeping whichever filters are active. Use instead of {@code setItems}. */
    public static <T> void setItems(TableView<T> table, List<T> rows) {
        refreshChoices(table, rows);

        FilteredList<T> filtered = new FilteredList<>(FXCollections.observableArrayList(rows));
        filtersOf(table).ifPresent(filters -> filtered.setPredicate(row -> matches(filters, row)));
        table.setItems(filtered);
    }

    /** Keeps a status list pointing at values the new rows actually contain. */
    private static <T> void refreshChoices(TableView<T> table, List<T> rows) {
        for (Choice<T> choice : choicesOf(table)) {
            String current = choice.combo().getValue();
            List<String> values = new ArrayList<>();
            values.add(ALL);
            for (T row : rows) {
                String text = textOf(choice.column(), row);
                if (!text.isBlank() && !values.contains(text)) {
                    values.add(text);
                }
            }
            values.sort((left, right) -> ALL.equals(left) ? -1
                    : ALL.equals(right) ? 1 : left.compareToIgnoreCase(right));

            choice.combo().getItems().setAll(values);
            choice.combo().setValue(values.contains(current) ? current : ALL);
        }
    }

    private static <T> void apply(TableView<T> table, List<Filter<T>> filters) {
        if (table.getItems() instanceof FilteredList<T> filtered) {
            filtered.setPredicate(row -> matches(filters, row));
        }
    }

    private static <T> boolean matches(List<Filter<T>> filters, T row) {
        for (Filter<T> filter : filters) {
            if (!filter.accepts(row)) {
                return false;
            }
        }
        return true;
    }

    private static <T> String textOf(TableColumn<T, ?> column, T row) {
        ObservableValue<?> value = column.getCellObservableValue(row);
        return value == null || value.getValue() == null ? "" : value.getValue().toString();
    }

    @SuppressWarnings("unchecked")
    private static <T> java.util.Optional<List<Filter<T>>> filtersOf(TableView<T> table) {
        Object stored = table.getProperties().get(PROPERTY);
        return stored instanceof List<?> ? java.util.Optional.of((List<Filter<T>>) stored)
                : java.util.Optional.empty();
    }

    @SuppressWarnings("unchecked")
    private static <T> List<Choice<T>> choicesOf(TableView<T> table) {
        Object stored = table.getProperties().get(CHOICES);
        return stored instanceof List<?> ? (List<Choice<T>>) stored : List.of();
    }

    /** One column's filter: what was typed or picked, and how it is compared. */
    private record Filter<T>(TableColumn<T, ?> column, Supplier<String> wanted, boolean exact) {

        boolean accepts(T row) {
            String text = wanted.get();
            if (text == null || text.isBlank()) {
                return true;
            }
            String actual = textOf(column, row);
            return exact
                    ? actual.equalsIgnoreCase(text)
                    : actual.toLowerCase(Locale.ROOT).contains(text.toLowerCase(Locale.ROOT));
        }
    }

    /** A status column's list, refreshed when the rows change. */
    private record Choice<T>(TableColumn<T, ?> column, ComboBox<String> combo) {
    }
}
