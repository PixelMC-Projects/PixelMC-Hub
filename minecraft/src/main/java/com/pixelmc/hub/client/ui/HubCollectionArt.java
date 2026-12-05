/* SPDX-License-Identifier: Apache-2.0 */
package com.pixelmc.hub.client.ui;

import com.pixelmc.hub.client.render.HubDraw;

import io.github.humbleui.skija.*;
import io.github.humbleui.types.Rect;

import java.util.List;

/**
 * The engraved artwork used by the winter album, ceremonial folios, collected slips and profiles.
 */
final class HubCollectionArt {
    private static final String ROOT = "images/winter/";
    private static final List<String> STYLES =
            List.of("dew", "star", "wood", "moon", "harvest", "mountain", "dawn", "cloud");
    private static final float[] DX = {-3.26f, -1.09f, 1.63f, 3.26f, -.82f, 1.09f, 1.90f, 2.45f};
    private static final float[] DY = {-1.09f, -.27f, -1.36f, -1.90f, .54f, 0, 1.36f, 0};
    private static final SamplingMode SAMPLING =
            new FilterMipmap(FilterMode.LINEAR, MipmapMode.LINEAR);

    private HubCollectionArt() {}

    static String styleForBadge(String badge) {
        if (badge == null) return "dew";
        return switch (badge) {
            case "leaf" -> "dew";
            case "house" -> "wood";
            case "wheat" -> "harvest";
            case "sun" -> "dawn";
            default -> badge;
        };
    }

    /** Draws any title badge icon cleanly, including vector Flame for lantern. */
    static void drawBadgeIcon(HubDraw d, String badge, float x, float y, float size, int color) {
        String key = badge == null ? "leaf" : badge;
        if ("lantern".equals(key)) {
            drawFlame(d, x, y, size, color);
            return;
        }
        String mapped =
                switch (key) {
                    case "snow" -> "snowflake";
                    case "crest" -> "sparkles";
                    case "personal" -> "user-round";
                    default -> key;
                };
        d.icon(mapped, x, y, size, color);
    }

    /** Crisp Lucide-style Flame vector path in a 24x24 box. */
    static void drawFlame(HubDraw d, float x, float y, float size, int color) {
        if (size <= 0) return;
        float s = size / 24f;
        try (PathBuilder pb = new PathBuilder();
                Paint paint =
                        new Paint()
                                .setAntiAlias(true)
                                .setColor(color)
                                .setMode(PaintMode.STROKE)
                                .setStrokeWidth(Math.max(1.2f, 1.85f * s))
                                .setStrokeCap(PaintStrokeCap.ROUND)
                                .setStrokeJoin(PaintStrokeJoin.ROUND)) {
            pb.moveTo(x + 8.5f * s, y + 14.5f * s);
            pb.cubicTo(
                    x + 8.5f * s,
                    y + 12.6f * s,
                    x + 10.5f * s,
                    y + 11.4f * s,
                    x + 11.5f * s,
                    y + 9.2f * s);
            pb.cubicTo(
                    x + 12.8f * s,
                    y + 11.1f * s,
                    x + 14.5f * s,
                    y + 12.6f * s,
                    x + 14.5f * s,
                    y + 14.6f * s);
            pb.cubicTo(
                    x + 14.5f * s,
                    y + 16.5f * s,
                    x + 13.1f * s,
                    y + 17.8f * s,
                    x + 11.5f * s,
                    y + 17.8f * s);
            pb.cubicTo(
                    x + 9.8f * s,
                    y + 17.8f * s,
                    x + 8.5f * s,
                    y + 16.4f * s,
                    x + 8.5f * s,
                    y + 14.5f * s);
            pb.moveTo(x + 12f * s, y + 2.8f * s);
            pb.cubicTo(
                    x + 15.6f * s,
                    y + 6.4f * s,
                    x + 18.8f * s,
                    y + 9.8f * s,
                    x + 18.8f * s,
                    y + 14.2f * s);
            pb.cubicTo(
                    x + 18.8f * s,
                    y + 18.3f * s,
                    x + 15.8f * s,
                    y + 21.2f * s,
                    x + 12f * s,
                    y + 21.2f * s);
            pb.cubicTo(
                    x + 8.2f * s,
                    y + 21.2f * s,
                    x + 5.2f * s,
                    y + 18.3f * s,
                    x + 5.2f * s,
                    y + 14.2f * s);
            pb.cubicTo(
                    x + 5.2f * s,
                    y + 11.2f * s,
                    x + 6.8f * s,
                    y + 8.8f * s,
                    x + 8.5f * s,
                    y + 7.0f * s);
            pb.cubicTo(
                    x + 8.6f * s,
                    y + 8.5f * s,
                    x + 9.2f * s,
                    y + 9.4f * s,
                    x + 10.1f * s,
                    y + 9.6f * s);
            pb.cubicTo(
                    x + 10.1f * s,
                    y + 6.9f * s,
                    x + 10.8f * s,
                    y + 4.5f * s,
                    x + 12f * s,
                    y + 2.8f * s);
            try (Path path = pb.build()) {
                d.canvas().drawPath(path, paint);
            }
        }
    }

