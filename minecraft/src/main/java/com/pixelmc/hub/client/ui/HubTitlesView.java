/* SPDX-License-Identifier: Apache-2.0 */
package com.pixelmc.hub.client.ui;

import com.google.gson.JsonObject;
import com.pixelmc.hub.client.render.HubDraw;

import io.github.humbleui.skija.Canvas;
import io.github.humbleui.skija.Matrix33;
import io.github.humbleui.skija.Paint;
import io.github.humbleui.skija.PaintMode;

import java.text.Collator;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * Titles catalogue, detail preview, ceremonial special-edition folios, and winter album page
 * managed as a {@link HubBuiltInPage}. Ported 1:1 from WinterTitleCase.jsx / App.jsx.
 */
final class HubTitlesView implements HubBuiltInPage {
    static final float COLLECTION_LEFT = 215,
            COLLECTION_WIDTH = 1016,
            COLLECTION_TOP = 123.3f,
            ALBUM_SILL = 332.4f,
            ALBUM_SPREAD = 384.4f,
            ALBUM_END = 777;
    // Matches Web CSS grid-template-columns: minmax(0, 1.42fr) minmax(0, 1.04fr)
    private static final float ALBUM_SPLIT = COLLECTION_LEFT + COLLECTION_WIDTH * 1.42f / 2.46f;

    // Filter indices: 0=已拥有, 1=典藏限定, 2=全部, 3=未获得
    private static final int FILTER_OWNED = 0;
    private static final int FILTER_LIMITED = 1;
    private static final int FILTER_ALL = 2;
    private static final int FILTER_LOCKED = 3;

    private record EditionStyle(
            int folio,
            int gradTop,
            int gradBot,
            int glowA,
            int glowB,
            int fleckA,
            int fleckB,
            int ink,
            int sub,
            int rule,
            int accent,
            int ribbon,
            int ribbonStripe,
            int sealBg,
            int sealInk,
            int watermark,
            String defaultLabel,
            String defaultTag,
            String defaultSubtitle,
            String defaultSeal) {}

    private static final EditionStyle VERMILION =
            new EditionStyle(
                    0xff6d1b19,
                    0xff7e201d,
                    0xff4d1111,
                    0x52f7ac48,
                    0x70c43424,
                    0x90fae09d,
                    0x78f4c56a,
                    0xfffff2da,
                    0xfff0cca6,
                    0xffb86b52,
                    0xfff3c874,
                    0xff9e241b,
                    0x88fce09b,
                    0xffc63727,
                    0xfffff1c9,
                    0xfff5ce7a,
                    "洒金红宣",
                    "节日绝版",
                    "新春特装",
                    "岁禧典藏");

    private static final EditionStyle FROST =
            new EditionStyle(
                    0xff1b3648,
                    0xff214157,
                    0xff122636,
                    0x479adaf8,
                    0x5c367298,
                    0xa8ffffff,
                    0x88c8eeff,
                    0xffedf8ff,
                    0xffb9d8ea,
                    0xff5f8aa6,
                    0xffb7e5fc,
                    0xff2c5670,
                    0x88eaf8ff,
                    0xff386b8a,
                    0xfff2fbff,
                    0xffbce8ff,
                    "霜雪银笺",
                    "跨年限定",
                    "元旦特装",
                    "冬驿留印");

    private static final EditionStyle STARLIGHT =
            new EditionStyle(
                    0xff1c233a,
                    0xff242e4a,
                    0xff13182b,
                    0x42e8c06c,
                    0x475670b8,
                    0x95fce4a8,
                    0x7effffff,
                    0xfff8ecd3,
                    0xffc6c9df,
                    0xff5c6588,
                    0xffecc674,
                    0xff8a6a2e,
                    0x85fce5ac,
                    0xff9c7834,
                    0xfffff3d2,
                    0xfff0cc7c,
                    "鎏金星夜",
                    "周年典藏",
                    "周年特装",
                    "周年铭印");

    private final HubView ui;
    private final HubView.NavigationEntry entry;
    private final HubMotion.Navigation nav = new HubMotion.Navigation();

    private boolean titleSortOpen;
    private int filter, searchCaret;
    private String query = "";
    private boolean searchSelectAll;
    private String albumListKey, lastAlbumTitle;
    private long trayAt, inkAt, albumStatusAt, titleSortAt, albumVisibleAt, albumEquippedAt;
    private String albumStatus, albumEquippedState;
    private Boolean albumVisibleState;
    private int trayPage, trayDirection;

    HubTitlesView(HubView ui) {
        this.ui = ui;
        this.entry = ui.builtInEntry(1, "我的称号", "tag", 0xffbf72f3, 0xff6f34d5);
    }

    private static EditionStyle editionStyle(HubData.Title t) {
        if (t == null || !t.isLimited()) return null;
        return switch (t.edition()) {
            case "vermilion" -> VERMILION;
            case "frost" -> FROST;
            case "starlight" -> STARLIGHT;
            default -> null;
        };
    }

    private static String editionLabel(HubData.Title t, EditionStyle style) {
        return !t.editionLabel().isBlank() ? t.editionLabel() : style.defaultLabel();
    }

    private static String editionTag(HubData.Title t, EditionStyle style) {
        return !t.editionTag().isBlank() ? t.editionTag() : style.defaultTag();
    }

    private static String editionSubtitle(HubData.Title t, EditionStyle style) {
        return !t.editionSubtitle().isBlank() ? t.editionSubtitle() : style.defaultSubtitle();
    }

    private static String editionSeal(HubData.Title t, EditionStyle style) {
        return !t.editionSeal().isBlank() ? t.editionSeal() : style.defaultSeal();
    }

    private static String formatSerial(int serial) {
        return serial > 0 ? String.format(Locale.ROOT, "No.%03d", serial) : "";
    }

    @Override
    public int index() {
        return 1;
    }

    @Override
    public String id() {
        return "titles";
    }

    @Override
    public String label() {
        return "我的称号";
    }

    @Override
    public HubView.NavigationEntry navigationEntry() {
        return entry;
    }

    @Override
    public HubMotion.Navigation navigationState() {
        return nav;
    }

    @Override
    public void onEnter(long now) {
        if (!ui.hasSnapshot("titles")) ui.request("titles", "snapshot", new JsonObject());
        ui.titleScroll = 0;
        lastAlbumTitle = null;
        albumStatus = null;
        albumVisibleState = null;
        albumEquippedState = null;
    }

    @Override
    public void onLeave(int nextDestination) {
        titleSortOpen = false;
        ui.titleScroll = 0;
    }

    @Override
    public void render(
            HubDraw draw,
            float mx,
            float my,
            long now,
            boolean dark,
            boolean winter,
            boolean reducedMotion,
            String focusId) {
        titles();
    }

    @Override
    public boolean dismissOverlay() {
        if (ui.winter && titleSortOpen) {
            titleSortOpen = false;
            ui.focusId = "sort";
            return true;
        }
        return false;
    }

    @Override
    public boolean pointerDown(float x, float y, float pageX, float pageY, boolean shift) {
        if (ui.winter && titleSortOpen) {
            boolean insideMenu =
                    ui.anyHitMatches(
                            x, y, id -> id.equals("sort") || id.startsWith("sort-option-"));
            if (!insideMenu) titleSortOpen = false;
        }
        return false;
    }

    @Override
    public boolean scroll(float pageX, float pageY, double amount) {
        if (ui.winter) return false;
        if (pageX >= 230 && pageX <= 908 && pageY >= 272 && pageY <= 796) {
            ui.titleScroll -= amount * 52;
            return true;
        }
        return false;
    }

    @Override
    public boolean keyPressed(int key, int scanCode, int mods, String focused) {
        return handleSearchKey(key, mods, focused);
    }

    @Override
    public boolean charTyped(char c, int mods, String focused) {
        pasteText(Character.toString(c), focused);
        return true;
    }

    @Override
    public boolean textFocused(String focused) {
        return "search".equals(focused);
    }

    @Override
    public String selectedText(String focused) {
        return "search".equals(focused) && searchSelectAll ? query : "";
    }

    @Override
    public String cutText(String focused) {
        String value = selectedText(focused);
        if (!value.isEmpty()) {
            query = "";
            searchCaret = 0;
            searchSelectAll = false;
        }
        return value;
    }

    @Override
    public void pasteText(String value, String focused) {
        pasteSearchText(value);
    }

    boolean handleSortMenuKey(int keyCode) {
        if (!(ui.winter && titleSortOpen)) return false;
        if (keyCode == 258) {
            titleSortOpen = false;
            ui.focusId = "sort";
            return false;
        }
        if (keyCode == 264 || keyCode == 265 || keyCode == 268 || keyCode == 269) {
            ui.keyboardFocus = true;
            ui.focusId = "sort-option-" + (keyCode == 264 || keyCode == 269 ? 1 : 0);
            return true;
        }
        return false;
    }

    /** Retired unowned titles never occupy a locked slot in the catalogue. */
    private List<HubData.Title> visibleCatalogue() {
        return ui.data.titles.stream().filter(t -> t.owned() || !t.retired()).toList();
    }

    int titleCount() {
        return (int) visibleCatalogue().stream().filter(HubData.Title::owned).count();
    }

    private int limitedOwnedCount() {
        return (int) visibleCatalogue().stream().filter(t -> t.owned() && t.isLimited()).count();
    }

    List<HubData.Title> titleList() {
        String needle = query.strip();
        List<HubData.Title> list =
                new ArrayList<>(
                        visibleCatalogue().stream()
                                .filter(
                                        t -> {
                                            boolean tabOk =
                                                    switch (filter) {
                                                        case FILTER_OWNED -> t.owned();
                                                        case FILTER_LIMITED -> t.isLimited();
                                                        case FILTER_LOCKED -> !t.owned();
                                                        default -> true;
                                                    };
                                            return tabOk
                                                    && (needle.isEmpty()
                                                            || (t.name()
                                                                            + t.category()
                                                                            + t.rarity()
                                                                            + t.editionLabel())
                                                                    .contains(needle));
                                        })
                                .toList());
        if (ui.sort == 0)
            list.sort(
                    ui.live()
                            ? Comparator.comparingLong(HubData.Title::acquiredAt).reversed()
                            : Comparator.comparing(HubData.Title::date).reversed());
        else {
            Collator collator = Collator.getInstance(Locale.CHINA);
            list.sort((a, b) -> collator.compare(a.name(), b.name()));
        }
        return list;
    }

    boolean privacyKnown() {
        String equipped = ui.equipped;
        return !ui.live()
                || ui.catalogueComplete
                        && (equipped == null
                                || equipped.isEmpty()
                                || ui.data.title(equipped) != null);
    }

    boolean canChangeVisibility() {
        String equipped = ui.equipped;
        return !ui.live()
                || privacyKnown()
                        && ui.ready("titles")
                        && equipped != null
                        && !equipped.isEmpty()
                        && !ui.pendingModules.contains("titles");
    }

    void changeVisibility() {
        if (ui.live()) {
            if (!canChangeVisibility()) return;
            JsonObject p = ui.mutation("titles");
            p.addProperty("visible", !ui.visible);
            ui.request("titles", "visibility", p);
            return;
        }
        ui.visible = !ui.visible;
        ui.feedbackSuccess(ui.visible ? "已开启称号展示 · 本地演示" : "展示已隐藏，佩戴状态保留");
    }

    void togglePublicCollection() {
        if (ui.live()) {
            if (!ui.ready("titles") || ui.pendingModules.contains("titles")) return;
            JsonObject p = ui.mutation("titles");
            p.addProperty("visible", !ui.publicCollectionVisible);
            ui.request("titles", "publicCollection", p);
            return;
        }
        ui.publicCollectionVisible = !ui.publicCollectionVisible;
        ui.feedbackSuccess(
                ui.publicCollectionVisible ? "已公开我的称号库，他人可在名片中浏览" : "已设为私密，他人将无法浏览你的称号库");
    }

    void renderTitleNameModal(float modalX, float modalY, float modalW) {
        HubData.Title title = ui.data.title(ui.selectedTitle);
        if (title == null) return;
        HubDraw d = ui.d;
        float left = modalX + 28, right = modalX + modalW - 28, x = left, y = modalY + 137;
        for (HubData.Glyph glyph : title.glyphs()) {
            float advance = d.textWidth(glyph.text(), 18, glyph.bold() ? 700 : 400);
            if (x + advance > right) {
                x = left;
                y += 29;
            }
            d.richGlyph(
                    glyph.text(),
                    x,
                    y,
                    18,
                    glyph.color(),
                    glyph.bold(),
                    glyph.italic(),
                    glyph.underline(),
                    glyph.strike());
            x += advance + 1;
        }
    }

    void renderTitleDisplayModal(float modalX, float modalY, float modalW) {
        HubData data = ui.data;
        String[] keys = {"head", "chat", "tab"}, labels = {"头顶称号", "聊天称号", "玩家列表称号"};
        for (int i = 0; i < keys.length; i++) {
            String key = keys[i];
            float y = modalY + 122 + i * 66;
            boolean allowed = HubData.bool(data.globalDisplay, key, true),
                    shown = HubData.bool(data.displayPreferences, key, true);
            ui.text(labels[i], modalX + 28, y, 14, HubView.INK, true);
            ui.text(
                    allowed ? "使用个人展示偏好" : "管理员已关闭此位置",
                    modalX + 28,
                    y + 22,
                    11,
                    HubView.MUTED,
                    false);
            ui.toggle(
                    "title-location-" + key,
                    shown,
                    modalX + modalW - 61,
                    y - 12,
                    () -> {
                        if (ui.pendingModules.contains("titles")) {
                            ui.notifyUser("正在等待服务器确认");
                            return;
                        }
                        JsonObject p = ui.mutation("titles");
                        for (String location : keys)
                            p.addProperty(
                                    location,
                                    location.equals(key)
                                            ? !shown
                                            : HubData.bool(
                                                    data.displayPreferences, location, true));
                        ui.request("titles", "displayPreferences", p);
                    });
        }
    }

