/* SPDX-License-Identifier: Apache-2.0 */
package com.pixelmc.hub.client.ui;

import com.pixelmc.hub.client.render.HubDraw;

import io.github.humbleui.skija.Canvas;
import io.github.humbleui.skija.FilterMipmap;
import io.github.humbleui.skija.FilterMode;
import io.github.humbleui.skija.Image;
import io.github.humbleui.skija.ImageFilter;
import io.github.humbleui.skija.MipmapMode;
import io.github.humbleui.skija.Paint;
import io.github.humbleui.skija.PaintMode;
import io.github.humbleui.skija.PaintStrokeCap;
import io.github.humbleui.skija.PaintStrokeJoin;
import io.github.humbleui.skija.Path;
import io.github.humbleui.skija.PathBuilder;
import io.github.humbleui.skija.SamplingMode;
import io.github.humbleui.skija.Shader;
import io.github.humbleui.types.RRect;
import io.github.humbleui.types.Rect;

/**
 * Pure Skija artisan renderer for seasonal limited fortune papers (Winter Frost: Plain Frost 「素雪笺」
 * and Silver Frost 「霜雪银笺」).
 *
 * <p>Combines custom deckle-edge Xuan-paper textures with razor-sharp Skija vector gilded-silver
 * double borders, corner frost-crystal fretwork, ultra-subtle snowflake/pine watermarks, carved
 * seals, and miniature profile/calendar emblems across both light and dark themes.
 */
final class HubFortunePaper {
    static final String STYLE_WINTER_FROST = "winter_frost";

    private static final String IMG_PLAIN_LIGHT = "images/fortune/winter-frost-plain-light.png";
    private static final String IMG_PLAIN_DARK = "images/fortune/winter-frost-plain-dark.png";
    private static final String IMG_SILVER_LIGHT = "images/fortune/winter-frost-silver-light.png";
    private static final String IMG_SILVER_DARK = "images/fortune/winter-frost-silver-dark.png";

    private static final SamplingMode SMOOTH =
            new FilterMipmap(FilterMode.LINEAR, MipmapMode.LINEAR);

    enum Tier {
        REGULAR("", "", ""),
        PLAIN_FROST("素雪笺", "冬驿 · 素雪笺", "素雪"),
        SILVER_FROST("霜雪银笺", "冬驿 · 霜雪银笺", "银笺");

        private final String label;
        private final String inscription;
        private final String shortLabel;

        Tier(String label, String inscription, String shortLabel) {
            this.label = label;
            this.inscription = inscription;
            this.shortLabel = shortLabel;
        }

        boolean isSeasonal() {
            return this != REGULAR;
        }

        boolean isSilver() {
            return this == SILVER_FROST;
        }

        String label() {
            return label;
        }

        String inscription() {
            return inscription;
        }

        String shortLabel() {
            return shortLabel;
        }
    }

    record Palette(
            int ink,
            int subInk,
            int divider,
            int outerFrame,
            int innerFrame,
            int[] silverGrad,
            int ornament,
            int watermark,
            int headBgTop,
            int headBgBot,
            int headBorder,
            int headText,
            int numberInk,
            int stampColor,
            int sealBgTop,
            int sealBgBot,
            int sealRim,
            int sealGlyph,
            int inscription,
            int badgeAccent,
            int pillBg,
            int pillBorder,
            int pillText) {}

    private HubFortunePaper() {}

    static Tier resolve(HubData.Entry entry) {
        if (entry == null || entry.fortune() == null) return Tier.REGULAR;
        return resolve(entry.paperStyle(), entry.fortune().grade());
    }

    static Tier resolve(String paperStyle, String grade) {
        if (paperStyle == null || !STYLE_WINTER_FROST.equals(paperStyle.trim())) {
            return Tier.REGULAR;
        }
        String g = grade == null ? "" : grade.trim();
        if ("上上签".equals(g) || "上吉签".equals(g)) {
            return Tier.SILVER_FROST;
        }
        return Tier.PLAIN_FROST;
    }

    static Palette palette(Tier tier, boolean dark) {
        if (tier == Tier.SILVER_FROST) {
            if (dark) {
                return new Palette(
                        0xffedf6fd,
                        0xffa1c4dc,
                        0x7a96c1df,
                        0xff9bc4e0,
                        0x7898c0dc,
                        new int[] {0xff6f9fc0, 0xffe0f2ff, 0xff5a8db0, 0xffcbe5f8, 0xff7aa8c8},
                        0xd0c4e2f5,
                        0x14b8dff8,
                        0xff215278,
                        0xff163956,
                        0xcce0f3ff,
                        0xfff5fbff,
                        0xffb8dcf2,
                        0xff9ccbe6,
                        0xff2f6690,
                        0xff183b58,
                        0xd8d6ecfa,
                        0xfff0f9ff,
                        0xffaad0e8,
                        0xff84c4ec,
                        0x402a5d82,
                        0x99a8d6f2,
                        0xffd8effd);
            }
            return new Palette(
                    0xff162e42,
                    0xff3e617c,
                    0x805d8eb0,
                    0xff6e99b8,
                    0xa68cb4d0,
                    new int[] {0xff5c89aa, 0xffc6e1f2, 0xff4c7a9c, 0xffb3d4ea, 0xff628fae},
                    0xd4507fa0,
                    0x123e7399,
                    0xff1d4a6e,
                    0xff2e658d,
                    0xd4d2e8f7,
                    0xfff4fbff,
                    0xff245579,
                    0xff275a7f,
                    0xff22547a,
                    0xff163a57,
                    0xd4d5ebfa,
                    0xfff2faff,
                    0xff335f80,
                    0xff35739e,
                    0x263877a3,
                    0x805a92ba,
                    0xff1f5278);
        }
        // PLAIN_FROST (素雪笺)
        if (dark) {
            return new Palette(
                    0xffe2eff7,
                    0xff8eaec4,
                    0x6684abc4,
                    0x9e82a9c2,
                    0x5482a9c2,
                    new int[] {0xff6e93ad, 0xffa8c7db, 0xff6e93ad},
                    0xa89bc0d6,
                    0x0fa4cbe3,
                    0xff2b536e,
                    0xff214259,
                    0x8ca2c7de,
                    0xffeaf6fd,
                    0xff9ec2d9,
                    0xff88b5d1,
                    0xff2a526e,
                    0xff1d3d54,
                    0xa8a8cce3,
                    0xffe6f4fc,
                    0xff88abc2,
                    0xff79adc9,
                    0x342a526d,
                    0x7a8bb7d1,
                    0xffc5e1f2);
        }
        return new Palette(
                0xff1e3545,
                0xff4e6b80,
                0x6e6e94ae,
                0xff8faec4,
                0x8ca7c3d6,
                new int[] {0xff85a6bd, 0xffb8d0e0, 0xff85a6bd},
                0xb86f93ad,
                0x0d547e99,
                0xff3f6b86,
                0xff335a73,
                0x80c5dceb,
                0xfff4fafe,
                0xff3a647d,
                0xff3e6c87,
                0xff3c6985,
                0xff2e546d,
                0xa8c6dfee,
                0xfff2f9fd,
                0xff4f738c,
                0xff5282a1,
                0x1f497a99,
                0x6678a3be,
                0xff36607a);
    }

