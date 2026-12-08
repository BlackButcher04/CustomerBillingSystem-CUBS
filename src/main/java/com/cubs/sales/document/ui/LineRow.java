package com.cubs.sales.document.ui;

import com.cubs.sales.document.ItemInput;
import javafx.beans.binding.Bindings;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;

import java.math.BigDecimal;

/**
 * One editable line in a document grid.
 *
 * <p>The document services take immutable {@link ItemInput} records, but a grid has to be edited
 * in place, so the screen works with this mutable row and converts on save. Numbers are kept as
 * text deliberately: a half-typed "12." must be allowed while the cell has focus, and parsed only
 * when the document is saved or the total is recalculated.</p>
 */
public class LineRow {

    private final StringProperty description = new SimpleStringProperty("");
    private final StringProperty quantity = new SimpleStringProperty("1");
    private final StringProperty uom = new SimpleStringProperty("");
    private final StringProperty unitPrice = new SimpleStringProperty("");

    public LineRow() {
    }

    public LineRow(ItemInput item) {
        this(item.description(), item.uom(), item.quantity(), item.unitPrice());
    }

    /** Used when a saved document is loaded back into the grid. */
    public LineRow(String description, String uom, Integer quantity, BigDecimal unitPrice) {
        this.description.set(description == null ? "" : description);
        this.quantity.set(quantity == null ? "" : String.valueOf(quantity));
        this.uom.set(uom == null ? "" : uom);
        this.unitPrice.set(unitPrice == null ? "" : unitPrice.toPlainString());
    }

    public StringProperty descriptionProperty() {
        return description;
    }

    public StringProperty quantityProperty() {
        return quantity;
    }

    public StringProperty uomProperty() {
        return uom;
    }

    public StringProperty unitPriceProperty() {
        return unitPrice;
    }

    /** Line total as text, blank while the row is not yet complete. */
    public String lineTotalText() {
        Integer quantityValue = quantityValue();
        BigDecimal priceValue = priceValue();
        if (quantityValue == null || priceValue == null) {
            return "";
        }
        return com.cubs.core.ui.Formats.money(
                priceValue.multiply(BigDecimal.valueOf(quantityValue.longValue())));
    }

    /** A binding-friendly view of {@link #lineTotalText()}. */
    public javafx.beans.value.ObservableValue<String> lineTotalBinding() {
        return Bindings.createStringBinding(this::lineTotalText, quantity, unitPrice);
    }

    public Integer quantityValue() {
        try {
            String text = quantity.get();
            return text == null || text.isBlank() ? null : Integer.valueOf(text.trim());
        } catch (NumberFormatException notANumber) {
            return null;
        }
    }

    public BigDecimal priceValue() {
        try {
            String text = unitPrice.get();
            return text == null || text.isBlank()
                    ? null
                    : new BigDecimal(text.trim().replace(",", ""));
        } catch (NumberFormatException notANumber) {
            return null;
        }
    }

    public boolean isBlank() {
        return description.get().isBlank() && uom.get().isBlank()
                && unitPrice.get().isBlank();
    }

    /**
     * Converts to the service input.
     *
     * @throws IllegalArgumentException with a message meant for the operator
     */
    public ItemInput toItemInput() {
        Integer quantityValue = quantityValue();
        BigDecimal priceValue = priceValue();

        if (description.get() == null || description.get().isBlank()) {
            throw new IllegalArgumentException("Every line needs a description.");
        }
        if (quantityValue == null || quantityValue <= 0) {
            throw new IllegalArgumentException(
                    "Quantity must be a whole number greater than zero, on line \"" + description.get() + "\".");
        }
        if (priceValue == null) {
            throw new IllegalArgumentException(
                    "Unit price must be a number, on line \"" + description.get() + "\".");
        }
        return new ItemInput(description.get().trim(), uom.get() == null ? "" : uom.get().trim(),
                quantityValue, priceValue);
    }
}
