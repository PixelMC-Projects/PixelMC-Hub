/* SPDX-License-Identifier: Apache-2.0 */
package com.pixelmc.hub.client.render;

import static org.lwjgl.glfw.GLFW.*;
import static org.lwjgl.opengl.GL11.*;
import static org.lwjgl.opengl.GL30.*;

import com.pixelmc.hub.client.ui.HubUnlockBannerArt;
import com.pixelmc.hub.client.ui.HubView;

import org.lwjgl.glfw.GLFWErrorCallback;
import org.lwjgl.opengl.GL;
import org.lwjgl.system.MemoryUtil;

import java.awt.image.BufferedImage;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;

import javax.imageio.ImageIO;

/** Offscreen GPU snapshots for Winter/Classic ceremonial titles and public title library. */
public final class NativeTitlesCeremonialChecks {
    private static HubView view;
    private static HubRenderer renderer;
    private static Path output;

    private static void capture(String name) throws Exception {
        glClearColor(.18f, .24f, .26f, 1);
        glClear(GL_COLOR_BUFFER_BIT);
        long now = System.nanoTime();
        renderer.render(1440, 1000, 90, 75, 1, draw -> view.render(draw, -100, -100, now));
        ByteBuffer pixels = MemoryUtil.memAlloc(1440 * 1000 * 4);
        try {
            glReadPixels(0, 0, 1440, 1000, GL_RGBA, GL_UNSIGNED_BYTE, pixels);
            BufferedImage image = new BufferedImage(1440, 1000, BufferedImage.TYPE_INT_ARGB);
            for (int y = 0; y < 1000; y++) {
                for (int x = 0; x < 1440; x++) {
                    int i = ((999 - y) * 1440 + x) * 4;
                    image.setRGB(
                            x,
                            y,
                            0xff000000
                                    | Byte.toUnsignedInt(pixels.get(i)) << 16
                                    | Byte.toUnsignedInt(pixels.get(i + 1)) << 8
                                    | Byte.toUnsignedInt(pixels.get(i + 2)));
                }
            }
            ImageIO.write(image, "PNG", output.resolve(name + ".png").toFile());
        } finally {
            MemoryUtil.memFree(pixels);
        }
        if (glGetError() != GL_NO_ERROR) throw new AssertionError("GL error in " + name);
    }

    private static void captureBanner(String name, HubUnlockBannerArt.Data banner) throws Exception {
        glClearColor(.46f, .60f, .76f, 1);
        glClear(GL_COLOR_BUFFER_BIT);
        renderer.render(
                1440,
                1000,
                0,
                0,
                1,
                draw -> {
                    // Simulated daylight sky & landscape strip behind HUD
                    draw.linearGradientRoundRect(
                            0,
                            0,
                            1440,
                            1000,
                            0,
                            180,
                            new int[] {0xff6ea2d6, 0xffa7cbe6, 0xff6f8f69},
                            new float[] {0f, .58f, 1f});
                    HubUnlockBannerArt.render(draw, banner, 550_000_000L, 0, 0, 1440, 1000);
                });
        ByteBuffer pixels = MemoryUtil.memAlloc(1440 * 1000 * 4);
        try {
            glReadPixels(0, 0, 1440, 1000, GL_RGBA, GL_UNSIGNED_BYTE, pixels);
            BufferedImage image = new BufferedImage(1440, 1000, BufferedImage.TYPE_INT_ARGB);
            for (int y = 0; y < 1000; y++) {
                for (int x = 0; x < 1440; x++) {
                    int i = ((999 - y) * 1440 + x) * 4;
                    image.setRGB(
                            x,
                            y,
                            0xff000000
                                    | Byte.toUnsignedInt(pixels.get(i)) << 16
                                    | Byte.toUnsignedInt(pixels.get(i + 1)) << 8
                                    | Byte.toUnsignedInt(pixels.get(i + 2)));
                }
            }
            // Crop top 220px centered band for sharp inspection
            ImageIO.write(
                    image.getSubimage(340, 0, 760, 160),
                    "PNG",
                    output.resolve(name + ".png").toFile());
        } finally {
            MemoryUtil.memFree(pixels);
        }
        if (glGetError() != GL_NO_ERROR) throw new AssertionError("GL error in " + name);
    }