    private static String slipResource(Tier tier, boolean dark) {
        if (tier == Tier.SILVER_FROST) {
            return dark ? IMG_SILVER_DARK : IMG_SILVER_LIGHT;
        }
        return dark ? IMG_PLAIN_DARK : IMG_PLAIN_LIGHT;
    }

    /**
     * Draws the full deckle-edge seasonal Xuan-paper slip with artisan double borders, corner
     * frostwork, and (for Silver Frost) restrained frost-crystal watermark.
     */
    static void drawJournalBackdrop(
            HubDraw d, Tier tier, float x, float y, float w, float h, boolean dark) {
        if (!tier.isSeasonal()) return;
        Palette pal = palette(tier, dark);
        Image img = d.imageResource(slipResource(tier, dark));
        Canvas c = d.canvas();

        // 1) Tactile paper drop shadow matching journal-slip.png depth
        try (ImageFilter shadow =
                        ImageFilter.makeDropShadow(
                                1f, 3.5f, 2.2f, 2.2f, dark ? 0x90070f18 : 0x5c192b38);
                Paint p = new Paint().setAntiAlias(true).setImageFilter(shadow)) {
            c.drawImageRect(
                    img,
                    Rect.makeWH(img.getWidth(), img.getHeight()),
                    Rect.makeXYWH(x, y, w, h),
                    SMOOTH,
                    p,
                    false);
        }

        // Safe frame inset inside the natural deckle margin (~3.2% of width/height)
        float fx = x + w * 0.068f;
        float fy = y + h * 0.044f;
        float fw = w - w * 0.136f;
        float fh = h - h * 0.088f;

        // 2) Silver Frost exclusive: ultra-subtle snowflake & cold-pine crystal watermark
        if (tier.isSilver()) {
            drawFrostWatermark(c, fx, fy, fw, fh, pal.watermark());
        }

        // 3) Artisan double inner border + corner ornaments
        drawArtisanBorders(c, tier, pal, fx, fy, fw, fh, 2.5f, 1f);
    }

    /**
     * Draws the seasonal header seal (cold frost-blue or deep glacier-blue with gilded silver rim).
     */
    static void drawJournalHeaderImprint(
            HubDraw d,
            HubView ui,
            Tier tier,
            HubData.Fortune fortune,
            float cx,
            float y,
            boolean dark) {
        Palette pal = palette(tier, dark);
        String grade = fortune == null ? "未收藏" : fortune.grade();
        String number = fortune == null ? "" : "第 " + fortune.id() + " 签";
        float gw = ui.trackedWidth(grade, 12, 1.4f, 650, true) + 14;
        float nw = number.isEmpty() ? 0 : d.textWidthSerif(number, 11, false);
        float x = cx - (gw + (number.isEmpty() ? 0 : 8 + nw)) / 2f;

        boolean prev = d.literalColors(true);
        try {
            d.linearGradientRoundRect(
                    x,
                    y,
                    gw,
                    22,
                    3.5f,
                    145,
                    new int[] {pal.headBgTop(), pal.headBgBot()},
                    new float[] {0f, 1f});
            d.strokeRoundRect(
                    x + 0.5f,
                    y + 0.5f,
                    gw - 1f,
                    21f,
                    3.5f,
                    tier.isSilver() ? 1.15f : 0.85f,
                    pal.headBorder());
            if (tier.isSilver()) {
                // Fine inner gilded-silver hairline highlight on top edge
                d.line(x + 3f, y + 1.8f, x + gw - 3f, y + 1.8f, 0.7f, 0x48ffffff);
            }
            ui.tracked(grade, x + 7f, y + 15.5f, 12, 1.4f, pal.headText(), 650, true);
            if (!number.isEmpty()) {
                ui.serif(number, x + gw + 8f, y + 15f, 11, pal.numberInk(), false);
            }
        } finally {
            d.literalColors(prev);
        }
    }

    /**
     * Draws the seasonal footer row (owner/time + harmonized archive stamp) and the bottom seasonal
     * inscription (with miniature circular frost seal for Silver Frost).
     */
    static void drawJournalFooter(
            HubDraw d,
            HubView ui,
            Tier tier,
            String footerText,
            boolean archived,
            float cx,
            float footerY,
            float slipTop,
            float slipW,
            float slipH,
            boolean dark) {
        Palette pal = palette(tier, dark);
        boolean prev = d.literalColors(true);
        try {
            float fw = d.textWidth(footerText, 10, false);
            float fx = cx - (fw + (archived ? 23f : 0f)) / 2f;
            ui.text(footerText, fx, footerY, 10, pal.subInk(), false);
            if (archived) {
                float stampX = fx + fw + 6f;
                float stampY = footerY - 13f;
                d.save();
                d.canvas().translate(stampX + 8.5f, stampY + 8.5f);
                d.canvas().rotate(-5f);
                d.canvas().translate(-(stampX + 8.5f), -(stampY + 8.5f));
                d.strokeRoundRect(stampX, stampY, 17, 17, 3, 1, pal.stampColor());
                d.strokeRoundRect(stampX + 2, stampY + 2, 13, 13, 2, 0.85f, pal.stampColor());
                ui.serifCenter("藏", stampX + 8.5f, stampY + 12.5f, 11, pal.stampColor(), true);
                d.restore();
            }

            // Bottom seasonal colophon safely inside the inner bottom border
            float innerBottom = slipTop + slipH - slipH * 0.044f - (tier.isSilver() ? 4.5f : 3.5f);
            float insY = Math.min(innerBottom - 9.5f, Math.max(footerY + 20f, innerBottom - 12f));
            if (insY - footerY >= 14f) {
                drawBottomInscription(d, ui, tier, pal, cx, insY, slipW);
            }
        } finally {
            d.literalColors(prev);
        }
    }

