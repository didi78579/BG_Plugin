package com.mcroyale.anim;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.sun.net.httpserver.HttpServer;
import net.kyori.adventure.resource.ResourcePackInfo;
import net.kyori.adventure.resource.ResourcePackRequest;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.UUID;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

/**
 * ModelEngine 이 만든 리소스팩(plugins/ModelEngine/resource pack.zip)을 플레이어에게 추가로 보낸다.
 * 서버 기본 리소스팩(server.properties)은 그대로 두고 하나 더 얹는 방식.
 * 내장 HTTP 서버로 팩을 내려주므로 친구가 접속하려면 이 포트도 방화벽에서 열어야 한다.
 * <p>
 * ModelEngine R4.1.1 의 팩에 든 코어 셰이더(플레이어 스킨 팔다리용)는 26.3 의 새 셰이더 방식에서
 * 컴파일되지 않아 게임이 팩 전체를 거부한다. 그래서 기본으로 셰이더와 스킨 팔다리 파일을 빼고 보낸다(strip-shaders).
 * ModelEngine 이 26.3 을 지원하면 strip-shaders: false 로 되돌리면 된다.
 */
final class ModelEnginePack {
    private static final UUID PACK_ID = UUID.nameUUIDFromBytes("mcroyale:modelengine".getBytes(StandardCharsets.UTF_8));

    private final JavaPlugin plugin;
    private final boolean enabled;
    private final int port;
    private final String publicHost;
    private final boolean patchOverlays;
    private final boolean stripShaders;
    private final boolean required;
    private HttpServer server;

    private volatile byte[] data;
    private volatile String sha1;
    private long sourceModified = -1;

    ModelEnginePack(JavaPlugin plugin) {
        this.plugin = plugin;
        var c = plugin.getConfig();
        this.enabled = c.getBoolean("third-person-motion.pack.enabled", true);
        this.port = c.getInt("third-person-motion.pack.port", 25580);
        this.publicHost = c.getString("third-person-motion.pack.public-host", "");
        this.patchOverlays = c.getBoolean("third-person-motion.pack.patch-overlays", false);
        this.stripShaders = c.getBoolean("third-person-motion.pack.strip-shaders", true);
        this.required = c.getBoolean("third-person-motion.pack.required", false);
    }

    void start() {
        if (!enabled) return;
        try {
            server = HttpServer.create(new InetSocketAddress(port), 0);
            server.createContext("/", ex -> {
                byte[] body = data;
                try (ex) {
                    if (body == null || !ex.getRequestURI().getPath().startsWith("/modelengine")) {
                        ex.sendResponseHeaders(404, -1);
                        return;
                    }
                    ex.getResponseHeaders().set("Content-Type", "application/zip");
                    ex.sendResponseHeaders(200, body.length);
                    try (OutputStream os = ex.getResponseBody()) {
                        os.write(body);
                    }
                }
            });
            server.start();
            // ModelEngine 은 서버가 다 켜진 뒤 팩을 만들기 때문에 조금 기다렸다가 미리 읽어 둔다
            plugin.getServer().getScheduler().runTaskLaterAsynchronously(plugin, this::refresh, 100L);
            plugin.getLogger().info("ModelEngine 리소스팩을 포트 " + port + " 에서 내려줍니다.");
        } catch (IOException e) {
            plugin.getLogger().warning("리소스팩 HTTP 서버를 열 수 없습니다(포트 " + port + "): " + e.getMessage());
            server = null;
        }
    }

    void stop() {
        if (server != null) server.stop(0);
        server = null;
    }

