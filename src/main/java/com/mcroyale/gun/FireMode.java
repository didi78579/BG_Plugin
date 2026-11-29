package com.mcroyale.gun;

public enum FireMode {
    SINGLE("단발"),
    BURST("점사"),
    AUTO("연사");

    private final String displayName;

    FireMode(String displayName) {
        this.displayName = displayName;
    }

    public String displayName() {
        return displayName;
    }
}
