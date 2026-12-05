package com.cubs.core.domain;

/**
 * Active/inactive flag shared by the master-data tables.
 *
 * <p>The specification never deletes a record that documents refer to: it is deactivated
 * instead, and stays visible on the documents that already use it (CUBS_02 A-2, CUBS_08 A-2).</p>
 */
public enum RecordStatus {

    ACTIVE("Active"),
    INACTIVE("Inactive");

    private final String label;

    RecordStatus(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }

    public boolean isActive() {
        return this == ACTIVE;
    }
}
