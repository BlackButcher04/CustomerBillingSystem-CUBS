package com.cubs.service;

import java.util.List;

public record SystemStatus(
        String javaVersion,
        String javaFxVersion,
        String firebirdVersion,
        int migrationCount,
        long tableCount,
        long userCount,
        List<CheckItem> checks
) {

    public boolean allOk() {
        return checks.stream().allMatch(CheckItem::ok);
    }
}
