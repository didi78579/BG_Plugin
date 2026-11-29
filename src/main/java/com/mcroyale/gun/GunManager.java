package com.mcroyale.gun;

import com.mcroyale.anim.GunPose;
import io.papermc.paper.math.Angle;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Color;
import org.bukkit.FluidCollisionMode;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.damage.DamageSource;
import org.bukkit.damage.DamageType;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 사격, 장전, 정조준, 반동 처리.
 * 탄창 잔탄은 사격 중에는 메모리(ammoCache)에만 기록하고, 사격을 멈추면 아이템에 저장한다.
 * (아이템 데이터가 바뀔 때마다 손에 든 아이템이 내려갔다 올라오는 모션이 생기기 때문)
 */
public final class GunManager {
    private static final TextColor HUD = TextColor.color(0xF2C14E);

    private final JavaPlugin plugin;
    private final GunRegistry registry;
    private final GunItems items;
    private final Map<UUID, PlayerGunState> states = new HashMap<>();
    private final Map<String, Integer> ammoCache = new HashMap<>();
    private long tick;
    private GunPose pose = GunPose.NONE;
    private boolean applyingBulletDamage;

    // config.yml
    private boolean creativeInfinite;
    private boolean autoReload;
    private long triggerHoldMs;   // 좌클릭 한 번이 연사로 이어지는 시간
    private boolean aimHold;      // true: 우클릭을 누르고 있는 동안만 조준, false: 누를 때마다 전환
    private long aimHoldMs;
    private double adsSpread, movingSpread, airborneSpread, sneakingSpread;
    private double adsRecoil, sneakingRecoil;
    private boolean tracerEnabled;
    private final Map<Integer, Integer> zoomSlowness = new HashMap<>();

    public GunManager(JavaPlugin plugin, GunRegistry registry, GunItems items) {
        this.plugin = plugin;
        this.registry = registry;
        this.items = items;
    }

    public void loadConfig(FileConfiguration c) {
        creativeInfinite = c.getBoolean("creative-infinite-ammo", true);
        autoReload = c.getBoolean("auto-reload", true);
        triggerHoldMs = c.getLong("click-fire-ms", 230);
        aimHold = !"toggle".equalsIgnoreCase(c.getString("aim-mode", "hold"));
        aimHoldMs = c.getLong("aim-hold-ms", 320);
        items.setHideSwing(c.getBoolean("hide-swing-animation", true));
        adsSpread = c.getDouble("spread.ads", 0.35);
        movingSpread = c.getDouble("spread.moving", 1.6);
        airborneSpread = c.getDouble("spread.airborne", 2.5);
        sneakingSpread = c.getDouble("spread.sneaking", 0.75);
        adsRecoil = c.getDouble("recoil.ads", 0.85);
        sneakingRecoil = c.getDouble("recoil.sneaking", 0.8);
        tracerEnabled = c.getBoolean("tracer", true);
        zoomSlowness.clear();
        var sec = c.getConfigurationSection("zoom-slowness");
        if (sec != null) {
            for (String k : sec.getKeys(false)) {
                try {
                    zoomSlowness.put(Integer.parseInt(k), sec.getInt(k));
                } catch (NumberFormatException ignored) {
                }
            }
        }
    }

    public GunPose pose() {
        return pose;
    }

    public void setPose(GunPose pose) {
        this.pose = pose == null ? GunPose.NONE : pose;
    }

    public GunItems items() {
        return items;
    }

    public GunRegistry registry() {
        return registry;
    }

    public boolean isApplyingBulletDamage() {
        return applyingBulletDamage;
    }

    private PlayerGunState state(Player p) {
        return states.computeIfAbsent(p.getUniqueId(), k -> new PlayerGunState());
    }

    // ───────── 잔탄 ─────────

    public int ammo(ItemStack gunItem) {
        String uuid = items.uuidOf(gunItem);
        Integer cached = uuid == null ? null : ammoCache.get(uuid);
        return cached != null ? cached : items.storedAmmo(gunItem);
    }

    private void setAmmoCached(ItemStack gunItem, int value) {
        String uuid = items.uuidOf(gunItem);
        if (uuid != null) ammoCache.put(uuid, value);
    }

    /** 메모리의 잔탄을 아이템에 기록. 기록했으면 true */
    public boolean flush(ItemStack gunItem) {
        if (ammoCache.isEmpty() || items.gunOf(gunItem) == null) return false;
        Integer cached = ammoCache.remove(items.uuidOf(gunItem));
        if (cached == null) return false;
        items.setStoredAmmo(gunItem, cached);
        return true;
    }