    private static void setSelected(String id) throws Exception {
        var f = HubView.class.getDeclaredField("selectedTitle");
        f.setAccessible(true);
        f.set(view, id);
    }

    public static void main(String[] args) throws Exception {
        output =
                Path.of(args.length > 0 ? args[0] : "../.runtime/native-previews/titles-ceremonial")
                        .toAbsolutePath()
                        .normalize();
        Files.createDirectories(output);
        GLFWErrorCallback errors = GLFWErrorCallback.createPrint(System.err);
        errors.set();
        if (!glfwInit()) throw new AssertionError("GLFW unavailable");
        glfwWindowHint(GLFW_VISIBLE, GLFW_FALSE);
        glfwWindowHint(GLFW_CONTEXT_VERSION_MAJOR, 4);
        glfwWindowHint(GLFW_CONTEXT_VERSION_MINOR, 6);
        glfwWindowHint(GLFW_OPENGL_PROFILE, GLFW_OPENGL_CORE_PROFILE);
        long window = glfwCreateWindow(640, 480, "Titles ceremonial checks", 0, 0);
        if (window == 0) throw new AssertionError("Hidden GL unavailable");
        glfwMakeContextCurrent(window);
        GL.createCapabilities();
        int texture = glGenTextures();
        glBindTexture(GL_TEXTURE_2D, texture);
        glTexImage2D(
                GL_TEXTURE_2D,
                0,
                GL_RGBA8,
                1440,
                1000,
                0,
                GL_RGBA,
                GL_UNSIGNED_BYTE,
                (ByteBuffer) null);
        int fbo = glGenFramebuffers();
        glBindFramebuffer(GL_FRAMEBUFFER, fbo);
        glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, texture, 0);
        glViewport(0, 0, 1440, 1000);
        try {
            renderer = new HubRenderer();
            view = new HubView();
            view.setSettings("always", true);
            view.setViewportBounds(-90, -75, 1440, 1000);
            view.setWinter(true);
            view.open(false);
            view.navigatePage("titles");

            setSelected("spring-2027");
            capture("winter-vermilion");
            setSelected("newyear-2027");
            capture("winter-frost");
            setSelected("anniversary-1");
            capture("winter-starlight");
            setSelected("dew");
            capture("winter-ordinary");

            view.setWinter(false);
            setSelected("spring-2027");
            capture("classic-vermilion");
            setSelected("anniversary-1");
            capture("classic-starlight");
            setSelected("dew");
            capture("classic-ordinary");

            captureBanner(
                    "banner-vermilion",
                    new HubUnlockBannerArt.Data(
                            "spring-2027", "岁首守灯", "lantern", "节日限定", "典藏", "vermilion", "节日绝版", 0xffc83b2b));
            captureBanner(
                    "banner-frost",
                    new HubUnlockBannerArt.Data(
                            "newyear-2027", "踏雪逢春", "snow", "元旦纪念", "典藏", "frost", "跨年限定", 0xff5c8fb0));
            captureBanner(
                    "banner-starlight",
                    new HubUnlockBannerArt.Data(
                            "anniversary-1", "一载星霜", "crest", "周年纪念", "典藏", "starlight", "周年典藏", 0xffd6b368));
            captureBanner(
                    "banner-ordinary",
                    new HubUnlockBannerArt.Data(
                            "dew", "朝露行者", "leaf", "旅途纪念", "珍藏", "none", "", 0xff63b69d));

            renderer.close();
            renderer = null;
            System.out.println("PASS: ceremonial titles Skija PNGs written to " + output);
        } finally {
            if (renderer != null) renderer.close();
            glBindFramebuffer(GL_FRAMEBUFFER, 0);
            glDeleteFramebuffers(fbo);
            glDeleteTextures(texture);
            glfwDestroyWindow(window);
            glfwTerminate();
            errors.close();
        }
    }
}
