package com.mcroyale;

import com.mcroyale.gun.GunCommand;
import com.mcroyale.gun.GunItems;
import com.mcroyale.gun.GunListener;
import com.mcroyale.gun.GunManager;
import com.mcroyale.gun.GunRegistry;
import com.mcroyale.gun.Keys;
import com.mcroyale.gun.PartsService;
import org.bukkit.command.PluginCommand;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

public final class McRoyalePlugin extends JavaPlugin {
    private GunRegistry registry;
    private GunManager guns;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        Keys.init(this);
        registry = new GunRegistry(this);
        registry.load();
        guns = new GunManager(this, registry, new GunItems(registry));
        guns.loadConfig(getConfig());

        getServer().getPluginManager().registerEvents(new GunListener(this, guns, new PartsService(guns)), this);
        PluginCommand cmd = getCommand("gun");
        if (cmd != null) {
            GunCommand executor = new GunCommand(guns, this::reloadGuns);
            cmd.setExecutor(executor);
            cmd.setTabCompleter(executor);
        }
        getServer().getScheduler().runTaskTimer(this, guns::tick, 1L, 1L);
    }

    @Override
    public void onDisable() {
        if (guns != null) {
            guns.flushAll();
            for (Player p : getServer().getOnlinePlayers()) guns.cancelAds(p);
        }
    }

    private void reloadGuns() {
        guns.flushAll();
        reloadConfig();
        registry.load();
        guns.loadConfig(getConfig());
    }
}
