package com.cubs.core.ui;

import javafx.beans.value.ObservableValue;
import javafx.collections.FXCollections;
import javafx.collections.transformation.FilteredList;
import javafx.geometry.Pos;
import javafx.scene.control.CheckMenuItem;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.layout.VBox;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * Filter controls inside the column headers, the way a trade package offers them.
 *
 * <p>A text column gets a box under its heading, a date column a date picker, and a status column a
 * list of tick boxes for the statuses actually present — so two statuses can be reviewed together,
 * which a single-choice list could not do. Filtering runs on the rows already loaded, so the service
 * queries are untouched.</p>
 *
 * <p>Usage is two calls: {@link #install} once after the FXML is loaded, and {@link #setItems} in
 * place of {@code table.setItems(...)}. Active filters survive a refresh.</p>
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
                MenuButton menu = new MenuButton(ALL);
                menu.getStyleClass().add("filter-control");
                menu.setMaxWidth(Double.MAX_VALUE);
                header.getChildren().add(menu);

                Choice<T> choice = new Choice<>(column, menu);
                filter = new Filter<>(column, text -> choice.selected.isEmpty()
                        || choice.selected.contains(text));
                choices.add(choice);
                menu.showingProperty().addListener((observable, was, showing) ->
                        apply(table, filters));
            } else if (lower.contains("date")) {
                DatePicker picker = new DatePicker();
                picker.setPromptText("dd/MM/yyyy");
                picker.setFocusTraversable(false);
                picker.getStyleClass().add("filter-control");
                picker.setMaxWidth(Double.MAX_VALUE);
                header.getChildren().add(picker);
                filter = new Filter<>(column, text -> {
                    if (picker.getValue() == null) {
                        return true;
                    }
                    return text.equalsIgnoreCase(Formats.date(picker.getValue()));
                });
                picker.valueProperty().addListener((observable, previous, next) -> apply(table, filters));
            } else {
                TextField field = new TextField();
                field.setPromptText("Filter");
                field.getStyleClass().add("filter-control");
                field.setMaxWidth(Double.MAX_VALUE);
                header.getChildren().add(field);
                filter = new Filter<>(column, text -> text.toLowerCase(Locale.ROOT)
                        .contains(field.getText() == null ? "" : field.getText().trim().toLowerCase(Locale.ROOT)));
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

    /** Keeps a status list pointing at the values the new rows actually contain. */
    private static <T> void refreshChoices(TableView<T> table, List<T> rows) {
        for (Choice<T> choice : choicesOf(table)) {
            List<String> values = new ArrayList<>();
            for (T row : rows) {
                String text = textOf(choice.column, row);
                if (!text.isBlank() && !values.contains(text)) {
                    values.add(text);
                }
            }
            values.sort(String.CASE_INSENSITIVE_ORDER);

            // Keep ticks that still exist; drop the ones the data no longer has.
            choice.selected.removeIf(value -> !values.contains(value));

            List<MenuItem> items = new ArrayList<>();
            for (String value : values) {
                CheckMenuItem item = new CheckMenuItem(value);
                item.setSelected(choice.selected.contains(value));
                item.setOnAction(event -> {
                    if (item.isSelected()) {
                        choice.selected.add(value);
                    } else {
                        choice.selected.remove(value);
                    }
                    choice.button.setText(choice.selected.isEmpty()
                            ? ALL : choice.selected.size() + " selected");
                    filtersOf(table).ifPresent(filters -> apply(table, filters));
                });
                items.add(item);
            }
            choice.button.getItems().setAll(items);
            choice.button.setText(choice.selected.isEmpty() ? ALL : choice.selected.size() + " selected");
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

    /** One column's filter: a test on the text that column shows for a row. */
    private record Filter<T>(TableColumn<T, ?> column, Predicate<String> test) {

        boolean accepts(T row) {
            return test.test(textOf(column, row));
        }
    }

    /** A status column's tick list, refreshed when the rows change. */
    private static final class Choice<T> {
        private final TableColumn<T, ?> column;
        private final MenuButton button;
        private final Set<String> selected = new LinkedHashSet<>();

        private Choice(TableColumn<T, ?> column, MenuButton button) {
            this.column = column;
            this.button = button;
        }
    }
}
