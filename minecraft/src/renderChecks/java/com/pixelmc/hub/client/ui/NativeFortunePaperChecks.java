/* SPDX-License-Identifier: Apache-2.0 */
package com.pixelmc.hub.client.ui;

import static org.lwjgl.glfw.GLFW.*;
import static org.lwjgl.opengl.GL11.*;
import static org.lwjgl.opengl.GL30.*;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.pixelmc.hub.client.render.HubRenderer;

import org.lwjgl.glfw.GLFWErrorCallback;
import org.lwjgl.opengl.GL;
import org.lwjgl.system.MemoryUtil;

import java.awt.image.BufferedImage;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;

import javax.imageio.ImageIO;

/**
 * Offscreen Skija GPU verification and 1260x850 snapshot capture for seasonal limited fortune
 * papers (Plain Frost 「素雪笺」 and Silver Frost 「霜雪银笺」).
 */
public final class NativeFortunePaperChecks {
    private static final int W = 1260, H = 850;
    private static final String PLAYER_ID = "00000000-0000-4000-8000-000000000001";

    private static HubRenderer renderer;
    private static Path output;

    private static void check(boolean condition, String label) {
        if (!condition) throw new AssertionError("Check failed: " + label);
    }

    private static void verifyDataContracts() {
        HubData data = new HubData();

        // Backward-compatible 3-arg and 4-arg Entry constructors default paperStyle to ""
        HubData.Fortune sample = data.fortune(1);
        HubData.Entry e3 = new HubData.Entry(LocalDate.of(2026, 11, 1), "08:00", sample);
        check("".equals(e3.paperStyle()), "3-arg Entry should default paperStyle to empty");
        HubData.Entry e4 =
                new HubData.Entry(LocalDate.of(2026, 11, 1), "08:00", sample, 1762000000000L);
        check("".equals(e4.paperStyle()), "4-arg Entry should default paperStyle to empty");

        // Demo fixtures: 11/01 regular, 11/02 plain frost (中平签), 11/03 silver frost (上上签)
        HubData.Entry regular = data.archive.get(LocalDate.of(2026, 11, 1));
        HubData.Entry plain = data.archive.get(LocalDate.of(2026, 11, 2));
        HubData.Entry silver = data.archive.get(LocalDate.of(2026, 11, 3));
        check(
                HubFortunePaper.resolve(regular) == HubFortunePaper.Tier.REGULAR,
                "11/01 demo should be REGULAR");
        check(
                HubFortunePaper.resolve(plain) == HubFortunePaper.Tier.PLAIN_FROST,
                "11/02 demo should be PLAIN_FROST");
        check(
                HubFortunePaper.resolve(silver) == HubFortunePaper.Tier.SILVER_FROST,
                "11/03 demo should be SILVER_FROST");

        // JSON record decoding with & without top-level paperStyle
        JsonObject withPaper =
                JsonParser.parseString(
                                """
                                {
                                  "date": "2026-12-01",
                                  "at": 1764585600000,
                                  "paperStyle": "winter_frost",
                                  "fortune": {
                                    "id": 10,
                                    "title": "雪路逢灯",
                                    "grade": "上吉签",
                                    "poem": ["雪满重峰掩旧程", "寒溪尽处一窗明"],
                                    "interpretation": "雪掩旧程而灯未灭。"
                                  }
                                }
                                """)
                        .getAsJsonObject();
        HubData.Entry decoded = data.record(withPaper);
        check(decoded != null && "winter_frost".equals(decoded.paperStyle()), "decode paperStyle");
        check(
                HubFortunePaper.resolve(decoded) == HubFortunePaper.Tier.SILVER_FROST,
                "上吉签 + winter_frost -> SILVER_FROST");

        JsonObject legacy =
                JsonParser.parseString(
                                """
                                {
                                  "date": "2026-12-02",
                                  "at": 1764672000000,
                                  "fortune": {
                                    "id": 49,
                                    "title": "湿薪",
                                    "grade": "小凶签",
                                    "poem": ["寒枝带雨压苍苔"],
                                    "interpretation": "薪湿火微。"
                                  }
                                }
                                """)
                        .getAsJsonObject();
        HubData.Entry decodedLegacy = data.record(legacy);
        check(decodedLegacy != null && "".equals(decodedLegacy.paperStyle()), "legacy paperStyle");
        check(
                HubFortunePaper.resolve(decodedLegacy) == HubFortunePaper.Tier.REGULAR,
                "legacy -> REGULAR");

        // Tier mapping exhaustive checks
        check(
                HubFortunePaper.resolve("winter_frost", "上上签") == HubFortunePaper.Tier.SILVER_FROST,
                "上上签 -> SILVER");
        check(
                HubFortunePaper.resolve("winter_frost", "上吉签") == HubFortunePaper.Tier.SILVER_FROST,
                "上吉签 -> SILVER");
        check(
                HubFortunePaper.resolve("winter_frost", "中平签") == HubFortunePaper.Tier.PLAIN_FROST,
                "中平签 -> PLAIN");
        check(
                HubFortunePaper.resolve("winter_frost", "小凶签") == HubFortunePaper.Tier.PLAIN_FROST,
                "小凶签 -> PLAIN");
        check(
                HubFortunePaper.resolve("winter_frost", "下下签") == HubFortunePaper.Tier.PLAIN_FROST,
                "下下签 -> PLAIN");
        check(
                HubFortunePaper.resolve("none", "上上签") == HubFortunePaper.Tier.REGULAR,
                "none -> REGULAR");
        check(
                HubFortunePaper.resolve("unknown_style", "上上签") == HubFortunePaper.Tier.REGULAR,
                "unknown -> REGULAR");
    }