    private int winterTone(int day, int night) {
        return ui.dark ? night : day;
    }

    private void winterAlbum() {
        HubDraw d = ui.d;
        HubData data = ui.data;
        boolean live = ui.live(), catalogueComplete = ui.catalogueComplete;
        long now = ui.now;
        ui.group(0, 240);
        boolean previous = d.literalColors(true);
        List<HubData.Title> catalogue = visibleCatalogue();
        int limitedOwned = limitedOwnedCount();
        String countText =
                live && (!ui.ready("titles") || !catalogueComplete)
                        ? ui.moduleLabel("titles")
                        : "已收藏  "
                                + titleCount()
                                + " / "
                                + catalogue.size()
                                + (limitedOwned > 0 ? " · 典藏 " + limitedOwned + " 枚" : "");
        ui.collectionHeading("我的称号", countText);
        if (live && !ui.ready("titles")) {
            ui.unavailable("titles");
        } else {
            List<HubData.Title> list = titleList();
            String key = filter + "\n" + ui.sort + "\n" + query.strip();
            boolean changed = albumListKey != null && !albumListKey.equals(key);
            HubData.Title selected = changed ? null : data.title(ui.selectedTitle);
            int index = list.indexOf(selected);
            if (index < 0 && !list.isEmpty()) {
                index = 0;
                selected = list.get(0);
                ui.selectedTitle = selected.id();
            }
            if (index < 0) selected = null;
            // Demo-mode unlock banner preview button next to heading (matches Web)
            if (!live && selected != null) {
                HubData.Title previewTarget = selected;
                float px = COLLECTION_LEFT + 132;
                float py = 82;
                float pw = 104;
                float ph = 24;
                boolean hover = ui.inside(px, py, pw, ph);
                int fill =
                        winterTone(
                                hover ? 0xffe8e0c7 : 0xfff3eedb, hover ? 0xff3d4d42 : 0xff2f3d35);
                int border = winterTone(0xffb4b29c, 0xff5f6e62);
                int ink = winterTone(0xff354a3d, 0xffe9e2cc);
                d.roundRect(px, py, pw, ph, 12, fill);
                d.strokeRoundRect(px + .5f, py + .5f, pw - 1, ph - 1, 12, 1, border);
                ui.icon("sparkles", px + 9, py + 6, 12, ink);
                ui.text("预览获得提示", px + 24, py + 16, 11, ink, false);
                ui.hit(
                        "preview-unlock-banner",
                        "预览获得提示",
                        px,
                        py,
                        pw,
                        ph,
                        () -> ui.triggerUnlockPreview(previewTarget));
            }
            int pageIndex = Math.max(0, index) / 6;
            if (changed || pageIndex != trayPage) {
                trayAt = now;
                trayDirection = changed ? 0 : Integer.compare(pageIndex, trayPage);
            }
            String id = selected == null ? "" : selected.id();
            if (!Objects.equals(lastAlbumTitle, id)) {
                inkAt = now;
                lastAlbumTitle = id;
            }
            albumListKey = key;
            trayPage = pageIndex;
            float bottom = selected == null ? ALBUM_SPREAD + 204 : ALBUM_END;
            d.boxShadow(
                    COLLECTION_LEFT,
                    COLLECTION_TOP,
                    COLLECTION_WIDTH,
                    bottom - COLLECTION_TOP,
                    21,
                    0,
                    5,
                    10,
                    -7,
                    0x66171f16);
            d.save();
            d.clipRoundRect(
                    COLLECTION_LEFT, COLLECTION_TOP, COLLECTION_WIDTH, bottom - COLLECTION_TOP, 21);
            d.rect(
                    COLLECTION_LEFT,
                    COLLECTION_TOP,
                    COLLECTION_WIDTH,
                    bottom - COLLECTION_TOP,
                    winterTone(0xfffbf6e8, 0xff343c34));
            HubCollectionArt.cover(
                    d,
                    true,
                    COLLECTION_LEFT,
                    COLLECTION_TOP,
                    COLLECTION_WIDTH,
                    ALBUM_SILL - COLLECTION_TOP);
            albumInscription(selected);
            albumToolbar();
            if (selected != null) {
                albumTray(list, pageIndex);
                albumRecord(selected);
            } else {
                int muted = d.winterPaper().muted();
                boolean searching = !query.isBlank();
                String emptyIcon =
                        !catalogueComplete
                                ? "tag"
                                : searching
                                        ? "search"
                                        : filter == FILTER_LOCKED
                                                ? "check"
                                                : filter == FILTER_LIMITED ? "sparkles" : "tag";
                String emptyTitle =
                        !catalogueComplete
                                ? "正在读取称号目录…"
                                : searching
                                        ? "没有找到这个称号"
                                        : switch (filter) {
                                            case FILTER_LIMITED -> "暂无典藏限定称号";
                                            case FILTER_LOCKED -> "已集齐全部称号";
                                            case FILTER_OWNED -> "暂未获得称号";
                                            default -> "暂无称号";
                                        };
                String emptyHint =
                        searching
                                ? "换个关键词，或查看全部称号。"
                                : switch (filter) {
                                    case FILTER_LIMITED -> "节日与周年庆典期间推出的限定特装称号会珍藏在这里。";
                                    case FILTER_LOCKED -> "你已经收藏了当前全部称号。";
                                    case FILTER_OWNED -> "继续探索旅程解锁更多称号，也可以先查看全部称号。";
                                    default -> "当前目录里还没有可展示的称号。";
                                };
                ui.icon(emptyIcon, 720, ALBUM_SPREAD + 27, 27, muted);
                ui.serifCenter(emptyTitle, 734, ALBUM_SPREAD + 88, 18, muted, true);
                if (catalogueComplete) {
                    ui.textCenter(emptyHint, 734, ALBUM_SPREAD + 117, 12, muted, false);
                    if (searching || filter != FILTER_ALL)
                        ui.button(
                                "reset-filter",
                                "查看全部",
                                683,
                                ALBUM_SPREAD + 135,
                                102,
                                34,
                                false,
                                true,
                                () -> {
                                    filter = FILTER_ALL;
                                    query = "";
                                    searchCaret = 0;
                                });
                }
            }
            d.restore();
            HubCollectionArt.brooch(d, 618, bottom + (827 - bottom - 30) / 2, 210, 30);
            if (titleSortOpen) albumSortPicker();
        }
        d.literalColors(previous);
        ui.ungroup();
    }

    private float albumEase(long delay, int ms) {
        return ui.reducedMotion
                ? 1
                : HubMotion.easeOut(
                        HubView.progress(ui.now - inkAt - delay * 1_000_000L, ms * 1_000_000L));
    }

    private void albumInscription(HubData.Title t) {
        HubDraw d = ui.d;
        long now = ui.now;
        int ink = winterTone(0xff304a3d, 0xfff3e8cf), sub = winterTone(0xff445646, 0xffc6cdb5);
        float mid = (COLLECTION_TOP + ALBUM_SILL) / 2, x = COLLECTION_LEFT + 140;
        d.radialGradientRoundRect(
                COLLECTION_LEFT + 47,
                mid + 28,
                62,
                16,
                0,
                COLLECTION_LEFT + 78,
                mid + 36,
                38,
                9,
                new int[] {0x40233f35, 0x00233f35},
                new float[] {0, .68f});
        HubHead.draw(d, COLLECTION_LEFT + 55, mid - 23.5f, 46.7f, -23);
        String monoName = ui.playerName;
        if (d.textWidthMono(monoName, 18, .45f) > 345) {
            int end = monoName.length();
            while (end > 0 && d.textWidthMono(monoName.substring(0, end) + "…", 18, .45f) > 345)
                end--;
            monoName = monoName.substring(0, end) + "…";
        }
        d.textMono(monoName, x, mid - (t == null ? 2 : 30), 18, ink, .45f);
        boolean worn = t != null && Objects.equals(ui.equipped, t.id());
        if (t != null) {
            float e = albumEase(0, 220);
            ui.beginAlpha(.38f + .62f * e, x - 2, mid - 24, 425, 66);
            float baseline = mid + 18 + 4 * (1 - e);
            if (ui.live()) {
                ui.titleLabel(t, x, baseline, 42.67f, 1.4f, false, false, 370, true, 700);
            } else {
                boolean previous = d.literalColors(false);
                try {
                    ui.paintDemoTitle(t, x, baseline, 42.67f, 1.4f, 700, true);
                } finally {
                    d.literalColors(previous);
                }
            }
            ui.endAlpha();
        }
        float y = mid + (t == null ? 18 : 39);
        boolean visible = ui.visible;
        String statusKey = (t == null ? "" : t.id()) + "|" + worn + "|" + visible;
        if (!Objects.equals(statusKey, albumStatus)) {
            albumStatus = statusKey;
            albumStatusAt = now;
        }
        float press =
                ui.reducedMotion
                        ? 1
                        : HubMotion.easeOut(HubView.progress(now - albumStatusAt, 230_000_000L));
        ui.beginAlpha(.6f + .4f * press, x - 3, y - 14, 19, 20);
        ui.push(
                HubDraw.cssPerspective(
                        x + 6.5f,
                        y - 3.5f,
                        800,
                        0,
                        0,
                        -4 * (1 - press),
                        1 + .12f * (1 - press),
                        0,
                        0));
        ui.icon(worn ? visible ? "check" : "eye-off" : "tag", x, y - 10, 13, sub);
        ui.pop();
        ui.endAlpha();
        String status = t == null ? "称号收藏匣" : worn ? visible ? "正在佩戴" : "已佩戴 · 已隐藏" : "试戴预览";
        ui.text(status, x + 19, y + 1, 11, sub, false);
        float line = x + 26 + d.textWidth(status, 11, false);
        d.linearGradientRoundRect(
                line,
                y - 3,
                29,
                1,
                0,
                90,
                new int[] {HubView.withAlpha(sub, .65f), sub & 0xffffff},
                new float[] {0, 1});
    }

    private void albumToolbar() {
        HubDraw d = ui.d;
        String focusId = ui.focusId;
        long now = ui.now;
        int sort = ui.sort;
        float x = COLLECTION_LEFT + 22, y = ALBUM_SILL + 10;
        int sill = winterTone(0xffded6bd, 0xff38483e), ink = winterTone(0xff354c40, 0xfff0eddc);
        int field = winterTone(0xfff9f6e9, 0xff283b32), line = winterTone(0xff9ca38e, 0xff748576);
        d.rect(COLLECTION_LEFT, ALBUM_SILL, COLLECTION_WIDTH, 52, sill);
        HubWinterSheet.grain(d, COLLECTION_LEFT, ALBUM_SILL, COLLECTION_WIDTH, 52, 0, 1);
        d.line(
                COLLECTION_LEFT,
                ALBUM_SILL,
                COLLECTION_LEFT + COLLECTION_WIDTH,
                ALBUM_SILL,
                1,
                HubView.withAlpha(ink, .25f));
        d.line(
                COLLECTION_LEFT,
                ALBUM_SPREAD - 1,
                COLLECTION_LEFT + COLLECTION_WIDTH,
                ALBUM_SPREAD - 1,
                1,
                HubView.withAlpha(ink, .25f));
        String[] filters = {"已拥有", "典藏限定", "全部", "未获得"};
        float[] widths = {58, 72, 46, 58};
        float segW = 6 + 58 + 72 + 46 + 58 + 6;
        d.roundRect(x, y, segW, 32, 11, field);
        d.strokeRoundRect(x + .5f, y + .5f, segW - 1, 31, 11, 1, line);
        float px = x + 3;
        for (int i = 0; i < filters.length; i++) {
            final int choice = i;
            float w = widths[i];
            boolean active = filter == i;
            ui.plainControl(
                    "filter-" + i,
                    filters[i],
                    null,
                    filters[i],
                    px,
                    y + 3,
                    w,
                    26,
                    active ? winterTone(0xfffff9e4, 0xff233a30) : ink,
                    active ? winterTone(0xff365a49, 0xffc5d5b5) : 0,
                    true,
                    () -> filter = choice);
            px += w + 2;
        }
        float sx = COLLECTION_LEFT + COLLECTION_WIDTH - 22 - 100 - 9 - 200;
        d.roundRect(sx, y, 200, 32, 10, field);
        d.strokeRoundRect(sx + .5f, y + .5f, 199, 31, 10, 1, line);
        ui.icon("search", sx + 10, y + 8, 16, ink);
        float tx = sx + 33, available = query.isEmpty() ? 153 : 133;
        d.save();
        d.clipRoundRect(tx, y + 2, available, 29, 0);
        int caretIndex = Math.min(searchCaret, query.length());
        float caret = d.textWidth(query.substring(0, caretIndex), 12, false);
        float start = tx - ("search".equals(focusId) ? Math.max(0, caret - available + 2) : 0);
        if (searchSelectAll && "search".equals(focusId))
            d.rect(start, y + 6, d.textWidth(query, 12, false), 20, HubView.withAlpha(ink, .22f));
        ui.text(
                query.isEmpty() ? "搜索称号" : query,
                start,
                y + 21,
                12,
                query.isEmpty() ? HubView.withAlpha(ink, .8f) : ink,
                false);
        if ("search".equals(focusId) && !searchSelectAll && (now / 500_000_000L) % 2 == 0)
            d.line(start + caret, y + 7, start + caret, y + 25, 1, ink);
        d.restore();
        ui.hit(
                "search",
                "搜索称号",
                sx,
                y,
                200,
                32,
                () -> {
                    searchCaret = query.length();
                    searchSelectAll = false;
                });
        if (!query.isEmpty())
            ui.plainControl(
                    "clear-search",
                    "清空搜索",
                    "x",
                    "",
                    sx + 169,
                    y + 3,
                    26,
                    26,
                    ink,
                    0,
                    true,
                    () -> {
                        query = "";
                        searchCaret = 0;
                        searchSelectAll = false;
                        ui.focusId = "search";
                    });
        float sortX = COLLECTION_LEFT + COLLECTION_WIDTH - 122;
        d.roundRect(sortX, y, 100, 32, 10, field);
        d.strokeRoundRect(sortX + .5f, y + .5f, 99, 31, 10, 1, line);
        if (ui.inside(sortX, y, 100, 32))
            d.roundRect(sortX + 1, y + 1, 98, 30, 9, HubView.withAlpha(ink, .06f));
        ui.text(sort == 0 ? "最近获得" : "名称排序", sortX + 11, y + 21, 12, ink, false);
        ui.icon(titleSortOpen ? "chevron-up" : "chevron-down", sortX + 76, y + 10, 13, ink);
        ui.hit(
                "sort",
                "称号排序",
                sortX,
                y,
                100,
                32,
                () -> {
                    titleSortOpen = !titleSortOpen;
                    if (titleSortOpen) titleSortAt = now;
                    ui.focusId = titleSortOpen ? "sort-option-" + sort : "sort";
                });
    }

