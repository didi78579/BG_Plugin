package com.mcroyale.gun;

import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.logging.Logger;

/** guns.yml / ammo.yml / attachments.yml 을 읽어 들인다 */
public final class GunRegistry {
    private final JavaPlugin plugin;
    private final Logger log;
    private final Map<String, GunDef> guns = new LinkedHashMap<>();
    private final Map<String, AmmoType> ammo = new LinkedHashMap<>();
    private final Map<String, AttachmentDef> parts = new LinkedHashMap<>();

    public GunRegistry(JavaPlugin plugin) {
        this.plugin = plugin;
        this.log = plugin.getLogger();
    }

    public void load() {
        guns.clear();
        ammo.clear();
        parts.clear();
        loadAmmo(yaml("ammo.yml"));
        loadParts(yaml("attachments.yml"));
        loadGuns(yaml("guns.yml"));
        log.info("총기 " + guns.size() + "종, 탄약 " + ammo.size() + "종, 파츠 " + parts.size() + "종을 불러왔습니다.");
    }

    private YamlConfiguration yaml(String name) {
        File file = new File(plugin.getDataFolder(), name);
        if (!file.exists()) plugin.saveResource(name, false);
        return YamlConfiguration.loadConfiguration(file);
    }

    private void loadAmmo(YamlConfiguration cfg) {
        for (String id : cfg.getKeys(false)) {
            ConfigurationSection s = cfg.getConfigurationSection(id);
            if (s == null) continue;
            ammo.put(id, new AmmoType(id, s.getString("name", id), material(s, "material", Material.IRON_NUGGET)));
        }
    }

    private void loadParts(YamlConfiguration cfg) {
        for (String id : cfg.getKeys(false)) {
            ConfigurationSection s = cfg.getConfigurationSection(id);
            if (s == null) continue;
            AttachmentSlot slot;
            try {
                slot = AttachmentSlot.valueOf(s.getString("slot", "").toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException e) {
                log.warning("파츠 " + id + ": 알 수 없는 slot '" + s.getString("slot") + "'");
                continue;
            }
            parts.put(id, new AttachmentDef(
                    id,
                    s.getString("name", id),
                    slot,
                    material(s, "material", Material.IRON_INGOT),
                    key(s.getString("item-model")),
                    lower(s.getStringList("compatible")),
                    s.getDouble("spread", 1.0),
                    s.getDouble("moving-spread", 1.0),
                    s.getDouble("recoil-v", 1.0),
                    s.getDouble("recoil-h", 1.0),
                    s.getDouble("mag", 1.0),
                    s.getDouble("reload", 1.0),
                    s.getInt("zoom", 0),
                    s.getBoolean("suppress", false),
                    s.getBoolean("tracer", true)));
        }
    }

    private void loadGuns(YamlConfiguration cfg) {
        for (String id : cfg.getKeys(false)) {
            ConfigurationSection s = cfg.getConfigurationSection(id);
            if (s == null) continue;
            GunCategory category;
            try {
                category = GunCategory.valueOf(s.getString("category", "").toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException e) {
                log.warning("총 " + id + ": 알 수 없는 category '" + s.getString("category") + "'");
                continue;
            }
            String ammoId = s.getString("ammo", "");
            if (!ammo.containsKey(ammoId)) {
                log.warning("총 " + id + ": ammo.yml 에 없는 탄약 '" + ammoId + "'");
                continue;
            }
            List<FireMode> modes = new ArrayList<>();
            for (String m : s.getStringList("modes")) {
                try {
                    modes.add(FireMode.valueOf(m.toUpperCase(Locale.ROOT)));
                } catch (IllegalArgumentException e) {
                    log.warning("총 " + id + ": 알 수 없는 발사 모드 '" + m + "'");
                }
            }
            if (modes.isEmpty()) modes.add(FireMode.SINGLE);
            Set<AttachmentSlot> slots = EnumSet.noneOf(AttachmentSlot.class);
            for (String sl : s.getStringList("slots")) {
                try {
                    slots.add(AttachmentSlot.valueOf(sl.toUpperCase(Locale.ROOT)));
                } catch (IllegalArgumentException e) {
                    log.warning("총 " + id + ": 알 수 없는 파츠 칸 '" + sl + "'");
                }
            }
            double spread = s.getDouble("spread", 2.0);
            guns.put(id, new GunDef(
                    id,
                    s.getString("name", id),
                    category,
                    lower(s.getStringList("tags")),
                    ammoId,
                    material(s, "material", Material.IRON_HOE),
                    key(s.getString("item-model")),
                    s.getDouble("damage", 4.0),
                    Math.max(1, s.getInt("pellets", 1)),
                    s.getDouble("headshot", 2.0),
                    Math.max(1, s.getInt("rpm", 600)),
                    Math.max(1, s.getInt("mag", 30)),
                    s.getDouble("reload", 2.5),
                    s.getDouble("range", 100),
                    s.getDouble("falloff-start", 40),
                    s.getDouble("min-damage", 0.5),
                    spread,
                    s.contains("ads-spread") ? s.getDouble("ads-spread") : -1,
                    s.getDouble("recoil-v", 1.0),
                    s.getDouble("recoil-h", 0.5),
                    List.copyOf(modes),
                    slots,
                    Math.max(1, s.getInt("burst", 3)),
                    s.getString("sound", "entity.firework_rocket.blast"),
                    (float) s.getDouble("volume", 4.0),
                    (float) s.getDouble("pitch", 1.2)));
        }
    }

    private Material material(ConfigurationSection s, String path, Material def) {
        String name = s.getString(path);
        if (name == null) return def;
        Material m = Material.matchMaterial(name);
        if (m == null || !m.isItem()) {
            log.warning(s.getCurrentPath() + ": 알 수 없는 material '" + name + "', " + def + " 사용");
            return def;
        }
        return m;
    }

    private NamespacedKey key(String raw) {
        if (raw == null || raw.isBlank()) return null;
        NamespacedKey k = NamespacedKey.fromString(raw);
        if (k == null) log.warning("잘못된 item-model 키: " + raw);
        return k;
    }

    private static Set<String> lower(List<String> list) {
        Set<String> out = new HashSet<>();
        for (String s : list) out.add(s.toLowerCase(Locale.ROOT));
        return Set.copyOf(out);
    }

    public GunDef gun(String id) {
        return id == null ? null : guns.get(id);
    }

    public AmmoType ammo(String id) {
        return id == null ? null : ammo.get(id);
    }

    public AttachmentDef part(String id) {
        return id == null ? null : parts.get(id);
    }

    public Map<String, GunDef> guns() {
        return guns;
    }

    public Map<String, AmmoType> ammoTypes() {
        return ammo;
    }

    public Map<String, AttachmentDef> parts() {
        return parts;
    }
}
