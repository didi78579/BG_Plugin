package com.mcroyale.anim;

import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.List;

/** 플러그인에 들어 있는 ModelEngine 모델(.bbmodel)을 plugins/ModelEngine/blueprints/mcroyale/ 에 복사 */
final class Blueprints {
    private static final List<String> FILES = List.of("mcroyale_gunner.bbmodel", "mcroyale_gunner_soldier.bbmodel");

    private Blueprints() {
    }

    static void install(JavaPlugin plugin) {
        var me = plugin.getServer().getPluginManager().getPlugin("ModelEngine");
        if (me == null) return;
        File dir = new File(me.getDataFolder(), "blueprints/mcroyale");
        if (!dir.isDirectory() && !dir.mkdirs()) {
            plugin.getLogger().warning("폴더를 만들 수 없습니다: " + dir);
            return;
        }
        boolean changed = false;
        for (String name : FILES) {
            try (InputStream in = plugin.getResource("modelengine/" + name)) {
                if (in == null) continue;
                byte[] data = in.readAllBytes();
                File out = new File(dir, name);
                if (out.isFile() && Arrays.equals(Files.readAllBytes(out.toPath()), data)) continue;
                Files.write(out.toPath(), data);
                changed = true;
            } catch (IOException e) {
                plugin.getLogger().warning("모델 복사 실패 " + name + ": " + e.getMessage());
            }
        }
        if (changed) plugin.getLogger().info("ModelEngine 모델을 갱신했습니다 (서버 시작 중이면 자동 적용, 아니면 /meg reload).");
    }
}