    private void albumSortPicker() {
        HubDraw d = ui.d;
        int sort = ui.sort;
        float x = COLLECTION_LEFT + COLLECTION_WIDTH - 150, y = ALBUM_SILL + 46;
        int fill = winterTone(0xfffbf6e8, 0xff343c34), ink = winterTone(0xff35463a, 0xfff3e8cc);
        float open =
                ui.reducedMotion
                        ? 1
                        : HubMotion.easeOut(HubView.progress(ui.now - titleSortAt, 140_000_000L));
        ui.beginAlpha(.38f + .62f * open, x - 14, y - 14, 156, 108);
        ui.push(Matrix33.makeTranslate(0, 4 * (1 - open)));
        d.boxShadow(x, y, 128, 74, 12, 0, 5, 14, 0, 0x26122b20);
        HubWinterSheet.panel(d, x, y, 128, 74, 12, fill, 1);
        for (int i = 0; i < 2; i++) {
            final int choice = i;
            boolean selected = i == sort;
            String label = i == 0 ? "最近获得" : "名称排序";
            int tint = selected ? winterTone(0xfffff9e4, 0xff233a30) : ink;
            float row = y + 4 + 33 * i;
            if (selected || ui.inside(x + 4, row, 120, 33))
                d.roundRect(
                        x + 4,
                        row,
                        120,
                        33,
                        8,
                        selected
                                ? winterTone(0xff365a49, 0xffc5d5b5)
                                : HubView.withAlpha(ink, .10f));
            ui.text(label, x + 14, row + 21, 12, tint, false);
            if (selected) ui.icon("check", x + 101, row + 10, 13, tint);
            ui.hit("sort-option-" + i, label, x + 4, row, 120, 33, () -> chooseTitleSort(choice));
        }
        ui.pop();
        ui.endAlpha();
    }

    private void albumTray(List<HubData.Title> list, int pageIndex) {
        HubDraw d = ui.d;
        long now = ui.now;
        boolean reducedMotion = ui.reducedMotion;
        String equipped = ui.equipped;
        if (!Objects.equals(equipped, albumEquippedState)) {
            if (albumEquippedState != null) albumEquippedAt = now;
            albumEquippedState = equipped;
        }
        float w = ALBUM_SPLIT - COLLECTION_LEFT,
                pad = 18f,
                gridX = COLLECTION_LEFT + pad,
                top = ALBUM_SPREAD + 8;
        float cw = (w - 2 * pad - 12) / 2, rh = (ALBUM_END - top - 44) / 3;
        int thread = winterTone(0x58d5ca9e, 0x4dabc0a2),
                ink = winterTone(0xffe0e6cf, 0xffcad9c8),
                gold = winterTone(0xffedcf87, 0xffe5c788);
        d.linearGradientRoundRect(
                COLLECTION_LEFT,
                ALBUM_SPREAD,
                w,
                ALBUM_END - ALBUM_SPREAD,
                0,
                115,
                new int[] {winterTone(0xff456453, 0xff2d4940), winterTone(0xff334f43, 0xff233a33)},
                new float[] {0, 1});
        d.radialGradientRoundRect(
                COLLECTION_LEFT,
                ALBUM_SPREAD,
                w,
                ALBUM_END - ALBUM_SPREAD,
                0,
                COLLECTION_LEFT + w * .16f,
                ALBUM_SPREAD + 35,
                w * .9f,
                390,
                new int[] {0x1cc2d1a9, 0x00c2d1a9},
                new float[] {0, .76f});
        HubWinterSheet.grain(d, COLLECTION_LEFT, ALBUM_SPREAD, w, ALBUM_END - ALBUM_SPREAD, 0, 1);
        int first = pageIndex * 6, end = Math.min(first + 6, list.size());
        float e =
                reducedMotion ? 1 : HubMotion.easeOut(HubView.progress(now - trayAt, 200_000_000L));
        ui.beginAlpha(
                (trayDirection == 0 ? .45f : .55f) + (trayDirection == 0 ? .55f : .45f) * e,
                COLLECTION_LEFT,
                top,
                w,
                3 * rh);
        ui.push(Matrix33.makeTranslate(trayDirection * 8 * (1 - e), 0));
        for (int i = first; i < end; i++) {
            int slot = i - first;
            float x = gridX + slot % 2 * (cw + 12), y = top + slot / 2 * rh;
            HubData.Title t = list.get(i);
            if (slot >= 2) d.line(x, y, x + cw, y, 1, thread);
            boolean selected = t.id().equals(ui.selectedTitle),
                    worn = Objects.equals(t.id(), equipped);
            EditionStyle ed = editionStyle(t);
            // Subtle ceremonial highlight card behind limited edition slots
            if (ed != null) {
                int tintA =
                        switch (t.edition()) {
                            case "vermilion" -> 0x45c83b2b;
                            case "frost" -> 0x4264a8cc;
                            default -> 0x452c365e;
                        };
                d.linearGradientRoundRect(
                        x + 2,
                        y + 5,
                        cw - 4,
                        rh - 10,
                        12,
                        130,
                        new int[] {tintA, 0x0dffffff},
                        new float[] {0, 1});
                d.strokeRoundRect(
                        x + 2.5f,
                        y + 5.5f,
                        cw - 5,
                        rh - 11,
                        12,
                        1,
                        HubView.withAlpha(ed.accent(), selected ? .52f : .26f));
            }
            // Strictly left-anchored slot geometry: ZERO horizontal shift on equip/unequip!
            float mountSize = Math.min(72f, rh - 24f);
            float left = x + 10f;
            float cy = y + rh / 2f;
            float cx = left + mountSize / 2f;
            d.linearGradientRoundRect(
                    left + mountSize * .03f,
                    cy - mountSize * .47f,
                    mountSize * .94f,
                    mountSize * .94f,
                    mountSize * .47f,
                    155,
                    new int[] {0x661c332b, 0x3062806b},
                    new float[] {0, 1});
            d.strokeOval(
                    left + mountSize * .03f,
                    cy - mountSize * .47f,
                    mountSize * .94f,
                    mountSize * .94f,
                    1,
                    0x3d10281f);
            if (selected)
                HubWinterSheet.stitchedCircle(
                        d, cx, cy, mountSize * .47f + 2, ed != null ? ed.accent() : gold, true);
            float hover =
                    ui.transition("album-hover-" + t.id(), ui.inside(x, y, cw, rh) ? 1 : 0, 160);
            d.save();
            d.canvas().concat(Matrix33.makeRotate(reducedMotion ? 0 : -2.5f * hover, cx, cy));
            float size = mountSize * .84f;
            if (ed != null) {
                HubCollectionArt.editionPin(
                        d,
                        t.edition(),
                        t.icon(),
                        cx - size / 2f,
                        cy - size / 2f,
                        size,
                        !t.owned(),
                        1);
            } else {
                HubCollectionArt.pin(
                        d,
                        HubCollectionArt.styleForBadge(t.icon()),
                        t.icon(),
                        cx - size / 2f,
                        cy - size / 2f,
                        size,
                        !t.owned(),
                        1);
            }
            d.restore();

            float caption = left + mountSize + 11f;
            float capW = x + cw - caption - 6f;
            boolean hasBadgeRow = ed != null || worn || !t.owned();
            float ty = cy - (hasBadgeRow ? 12f : 1f);
            String subtitle = t.category() + " · " + t.rarity();
            ui.serif(
                    ui.fitTracked(t.name(), capW, 18.5f, 0, 700, true),
                    caption,
                    ty,
                    18.5f,
                    selected ? (ed != null ? ed.accent() : gold) : 0xfffff8de,
                    true);
            ui.text(ui.fit(subtitle, capW, 11, false), caption, ty + 19, 11, ink, false);
            if (hasBadgeRow) {
                float bx = caption;
                float by = ty + 25f;
                if (ed != null) {
                    int pillBg = HubView.withAlpha(ed.accent(), .20f);
                    int pillBrd = HubView.withAlpha(ed.accent(), .48f);
                    d.roundRect(bx, by, 40, 16, 8, pillBg);
                    d.strokeRoundRect(bx + .5f, by + .5f, 39, 15, 8, 1, pillBrd);
                    ui.icon("sparkles", bx + 5, by + 3.5f, 9, ed.accent());
                    ui.text("典藏", bx + 16, by + 11.5f, 9.5f, ed.accent(), true);
                    bx += 45f;
                }
                if (worn || !t.owned()) {
                    float impress =
                            worn && !reducedMotion
                                    ? HubMotion.easeOut(
                                            HubView.progress(now - albumEquippedAt, 230_000_000L))
                                    : 1;
                    if (worn && impress < 1) {
                        ui.beginAlpha(.6f + .4f * impress, bx - 4, by - 2, 56, 20);
                        ui.push(
                                HubDraw.cssPerspective(
                                        bx + 22,
                                        by + 8,
                                        800,
                                        0,
                                        0,
                                        -4 * (1 - impress),
                                        1 + .12f * (1 - impress),
                                        0,
                                        0));
                    }
                    ui.icon(worn ? "check" : "lock", bx, by + 2.5f, 10.5f, gold);
                    ui.text(worn ? "已佩戴" : "未获得", bx + 13.5f, by + 11.5f, 9.5f, gold, false);
                    if (worn && impress < 1) {
                        ui.pop();
                        ui.endAlpha();
                    }
                }
            }
            ui.hit("album-pin-" + t.id(), t.name(), x, y, cw, rh, () -> ui.selectedTitle = t.id());
        }
        ui.pop();
        ui.endAlpha();
        float y = ALBUM_END - 44;
        d.line(gridX, y, gridX + cw, y, 1, thread);
        d.line(gridX + cw + 12, y, gridX + 2 * cw + 12, y, 1, thread);
        ui.text(
                (first + 1) + "–" + end + " / " + list.size() + " 枚",
                gridX,
                y + 26,
                12,
                ink,
                false);
        int pages = (list.size() + 5) / 6;
        if (pages > 1) {
            float right = ALBUM_SPLIT - pad;
            ui.plainControl(
                    "album-previous",
                    "上一页称号",
                    "chevron-left",
                    "",
                    right - 130,
                    y + 7,
                    30,
                    30,
                    ink,
                    0,
                    pageIndex > 0,
                    () -> ui.selectedTitle = list.get(first - 6).id());
            ui.textCenter(
                    "第 " + (pageIndex + 1) + " / " + pages + " 页",
                    right - 65,
                    y + 26,
                    12,
                    ink,
                    false);
            ui.plainControl(
                    "album-next",
                    "下一页称号",
                    "chevron-right",
                    "",
                    right - 30,
                    y + 7,
                    30,
                    30,
                    ink,
                    0,
                    pageIndex + 1 < pages,
                    () -> ui.selectedTitle = list.get(first + 6).id());
        }
    }

