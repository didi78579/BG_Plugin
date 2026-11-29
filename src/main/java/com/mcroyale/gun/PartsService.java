package com.mcroyale.gun;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.SoundCategory;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.Map;

/** 파츠 장착/분리. 탄창 파츠를 빼서 탄창이 작아지면 남는 탄은 돌려준다 */
public final class PartsService {
    private final GunManager manager;
    private final GunItems items;

    public PartsService(GunManager manager) {
        this.manager = manager;
        this.items = manager.items();
    }

    /**
     * gunItem 에 part 를 장착한다 (gunItem 을 직접 수정).
     * @return 원래 그 칸에 있던 파츠 아이템, 없으면 null. 호환되지 않으면 IllegalStateException
     */
    public ItemStack install(Player p, ItemStack gunItem, AttachmentDef part) {
        GunDef gun = items.gunOf(gunItem);
        if (gun == null || !part.fits(gun)) throw new IllegalStateException("not compatible");
        manager.flush(gunItem);
        Map<AttachmentSlot, AttachmentDef> parts = items.parts(gunItem);
        AttachmentDef old = parts.put(part.slot(), part);
        items.setParts(gunItem, parts);
        clampAmmo(p, gunItem, gun);
        p.playSound(p.getLocation(), "item.armor.equip_iron", SoundCategory.PLAYERS, 0.7f, 1.5f);
        p.sendActionBar(Component.text(gun.name() + "에 " + part.name() + " 장착", NamedTextColor.GREEN));
        return old == null ? null : items.createPart(old);
    }

    /** 칸의 파츠를 분리하고 그 파츠 아이템을 돌려준다. 없으면 null */
    public ItemStack remove(Player p, ItemStack gunItem, AttachmentSlot slot) {
        GunDef gun = items.gunOf(gunItem);
        if (gun == null) return null;
        manager.flush(gunItem);
        Map<AttachmentSlot, AttachmentDef> parts = items.parts(gunItem);
        AttachmentDef old = parts.remove(slot);
        if (old == null) return null;
        items.setParts(gunItem, parts);
        clampAmmo(p, gunItem, gun);
        p.playSound(p.getLocation(), "item.armor.equip_leather", SoundCategory.PLAYERS, 0.7f, 1.2f);
        return items.createPart(old);
    }

    public boolean canFit(ItemStack gunItem, AttachmentDef part) {
        GunDef gun = items.gunOf(gunItem);
        return gun != null && part.fits(gun);
    }

    private void clampAmmo(Player p, ItemStack gunItem, GunDef gun) {
        int mag = items.stats(gunItem, gun).magSize();
        int ammo = items.storedAmmo(gunItem);
        if (ammo <= mag) return;
        items.setStoredAmmo(gunItem, mag);
        AmmoType type = manager.registry().ammo(gun.ammoId());
        if (type != null) give(p, items.createAmmo(type, ammo - mag));
    }

    public static void give(Player p, ItemStack item) {
        if (item == null) return;
        for (ItemStack left : p.getInventory().addItem(item).values()) {
            p.getWorld().dropItemNaturally(p.getLocation(), left);
        }
    }
}
