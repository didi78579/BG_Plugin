package com.mcroyale.gun;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** 웅크리고 좌클릭으로 여는 파츠 창 */
public final class PartsGui implements InventoryHolder {
    private final GunItems items;
    private final int gunSlot;
    private final String gunUuid;
    private final Inventory inventory;

    public PartsGui(GunItems items, Player p, int gunSlot) {
        this.items = items;
        this.gunSlot = gunSlot;
        ItemStack gun = p.getInventory().getItem(gunSlot);
        this.gunUuid = items.uuidOf(gun);
        GunDef def = items.gunOf(gun);
        this.inventory = Bukkit.createInventory(this, 9, Component.text((def == null ? "" : def.name()) + " 파츠"));
        render(p);
    }

    @Override
    public Inventory getInventory() {
        return inventory;
    }

    public int gunSlot() {
        return gunSlot;
    }

    /** 총이 아직 원래 칸에 있으면 그 아이템, 아니면 null */
    public ItemStack currentGun(Player p) {
        ItemStack it = p.getInventory().getItem(gunSlot);
        return it != null && gunUuid != null && gunUuid.equals(items.uuidOf(it)) ? it : null;
    }

    public void render(Player p) {
        ItemStack gun = currentGun(p);
        inventory.clear();
        if (gun == null) return;
        GunDef def = items.gunOf(gun);
        Map<AttachmentSlot, AttachmentDef> parts = items.parts(gun);
        ItemStack filler = pane(Material.BLACK_STAINED_GLASS_PANE, " ", List.of());
        for (int i = 0; i < 9; i++) inventory.setItem(i, filler);
        inventory.setItem(0, gun.clone());
        for (AttachmentSlot slot : AttachmentSlot.values()) {
            ItemStack icon;
            if (!def.slots().contains(slot)) {
                icon = pane(Material.GRAY_STAINED_GLASS_PANE, slot.displayName() + ": 장착 불가", List.of());
            } else if (parts.containsKey(slot)) {
                icon = items.createPart(parts.get(slot));
                icon.editMeta(meta -> {
                    List<Component> lore = meta.lore() == null ? new ArrayList<>() : new ArrayList<>(meta.lore());
                    lore.add(Component.text("클릭하면 분리", NamedTextColor.YELLOW).decoration(TextDecoration.ITALIC, false));
                    meta.lore(lore);
                });
            } else {
                icon = pane(Material.LIGHT_GRAY_STAINED_GLASS_PANE, slot.displayName() + ": 비어 있음",
                        List.of("맞는 파츠를 커서에 들고 클릭하거나", "아래 인벤토리에서 Shift+클릭"));
            }
            inventory.setItem(slot.guiIndex(), icon);
        }
    }

    private static ItemStack pane(Material m, String name, List<String> lore) {
        ItemStack it = new ItemStack(m);
        it.editMeta(meta -> {
            meta.displayName(Component.text(name, NamedTextColor.WHITE).decoration(TextDecoration.ITALIC, false));
            List<Component> l = new ArrayList<>();
            for (String s : lore) l.add(Component.text(s, NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, false));
            meta.lore(l);
        });
        return it;
    }
}