    /**
     * Renders a circular bespoke ceremonial collector medallion matching .case-pin.is-edition-pin.
     */
    static void editionPin(
            HubDraw d,
            String edition,
            String badge,
            float x,
            float y,
            float size,
            boolean locked,
            float opacity) {
        int c0;
        int c1;
        int c2;
        int border;
        int innerRing;
        int glyph;
        int glow;
        switch (edition == null ? "" : edition) {
            case "vermilion" -> {
                c0 = 0xffd64331;
                c1 = 0xff98211b;
                c2 = 0xff6e1513;
                border = 0xfff2d084;
                innerRing = 0x59fff3c8;
                glyph = 0xfffff4d8;
                glow = 0x52c63727;
            }
            case "frost" -> {
                c0 = 0xff7eb5d6;
                c1 = 0xff417294;
                c2 = 0xff284b66;
                border = 0xffd6f1ff;
                innerRing = 0x73ffffff;
                glyph = 0xfff4fbff;
                glow = 0x4d4682a6;
            }
            default -> {
                c0 = 0xff3a4876;
                c1 = 0xff20294a;
                c2 = 0xff131830;
                border = 0xffe8c474;
                innerRing = 0x66fff0c4;
                glyph = 0xfffae2a4;
                glow = 0x5912172c;
            }
        }
        if (locked) {
            c0 = HubWinterSheet.mix(c0, 0xff5a6065, .52f);
            c1 = HubWinterSheet.mix(c1, 0xff3c4246, .52f);
            c2 = HubWinterSheet.mix(c2, 0xff282c30, .52f);
            border = HubWinterSheet.mix(border, 0xff9aa0a6, .45f);
        }
        float r = size / 2f;
        float cx = x + r;
        float cy = y + r;
        d.ovalShadow(
                x,
                y,
                size,
                size,
                0,
                Math.max(1.5f, size * .06f),
                Math.max(4f, size * .18f),
                HubWinterSheet.alpha(glow, opacity));
        d.radialGradientRoundRect(
                x,
                y,
                size,
                size,
                r,
                x + size * .32f,
                y + size * .26f,
                size * .85f,
                size * .85f,
                new int[] {
                    HubWinterSheet.alpha(c0, opacity),
                    HubWinterSheet.alpha(c1, opacity),
                    HubWinterSheet.alpha(c2, opacity)
                },
                new float[] {0f, .62f, 1f});
        float stroke = Math.max(1.2f, size >= 40 ? 2f : 1.4f);
        d.strokeOval(
                x + stroke * .5f,
                y + stroke * .5f,
                size - stroke,
                size - stroke,
                stroke,
                HubWinterSheet.alpha(border, opacity));
        float inset = Math.max(2.5f, size * .085f);
        d.strokeOval(
                x + inset,
                y + inset,
                size - inset * 2f,
                size - inset * 2f,
                1f,
                HubWinterSheet.alpha(innerRing, opacity));
        float iconSize = size * .46f;
        drawBadgeIcon(
                d,
                badge,
                cx - iconSize / 2f,
                cy - iconSize / 2f,
                iconSize,
                HubWinterSheet.alpha(glyph, opacity));
    }

