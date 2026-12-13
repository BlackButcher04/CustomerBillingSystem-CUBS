package com.cubs.core.ui;

import javafx.beans.value.ObservableValue;
import javafx.collections.FXCollections;
import javafx.collections.transformation.FilteredList;
import javafx.geometry.Pos;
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
 * Filter boxes inside the column headers, the way a trade package offers them.
 *
 * <p>Every text column gets a small box under its heading and every date column a date picker, so
 * a list can be narrowed without leaving the screen. The filtering is done on the rows already
 * loaded — the lists are complete, not paged — which keeps it instant and keeps the service
 * queries unchanged.</p>
 *
 * <p>Usage is two calls: {@link #install} once after the FXML is loaded, and {@link #setItems} in
 * place of {@code table.setItems(...)}. The active filters survive a refresh, because the predicate
 * is rebuilt against whatever rows are put in.</p>
 */
public final class TableFilters {

    private static final String PROPERTY = "cubs.columnFilters";

    private TableFilters() {
    }

    /** Adds a filter control under each column heading. Call once, after the table is built. */
    public static <T> void install(TableView<T> table) {
        List<Filter<T>> filters = new ArrayList<>();

        for (TableColumn<T, ?> column : table.getColumns()) {
            String heading = column.getText();
            if (heading == null || heading.isBlank()) {
                continue;   // the empty tick column, and anything else not meant to be filtered
            }

            VBox header = new VBox(2);
            header.setAlignment(Pos.CENTER_LEFT);
            header.getChildren().add(new Label(heading));

            boolean date = heading.toLowerCase(Locale.ROOT).contains("date");
            Filter<T> filter;

            if (date) {
                DatePicker picker = new DatePicker();
                picker.setPrefWidth(120);
                picker.setPromptText("dd/MM/yyyy");
                picker.setFocusTraversable(false);
                header.getChildren().add(picker);
                filter = new Filter<>(column,
                        () -> picker.getValue() == null ? "" : Formats.date(picker.getValue()),
                        true);
                picker.valueProperty().addListener((observable, previous, next) -> apply(table, filters));
            } else {
                TextField field = new TextField();
                field.setPromptText("Filter");
                field.setPrefWidth(120);
                header.getChildren().add(field);
                filter = new Filter<>(column,
                        () -> field.getText() == null ? "" : field.getText().trim(),
                        false);
                field.textProperty().addListener((observable, previous, next) -> apply(table, filters));
            }

            // The heading moves into the graphic so the control can sit under it.
            column.setText(null);
            column.setGraphic(header);
            filters.add(filter);
        }

        table.getProperties().put(PROPERTY, filters);
    }

    /** Replaces the rows, keeping whichever filters are active. Use instead of {@code setItems}. */
    public static <T> void setItems(TableView<T> table, List<T> rows) {
        FilteredList<T> filtered = new FilteredList<>(FXCollections.observableArrayList(rows));
        filtersOf(table).ifPresent(filters -> filtered.setPredicate(row -> matches(filters, row)));
        table.setItems(filtered);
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

    @SuppressWarnings("unchecked")
    private static <T> java.util.Optional<List<Filter<T>>> filtersOf(TableView<T> table) {
        Object stored = table.getProperties().get(PROPERTY);
        return stored instanceof List<?> ? java.util.Optional.of((List<Filter<T>>) stored)
                : java.util.Optional.empty();
    }

    /** One column's filter: what was typed or picked, and how it is compared. */
    private record Filter<T>(TableColumn<T, ?> column, Supplier<String> wanted, boolean exact) {

        boolean accepts(T row) {
            String text = wanted.get();
            if (text == null || text.isBlank()) {
                return true;
            }
            ObservableValue<?> value = column.getCellObservableValue(row);
            String actual = value == null || value.getValue() == null ? "" : value.getValue().toString();
            return exact
                    ? actual.equalsIgnoreCase(text)
                    : actual.toLowerCase(Locale.ROOT).contains(text.toLowerCase(Locale.ROOT));
        }
    }
}
