/* SPDX-License-Identifier: Apache-2.0 */
package com.pixelmc.hub.client;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;
import com.pixelmc.hub.client.render.HubDraw;
import com.pixelmc.hub.client.render.HubRenderResources;
import com.pixelmc.hub.client.ui.HubUnlockBannerArt;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.sounds.SoundEvents;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.common.MinecraftForge;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Locale;

/**
 * Top-center, edge-fading Skija unlock banner pushed when MemorialTitles awards a new title.
 *
 * <p>Invoked softly by MemorialTitles via {@link #enqueueFromJson(String)}. Reuses Hub's GPU Skija
 * renderer both inside {@link HubScreen} and on the in-game HUD / other screens.
 */
public final class HubTitleUnlockBanner {
    private static final Deque<HubUnlockBannerArt.Data> QUEUE = new ArrayDeque<>();
    private static HubUnlockBannerArt.Data active;
    private static long activeStartedAt;
    private static HubRenderResources.Lease hudLease;
    private static boolean initialized;

    private HubTitleUnlockBanner() {}

    public static void initialize() {
        if (initialized) return;
        initialized = true;
        MinecraftForge.EVENT_BUS.addListener(HubTitleUnlockBanner::renderHudOverlay);
        MinecraftForge.EVENT_BUS.addListener(HubTitleUnlockBanner::renderScreenOverlay);
    }

    public static void clear() {
        synchronized (QUEUE) {
            QUEUE.clear();
            active = null;
        }
        releaseHudLease();
    }

    /** Soft reflection entry called by MemorialTitles when a player unlocks a title. */
    public static void enqueueFromJson(String payloadJson) {
        if (payloadJson == null || payloadJson.isBlank()) return;
        try {
            JsonObject root = JsonParser.parseString(payloadJson).getAsJsonObject();
            String id = str(root, "id", "");
            String name = str(root, "plainName", "");
            if (name.isBlank()) name = extractName(root.get("name"));
            if (name.isBlank()) name = id;
            if (name.isBlank()) return;
            JsonObject presentation =
                    root.has("presentation") && root.get("presentation").isJsonObject()
                            ? root.getAsJsonObject("presentation")
                            : new JsonObject();
            JsonObject palette =
                    root.has("palette") && root.get("palette").isJsonObject()
                            ? root.getAsJsonObject("palette")
                            : new JsonObject();
            String category = str(root, "category", "纪念称号");
            String rarityLabel = str(palette, "rarityLabel", str(root, "rarityLabel", ""));
            String edition =
                    str(palette, "edition", str(root, "edition", "none")).toLowerCase(Locale.ROOT);
            String editionTag = str(palette, "editionTag", str(root, "editionTag", ""));
            String badge = str(presentation, "badge", str(root, "badge", ""));
            if (badge.isBlank()) {
                badge =
                        switch (edition) {
                            case "vermilion" -> "lantern";
                            case "frost" -> "snow";
                            case "starlight" -> "crest";
                            default -> "leaf";
                        };
            }
            int accent = 0xff000000 | (int) num(palette, "accent", num(root, "accent", 0x63b69d));
            HubUnlockBannerArt.Data entry =
                    new HubUnlockBannerArt.Data(
                            id, name, badge, category, rarityLabel, edition, editionTag, accent);
            Minecraft mc = Minecraft.getInstance();
            mc.execute(
                    () -> {
                        synchronized (QUEUE) {
                            if (QUEUE.size() >= 6) QUEUE.removeFirst();
                            QUEUE.addLast(entry);
                        }
                        if (mc.player != null) {
                            boolean limited = isLimited(entry.edition());
                            mc.player.playSound(
                                    limited
                                            ? SoundEvents.UI_TOAST_CHALLENGE_COMPLETE
                                            : SoundEvents.EXPERIENCE_ORB_PICKUP,
                                    limited ? 0.55f : 0.45f,
                                    limited ? 1.0f : 1.18f);
                        }
                    });
        } catch (RuntimeException ignored) {
        }
    }