    /** Direct vector port of EditionOrnament SVG (viewBox 220x146) for ceremonial folios. */
    static void editionOrnament(
            HubDraw d,
            String edition,
            float x,
            float y,
            float w,
            float h,
            int color,
            float opacity) {
        if (edition == null || opacity <= 0.01f) return;
        float sx = w / 220f;
        float sy = h / 146f;
        Canvas c = d.canvas();
        c.save();
        c.translate(x, y);
        c.scale(sx, sy);
        int base = HubWinterSheet.alpha(color, opacity);
        int soft = HubWinterSheet.alpha(color, opacity * .55f);
        int dim = HubWinterSheet.alpha(color, opacity * .42f);
        int faint = HubWinterSheet.alpha(color, opacity * .30f);
        try (Paint stroke =
                        new Paint()
                                .setAntiAlias(true)
                                .setMode(PaintMode.STROKE)
                                .setStrokeCap(PaintStrokeCap.ROUND)
                                .setStrokeJoin(PaintStrokeJoin.ROUND);
                Paint fill = new Paint().setAntiAlias(true).setMode(PaintMode.FILL);
                PathEffect dash3 = PathEffect.makeDash(new float[] {3f, 3f}, 0);
                PathEffect dash4 = PathEffect.makeDash(new float[] {4f, 4f}, 0);
                PathEffect dash25 = PathEffect.makeDash(new float[] {2.5f, 3.5f}, 0)) {
            switch (edition) {
                case "vermilion" -> {
                    // Palace lantern silhouette
                    stroke.setColor(base).setStrokeWidth(1.5f);
                    c.drawOval(Rect.makeXYWH(122, 16, 76, 84), stroke);
                    stroke.setColor(soft).setStrokeWidth(1.1f).setPathEffect(dash3);
                    c.drawOval(Rect.makeXYWH(138, 16, 44, 84), stroke);
                    stroke.setPathEffect(null);
                    stroke.setColor(base).setStrokeWidth(1.4f);
                    c.drawLine(160, 4, 160, 16, stroke);
                    c.drawLine(160, 100, 160, 134, stroke);
                    stroke.setColor(soft).setStrokeWidth(1.1f);
                    c.drawLine(153, 102, 150, 128, stroke);
                    c.drawLine(167, 102, 170, 128, stroke);
                    stroke.setColor(base).setStrokeWidth(1.4f);
                    c.drawRRect(io.github.humbleui.types.RRect.makeXYWH(142, 12, 36, 7, 3), stroke);
                    c.drawRRect(io.github.humbleui.types.RRect.makeXYWH(144, 97, 32, 6, 3), stroke);
                    // Auspicious clouds
                    try (PathBuilder b1 = new PathBuilder();
                            PathBuilder b2 = new PathBuilder()) {
                        b1.moveTo(6, 122);
                        b1.cubicTo(28, 112, 44, 114, 60, 124);
                        b1.cubicTo(76, 134, 94, 134, 118, 122);
                        b1.cubicTo(132, 115, 146, 116, 164, 124);
                        b1.cubicTo(182, 132, 198, 130, 214, 118);
                        stroke.setColor(soft).setStrokeWidth(1.5f);
                        try (Path p1 = b1.build()) {
                            c.drawPath(p1, stroke);
                        }
                        b2.moveTo(16, 136);
                        b2.cubicTo(42, 126, 62, 129, 82, 137);
                        b2.cubicTo(102, 145, 124, 142, 148, 132);
                        b2.cubicTo(166, 125, 184, 126, 206, 136);
                        stroke.setColor(dim).setStrokeWidth(1.1f);
                        try (Path p2 = b2.build()) {
                            c.drawPath(p2, stroke);
                        }
                    }
                    stroke.setColor(dim).setStrokeWidth(1.1f);
                    c.drawCircle(160, 58, 52, stroke);
                    stroke.setColor(faint).setStrokeWidth(.9f).setPathEffect(dash4);
                    c.drawCircle(160, 58, 62, stroke);
                }
                case "frost" -> {
                    // 6-axis snow crystal centered at (146, 74)
                    c.save();
                    c.translate(146, 74);
                    stroke.setColor(base).setStrokeWidth(1.4f);
                    for (int deg : new int[] {0, 60, 120}) {
                        c.save();
                        c.rotate(deg);
                        c.drawLine(0, -56, 0, 56, stroke);
                        try (PathBuilder tb = new PathBuilder();
                                PathBuilder bb = new PathBuilder()) {
                            tb.moveTo(-11, -36).lineTo(0, -47).lineTo(11, -36);
                            bb.moveTo(-11, 36).lineTo(0, 47).lineTo(11, 36);
                            try (Path top = tb.build();
                                    Path bot = bb.build()) {
                                c.drawPath(top, stroke);
                                c.drawPath(bot, stroke);
                            }
                        }
                        stroke.setColor(soft).setStrokeWidth(1.1f);
                        try (PathBuilder tb2 = new PathBuilder();
                                PathBuilder bb2 = new PathBuilder()) {
                            tb2.moveTo(-8, -20).lineTo(0, -28).lineTo(8, -20);
                            bb2.moveTo(-8, 20).lineTo(0, 28).lineTo(8, 20);
                            try (Path top2 = tb2.build();
                                    Path bot2 = bb2.build()) {
                                c.drawPath(top2, stroke);
                                c.drawPath(bot2, stroke);
                            }
                        }
                        stroke.setColor(base).setStrokeWidth(1.4f);
                        c.restore();
                    }
                    stroke.setColor(soft).setStrokeWidth(1.1f);
                    c.drawCircle(0, 0, 14, stroke);
                    stroke.setColor(dim).setStrokeWidth(1f).setPathEffect(dash4);
                    c.drawCircle(0, 0, 34, stroke);
                    stroke.setPathEffect(null);
                    c.restore();
                    // Drift crystal lines & dots on left
                    stroke.setColor(dim).setStrokeWidth(1.1f);
                    try (PathBuilder wb = new PathBuilder()) {
                        wb.moveTo(14, 118).cubicTo(48, 108, 74, 114, 102, 126);
                        try (Path wave = wb.build()) {
                            c.drawPath(wave, stroke);
                        }
                    }
                    fill.setColor(soft);
                    c.drawCircle(54, 42, 2.2f, fill);
                    fill.setColor(dim);
                    c.drawCircle(76, 62, 1.8f, fill);
                    c.drawCircle(42, 82, 1.6f, fill);
                }
                default -> {
                    // Starlight astrolabe + constellation
                    stroke.setColor(base).setStrokeWidth(1.3f);
                    c.drawCircle(154, 72, 54, stroke);
                    stroke.setColor(soft).setStrokeWidth(1f).setPathEffect(dash25);
                    c.drawCircle(154, 72, 40, stroke);
                    stroke.setPathEffect(null);
                    c.save();
                    c.translate(154, 72);
                    c.rotate(-18);
                    c.translate(-154, -72);
                    stroke.setColor(dim).setStrokeWidth(1f);
                    c.drawOval(Rect.makeXYWH(92, 50, 124, 44), stroke);
                    c.restore();
                    // 8-point starburst
                    try (PathBuilder sb = new PathBuilder()) {
                        sb.moveTo(154, 34)
                                .lineTo(159, 67)
                                .lineTo(192, 72)
                                .lineTo(159, 77)
                                .lineTo(154, 110)
                                .lineTo(149, 77)
                                .lineTo(116, 72)
                                .lineTo(149, 67)
                                .closePath();
                        try (Path star = sb.build()) {
                            fill.setColor(HubWinterSheet.alpha(color, opacity * .25f));
                            c.drawPath(star, fill);
                            stroke.setColor(base).setStrokeWidth(1.2f);
                            c.drawPath(star, stroke);
                        }
                    }
                    // Constellation polylines
                    stroke.setColor(soft).setStrokeWidth(1.1f);
                    try (PathBuilder cb = new PathBuilder()) {
                        cb.moveTo(18, 108).lineTo(54, 86).lineTo(86, 102).lineTo(116, 74);
                        try (Path cons = cb.build()) {
                            c.drawPath(cons, stroke);
                        }
                    }
                    fill.setColor(base);
                    c.drawCircle(18, 108, 2.6f, fill);
                    c.drawCircle(54, 86, 3.2f, fill);
                    c.drawCircle(86, 102, 2.4f, fill);
                    fill.setColor(soft);
                    c.drawCircle(44, 40, 2.2f, fill);
                    c.drawCircle(82, 30, 1.8f, fill);
                }
            }
        }
        c.restore();
    }