    private static void drawBottomInscription(
            HubDraw d, HubView ui, Tier tier, Palette pal, float cx, float baselineY, float slipW) {
        String text = tier.inscription();
        float fontSize = slipW < 220 ? 8.5f : 9.2f;
        float tw = ui.trackedWidth(text, fontSize, 1.1f, 500, true);
        if (tier.isSilver()) {
            float sealSize = 13.5f;
            float gap = 5.5f;
            float totalW = sealSize + gap + tw;
            float startX = cx - totalW / 2f;
            drawMiniFrostSeal(
                    d.canvas(),
                    startX + sealSize / 2f,
                    baselineY - fontSize * 0.36f,
                    sealSize / 2f,
                    pal);
            ui.tracked(
                    text,
                    startX + sealSize + gap,
                    baselineY,
                    fontSize,
                    1.1f,
                    pal.inscription(),
                    550,
                    true);
            // Subtle flanking silver micro-diamonds
            float flankPad = 7f;
            drawTinyDiamond(
                    d.canvas(),
                    startX - flankPad,
                    baselineY - fontSize * 0.36f,
                    1.7f,
                    HubWinterSheet.alpha(pal.ornament(), 0.72f));
            drawTinyDiamond(
                    d.canvas(),
                    startX + totalW + flankPad,
                    baselineY - fontSize * 0.36f,
                    1.7f,
                    HubWinterSheet.alpha(pal.ornament(), 0.72f));
        } else {
            ui.tracked(text, cx - tw / 2f, baselineY, fontSize, 1.0f, pal.inscription(), 450, true);
            float flankPad = 6.5f;
            drawTinyDiamond(
                    d.canvas(),
                    cx - tw / 2f - flankPad,
                    baselineY - fontSize * 0.36f,
                    1.4f,
                    HubWinterSheet.alpha(pal.ornament(), 0.62f));
            drawTinyDiamond(
                    d.canvas(),
                    cx + tw / 2f + flankPad,
                    baselineY - fontSize * 0.36f,
                    1.4f,
                    HubWinterSheet.alpha(pal.ornament(), 0.62f));
        }
    }

    /**
     * Draws a crisp Classic-mode rounded card backed by the seasonal Xuan-paper texture (cropped
     * cleanly inside the deckle margin) plus artisan double borders & subtle frost details.
     */
    static void drawClassicCardPaper(
            HubDraw d,
            Tier tier,
            float x,
            float y,
            float w,
            float h,
            float radius,
            boolean dark,
            float opacity) {
        if (!tier.isSeasonal()) return;
        Palette pal = palette(tier, dark);
        Image img = d.imageResource(slipResource(tier, dark));
        boolean prev = d.literalColors(true);
        try {
            d.boxShadow(
                    x,
                    y,
                    w,
                    h,
                    radius,
                    0,
                    5,
                    16,
                    0,
                    HubWinterSheet.alpha(dark ? 0x5205101c : 0x26295270, opacity));
            d.save();
            d.clipRoundRect(x, y, w, h, radius);
            // Crop inside the deckle margin (28..w-28) so rounded cards have seamless Xuan paper
            Rect src = Rect.makeXYWH(28f, 28f, img.getWidth() - 56f, img.getHeight() - 56f);
            try (Paint p = new Paint().setAntiAlias(true).setAlphaf(opacity)) {
                d.canvas().drawImageRect(img, src, Rect.makeXYWH(x, y, w, h), SMOOTH, p, false);
            }
            if (tier.isSilver()) {
                drawFrostWatermark(
                        d.canvas(),
                        x + 6f,
                        y + 6f,
                        w - 12f,
                        h - 12f,
                        HubWinterSheet.alpha(pal.watermark(), opacity));
            }
            d.restore();

            // Outer hairline rim
            d.strokeRoundRect(
                    x + 0.5f,
                    y + 0.5f,
                    w - 1f,
                    h - 1f,
                    radius,
                    1f,
                    HubWinterSheet.alpha(pal.outerFrame(), opacity * 0.85f));
            // Inner artisan double frame & frost corner ornaments (inset generously for rounded
            // Classic cards so corner fretwork breathes cleanly inside the outer arc)
            float pad = Math.max(8f, radius * 0.65f);
            drawArtisanBorders(
                    d.canvas(),
                    tier,
                    pal,
                    x + pad,
                    y + pad,
                    w - pad * 2f,
                    h - pad * 2f,
                    Math.max(2.5f, radius - pad + 1.5f),
                    opacity);
        } finally {
            d.literalColors(prev);
        }
    }

    /** Draws a compact bottom inscription inside Classic preview / reading modal cards. */
    static void drawClassicInscription(
            HubDraw d,
            HubView ui,
            Tier tier,
            float cx,
            float baselineY,
            boolean dark,
            float opacity) {
        if (!tier.isSeasonal()) return;
        Palette pal = palette(tier, dark);
        boolean prev = d.literalColors(true);
        try {
            d.saveLayerAlpha(cx - 120, baselineY - 16, 240, 26, opacity);
            drawBottomInscription(d, ui, tier, pal, cx, baselineY, 240f);
            d.restore();
        } finally {
            d.literalColors(prev);
        }
    }

    /**
     * Draws a tiny, crisp frost-blue snowflake/diamond indicator for calendar cells & history rows.
     * Deliberately compact so it never expands cells or crowds dates/titles.
     */
    static void drawMicroMark(
            HubDraw d, Tier tier, float cx, float cy, float radius, boolean dark) {
        if (!tier.isSeasonal()) return;
        Palette pal = palette(tier, dark);
        Canvas c = d.canvas();
        if (tier.isSilver()) {
            // Crisp 6-branch miniature ice crystal with bright center
            try (Paint stroke =
                            new Paint()
                                    .setAntiAlias(true)
                                    .setMode(PaintMode.STROKE)
                                    .setStrokeCap(PaintStrokeCap.ROUND)
                                    .setStrokeWidth(Math.max(0.85f, radius * 0.25f))
                                    .setColor(pal.badgeAccent());
                    Paint fill = new Paint().setAntiAlias(true).setColor(pal.headBorder())) {
                for (int i = 0; i < 3; i++) {
                    double a = Math.toRadians(i * 60.0 + 30.0);
                    float dx = (float) Math.cos(a) * radius;
                    float dy = (float) Math.sin(a) * radius;
                    c.drawLine(cx - dx, cy - dy, cx + dx, cy + dy, stroke);
                }
                c.drawCircle(cx, cy, Math.max(1.0f, radius * 0.30f), fill);
            }
        } else {
            // Subtle 4-point frost diamond for Plain Frost
            drawTinyDiamond(c, cx, cy, radius * 0.85f, pal.badgeAccent());
        }
    }

