/* SPDX-License-Identifier: Apache-2.0 */
package com.pixelmc.hub.client.render;

import static org.lwjgl.glfw.GLFW.*;
import static org.lwjgl.opengl.GL11.*;
import static org.lwjgl.opengl.GL30.*;

import com.pixelmc.hub.client.ui.HubFortuneRevealArt;

import org.lwjgl.glfw.GLFWErrorCallback;
import org.lwjgl.opengl.GL;
import org.lwjgl.system.MemoryUtil;

import java.awt.image.BufferedImage;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;

import javax.imageio.ImageIO;

/** Offscreen GPU verification & snapshot capture for the interactive Chinese fortune reveal V3. */
public final class NativeFortuneRevealChecks {
    private static HubRenderer renderer;
    private static Path output;

    private static void capture(String name, HubFortuneRevealArt.State state, long nowNs)
            throws Exception {
        glClearColor(.14f, .19f, .25f, 1);
        glClear(GL_COLOR_BUFFER_BIT);
        renderer.render(
                1440,
                1000,
                90,
                75,
                1,
                draw -> HubFortuneRevealArt.render(draw, state, -90f, -75f, 1440f, 1000f, nowNs));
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

    public static void main(String[] args) throws Exception {
        String outProp = System.getProperty("pixelmc.fortune.captureDir", "");
        output = outProp.isBlank() ? Path.of("build/fortune-reveal-previews") : Path.of(outProp);
        Files.createDirectories(output);

        GLFWErrorCallback.createPrint(System.err).set();
        if (!glfwInit()) throw new IllegalStateException("GLFW init failed");
        glfwWindowHint(GLFW_VISIBLE, GLFW_FALSE);
        glfwWindowHint(GLFW_CONTEXT_VERSION_MAJOR, 3);
        glfwWindowHint(GLFW_CONTEXT_VERSION_MINOR, 2);
        glfwWindowHint(GLFW_OPENGL_PROFILE, GLFW_OPENGL_CORE_PROFILE);
        long window = glfwCreateWindow(1440, 1000, "fortune-check", 0, 0);
        if (window == 0) throw new IllegalStateException("GLFW window failed");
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

        renderer = new HubRenderer();
        try {
            long base = System.nanoTime();
            // 1. Sealed idle state (light)
            var state =
                    new HubFortuneRevealArt.State(
                            HubFortuneRevealArt.demoFortune("上上签"), false, false, true);
            state.pointerMove(760f, 430f);
            capture("reveal_sealed_idle", state, base + 600_000_000L);

            // 2. Interactive drag-to-unseal mid-tension (~44% dragged: wax seal lifting off paper,
            // swallowtail gold-hemmed sash retracting cleanly inside paper width)
            if (!state.pointerDown(630f, 478f, base + 700_000_000L))
                throw new AssertionError("Expected envelope hit on pointerDown");
            for (int step = 1; step <= 14; step++) {
                long stepNs = base + 700_000_000L + step * 16_000_000L;
                state.pointerDrag(630f + step * 7.4f, 478f, stepNs);
                renderer.render(
                        1440,
                        1000,
                        90,
                        75,
                        1,
                        draw ->
                                HubFortuneRevealArt.render(
                                        draw, state, -90f, -75f, 1440f, 1000f, stepNs));
            }
            if (state.visualDrag() < 0.35f)
                throw new AssertionError(
                        "Expected smooth drag progression, got " + state.visualDrag());
            capture("reveal_sealed_dragging", state, base + 950_000_000L);

            // 3. Revealed 上上签 (light gilded slip, fully settled with stamp & colophon)
            state.jumpToRevealedForTest(base + 2_000_000_000L, 1_300_000_000L);
            capture("reveal_supreme_light", state, base + 2_000_000_000L);

            // 4. Revealed 中平签 (light plain slip, verifies gilded vs plain visual tier contrast)
            var calmLight =
                    new HubFortuneRevealArt.State(
                            HubFortuneRevealArt.demoFortune("中平签"), false, false, true);
            calmLight.jumpToRevealedForTest(base + 2_500_000_000L, 1_300_000_000L);
            capture("reveal_calm_light", calmLight, base + 2_500_000_000L);

            // 5. Sealed idle state (indigo-gold dark mode envelope)
            var darkSealed =
                    new HubFortuneRevealArt.State(
                            HubFortuneRevealArt.demoFortune("上吉签"), true, false, true);
            darkSealed.pointerMove(760f, 430f);
            capture("reveal_sealed_dark", darkSealed, base + 3_000_000_000L);

            // 6. Revealed 上吉签 (indigo-gold dark gilded slip with clean jade mist & colophon)
            var darkRevealed =
                    new HubFortuneRevealArt.State(
                            HubFortuneRevealArt.demoFortune("上吉签"), true, false, true);
            darkRevealed.jumpToRevealedForTest(base + 3_500_000_000L, 1_300_000_000L);
            capture("reveal_auspicious_dark", darkRevealed, base + 3_500_000_000L);

            // Also verify mid-extraction transition frame renders cleanly with zero GL errors
            var midExtract =
                    new HubFortuneRevealArt.State(
                            HubFortuneRevealArt.demoFortune("上上签"), false, false, true);
            midExtract.jumpToRevealedForTest(base + 4_000_000_000L, 260_000_000L);
            renderer.render(
                    1440,
                    1000,
                    90,
                    75,
                    1,
                    draw ->
                            HubFortuneRevealArt.render(
                                    draw,
                                    midExtract,
                                    -90f,
                                    -75f,
                                    1440f,
                                    1000f,
                                    base + 4_000_000_000L));
            if (glGetError() != GL_NO_ERROR)
                throw new AssertionError("GL error in mid-extraction transition");

            System.out.println(
                    "PASS: NativeFortuneRevealChecks captured 6 GPU previews in " + output);
        } finally {
            renderer.close();
            glfwDestroyWindow(window);
            glfwTerminate();
        }
    }
}