    /** Right-hand Winter folio — strictly fixed height (ALBUM_END - ALBUM_SPREAD), zero scroll. */
    private void albumRecord(HubData.Title t) {
        HubDraw d = ui.d;
        long now = ui.now;
        boolean reducedMotion = ui.reducedMotion,
                live = ui.live(),
                visible = ui.visible,
                catalogueComplete = ui.catalogueComplete;
        String equipped = ui.equipped;
        EditionStyle ed = editionStyle(t);
        boolean limited = ed != null;

        float folioX = ALBUM_SPLIT;
        float folioY = ALBUM_SPREAD;
        float folioW = COLLECTION_LEFT + COLLECTION_WIDTH - ALBUM_SPLIT;
        float folioH = ALBUM_END - folioY;
        float x = folioX + 26f;
        float w = folioW - 48f;

        int folio = limited ? ed.folio() : winterTone(0xfffbf6e8, 0xff343c34);
        int ink = limited ? ed.ink() : winterTone(0xff35463a, 0xfff3e8cc);
        int sub = limited ? ed.sub() : winterTone(0xff5e6858, 0xffc0c4af);
        int rule = limited ? ed.rule() : winterTone(0xffc9c5ae, 0xff606754);
        int accent = limited ? ed.accent() : d.winterPaper().mail();

        d.save();
        d.clipRoundRect(folioX, folioY, folioW, folioH, 0);

        // 1) Base Surface (Full-commitment ceremonial lacquer/glacier/starlight or warm parchment)
        if (limited) {
            drawCeremonialSurface(d, ed, t.edition(), folioX, folioY, folioW, folioH, 0);
        } else {
            d.rect(folioX, folioY, folioW, folioH, folio);
        }
        // Spine fold shadow + ruling line
        d.linearGradientRoundRect(
                folioX,
                folioY,
                16,
                folioH,
                0,
                90,
                new int[] {HubView.withAlpha(0xff000000, limited ? .24f : .10f), 0x00000000},
                new float[] {0, 1});
        d.line(folioX + 5, folioY, folioX + 5, ALBUM_END, 1, HubView.withAlpha(rule, .55f));
        HubWinterSheet.grain(d, folioX, folioY, folioW, folioH, 0, limited ? .45f : 1f);

        // 2) Ornamental Vector Watermark (for ceremonial titles)
        if (limited) {
            HubCollectionArt.editionOrnament(
                    d,
                    t.edition(),
                    folioX + folioW - 226,
                    ALBUM_END - 166,
                    214,
                    142,
                    ed.watermark(),
                    .40f);
        }

        // 3) Archival double-line bookplate frame + 4 corner L-brackets
        float fx = folioX + 14;
        float fy = folioY + 9;
        float fw = folioW - 24;
        float fh = folioH - 18;
        int frameCol = limited ? HubView.withAlpha(accent, .52f) : HubView.withAlpha(rule, .65f);
        d.strokeRoundRect(fx, fy, fw, fh, 8, 1, frameCol);
        d.strokeRoundRect(fx + 3, fy + 3, fw - 6, fh - 6, 5, 1, HubView.withAlpha(frameCol, .55f));
        float cLen = limited ? 14f : 9f;
        int cornerCol = HubView.withAlpha(accent, limited ? .95f : .58f);
        drawBookplateCorners(d, fx, fy, fw, fh, cLen, cornerCol);

        // 4) Per-Edition Signature Entrance Animation (timed off now - inkAt)
        if (limited && !reducedMotion) {
            drawCeremonialEntranceFx(d, t.edition(), folioX, folioY, folioW, folioH, now - inkAt);
        }

        // 5) Header + Hanging Ribbon Medallion
        float e = albumEase(0, 220);
        ui.beginAlpha(.38f + .62f * e, x - 2, folioY + 12, w + 4, 150);
        ui.push(Matrix33.makeTranslate(0, 4 * (1 - e)));
        float eyebrowY = folioY + 26;
        ui.icon(limited ? "sparkles" : "bookmark-check", x, eyebrowY, 13, limited ? accent : sub);
        String provText =
                limited
                        ? editionSubtitle(t, ed) + " · " + editionLabel(t, ed)
                        : t.category() + " · " + t.rarity();
        float provMaxW = limited ? w - 134 : w - 82;
        String provFit = ui.fit(provText, provMaxW, 11, false);
        ui.text(provFit, x + 17, eyebrowY + 11, 11, sub, false);
        if (limited) {
            String tag = editionTag(t, ed);
            float tagX = x + 23 + d.textWidth(provFit, 11, false);
            float tagW = d.textWidth(tag, 9.5f, true) + 12;
            if (tagX + tagW < x + w - 66) {
                d.roundRect(tagX, eyebrowY - 1, tagW, 16, 8, accent);
                ui.text(tag, tagX + 6, eyebrowY + 10.5f, 9.5f, 0xff1e1612, true);
            }
        }
        float titleBaseline = folioY + 72;
        ui.serif(
                ui.fitTracked(t.name(), w - 68, 28, 1.4f, 700, true),
                x,
                titleBaseline,
                28,
                ink,
                true);
        ui.hit(
                "full-title",
                "查看称号全文",
                x,
                folioY + 42,
                w - 68,
                38,
                () -> ui.openOverlay("title-name"));

        // Description (compact 2-line limit so entire folio stays locked inside 392px)
        List<String> rawDesc = ui.trackedLines(t.description(), w - 16, 14.5f, 0, 500, true);
        int descCount = Math.min(2, Math.max(1, rawDesc.size()));
        float descTop = folioY + 88;
        float descLineH = 23.5f;
        float descH = descCount * descLineH;
        d.rect(x, descTop, 2, descH, limited ? accent : HubView.mix(folio, accent, .65f));
        for (int i = 0; i < descCount; i++) {
            String line = rawDesc.isEmpty() ? "" : rawDesc.get(i);
            if (i == 1 && rawDesc.size() > 2) line = ui.fit(line + "…", w - 16, 14.5f, true);
            ui.serif(line, x + 11, descTop + 16.5f + i * descLineH, 14.5f, ink, false);
        }
        ui.pop();
        ui.endAlpha();

        // Hanging Ribbon Pin with gentle spring swing
        float phase = reducedMotion ? 1 : HubView.progress(now - inkAt, 480_000_000L);
        float angle, ribbonScale;
        if (phase < .46f) {
            float e1 = HubMotion.easeOut(phase / .46f);
            angle = -8 + 12 * e1;
            ribbonScale = .92f + .09f * e1;
        } else if (phase < .75f) {
            float e2 = HubMotion.easeOut((phase - .46f) / .29f);
            angle = 4 - 5.7f * e2;
            ribbonScale = 1.01f - .01f * e2;
        } else {
            angle = -1.7f * (1 - HubMotion.easeOut((phase - .75f) / .25f));
            ribbonScale = 1;
        }
        d.save();
        float pinSize = 58f;
        float pinX = x + w - pinSize;
        d.canvas().concat(Matrix33.makeRotate(angle, pinX + pinSize / 2f, folioY));
        d.translate(0, folioY);
        d.canvas().scale(1, ribbonScale);
        d.translate(0, -folioY);
        int ribColor = limited ? ed.ribbon() : 0xff844c40;
        int ribStripe = limited ? ed.ribbonStripe() : 0x4deddec3;
        d.rect(pinX + 16, folioY, 26, 56, ribColor);
        for (float stripe : new float[] {19, 23, 35, 39})
            d.rect(pinX + stripe, folioY, 1, 54, ribStripe);
        if (limited) {
            HubCollectionArt.editionPin(
                    d, t.edition(), t.icon(), pinX, folioY + 18, pinSize, false, 1);
        } else {
            HubCollectionArt.pin(
                    d,
                    HubCollectionArt.styleForBadge(t.icon()),
                    t.icon(),
                    pinX,
                    folioY + 18,
                    pinSize,
                    false,
                    1);
        }
        d.restore();

        // 6) Acquisition Ticket (with No.00X serial + YYYY / MM.DD / 入藏 stub)
        float ticketY = descTop + descH + 13f;
        String date = t.owned() ? ui.titleDate(t) : "";
        boolean stub = !t.owned() || !date.isBlank();
        float stubW = 72f;
        float copyW = w - (stub ? stubW : 0) - 24f;
        List<String> cond = ui.trackedLines(t.condition(), copyW, 12.2f, 0, 400, false);
        int condLines = Math.min(2, Math.max(1, cond.size()));
        float ticketH = Math.max(70f, 38f + condLines * 18f);
        e = albumEase(35, 220);
        ui.beginAlpha(.38f + .62f * e, x - 1, ticketY - 1, w + 2, ticketH + 6);
        ui.push(Matrix33.makeTranslate(0, 4 * (1 - e)));
        if (limited) {
            d.roundRect(x, ticketY, w, ticketH, 8, 0x570c0e16);
            d.strokeRoundRect(
                    x + .5f,
                    ticketY + .5f,
                    w - 1,
                    ticketH - 1,
                    8,
                    1,
                    HubView.withAlpha(accent, .38f));
        } else {
            d.linearGradientRoundRect(
                    x,
                    ticketY,
                    w,
                    ticketH,
                    8,
                    100,
                    new int[] {HubView.mix(folio, rule, .22f), HubView.mix(folio, rule, .10f)},
                    new float[] {0, 1});
            d.strokeRoundRect(
                    x + .5f,
                    ticketY + .5f,
                    w - 1,
                    ticketH - 1,
                    8,
                    1,
                    HubView.withAlpha(rule, .68f));
        }
        ui.text(t.owned() ? "获得方式" : "解锁条件", x + 12, ticketY + 20, 10.5f, sub, true);
        for (int i = 0; i < condLines; i++) {
            String cl = cond.get(i);
            if (i == 1 && cond.size() > 2) cl = ui.fit(cl + "…", copyW, 12.2f, false);
            ui.text(cl, x + 12, ticketY + 40 + i * 18f, 12.2f, ink, false);
        }
        if (stub) {
            float sx = x + w - stubW;
            float midY = ticketY + ticketH / 2f;
            int dashCol = limited ? HubView.withAlpha(accent, .42f) : rule;
            for (float dy = 2; dy < ticketH - 2; dy += 5)
                d.line(sx, ticketY + dy, sx, ticketY + Math.min(ticketH - 2, dy + 3), 1, dashCol);
            d.circle(sx, ticketY, 3.5f, folio);
            d.circle(sx, ticketY + ticketH, 3.5f, folio);
            int stubInk = limited ? accent : d.winterPaper().mailInk();
            String serialText = t.owned() ? formatSerial(t.serial()) : "";
            boolean hasSerial = !serialText.isEmpty();
            if (!t.owned()) {
                ui.icon("lock", sx + stubW / 2f - 8, midY - 15, 16, stubInk);
                ui.textCenter("未解锁", sx + stubW / 2f, midY + 19, 10, stubInk, false);
            } else if (date.matches("[0-9]{4}[-/][0-9]{2}[-/][0-9]{2}")) {
                float shift = hasSerial ? 5.5f : 0f;
                if (hasSerial) {
                    float sw = d.textWidthMono(serialText, 9.2f, .4f);
                    d.textMono(serialText, sx + (stubW - sw) / 2f, midY - 22.5f, 9.2f, accent, .4f);
                }
                ui.textCenter(
                        date.substring(0, 4),
                        sx + stubW / 2f,
                        midY - 12.5f + shift,
                        9.5f,
                        stubInk,
                        false);
                ui.serifCenter(
                        date.substring(5).replace('/', '.').replace('-', '.'),
                        sx + stubW / 2f,
                        midY + 6.5f + shift,
                        17.5f,
                        stubInk,
                        true);
                ui.textCenter("入藏", sx + stubW / 2f, midY + 20.5f + shift, 9.5f, stubInk, false);
            } else {
                if (hasSerial) {
                    float sw = d.textWidthMono(serialText, 9.5f, .4f);
                    d.textMono(serialText, sx + (stubW - sw) / 2f, midY - 14, 9.5f, accent, .4f);
                }
                ui.textCenter(
                        ui.fit(date, stubW - 8, 10, false),
                        sx + stubW / 2f,
                        midY + 2,
                        10,
                        stubInk,
                        false);
                ui.textCenter("入藏", sx + stubW / 2f, midY + 18, 9.5f, stubInk, false);
            }
        }
        ui.pop();
        ui.endAlpha();

        // 7) Lower-Middle Stage: 同藏旅人 (left) + Sculpted Wax Seal or Archival Etching (right)
        float stageY = ticketY + ticketH + 12f;
        float endpieceY = ALBUM_END - 52f;
        if (stageY + 46f <= endpieceY) {
            int dividerCol =
                    limited ? HubView.withAlpha(accent, .34f) : HubView.withAlpha(rule, .62f);
            for (float dx = 0; dx < w; dx += 6)
                d.line(x + dx, stageY, x + Math.min(w, dx + 3.5f), stageY, 1, dividerCol);
            float rightReserve = limited ? 64f : 104f;
            float fellowW = w - rightReserve - 8f;
            drawFellowCollectorsStrip(
                    t, x, stageY + 10f, fellowW, folio, ink, sub, accent, limited);

            if (limited) {
                float sealImpress =
                        reducedMotion
                                ? 1f
                                : HubMotion.bezier(
                                        HubView.progress(now - inkAt - 50_000_000L, 360_000_000L),
                                        .22f,
                                        1f,
                                        .36f,
                                        1f);
                HubCollectionArt.waxSeal(
                        d,
                        editionSeal(t, ed),
                        ed.sealBg(),
                        ed.sealInk(),
                        x + w - 29f,
                        stageY + 37f,
                        54f,
                        sealImpress,
                        reducedMotion);
            } else {
                float ew = 96f, eh = ew * 74f / 180f;
                e = albumEase(0, 220);
                ui.beginAlpha(.38f + .62f * e, x + w - ew, stageY + 14f, ew, eh + 6);
                HubCollectionArt.etching(
                        d,
                        HubCollectionArt.styleForBadge(t.icon()),
                        x + w - ew,
                        stageY + 17f + 4 * (1 - e),
                        ew,
                        eh,
                        sub);
                ui.endAlpha();
            }
        }

        // 8) Strictly Single-Row Bottom Action Bar (佩戴 + 展示中 + 公开库 [+ live 设置])
        drawAlbumEndpiece(
                t,
                x,
                endpieceY,
                w,
                folio,
                ink,
                sub,
                rule,
                accent,
                limited,
                visible,
                waiting(),
                catalogueComplete,
                equipped,
                live);

        d.restore();
    }

    private boolean waiting() {
        return ui.pendingModules.contains("titles");
    }

