package com.cubs.reporting.template;

/**
 * The paper sizes CUBS_14 supports, with the column limit each one imposes.
 *
 * <p>CUBS_14 constraint: "a maximum of eight (8) columns shall be printed on an A5 layout, and a
 * maximum of sixteen (16) columns on an A4 layout". Full A5 prints one document on one complete
 * A5 page, so it carries the A5 limit.</p>
 */
public enum PaperSize {

    A4("A4", 210, 297, 16),
    A5("A5", 148, 210, 8),
    FULL_A5("Full A5", 148, 210, 8);

    private final String label;
    private final int widthMm;
    private final int heightMm;
    private final int maxColumns;

    PaperSize(String label, int widthMm, int heightMm, int maxColumns) {
        this.label = label;
        this.widthMm = widthMm;
        this.heightMm = heightMm;
        this.maxColumns = maxColumns;
    }

    public String label() {
        return label;
    }

    public int widthMm() {
        return widthMm;
    }

    public int heightMm() {
        return heightMm;
    }

    public int maxColumns() {
        return maxColumns;
    }
}
