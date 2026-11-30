package com.petcare.common.enums;

public enum AlertSeverity {
    HIGH(1),
    MEDIUM(2),
    LOW(3);

    private final int priority;

    AlertSeverity(int priority) {
        this.priority = priority;
    }

    public int getPriority() {
        return priority;
    }
}
