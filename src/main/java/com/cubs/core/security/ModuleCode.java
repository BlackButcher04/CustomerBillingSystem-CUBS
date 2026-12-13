package com.cubs.core.security;

/**
 * The modules the system is divided into.
 *
 * <p>The constant name is exactly the {@code module_code} written by migration V2, so the
 * access-control tables, the sidebar and the spec's module list cannot drift apart. Every
 * module is the subject of a View/Add/Edit/Delete right (use case CUBS_11), and each one
 * names the use case that implements it so traceability is carried by the code itself.</p>
 */
public enum ModuleCode {

    DASHBOARD(Section.OVERVIEW, "Dashboard", "Activity overview and attention items", null),

    CUSTOMER(Section.SALES, "Customers", "Customer register used by every document", "CUBS_02"),
    QUOTATION(Section.SALES, "Quotations", "Quotations, transfer progress and remaining quantities", "CUBS_03"),
    CASH_SALES(Section.SALES, "Cash Sales", "Bills raised for a customer", "CUBS_04"),
    PAYMENT(Section.SALES, "Payments", "Knockoff payments against outstanding bills", "CUBS_05"),
    SALES_HISTORY(Section.SALES, "Sales History", "Read-only record of every sales document", "CUBS_06"),

    PAYMENT_TYPE(Section.TOOLS, "Payment Types", "Payment methods offered at knockoff", "CUBS_08"),
    DOCUMENT_NUMBER(Section.TOOLS, "Document Numbers", "Number formats and running counters", "CUBS_09"),

    REPORT_TEMPLATE(Section.BUSINESS, "Customize Report", "Layouts, columns and paper size", "CUBS_14"),
    COMPANY_PROFILE(Section.BUSINESS, "Company Profile", "Details and logo printed on documents", "CUBS_10"),

    USER_MANAGEMENT(Section.SETTINGS, "Users", "Accounts, roles and password resets", "CUBS_07"),
    ACCESS_CONTROL(Section.SETTINGS, "Access Control", "Role rights and per-user overrides", "CUBS_11"),
    AUDIT_TRAIL(Section.SETTINGS, "Audit Trail", "Read-only record retained for 12 months", "CUBS_12");

    /**
     * Sidebar grouping. Declaration order inside a section is the navigation order.
     *
     * <p>{@code collapsible} sections render as a heading that opens and closes its items, so the
     * rarely used groups stay out of the way without hiding them.</p>
     */
    public enum Section {
        OVERVIEW("Workspace", false),
        SALES("Sales", false),
        TOOLS("Tools", true),
        BUSINESS("Business", true),
        SETTINGS("Settings", true);

        private final String label;
        private final boolean collapsible;

        Section(String label, boolean collapsible) {
            this.label = label;
            this.collapsible = collapsible;
        }

        public String label() {
            return label;
        }

        public boolean collapsible() {
            return collapsible;
        }
    }

    private final Section section;
    private final String label;
    private final String description;
    private final String useCase;

    ModuleCode(Section section, String label, String description, String useCase) {
        this.section = section;
        this.label = label;
        this.description = description;
        this.useCase = useCase;
    }

    public Section section() {
        return section;
    }

    public String label() {
        return label;
    }

    public String description() {
        return description;
    }

    /** The use case that implements this module, or {@code null} for modules outside the spec. */
    public String useCase() {
        return useCase;
    }

    /** The value stored in {@code role_access_control.module_code} and {@code user_access_control.module_code}. */
    public String code() {
        return name();
    }
}
