package com.mcroyale.anim;

import com.ticxo.modelengine.api.ModelEngineAPI;
import com.ticxo.modelengine.api.animation.handler.AnimationHandler;
import com.ticxo.modelengine.api.model.ActiveModel;
import com.ticxo.modelengine.api.model.ModeledEntity;
import com.ticxo.modelengine.api.model.bone.BoneBehaviorTypes;
import com.ticxo.modelengine.api.model.bone.ModelBone;
import com.ticxo.modelengine.api.model.bone.type.HeldItem;
import org.bukkit.entity.Player;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 총을 들면 플레이어에게 ModelEngine 모델(mcroyale_gunner)을 씌운다.
 * 모델은 플레이어 스킨을 입은 팔다리 뼈(phead_/pbody_/prarm_/plarm_/prleg_/plleg_)와
 * 오른손 아이템 뼈(ir_gun)로 되어 있고, 원래 플레이어 몸은 다른 사람에게 숨긴다.
 *
 * 모션 이름 (Blockbench 에서 고칠 수 있음):
 *   hold       허리 높이 양손 파지 (반복)
 *   aim        정조준 (반복)
 *   shoot      사격 반동 (1회)
 *   aim_shoot  정조준 사격 반동 (1회)
 *   reload     장전 (1회, 장전 시간에 맞춰 속도 조절)
 *   walk/idle  다리 (ModelEngine 이 자동 재생)
 */
final class ModelEngineGunPose implements GunPose {
    private static final List<String> POSE_ANIMS = List.of("hold", "aim");

    private final JavaPlugin plugin;
    private final String modelId;
    private final double reloadLength;
    private final ModelEnginePack pack;
    private final Map<UUID, Session> sessions = new HashMap<>();

    private static final class Session {
        ActiveModel model;
        String pose = "";
        boolean reloading;
    }

    ModelEngineGunPose(JavaPlugin plugin) {
        this.plugin = plugin;
        var c = plugin.getConfig();
        this.modelId = c.getString("third-person-motion.model", "mcroyale_gunner");
        this.reloadLength = c.getDouble("third-person-motion.reload-animation-seconds", 1.6);
        Blueprints.install(plugin);
        this.pack = new ModelEnginePack(plugin);
        pack.start();
    }

    @Override
    public void update(Player p, boolean holding, boolean ads, boolean reloading) {
        if (!holding || p.isDead() || p.getGameMode() == org.bukkit.GameMode.SPECTATOR) {
            if (sessions.containsKey(p.getUniqueId())) remove(p);
            return;
        }
        Session s = sessions.get(p.getUniqueId());
        if (s == null) {
            s = attach(p);
            if (s == null) return;
        }
        if (s.model.isDestroyed()) {
            sessions.remove(p.getUniqueId());
            return;
        }
        AnimationHandler ah = s.model.getAnimationHandler();
        if (s.reloading && !reloading) {
            ah.stopAnimation("reload");
            s.reloading = false;
        }
        String pose = ads ? "aim" : "hold";
        if (!pose.equals(s.pose)) {
            for (String other : POSE_ANIMS) if (!other.equals(pose)) ah.stopAnimation(other);
            ah.playAnimation(pose, 0.15, 0.15, 1.0, true);
            s.pose = pose;
        }
    }

    private Session attach(Player p) {
        if (ModelEngineAPI.getAPI() == null) return null;
        ActiveModel model;
        try {
            model = ModelEngineAPI.createActiveModel(modelId);
        } catch (Throwable t) {
            plugin.getLogger().warning("ModelEngine 모델 '" + modelId + "' 을 만들 수 없습니다: " + t.getMessage());
            return null;
        }
        if (model == null) return null;
        ModeledEntity me = ModelEngineAPI.getOrCreateModeledEntity(p);
        me.addModel(model, false);
        me.setBaseEntityVisible(false);
        for (ModelBone bone : model.getBones().values()) {
            bone.getBoneBehavior(BoneBehaviorTypes.PLAYER_LIMB).ifPresent(limb -> limb.setTexture(p));
            bone.getBoneBehavior(BoneBehaviorTypes.ITEM).ifPresent(item ->
                    item.setItemProvider(new HeldItem.EquipmentSupplier(p, EquipmentSlot.HAND)));
        }
        Session s = new Session();
        s.model = model;
        sessions.put(p.getUniqueId(), s);
        return s;
    }

    @Override
    public void onShoot(Player p, boolean ads) {
        Session s = sessions.get(p.getUniqueId());
        if (s == null || s.model.isDestroyed()) return;
        String anim = ads ? "aim_shoot" : "shoot";
        AnimationHandler ah = s.model.getAnimationHandler();
        ah.forceStopAnimation(anim);
        ah.playAnimation(anim, 0.0, 0.08, 1.0, true);
    }

    @Override
    public void onReloadStart(Player p, long reloadTicks) {
        Session s = sessions.get(p.getUniqueId());
        if (s == null || s.model.isDestroyed()) return;
        double seconds = Math.max(0.1, reloadTicks / 20.0);
        s.model.getAnimationHandler().playAnimation("reload", 0.1, 0.15, reloadLength / seconds, true);
        s.reloading = true;
    }

    @Override
    public void remove(Player p) {
        Session s = sessions.remove(p.getUniqueId());
        ModeledEntity me = ModelEngineAPI.getModeledEntity(p);
        if (me == null) return;
        me.removeModel(modelId).ifPresent(ActiveModel::destroy);
        if (me.getModels().isEmpty()) {
            me.setBaseEntityVisible(true);
            ModelEngineAPI.removeModeledEntity(p);
        }
    }

    @Override
    public void onJoin(Player p) {
        pack.send(p);
    }

    @Override
    public void shutdown() {
        for (Player p : plugin.getServer().getOnlinePlayers()) {
            if (sessions.containsKey(p.getUniqueId())) remove(p);
        }
        sessions.clear();
        pack.stop();
    }
}
