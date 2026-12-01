package com.pixelmc.hub.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.DisconnectedScreen;
import net.minecraft.network.chat.Component;
import net.minecraftforge.client.event.ScreenEvent;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Adds one-click copy buttons for verification code and QQ group on PixelMC whitelist disconnect
 * screens without touching unrelated disconnect screens or using Mixins.
 */
public final class WhitelistDisconnectHelper {
    private static final Pattern COLOR_CODE =
            Pattern.compile("[§&][0-9a-fk-orx]", Pattern.CASE_INSENSITIVE);
    private static final Pattern BRACKET_CODE =
            Pattern.compile("\\[\\s*([A-Z0-9]{3}-[A-Z0-9]{3})\\s*]", Pattern.CASE_INSENSITIVE);
    private static final Pattern BARE_CODE =
            Pattern.compile("(?<![A-Z0-9])([A-HJ-NP-Z2-9]{3}-[A-HJ-NP-Z2-9]{3})(?![A-Z0-9])");
    private static final Pattern QQ_GROUP =
            Pattern.compile("(?:QQ\\s*群|群号|入群|加群|进群|群)[^0-9\\n]{0,10}([1-9][0-9]{4,12})");

    private WhitelistDisconnectHelper() {}

    public record ParsedDisconnect(String code, String qqGroup) {
        public boolean hasAny() {
            return !code.isEmpty() || !qqGroup.isEmpty();
        }
    }

    public static void enhance(ScreenEvent.Init.Post event) {
        if (!(event.getScreen() instanceof DisconnectedScreen screen)) {
            return;
        }
        StringBuilder combined = new StringBuilder();
        Button backButton = null;
        for (GuiEventListener listener : event.getListenersList()) {
            if (listener instanceof AbstractWidget widget) {
                Component msg = widget.getMessage();
                if (msg != null) {
                    String text = msg.getString();
                    if (!text.isBlank()) {
                        if (combined.length() > 0) {
                            combined.append('\n');
                        }
                        combined.append(text);
                    }
                }
                if (listener instanceof Button button && backButton == null) {
                    backButton = button;
                }
            }
        }
        if (backButton == null) {
            return;
        }
        ParsedDisconnect parsed = parse(combined.toString());
        if (!parsed.hasAny()) {
            return;
        }

        int totalWidth = Math.max(200, backButton.getWidth());
        int leftX = backButton.getX() + (backButton.getWidth() - totalWidth) / 2;
        int rowY = Math.min(backButton.getY(), Math.max(24, screen.height - 52));
        backButton.setY(Math.min(rowY + 26, screen.height - 24));

        boolean hasCode = !parsed.code().isEmpty();
        boolean hasGroup = !parsed.qqGroup().isEmpty();
        if (hasCode && hasGroup) {
            int gap = 6;
            int halfWidth = (totalWidth - gap) / 2;
            event.addListener(
                    copyButton(leftX, rowY, halfWidth, "复制核验码", "已复制核验码 ✓", parsed.code()));
            event.addListener(
                    copyButton(
                            leftX + halfWidth + gap,
                            rowY,
                            totalWidth - halfWidth - gap,
                            "复制 QQ 群号",
                            "已复制群号 ✓",
                            parsed.qqGroup()));
        } else if (hasCode) {
            event.addListener(
                    copyButton(
                            leftX,
                            rowY,
                            totalWidth,
                            "复制核验码 (" + parsed.code() + ")",
                            "已复制核验码 ✓",
                            parsed.code()));
        } else {
            event.addListener(
                    copyButton(
                            leftX,
                            rowY,
                            totalWidth,
                            "复制 QQ 群号 (" + parsed.qqGroup() + ")",
                            "已复制群号 ✓",
                            parsed.qqGroup()));
        }
    }

    private static Button copyButton(
            int x, int y, int width, String label, String copiedLabel, String value) {
        return Button.builder(
                        Component.literal(label),
                        button -> {
                            Minecraft minecraft = Minecraft.getInstance();
                            if (minecraft != null && minecraft.keyboardHandler != null) {
                                minecraft.keyboardHandler.setClipboard(value);
                                button.setMessage(Component.literal(copiedLabel));
                            }
                        })
                .bounds(x, y, width, 20)
                .build();
    }

    public static ParsedDisconnect parse(String rawText) {
        if (rawText == null || rawText.isBlank()) {
            return new ParsedDisconnect("", "");
        }
        String clean = COLOR_CODE.matcher(rawText).replaceAll("");
        boolean looksLikeWhitelist =
                clean.contains("白名单")
                        || clean.contains("核验码")
                        || clean.toLowerCase(Locale.ROOT).contains("pixelmc");
        if (!looksLikeWhitelist) {
            return new ParsedDisconnect("", "");
        }

        String code = "";
        Matcher bracket = BRACKET_CODE.matcher(clean);
        if (bracket.find()) {
            code = bracket.group(1).toUpperCase(Locale.ROOT);
        } else {
            Matcher bare = BARE_CODE.matcher(clean);
            if (bare.find()) {
                code = bare.group(1).toUpperCase(Locale.ROOT);
            }
        }

        String qqGroup = "";
        Matcher group = QQ_GROUP.matcher(clean);
        if (group.find()) {
            qqGroup = group.group(1);
        }

        return new ParsedDisconnect(code, qqGroup);
    }
}