    public void flushInventory(Player p) {
        if (ammoCache.isEmpty()) return;
        ItemStack[] contents = p.getInventory().getContents();
        boolean changed = false;
        for (ItemStack it : contents) {
            if (it != null) changed |= flush(it);
        }
        if (changed) p.getInventory().setContents(contents);
    }

    public void flushAll() {
        for (Player p : plugin.getServer().getOnlinePlayers()) flushInventory(p);
        ammoCache.clear();
    }

    // ───────── 입력 ─────────

    /**
     * 좌클릭 (사격).
     * 마인크래프트는 왼쪽 버튼을 "누르고 있는지"를 서버에 알려주지 않기 때문에,
     * 연사 모드에서는 클릭 한 번마다 click-fire-ms 동안 계속 쏜다. 빠르게 연타하면 끊김 없이 연사된다.
     */
    public void onTrigger(Player p) {
        ItemStack item = p.getInventory().getItemInMainHand();
        GunDef gun = items.gunOf(item);
        if (gun == null) return;
        PlayerGunState st = state(p);
        long now = System.currentTimeMillis();
        if (now - st.lastTriggerMs < 30) return; // 같은 틱에 두 번 들어온 클릭
        st.lastTriggerMs = now;
        FireMode mode = items.mode(item, gun);
        if (mode == FireMode.BURST) {
            if (st.burstRemaining > 0 || now < st.nextShotMs + 120) return;
            st.burstRemaining = gun.burstCount();
        }
        // 단발: 클릭할 때마다 발사 / 연사: 첫 발은 즉시, 이후는 tick()
        tryFire(p, item, gun, st, now);
    }

    /** 우클릭 (조준). 누르고 있으면 클라이언트가 약 0.2초마다 다시 보낸다 */
    public void onAim(Player p) {
        ItemStack item = p.getInventory().getItemInMainHand();
        GunDef gun = items.gunOf(item);
        if (gun == null) return;
        PlayerGunState st = state(p);
        long now = System.currentTimeMillis();
        boolean newPress = now - st.lastAimMs > aimHoldMs;
        st.lastAimMs = now;
        if (aimHold) {
            setAds(p, st, true, items.stats(item, gun));
        } else if (newPress) {
            setAds(p, st, !st.ads, items.stats(item, gun));
        }
    }