    /**
     * Draws a refined capsule tag (e.g. 「素雪笺」 / 「霜雪银笺」) for public profiles & history lists.
     * Returns total drawn width so callers can lay out adjacent labels cleanly.
     */
    static float drawTierPill(
            HubDraw d, Tier tier, float x, float baselineY, float fontSize, boolean dark) {
        if (!tier.isSeasonal()) return 0f;
        Palette pal = palette(tier, dark);
        String label = tier.label();
        float textW = d.textWidth(label, fontSize, 550);
        float iconW = fontSize * 0.72f;
        float padX = 5.5f;
        float gap = 3.5f;
        float pillW = padX * 2f + iconW + gap + textW;
        float pillH = fontSize + 5.5f;
        float top = baselineY - fontSize * 0.82f - 2.3f;

        boolean prev = d.literalColors(true);
        try {
            d.roundRect(x, top, pillW, pillH, pillH / 2f, pal.pillBg());
            d.strokeRoundRect(
                    x + 0.5f,
                    top + 0.5f,
                    pillW - 1f,
                    pillH - 1f,
                    pillH / 2f,
                    0.85f,
                    pal.pillBorder());
            drawMicroMark(d, tier, x + padX + iconW * 0.45f, top + pillH / 2f, iconW * 0.42f, dark);
            d.text(label, x + padX + iconW + gap, baselineY, fontSize, pal.pillText(), 550);
        } finally {
            d.literalColors(prev);
        }
        return pillW;
    }

    /**
     * Draws a miniature tactile seasonal fortune paper card (used in public profile featured
     * fortune slot, ~47x65 box).
     */
    static void drawProfileMiniSlip(
            HubDraw d, Tier tier, float x, float y, float w, float h, boolean dark) {
        if (!tier.isSeasonal()) return;
        Palette pal = palette(tier, dark);
        Image img = d.imageResource(slipResource(tier, dark));
        Canvas c = d.canvas();

        boolean prev = d.literalColors(true);
        try {
            // Soft floating shadow
            d.boxShadow(x, y, w, h, 4.5f, 0, 3, 8, 0, dark ? 0x66060f1a : 0x33244966);
            // Clipped Xuan-paper miniature body
            d.save();
            d.clipRoundRect(x, y, w, h, 4.5f);
            Rect src = Rect.makeXYWH(24f, 24f, img.getWidth() - 48f, img.getHeight() - 48f);
            try (Paint p = new Paint().setAntiAlias(true)) {
                c.drawImageRect(img, src, Rect.makeXYWH(x, y, w, h), SMOOTH, p, false);
            }
            // Faint bottom frost mist sheen for Silver Frost
            if (tier.isSilver()) {
                d.radialGradientRoundRect(
                        x,
                        y,
                        w,
                        h,
                        4.5f,
                        x + w * 0.5f,
                        y + h * 0.18f,
                        w * 0.85f,
                        h * 0.55f,
                        new int[] {dark ? 0x269ad5fa : 0x48ffffff, 0x00ffffff},
                        new float[] {0f, 1f});
            }
            d.restore();

            // Outer frame (gilded silver gradient for Silver Frost, frost-silver for Plain Frost)
            if (tier.isSilver()) {
                try (Shader grad = Shader.makeLinearGradient(x, y, x + w, y + h, pal.silverGrad());
                        Paint p =
                                new Paint()
                                        .setAntiAlias(true)
                                        .setMode(PaintMode.STROKE)
                                        .setStrokeWidth(1.25f)
                                        .setShader(grad)) {
                    c.drawRRect(RRect.makeXYWH(x + 0.6f, y + 0.6f, w - 1.2f, h - 1.2f, 4.5f), p);
                }
            } else {
                d.strokeRoundRect(x + 0.5f, y + 0.5f, w - 1f, h - 1f, 4.5f, 1f, pal.outerFrame());
            }
            // Fine inner frame
            d.strokeRoundRect(x + 3.2f, y + 3.2f, w - 6.4f, h - 6.4f, 2.2f, 0.7f, pal.innerFrame());

            // Miniature header grade seal pill
            float sealW = w * 0.42f;
            float sealH = 5.5f;
            float sealX = x + (w - sealW) / 2f;
            float sealY = y + 7.5f;
            d.linearGradientRoundRect(
                    sealX,
                    sealY,
                    sealW,
                    sealH,
                    1.5f,
                    145,
                    new int[] {pal.headBgTop(), pal.headBgBot()},
                    new float[] {0f, 1f});

            // Miniature vertical calligraphy strokes with organic varied lengths (avoids barcode
            // look while preserving authentic vertical fortune-slip silhouette)
            float lineTop = y + 17.5f;
            float span = h - 35f;
            int colInk = HubWinterSheet.alpha(pal.ink(), 0.78f);
            int colSub = HubWinterSheet.alpha(pal.ink(), 0.48f);
            // Rightmost title stroke (bold, slightly shorter like a 4-char title)
            d.line(
                    x + w * 0.70f,
                    lineTop + 1f,
                    x + w * 0.70f,
                    lineTop + span * 0.72f,
                    1.85f,
                    colInk);
            // Delicate vertical divider
            d.line(
                    x + w * 0.59f,
                    lineTop,
                    x + w * 0.59f,
                    lineTop + span * 0.94f,
                    0.65f,
                    pal.divider());
            // Three poem column strokes with natural calligraphic cadence
            d.line(
                    x + w * 0.48f,
                    lineTop + 0.5f,
                    x + w * 0.48f,
                    lineTop + span * 0.92f,
                    1.0f,
                    colSub);
            d.line(
                    x + w * 0.38f,
                    lineTop + 0.5f,
                    x + w * 0.38f,
                    lineTop + span * 0.84f,
                    1.0f,
                    colSub);
            d.line(
                    x + w * 0.28f,
                    lineTop + 0.5f,
                    x + w * 0.28f,
                    lineTop + span * 0.88f,
                    1.0f,
                    colSub);

            // Miniature bottom emblem (circular frost seal for Silver Frost, tiny diamond for
            // Plain)
            if (tier.isSilver()) {
                drawMiniFrostSeal(c, x + w / 2f, y + h - 9.5f, 4.2f, pal);
            } else {
                drawTinyDiamond(c, x + w / 2f, y + h - 9.5f, 2.3f, pal.badgeAccent());
            }
        } finally {
            d.literalColors(prev);
        }
    }

