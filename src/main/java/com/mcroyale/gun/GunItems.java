package com.mcroyale.gun;

import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.ChargedProjectiles;
import io.papermc.paper.datacomponent.item.SwingAnimation;
import io.papermc.paper.datacomponent.item.TooltipDisplay;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.entity.Player;
import org.bukkit.inventory.EquipmentSlotGroup;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/** 총, 탄약, 파츠 아이템 생성과 아이템에 저장된 데이터 읽기/쓰기 */
public final class GunItems {
    private static final TextColor GUN_COLOR = TextColor.color(0xF2C14E);
    private static final TextColor PART_COLOR = TextColor.color(0x7FD1B9);
    private static final TextColor AMMO_COLOR = TextColor.color(0xE0E0E0);

    private final GunRegistry registry;

    public GunItems(GunRegistry registry) {
        this.registry = registry;
    }

    // ───────── 총 ─────────

    /** 양손 자세용 숨은 화살 / 좌클릭 팔 휘두르기 숨김 설정 */
    private boolean hideSwing;

    public void setHideSwing(boolean hideSwing) {
        this.hideSwing = hideSwing;
    }

    public ItemStack createGun(GunDef gun, boolean loaded) {
        ItemStack item = new ItemStack(gun.material());
        item.editMeta(meta -> {
            PersistentDataContainer pdc = meta.getPersistentDataContainer();
            pdc.set(Keys.GUN_ID, PersistentDataType.STRING, gun.id());
            pdc.set(Keys.GUN_UUID, PersistentDataType.STRING, UUID.randomUUID().toString());
            pdc.set(Keys.AMMO, PersistentDataType.INTEGER, loaded ? gun.magSize() : 0);
            pdc.set(Keys.MODE, PersistentDataType.STRING, gun.modes().getFirst().name());
            pdc.set(Keys.PARTS, PersistentDataType.STRING, "");
            meta.setMaxStackSize(1);
            meta.setUnbreakable(true);
            if (gun.itemModel() != null) meta.setItemModel(gun.itemModel());
            // 좌클릭 후 아이템이 내려갔다 올라오는 모션을 없앰
            meta.addAttributeModifier(Attribute.ATTACK_SPEED,
                    new AttributeModifier(Keys.ATTACK_SPEED, 100, AttributeModifier.Operation.ADD_NUMBER, EquipmentSlotGroup.MAINHAND));
            meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES, ItemFlag.HIDE_UNBREAKABLE);
        });
        applyComponents(item, gun);
        refreshGunLore(item);
        return item;
    }

    /**
     * 바탕 아이템의 원래 기능(쇠뇌 장전 자세, 말 갑옷 장착 등)을 정리한다.
     * 예전 설정처럼 쇠뇌(CROSSBOW)를 쓰면 장전된 상태로 넣어 3인칭에서 양손으로 겨누게 된다.
     */
    private void applyComponents(ItemStack item, GunDef gun) {
        item.unsetData(DataComponentTypes.EQUIPPABLE);
        if (item.getType() == Material.CROSSBOW) {
            item.setData(DataComponentTypes.CHARGED_PROJECTILES,
                    ChargedProjectiles.chargedProjectiles(List.of(new ItemStack(Material.ARROW))));
            item.setData(DataComponentTypes.TOOLTIP_DISPLAY, TooltipDisplay.tooltipDisplay()
                    .addHiddenComponents(DataComponentTypes.CHARGED_PROJECTILES, DataComponentTypes.UNBREAKABLE,
                            DataComponentTypes.ATTRIBUTE_MODIFIERS));
        }
        if (hideSwing) {
            item.setData(DataComponentTypes.ATTACK_ANIMATION,
                    SwingAnimation.swingAnimation().type(SwingAnimation.Animation.NONE).duration(1));
        } else {
            item.resetData(DataComponentTypes.ATTACK_ANIMATION);
        }
    }

    /**
     * 설정이 바뀌기 전에 만든 총(괭이 모양, 모델 없음)을 현재 설정에 맞게 고친다.
     * 고칠 게 없으면 null, 있으면 새 아이템(잔탄, 파츠, 발사 모드, 고유번호 유지)
     */
    public ItemStack upgrade(ItemStack item) {
        GunDef gun = gunOf(item);
        if (gun == null) return null;
        boolean wrongType = item.getType() != gun.material();
        NamespacedKey model = item.getItemMeta().hasItemModel() ? item.getItemMeta().getItemModel() : null;
        boolean wrongModel = !java.util.Objects.equals(model, gun.itemModel());
        boolean wrongCharge = item.getType() == Material.CROSSBOW && !item.hasData(DataComponentTypes.CHARGED_PROJECTILES);
        SwingAnimation swing = item.getData(DataComponentTypes.ATTACK_ANIMATION);
        boolean wrongSwing = hideSwing != (swing != null && swing.type() == SwingAnimation.Animation.NONE);
        if (!wrongType && !wrongModel && !wrongCharge && !wrongSwing) return null;
        ItemStack out = wrongType ? item.withType(gun.material()) : item.clone();
        out.editMeta(meta -> meta.setItemModel(gun.itemModel()));
        applyComponents(out, gun);
        refreshGunLore(out);
        return out;
    }

    public GunDef gunOf(ItemStack item) {
        if (item == null || !item.hasItemMeta()) return null;
        return registry.gun(item.getItemMeta().getPersistentDataContainer().get(Keys.GUN_ID, PersistentDataType.STRING));
    }

    public String uuidOf(ItemStack item) {
        if (item == null || !item.hasItemMeta()) return null;
        return item.getItemMeta().getPersistentDataContainer().get(Keys.GUN_UUID, PersistentDataType.STRING);
    }

    public int storedAmmo(ItemStack item) {
        Integer v = item.getItemMeta().getPersistentDataContainer().get(Keys.AMMO, PersistentDataType.INTEGER);
        return v == null ? 0 : v;
    }

    public void setStoredAmmo(ItemStack item, int ammo) {
        item.editMeta(meta -> meta.getPersistentDataContainer().set(Keys.AMMO, PersistentDataType.INTEGER, ammo));
    }

    public FireMode mode(ItemStack item, GunDef gun) {
        String raw = item.getItemMeta().getPersistentDataContainer().get(Keys.MODE, PersistentDataType.STRING);
        try {
            FireMode m = FireMode.valueOf(raw);
            if (gun.modes().contains(m)) return m;
        } catch (IllegalArgumentException | NullPointerException ignored) {
        }
        return gun.modes().getFirst();
    }

    public void setMode(ItemStack item, FireMode mode) {
        item.editMeta(meta -> meta.getPersistentDataContainer().set(Keys.MODE, PersistentDataType.STRING, mode.name()));
        refreshGunLore(item);
    }

    /** 장착된 파츠 (칸 → 파츠). 설정에서 사라졌거나 호환되지 않는 파츠는 무시 */
    public Map<AttachmentSlot, AttachmentDef> parts(ItemStack item) {
        Map<AttachmentSlot, AttachmentDef> out = new EnumMap<>(AttachmentSlot.class);
        GunDef gun = gunOf(item);
        String raw = item.getItemMeta().getPersistentDataContainer().get(Keys.PARTS, PersistentDataType.STRING);
        if (gun == null || raw == null || raw.isEmpty()) return out;
        for (String id : raw.split(",")) {
            AttachmentDef part = registry.part(id);
            if (part != null && part.fits(gun)) out.put(part.slot(), part);
        }
        return out;
    }

    public void setParts(ItemStack item, Map<AttachmentSlot, AttachmentDef> parts) {
        List<String> ids = new ArrayList<>();
        for (AttachmentDef p : parts.values()) ids.add(p.id());
        item.editMeta(meta -> meta.getPersistentDataContainer().set(Keys.PARTS, PersistentDataType.STRING, String.join(",", ids)));
        refreshGunLore(item);
    }

    public GunStats stats(ItemStack item, GunDef gun) {
        return GunStats.of(gun, parts(item).values());
    }

    public void refreshGunLore(ItemStack item) {
        GunDef gun = gunOf(item);
        if (gun == null) return;
        Map<AttachmentSlot, AttachmentDef> parts = parts(item);
        GunStats stats = GunStats.of(gun, parts.values());
        AmmoType ammo = registry.ammo(gun.ammoId());
        FireMode mode = mode(item, gun);
        item.editMeta(meta -> {
            meta.displayName(plain(gun.name(), GUN_COLOR).decorate(TextDecoration.BOLD));
            List<Component> lore = new ArrayList<>();
            lore.add(line("분류", gun.category().displayName()));
            lore.add(line("탄약", ammo == null ? gun.ammoId() : ammo.name()));
            String dmg = fmt(gun.damage()) + (gun.pellets() > 1 ? " x " + gun.pellets() : "");
            lore.add(line("피해량", dmg + "  (헤드샷 x" + fmt(gun.headshotMultiplier()) + ")"));
            lore.add(line("연사력", gun.rpm() + " RPM"));
            lore.add(line("탄창", stats.magSize() + "발"));
            lore.add(line("장전", fmt(stats.reloadTicks() / 20.0) + "초"));
            lore.add(line("사거리", (int) gun.range() + "블록"));
            lore.add(line("발사 모드", mode.displayName()));
            if (!gun.slots().isEmpty()) {
                lore.add(Component.empty());
                lore.add(plain("파츠", NamedTextColor.GRAY));
                for (AttachmentSlot slot : AttachmentSlot.values()) {
                    if (!gun.slots().contains(slot)) continue;
                    AttachmentDef p = parts.get(slot);
                    lore.add(plain(" " + slot.displayName() + ": ", NamedTextColor.DARK_GRAY)
                            .append(plain(p == null ? "없음" : p.name(), p == null ? NamedTextColor.DARK_GRAY : PART_COLOR)));
                }
            }
            lore.add(Component.empty());
            lore.add(plain("좌클릭 사격 · 우클릭 조준 · F 장전", NamedTextColor.DARK_GRAY));
            lore.add(plain("웅크리고 F 발사 모드 · 웅크리고 Q 파츠", NamedTextColor.DARK_GRAY));
            meta.lore(lore);
        });
    }

    // ───────── 탄약 ─────────

    public ItemStack createAmmo(AmmoType type, int amount) {
        ItemStack item = new ItemStack(type.material(), Math.max(1, amount));
        item.editMeta(meta -> {
            meta.getPersistentDataContainer().set(Keys.AMMO_ID, PersistentDataType.STRING, type.id());
            meta.displayName(plain(type.name(), AMMO_COLOR));
            meta.lore(List.of(plain("탄약", NamedTextColor.DARK_GRAY)));
        });
        return item;
    }

    public String ammoIdOf(ItemStack item) {
        if (item == null || !item.hasItemMeta()) return null;
        return item.getItemMeta().getPersistentDataContainer().get(Keys.AMMO_ID, PersistentDataType.STRING);
    }

    public int countAmmo(Player player, String ammoId) {
        int total = 0;
        for (ItemStack it : player.getInventory().getStorageContents()) {
            if (ammoId.equals(ammoIdOf(it))) total += it.getAmount();
        }
        ItemStack off = player.getInventory().getItemInOffHand();
        if (ammoId.equals(ammoIdOf(off))) total += off.getAmount();
        return total;
    }

    /** 인벤토리에서 탄약을 최대 amount 만큼 꺼내고 실제로 꺼낸 수를 돌려준다 */
    public int takeAmmo(Player player, String ammoId, int amount) {
        PlayerInventory inv = player.getInventory();
        int left = amount;
        ItemStack[] contents = inv.getStorageContents();
        for (int i = 0; i < contents.length && left > 0; i++) {
            ItemStack it = contents[i];
            if (!ammoId.equals(ammoIdOf(it))) continue;
            int take = Math.min(left, it.getAmount());
            it.setAmount(it.getAmount() - take);
            left -= take;
        }
        inv.setStorageContents(contents);
        if (left > 0) {
            ItemStack off = inv.getItemInOffHand();
            if (ammoId.equals(ammoIdOf(off))) {
                int take = Math.min(left, off.getAmount());
                off.setAmount(off.getAmount() - take);
                inv.setItemInOffHand(off);
                left -= take;
            }
        }
        return amount - left;
    }

    // ───────── 파츠 ─────────

    public ItemStack createPart(AttachmentDef part) {
        ItemStack item = new ItemStack(part.material());
        item.editMeta(meta -> {
            meta.getPersistentDataContainer().set(Keys.PART_ID, PersistentDataType.STRING, part.id());
            meta.setMaxStackSize(1);
            if (part.itemModel() != null) meta.setItemModel(part.itemModel());
            meta.displayName(plain(part.name(), PART_COLOR));
            List<Component> lore = new ArrayList<>();
            lore.add(line("종류", part.slot().displayName()));
            List<String> fits = new ArrayList<>();
            for (GunDef g : registry.guns().values()) {
                if (part.fits(g)) fits.add(g.name());
            }
            lore.add(line("장착 가능", fits.isEmpty() ? "없음" : String.join(", ", fits.subList(0, Math.min(fits.size(), 4)))
                    + (fits.size() > 4 ? " 외 " + (fits.size() - 4) + "종" : "")));
            for (String effect : effects(part)) lore.add(plain(" " + effect, NamedTextColor.GREEN));
            lore.add(Component.empty());
            lore.add(plain("인벤토리에서 총 위에 놓으면 장착", NamedTextColor.DARK_GRAY));
            meta.lore(lore);
        });
        return item;
    }

    public AttachmentDef partOf(ItemStack item) {
        if (item == null || !item.hasItemMeta()) return null;
        return registry.part(item.getItemMeta().getPersistentDataContainer().get(Keys.PART_ID, PersistentDataType.STRING));
    }

    private static List<String> effects(AttachmentDef p) {
        List<String> out = new ArrayList<>();
        if (p.zoom() > 0) out.add(p.zoom() + "배율 조준");
        if (p.suppressor()) out.add("총소리 감소, 궤적 숨김");
        if (!p.tracer() && !p.suppressor()) out.add("궤적 숨김");
        pct(out, "탄퍼짐", p.spreadMultiplier());
        pct(out, "이동 중 탄퍼짐", p.movingSpreadMultiplier());
        pct(out, "수직 반동", p.recoilVerticalMultiplier());
        pct(out, "수평 반동", p.recoilHorizontalMultiplier());
        pct(out, "장전 시간", p.reloadMultiplier());
        if (p.magMultiplier() != 1.0) out.add("탄창 용량 +" + Math.round((p.magMultiplier() - 1) * 100) + "%");
        return out;
    }

    private static void pct(List<String> out, String label, double mult) {
        if (mult == 1.0) return;
        long v = Math.round((mult - 1) * 100);
        out.add(label + " " + (v > 0 ? "+" : "") + v + "%");
    }

    // ───────── 공통 ─────────

    private static Component plain(String text, TextColor color) {
        return Component.text(text, color).decoration(TextDecoration.ITALIC, false);
    }

    private static Component line(String label, String value) {
        return plain(label + ": ", NamedTextColor.GRAY).append(plain(value, NamedTextColor.WHITE));
    }

    static String fmt(double v) {
        if (v == Math.rint(v)) return String.valueOf((long) v);
        return String.format(Locale.ROOT, "%.1f", v);
    }
}
