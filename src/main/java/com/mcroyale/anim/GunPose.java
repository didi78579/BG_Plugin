package com.mcroyale.anim;

import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * 3인칭 총 자세(양손 파지, 조준, 사격, 장전 모션).
 * ModelEngine 이 있으면 플레이어에게 팔다리 모델을 씌워서 모션을 재생하고, 없으면 아무것도 하지 않는다.
 */
public interface GunPose {

    /** 매 틱 호출. holding = 총을 들고 있는지 */
    void update(Player p, boolean holding, boolean ads, boolean reloading);

    void onShoot(Player p, boolean ads);

    void onReloadStart(Player p, long reloadTicks);

    void remove(Player p);

    void onJoin(Player p);

    void shutdown();

    /** 내 앞에 마네킹을 세워 모션을 차례로 보여준다 (자기 모습은 3인칭에서 안 보이므로 확인용). 실패 시 이유, 성공 시 null */
    String preview(Player p, String modelOverride);

    GunPose NONE = new GunPose() {
        public void update(Player p, boolean holding, boolean ads, boolean reloading) {}
        public void onShoot(Player p, boolean ads) {}
        public void onReloadStart(Player p, long reloadTicks) {}
        public void remove(Player p) {}
        public void onJoin(Player p) {}
        public void shutdown() {}
        public String preview(Player p, String modelOverride) { return "ModelEngine 이 없거나 3인칭 모션이 꺼져 있습니다."; }
    };

    static GunPose create(JavaPlugin plugin) {
        if (!plugin.getConfig().getBoolean("third-person-motion.enabled", true)) return NONE;
        var me = plugin.getServer().getPluginManager().getPlugin("ModelEngine");
        if (me == null || !me.isEnabled()) {
            plugin.getLogger().info("ModelEngine 이 없어서 3인칭 총 모션을 끕니다.");
            return NONE;
        }
        try {
            return new ModelEngineGunPose(plugin);
        } catch (Throwable t) {
            plugin.getLogger().warning("ModelEngine 연동 실패, 3인칭 총 모션을 끕니다: " + t);
            return NONE;
        }
    }
}
