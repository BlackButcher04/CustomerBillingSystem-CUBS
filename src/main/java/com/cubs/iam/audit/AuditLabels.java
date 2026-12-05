package com.cubs.iam.audit;

import com.cubs.core.security.ModuleCode;

import java.util.Arrays;
import java.util.Optional;

/** Turns the raw codes stored in the audit table into readable labels. */
public final class AuditLabels {

    private AuditLabels() {
    }

    /**
     * @param moduleCode the {@code module_code} column, which is free text
     * @return a display name, or the raw value when it is not a module this build knows
     */
    public static String module(String moduleCode) {
        if (moduleCode == null) {
            return "";
        }
        Optional<ModuleCode> known = Arrays.stream(ModuleCode.values())
                .filter(module -> module.code().equals(moduleCode))
                .findFirst();
        return known.map(ModuleCode::label).orElse(moduleCode);
    }

    /** @param actionType the {@code action_type} column, which is free text */
    public static String action(String actionType) {
        if (actionType == null) {
            return "";
        }
        return Arrays.stream(AuditAction.values())
                .filter(action -> action.code().equals(actionType))
                .map(AuditAction::label)
                .findFirst()
                .orElse(actionType);
    }

    public static String role(String roleCode) {
        if (roleCode == null) {
            return "";
        }
        return switch (roleCode) {
            case "ADMIN" -> "Administrator";
            case "USER" -> "User";
            default -> roleCode;
        };
    }
}