    /** Sculpted embossed wax seal for ceremonial collector folios (matches .album-wax-seal). */
    static void waxSeal(
            HubDraw d,
            String sealText,
            int sealBg,
            int sealInk,
            float cx,
            float cy,
            float size,
            float impress,
            boolean reduced) {
        String text = sealText == null || sealText.isBlank() ? "典藏铭印" : sealText;
        float t = reduced ? 1f : Math.max(0f, Math.min(1f, impress));
        float scale = 1f + .22f * (1f - t);
        float angle = -8f - 6f * (1f - t);
        float alpha = .45f + .55f * t;
        float r = size / 2f;
        Canvas c = d.canvas();
        c.save();
        c.translate(cx, cy);
        c.rotate(angle);
        c.scale(scale, scale);
        int highlight = HubWinterSheet.mix(sealBg, 0xffffffff, .28f);
        int deep = HubWinterSheet.mix(sealBg, 0xff000000, .34f);
        d.ovalShadow(-r, -r, size, size, 0, 5, 14, HubWinterSheet.alpha(0x59000000, alpha));
        d.radialGradientRoundRect(
                -r,
                -r,
                size,
                size,
                r,
                -r + size * .32f,
                -r + size * .28f,
                size * .85f,
                size * .85f,
                new int[] {
                    HubWinterSheet.alpha(highlight, alpha),
                    HubWinterSheet.alpha(sealBg, alpha),
                    HubWinterSheet.alpha(deep, alpha)
                },
                new float[] {0f, .66f, 1f});
        d.strokeOval(
                -r + 1f,
                -r + 1f,
                size - 2f,
                size - 2f,
                1f,
                HubWinterSheet.alpha(0x52ffffff, alpha));
        float ring = size * (41f / 54f);
        d.strokeOval(
                -ring / 2f,
                -ring / 2f,
                ring,
                ring,
                1.4f,
                HubWinterSheet.alpha(sealInk, alpha * .72f));
        String top = text.length() >= 2 ? text.substring(0, 2) : text;
        String bot =
                text.length() >= 4
                        ? text.substring(2, 4)
                        : text.length() > 2 ? text.substring(2) : "";
        int inkCol = HubWinterSheet.alpha(sealInk, alpha);
        if (bot.isEmpty()) {
            float tw = d.textWidthSerif(top, 10.5f, 700);
            d.textSerif(top, -tw / 2f, 4f, 10.5f, inkCol, 700);
        } else {
            float tw1 = d.textWidthTracked(top, 10f, 700, 1.2f, true);
            float tw2 = d.textWidthTracked(bot, 10f, 700, 1.2f, true);
            d.textTracked(top, -tw1 / 2f, -2.5f, 10f, inkCol, 700, 1.2f, true);
            d.textTracked(bot, -tw2 / 2f, 10f, 10f, inkCol, 700, 1.2f, true);
        }
        c.restore();
    }