    private static void capture(HubView view, String name, long now) throws Exception {
        glClearColor(.18f, .24f, .27f, 1);
        glClear(GL_COLOR_BUFFER_BIT);
        renderer.render(W, H, 0, 0, 1, d -> view.render(d, -5, -5, now));
        check(glGetError() == GL_NO_ERROR, "GL error in " + name);
        ByteBuffer pix = MemoryUtil.memAlloc(W * H * 4);
        try {
            glReadPixels(0, 0, W, H, GL_RGBA, GL_UNSIGNED_BYTE, pix);
            BufferedImage img = new BufferedImage(W, H, BufferedImage.TYPE_INT_RGB);
            for (int y = 0; y < H; y++) {
                for (int x = 0; x < W; x++) {
                    int i = ((H - 1 - y) * W + x) * 4;
                    img.setRGB(
                            x,
                            y,
                            ((pix.get(i) & 255) << 16)
                                    | ((pix.get(i + 1) & 255) << 8)
                                    | (pix.get(i + 2) & 255));
                }
            }
            ImageIO.write(img, "PNG", output.resolve(name + ".png").toFile());
        } finally {
            MemoryUtil.memFree(pix);
        }
    }

    private static JsonObject buildProfilePayload(
            String paperStyle, String grade, int id, String title, String poem) {
        JsonObject profile =
                JsonParser.parseString(
                                """
                                {
                                  "playerId": "00000000-0000-4000-8000-000000000001",
                                  "name": "霜雪旅人",
                                  "bio": "冬驿初雪，收一枚霜雪银笺，记一程松风与灯火。",
                                  "background": "frost",
                                  "profilePattern": "classic",
                                  "revision": "p-winter-1",
                                  "featuredTitleId": "newyear-2027",
                                  "featuredTitle": {
                                    "id": "newyear-2027",
                                    "name": "踏雪逢春",
                                    "style": "frost",
                                    "icon": "snow",
                                    "rarity": "典藏"
                                  },
                                  "featuredFortuneDate": "2026-11-03"
                                }
                                """)
                        .getAsJsonObject();
        JsonObject fortune = new JsonObject();
        fortune.addProperty("date", "2026-11-03");
        fortune.addProperty("id", id);
        fortune.addProperty("title", title);
        fortune.addProperty("grade", grade);
        fortune.addProperty("poem", poem);
        fortune.addProperty("paperStyle", paperStyle);
        fortune.addProperty("at", 1793708760000L);
        profile.add("featuredFortune", fortune);

        JsonObject response = new JsonObject();
        response.add("profile", profile);
        return response;
    }

    public static void main(String[] args) throws Exception {
        verifyDataContracts();

        String outProp = System.getProperty("pixelmc.paper.captureDir", "");
        String outDir =
                args.length > 0 && !args[0].isBlank()
                        ? args[0]
                        : (!outProp.isBlank() ? outProp : "build/fortune-paper-previews");
        output = Path.of(outDir).toAbsolutePath().normalize();
        Files.createDirectories(output);

        GLFWErrorCallback errors = GLFWErrorCallback.createPrint(System.err);
        errors.set();
        if (!glfwInit()) throw new AssertionError("GLFW unavailable");
        glfwWindowHint(GLFW_VISIBLE, GLFW_FALSE);
        glfwWindowHint(GLFW_CONTEXT_VERSION_MAJOR, 3);
        glfwWindowHint(GLFW_CONTEXT_VERSION_MINOR, 2);
        glfwWindowHint(GLFW_OPENGL_PROFILE, GLFW_OPENGL_CORE_PROFILE);
        long window = glfwCreateWindow(W, H, "Fortune paper checks", 0, 0);
        if (window == 0) throw new AssertionError("Hidden GL unavailable");
        glfwMakeContextCurrent(window);
        GL.createCapabilities();

        int texture = glGenTextures();
        glBindTexture(GL_TEXTURE_2D, texture);
        glTexImage2D(
                GL_TEXTURE_2D, 0, GL_RGBA8, W, H, 0, GL_RGBA, GL_UNSIGNED_BYTE, (ByteBuffer) null);
        int fbo = glGenFramebuffers();
        glBindFramebuffer(GL_FRAMEBUFFER, fbo);
        glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, texture, 0);
        glViewport(0, 0, W, H);