    /** Renders the 5-state 「同藏旅人」 strip with clickable 2D pixel heads. */
    private void drawFellowCollectorsStrip(
            HubData.Title t,
            float x,
            float y,
            float w,
            int folio,
            int ink,
            int sub,
            int accent,
            boolean limited) {
        HubDraw d = ui.d;
        List<HubData.FellowCollector> fellows = t.fellowCollectors();
        int shown = Math.min(4, fellows.size());
        int total = Math.max(t.holders(), shown);
        String heading = t.owned() ? "同藏旅人" : "已解锁旅人";
        ui.icon("users", x, y + 1f, 11f, sub);
        ui.text(heading, x + 15f, y + 10.5f, 10.5f, sub, true);
        if (shown > 0) {
            String hint = "点击头像查看称号库";
            float hw = d.textWidth(hint, 9.5f, false);
            if (x + 15f + d.textWidth(heading, 10.5f, true) + 8f + hw <= x + w) {
                ui.text(hint, x + w - hw, y + 10.5f, 9.5f, HubView.withAlpha(sub, .78f), false);
            }
        }
        float rowY = y + 19f;
        float textX = x;
        if (shown > 0) {
            for (int i = 0; i < shown; i++) {
                HubData.FellowCollector member = fellows.get(i);
                float ax = x + i * 29f;
                float ay = rowY;
                boolean hover = ui.inside(ax, ay, 24, 24);
                float lift = hover && !ui.reducedMotion ? -1.5f : 0f;
                d.roundRect(
                        ax,
                        ay + lift,
                        24,
                        24,
                        6,
                        limited ? 0x6b0c0e16 : HubView.mix(folio, sub, .16f));
                d.save();
                d.clipRoundRect(ax + 1.5f, ay + lift + 1.5f, 21, 21, 4.5f);
                HubHead.drawPlayer2D(d, member.playerId(), false, ax + 1.5f, ay + lift + 1.5f, 21f);
                d.restore();
                int brd = hover ? accent : (limited ? HubView.withAlpha(accent, .55f) : folio);
                d.strokeRoundRect(ax + .75f, ay + lift + .75f, 22.5f, 22.5f, 6, 1.5f, brd);
                ui.hit(
                        "fellow-" + t.id() + "-" + i,
                        "查看 " + member.name() + " 的公开资料与称号库",
                        ax,
                        ay,
                        24,
                        24,
                        () -> ui.openPublicProfile(member.playerId()));
            }
            textX = x + shown * 29f + 4f;
        }
        // Exact 5-state edge-case copy matching WinterTitleCase.jsx 1:1
        String summary;
        boolean allShown = t.owned() && shown > 0 && shown >= total - 1;
        if (total <= 0) {
            summary = "暂无人解锁，等待首位旅人";
        } else if (total == 1 && t.owned()) {
            summary = "目前仅你一人珍藏";
        } else if (shown == 0) {
            summary = "全服共 " + total + " 位旅人珍藏（其余未公开）";
        } else if (allShown) {
            summary = "共 " + total + " 位旅人珍藏";
        } else {
            summary = "等 " + total + " 位旅人" + (t.owned() ? "共藏" : "已解锁");
        }
        float avail = Math.max(40f, x + w - textX);
        ui.text(ui.fit(summary, avail, 11.2f, false), textX, rowY + 15.5f, 11.2f, sub, false);
    }

    private void drawAlbumEndpiece(
            HubData.Title t,
            float x,
            float y,
            float w,
            int folio,
            int ink,
            int sub,
            int rule,
            int accent,
            boolean limited,
            boolean visible,
            boolean waiting,
            boolean catalogueComplete,
            String equipped,
            boolean live) {
        HubDraw d = ui.d;
        boolean worn = Objects.equals(t.id(), equipped);
        String label = waiting ? "等待确认…" : !t.owned() ? "尚未获得" : worn ? "已佩戴 · 摘下" : "佩戴这个称号";
        float pillH = 32f;
        float gap = 6f;
        float settingsW = live ? 30f : 0f;
        float visW = 68f;
        float pubW = 68f;
        float bw = Math.min(138f, w - visW - pubW - (live ? settingsW + gap : 0f) - gap * 2f);
        boolean equipEnabled = t.owned() && !waiting && catalogueComplete;

        // Primary equip button (high-contrast cream-on-dark on limited folios)
        if (limited) {
            boolean hover = equipEnabled && ui.inside(x, y, bw, pillH);
            int bg =
                    !t.owned()
                            ? 0x26ffffff
                            : worn ? (hover ? 0x38ffffff : 0x24ffffff) : (hover ? 0xffffffff : ink);
            int fg = !t.owned() ? HubView.withAlpha(ink, .55f) : worn ? ink : 0xff1e1a18;
            int brd = worn ? HubView.withAlpha(accent, .58f) : accent;
            d.roundRect(x, y, bw, pillH, 9, bg);
            d.strokeRoundRect(x + .5f, y + .5f, bw - 1, pillH - 1, 9, 1, brd);
            String icon = !t.owned() ? "lock" : worn ? "check" : "arrow-right";
            float tw = d.textWidth(label, 11.5f, true);
            float startX = x + (bw - tw - 17f) / 2f;
            if (!t.owned() || worn) {
                ui.icon(icon, startX, y + 9.5f, 13, fg);
                ui.text(label, startX + 17f, y + 20.5f, 11.5f, fg, true);
            } else {
                ui.text(label, startX, y + 20.5f, 11.5f, fg, true);
                ui.icon(icon, startX + tw + 4f, y + 9.5f, 13, fg);
            }
            if (equipEnabled) ui.hit("equip", label, x, y, bw, pillH, () -> equipTitle(t));
        } else {
            ui.button(
                    "equip",
                    label,
                    x,
                    y,
                    bw,
                    pillH,
                    !worn && t.owned(),
                    equipEnabled,
                    () -> equipTitle(t),
                    !t.owned() ? "lock" : worn ? "check" : "arrow-right");
        }

        // Visibility pill: 展示中 / 已隐藏
        float vx = x + bw + gap;
        boolean visEnabled = canChangeVisibility();
        drawAlbumPill(
                "visibility",
                visible ? "展示中" : "已隐藏",
                visible ? "eye" : "eye-off",
                vx,
                y,
                visW,
                pillH,
                visible,
                visEnabled,
                folio,
                ink,
                sub,
                rule,
                limited,
                this::changeVisibility);

        // Public Library pill: 公开库 / 私密库
        float px = vx + visW + gap;
        boolean pubEnabled = !live || (ui.ready("titles") && !waiting);
        drawAlbumPill(
                "public-collection",
                ui.publicCollectionVisible ? "公开库" : "私密库",
                "users",
                px,
                y,
                pubW,
                pillH,
                ui.publicCollectionVisible,
                pubEnabled,
                folio,
                ink,
                sub,
                rule,
                limited,
                this::togglePublicCollection);

        // Live display location settings icon button (head/chat/tab)
        if (live) {
            float sx = px + pubW + gap;
            boolean sHover = !waiting && ui.inside(sx, y, settingsW, pillH);
            int sBg =
                    limited
                            ? (sHover ? 0x38ffffff : 0x1fffffff)
                            : (sHover
                                    ? HubView.withAlpha(sub, .14f)
                                    : HubView.withAlpha(folio, .75f));
            int sBrd = limited ? 0x42ffffff : HubView.withAlpha(rule, .85f);
            d.roundRect(sx, y, settingsW, pillH, 9, sBg);
            d.strokeRoundRect(sx + .5f, y + .5f, settingsW - 1, pillH - 1, 9, 1, sBrd);
            ui.icon("settings", sx + 8, y + 9, 14, limited ? ink : sub);
            if (!waiting)
                ui.hit(
                        "display-settings",
                        "称号展示位置",
                        sx,
                        y,
                        settingsW,
                        pillH,
                        () -> ui.openOverlay("title-display"));
        }
    }

    private void drawAlbumPill(
            String id,
            String text,
            String icon,
            float x,
            float y,
            float w,
            float h,
            boolean active,
            boolean enabled,
            int folio,
            int ink,
            int sub,
            int rule,
            boolean limited,
            Runnable action) {
        HubDraw d = ui.d;
        boolean hover = enabled && ui.inside(x, y, w, h);
        int bg =
                limited
                        ? (hover ? 0x38ffffff : 0x1fffffff)
                        : (hover ? HubView.withAlpha(sub, .12f) : HubView.withAlpha(folio, .78f));
        int brd = limited ? 0x42ffffff : HubView.withAlpha(rule, .85f);
        int fg = active ? ink : HubView.withAlpha(sub, .86f);
        if (!enabled) fg = HubView.withAlpha(fg, .45f);
        d.roundRect(x, y, w, h, 9, bg);
        d.strokeRoundRect(x + .5f, y + .5f, w - 1, h - 1, 9, 1, brd);
        float tw = d.textWidth(text, 11f, false);
        float startX = x + (w - (13f + 4f + tw)) / 2f;
        ui.icon(icon, startX, y + 9.5f, 13f, fg);
        ui.text(text, startX + 17f, y + 20.5f, 11f, fg, false);
        if (enabled) ui.hit(id, text, x, y, w, h, action);
    }

    private void drawCeremonialSurface(
            HubDraw d,
            EditionStyle ed,
            String edition,
            float x,
            float y,
            float w,
            float h,
            float radius) {
        d.linearGradientRoundRect(
                x,
                y,
                w,
                h,
                radius,
                145,
                new int[] {ed.gradTop(), ed.gradBot()},
                new float[] {0, 1});
        d.radialGradientRoundRect(
                x,
                y,
                w,
                h,
                radius,
                x + w * .88f,
                y + h * .12f,
                w * .68f,
                h * .55f,
                new int[] {ed.glowA(), ed.glowA() & 0xffffff},
                new float[] {0, 1});
        d.radialGradientRoundRect(
                x,
                y,
                w,
                h,
                radius,
                x + w * .10f,
                y + h * .92f,
                w * .68f,
                h * .55f,
                new int[] {ed.glowB(), ed.glowB() & 0xffffff},
                new float[] {0, 1});
        // Gold-leaf / frost / starlight flecks
        float[][] pts = {
            {.14f, .20f, 1.4f},
            {.38f, .12f, 1.1f},
            {.72f, .34f, 1.3f},
            {.26f, .74f, 1.5f},
            {.58f, .82f, 1.2f},
            {.88f, .64f, 1.3f}
        };
        for (int i = 0; i < pts.length; i++) {
            int col = (i % 2 == 0) ? ed.fleckA() : ed.fleckB();
            d.circle(x + w * pts[i][0], y + h * pts[i][1], pts[i][2], col);
        }
    }

    private void drawBookplateCorners(
            HubDraw d, float x, float y, float w, float h, float len, int color) {
        // Top-left
        d.line(x, y, x + len, y, 2, color);
        d.line(x, y, x, y + len, 2, color);
        // Top-right
        d.line(x + w - len, y, x + w, y, 2, color);
        d.line(x + w, y, x + w, y + len, 2, color);
        // Bottom-left
        d.line(x, y + h, x + len, y + h, 2, color);
        d.line(x, y + h - len, x, y + h, 2, color);
        // Bottom-right
        d.line(x + w - len, y + h, x + w, y + h, 2, color);
        d.line(x + w, y + h - len, x + w, y + h, 2, color);
    }

    /**
     * 3 distinct signature entrance animations matching .album-edition-fx in winter-title-case.css.
     */
    private void drawCeremonialEntranceFx(
            HubDraw d, String edition, float x, float y, float w, float h, long elapsedNs) {
        if (elapsedNs < 0 || elapsedNs > 2_000_000_000L) return;
        // Sweep across card during [40ms, 1140ms]
        float sp = HubView.progress(elapsedNs - 40_000_000L, 1_100_000_000L);
        if (sp > 0f && sp < 1f) {
            float eased = HubMotion.bezier(sp, .22f, 1f, .36f, 1f);
            float alpha = sp < .22f ? sp / .22f : 1f - (sp - .22f) / .78f;
            float sx = x - w * .55f + (w * 2.1f) * eased;
            Canvas c = d.canvas();
            c.save();
            c.translate(sx, y + h / 2f);
            c.rotate(16f);
            c.translate(-sx, -(y + h / 2f));
            if ("frost".equals(edition)) {
                d.linearGradientRoundRect(
                        sx - 54,
                        y - 40,
                        108,
                        h + 80,
                        0,
                        90,
                        new int[] {
                            0x00c3eeff,
                            HubView.withAlpha(0xffc3eeff, .42f * alpha),
                            HubView.withAlpha(0xffffffff, .58f * alpha),
                            0x00ffffff,
                            HubView.withAlpha(0xffa5e2ff, .30f * alpha),
                            0x00a5e2ff
                        },
                        new float[] {0f, .34f, .44f, .52f, .64f, 1f});
            } else if ("vermilion".equals(edition)) {
                d.linearGradientRoundRect(
                        sx - 60,
                        y - 40,
                        120,
                        h + 80,
                        0,
                        90,
                        new int[] {
                            0x00ffd476,
                            HubView.withAlpha(0xffffd476, .14f * alpha),
                            HubView.withAlpha(0xffffe8a6, .44f * alpha),
                            HubView.withAlpha(0xffffc45c, .14f * alpha),
                            0x00ffc45c
                        },
                        new float[] {0f, .25f, .50f, .75f, 1f});
            } else {
                d.linearGradientRoundRect(
                        sx - 52,
                        y - 40,
                        104,
                        h + 80,
                        0,
                        90,
                        new int[] {
                            0x00fff0c4, HubView.withAlpha(0xfffff0c4, .40f * alpha), 0x00fff0c4
                        },
                        new float[] {0f, .50f, 1f});
            }
            c.restore();
        }
        // Per-edition secondary particles (4 sparks with staggered delays 0, 160, 280, 380ms)
        long[] delays = {0L, 160_000_000L, 280_000_000L, 380_000_000L};
        if ("vermilion".equals(edition)) {
            float[][] pos = {
                {.18f, .84f, 2.5f}, {.44f, .76f, 2.0f}, {.74f, .82f, 3.0f}, {.84f, .62f, 2.0f}
            };
            for (int i = 0; i < 4; i++) {
                float p = HubView.progress(elapsedNs - delays[i], 1_600_000_000L);
                if (p <= 0f || p >= 1f) continue;
                float a = p < .28f ? p / .28f : 1f - (p - .28f) / .72f;
                float dy = 14f - 56f * HubMotion.easeOut(p);
                float r = pos[i][2] * (.5f + .6f * a);
                d.circle(
                        x + w * pos[i][0],
                        y + h * pos[i][1] + dy,
                        r * 2.2f,
                        HubView.withAlpha(0xfff2b84b, .35f * a));
                d.circle(
                        x + w * pos[i][0],
                        y + h * pos[i][1] + dy,
                        r,
                        HubView.withAlpha(0xfffff2c2, .95f * a));
            }
        } else if ("frost".equals(edition)) {
            float[][] pos = {
                {.14f, .24f, 5f}, {.74f, .32f, 6f}, {.62f, .72f, 4.5f}, {.86f, .58f, 5.5f}
            };
            for (int i = 0; i < 4; i++) {
                float p = HubView.progress(elapsedNs - delays[i], 1_350_000_000L);
                if (p <= 0f || p >= 1f) continue;
                float a = p < .38f ? p / .38f : 1f - (p - .38f) / .62f;
                drawCrossSpark(
                        d,
                        x + w * pos[i][0],
                        y + h * pos[i][1],
                        pos[i][2] * (.4f + .8f * a),
                        p * 90f,
                        0xffffffff,
                        a);
            }
        } else {
            float[][] pos = {
                {.20f, .22f, 4.5f}, {.78f, .28f, 5.5f}, {.54f, .70f, 4.5f}, {.82f, .74f, 3.8f}
            };
            for (int i = 0; i < 4; i++) {
                float p = HubView.progress(elapsedNs - delays[i], 1_450_000_000L);
                if (p <= 0f || p >= 1f) continue;
                float a = p < .40f ? p / .40f : 1f - (p - .40f) / .60f;
                drawCrossSpark(
                        d,
                        x + w * pos[i][0],
                        y + h * pos[i][1],
                        pos[i][2] * (.45f + .75f * a),
                        0f,
                        0xffffefc0,
                        a);
            }
        }
    }

