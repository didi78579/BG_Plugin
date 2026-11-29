package com.mcroyale.gun;

import org.bukkit.Material;
import org.bukkit.NamespacedKey;

import java.util.List;
import java.util.Set;

public record GunDef(
        String id,
        String name,
        GunCategory category,
        Set<String> tags,
        String ammoId,
        Material material,
        NamespacedKey itemModel,
        double damage,
        int pellets,
        double headshotMultiplier,
        int rpm,
        int magSize,
        double reloadSeconds,
        double range,
        double falloffStart,
        double minDamageMultiplier,
        double spread,
        double adsSpread,
        double recoilVertical,
        double recoilHorizontal,
        List<FireMode> modes,
        Set<AttachmentSlot> slots,
        int burstCount,
        String sound,
        float volume,
        float pitch
) {
    public long shotIntervalMs() {
        return Math.round(60000.0 / rpm);
    }

    /** 파츠 호환 판정용: 분류 이름 + 태그 */
    public boolean matches(Set<String> compatible) {
        if (compatible.contains(category.name().toLowerCase())) return true;
        for (String tag : tags) {
            if (compatible.contains(tag)) return true;
        }
        return false;
    }
}