        try {
            renderer = new HubRenderer();
            long now = System.nanoTime() + 10_000_000_000L;

            LocalDate dateRegular = LocalDate.of(2026, 11, 1);
            LocalDate datePlain = LocalDate.of(2026, 11, 2);
            LocalDate dateSilver = LocalDate.of(2026, 11, 3);

            // 1. Winter Light & Dark: Fortunes page (regular, plain frost, silver frost)
            //    + Winter Reading Dialog (silver frost & plain frost)
            for (boolean dark : List.of(false, true)) {
                String mode = dark ? "dark" : "light";
                HubView view = new HubView();
                view.setSettings("always", true);
                view.setDark(dark);
                view.setWinter(true);
                view.open(false);
                view.navigatePage("fortunes");

                view.selectedDate = dateRegular;
                capture(view, "winter-" + mode + "-regular", now);

                view.selectedDate = datePlain;
                capture(view, "winter-" + mode + "-plain", now + 500_000_000L);

                view.selectedDate = dateSilver;
                capture(view, "winter-" + mode + "-silver", now + 1_000_000_000L);

                // Reading modal: Silver Frost
                view.openReading(view.data.archive.get(dateSilver));
                capture(view, "dialog-" + mode + "-silver", now + 1_500_000_000L);
                view.dismissOverlay();

                // Reading modal: Plain Frost
                view.openReading(view.data.archive.get(datePlain));
                capture(view, "dialog-" + mode + "-plain", now + 2_000_000_000L);
                view.dismissOverlay();
            }

            // 2. Public Profile modal: featured fortune with Silver Frost (light & dark)
            for (boolean dark : List.of(false, true)) {
                String mode = dark ? "dark" : "light";
                HubView view = new HubView();
                view.live((module, action, payload) -> {});
                view.setSettings("always", true);
                view.setDark(dark);
                view.setWinter(true);
                view.open(false);
                view.openPublicProfile(PLAYER_ID);
                view.acceptLive(
                        "community",
                        "profile",
                        buildProfilePayload("winter_frost", "上上签", 1, "灯认归人", "远岫云收见旧津，一灯隔水待归人"));
                view.acceptLive(
                        "titles",
                        "playerTitles",
                        JsonParser.parseString(
                                        """
{
  "playerId": "00000000-0000-4000-8000-000000000001",
  "publicVisible": true,
  "titles": [
    {
      "id": "newyear-2027",
      "name": {"segments": [{"text": "踏雪逢春", "color": 6066096}]},
      "category": "元旦纪念",
      "acquiredAt": 1798761600000,
      "presentation": {"badge": "snow", "edition": "frost"},
      "palette": {"accent": 6066096, "light": 15398653, "rarityLabel": "典藏", "edition": "frost"}
    },
    {
      "id": "dew",
      "name": {"segments": [{"text": "朝露行者", "color": 6534813}]},
      "category": "旅途纪念",
      "acquiredAt": 1793577600000,
      "presentation": {"badge": "leaf"},
      "palette": {"accent": 6534813, "light": 14218473, "rarityLabel": "珍藏"}
    }
  ]
}
""")
                                .getAsJsonObject());
                capture(view, "profile-" + mode + "-silver", now + 2_500_000_000L);
            }

            // 3. Winter history list mode check (verifies row tint + pill alignment)
            {
                HubView view = new HubView();
                view.setSettings("always", true);
                view.setDark(false);
                view.setWinter(true);
                view.open(false);
                view.navigatePage("fortunes");
                view.selectedDate = dateSilver;
                capture(view, "winter-light-silver", now + 2_700_000_000L);
                view.mouseClicked(343, 313, 0);
                view.mouseReleased(343, 313, 0);
                capture(view, "winter-light-list", now + 2_900_000_000L);
            }

            // 4. Classic mode spot checks (light & dark calendar + reading modal for Silver Frost)
            {
                HubView view = new HubView();
                view.setSettings("always", true);
                view.setDark(false);
                view.setWinter(false);
                view.open(false);
                view.navigatePage("fortunes");
                view.selectedDate = dateSilver;
                capture(view, "classic-light-silver", now + 3_000_000_000L);

                view.setDark(true);
                capture(view, "classic-dark-silver", now + 3_250_000_000L);

                view.openReading(view.data.archive.get(dateSilver));
                capture(view, "classic-dark-reading-silver", now + 3_500_000_000L);
            }

            renderer.close();
            renderer = null;
            System.out.println("PASS: NativeFortunePaperChecks wrote 16 GPU PNGs to " + output);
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