    private static void drawCrossSpark(
            HubDraw d, float cx, float cy, float radius, float degrees, int color, float alpha) {
        if (alpha <= 0.02f || radius <= 0.5f) return;
        Canvas c = d.canvas();
        c.save();
        c.translate(cx, cy);
        if (degrees != 0f) c.rotate(degrees);
        try (Paint p =
                new Paint()
                        .setAntiAlias(true)
                        .setColor(HubView.withAlpha(color, alpha * .95f))
                        .setStrokeWidth(1.4f)
                        .setMode(PaintMode.STROKE)) {
            c.drawLine(-radius, 0, radius, 0, p);
            c.drawLine(0, -radius, 0, radius, p);
        }
        d.circle(0, 0, radius * .45f, HubView.withAlpha(color, alpha * .35f));
        c.restore();
    }

    private void equipTitle(HubData.Title t) {
        String equipped = ui.equipped;
        if (ui.live()) {
            JsonObject payload = ui.mutation("titles");
            payload.addProperty("title", Objects.equals(equipped, t.id()) ? "" : t.id());
            ui.request("titles", "equip", payload);
        } else {
            ui.equipped = Objects.equals(equipped, t.id()) ? null : t.id();
            ui.feedbackSuccess(
                    ui.equipped == null ? "已摘下称号 · 本地演示" : "已佩戴「" + t.name() + "」· 本地演示");
        }
    }

    private void titles() {
        if (ui.winter) {
            winterAlbum();
            return;
        }
        HubDraw d = ui.d;
        boolean live = ui.live(), catalogueComplete = ui.catalogueComplete, compact = ui.compact;
        long now = ui.now;
        String focusId = ui.focusId;
        int sort = ui.sort;
        ui.heading(
                "我的称号",
                "选一个喜欢的称号，让名字多一点自己的颜色。",
                "MemorialTitles · " + ui.moduleLabel("titles"),
                live && !catalogueComplete ? -1 : titleCount());
        if (live && !ui.ready("titles")) {
            ui.unavailable("titles");
            return;
        }
        ui.group(30, 350);
        // 4 Filter Tabs in Classic Glass mode (已拥有 / 典藏限定 / 全部 / 未获得)
        String[] labels = {"已拥有", "典藏限定", "全部", "未获得"};
        float[] segWidths = {68, 78, 56, 68};
        float totalSegW = 6 + 68 + 78 + 56 + 68 + 6;
        ui.glass(HubView.LEFT, 174, totalSegW, 36, 13, 0x5cdce0f0, 0x5cdce0f0);
        float segX = HubView.LEFT + 3;
        for (int i = 0; i < labels.length; i++) {
            final int value = i;
            float w = segWidths[i];
            float chosen =
                    ui.stateTransition("title-filter-selected-" + i, filter == i ? 1 : 0, 140);
            if (chosen > 0) {
                ui.beginAlpha(chosen, segX, 177, w, 30);
                ui.glass(segX, 177, w, 30, 10, 0xffffffff, 0xffffffff);
                ui.endAlpha();
            }
            ui.textCenter(
                    labels[i],
                    segX + w / 2f,
                    197,
                    11,
                    HubView.mix(0xff78839b, 0xff6650a7, chosen),
                    filter == i);
            ui.hit(
                    "filter-" + i,
                    labels[i],
                    segX,
                    177,
                    w,
                    30,
                    () -> {
                        filter = value;
                        ui.titleScroll = 0;
                    });
            segX += w + 2;
        }
        if (!live) {
            HubData.Title previewTarget = ui.data.title(ui.selectedTitle);
            if (previewTarget != null) {
                ui.button(
                        "preview-unlock-banner",
                        "预览获得提示",
                        748,
                        176,
                        108,
                        32,
                        false,
                        true,
                        () -> ui.triggerUnlockPreview(previewTarget));
            }
        }
        ui.iconButton(
                "density",
                compact ? "切换卡片显示" : "切换紧凑显示",
                compact ? "grid-2x2" : "list",
                864,
                176,
                32,
                () -> {
                    ui.compact = !compact;
                    ui.titleScroll = 0;
                },
                true);
        ui.glass(HubView.LEFT, 223, 518, 36, 11, 0xb3ffffff, 0xb3ffffff);
        ui.icon("search", 248, 233, 16, 0xff929bb1);
        if (searchSelectAll && !query.isEmpty() && "search".equals(focusId))
            d.roundRect(
                    273,
                    230,
                    Math.min(438, d.textWidth(query, 12, false)) + 2,
                    21,
                    3,
                    ui.a(0xffd4c9ff));
        ui.text(
                query.isEmpty() ? "搜索称号" : ui.fit(query, 439, 12, false),
                274,
                247,
                12,
                query.isEmpty() ? 0xff949caf : HubView.INK,
                false);
        if ("search".equals(focusId)) {
            d.boxShadow(HubView.LEFT, 223, 518, 36, 11, 0, 0, 0, 3, 0x1fab92ef);
            d.strokeRoundRect(HubView.LEFT, 223, 518, 36, 11, 1, ui.a(0xffa391dc));
            if (!searchSelectAll && (now / 500_000_000L) % 2 == 0) {
                float caret =
                        274
                                + d.textWidth(
                                        query.substring(0, Math.min(searchCaret, query.length())),
                                        12,
                                        false);
                if (caret < 735) d.line(caret, 232, caret, 250, 1, ui.a(HubView.INK));
            }
        }
        ui.hit(
                "search",
                "搜索称号",
                HubView.LEFT,
                223,
                518,
                36,
                () -> {
                    searchCaret = query.length();
                    searchSelectAll = false;
                });
        if (!query.isEmpty())
            ui.iconButton(
                    "clear-search",
                    "清空搜索",
                    "x",
                    720,
                    228,
                    26,
                    () -> {
                        query = "";
                        searchCaret = 0;
                        ui.titleScroll = 0;
                        searchSelectAll = false;
                        ui.focusId = "search";
                    },
                    true);
        ui.button(
                "sort",
                sort == 0 ? "最近获得  ⇅" : "名称排序  ⇅",
                766,
                223,
                132,
                36,
                false,
                true,
                () -> {
                    ui.sort = 1 - sort;
                    ui.titleScroll = 0;
                });
        List<HubData.Title> list = titleList();
        if (!list.isEmpty() && list.stream().noneMatch(t -> t.id().equals(ui.selectedTitle))) {
            ui.selectedTitle = list.get(0).id();
        }
        if (!Objects.equals(lastAlbumTitle, ui.selectedTitle)) {
            inkAt = now;
            lastAlbumTitle = ui.selectedTitle;
        }
        float contentHeight = compact ? list.size() * 80f : ((list.size() + 1) / 2) * 174f - 16;
        float viewportHeight = 510;
        ui.titleScroll =
                Math.max(0, Math.min(ui.titleScroll, Math.max(0, contentHeight - viewportHeight)));
        d.save();
        d.clipRoundRect(230, 272, 674, 522, 0);
        ui.markTitleClipTransform();
        for (int i = 0; i < list.size(); i++) {
            float x = compact ? HubView.LEFT : HubView.LEFT + (i % 2) * 339;
            float y = 278 + (compact ? i * 80 : (i / 2) * 174) - ui.titleScroll;
            if (y + (compact ? 68 : 158) < 274 || y > 790) continue;
            titleTile(list.get(i), x, y, compact ? 662 : 323, compact ? 68 : 158);
        }
        d.restore();
        if (contentHeight > viewportHeight) {
            float thumb = Math.max(45, viewportHeight * viewportHeight / contentHeight);
            d.roundRect(
                    902,
                    278
                            + ui.titleScroll
                                    / (contentHeight - viewportHeight)
                                    * (viewportHeight - thumb),
                    3,
                    thumb,
                    2,
                    ui.a(0x99a6b0cf));
        }
        if (list.isEmpty() && !catalogueComplete) {
            ui.icon("tag", 548, 374, 28, 0xff9d90b4);
            ui.textCenter("正在读取称号目录…", 567, 437, 17, 0xff8c8495, true);
        } else if (list.isEmpty()) {
            boolean searching = !query.isBlank();
            ui.icon(
                    searching
                            ? "search"
                            : filter == FILTER_LOCKED
                                    ? "check"
                                    : filter == FILTER_LIMITED ? "sparkles" : "tag",
                    548,
                    374,
                    28,
                    0xff9d90b4);
            ui.textCenter(
                    searching
                            ? "没有找到这个称号"
                            : switch (filter) {
                                case FILTER_LIMITED -> "暂无典藏限定称号";
                                case FILTER_LOCKED -> "已集齐全部称号";
                                case FILTER_OWNED -> "暂未获得称号";
                                default -> "暂无称号";
                            },
                    567,
                    437,
                    17,
                    0xff8c8495,
                    true);
            ui.textCenter(
                    searching
                            ? "换个关键词，或查看全部称号。"
                            : switch (filter) {
                                case FILTER_LIMITED -> "节日与周年庆典期间推出的限定特装称号会珍藏在这里。";
                                case FILTER_LOCKED -> "你已经收藏了当前全部称号。";
                                case FILTER_OWNED -> "继续探索旅程解锁更多称号，也可以先查看全部称号。";
                                default -> "当前目录里还没有可展示的称号。";
                            },
                    567,
                    466,
                    12,
                    HubView.MUTED,
                    false);
            if (searching || filter != FILTER_ALL)
                ui.button(
                        "reset-filter",
                        "查看全部",
                        512,
                        492,
                        110,
                        37,
                        false,
                        true,
                        () -> {
                            filter = FILTER_ALL;
                            query = "";
                            ui.titleScroll = 0;
                        });
        }
        ui.text(
                list.size()
                        + " 枚称号 · "
                        + (!catalogueComplete
                                ? "目录正在加载，请稍候"
                                : filter == FILTER_LOCKED ? "还有新的旅程等你开启" : "每一个名字，都有它的故事"),
                HubView.LEFT,
                816,
                11,
                0xff8993a9,
                false);
        titleDetail();
        ui.ungroup();
    }

    private void chooseTitleSort(int choice) {
        if (ui.sort != choice) ui.titleScroll = 0;
        ui.sort = choice;
        titleSortOpen = false;
        ui.focusId = "sort";
    }

