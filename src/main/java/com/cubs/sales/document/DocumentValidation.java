package com.cubs.sales.document;

import com.cubs.core.error.CubsException;
import com.cubs.core.error.ErrorCode;

import java.math.BigDecimal;
import java.util.List;

/**
 * Item rules shared by quotations and cash sales.
 *
 * <p>Both documents take the same shape of line and the same limits, so the checks live in one
 * place: CUBS_03/04 E-1 ("customer, description, quantity and UOM are required"), at least one and
 * at most 200 items, and quantities of 1 to 999,999.</p>
 */
public final class DocumentValidation {

    private DocumentValidation() {
    }

    public static void validateItems(List<ItemInput> items) {
        if (items == null || items.isEmpty()) {
            throw new CubsException(ErrorCode.DOCUMENT_INCOMPLETE);
        }
        if (items.size() > SalesDocument.MAX_ITEMS) {
            throw new CubsException(ErrorCode.DOCUMENT_INCOMPLETE,
                    "A document shall not exceed " + SalesDocument.MAX_ITEMS + " items.");
        }
        for (ItemInput item : items) {
            if (item.description() == null || item.description().isBlank()
                    || item.uom() == null || item.uom().isBlank()
                    || item.quantity() == null || item.unitPrice() == null) {
                throw new CubsException(ErrorCode.DOCUMENT_INCOMPLETE);
            }
            if (item.quantity() <= 0 || item.quantity() > SalesDocument.MAX_QUANTITY) {
                throw new CubsException(ErrorCode.DOCUMENT_INCOMPLETE,
                        "The quantity shall be a whole number greater than zero and shall not exceed "
                                + SalesDocument.MAX_QUANTITY + ".");
            }
            // A negative unit price is a discount line, so it is allowed. The quantity stays
            // positive: a discount is expressed as a price, not as a negative quantity.
            if (item.unitPrice().scale() > 2) {
                throw new CubsException(ErrorCode.DOCUMENT_INCOMPLETE,
                        "The unit price shall have at most two decimal places.");
            }
        }
    }

    /** Replaces the document's lines and recomputes every total. */
    public static void applyItems(SalesDocument document, List<ItemInput> items) {
        document.clearItems();
        for (ItemInput input : items) {
            DocumentLineItem line = new DocumentLineItem();
            line.setDescription(input.description().trim());
            line.setUom(input.uom().trim());
            line.setQuantity(input.quantity());
            line.setUnitPrice(input.unitPrice().setScale(2, java.math.RoundingMode.HALF_UP));
            line.setTransferredQty(0);
            // A fresh line has its whole quantity still available to transfer.
            line.setRemainingQty(input.quantity());
            line.recalculateTotal();
            document.addItem(line);
        }
        document.recalculateTotals();
    }
}