    /**
     * Draws an organic keepsake-journal watercolor wash and open framing accents inside a
     * Winter-mode calendar cell, letting the continuous warm journal paper & grain show through
     * naturally without any opaque blue box.
     */
    static void drawWinterCalendarCell(
            HubDraw d,
            Tier tier,
            float x,
            float y,
            float w,
            float h,
            boolean selected,
            boolean hovered,
            boolean dark) {
        if (!tier.isSeasonal()) return;
        Canvas c = d.canvas();
        float pad = 2.0f;
        float ix = x + pad;
        float iy = y + pad;
        float iw = w - pad * 2f;
        float ih = h - pad * 2f;

        boolean prev = d.literalColors(true);
        try {
            if (tier.isSilver()) {
                // Soft feathered glacier-mist watercolor wash that melts seamlessly into the
                // journal page (alpha ~0.22..0.26 at center, fading completely to 0 at edges)
                int washCenter =
                        dark
                                ? (selected ? 0x4478bce0 : 0x3a6cb0d4)
                                : (selected ? 0x424a84a8 : 0x365892b5);
                int washMid = dark ? 0x1a5694b5 : 0x166da2c2;
                d.radialGradientRoundRect(
                        ix,
                        iy,
                        iw,
                        ih,
                        4f,
                        x + w * 0.50f,
                        y + h * 0.48f,
                        w * 0.54f,
                        h * 0.56f,
                        new int[] {washCenter, washMid, washMid & 0x00ffffff},
                        new float[] {0f, 0.58f, 1f});
                // Subtle whisper of moonlight/frost sheen near top-center
                d.radialGradientRoundRect(
                        ix,
                        iy,
                        iw,
                        ih,
                        4f,
                        x + w * 0.50f,
                        y + h * 0.16f,
                        w * 0.46f,
                        h * 0.34f,
                        new int[] {dark ? 0x1ca6daf7 : 0x38ffffff, 0x00ffffff},
                        new float[] {0f, 1f});

                if (hovered && !selected) {
                    d.roundRect(ix, iy, iw, ih, 4f, dark ? 0x12c8e8fa : 0x1232698c);
                }

                // Editorial photo-mount / keepsake L-corner marks (open breathable edges, zero
                // closed box outline!)
                float cx0 = x + 4.2f;
                float cy0 = y + 4.2f;
                float cx1 = x + w - 4.2f;
                float cy1 = y + h - 4.2f;
                float leg = 6.2f;
                int cornerCol =
                        dark
                                ? (selected ? 0xebc6e8fa : 0xc09acbe6)
                                : (selected ? 0xe02c6185 : 0xb8467a9c);
                try (Paint stroke =
                        new Paint()
                                .setAntiAlias(true)
                                .setMode(PaintMode.STROKE)
                                .setStrokeCap(PaintStrokeCap.ROUND)
                                .setStrokeJoin(PaintStrokeJoin.MITER)
                                .setStrokeWidth(selected ? 1.25f : 1.0f)
                                .setColor(cornerCol)) {
                    // Top-left L corner
                    c.drawLine(cx0, cy0 + leg, cx0, cy0, stroke);
                    c.drawLine(cx0, cy0, cx0 + leg, cy0, stroke);
                    // Top-right L corner
                    c.drawLine(cx1 - leg, cy0, cx1, cy0, stroke);
                    c.drawLine(cx1, cy0, cx1, cy0 + leg, stroke);
                    // Bottom-left L corner
                    c.drawLine(cx0, cy1 - leg, cx0, cy1, stroke);
                    c.drawLine(cx0, cy1, cx0 + leg, cy1, stroke);
                    // Bottom-right L corner
                    c.drawLine(cx1 - leg, cy1, cx1, cy1, stroke);
                    c.drawLine(cx1, cy1, cx1, cy1 - leg, stroke);
                }

                // Crisp miniature 6-ray snow crystal nestled cleanly inside the top-left space
                drawMicroMark(d, tier, x + 12.2f, y + 12.0f, 3.0f, dark);
            } else {
                // Plain Frost: ultra-gentle pine-celadon frost watercolor tint (alpha ~0.14..0.17)
                int washCenter =
                        dark
                                ? (selected ? 0x3082b4c9 : 0x2674a6bc)
                                : (selected ? 0x2c568194 : 0x24628c9e);
                int washMid = dark ? 0x106897ab : 0x0e6e98ab;
                d.radialGradientRoundRect(
                        ix,
                        iy,
                        iw,
                        ih,
                        4f,
                        x + w * 0.50f,
                        y + h * 0.50f,
                        w * 0.52f,
                        h * 0.54f,
                        new int[] {washCenter, washMid, washMid & 0x00ffffff},
                        new float[] {0f, 0.60f, 1f});

                if (hovered && !selected) {
                    d.roundRect(ix, iy, iw, ih, 4f, dark ? 0x10bdddeb : 0x103c687d);
                }

                // Short delicate centered frost brow hairline at top of cell (no closed border)
                float browW = Math.min(20f, w * 0.28f);
                float bx0 = x + (w - browW) / 2f;
                float by = y + 3.6f;
                int browCol =
                        dark
                                ? (selected ? 0xc29ecade : 0x8a8ab8cc)
                                : (selected ? 0xba48758a : 0x805c8599);
                try (Shader grad =
                                Shader.makeLinearGradient(
                                        bx0,
                                        by,
                                        bx0 + browW,
                                        by,
                                        new int[] {
                                            browCol & 0x00ffffff, browCol, browCol & 0x00ffffff
                                        },
                                        new float[] {0f, 0.5f, 1f});
                        Paint p =
                                new Paint()
                                        .setAntiAlias(true)
                                        .setStrokeCap(PaintStrokeCap.ROUND)
                                        .setStrokeWidth(1.1f)
                                        .setShader(grad)) {
                    c.drawLine(bx0, by, bx0 + browW, by, p);
                }

                // Tiny understated frost diamond in top-left corner
                drawMicroMark(d, tier, x + 9.0f, y + 9.8f, 2.5f, dark);
            }
        } finally {
            d.literalColors(prev);
        }
    }