    private void titleTile(HubData.Title t, float x, float y, float w, float h) {
        HubDraw d = ui.d;
        boolean dark = ui.dark, compact = ui.compact;
        String equipped = ui.equipped;
        boolean selected = ui.selectedTitle.equals(t.id());
        EditionStyle ed = editionStyle(t);
        boolean limited = ed != null;
        ui.beginAlpha(t.owned() ? 1 : .8f, x, y, w, h);
        float radius = 18;
        HubMotion.Tilt tilt =
                ui.beginTilt("title-" + t.id(), x, y, w, h, 5, 1.018f, false, .12f, radius);
        boolean previousColors = d.literalColors(true);
        if (limited) {
            d.boxShadow(
                    x,
                    y,
                    w,
                    h,
                    18,
                    0,
                    selected ? 7 : 4,
                    selected ? 20 : 12,
                    0,
                    ui.a(selected ? 0x550c1020 : 0x330c1020));
            drawCeremonialSurface(d, ed, t.edition(), x, y, w, h, 18);
            d.strokeRoundRect(
                    x + .5f,
                    y + .5f,
                    w - 1,
                    h - 1,
                    18,
                    selected ? 1.6f : 1.1f,
                    ui.a(HubView.withAlpha(ed.accent(), selected ? .92f : .52f)));
        } else {
            d.boxShadow(
                    x,
                    y,
                    w,
                    h,
                    18,
                    0,
                    selected ? 5 : 3,
                    selected ? 16 : 10,
                    0,
                    ui.a(
                            dark
                                    ? (selected ? 0x4d0b142d : 0x290c122a)
                                    : selected ? HubView.withAlpha(t.color(), .15f) : 0x0c607097));
            int wash = dark ? HubView.mix(t.color(), 0xff273148, .77f) : t.light();
            d.radialGradientRoundRect(
                    x,
                    y,
                    w,
                    h,
                    18,
                    x + w,
                    y + h * .1f,
                    w * 1.41421356f,
                    h * .9f * 1.41421356f,
                    new int[] {ui.a(wash), ui.a(dark ? 0xe8293247 : 0xd9ffffff)},
                    new float[] {0, .74f});
            int edge =
                    dark
                            ? (selected
                                    ? HubView.mix(t.color(), 0xffd5c7fb, .28f)
                                    : HubView.cssMix(t.color(), 0x3b7987a6, .76f))
                            : selected ? HubView.mix(t.color(), 0xff6452ad, .2f) : 0xfaffffff;
            d.strokeRoundRect(x + .5f, y + .5f, w - 1, h - 1, 18, 1, ui.a(edge));
            if (selected)
                d.strokeRoundRect(
                        x + 1.5f,
                        y + 1.5f,
                        w - 3,
                        h - 3,
                        17,
                        1,
                        ui.a(HubView.withAlpha(t.color(), dark ? .25f : .48f)));
            else if (dark) d.insetBoxShadow(x, y, w, h, 18, 0, 1, 0, 0, ui.a(0x12deebff));
            else d.strokeRoundRect(x + 1.5f, y + 1.5f, w - 3, h - 3, 17, 1, ui.a(0xccffffff));
        }

        int muted = limited ? ed.sub() : 0xff7c859a;
        int quality = limited ? ed.accent() : HubView.mix(t.color(), HubView.INK, .4f);
        if (compact) {
            if (limited) {
                HubCollectionArt.editionPin(
                        d, t.edition(), t.icon(), x + 16, y + 13, 42, !t.owned(), 1);
            } else {
                d.literalColors(previousColors);
                emblem(t, x + 16, y + 13, 42);
                d.literalColors(true);
            }
            float copyX = x + 75;
            if (limited) {
                drawCeremonialTitleText(t, copyX, y + 30, 17, false, w - 210);
                ui.text(
                        t.category() + " · " + editionTag(t, ed),
                        copyX,
                        y + 50,
                        10,
                        ed.sub(),
                        false);
            } else {
                d.literalColors(previousColors);
                ui.titleLabel(t, copyX, y + 30, 17, 1, false, !t.owned(), w - 178);
                ui.text(t.category(), copyX, y + 50, 10, muted, false);
                d.literalColors(true);
            }
            if (Objects.equals(equipped, t.id())) {
                if (limited) {
                    d.roundRect(x + w - 84, y + 22, 68, 22, 11, 0x26ffffff);
                    ui.textCenter("✓ 已佩戴", x + w - 50, y + 36.5f, 10, ed.accent(), true);
                } else {
                    d.literalColors(previousColors);
                    ui.pill("✓ 已佩戴", x + w - 84, y + 22, 0xa3ffffff, 0xff448772, false);
                    d.literalColors(true);
                }
            } else if (!t.owned())
                ui.icon("lock", x + w - 36, y + 26, 14, limited ? ed.sub() : 0xff8d97ad);
        } else {
            if (limited) {
                ui.text(
                        t.category() + " · " + editionLabel(t, ed),
                        x + 20,
                        y + 31,
                        10,
                        ed.sub(),
                        false);
                drawCeremonialTitleText(t, x + 20, y + 66, 20, false, w - 110);
                // 典藏 pill
                d.roundRect(x + 20, y + 77, 46, 18, 9, HubView.withAlpha(ed.accent(), .22f));
                d.strokeRoundRect(
                        x + 20.5f, y + 77.5f, 45, 17, 9, 1, HubView.withAlpha(ed.accent(), .55f));
                ui.icon("sparkles", x + 26, y + 81, 10, ed.accent());
                ui.text("典藏", x + 38, y + 89.5f, 10, ed.accent(), true);
                HubCollectionArt.editionPin(
                        d, t.edition(), t.icon(), x + w - 76, y + 43, 56, !t.owned(), 1);
                if (Objects.equals(equipped, t.id())) {
                    d.roundRect(x + w - 84, y + 12, 68, 21, 10.5f, 0x26ffffff);
                    ui.textCenter("✓ 已佩戴", x + w - 50, y + 26, 10, ed.accent(), true);
                } else if (!t.owned()) ui.icon("lock", x + w - 31, y + 17, 14, ed.sub());
                d.line(
                        x + 20,
                        y + 122,
                        x + w - 20,
                        y + 122,
                        1,
                        HubView.withAlpha(ed.accent(), .26f));
                ui.icon("calendar-days", x + 20, y + 134, 12, ed.sub());
                ui.text(t.owned() ? ui.titleDate(t) : "尚未解锁", x + 38, y + 144, 10, ed.sub(), false);
                if (selected) {
                    ui.icon("check", x + w - 77, y + 133, 12, ed.accent());
                    ui.text("已选中", x + w - 60, y + 144, 10, ed.accent(), false);
                } else ui.icon("arrow-up-right", x + w - 34, y + 133, 14, ed.accent());
            } else {
                d.literalColors(previousColors);
                ui.text(t.category(), x + 20, y + 32, 10, muted, false);
                ui.titleLabel(t, x + 20, y + 66, 20, 1, false, !t.owned(), w - 111);
                if (!t.rarity().isEmpty()) {
                    d.circle(x + 23, y + 88, 2, ui.a(t.rarityColor()));
                    ui.text(t.rarity(), x + 32, y + 92, 10, t.rarityColor(), false);
                }
                emblem(t, x + w - 81, y + 43, 60);
                if (Objects.equals(equipped, t.id())) {
                    ui.pill("✓ 已佩戴", x + w - 86, y + 12, 0xa3ffffff, 0xff448772, false);
                } else if (!t.owned()) ui.icon("lock", x + w - 31, y + 17, 14, 0xff8d97ad);
                d.line(
                        x + 20,
                        y + 124,
                        x + w - 20,
                        y + 124,
                        1,
                        ui.a(HubView.mix(t.color(), 0x00ffffff, .75f)));
                ui.icon("calendar-days", x + 20, y + 136, 12, 0xff7b859c);
                ui.text(
                        t.owned() ? ui.titleDate(t) : "尚未解锁",
                        x + 38,
                        y + 146,
                        10,
                        0xff7b859c,
                        false);
                if (selected) {
                    ui.icon("check", x + w - 77, y + 135, 12, quality);
                    ui.text("已选中", x + w - 60, y + 146, 10, quality, false);
                } else ui.icon("arrow-up-right", x + w - 34, y + 135, 14, quality);
                d.literalColors(true);
            }
        }
        d.literalColors(previousColors);
        ui.hit(
                "title-" + t.id(),
                t.name() + (t.owned() ? "" : "，未获得"),
                x,
                y,
                w,
                h,
                () -> ui.selectedTitle = t.id());
        ui.endTilt(tilt, x, y, w, h, radius, 5, .5f);
        ui.endAlpha();
    }

    private void emblem(HubData.Title t, float x, float y, float size) {
        HubDraw d = ui.d;
        boolean dark = ui.dark;
        float radius = size * .28f;
        d.save();
        d.translate(x + size / 2, y + size / 2);
        d.canvas().rotate(-9);
        d.save();
        d.canvas().rotate(12);
        d.translate(4, -5);
        int back = t.owned() ? t.color() : HubView.desaturate(t.color(), .35f);
        boolean previousColors = d.literalColors(true);
        d.boxShadow(
                -size / 2,
                -size / 2,
                size,
                size,
                radius,
                0,
                9,
                18,
                0,
                ui.a(dark ? 0x400b152e : HubView.withAlpha(back, .35f)));
        d.linearGradientRoundRect(
                -size / 2,
                -size / 2,
                size,
                size,
                radius,
                145,
                new int[] {ui.a(back), ui.a(HubView.mix(back, 0xff463169, .17f))},
                new float[] {0, 1});
        d.restore();
        d.captureGlassBackdrop(-size / 2, -size / 2, size, size);
        d.blurBackdrop(-size / 2, -size / 2, size, size, radius, 4, 1);
        d.linearGradientRoundRect(
                -size / 2,
                -size / 2,
                size,
                size,
                radius,
                145,
                dark
                        ? new int[] {ui.a(0x29d3defc), ui.a(0x0ec8d2f2)}
                        : new int[] {ui.a(0xa6ffffff), ui.a(0x47ffffff)},
                new float[] {0, 1});
        d.strokeRoundRect(
                -size / 2, -size / 2, size, size, radius, 1, ui.a(dark ? 0x47d9e4ff : 0xd9ffffff));
        d.insetBoxShadow(
                -size / 2,
                -size / 2,
                size,
                size,
                radius,
                1,
                1,
                1,
                0,
                ui.a(dark ? 0x36e7eeff : 0xffffffff));
        d.literalColors(previousColors);
        int iconColor =
                dark
                        ? HubView.mix(t.color(), 0xfff4f7ff, .45f)
                        : HubView.mix(t.color(), 0xff25364c, .32f);
        if ("lantern".equals(t.icon()) || "snow".equals(t.icon()) || "crest".equals(t.icon())) {
            HubCollectionArt.drawBadgeIcon(
                    d, t.icon(), -size * .27f, -size * .27f, size * .54f, iconColor);
        } else {
            ui.icon("stroke-1.5/" + t.icon(), -size * .27f, -size * .27f, size * .54f, iconColor);
        }
        d.restore();
    }

