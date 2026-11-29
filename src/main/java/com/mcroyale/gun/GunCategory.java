package com.mcroyale.gun;

public enum GunCategory {
    PISTOL("권총"),
    SMG("기관단총"),
    SHOTGUN("산탄총"),
    RIFLE("소총"),
    LMG("기관총");

    private final String displayName;

    GunCategory(String displayName) {
        this.displayName = displayName;
    }

    public String displayName() {
        return displayName;
    }
}
