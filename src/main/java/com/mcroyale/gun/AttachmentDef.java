package com.mcroyale.gun;

import org.bukkit.Material;
import org.bukkit.NamespacedKey;

import java.util.Set;

public record AttachmentDef(
        String id,
        String name,
        AttachmentSlot slot,
        Material material,
        NamespacedKey itemModel,
        Set<String> compatible,
        double spreadMultiplier,
        double movingSpreadMultiplier,
        double recoilVerticalMultiplier,
        double recoilHorizontalMultiplier,
        double magMultiplier,
        double reloadMultiplier,
        int zoom,
        boolean suppressor,
        boolean tracer
) {
    public boolean fits(GunDef gun) {
        return gun.slots().contains(slot) && gun.matches(compatible);
    }
}
