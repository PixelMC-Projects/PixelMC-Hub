/* SPDX-License-Identifier: Apache-2.0 */
package com.pixelmc.hub.client.ui;

import com.pixelmc.hub.client.render.HubDraw;

import io.github.humbleui.skija.Canvas;
import io.github.humbleui.skija.Paint;
import io.github.humbleui.skija.PaintMode;

/**
 * Pure Skija renderer for the top-center, edge-fading rectangular unlock banner.
 *
 * <p>Deliberately free of Minecraft classes so headless GPU renderChecks can verify every frame.
 */
public final class HubUnlockBannerArt {
    public record Data(
            String id,
            String name,
            String badge,
            String category,
            String rarityLabel,
            String edition,
            String editionTag,
            int accent) {}

    private static final long ENTER_NS = 400_000_000L;
    private static final long HOLD_NS = 4_600_000_000L;
    private static final long EXIT_NS = 480_000_000L;
    public static final long TOTAL_NS = ENTER_NS + HOLD_NS + EXIT_NS;

    private HubUnlockBannerArt() {}

    public static void render(
            HubDraw d,
            Data data,
            long elapsedNs,
            float viewportX,
            float viewportY,
            float viewportW,
            float viewportH) {
        if (data == null || elapsedNs < 0 || elapsedNs >= TOTAL_NS) return;
        float enterRaw = clamp(elapsedNs / (float) ENTER_NS, 0f, 1f);
        float exitRaw =
                elapsedNs > ENTER_NS + HOLD_NS
                        ? clamp((elapsedNs - ENTER_NS - HOLD_NS) / (float) EXIT_NS, 0f, 1f)
                        : 0f;
        float easeIn = HubMotion.bezier(enterRaw, .22f, 1f, .36f, 1f);
        float easeOut = HubMotion.bezier(exitRaw, .4f, 0f, .2f, 1f);
        float alpha = clamp(easeIn * (1f - easeOut), 0f, 1f);
        if (alpha <= 0.01f) return;

        boolean limited = isLimited(data.edition());
        float fullW = Math.min(viewportW - 36f, limited ? 560f : 460f);
        float h = limited ? 84f : 70f;
        float revealScale = 0.76f + 0.24f * easeIn - 0.08f * easeOut;
        float w = fullW * revealScale;
        float cx = viewportX + viewportW / 2f;
        float x = cx - w / 2f;
        float y = viewportY + 24f - 10f * (1f - easeIn) - 6f * easeOut;

        int coreBg;
        int midBg;
        int glowCol;
        int accent;
        int subInk;
        int hintInk;
        int watermarkCol;
        int[] titleGrad;
        switch (data.edition() == null ? "none" : data.edition()) {
            case "vermilion" -> {
                coreBg = 0xed741c1a;
                midBg = 0xd25c1514;
                glowCol = 0x45f7ac48;
                accent = 0xfff3c874;
                subInk = 0xfff4d4a8;
                hintInk = 0xcce8c49b;
                watermarkCol = 0xfff5ce7a;
                titleGrad = new int[] {0xffffe7a8, 0xffffac6e};
            }
            case "frost" -> {
                coreBg = 0xed1d3b4f;
                midBg = 0xd2142b3c;
                glowCol = 0x429adaf8;
                accent = 0xffb7e5fc;
                subInk = 0xffc8e4f5;
                hintInk = 0xcc9fc4da;
                watermarkCol = 0xffbce8ff;
                titleGrad = new int[] {0xfff4fcff, 0xff9cdbff};
            }
            case "starlight" -> {
                coreBg = 0xed212a44;
                midBg = 0xd2171e34;
                glowCol = 0x3ee8c06c;
                accent = 0xffecc674;
                subInk = 0xffd5d7eb;
                hintInk = 0xccadb4ce;
                watermarkCol = 0xfff0cc7c;
                titleGrad = new int[] {0xfffde9b2, 0xffe0b75e};
            }
            default -> {
                coreBg = 0xe41d282e;
                midBg = 0xc4172126;
                glowCol = HubView.withAlpha(data.accent(), .26f);
                accent = HubView.mix(data.accent(), 0xfff5f0e2, .35f);
                subInk = 0xffdce4e0;
                hintInk = 0xb8b8c4c0;
                watermarkCol = accent;
                titleGrad = new int[] {0xfffcf8ee, HubView.mix(data.accent(), 0xffffffff, .68f)};
            }
        }

        boolean prevLiteral = d.literalColors(true);
        try {
            d.saveLayerAlpha(x - 24f, y - 16f, w + 48f, h + 32f, alpha);

            // 1) Soft centered ambient halo (tall vertical padding so radial fade never clips)
            d.radialGradientRoundRect(
                    x - 16f,
                    y - 28f,
                    w + 32f,
                    h + 56f,
                    0,
                    cx,
                    y + h / 2f,
                    w * .44f,
                    h * .68f,
                    new int[] {0x4807090f, 0x0007090f},
                    new float[] {0f, 1f});

            // 2) Main rectangular ribbon with smooth left & right fade-to-transparent (radius = 0)
            d.linearGradientRoundRect(
                    x,
                    y,
                    w,
                    h,
                    0,
                    90,
                    new int[] {
                        coreBg & 0x00ffffff, midBg, coreBg, coreBg, midBg, coreBg & 0x00ffffff
                    },
                    new float[] {0f, .16f, .34f, .66f, .84f, 1f});

            // Central warm/cool atmospheric bloom
            d.radialGradientRoundRect(
                    x,
                    y,
                    w,
                    h,
                    0,
                    cx,
                    y + h * .46f,
                    w * .38f,
                    h * .85f,
                    new int[] {glowCol, glowCol & 0x00ffffff},
                    new float[] {0f, 1f});

            // 3) Clipped inner ornament, flecks & entrance shimmer sweep
            d.save();
            d.clipRoundRect(x, y, w, h, 0);
            if (limited) {
                HubCollectionArt.editionOrnament(
                        d, data.edition(), cx + 38f, y - 18f, 178f, 118f, watermarkCol, .24f);
                drawBannerFlecks(d, x, y, w, h, accent);
            }
            drawEntranceShimmer(d, data.edition(), limited, x, y, w, h, accent, elapsedNs);
            d.restore();

            // 4) Edge-fading top & bottom hairline rules (zero boxy side walls!)
            int[] ruleColors = {
                accent & 0x00ffffff,
                HubView.withAlpha(accent, .48f),
                HubView.withAlpha(accent, limited ? .95f : .78f),
                HubView.withAlpha(accent, .48f),
                accent & 0x00ffffff
            };
            float[] ruleStops = {0f, .18f, .50f, .82f, 1f};
            d.linearGradientRoundRect(x, y, w, 1.2f, 0, 90, ruleColors, ruleStops);
            d.linearGradientRoundRect(x, y + h - 1.2f, w, 1.2f, 0, 90, ruleColors, ruleStops);

            if (limited) {
                int[] innerRule = {
                    accent & 0x00ffffff,
                    HubView.withAlpha(accent, .28f),
                    HubView.withAlpha(accent, .40f),
                    HubView.withAlpha(accent, .28f),
                    accent & 0x00ffffff
                };
                d.linearGradientRoundRect(
                        x + w * .08f, y + 4f, w * .84f, .8f, 0, 90, innerRule, ruleStops);
                d.linearGradientRoundRect(
                        x + w * .08f, y + h - 4.8f, w * .84f, .8f, 0, 90, innerRule, ruleStops);
                // Top & bottom tiny diamond center finials
                drawDiamond(d, cx, y + 0.6f, 3.6f, accent);
                drawDiamond(d, cx, y + h - 0.6f, 3.6f, accent);
            }

            // 5) Centered composition: [Real Medallion] + [3-Tier Crisp Typography]
            String eyebrow =
                    limited
                            ? "获得典藏限定称号"
                                    + (data.editionTag().isBlank() ? "" : " · " + data.editionTag())
                            : "解锁新称号 · "
                                    + data.category()
                                    + (data.rarityLabel().isBlank()
                                            ? ""
                                            : " · " + data.rarityLabel());
            String hint = "按 H 打开旅人手册即可查看并佩戴";

            float pinSize = limited ? 48f : 40f;
            float gap = 15f;
            float maxTextW = Math.max(140f, fullW * .66f - pinSize - gap);
            float titleSize = limited ? 24f : 20.5f;
            String titleFit = fitText(d, data.name(), maxTextW, titleSize, true, 700, 1.2f);
            String eyebrowFit =
                    fitText(d, eyebrow, maxTextW - (limited ? 14f : 0f), 10.5f, false, 500, .7f);
            String hintFit = fitText(d, hint, maxTextW, 10.5f, false, 400, .2f);

            float eyebrowW =
                    (limited ? 14f : 0f) + d.textWidthTracked(eyebrowFit, 10.5f, 500, .7f, false);
            float titleW = d.textWidthTracked(titleFit, titleSize, 700, 1.2f, true);
            float hintW = d.textWidthTracked(hintFit, 10.5f, 400, .2f, false);
            float blockW = Math.max(eyebrowW, Math.max(titleW, hintW));
            float groupW = pinSize + gap + blockW;
            float startX = cx - groupW / 2f;

            // Medallion icon (real editionPin or watercolor title-pins atlas!)
            float pinY = y + (h - pinSize) / 2f;
            if (limited) {
                HubCollectionArt.editionPin(
                        d, data.edition(), data.badge(), startX, pinY, pinSize, false, 1f);
            } else {
                HubCollectionArt.pin(
                        d,
                        HubCollectionArt.styleForBadge(data.badge()),
                        data.badge(),
                        startX,
                        pinY,
                        pinSize,
                        false,
                        1f);
            }

            // Text stack
            float tx = startX + pinSize + gap;
            float eyebrowBase = y + (limited ? 24f : 21f);
            float titleBase = y + (limited ? 52f : 44.5f);
            float hintBase = y + (limited ? 70f : 60f);

            if (limited) {
                d.icon("sparkles", tx, eyebrowBase - 9.5f, 10.5f, accent);
                d.textTracked(eyebrowFit, tx + 14f, eyebrowBase, 10.5f, accent, 500, .7f, false);
            } else {
                d.textTracked(eyebrowFit, tx, eyebrowBase, 10.5f, subInk, 500, .5f, false);
            }
            // Subtle dark drop shadow behind hero title for crisp contrast
            d.textTracked(titleFit, tx, titleBase + 1.4f, titleSize, 0x66000000, 700, 1.2f, true);
            d.textGradient(
                    titleFit,
                    tx,
                    titleBase,
                    titleSize,
                    700,
                    1.2f,
                    95,
                    titleGrad,
                    new float[] {0f, 1f},
                    true);
            d.textTracked(hintFit, tx, hintBase, 10.5f, hintInk, 400, .2f, false);

            // 6) Symmetric center-shrinking bottom timer bar
            float remaining = clamp(1f - elapsedNs / (float) (ENTER_NS + HOLD_NS), 0f, 1f);
            float barW = w * 0.56f * remaining;
            if (barW > 2f) {
                d.linearGradientRoundRect(
                        cx - barW / 2f,
                        y + h - 2.2f,
                        barW,
                        1.8f,
                        0,
                        90,
                        new int[] {accent & 0x00ffffff, accent, accent, accent & 0x00ffffff},
                        new float[] {0f, .15f, .85f, 1f});
            }

            d.restore();
        } finally {
            d.literalColors(prevLiteral);
        }
    }