    /**
     * Draws the selected day-number seal block on a seasonal Winter calendar cell in refined
     * pine-indigo / slate-cerulean tones matching the journal palette.
     */
    static void drawWinterSelectedDayBadge(
            HubDraw d, Tier tier, float x, float y, float w, float h, boolean dark) {
        int topCol;
        int botCol;
        int borderCol;
        if (tier.isSilver()) {
            topCol = dark ? 0xff2b5e7f : 0xff2c5b7a;
            botCol = dark ? 0xff1e4763 : 0xff204763;
            borderCol = dark ? 0xc8c7e7fa : 0xb8c5e1f2;
        } else {
            topCol = dark ? 0xff355e6b : 0xff3b6472;
            botCol = dark ? 0xff284a56 : 0xff2e525f;
            borderCol = dark ? 0x90a9cedb : 0x80bdd6e0;
        }
        boolean prev = d.literalColors(true);
        try {
            d.linearGradientRoundRect(
                    x, y, w, h, 3.2f, 145, new int[] {topCol, botCol}, new float[] {0f, 1f});
            d.strokeRoundRect(
                    x + 0.45f,
                    y + 0.45f,
                    w - 0.9f,
                    h - 0.9f,
                    3.2f,
                    tier.isSilver() ? 0.9f : 0.7f,
                    borderCol);
        } finally {
            d.literalColors(prev);
        }
    }

    /** Returns harmonized calendar cell text color that blends naturally with the journal page. */
    static int calendarInk(Tier tier, boolean dark) {
        if (dark) return tier.isSilver() ? 0xfff0f6f8 : 0xffedf4f0;
        return tier.isSilver() ? 0xff1f394a : 0xff273d47;
    }

    /** Returns harmonized 「今」 marker color on seasonal calendar cells. */
    static int calendarTodayInk(Tier tier, boolean dark) {
        if (dark) return tier.isSilver() ? 0xffa6daf6 : 0xff98c6d9;
        return tier.isSilver() ? 0xff245b82 : 0xff366378;
    }

    /**
     * Draws an understated seasonal paper tint & left keepsake accent bar for a Winter history list
     * row.
     */
    static void drawWinterListRowAccent(
            HubDraw d,
            Tier tier,
            float x,
            float y,
            float w,
            float h,
            boolean selectedOrHover,
            boolean dark) {
        if (!tier.isSeasonal()) return;
        Palette pal = palette(tier, dark);
        boolean prev = d.literalColors(true);
        try {
            int leftCol;
            int rightCol;
            if (tier.isSilver()) {
                leftCol =
                        dark
                                ? (selectedOrHover ? 0x42224c6e : 0x301b3d59)
                                : (selectedOrHover ? 0x364a8bb8 : 0x245697c4);
                rightCol = dark ? 0x0c1b3d59 : 0x085697c4;
            } else {
                leftCol =
                        dark
                                ? (selectedOrHover ? 0x34233d52 : 0x241c3245)
                                : (selectedOrHover ? 0x285a86a3 : 0x1a6894b0);
                rightCol = dark ? 0x081c3245 : 0x066894b0;
            }
            d.linearGradientRoundRect(
                    x, y + 1, w, h - 2, 0, 90, new int[] {leftCol, rightCol}, new float[] {0f, 1f});
            d.roundRect(
                    x,
                    y + 6,
                    2.6f,
                    h - 12,
                    1.3f,
                    tier.isSilver() ? pal.badgeAccent() : pal.outerFrame());
        } finally {
            d.literalColors(prev);
        }
    }

    /**
     * Draws the seasonal background, top sheen, and frost/silver border for a Classic-mode calendar
     * cell, replacing the generic warm-grade gradient.
     */
    static void drawClassicCalendarCell(
            HubDraw d,
            Tier tier,
            float x,
            float y,
            float w,
            float h,
            float selection,
            boolean dark,
            float opacity) {
        if (!tier.isSeasonal()) return;
        Palette pal = palette(tier, dark);
        Canvas c = d.canvas();
        boolean prev = d.literalColors(true);
        try {
            int[] colors;
            if (tier.isSilver()) {
                colors =
                        dark
                                ? new int[] {0xff213e57, 0xff193248, 0xff14283b, 0xff102030}
                                : new int[] {0xfff6fbff, 0xffe8f4fc, 0xffd5eaf8, 0xffc3e0f4};
            } else {
                colors =
                        dark
                                ? new int[] {0xff253747, 0xff1e2e3d, 0xff192735, 0xff15222e}
                                : new int[] {0xfff9fcfe, 0xffeff6fb, 0xffe2eef6, 0xffd6e6f1};
            }
            for (int i = 0; i < colors.length; i++) {
                colors[i] = HubWinterSheet.alpha(colors[i], opacity);
            }
            d.linearGradientRoundRect(
                    x, y, w, h, 11, 140, colors, new float[] {0f, .35f, .72f, 1f});
            if (tier.isSilver()) {
                d.radialGradientRoundRect(
                        x,
                        y,
                        w,
                        h,
                        11,
                        x + w * 0.5f,
                        y + h * 0.14f,
                        w * 0.85f,
                        h * 0.55f,
                        new int[] {
                            HubWinterSheet.alpha(dark ? 0x269ad5fa : 0x5cffffff, opacity),
                            0x00ffffff
                        },
                        new float[] {0f, 1f});
            }
            d.insetBoxShadow(
                    x,
                    y,
                    w,
                    h,
                    11,
                    0,
                    1,
                    0,
                    0,
                    HubWinterSheet.alpha(dark ? 0x22c8e6fa : 0xe8ffffff, opacity));

            if (tier.isSilver()) {
                int[] gradCols = new int[pal.silverGrad().length];
                for (int i = 0; i < gradCols.length; i++) {
                    gradCols[i] = HubWinterSheet.alpha(pal.silverGrad()[i], opacity);
                }
                try (Shader grad = Shader.makeLinearGradient(x, y, x + w, y + h, gradCols);
                        Paint p =
                                new Paint()
                                        .setAntiAlias(true)
                                        .setMode(PaintMode.STROKE)
                                        .setStrokeWidth(selection > 0.2f ? 1.5f : 1.15f)
                                        .setShader(grad)) {
                    c.drawRRect(RRect.makeXYWH(x + 0.6f, y + 0.6f, w - 1.2f, h - 1.2f, 11), p);
                }
            } else {
                int edge =
                        HubWinterSheet.mix(
                                pal.outerFrame(), dark ? 0xffa8d4ee : 0xff497ea3, selection);
                d.strokeRoundRect(
                        x + 0.5f,
                        y + 0.5f,
                        w - 1f,
                        h - 1f,
                        11,
                        selection > 0.2f ? 1.3f : 1f,
                        HubWinterSheet.alpha(edge, opacity));
            }
            if (selection > 0) {
                d.boxShadow(
                        x,
                        y,
                        w,
                        h,
                        11,
                        0,
                        0,
                        0,
                        2,
                        HubWinterSheet.alpha(dark ? 0x368ccbf0 : 0x2e4c8ab8, selection * opacity));
                d.boxShadow(
                        x,
                        y,
                        w,
                        h,
                        11,
                        0,
                        4,
                        9,
                        0,
                        HubWinterSheet.alpha(dark ? 0x42091929 : 0x1e2c5d82, selection * opacity));
            }
        } finally {
            d.literalColors(prev);
        }
    }