    static void pin(
            HubDraw d,
            String style,
            String fallbackIcon,
            float x,
            float y,
            float size,
            boolean locked,
            float opacity) {
        int cell = STYLES.indexOf(style);
        if (cell < 0) {
            int gold = d.dark() ? 0xffe5c788 : 0xffedcf87;
            int glyph = d.dark() ? 0xff233a33 : 0xff334f43;
            if (locked) gold = HubWinterSheet.mix(gold, d.dark() ? 0xff4c5650 : 0xff9aa59d, .55f);
            d.circle(x + size / 2, y + size / 2, size / 2, HubWinterSheet.alpha(gold, opacity));
            drawBadgeIcon(
                    d,
                    fallbackIcon == null || fallbackIcon.isBlank() ? "tag" : fallbackIcon,
                    x + size * .29f,
                    y + size * .29f,
                    size * .42f,
                    HubWinterSheet.alpha(glyph, opacity));
            return;
        }
        x += size * DX[cell] / 100;
        y += size * DY[cell] / 100;
        try (ColorFilter color = locked ? shade(1, .45f) : null) {
            atlas(d, "title-pins", cell, x, y, size, size, opacity, color);
        }
    }

    static void etching(HubDraw d, String style, float x, float y, float w, float h, int tint) {
        int cell = STYLES.indexOf(style);
        try (ColorFilter color = ColorFilter.makeBlend(tint, BlendMode.SRC_IN)) {
            atlas(d, "title-etchings", cell < 0 ? 5 : cell, x, y, w, h, .69f, color);
        }
    }

    private static void atlas(
            HubDraw d,
            String name,
            int cell,
            float x,
            float y,
            float w,
            float h,
            float opacity,
            ColorFilter color) {
        var image = d.imageResource(ROOT + name + ".png");
        float sw = image.getWidth() / 4f, sh = image.getHeight() / 2f;
        try (ImageFilter shadow =
                        name.equals("title-pins")
                                ? ImageFilter.makeDropShadow(0, 2, .5f, .5f, 0x8510271c)
                                : null;
                Paint paint =
                        new Paint()
                                .setAntiAlias(true)
                                .setAlphaf(opacity)
                                .setColorFilter(color)
                                .setImageFilter(shadow)) {
            d.canvas()
                    .drawImageRect(
                            image,
                            Rect.makeXYWH(cell % 4 * sw, cell / 4 * sh, sw, sh),
                            Rect.makeXYWH(x, y, w, h),
                            SAMPLING,
                            paint,
                            true);
        }
    }

