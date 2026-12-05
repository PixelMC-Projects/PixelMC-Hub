/* SPDX-License-Identifier: Apache-2.0 */
package com.pixelmc.hub.client;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.logging.LogUtils;
import com.pixelmc.hub.network.HubNetwork;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.resources.ResourceLocation;

import org.lwjgl.opengl.GL11;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;

import javax.imageio.ImageIO;

/**
 * Captures the local player's 16x16 face+hat PNG from their loaded Minecraft skin texture when
 * requested by PixelMC Manager through the authenticated Hub channel.
 */
public final class HubAvatarCapture {
    private static final int AVATAR_SIZE = 16;

    private HubAvatarCapture() {}

    public static void handleRequest(String nonce) {
        if (nonce == null || nonce.isBlank() || nonce.length() > 128) return;
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null || minecraft.getConnection() == null) return;
        RenderSystem.recordRenderCall(() -> captureAndSend(minecraft, nonce));
    }

    private static void captureAndSend(Minecraft minecraft, String nonce) {
        try {
            if (minecraft.player == null || minecraft.getConnection() == null) return;
            ResourceLocation location = minecraft.player.getSkinTextureLocation();
            AbstractTexture texture = minecraft.getTextureManager().getTexture(location, null);
            if (texture == null) return;
            int glId = texture.getId();
            if (glId <= 0) return;

            int previous = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
            try {
                GL11.glBindTexture(GL11.GL_TEXTURE_2D, glId);
                int width =
                        GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_WIDTH);
                int height =
                        GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_HEIGHT);
                if (width < 64
                        || width > 2048
                        || width % 64 != 0
                        || (height != width && height * 2 != width)) return;

                try (NativeImage image = new NativeImage(width, height, false)) {
                    image.downloadTexture(0, false);
                    byte[] png = encodeFacePng(image, width, height);
                    if (png != null && png.length > 0 && png.length <= 65536) {
                        HubNetwork.CHANNEL.sendToServer(new HubNetwork.AvatarUpload(nonce, png));
                    }
                }
            } finally {
                GL11.glBindTexture(GL11.GL_TEXTURE_2D, previous);
            }
        } catch (Throwable error) {
            LogUtils.getLogger().debug("PixelMC-Hub client avatar capture skipped", error);
        }
    }

    private static byte[] encodeFacePng(NativeImage skin, int width, int height) throws Exception {
        int scale = width / 64;
        boolean hasHat = height >= 64 * scale;
        BufferedImage out =
                new BufferedImage(AVATAR_SIZE, AVATAR_SIZE, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < AVATAR_SIZE; y++) {
            int sy = (8 + (y * 8) / AVATAR_SIZE) * scale;
            for (int x = 0; x < AVATAR_SIZE; x++) {
                int sx = (8 + (x * 8) / AVATAR_SIZE) * scale;
                int base = abgrToArgb(skin.getPixelRGBA(sx, sy));
                int pixel = (base & 0x00ffffff) | 0xff000000;
                if (hasHat) {
                    int hx = (40 + (x * 8) / AVATAR_SIZE) * scale;
                    int hat = abgrToArgb(skin.getPixelRGBA(hx, sy));
                    int ha = (hat >>> 24) & 0xff;
                    if (ha > 0) {
                        pixel = alphaBlend(pixel, hat, ha);
                    }
                }
                out.setRGB(x, y, pixel);
            }
        }
        ByteArrayOutputStream bytes = new ByteArrayOutputStream(512);
        ImageIO.write(out, "png", bytes);
        return bytes.toByteArray();
    }

    private static int abgrToArgb(int abgr) {
        int a = (abgr >>> 24) & 0xff;
        int b = (abgr >>> 16) & 0xff;
        int g = (abgr >>> 8) & 0xff;
        int r = abgr & 0xff;
        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    private static int alphaBlend(int dst, int src, int sa) {
        if (sa >= 255) return src | 0xff000000;
        int inv = 255 - sa;
        int r = ((((src >>> 16) & 0xff) * sa) + (((dst >>> 16) & 0xff) * inv)) / 255;
        int g = ((((src >>> 8) & 0xff) * sa) + (((dst >>> 8) & 0xff) * inv)) / 255;
        int b = (((src & 0xff) * sa) + ((dst & 0xff) * inv)) / 255;
        return 0xff000000 | (r << 16) | (g << 8) | b;
    }
}
