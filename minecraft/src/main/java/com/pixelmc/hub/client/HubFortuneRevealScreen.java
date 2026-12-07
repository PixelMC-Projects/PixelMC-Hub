/* SPDX-License-Identifier: Apache-2.0 */
package com.pixelmc.hub.client;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;
import com.pixelmc.hub.HubSounds;
import com.pixelmc.hub.client.render.HubRenderResources;
import com.pixelmc.hub.client.render.HubRenderer;
import com.pixelmc.hub.client.ui.HubFortuneRevealArt;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.CubeMap;
import net.minecraft.client.renderer.PanoramaRenderer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;

import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

/**
 * Interactive Skija GPU screen for the gacha-style fortune-slip reveal ritual.
 *
 * <p>Reuses {@link HubClientGraphics}'s shared Skija context so zero extra GL contexts are created.
 */
public final class HubFortuneRevealScreen extends Screen {
    private final HubFortuneRevealArt.State state;
    private final Screen previous;
    private HubRenderer renderer;
    private HubRenderResources.Lease rendererLease;
    private boolean failed;
    private boolean disposed;
    private float panelX, panelY, panelScale = 1f;
    private long handCursor;
    private int activeCursor = GLFW.GLFW_ARROW_CURSOR;
    private final PanoramaRenderer menuPanorama =
            new PanoramaRenderer(
                    new CubeMap(new ResourceLocation("textures/gui/title/background/panorama")));

    public HubFortuneRevealScreen(
            HubFortuneRevealArt.Fortune fortune,
            boolean dark,
            boolean reducedMotion,
            boolean previewMode,
            Screen previous) {
        super(Component.literal("今日解签"));
        this.state = new HubFortuneRevealArt.State(fortune, dark, reducedMotion, previewMode);
        this.previous = previous;
    }

    public static HubFortuneRevealArt.Fortune parseRecord(String json) {
        try {
            JsonObject root = JsonParser.parseString(json).getAsJsonObject();
            JsonObject f =
                    root.has("snapshot") && root.get("snapshot").isJsonObject()
                            ? root.getAsJsonObject("snapshot")
                            : root;
            int id = f.has("id") && f.get("id").isJsonPrimitive() ? f.get("id").getAsInt() : 0;
            String title = text(f, "title");
            String grade = text(f, "grade");
            List<String> poem = new ArrayList<>();
            if (f.has("poem") && f.get("poem").isJsonArray()) {
                for (JsonElement el : f.getAsJsonArray("poem")) {
                    if (el.isJsonPrimitive()) poem.add(el.getAsString());
                }
            }
            String interpretation = text(f, "interpretation");
            String date = text(root, "date");
            String owner = text(root, "owner");
            String style = f.has("style") ? text(f, "style") : "none";
            return new HubFortuneRevealArt.Fortune(
                    id, title, grade, poem, interpretation, date, owner, style);
        } catch (Exception ignored) {
            return HubFortuneRevealArt.demoFortune("中平签");
        }
    }

    private static String text(JsonObject o, String key) {
        return o != null && o.has(key) && o.get(key).isJsonPrimitive()
                ? o.get(key).getAsString()
                : "";
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        if (failed) {
            updateCursor(false);
            graphics.fill(0, 0, width, height, 0xe5182033);
            graphics.drawCenteredString(
                    font, "解签界面渲染初始化失败（按 Esc 返回）", width / 2, height / 2, 0xffffff);
            return;
        }
        if (minecraft.level == null) {
            graphics.flush();
            menuPanorama.render(partialTick, 1f);
        } else {
            graphics.flush();
            super.renderBackground(graphics);
        }
        graphics.flush();

        int fbW = minecraft.getWindow().getWidth();
        int fbH = minecraft.getWindow().getHeight();
        if (fbW <= 0 || fbH <= 0) return;

        float sx = fbW / HubFortuneRevealArt.LOGICAL_W;
        float sy = fbH / HubFortuneRevealArt.LOGICAL_H;
        float baseScale = Math.min(sx, sy);
        // Viewport-aware restraint: small windows (<=760px) keep full 1.0x logical fit so Chinese
        // serif remains crisp with zero clipping; 1080p/1440p/4K gently scale back for airy
        // margins.
        float factor;
        if (fbH <= 760) {
            factor = 1.00f;
        } else if (fbH <= 1080) {
            float t = (fbH - 760f) / 320f;
            factor = 1.00f - 0.04f * t; // 1.00 -> 0.96 at 1080p
        } else if (fbH <= 1440) {
            float t = (fbH - 1080f) / 360f;
            factor = 0.96f - 0.04f * t; // 0.96 -> 0.92 at 1440p
        } else {
            float t = Math.min(1f, (fbH - 1440f) / 720f);
            factor = 0.92f - 0.04f * t; // 0.92 -> 0.88 at 4K
        }
        panelScale = Math.max(0.4f, baseScale * factor);
        panelX = (fbW - HubFortuneRevealArt.LOGICAL_W * panelScale) / 2f;
        panelY = (fbH - HubFortuneRevealArt.LOGICAL_H * panelScale) / 2f;

        float lx = localX(mouseX);
        float ly = localY(mouseY);
        state.pointerMove(lx, ly);

        try {
            if (!HubClientGraphics.valid(rendererLease)) {
                rendererLease = HubClientGraphics.acquire();
                renderer = rendererLease.renderer();
                disposed = false;
            }
            long nowNs = System.nanoTime();
            renderer.render(
                    fbW,
                    fbH,
                    panelX,
                    panelY,
                    panelScale,
                    false,
                    !state.reducedMotion(),
                    draw ->
                            HubFortuneRevealArt.render(
                                    draw,
                                    state,
                                    -panelX / panelScale,
                                    -panelY / panelScale,
                                    fbW / panelScale,
                                    fbH / panelScale,
                                    nowNs));
            playPendingSounds();
            updateCursor(state.pointerInteractive());
        } catch (Throwable failure) {
            failed = true;
            try {
                HubClientGraphics.failed(rendererLease);
            } catch (Throwable cleanup) {
                failure.addSuppressed(cleanup);
            }
            LogUtils.getLogger().error("PixelMC-Hub fortune reveal rendering failed", failure);
        }
    }

