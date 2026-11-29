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
 * 모델은 전투복 캐릭터(팔다리 큐브)와 오른손 아이템 뼈(ir_gun)로 되어 있고, 원래 플레이어 몸은 다른 사람에게 숨긴다.
 * 모델을 플레이어 스킨 버전(phead_/prarm_ 등)으로 바꾸면 스킨도 자동으로 입힌다 (ModelEngine 셰이더 필요).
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
        ActiveModel model = attachModel(p, p, modelId);
        if (model == null) return null;
        plugin.getLogger().info(p.getName() + " 에게 3인칭 총 모델을 씌웠습니다 (다른 사람에게만 보임).");
        Session s = new Session();
        s.model = model;
        sessions.put(p.getUniqueId(), s);
        return s;
    }

    /** entity 에 모델을 씌우고 skin 플레이어의 스킨을 입힌다 */
    private ActiveModel attachModel(org.bukkit.entity.LivingEntity entity, Player skin, String id) {
        if (ModelEngineAPI.getAPI() == null) {
            plugin.getLogger().warning("ModelEngine API 가 준비되지 않았습니다.");
            return null;
        }
        ActiveModel model;
        try {
            model = ModelEngineAPI.createActiveModel(id);
        } catch (Throwable t) {
            plugin.getLogger().warning("ModelEngine 모델 '" + id + "' 을 만들 수 없습니다: " + t.getMessage());
            return null;
        }
        if (model == null) return null;
        ModeledEntity me = ModelEngineAPI.getOrCreateModeledEntity(entity);
        me.addModel(model, false);
        me.setBaseEntityVisible(false);
        for (ModelBone bone : model.getBones().values()) {
            bone.getBoneBehavior(BoneBehaviorTypes.PLAYER_LIMB).ifPresent(limb -> limb.setTexture(skin));
            bone.getBoneBehavior(BoneBehaviorTypes.ITEM).ifPresent(item ->
                    item.setItemProvider(new HeldItem.EquipmentSupplier(entity, EquipmentSlot.HAND)));
        }
        return model;
    }

    @Override
    public String preview(Player p, String modelOverride) {
        String id = modelOverride == null ? modelId : modelOverride;
        org.bukkit.inventory.ItemStack gun = p.getInventory().getItemInMainHand().clone();
        org.bukkit.Location loc = p.getLocation().add(p.getLocation().getDirection().setY(0).normalize().multiply(3));
        loc.setYaw(p.getLocation().getYaw() + 180);
        loc.setPitch(0);
        org.bukkit.entity.Mannequin dummy = p.getWorld().spawn(loc, org.bukkit.entity.Mannequin.class, m -> {
            m.setProfile(io.papermc.paper.datacomponent.item.ResolvableProfile.resolvableProfile(p.getPlayerProfile()));
            m.setImmovable(true);
            m.setInvulnerable(true);
            m.setPersistent(false);
            m.getEquipment().setItemInMainHand(gun);
        });
        ActiveModel model = attachModel(dummy, p, id);
        if (model == null) {
            dummy.remove();
            return "모델 '" + id + "' 을 만들 수 없습니다. 콘솔 로그를 확인하세요.";
        }
        StringBuilder info = new StringBuilder("미리보기 모델 " + id + " 뼈:");
        for (ModelBone bone : model.getBones().values()) {
            info.append(' ').append(bone.getBoneId()).append(bone.getImmutableBoneBehaviors().keySet().stream()
                    .map(t -> t.getClass().getSimpleName() + ":" + t).toList());
            info.append(bone.isRenderer() ? "(R)" : "").append(bone.isVisible() ? "" : "(숨김)");
        }
        plugin.getLogger().info(info.toString());
        AnimationHandler ah = model.getAnimationHandler();
        // 0초 파지 → 2초 조준 + 사격 3번 → 5초 파지 + 사격 2번 → 7초 장전 → 10초 파지 → 14초 제거
        var sched = plugin.getServer().getScheduler();
        sched.runTaskLater(plugin, () -> ah.playAnimation("hold", 0.15, 0.15, 1, true), 2L);
        sched.runTaskLater(plugin, () -> { ah.stopAnimation("hold"); ah.playAnimation("aim", 0.15, 0.15, 1, true); }, 40L);
        for (long t : new long[]{60, 70, 80}) {
            sched.runTaskLater(plugin, () -> { ah.forceStopAnimation("aim_shoot"); ah.playAnimation("aim_shoot", 0, 0.08, 1, true); }, t);
        }
        sched.runTaskLater(plugin, () -> { ah.stopAnimation("aim"); ah.playAnimation("hold", 0.15, 0.15, 1, true); }, 100L);
        for (long t : new long[]{110, 120}) {
            sched.runTaskLater(plugin, () -> { ah.forceStopAnimation("shoot"); ah.playAnimation("shoot", 0, 0.08, 1, true); }, t);
        }
        sched.runTaskLater(plugin, () -> ah.playAnimation("reload", 0.1, 0.15, 1, true), 140L);
        sched.runTaskLater(plugin, () -> {
            ModeledEntity me = ModelEngineAPI.getModeledEntity(dummy);
            if (me != null) {
                me.removeModel(id).ifPresent(ActiveModel::destroy);
                ModelEngineAPI.removeModeledEntity(dummy);
            }
            dummy.remove();
        }, 280L);
        return null;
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
