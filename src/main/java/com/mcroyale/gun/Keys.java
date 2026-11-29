package com.mcroyale.gun;

import org.bukkit.NamespacedKey;
import org.bukkit.plugin.Plugin;

public final class Keys {
    public static NamespacedKey GUN_ID;
    public static NamespacedKey GUN_UUID;
    public static NamespacedKey AMMO;
    public static NamespacedKey MODE;
    public static NamespacedKey PARTS;
    public static NamespacedKey AMMO_ID;
    public static NamespacedKey PART_ID;
    public static NamespacedKey ATTACK_SPEED;

    private Keys() {
    }

    public static void init(Plugin plugin) {
        GUN_ID = new NamespacedKey(plugin, "gun_id");
        GUN_UUID = new NamespacedKey(plugin, "gun_uuid");
        AMMO = new NamespacedKey(plugin, "ammo");
        MODE = new NamespacedKey(plugin, "mode");
        PARTS = new NamespacedKey(plugin, "parts");
        AMMO_ID = new NamespacedKey(plugin, "ammo_id");
        PART_ID = new NamespacedKey(plugin, "part_id");
        ATTACK_SPEED = new NamespacedKey(plugin, "no_swing_delay");
    }
}
