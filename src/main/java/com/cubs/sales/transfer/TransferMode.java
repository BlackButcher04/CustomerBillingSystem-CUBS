package com.cubs.sales.transfer;

/** CUBS_13 step 3: transfer the whole bill or only the marked items. */
public enum TransferMode {

    WHOLE("Whole bill"),
    ITEM("By item");

    private final String label;

    TransferMode(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
