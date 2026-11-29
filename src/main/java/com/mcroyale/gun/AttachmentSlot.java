package com.mcroyale.gun;

public enum AttachmentSlot {
    SIGHT("조준경", 2),
    MUZZLE("총구", 3),
    GRIP("손잡이", 4),
    MAGAZINE("탄창", 5),
    STOCK("개머리판", 6);

    private final String displayName;
    private final int guiIndex;

    AttachmentSlot(String displayName, int guiIndex) {
        this.displayName = displayName;
        this.guiIndex = guiIndex;
    }

    public String displayName() {
        return displayName;
    }

    public int guiIndex() {
        return guiIndex;
    }

    public static AttachmentSlot byGuiIndex(int index) {
        for (AttachmentSlot slot : values()) {
            if (slot.guiIndex == index) return slot;
        }
        return null;
    }
}