    /** Draws the artisan double frame & corner frostwork ornaments. */
    private static void drawArtisanBorders(
            Canvas c,
            Tier tier,
            Palette pal,
            float x,
            float y,
            float w,
            float h,
            float frameRadius,
            float opacity) {
        boolean silver = tier.isSilver();
        float inset = silver ? 3.8f : 3.1f;

        // Outer frame
        if (silver) {
            int[] gradCols = new int[pal.silverGrad().length];
            for (int i = 0; i < gradCols.length; i++) {
                gradCols[i] = HubWinterSheet.alpha(pal.silverGrad()[i], opacity);
            }
            try (Shader grad = Shader.makeLinearGradient(x, y, x + w, y + h, gradCols);
                    Paint p =
                            new Paint()
                                    .setAntiAlias(true)
                                    .setMode(PaintMode.STROKE)
                                    .setStrokeWidth(1.25f)
                                    .setShader(grad)) {
                c.drawRRect(RRect.makeXYWH(x, y, w, h, frameRadius), p);
            }
        } else {
            try (Paint p =
                    new Paint()
                            .setAntiAlias(true)
                            .setMode(PaintMode.STROKE)
                            .setStrokeWidth(1.0f)
                            .setColor(HubWinterSheet.alpha(pal.outerFrame(), opacity))) {
                c.drawRRect(RRect.makeXYWH(x, y, w, h, Math.max(2f, frameRadius)), p);
            }
        }

        // Inner hairline frame
        try (Paint p =
                new Paint()
                        .setAntiAlias(true)
                        .setMode(PaintMode.STROKE)
                        .setStrokeWidth(silver ? 0.72f : 0.65f)
                        .setColor(HubWinterSheet.alpha(pal.innerFrame(), opacity))) {
            c.drawRRect(
                    RRect.makeXYWH(
                            x + inset,
                            y + inset,
                            w - inset * 2f,
                            h - inset * 2f,
                            Math.max(1.5f, frameRadius - 1.5f)),
                    p);
        }

        // Four corner ornaments
        float cornerSize = Math.min(silver ? 16.5f : 11.5f, Math.min(w, h) * 0.082f);
        int ornCol = HubWinterSheet.alpha(pal.ornament(), opacity);
        float cornerShift = Math.max(0f, (frameRadius - 2.5f) * 0.42f);
        drawCornerOrnament(c, x + cornerShift, y + cornerShift, 1, 1, cornerSize, silver, ornCol);
        drawCornerOrnament(
                c, x + w - cornerShift, y + cornerShift, -1, 1, cornerSize, silver, ornCol);
        drawCornerOrnament(
                c, x + cornerShift, y + h - cornerShift, 1, -1, cornerSize, silver, ornCol);
        drawCornerOrnament(
                c, x + w - cornerShift, y + h - cornerShift, -1, -1, cornerSize, silver, ornCol);

        // Top midpoint silver-crystal node for Silver Frost (bottom stays airy for colophon seal)
        if (silver) {
            float midX = x + w / 2f;
            drawTinyDiamond(c, midX, y + inset * 0.5f, 2.2f, ornCol);
        }
    }

    /**
     * Draws one corner ornament: understated snow-angle fret for Plain Frost; intricate Chinese
     * interlocking fret + miniature frost-crystal branch for Silver Frost.
     */
    private static void drawCornerOrnament(
            Canvas c,
            float ox,
            float oy,
            float sx,
            float sy,
            float size,
            boolean silver,
            int color) {
        c.save();
        c.translate(ox, oy);
        c.scale(sx, sy);
        try (Paint stroke =
                new Paint()
                        .setAntiAlias(true)
                        .setMode(PaintMode.STROKE)
                        .setStrokeCap(PaintStrokeCap.ROUND)
                        .setStrokeJoin(PaintStrokeJoin.MITER)
                        .setStrokeWidth(silver ? 1.05f : 0.9f)
                        .setColor(color)) {
            if (silver) {
                // Traditional stepped Chinese fretwork (回纹折角)
                float s1 = size;
                float s2 = size * 0.56f;
                float s3 = size * 0.28f;
                try (PathBuilder pb = new PathBuilder()) {
                    pb.moveTo(0f, s1)
                            .lineTo(s3, s1)
                            .lineTo(s3, s2)
                            .lineTo(s2, s2)
                            .lineTo(s2, s3)
                            .lineTo(s1, s3)
                            .lineTo(s1, 0f);
                    try (Path p = pb.build()) {
                        c.drawPath(p, stroke);
                    }
                }
                // Delicate diagonal ice-crystal sprig emerging inward from the corner fret
                float b0 = size * 0.58f;
                float b1 = size * 1.18f;
                stroke.setStrokeWidth(0.85f);
                c.drawLine(b0, b0, b1, b1, stroke);
                float mid = (b0 + b1) * 0.54f;
                float barb = size * 0.24f;
                c.drawLine(mid, mid, mid + barb, mid - barb * 0.15f, stroke);
                c.drawLine(mid, mid, mid - barb * 0.15f, mid + barb, stroke);
                drawTinyDiamond(c, b1 + 1.4f, b1 + 1.4f, 1.5f, color);
            } else {
                // Clean, restrained winter corner angle + tiny frost dot
                float s1 = size;
                float s2 = size * 0.42f;
                try (PathBuilder pb = new PathBuilder()) {
                    pb.moveTo(s2, s1).lineTo(s2, s2).lineTo(s1, s2);
                    try (Path p = pb.build()) {
                        c.drawPath(p, stroke);
                    }
                }
                drawTinyDiamond(c, s2 + 3.2f, s2 + 3.2f, 1.35f, color);
            }
        }
        c.restore();
    }

