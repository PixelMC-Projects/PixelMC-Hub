/* SPDX-License-Identifier: Apache-2.0 */
package com.pixelmc.hub.network;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;
import com.pixelmc.hub.PixelMCHub;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.server.ServerAboutToStartEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;

import java.lang.reflect.Method;
import java.util.Base64;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiConsumer;

/**
 * Optional server-side client-avatar bridge for PixelMC Manager.
 *
 * <p>Uses reflection so PixelMC-Hub remains decoupled from pixelmcmanager at compile and runtime.
 */
public final class HubAvatarBridge {
    private static final String EXTENSION_ID = PixelMCHub.MOD_ID;
    private static final String BRIDGE_API = "com.pixelmc.pixelmcmanager.api.ManagerBridgeApi";
    private static final int MAX_PNG_BYTES = 65536;
    private static final Map<UUID, Long> UPLOAD_LIMIT = new ConcurrentHashMap<>();
    private static volatile MinecraftServer activeServer;
    private static boolean initialized;

    private HubAvatarBridge() {}

    public static void initialize() {
        if (initialized) return;
        initialized = true;
        registerMetadata();
        MinecraftForge.EVENT_BUS.addListener(
                (ServerAboutToStartEvent event) -> {
                    activeServer = event.getServer();
                    registerCallback();
                });
        MinecraftForge.EVENT_BUS.addListener(
                (ServerStoppedEvent event) -> {
                    activeServer = null;
                    UPLOAD_LIMIT.clear();
                });
    }

    private static void registerMetadata() {
        try {
            Class<?> api = Class.forName(BRIDGE_API);
            Method register =
                    api.getMethod(
                            "register", String.class, String.class, String.class, String.class);
            register.invoke(null, EXTENSION_ID, "PixelMC-Hub", "0.6.3", "client-avatar");
        } catch (ClassNotFoundException absent) {
            // Optional PixelMC Manager not installed.
        } catch (Throwable error) {
            LogUtils.getLogger().debug("PixelMC-Hub avatar bridge registration skipped", error);
        }
    }

    private static void registerCallback() {
        try {
            Class<?> api = Class.forName(BRIDGE_API);
            BiConsumer<String, String> handler = HubAvatarBridge::handleCallback;
            api.getMethod("onCallback", String.class, BiConsumer.class)
                    .invoke(null, EXTENSION_ID, handler);
        } catch (ClassNotFoundException absent) {
            // Optional PixelMC Manager not installed.
        } catch (Throwable error) {
            LogUtils.getLogger().debug("PixelMC-Hub avatar callback registration skipped", error);
        }
    }

    private static void handleCallback(String op, String json) {
        if (!"avatarRequest".equals(op) || json == null || json.isBlank()) return;
        MinecraftServer server = activeServer;
        if (server == null) return;
        try {
            JsonObject body = JsonParser.parseString(json).getAsJsonObject();
            UUID playerId = UUID.fromString(body.get("player").getAsString());
            String nonce = body.get("nonce").getAsString();
            if (nonce.isBlank() || nonce.length() > 128) return;
            server.execute(
                    () -> {
                        ServerPlayer player = server.getPlayerList().getPlayer(playerId);
                        if (player != null && !player.hasDisconnected())
                            HubNetwork.sendAvatarRequest(player, nonce);
                    });
        } catch (RuntimeException ignored) {
        }
    }

    static void receiveUpload(ServerPlayer player, String nonce, byte[] png) {
        if (player == null
                || nonce == null
                || nonce.isBlank()
                || nonce.length() > 128
                || png == null
                || png.length < 32
                || png.length > MAX_PNG_BYTES) return;
        // Verify PNG magic signature before forwarding to Manager.
        if ((png[0] & 0xff) != 0x89 || png[1] != 0x50 || png[2] != 0x4e || png[3] != 0x47) return;
        long now = System.currentTimeMillis();
        Long last = UPLOAD_LIMIT.get(player.getUUID());
        if (last != null && now - last < 3_000L) return;
        UPLOAD_LIMIT.put(player.getUUID(), now);
        try {
            JsonObject payload = new JsonObject();
            payload.addProperty("op", "avatars.upload");
            payload.addProperty("player", player.getUUID().toString());
            payload.addProperty("nonce", nonce);
            payload.addProperty("png", Base64.getEncoder().encodeToString(png));
            Class<?> api = Class.forName(BRIDGE_API);
            api.getMethod("call", String.class, String.class, String.class)
                    .invoke(null, EXTENSION_ID, "platform", payload.toString());
        } catch (ClassNotFoundException absent) {
            // Optional PixelMC Manager absent.
        } catch (Throwable error) {
            LogUtils.getLogger().debug("PixelMC-Hub avatar upload forward failed", error);
        }
    }
}