    /** Called inside HubScreen's existing Skija pass — zero extra GL context switch. */
    static void renderInsideHub(
            HubDraw draw, float viewportX, float viewportY, float viewportW, float viewportH) {
        // Release standalone HUD lease if HubScreen now owns the renderer.
        hudLease = null;
        long now = System.nanoTime();
        HubUnlockBannerArt.Data current = pollCurrent(now);
        if (current == null) return;
        HubUnlockBannerArt.render(
                draw, current, now - activeStartedAt, viewportX, viewportY, viewportW, viewportH);
    }

    private static void renderHudOverlay(RenderGuiOverlayEvent.Post event) {
        if (!event.getOverlay().id().equals(VanillaGuiOverlay.HOTBAR.id())) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.options.hideGui || mc.player == null || mc.screen != null) return;
        renderStandalone(event.getGuiGraphics(), mc);
    }

    private static void renderScreenOverlay(ScreenEvent.Render.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.options.hideGui || event.getScreen() instanceof HubScreen) return;
        renderStandalone(event.getGuiGraphics(), mc);
    }

    private static void renderStandalone(GuiGraphics graphics, Minecraft mc) {
        long now = System.nanoTime();
        HubUnlockBannerArt.Data current = pollCurrent(now);
        if (current == null) {
            releaseHudLease();
            return;
        }
        int fbWidth = mc.getWindow().getWidth();
        int fbHeight = mc.getWindow().getHeight();
        if (fbWidth <= 0 || fbHeight <= 0) return;
        float scale = Math.max(0.75f, Math.min(fbWidth / 1280f, fbHeight / 720f));
        float logicalW = fbWidth / scale;
        float logicalH = fbHeight / scale;
        long elapsed = now - activeStartedAt;
        graphics.flush();
        try {
            if (!HubClientGraphics.valid(hudLease)) {
                hudLease = HubClientGraphics.acquire();
            }
            hudLease.renderer()
                    .render(
                            fbWidth,
                            fbHeight,
                            0f,
                            0f,
                            scale,
                            false,
                            false,
                            draw ->
                                    HubUnlockBannerArt.render(
                                            draw, current, elapsed, 0f, 0f, logicalW, logicalH));
        } catch (Throwable failure) {
            LogUtils.getLogger().debug("Skija title unlock banner frame skipped", failure);
            releaseHudLease();
        }
    }

    private static HubUnlockBannerArt.Data pollCurrent(long now) {
        synchronized (QUEUE) {
            if (active != null && now - activeStartedAt >= HubUnlockBannerArt.TOTAL_NS) {
                active = null;
            }
            if (active == null && !QUEUE.isEmpty()) {
                active = QUEUE.removeFirst();
                activeStartedAt = now;
            }
            return active;
        }
    }

    private static void releaseHudLease() {
        HubRenderResources.Lease lease = hudLease;
        hudLease = null;
        if (lease != null) {
            try {
                HubClientGraphics.release(lease);
            } catch (Throwable ignored) {
            }
        }
    }

    private static boolean isLimited(String edition) {
        return "vermilion".equals(edition)
                || "frost".equals(edition)
                || "starlight".equals(edition);
    }

    private static String extractName(JsonElement element) {
        if (element == null || element.isJsonNull()) return "";
        if (element.isJsonPrimitive()) return element.getAsString();
        if (element.isJsonObject()) {
            JsonObject obj = element.getAsJsonObject();
            if (obj.has("plain") && obj.get("plain").isJsonPrimitive())
                return obj.get("plain").getAsString();
            if (obj.has("segments") && obj.get("segments").isJsonArray()) {
                StringBuilder sb = new StringBuilder();
                for (JsonElement seg : obj.getAsJsonArray("segments")) {
                    if (seg.isJsonObject() && seg.getAsJsonObject().has("text"))
                        sb.append(seg.getAsJsonObject().get("text").getAsString());
                }
                return sb.toString();
            }
        }
        return "";
    }

    private static String str(JsonObject o, String key, String fallback) {
        return o != null && o.has(key) && o.get(key).isJsonPrimitive()
                ? o.get(key).getAsString()
                : fallback;
    }

    private static long num(JsonObject o, String key, long fallback) {
        try {
            return o != null && o.has(key) && o.get(key).isJsonPrimitive()
                    ? o.get(key).getAsLong()
                    : fallback;
        } catch (RuntimeException ignored) {
            return fallback;
        }
    }
}