    /** 원본 팩이 바뀌었으면 다시 읽는다 */
    private synchronized boolean refresh() {
        var me = plugin.getServer().getPluginManager().getPlugin("ModelEngine");
        if (me == null) return false;
        File src = new File(me.getDataFolder(), "resource pack.zip");
        if (!src.isFile()) return data != null;
        if (src.lastModified() == sourceModified && data != null) return true;
        try (ZipFile zip = new ZipFile(src)) {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            try (ZipOutputStream out = new ZipOutputStream(bytes)) {
                var entries = zip.entries();
                while (entries.hasMoreElements()) {
                    ZipEntry e = entries.nextElement();
                    if (e.isDirectory()) continue;
                    if (stripShaders && isShaderStuff(e.getName())) continue;
                    byte[] content = zip.getInputStream(e).readAllBytes();
                    if (patchOverlays && e.getName().equals("pack.mcmeta")) content = patchMeta(content);
                    out.putNextEntry(new ZipEntry(e.getName()));
                    out.write(content);
                    out.closeEntry();
                }
            }
            byte[] result = bytes.toByteArray();
            sha1 = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-1").digest(result));
            data = result;
            sourceModified = src.lastModified();
            return true;
        } catch (Exception ex) {
            plugin.getLogger().warning("ModelEngine 리소스팩을 읽을 수 없습니다: " + ex);
            return data != null;
        }
    }

    private static boolean isShaderStuff(String name) {
        return name.contains("/shaders/")
                || name.contains("models/custom/entities/player/")
                || name.endsWith("items/player_head.json")
                || name.endsWith("models/item/player_head.json");
    }

    /** 가장 최신 오버레이의 최대 포맷을 크게 늘려서 이후 버전에도 적용되게 한다 */
    static byte[] patchMeta(byte[] content) {
        try {
            JsonObject root = JsonParser.parseString(new String(content, StandardCharsets.UTF_8)).getAsJsonObject();
            JsonObject overlays = root.getAsJsonObject("overlays");
            if (overlays == null || !overlays.has("entries")) return content;
            JsonArray entries = overlays.getAsJsonArray("entries");
            JsonObject newest = null;
            int newestMax = Integer.MIN_VALUE;
            for (JsonElement el : entries) {
                JsonObject o = el.getAsJsonObject();
                int max = maxOf(o);
                if (max > newestMax) {
                    newestMax = max;
                    newest = o;
                }
            }
            if (newest == null) return content;
            int big = 32767;
            if (newest.has("max_format")) newest.addProperty("max_format", big);
            JsonElement f = newest.get("formats");
            if (f != null && f.isJsonObject()) f.getAsJsonObject().addProperty("max_inclusive", big);
            else if (f != null && f.isJsonArray() && f.getAsJsonArray().size() == 2) f.getAsJsonArray().set(1, new com.google.gson.JsonPrimitive(big));
            return root.toString().getBytes(StandardCharsets.UTF_8);
        } catch (Exception e) {
            return content;
        }
    }

    private static int maxOf(JsonObject o) {
        if (o.has("max_format")) return o.get("max_format").getAsInt();
        JsonElement f = o.get("formats");
        if (f == null) return Integer.MIN_VALUE;
        if (f.isJsonObject() && f.getAsJsonObject().has("max_inclusive")) return f.getAsJsonObject().get("max_inclusive").getAsInt();
        if (f.isJsonArray() && f.getAsJsonArray().size() == 2) return f.getAsJsonArray().get(1).getAsInt();
        if (f.isJsonPrimitive()) return f.getAsInt();
        return Integer.MIN_VALUE;
    }

    /** 접속 직후 호출 (조금 늦게 보낸다) */
    void send(Player p) {
        if (server == null) return;
        plugin.getServer().getScheduler().runTaskLaterAsynchronously(plugin, () -> {
            if (!refresh()) {
                plugin.getLogger().warning("ModelEngine 리소스팩(plugins/ModelEngine/resource pack.zip)이 아직 없어서 " + p.getName() + " 에게 보내지 못했습니다.");
                return;
            }
            if (!p.isOnline()) return;
            String host = publicHost;
            if (host == null || host.isBlank()) {
                var vh = p.getVirtualHost();
                host = vh != null ? vh.getHostString() : plugin.getServer().getIp();
                if (host == null || host.isBlank()) host = "localhost";
            }
            URI uri = URI.create("http://" + host + ":" + port + "/modelengine-" + sha1.substring(0, 10) + ".zip");
            ResourcePackInfo info = ResourcePackInfo.resourcePackInfo(PACK_ID, uri, sha1);
            p.sendResourcePacks(ResourcePackRequest.resourcePackRequest()
                    .packs(info).replace(false).required(required).build());
            plugin.getLogger().info(p.getName() + " 에게 ModelEngine 리소스팩 전송: " + uri);
        }, 40L);
    }
}
