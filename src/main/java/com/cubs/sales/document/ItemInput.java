package com.cubs.sales.document;

import java.math.BigDecimal;

/**
 * One line as the user entered it, before it becomes a {@link DocumentLineItem}.
 *
 * @param quantity  whole units, 1 to 999,999 (CUBS_03/04 constraint)
 * @param unitPrice ringgit to two decimals
 */
public record ItemInput(String description, String uom, Integer quantity, BigDecimal unitPrice) {
}