    /** Compact, non-scrolling Classic right detail card matching Web aside.title-detail 1:1. */
    private void titleDetail() {
        HubDraw d = ui.d;
        HubData data = ui.data;
        boolean dark = ui.dark,
                live = ui.live(),
                visible = ui.visible,
                catalogueComplete = ui.catalogueComplete;
        String equipped = ui.equipped;
        HubData.Title t = data.title(ui.selectedTitle);
        if (t != null && !t.owned() && t.retired()) t = null;
        if (t == null) {
            List<HubData.Title> visibleCat = visibleCatalogue();
            if (!visibleCat.isEmpty()) t = visibleCat.get(0);
        }
        if (t == null) {
            ui.glass(HubView.RIGHT, 174, 310, 626, 22, 0xecffffff, 0xabffffff);
            ui.textCenter("选择称号查看详情", 1077, 450, 15, HubView.MUTED, false);
            return;
        }
        final HubData.Title selected = t;
        EditionStyle ed = editionStyle(t);
        boolean limited = ed != null;
        boolean worn = Objects.equals(equipped, t.id());

        boolean previousColors = d.literalColors(true);
        if (limited) {
            d.save();
            d.clipRoundRect(HubView.RIGHT, 174, 310, 626, 22);
            drawCeremonialSurface(d, ed, t.edition(), HubView.RIGHT, 174, 310, 626, 22);
            HubCollectionArt.editionOrnament(
                    d,
                    t.edition(),
                    HubView.RIGHT + 100,
                    174 + 626 - 160,
                    200,
                    134,
                    ed.watermark(),
                    .32f);
            if (!ui.reducedMotion) {
                drawCeremonialEntranceFx(
                        d, t.edition(), HubView.RIGHT, 174, 310, 626, ui.now - inkAt);
            }
            d.restore();
            d.strokeRoundRect(
                    HubView.RIGHT + .5f,
                    174.5f,
                    309,
                    625,
                    22,
                    1.2f,
                    HubView.withAlpha(ed.accent(), .58f));
        } else {
            d.literalColors(previousColors);
            ui.glass(HubView.RIGHT, 174, 310, 626, 22, 0xecffffff, 0xabffffff);
            d.literalColors(true);
        }

        // Top row: header + status pill
        int headInk = limited ? ed.ink() : (dark ? 0xffdbe3f8 : 0xff4f5a73);
        String headerTitle =
                limited ? editionSubtitle(t, ed) + " · " + editionLabel(t, ed) : "佩戴预览";
        ui.text(ui.fit(headerTitle, 194, 12.5f, true), 940, 205, 12.5f, headInk, true);
        if (limited) {
            String st = worn ? "✓ 已佩戴" : "◉ 仅预览";
            d.roundRect(
                    1144,
                    188,
                    70,
                    24,
                    12,
                    worn ? HubView.withAlpha(ed.accent(), .25f) : 0x20ffffff);
            d.strokeRoundRect(1144.5f, 188.5f, 69, 23, 12, 1, HubView.withAlpha(ed.accent(), .55f));
            ui.textCenter(st, 1179, 203.5f, 10, worn ? ed.accent() : ed.sub(), true);
        } else {
            d.literalColors(previousColors);
            ui.titleStatus(worn ? "✓ 已佩戴" : "◉ 仅预览", 1144, 188, worn);
            d.literalColors(true);
        }

        // Compact preview stage (height 194px — keeps entire aside comfortably inside 626px)
        float stageY = 222, stageH = 194;
        if (limited) {
            d.roundRect(940, stageY, 274, stageH, 16, 0x420a0d16);
            d.strokeRoundRect(
                    940.5f,
                    stageY + .5f,
                    273,
                    stageH - 1,
                    16,
                    1,
                    HubView.withAlpha(ed.accent(), .36f));
            d.strokeRoundRect(
                    948, stageY + 8, 258, stageH - 16, 10, 1, HubView.withAlpha(ed.accent(), .16f));
        } else {
            d.boxShadow(
                    940,
                    stageY,
                    274,
                    stageH,
                    16,
                    0,
                    4,
                    12,
                    0,
                    ui.a(dark ? 0x2e0b142f : 0x108f85ad));
            d.linearGradientRoundRect(
                    940,
                    stageY,
                    274,
                    stageH,
                    16,
                    135,
                    new int[] {
                        ui.a(dark ? HubView.mix(t.color(), 0xff263349, .77f) : t.light()),
                        ui.a(dark ? 0x99423a5c : 0xb0e8e3ff)
                    },
                    new float[] {0, 1});
            d.strokeRoundRect(
                    940.5f,
                    stageY + .5f,
                    273,
                    stageH - 1,
                    16,
                    1,
                    ui.a(dark ? 0x2ec5d6f4 : 0xffffffff));
            d.strokeRoundRect(
                    948, stageY + 8, 258, stageH - 16, 10, 1, ui.a(dark ? 0x16d3e3ff : 0x8cffffff));
        }
        // Overhead frameless title + player name + 3D head
        if (limited) {
            drawCeremonialTitleText(t, 1077, stageY + 42, 20, true, 236);
        } else {
            d.literalColors(previousColors);
            ui.titleLabel(t, 1077, stageY + 42, 20, 1.8f, true, false);
            d.literalColors(true);
        }
        String previewPlayer = ui.fit(ui.playerName, 230, 12.5f, true);
        float ppw = d.textWidthTracked(previewPlayer, 12.5f, 500, .5f, false);
        d.textTracked(
                previewPlayer,
                1077 - ppw * .5f,
                stageY + 66,
                12.5f,
                limited ? ed.sub() : (dark ? 0xffa7b6d6 : 0xff62718f),
                500,
                .5f,
                false);
        d.oval(
                1012,
                stageY + 136,
                130,
                34,
                limited ? 0x45000000 : ui.a(dark ? 0x21adbed5 : 0x9cf6f8ff));
        if (ui.opacity > .04f) HubHead.draw(d, 1053, stageY + 94, 48, -23);
        ui.textCenter(
                "头顶无框 · 游戏内效果示意",
                1077,
                stageY + 180,
                9.5f,
                limited ? HubView.withAlpha(ed.sub(), .82f) : (dark ? 0xff93a0be : 0xff7d87a1),
                false);

        // Title info + edition tag
        float infoY = stageY + stageH + 16;
        if (limited) {
            HubCollectionArt.drawBadgeIcon(d, t.icon(), 940, infoY, 17, ed.accent());
            float titleDrawnW = drawCeremonialTitleText(t, 964, infoY + 14, 15, false, 166);
            String tag = editionTag(t, ed);
            float tw = d.textWidth(tag, 9.5f, true) + 12;
            float tx = 964 + titleDrawnW + 8;
            if (tx + tw <= 1214) {
                d.roundRect(tx, infoY + 1, tw, 17, 8.5f, ed.accent());
                ui.text(tag, tx + 6, infoY + 13, 9.5f, 0xff1e1612, true);
            }
        } else {
            d.literalColors(previousColors);
            HubCollectionArt.drawBadgeIcon(
                    d,
                    t.icon(),
                    940,
                    infoY,
                    17,
                    dark
                            ? HubView.mix(t.color(), 0xfff4f7ff, .42f)
                            : HubView.mix(t.color(), HubView.INK, .55f));
            ui.titleLabel(t, 964, infoY + 14, 14.5f, 0, false, false);
            d.literalColors(true);
        }
        ui.hit("full-title", "查看称号全文", 940, infoY - 4, 274, 26, () -> ui.openOverlay("title-name"));

        // Description (up to 2 lines)
        List<String> descLines = ui.trackedLines(t.description(), 274, 11.5f, 0, 400, false);
        int dl = Math.min(2, descLines.size());
        int descCol = limited ? ed.sub() : (dark ? 0xffb2bdd8 : 0xff748098);
        for (int i = 0; i < dl; i++) {
            ui.text(descLines.get(i), 940, infoY + 38 + i * 19, 11.5f, descCol, false);
        }

        // Acquisition box
        float acqY = infoY + 48 + dl * 19;
        float acqH = 66;
        if (limited) {
            d.roundRect(940, acqY, 274, acqH, 10, 0x4f0c0e16);
            d.strokeRoundRect(
                    940.5f, acqY + .5f, 273, acqH - 1, 10, 1, HubView.withAlpha(ed.accent(), .32f));
        } else {
            d.literalColors(previousColors);
            ui.glass(940, acqY, 274, acqH, 10, 0xfff7f7fc, 0xfff7f7fc);
            d.literalColors(true);
        }
        int acqSub = limited ? ed.sub() : (dark ? 0xff9aa5c0 : 0xff8990a5);
        int acqInk = limited ? ed.ink() : (dark ? 0xffd5def4 : 0xff6d7890);
        ui.icon("gift", 952, acqY + 11, 12.5f, acqSub);
        ui.text(t.owned() ? "获得方式" : "解锁条件", 971, acqY + 21.5f, 10, acqSub, false);
        List<String> cLines = ui.trackedLines(t.condition(), 250, 11, 0, 400, false);
        for (int i = 0; i < Math.min(2, cLines.size()); i++) {
            ui.text(cLines.get(i), 952, acqY + 41 + i * 16, 11, acqInk, false);
        }

        // Single-line provenance strip: No.00X · YYYY/MM/DD · N 位旅人珍藏
        float metaY = acqY + acqH + 17;
        StringBuilder meta = new StringBuilder();
        if (t.owned() && t.serial() > 0) meta.append(formatSerial(t.serial())).append(" · ");
        if (t.owned()) meta.append(ui.titleDate(t)).append(" 入藏");
        if (t.holders() > 0) {
            if (!meta.isEmpty()) meta.append(" · ");
            meta.append(t.holders()).append(" 位旅人珍藏");
        }
        if (!meta.isEmpty()) {
            ui.icon("calendar-days", 940, metaY - 10, 12, acqSub);
            ui.text(ui.fit(meta.toString(), 256, 10, false), 958, metaY, 10, acqSub, false);
        }

        // Equip button
        float btnY = 696;
        String equipText =
                ui.pendingModules.contains("titles")
                        ? "等待服务器确认…"
                        : !t.owned() ? "尚未获得" : worn ? "✓ 已佩戴 · 点击摘下" : "佩戴这个称号  →";
        boolean equipEnabled =
                t.owned() && !ui.pendingModules.contains("titles") && catalogueComplete;
        if (limited) {
            boolean hover = equipEnabled && ui.inside(940, btnY, 274, 36);
            int bg =
                    !t.owned()
                            ? 0x26ffffff
                            : worn
                                    ? (hover ? 0x36ffffff : 0x24ffffff)
                                    : (hover ? 0xffffffff : ed.ink());
            int fg = !t.owned() ? HubView.withAlpha(ed.ink(), .55f) : worn ? ed.ink() : 0xff1e1a18;
            d.roundRect(940, btnY, 274, 36, 11, bg);
            d.strokeRoundRect(940.5f, btnY + .5f, 273, 35, 11, 1, ed.accent());
            ui.textCenter(equipText, 1077, btnY + 22, 12, fg, true);
            if (equipEnabled)
                ui.hit("equip", equipText, 940, btnY, 274, 36, () -> equipTitle(selected));
        } else {
            d.literalColors(previousColors);
            ui.button(
                    "equip",
                    equipText,
                    940,
                    btnY,
                    274,
                    36,
                    !worn && t.owned(),
                    equipEnabled,
                    () -> equipTitle(selected));
            d.literalColors(true);
        }

        // Compact 2-pill toggle strip on 1 row (游戏中展示 + 公开称号库 [+ settings icon when live])
        float stripY = 744;
        float stripH = 38;
        float settingsGap = live ? 34 : 0;
        float pillW = (274 - 8 - settingsGap) / 2f;
        drawClassicTogglePill(
                "visibility",
                live ? "展示称号" : "游戏中展示",
                visible ? "eye" : "eye-off",
                940,
                stripY,
                pillW,
                stripH,
                privacyKnown() && visible,
                canChangeVisibility(),
                limited,
                ed,
                dark,
                this::changeVisibility);
        drawClassicTogglePill(
                "public-collection",
                live ? "公开库" : "公开称号库",
                "users",
                940 + pillW + 8,
                stripY,
                pillW,
                stripH,
                ui.publicCollectionVisible,
                !live || (ui.ready("titles") && !ui.pendingModules.contains("titles")),
                limited,
                ed,
                dark,
                this::togglePublicCollection);
        if (live) {
            float sx = 940 + 274 - 28;
            boolean sHover =
                    !ui.pendingModules.contains("titles") && ui.inside(sx, stripY + 4, 28, 30);
            d.roundRect(
                    sx,
                    stripY + 4,
                    28,
                    30,
                    9,
                    limited
                            ? (sHover ? 0x36ffffff : 0x1fffffff)
                            : (dark
                                    ? (sHover ? 0x383a4763 : 0x243a4763)
                                    : (sHover ? 0xffeef0fa : 0xccf7f8fe)));
            ui.icon(
                    "settings",
                    sx + 7,
                    stripY + 12,
                    14,
                    limited ? ed.ink() : (dark ? 0xffb7c4e0 : 0xff65718b));
            if (!ui.pendingModules.contains("titles"))
                ui.hit(
                        "display-settings",
                        "称号展示位置",
                        sx,
                        stripY + 4,
                        28,
                        30,
                        () -> ui.openOverlay("title-display"));
        }
        d.literalColors(previousColors);
    }

    private void drawClassicTogglePill(
            String id,
            String label,
            String icon,
            float x,
            float y,
            float w,
            float h,
            boolean checked,
            boolean enabled,
            boolean limited,
            EditionStyle ed,
            boolean dark,
            Runnable action) {
        HubDraw d = ui.d;
        boolean hover = enabled && ui.inside(x, y, w, h);
        int bg =
                limited
                        ? (hover ? 0x38ffffff : 0x21ffffff)
                        : (dark
                                ? (hover ? 0x453d4b69 : 0x2e2e3952)
                                : (hover ? 0xffffffff : 0xc8f7f8fe));
        int brd =
                limited
                        ? HubView.withAlpha(ed.accent(), checked ? .58f : .26f)
                        : (dark ? 0x30c8d7f7 : 0xe0e4e8f4);
        int ink = limited ? ed.ink() : (dark ? 0xffdbe3f8 : 0xff49546e);
        if (!enabled) ink = HubView.withAlpha(ink, .45f);
        d.roundRect(x, y, w, h, 11, bg);
        d.strokeRoundRect(x + .5f, y + .5f, w - 1, h - 1, 11, 1, brd);
        ui.icon(
                icon,
                x + 8,
                y + 12.5f,
                13,
                checked ? (limited ? ed.accent() : HubView.PURPLE) : ink);
        float sw = 22, sh = 13, sx = x + w - sw - 7, sy = y + (h - sh) / 2f;
        float textAvail = Math.max(24f, sx - (x + 25) - 4f);
        ui.text(ui.fit(label, textAvail, 10.2f, false), x + 25, y + 22.8f, 10.2f, ink, false);
        int track =
                checked
                        ? (limited ? ed.accent() : HubView.PURPLE)
                        : (limited ? 0x40ffffff : (dark ? 0x4d7e8cab : 0xffcfd5e4));
        d.roundRect(sx, sy, sw, sh, sh / 2f, track);
        d.circle(
                checked ? sx + sw - 6.5f : sx + 6.5f,
                sy + 6.5f,
                4.5f,
                limited && checked ? 0xff1e1a18 : 0xffffffff);
        if (enabled) ui.hit(id, label, x, y, w, h, action);
    }

    /**
     * Paints ceremonial title text on dark lacquer/glacier/indigo cards with live glyphs or
     * gradient.
     */
    private float drawCeremonialTitleText(
            HubData.Title t, float x, float baseline, float size, boolean center, float maxWidth) {
        if (ui.live() && !t.glyphs().isEmpty()) {
            return ui.titleLabel(t, x, baseline, size, 1.2f, center, false, maxWidth, true, 700);
        }
        String label = ui.fitTracked(t.name(), maxWidth, size, 1.0f, 700, true);
        float tw = ui.d.textWidthTracked(label, size, 700, 1.0f, true);
        float drawX = center ? x - tw / 2f : x;
        int[] grad =
                switch (t.edition()) {
                    case "vermilion" -> new int[] {0xffffe19c, 0xffffa668};
                    case "frost" -> new int[] {0xfff2fbff, 0xff9edbff};
                    default -> new int[] {0xfffbe4a4, 0xffe2ba62};
                };
        ui.d.textGradient(
                label, drawX, baseline, size, 700, 1.0f, 95, grad, new float[] {0, 1}, true);
        return tw;
    }

    private boolean handleSearchKey(int keyCode, int modifiers, String focused) {
        if (!"search".equals(focused)) return false;
        if ((keyCode == 259 || keyCode == 261) && searchSelectAll) {
            query = "";
            searchCaret = 0;
            searchSelectAll = false;
            ui.titleScroll = 0;
            return true;
        }
        if (keyCode == 259 && searchCaret > 0) {
            int at = query.offsetByCodePoints(searchCaret, -1);
            query = query.substring(0, at) + query.substring(searchCaret);
            searchCaret = at;
            ui.titleScroll = 0;
            return true;
        }
        if (keyCode == 261 && searchCaret < query.length()) {
            int end = query.offsetByCodePoints(searchCaret, 1);
            query = query.substring(0, searchCaret) + query.substring(end);
            ui.titleScroll = 0;
            return true;
        }
        if (keyCode == 263) {
            searchCaret =
                    searchSelectAll
                            ? 0
                            : searchCaret > 0 ? query.offsetByCodePoints(searchCaret, -1) : 0;
            searchSelectAll = false;
            return true;
        }
        if (keyCode == 262) {
            searchCaret =
                    searchSelectAll
                            ? query.length()
                            : searchCaret < query.length()
                                    ? query.offsetByCodePoints(searchCaret, 1)
                                    : query.length();
            searchSelectAll = false;
            return true;
        }
        if (keyCode == 268) {
            searchCaret = 0;
            searchSelectAll = false;
            return true;
        }
        if (keyCode == 269) {
            searchCaret = query.length();
            searchSelectAll = false;
            return true;
        }
        if (keyCode == 65 && (modifiers & 2) != 0) {
            searchSelectAll = true;
            searchCaret = query.length();
            return true;
        }
        return keyCode == 259
                || keyCode == 261
                || keyCode == 263
                || keyCode == 262
                || keyCode == 268
                || keyCode == 269;
    }

    private void pasteSearchText(String value) {
        int available = 60 - (searchSelectAll ? 0 : query.length());
        StringBuilder sanitized = new StringBuilder();
        value.codePoints()
                .filter(codePoint -> !Character.isISOControl(codePoint) && codePoint != 0x7f)
                .forEach(
                        codePoint -> {
                            if (sanitized.length() + Character.charCount(codePoint) <= available)
                                sanitized.appendCodePoint(codePoint);
                        });
        if (sanitized.isEmpty()) return;
        if (searchSelectAll) {
            query = "";
            searchCaret = 0;
            searchSelectAll = false;
        }
        query = query.substring(0, searchCaret) + sanitized + query.substring(searchCaret);
        searchCaret += sanitized.length();
        ui.titleScroll = 0;
    }
}
