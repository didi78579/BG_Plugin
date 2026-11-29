package com.mcroyale.gun;

import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockDamageEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryAction;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractAtEntityEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public final class GunListener implements Listener {
    private final Plugin plugin;
    private final GunManager manager;
    private final GunItems items;
    private final PartsService partsService;
    /** Q로 아이템을 버릴 때 따라오는 팔 휘두르기를 좌클릭으로 착각하지 않도록 */
    private final Map<UUID, Long> lastDrop = new HashMap<>();

    public GunListener(Plugin plugin, GunManager manager, PartsService partsService) {
        this.plugin = plugin;
        this.manager = manager;
        this.items = manager.items();
        this.partsService = partsService;
    }

    private boolean holdingGun(Player p) {
        return items.gunOf(p.getInventory().getItemInMainHand()) != null;
    }

    // ───────── 클릭 입력 ─────────

    @EventHandler(priority = EventPriority.HIGH)
    public void onInteract(PlayerInteractEvent e) {
        if (e.getHand() != EquipmentSlot.HAND || e.getAction() == Action.PHYSICAL) return;
        Player p = e.getPlayer();
        if (!holdingGun(p)) return;
        e.setUseInteractedBlock(org.bukkit.event.Event.Result.DENY);
        e.setUseItemInHand(org.bukkit.event.Event.Result.DENY);
        switch (e.getAction()) {
            case RIGHT_CLICK_AIR, RIGHT_CLICK_BLOCK -> manager.onAim(p);
            case LEFT_CLICK_AIR, LEFT_CLICK_BLOCK -> {
                // Q로 버릴 때 따라오는 팔 휘두르기는 사격으로 치지 않음
                Long dropped = lastDrop.get(p.getUniqueId());
                if (dropped != null && System.currentTimeMillis() - dropped < 120) return;
                manager.onTrigger(p);
            }
            default -> {
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onInteractEntity(PlayerInteractEntityEvent e) {
        if (e.getHand() != EquipmentSlot.HAND || !holdingGun(e.getPlayer())) return;
        e.setCancelled(true);
        manager.onTrigger(e.getPlayer());
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onInteractAtEntity(PlayerInteractAtEntityEvent e) {
        if (holdingGun(e.getPlayer())) e.setCancelled(true);
    }

    /** 총으로 때리는 근접 공격은 막고, 좌클릭 사격으로 처리 */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onMelee(EntityDamageByEntityEvent e) {
        if (manager.isApplyingBulletDamage()) return;
        if (!(e.getDamager() instanceof Player p) || !holdingGun(p)) return;
        e.setCancelled(true);
        manager.onTrigger(p);
    }

    @EventHandler(ignoreCancelled = true)
    public void onBlockDamage(BlockDamageEvent e) {
        if (holdingGun(e.getPlayer())) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onBlockBreak(BlockBreakEvent e) {
        if (holdingGun(e.getPlayer())) e.setCancelled(true);
    }

    // ───────── 키 입력 ─────────

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onSwapHands(PlayerSwapHandItemsEvent e) {
        Player p = e.getPlayer();
        if (!holdingGun(p)) return;
        e.setCancelled(true);
        if (p.isSneaking()) manager.cycleMode(p);
        else manager.startReload(p);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onHeld(PlayerItemHeldEvent e) {
        Player p = e.getPlayer();
        ItemStack prev = p.getInventory().getItem(e.getPreviousSlot());
        if (prev != null && manager.flush(prev)) p.getInventory().setItem(e.getPreviousSlot(), prev);
        manager.onHandChanged(p);
    }

    /** 웅크리고 Q: 손에 든 총을 버리는 대신 파츠 창 열기 */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDropForParts(PlayerDropItemEvent e) {
        Player p = e.getPlayer();
        lastDrop.put(p.getUniqueId(), System.currentTimeMillis());
        ItemStack stack = e.getItemDrop().getItemStack();
        if (!p.isSneaking() || items.gunOf(stack) == null) return;
        // 손에서 버린 경우에만 (인벤토리 창에서 버린 건 그대로 버림)
        if (!p.getInventory().getItemInMainHand().getType().isAir()) return;
        if (p.getOpenInventory().getTopInventory().getHolder(false) instanceof PartsGui) return;
        e.setCancelled(true);
        plugin.getServer().getScheduler().runTask(plugin, () -> openParts(p));
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDrop(PlayerDropItemEvent e) {
        ItemStack stack = e.getItemDrop().getItemStack();
        if (items.gunOf(stack) == null) return;
        if (manager.flush(stack)) e.getItemDrop().setItemStack(stack);
        manager.onHandChanged(e.getPlayer());
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent e) {
        for (ItemStack drop : e.getDrops()) {
            if (drop != null) manager.flush(drop);
        }
        manager.onHandChanged(e.getPlayer());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        manager.onQuit(e.getPlayer());
        lastDrop.remove(e.getPlayer().getUniqueId());
    }

    // ───────── 파츠 ─────────

    private void openParts(Player p) {
        if (items.gunOf(p.getInventory().getItemInMainHand()) == null) return;
        manager.cancelAds(p);
        PartsGui gui = new PartsGui(items, p, p.getInventory().getHeldItemSlot());
        p.openInventory(gui.getInventory());
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onClick(InventoryClickEvent e) {
        if (!(e.getWhoClicked() instanceof Player p)) return;
        Inventory top = e.getView().getTopInventory();
        if (top.getHolder(false) instanceof PartsGui gui) {
            handleGuiClick(e, p, gui, top);
            return;
        }
        // 일반 인벤토리: 파츠를 커서에 들고 총을 클릭하면 장착
        ItemStack cursor = e.getCursor();
        ItemStack current = e.getCurrentItem();
        AttachmentDef part = items.partOf(cursor);
        if (part == null || current == null || items.gunOf(current) == null) return;
        if (e.getClick() != ClickType.LEFT && e.getClick() != ClickType.RIGHT) return;
        if (e.getClickedInventory() == null || e.getClickedInventory() != e.getView().getBottomInventory()) return;
        e.setCancelled(true);
        if (!partsService.canFit(current, part)) {
            p.sendActionBar(net.kyori.adventure.text.Component.text("이 총에는 " + part.name() + "을(를) 달 수 없습니다",
                    net.kyori.adventure.text.format.NamedTextColor.RED));
            return;
        }
        int slot = e.getSlot();
        Inventory clicked = e.getClickedInventory();
        plugin.getServer().getScheduler().runTask(plugin, () -> {
            ItemStack gun = clicked.getItem(slot);
            ItemStack cur = p.getItemOnCursor();
            AttachmentDef again = items.partOf(cur);
            if (gun == null || again == null || !partsService.canFit(gun, again)) return;
            ItemStack old = partsService.install(p, gun, again);
            clicked.setItem(slot, gun);
            if (cur.getAmount() > 1) {
                cur.setAmount(cur.getAmount() - 1);
                p.setItemOnCursor(cur);
                PartsService.give(p, old);
            } else {
                p.setItemOnCursor(old);
            }
        });
    }

    private void handleGuiClick(InventoryClickEvent e, Player p, PartsGui gui, Inventory top) {
        if (e.getAction() == InventoryAction.COLLECT_TO_CURSOR) {
            e.setCancelled(true);
            return;
        }
        boolean topClick = e.getClickedInventory() == top;
        if (!topClick) {
            // 아래 인벤토리: 총 자체를 움직이면 창을 닫음, Shift+클릭한 파츠는 바로 장착
            if (e.getSlot() == gui.gunSlot() || e.getHotbarButton() == gui.gunSlot()) {
                e.setCancelled(true);
                return;
            }
            if (!e.isShiftClick()) return;
            e.setCancelled(true);
            AttachmentDef part = items.partOf(e.getCurrentItem());
            if (part == null) return;
            int slot = e.getSlot();
            Inventory bottom = e.getClickedInventory();
            plugin.getServer().getScheduler().runTask(plugin, () -> {
                ItemStack gun = gui.currentGun(p);
                ItemStack partItem = bottom.getItem(slot);
                AttachmentDef again = items.partOf(partItem);
                if (gun == null || again == null) {
                    p.closeInventory();
                    return;
                }
                if (!partsService.canFit(gun, again)) {
                    p.sendActionBar(net.kyori.adventure.text.Component.text("이 총에는 " + again.name() + "을(를) 달 수 없습니다",
                            net.kyori.adventure.text.format.NamedTextColor.RED));
                    return;
                }
                partItem.setAmount(partItem.getAmount() - 1);
                bottom.setItem(slot, partItem.getAmount() <= 0 ? null : partItem);
                ItemStack old = partsService.install(p, gun, again);
                p.getInventory().setItem(gui.gunSlot(), gun);
                PartsService.give(p, old);
                gui.render(p);
            });
            return;
        }
        e.setCancelled(true);
        AttachmentSlot slot = AttachmentSlot.byGuiIndex(e.getSlot());
        if (slot == null) return;
        plugin.getServer().getScheduler().runTask(plugin, () -> {
            ItemStack gun = gui.currentGun(p);
            if (gun == null) {
                p.closeInventory();
                return;
            }
            ItemStack cursor = p.getItemOnCursor();
            AttachmentDef part = items.partOf(cursor);
            if (part != null) {
                if (part.slot() != slot || !partsService.canFit(gun, part)) {
                    p.sendActionBar(net.kyori.adventure.text.Component.text("이 칸에는 " + part.name() + "을(를) 달 수 없습니다",
                            net.kyori.adventure.text.format.NamedTextColor.RED));
                    return;
                }
                ItemStack old = partsService.install(p, gun, part);
                if (cursor.getAmount() > 1) {
                    cursor.setAmount(cursor.getAmount() - 1);
                    p.setItemOnCursor(cursor);
                    PartsService.give(p, old);
                } else {
                    p.setItemOnCursor(old);
                }
            } else if (cursor.getType().isAir()) {
                ItemStack removed = partsService.remove(p, gun, slot);
                if (removed == null) return;
                PartsService.give(p, removed);
            } else {
                return;
            }
            p.getInventory().setItem(gui.gunSlot(), gun);
            gui.render(p);
        });
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onDrag(InventoryDragEvent e) {
        Inventory top = e.getView().getTopInventory();
        if (!(top.getHolder(false) instanceof PartsGui)) return;
        for (int raw : e.getRawSlots()) {
            if (raw < top.getSize()) {
                e.setCancelled(true);
                return;
            }
        }
    }
}