    private static void drawBannerFlecks(
            HubDraw d, float x, float y, float w, float h, int accent) {
        float[][] pts = {
            {.22f, .24f, 1.2f},
            {.30f, .76f, 1.1f},
            {.70f, .22f, 1.3f},
            {.78f, .72f, 1.1f},
            {.62f, .82f, 1.0f},
            {.38f, .18f, 1.0f}
        };
        for (int i = 0; i < pts.length; i++) {
            int col = HubView.withAlpha(i % 2 == 0 ? accent : 0xffffffff, .55f);
            d.circle(x + w * pts[i][0], y + h * pts[i][1], pts[i][2], col);
        }
    }

    private static void drawEntranceShimmer(
            HubDraw d,
            String edition,
            boolean limited,
            float x,
            float y,
            float w,
            float h,
            int accent,
            long elapsedNs) {
        if (elapsedNs < 0 || elapsedNs > 2_000_000_000L) return;
        // Diagonal shimmer sweep across ribbon [60ms, 1200ms]
        float sp = clamp((elapsedNs - 60_000_000L) / 1_140_000_000f, 0f, 1f);
        if (sp > 0f && sp < 1f) {
            float eased = HubMotion.bezier(sp, .22f, 1f, .36f, 1f);
            float sa = sp < .24f ? sp / .24f : 1f - (sp - .24f) / .76f;
            float sx = x + w * (.10f + .80f * eased);
            Canvas c = d.canvas();
            c.save();
            c.translate(sx, y + h / 2f);
            c.rotate(18f);
            c.translate(-sx, -(y + h / 2f));
            if ("frost".equals(edition)) {
                d.linearGradientRoundRect(
                        sx - 44,
                        y - 24,
                        88,
                        h + 48,
                        0,
                        90,
                        new int[] {
                            0x00c3eeff,
                            HubView.withAlpha(0xffc3eeff, .28f * sa),
                            HubView.withAlpha(0xffffffff, .44f * sa),
                            HubView.withAlpha(0xffc3eeff, .08f * sa),
                            HubView.withAlpha(0xffa5e2ff, .24f * sa),
                            0x00a5e2ff
                        },
                        new float[] {0f, .32f, .44f, .55f, .68f, 1f});
            } else {
                int tint = limited ? accent : 0xffffffff;
                d.linearGradientRoundRect(
                        sx - 48,
                        y - 24,
                        96,
                        h + 48,
                        0,
                        90,
                        new int[] {
                            tint & 0x00ffffff,
                            HubView.withAlpha(tint, (limited ? .34f : .18f) * sa),
                            tint & 0x00ffffff
                        },
                        new float[] {0f, .50f, 1f});
            }
            c.restore();
        }
        if (!limited) return;
        // Subtle 4-particle flourish inside the center band
        long[] delays = {80_000_000L, 220_000_000L, 340_000_000L, 460_000_000L};
        float[][] pts = {{.24f, .72f}, {.34f, .28f}, {.68f, .30f}, {.76f, .68f}};
        for (int i = 0; i < 4; i++) {
            float p = clamp((elapsedNs - delays[i]) / 1_450_000_000f, 0f, 1f);
            if (p <= 0f || p >= 1f) continue;
            float pa = p < .32f ? p / .32f : 1f - (p - .32f) / .68f;
            float px = x + w * pts[i][0];
            float py = y + h * pts[i][1];
            if ("vermilion".equals(edition)) {
                float dy = 10f - 28f * HubMotion.easeOut(p);
                d.circle(px, py + dy, 4.2f, HubView.withAlpha(0xfff2b84b, .30f * pa));
                d.circle(px, py + dy, 1.9f, HubView.withAlpha(0xfffff2c2, .92f * pa));
            } else {
                drawSpark(
                        d,
                        px,
                        py,
                        4.8f * (.45f + .75f * pa),
                        "frost".equals(edition) ? p * 90f : 0f,
                        "frost".equals(edition) ? 0xffffffff : 0xffffefc0,
                        pa);
            }
        }
    }