    private static ColorFilter shade(float brightness, float saturation) {
        float r = .2126f * (1 - saturation) * brightness,
                g = .7152f * (1 - saturation) * brightness,
                b = .0722f * (1 - saturation) * brightness;
        float s = saturation * brightness;
        return ColorFilter.makeMatrix(
                new ColorMatrix(
                        r + s, g, b, 0, 0, r, g + s, b, 0, 0, r, g, b + s, 0, 0, 0, 0, 0, 1, 0));
    }

    static void filtered(
            HubDraw d,
            String name,
            float x,
            float y,
            float w,
            float h,
            float brightness,
            float saturation) {
        var img = d.imageResource(ROOT + name + ".png");
        boolean slip = name.equals("journal-slip");
        try (ColorFilter color =
                        brightness == 1 && saturation == 1 ? null : shade(brightness, saturation);
                ImageFilter shadow =
                        slip
                                ? ImageFilter.makeDropShadow(
                                        1, 3, 1, 1, d.dark() ? 0x80101719 : 0x60192325)
                                : null;
                Paint paint = new Paint().setColorFilter(color).setImageFilter(shadow)) {
            d.canvas()
                    .drawImageRect(
                            img,
                            Rect.makeWH(img.getWidth(), img.getHeight()),
                            Rect.makeXYWH(x, y, w, h),
                            SAMPLING,
                            paint,
                            false);
        }
    }

    static void brooch(HubDraw d, float x, float y, float w, float h) {
        var img = d.imageResource(ROOT + "title-brooch.png");
        float scale = Math.min(w / img.getWidth(), h / img.getHeight());
        float dw = img.getWidth() * scale, dh = img.getHeight() * scale;
        int tint = HubWinterSheet.mix(d.winterPaper().pine(), d.winterPaper().mail(), .63f);
        try (var filter = ColorFilter.makeBlend(tint, BlendMode.SRC_IN);
                var paint = new Paint().setColorFilter(filter).setAlphaf(.72f)) {
            d.canvas()
                    .drawImageRect(
                            img,
                            Rect.makeWH(img.getWidth(), img.getHeight()),
                            Rect.makeXYWH(x + (w - dw) / 2, y + (h - dh) / 2, dw, dh),
                            SAMPLING,
                            paint,
                            false);
        }
    }

    static void desk(HubDraw d, float x, float y, float w, float h) {
        d.save();
        d.clipRoundRect(x, y, w, h, 0);
        d.image(
                ROOT + "journal-spread.png",
                x - w * .05f * .579f,
                y - h * .035f,
                w * 1.05f,
                h * 1.07f,
                1);
        if (d.dark()) {
            try (Paint paint = new Paint().setColor(0xff596563).setBlendMode(BlendMode.MULTIPLY)) {
                d.canvas().drawRect(Rect.makeXYWH(x, y, w, h), paint);
            }
        }
        d.restore();
    }

    static void cover(HubDraw d, boolean album, float x, float y, float w, float h) {
        String image =
                ROOT
                        + (album
                                ? "title-case-" + (d.dark() ? "night" : "day")
                                : "fortune-counter" + (d.dark() ? "-night" : ""))
                        + ".png";
        int base =
                album ? (d.dark() ? 0xff24392e : 0xffebe6c9) : (d.dark() ? 0xff303d35 : 0xffe5dfc7);
        d.rect(x, y, w, h, base);
        if (!album) HubWinterSheet.grain(d, x, y, w, h, 0, 1);
        var art = d.imageResource(image);
        float ratio = art.getWidth() / (float) art.getHeight();
        float dw = album ? Math.min(3 * h, w) : Math.max(w, h * ratio), dh = dw / ratio;
        float dx = album ? x + w - dw : x + (w - dw) / 2, dy = y + (h - dh) * (album ? .5f : .66f);
        d.save();
        d.clipRoundRect(x, y, w, h, 0);
        d.image(image, dx, dy, dw, dh, 1);
        if (album) {
            d.linearGradientRoundRect(
                    dx, y, dw, h, 0, 90, new int[] {base, base & 0xffffff}, new float[] {0, .27f});
            d.linearGradientRoundRect(
                    x,
                    y,
                    w,
                    h,
                    0,
                    90,
                    new int[] {base, HubWinterSheet.alpha(base, .84f), base & 0xffffff},
                    new float[] {0, .27f, .62f});
        } else {
            d.linearGradientRoundRect(
                    x,
                    y,
                    w,
                    h,
                    0,
                    90,
                    new int[] {base, base, base & 0xffffff},
                    new float[] {0, .10f, .49f});
        }
        d.restore();
    }
}
