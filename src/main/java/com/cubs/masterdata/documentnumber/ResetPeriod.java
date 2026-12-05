package com.cubs.masterdata.documentnumber;

/** How often the running number returns to one (CUBS_09 constraint: yearly or monthly). */
public enum ResetPeriod {

    MONTHLY("Monthly"),
    YEARLY("Yearly");

    private final String label;

    ResetPeriod(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