    private static void drawDiamond(HubDraw d, float cx, float cy, float r, int color) {
        Canvas c = d.canvas();
        c.save();
        c.translate(cx, cy);
        c.rotate(45f);
        d.rect(-r / 2f, -r / 2f, r, r, color);
        c.restore();
    }

    private static void drawSpark(
            HubDraw d, float cx, float cy, float r, float deg, int color, float alpha) {
        if (alpha <= 0.02f) return;
        Canvas c = d.canvas();
        c.save();
        c.translate(cx, cy);
        if (deg != 0f) c.rotate(deg);
        try (Paint p =
                new Paint()
                        .setAntiAlias(true)
                        .setColor(HubView.withAlpha(color, alpha * .92f))
                        .setStrokeWidth(1.3f)
                        .setMode(PaintMode.STROKE)) {
            c.drawLine(-r, 0, r, 0, p);
            c.drawLine(0, -r, 0, r, p);
        }
        c.restore();
    }

    private static String fitText(
            HubDraw d,
            String text,
            float maxW,
            float size,
            boolean serif,
            int weight,
            float tracking) {
        if (text == null || text.isEmpty()) return "";
        if (d.textWidthTracked(text, size, weight, tracking, serif) <= maxW) return text;
        int end = text.length();
        while (end > 1
                && d.textWidthTracked(text.substring(0, end) + "…", size, weight, tracking, serif)
                        > maxW) {
            end--;
        }
        return text.substring(0, end) + "…";
    }

    private static boolean isLimited(String edition) {
        return "vermilion".equals(edition)
                || "frost".equals(edition)
                || "starlight".equals(edition);
    }

    private static float clamp(float v, float min, float max) {
        return Math.max(min, Math.min(max, v));
    }
}