    private void playPendingSounds() {
        var cues = state.drainSounds();
        if (cues.isEmpty() || minecraft == null) return;
        var sounds = minecraft.getSoundManager();
        var pal = HubFortuneRevealArt.palette(state.fortune().grade());
        for (HubFortuneRevealArt.SoundCue cue : cues) {
            switch (cue) {
                case TENSION ->
                        playCustomSound(sounds, HubSounds.FORTUNE_PAPER_SLIDE.get(), 1.00f, 0.52f);
                case UNSEAL -> {
                    SoundEvent event =
                            pal.prestige()
                                    ? HubSounds.FORTUNE_UNSEAL_SUPREME.get()
                                    : HubSounds.FORTUNE_UNSEAL_CALM.get();
                    playCustomSound(
                            sounds,
                            event,
                            pal.prestige() ? 1.00f : 0.98f,
                            pal.prestige() ? 0.68f : 0.60f);
                }
                case STAMP ->
                        playCustomSound(sounds, HubSounds.FORTUNE_SEAL_STAMP.get(), 0.98f, 0.58f);
            }
        }
    }

    private static void playCustomSound(
            net.minecraft.client.sounds.SoundManager sounds,
            SoundEvent event,
            float pitch,
            float volume) {
        if (event != null) {
            sounds.play(SimpleSoundInstance.forUI(event, pitch, volume));
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button != 0) return super.mouseClicked(mouseX, mouseY, button);
        float lx = localX(mouseX);
        float ly = localY(mouseY);
        if (state.previewMode()) {
            String previewId = state.previewButtonAt(lx, ly);
            if (!previewId.isEmpty()) {
                handlePreviewButton(previewId);
                return true;
            }
        }
        return state.pointerDown(lx, ly, System.nanoTime())
                || super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(
            double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (button == 0) {
            state.pointerDrag(localX(mouseX), localY(mouseY), System.nanoTime());
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (button == 0) {
            HubFortuneRevealArt.Action action =
                    state.pointerUp(localX(mouseX), localY(mouseY), System.nanoTime());
            if (action == HubFortuneRevealArt.Action.CLOSE) {
                onClose();
                return true;
            }
            if (action == HubFortuneRevealArt.Action.OPEN_CALENDAR) {
                disposeGraphics();
                ClientBootstrap.openFortunesPage();
                return true;
            }
            return true;
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
            onClose();
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_H
                && state.phase() == HubFortuneRevealArt.State.Phase.REVEALED) {
            disposeGraphics();
            ClientBootstrap.openFortunesPage();
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_SPACE || keyCode == GLFW.GLFW_KEY_ENTER) {
            if (state.phase() == HubFortuneRevealArt.State.Phase.SEALED) {
                state.triggerQuickUnseal(System.nanoTime());
            } else if (state.phase() == HubFortuneRevealArt.State.Phase.REVEALED) {
                onClose();
            }
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    private void handlePreviewButton(String id) {
        long now = System.nanoTime();
        if ("preview:theme".equals(id)) {
            state.setDark(!state.dark());
        } else if ("preview:replay".equals(id)) {
            state.reset(state.fortune(), now);
        } else if (id.startsWith("preview:")) {
            String grade = id.substring("preview:".length());
            state.reset(HubFortuneRevealArt.demoFortune(grade), now);
        }
    }

    @Override
    public void onClose() {
        disposeGraphics();
        if (minecraft != null) minecraft.setScreen(previous);
    }

    @Override
    public void removed() {
        disposeGraphics();
        super.removed();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private void disposeGraphics() {
        updateCursor(false);
        if (handCursor != 0) {
            GLFW.glfwDestroyCursor(handCursor);
            handCursor = 0;
        }
        if (!disposed) {
            disposed = true;
            if (rendererLease != null) {
                HubClientGraphics.release(rendererLease);
                rendererLease = null;
            }
            renderer = null;
        }
    }

    private void updateCursor(boolean hand) {
        int next = hand ? GLFW.GLFW_HAND_CURSOR : GLFW.GLFW_ARROW_CURSOR;
        if (next == activeCursor || minecraft == null) return;
        long window = minecraft.getWindow().getWindow();
        if (next == GLFW.GLFW_HAND_CURSOR) {
            if (handCursor == 0) handCursor = GLFW.glfwCreateStandardCursor(GLFW.GLFW_HAND_CURSOR);
            GLFW.glfwSetCursor(window, handCursor);
        } else {
            GLFW.glfwSetCursor(window, 0);
        }
        activeCursor = next;
    }

    private float localX(double mouseX) {
        var window = Minecraft.getInstance().getWindow();
        float fx = (float) (mouseX * window.getWidth() / Math.max(1, window.getGuiScaledWidth()));
        return (fx - panelX) / panelScale;
    }

    private float localY(double mouseY) {
        var window = Minecraft.getInstance().getWindow();
        float fy = (float) (mouseY * window.getHeight() / Math.max(1, window.getGuiScaledHeight()));
        return (fy - panelY) / panelScale;
    }
}