    private void setAds(Player p, PlayerGunState st, boolean on, GunStats stats) {
        if (st.ads == on) return;
        st.ads = on;
        if (on) {
            int amp = zoomSlowness.getOrDefault(stats == null ? 0 : stats.zoom(), 0);
            p.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, PotionEffect.INFINITE_DURATION, amp, false, false, false));
            p.playSound(p.getLocation(), "item.spyglass.use", SoundCategory.PLAYERS, 0.6f, 1.4f);
        } else {
            PotionEffect cur = p.getPotionEffect(PotionEffectType.SLOWNESS);
            if (cur != null && cur.isInfinite()) p.removePotionEffect(PotionEffectType.SLOWNESS);
        }
    }

    public void cancelAds(Player p) {
        PlayerGunState st = states.get(p.getUniqueId());
        if (st != null) setAds(p, st, false, null);
    }

    /** F (장전) */
    public void startReload(Player p) {
        ItemStack item = p.getInventory().getItemInMainHand();
        GunDef gun = items.gunOf(item);
        if (gun == null) return;
        PlayerGunState st = state(p);
        if (st.reloading()) return;
        GunStats stats = items.stats(item, gun);
        int current = ammo(item);
        if (current >= stats.magSize()) {
            p.sendActionBar(Component.text("탄창이 가득 찼습니다", NamedTextColor.GRAY));
            return;
        }
        if (!infiniteAmmo(p) && items.countAmmo(p, gun.ammoId()) <= 0) {
            AmmoType type = registry.ammo(gun.ammoId());
            p.sendActionBar(Component.text((type == null ? gun.ammoId() : type.name()) + "이 없습니다", NamedTextColor.RED));
            p.playSound(p.getLocation(), "block.dispenser.fail", SoundCategory.PLAYERS, 0.6f, 1.6f);
            return;
        }
        st.burstRemaining = 0;
        st.reloadGunUuid = items.uuidOf(item);
        st.reloadSlot = p.getInventory().getHeldItemSlot();
        st.reloadStartTick = tick;
        st.reloadEndTick = tick + stats.reloadTicks();
        p.playSound(p.getLocation(), "item.crossbow.loading_start", SoundCategory.PLAYERS, 0.8f, 1.2f);
        pose.onReloadStart(p, stats.reloadTicks());
    }

    /** 웅크리고 F (발사 모드 전환) */
    public void cycleMode(Player p) {
        ItemStack item = p.getInventory().getItemInMainHand();
        GunDef gun = items.gunOf(item);
        if (gun == null) return;
        if (gun.modes().size() < 2) {
            p.sendActionBar(Component.text(gun.name() + "은(는) " + gun.modes().getFirst().displayName() + "만 가능합니다", NamedTextColor.GRAY));
            return;
        }
        FireMode cur = items.mode(item, gun);
        FireMode next = gun.modes().get((gun.modes().indexOf(cur) + 1) % gun.modes().size());
        flush(item);
        items.setMode(item, next);
        p.getInventory().setItemInMainHand(item);
        state(p).burstRemaining = 0;
        p.playSound(p.getLocation(), "block.lever.click", SoundCategory.PLAYERS, 0.7f, 1.8f);
        p.sendActionBar(Component.text("발사 모드: " + next.displayName(), HUD));
    }

    /** 들고 있는 슬롯이 바뀌거나 아이템을 버릴 때 */
    public void onHandChanged(Player p) {
        PlayerGunState st = states.get(p.getUniqueId());
        if (st == null) return;
        st.burstRemaining = 0;
        st.lastTriggerMs = 0;
        if (st.reloading()) {
            st.cancelReload();
            p.sendActionBar(Component.text("장전 취소", NamedTextColor.GRAY));
        }
        setAds(p, st, false, null);
    }

    public void onQuit(Player p) {
        flushInventory(p);
        cancelAds(p);
        states.remove(p.getUniqueId());
        pose.remove(p);
    }

    private boolean infiniteAmmo(Player p) {
        return creativeInfinite && p.getGameMode() == GameMode.CREATIVE;
    }

    // ───────── 매 틱 ─────────

    public void tick() {
        tick++;
        long now = System.currentTimeMillis();
        for (Player p : plugin.getServer().getOnlinePlayers()) {
            PlayerGunState st = states.get(p.getUniqueId());
            ItemStack item = p.getInventory().getItemInMainHand();
            GunDef gun = items.gunOf(item);
            pose.update(p, gun != null, st != null && st.ads, st != null && st.reloading());
            if (gun != null && (tick % 10 == 0)) {
                ItemStack upgraded = items.upgrade(item);
                if (upgraded != null) {
                    p.getInventory().setItemInMainHand(upgraded);
                    item = upgraded;
                }
            }
            if (st == null) {
                if (gun != null) showHud(p, item, gun, null);
                continue;
            }
            if (gun == null) {
                if (st.ads || st.reloading()) onHandChanged(p);
                continue;
            }
            if (aimHold && st.ads && now - st.lastAimMs > aimHoldMs) setAds(p, st, false, null);
            if (st.reloading()) {
                if (!st.reloadGunUuid.equals(items.uuidOf(item)) || st.reloadSlot != p.getInventory().getHeldItemSlot()) {
                    onHandChanged(p);
                } else if (tick >= st.reloadEndTick) {
                    finishReload(p, item, gun, st);
                }
            } else {
                FireMode mode = items.mode(item, gun);
                boolean held = now - st.lastTriggerMs <= triggerHoldMs;
                if ((mode == FireMode.AUTO && held) || st.burstRemaining > 0) {
                    int guard = 0;
                    while (now >= st.nextShotMs && guard++ < 3) {
                        if (!tryFire(p, item, gun, st, now)) break;
                        if (st.burstRemaining == 0 && mode == FireMode.BURST) break;
                    }
                }
                // 사격을 멈추고 잠시 지나면 잔탄을 아이템에 저장
                if (!held && st.burstRemaining == 0 && now - st.lastShotMs > 400 && flush(item)) {
                    p.getInventory().setItemInMainHand(item);
                }
            }
            showHud(p, item, gun, st);
        }
    }

    private void showHud(Player p, ItemStack item, GunDef gun, PlayerGunState st) {
        GunStats stats = items.stats(item, gun);
        if (st != null && st.reloading()) {
            double progress = (double) (tick - st.reloadStartTick) / Math.max(1, st.reloadEndTick - st.reloadStartTick);
            int filled = (int) Math.round(Math.min(1, progress) * 10);
            p.sendActionBar(Component.text("장전 중 ", NamedTextColor.GRAY)
                    .append(Component.text("■".repeat(filled), HUD))
                    .append(Component.text("■".repeat(10 - filled), NamedTextColor.DARK_GRAY)));
            return;
        }
        int ammo = ammo(item);
        String reserve = infiniteAmmo(p) ? "∞" : String.valueOf(items.countAmmo(p, gun.ammoId()));
        NamedTextColor ammoColor = ammo == 0 ? NamedTextColor.RED : ammo <= stats.magSize() / 4 ? NamedTextColor.GOLD : NamedTextColor.WHITE;
        p.sendActionBar(Component.text(gun.name() + "  ", HUD)
                .append(Component.text(items.mode(item, gun).displayName() + "  ", NamedTextColor.GRAY))
                .append(Component.text(ammo, ammoColor))
                .append(Component.text(" / " + reserve, NamedTextColor.GRAY)));
    }

    private void finishReload(Player p, ItemStack item, GunDef gun, PlayerGunState st) {
        st.cancelReload();
        GunStats stats = items.stats(item, gun);
        int current = ammo(item);
        int need = Math.max(0, stats.magSize() - current);
        int got = infiniteAmmo(p) ? need : items.takeAmmo(p, gun.ammoId(), need);
        setAmmoCached(item, current + got);
        flush(item);
        p.getInventory().setItemInMainHand(item);
        p.playSound(p.getLocation(), "item.crossbow.loading_end", SoundCategory.PLAYERS, 0.8f, 1.3f);
    }

    // ───────── 사격 ─────────

    /** 발사 간격과 잔탄을 확인하고 한 발 쏜다. 쐈으면 true */
    private boolean tryFire(Player p, ItemStack item, GunDef gun, PlayerGunState st, long now) {
        if (st.reloading() || now < st.nextShotMs) return false;
        GunStats stats = items.stats(item, gun);
        int ammo = ammo(item);
        if (ammo <= 0) {
            st.burstRemaining = 0;
            st.nextShotMs = now + 250;
            p.playSound(p.getLocation(), "block.lever.click", SoundCategory.PLAYERS, 0.8f, 2.0f);
            if (autoReload) startReload(p);
            return false;
        }
        long interval = gun.shotIntervalMs();
        st.nextShotMs = Math.max(st.nextShotMs, now - interval) + interval;
        st.lastShotMs = now;
        if (st.burstRemaining > 0) st.burstRemaining--;
        setAmmoCached(item, ammo - 1);
        shoot(p, gun, stats, st);
        pose.onShoot(p, st.ads);
        return true;
    }

    private void shoot(Player p, GunDef gun, GunStats stats, PlayerGunState st) {
        World world = p.getWorld();
        Location eye = p.getEyeLocation();

        // 탄퍼짐 (도)
        double spread;
        if (st.ads) {
            spread = gun.adsSpread() >= 0 ? gun.adsSpread() : gun.spread() * adsSpread;
        } else {
            spread = gun.spread();
        }
        spread *= stats.spreadMultiplier();
        Vector vel = p.getVelocity();
        boolean moving = vel.getX() * vel.getX() + vel.getZ() * vel.getZ() > 0.004 || p.isSprinting();
        if (!p.isOnGround() && !p.isInsideVehicle()) spread *= airborneSpread;
        else if (moving) spread *= movingSpread * stats.movingSpreadMultiplier();
        if (p.isSneaking()) spread *= sneakingSpread;

        Map<LivingEntity, double[]> hits = new HashMap<>(); // 대상 → {피해 합계, 헤드샷 여부}
        for (int i = 0; i < gun.pellets(); i++) {
            Vector dir = applySpread(eye.getDirection(), spread);
            traceBullet(p, gun, stats, eye, dir, hits);
        }

        applyingBulletDamage = true;
        try {
            for (Map.Entry<LivingEntity, double[]> e : hits.entrySet()) {
                LivingEntity target = e.getKey();
                double dmg = e.getValue()[0];
                boolean head = e.getValue()[1] > 0;
                target.setNoDamageTicks(0);
                DamageSource source = DamageSource.builder(DamageType.ARROW)
                        .withCausingEntity(p)
                        .withDirectEntity(p)
                        .build();
                target.damage(dmg, source);
                target.setVelocity(target.getVelocity().multiply(0.6)); // 넉백 약화
                p.playSound(p.getLocation(), head ? "entity.arrow.hit_player" : "entity.player.hurt_sweet_berry_bush",
                        SoundCategory.PLAYERS, head ? 0.9f : 0.4f, head ? 1.8f : 1.4f);
            }
        } finally {
            applyingBulletDamage = false;
        }

        // 소리
        if (stats.suppressed()) {
            world.playSound(eye, "entity.arrow.shoot", SoundCategory.PLAYERS, 1.2f, 1.8f);
        } else {
            world.playSound(eye, gun.sound(), SoundCategory.PLAYERS, gun.volume(), gun.pitch());
            Location muzzle = eye.clone().add(eye.getDirection().multiply(0.8));
            world.spawnParticle(Particle.SMOKE, muzzle, 2, 0.02, 0.02, 0.02, 0.01);
        }

        // 반동
        double mult = (st.ads ? adsRecoil : 1.0) * (p.isSneaking() ? sneakingRecoil : 1.0);
        double up = stats.recoilVertical() * mult * (0.85 + ThreadLocalRandom.current().nextDouble() * 0.3);
        double side = stats.recoilHorizontal() * mult * (ThreadLocalRandom.current().nextDouble() * 2 - 1);
        applyRecoil(p, (float) side, (float) up);
    }

    private void traceBullet(Player p, GunDef gun, GunStats stats, Location eye, Vector dir, Map<LivingEntity, double[]> hits) {
        World world = eye.getWorld();
        RayTraceResult r = world.rayTrace(eye, dir, gun.range(), FluidCollisionMode.NEVER, true, 0.1,
                e -> e instanceof LivingEntity le && e != p && !le.isDead()
                        && !(e instanceof Player tp && tp.getGameMode() == GameMode.SPECTATOR)
                        && !(e instanceof org.bukkit.entity.ArmorStand as && as.isMarker()));
        Vector start = eye.toVector();
        Vector end = r == null ? start.clone().add(dir.clone().multiply(gun.range())) : r.getHitPosition();
        double distance = start.distance(end);

        if (tracerEnabled && stats.tracer()) {
            Particle.DustOptions dust = new Particle.DustOptions(Color.fromRGB(255, 230, 150), 0.35f);
            for (double d = 1.5; d < distance; d += 1.2) {
                Vector pt = start.clone().add(dir.clone().multiply(d));
                world.spawnParticle(Particle.DUST, pt.getX(), pt.getY(), pt.getZ(), 1, 0, 0, 0, 0, dust, true);
            }
        }
        if (r == null) return;

        Entity hitEntity = r.getHitEntity();
        if (hitEntity instanceof LivingEntity target) {
            double dmg = gun.damage() * falloff(gun, distance);
            double relY = end.getY() - target.getLocation().getY();
            boolean head = relY >= target.getHeight() * 0.75;
            if (head) dmg *= gun.headshotMultiplier();
            double[] acc = hits.computeIfAbsent(target, k -> new double[2]);
            acc[0] += dmg;
            if (head) acc[1] = 1;
            world.spawnParticle(Particle.DAMAGE_INDICATOR, end.getX(), end.getY(), end.getZ(), head ? 3 : 1, 0.05, 0.05, 0.05, 0.05);
        } else {
            Block block = r.getHitBlock();
            if (block != null) {
                world.spawnParticle(Particle.BLOCK, end.getX(), end.getY(), end.getZ(), 4, 0.05, 0.05, 0.05, 0.1, block.getBlockData());
                world.playSound(end.toLocation(world), block.getBlockSoundGroup().getHitSound(), SoundCategory.BLOCKS, 0.5f, 1.2f);
            }
        }
    }

    private static double falloff(GunDef gun, double distance) {
        if (distance <= gun.falloffStart()) return 1.0;
        double t = Math.min(1.0, (distance - gun.falloffStart()) / Math.max(1e-6, gun.range() - gun.falloffStart()));
        return 1.0 - t * (1.0 - gun.minDamageMultiplier());
    }

    private static Vector applySpread(Vector dir, double degrees) {
        if (degrees <= 0) return dir.clone().normalize();
        ThreadLocalRandom rnd = ThreadLocalRandom.current();
        // 원뿔 안에서 균일하지 않게(가운데에 몰리도록) 퍼뜨림
        double angle = Math.toRadians(degrees) * Math.sqrt(rnd.nextDouble()) * (rnd.nextBoolean() ? 1 : 0.6);
        double roll = rnd.nextDouble() * Math.PI * 2;
        Vector d = dir.clone().normalize();
        Vector up = Math.abs(d.getY()) > 0.99 ? new Vector(1, 0, 0) : new Vector(0, 1, 0);
        Vector right = d.clone().crossProduct(up).normalize();
        Vector realUp = right.clone().crossProduct(d).normalize();
        Vector offset = right.multiply(Math.cos(roll)).add(realUp.multiply(Math.sin(roll))).multiply(Math.tan(angle));
        return d.add(offset).normalize();
    }

    /** 현재 시점 기준 상대 회전이라 마우스 움직임과 자연스럽게 섞인다 */
    private static void applyRecoil(Player p, float yawDelta, float pitchUp) {
        p.setRotation(Angle.relative(yawDelta), Angle.relative(-pitchUp));
    }
}
