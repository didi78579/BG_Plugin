package com.mcroyale;

import com.mcroyale.anim.GunPose;
import com.mcroyale.gun.GunCommand;
import com.mcroyale.gun.GunItems;
import com.mcroyale.gun.GunListener;
import com.mcroyale.gun.GunManager;
import com.mcroyale.gun.GunRegistry;
import com.mcroyale.gun.Keys;
import com.mcroyale.gun.PartsService;
import org.bukkit.command.PluginCommand;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.plugin.java.JavaPlugin;

public final class McRoyalePlugin extends JavaPlugin implements Listener {
    private GunRegistry registry;
    private GunManager guns;
    private GunPose pose = GunPose.NONE;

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

        // 3인칭 총 모션 (ModelEngine). ModelEngine 이 먼저 켜지도록 softdepend
        pose = GunPose.create(this);
        guns.setPose(pose);
        getServer().getPluginManager().registerEvents(this, this);
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        pose.onJoin(e.getPlayer());
    }

    @EventHandler
    public void onPackStatus(org.bukkit.event.player.PlayerResourcePackStatusEvent e) {
        getLogger().info(e.getPlayer().getName() + " 리소스팩 " + e.getID() + ": " + e.getStatus());
    }

    @Override
    public void onDisable() {
        if (guns != null) {
            guns.flushAll();
            for (Player p : getServer().getOnlinePlayers()) guns.cancelAds(p);
        }
        pose.shutdown();
    }

    private void reloadGuns() {
        guns.flushAll();
        reloadConfig();
        registry.load();
        guns.loadConfig(getConfig());
    }
}