    /**
     * Ultra-subtle 6-axis snow-crystal watermark placed off-center in the lower-right breathing
     * space so vertical poetry lines remain 100% crisp and unobstructed.
     */
    private static void drawFrostWatermark(
            Canvas c, float x, float y, float w, float h, int color) {
        c.save();
        c.clipRect(Rect.makeXYWH(x + 4f, y + 4f, w - 8f, h - 8f));
        float cx = x + w * 0.78f;
        float cy = y + h * 0.74f;
        float r = Math.min(w, h) * 0.30f;

        c.save();
        c.translate(cx, cy);
        c.rotate(15f);
        try (Paint stroke =
                new Paint()
                        .setAntiAlias(true)
                        .setMode(PaintMode.STROKE)
                        .setStrokeCap(PaintStrokeCap.ROUND)
                        .setStrokeWidth(1.1f)
                        .setColor(color)) {
            for (int deg : new int[] {0, 60, 120}) {
                c.save();
                c.rotate(deg);
                c.drawLine(0, -r, 0, r, stroke);
                // Outer chevron barbs
                float b1 = r * 0.66f;
                float w1 = r * 0.21f;
                c.drawLine(-w1, -b1, 0, -b1 - w1 * 0.85f, stroke);
                c.drawLine(w1, -b1, 0, -b1 - w1 * 0.85f, stroke);
                c.drawLine(-w1, b1, 0, b1 + w1 * 0.85f, stroke);
                c.drawLine(w1, b1, 0, b1 + w1 * 0.85f, stroke);
                // Inner chevron barbs
                float b2 = r * 0.38f;
                float w2 = r * 0.14f;
                c.drawLine(-w2, -b2, 0, -b2 - w2 * 0.85f, stroke);
                c.drawLine(w2, -b2, 0, -b2 - w2 * 0.85f, stroke);
                c.drawLine(-w2, b2, 0, b2 + w2 * 0.85f, stroke);
                c.drawLine(w2, b2, 0, b2 + w2 * 0.85f, stroke);
                c.restore();
            }
            stroke.setStrokeWidth(0.9f);
            c.drawCircle(0, 0, r * 0.24f, stroke);
        }
        c.restore();

        // Smaller companion frost crystal near upper-left corner margin (extremely faint)
        float cx2 = x + w * 0.18f;
        float cy2 = y + h * 0.18f;
        float r2 = Math.min(w, h) * 0.11f;
        c.save();
        c.translate(cx2, cy2);
        c.rotate(-12f);
        try (Paint stroke =
                new Paint()
                        .setAntiAlias(true)
                        .setMode(PaintMode.STROKE)
                        .setStrokeCap(PaintStrokeCap.ROUND)
                        .setStrokeWidth(0.9f)
                        .setColor(HubWinterSheet.alpha(color, 0.72f))) {
            for (int deg : new int[] {0, 60, 120}) {
                c.save();
                c.rotate(deg);
                c.drawLine(0, -r2, 0, r2, stroke);
                float b1 = r2 * 0.56f;
                float w1 = r2 * 0.24f;
                c.drawLine(-w1, -b1, 0, -b1 - w1 * 0.85f, stroke);
                c.drawLine(w1, -b1, 0, -b1 - w1 * 0.85f, stroke);
                c.drawLine(-w1, b1, 0, b1 + w1 * 0.85f, stroke);
                c.drawLine(w1, b1, 0, b1 + w1 * 0.85f, stroke);
                c.restore();
            }
        }
        c.restore();
        c.restore();
    }

    /** Sculpted miniature circular frost-wax / silver emblem seal. */
    private static void drawMiniFrostSeal(Canvas c, float cx, float cy, float radius, Palette pal) {
        try (Shader grad =
                        Shader.makeRadialGradient(
                                cx - radius * 0.28f,
                                cy - radius * 0.28f,
                                radius * 1.45f,
                                new int[] {pal.sealBgTop(), pal.sealBgBot()},
                                new float[] {0f, 1f});
                Paint fill = new Paint().setAntiAlias(true).setShader(grad);
                Paint rim =
                        new Paint()
                                .setAntiAlias(true)
                                .setMode(PaintMode.STROKE)
                                .setStrokeWidth(Math.max(0.75f, radius * 0.14f))
                                .setColor(pal.sealRim());
                Paint glyph =
                        new Paint()
                                .setAntiAlias(true)
                                .setMode(PaintMode.STROKE)
                                .setStrokeCap(PaintStrokeCap.ROUND)
                                .setStrokeWidth(Math.max(0.75f, radius * 0.16f))
                                .setColor(pal.sealGlyph())) {
            c.drawCircle(cx, cy, radius, fill);
            c.drawCircle(cx, cy, radius - 0.5f, rim);
            // Tiny crisp 6-ray snow star embossed inside the wax seal
            float sr = radius * 0.52f;
            for (int i = 0; i < 3; i++) {
                double a = Math.toRadians(i * 60.0 + 30.0);
                float dx = (float) Math.cos(a) * sr;
                float dy = (float) Math.sin(a) * sr;
                c.drawLine(cx - dx, cy - dy, cx + dx, cy + dy, glyph);
            }
        }
    }

    private static void drawTinyDiamond(Canvas c, float cx, float cy, float r, int color) {
        try (PathBuilder pb = new PathBuilder();
                Paint p = new Paint().setAntiAlias(true).setColor(color)) {
            pb.moveTo(cx, cy - r)
                    .lineTo(cx + r, cy)
                    .lineTo(cx, cy + r)
                    .lineTo(cx - r, cy)
                    .closePath();
            try (Path path = pb.build()) {
                c.drawPath(path, p);
            }
        }
    }
}
