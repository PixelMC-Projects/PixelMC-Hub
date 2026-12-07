/* SPDX-License-Identifier: Apache-2.0 */
package com.pixelmc.hub.client.ui;

import com.pixelmc.hub.client.render.HubDraw;

import io.github.humbleui.skija.*;
import io.github.humbleui.types.RRect;
import io.github.humbleui.types.Rect;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Pure Skija GPU renderer and interactive spring-physics state machine for the Chinese Xuan-paper
 * fortune-slip reveal ritual (DailyFortunes 1.0.0 + PixelMC-Hub, V3).
 *
 * <p>Composites dedicated light Xuan-paper and indigo-gold dark Xuan-paper illustrations, tiered
 * gilded/plain slips, seamless crimson-gold brocade sash with edge-wrapped swallowtail retraction,
 * sculpted 3D molten wax seal, and pure neutral sumi-e ink-mist aura. Deliberately free of
 * Minecraft classes so headless GPU checks can verify every stage.
 */
public final class HubFortuneRevealArt {
    public static final float LOGICAL_W = 1260f;
    public static final float LOGICAL_H = 850f;

    private static final String IMG_ENVELOPE_LIGHT = "images/fortune/envelope.png";
    private static final String IMG_ENVELOPE_DARK = "images/fortune/envelope-dark.png";
    private static final String IMG_SCROLL_LIGHT_GILDED = "images/fortune/scroll-gilded.png";
    private static final String IMG_SCROLL_LIGHT_PLAIN = "images/fortune/scroll-plain.png";
    private static final String IMG_SCROLL_DARK_GILDED = "images/fortune/scroll-dark-gilded.png";
    private static final String IMG_SCROLL_DARK_PLAIN = "images/fortune/scroll-dark-plain.png";
    private static final String IMG_RIBBON = "images/fortune/ribbon.png";
    private static final String IMG_WAX_SEAL = "images/fortune/wax-seal.png";
    private static final String IMG_INK_AURA = "images/fortune/ink-aura.png";

    private static final SamplingMode SMOOTH =
            new FilterMipmap(FilterMode.LINEAR, MipmapMode.LINEAR);

    // Restrained V3 viewport proportions inside 1260x850 logical canvas (exact natural aspect
    // ratios of every V3 illustration: zero horizontal/vertical distortion).
    private static final float ENV_H = 496f;
    private static final float ENV_W_LIGHT = ENV_H * (610f / 1024f); // 295.47
    private static final float ENV_W_DARK = ENV_H * (548f / 1036f); // 262.36

    private static final float SCROLL_H = 564f;
    private static final float SCROLL_W_LIGHT_GILDED = SCROLL_H * (695f / 1060f); // 369.79
    private static final float SCROLL_W_LIGHT_PLAIN = SCROLL_H * (687f / 1060f); // 365.54
    private static final float SCROLL_W_DARK_GILDED = SCROLL_H * (717f / 1141f); // 354.41
    private static final float SCROLL_W_DARK_PLAIN = SCROLL_H * (720f / 1093f); // 371.53

    // Stone seal impact timestamp during REVEALED phase (after title finishes ink-reveal)
    private static final float STAMP_IMPACT_SEC = 0.58f;

    public record Fortune(
            int id,
            String title,
            String grade,
            List<String> poem,
            String interpretation,
            String date,
            String owner,
            String style) {
        public Fortune {
            title = title == null || title.isBlank() ? "今日一签" : title.trim();
            grade = grade == null || grade.isBlank() ? "中平签" : grade.trim();
            poem = poem == null ? List.of() : List.copyOf(poem);
            interpretation = interpretation == null ? "" : interpretation.trim();
            date = date == null ? "" : date.trim();
            owner = owner == null ? "" : owner.trim();
            style = style == null || style.isBlank() ? "none" : style.trim();
        }
    }

    public enum SoundCue {
        TENSION,
        UNSEAL,
        STAMP
    }

    public enum Action {
        NONE,
        CLOSE,
        OPEN_CALENDAR
    }

    public record ButtonRect(String id, String label, float x, float y, float w, float h) {
        public boolean contains(float px, float py) {
            return px >= x && px <= x + w && py >= y && py <= y + h;
        }
    }

    public record Palette(
            String tierKey,
            String tierSubtitle,
            int accent,
            int darkAccent,
            int sealBg,
            int sealInk,
            float auraR,
            float auraG,
            float auraB,
            float auraStrength,
            int moteColorA,
            int moteColorB,
            int moteCount,
            boolean prestige) {}

    private static final class Mote {
        float x, y, vx, vy, w, h, angle, vAngle, life, maxLife, phase;
        int color;
        boolean foil; // true = organic fluttering gold-leaf fleck, false = faint ink/wax dust
    }

    public static final class State {
        public enum Phase {
            SEALED,
            AUTO_UNSEALING,
            REVEALED
        }

        private Fortune fortune;
        private boolean dark;
        private boolean reducedMotion;
        private boolean previewMode;
        private Phase phase = Phase.SEALED;
        private long openedAtNs;
        private long lastFrameNs;
        private long autoStartNs;
        private long revealedAtNs;

        private boolean dragging;
        private float dragStartX, dragStartY;
        private float dragProgress;
        private float visualDrag;
        private float dragDir = 1f;
        private float tiltX, tiltY;
        private final HubMotion.Spring dragSpring = new HubMotion.Spring(0f);
        private final HubMotion.Spring sealHoverSpring = new HubMotion.Spring(0f);
        private final HubMotion.Spring stampSettleSpring = new HubMotion.Spring(0f);

        private boolean tensionPlayed;
        private boolean crackFleckSpawned;
        private boolean stampPlayed;
        private final List<SoundCue> pendingSounds = new ArrayList<>();
        private final List<Mote> motes = new ArrayList<>();
        private final List<ButtonRect> buttons = new ArrayList<>();
        private final Random rng = new Random(20261206L);
        private float lastMouseX = LOGICAL_W / 2f;
        private float lastMouseY = LOGICAL_H / 2f;
        private String hoveredButton = "";

        public State(Fortune fortune, boolean dark, boolean reducedMotion, boolean previewMode) {
            this.fortune = fortune;
            this.dark = dark;
            this.reducedMotion = reducedMotion;
            this.previewMode = previewMode;
            reset(fortune, System.nanoTime());
        }

        public void reset(Fortune next, long nowNs) {
            this.fortune = next;
            this.phase = Phase.SEALED;
            this.openedAtNs = nowNs;
            this.lastFrameNs = nowNs;
            this.autoStartNs = 0;
            this.revealedAtNs = 0;
            this.dragging = false;
            this.dragProgress = 0f;
            this.visualDrag = 0f;
            this.dragDir = 1f;
            this.dragSpring.snap(0f);
            this.sealHoverSpring.snap(0f);
            this.stampSettleSpring.snap(0f);
            this.tensionPlayed = false;
            this.crackFleckSpawned = false;
            this.stampPlayed = false;
            this.motes.clear();
            this.pendingSounds.clear();
            this.rng.setSeed(nowNs ^ (next.title().hashCode() * 31L + next.id()));
            seedAmbientSealedMotes();
        }

        public Fortune fortune() {
            return fortune;
        }

        public boolean dark() {
            return dark;
        }

        public void setDark(boolean value) {
            this.dark = value;
        }

        public boolean reducedMotion() {
            return reducedMotion;
        }

        public void setReducedMotion(boolean value) {
            this.reducedMotion = value;
        }

        public boolean previewMode() {
            return previewMode;
        }

        public Phase phase() {
            return phase;
        }

        public float visualDrag() {
            return visualDrag;
        }

        public boolean pointerInteractive() {
            return dragging || !hoveredButton.isEmpty() || isOverSealZone(lastMouseX, lastMouseY);
        }

        public List<SoundCue> drainSounds() {
            if (pendingSounds.isEmpty()) return List.of();
            var copy = List.copyOf(pendingSounds);
            pendingSounds.clear();
            return copy;
        }

        public void pointerMove(float lx, float ly) {
            lastMouseX = lx;
            lastMouseY = ly;
            updateHover(lx, ly);
        }

        public boolean pointerDown(float lx, float ly, long nowNs) {
            lastMouseX = lx;
            lastMouseY = ly;
            updateHover(lx, ly);
            if (!hoveredButton.isEmpty()) return true;
            if (phase == Phase.SEALED && isOverEnvelope(lx, ly)) {
                dragging = true;
                dragStartX = lx;
                dragStartY = ly;
                return true;
            }
            return false;
        }

        public void pointerDrag(float lx, float ly, long nowNs) {
            lastMouseX = lx;
            lastMouseY = ly;
            if (!dragging || phase != Phase.SEALED) return;
            float dx = lx - dragStartX;
            float dy = dragStartY - ly;
            if (Math.abs(dx) > 6f) {
                dragDir = dx >= 0f ? 1f : -1f;
            }
            float travel = Math.max(Math.abs(dx), dy * 0.9f);
            float raw = clamp(travel / 185f, 0f, 1.05f);
            // Tactile wax-seal stiction: gentle resistance in the first 18%, then silky glide
            float prev = dragProgress;
            dragProgress =
                    raw < 0.18f ? raw * 0.72f : clamp(0.1296f + (raw - 0.18f) * 1.06f, 0f, 1.05f);
            if (!tensionPlayed && dragProgress >= 0.16f) {
                tensionPlayed = true;
                pendingSounds.add(SoundCue.TENSION);
            }
            if (!crackFleckSpawned && dragProgress >= 0.14f) {
                crackFleckSpawned = true;
                spawnWaxCrackFlecks();
            }
            if (dragProgress > prev + 0.03f) {
                spawnSeamFoil(1);
            }
            if (dragProgress >= 0.94f) {
                dragging = false;
                triggerReveal(nowNs);
            }
        }

        public Action pointerUp(float lx, float ly, long nowNs) {
            lastMouseX = lx;
            lastMouseY = ly;
            updateHover(lx, ly);
            if (dragging) {
                dragging = false;
                float moved = (float) Math.hypot(lx - dragStartX, ly - dragStartY);
                if (dragProgress >= 0.50f) {
                    triggerReveal(nowNs);
                } else if (moved < 12f && isOverSealZone(lx, ly)) {
                    startAutoUnseal(nowNs);
                } else {
                    dragProgress = 0f;
                    tensionPlayed = false;
                    crackFleckSpawned = false;
                }
                return Action.NONE;
            }
            if (phase == Phase.REVEALED) {
                // Click anywhere outside the scroll closes naturally once unfold has settled
                if (revealSeconds(nowNs) > 0.70f && !isOverRevealedScroll(lx, ly)) {
                    if (!previewMode || ly < LOGICAL_H - 64f) return Action.CLOSE;
                }
            }
            return Action.NONE;
        }

        public String previewButtonAt(float lx, float ly) {
            for (ButtonRect b : buttons) {
                if (b.id().startsWith("preview:") && b.contains(lx, ly)) return b.id();
            }
            return "";
        }

        public void triggerQuickUnseal(long nowNs) {
            if (phase == Phase.SEALED) startAutoUnseal(nowNs);
        }

        public void jumpToRevealedForTest(long nowNs, long elapsedRevealNs) {
            phase = Phase.REVEALED;
            visualDrag = 1f;
            dragProgress = 1f;
            dragSpring.snap(1f);
            sealHoverSpring.snap(0f);
            stampSettleSpring.snap(0f);
            revealedAtNs = nowNs - elapsedRevealNs;
            lastFrameNs = nowNs;
            stampPlayed = elapsedRevealNs >= (long) (STAMP_IMPACT_SEC * 1_000_000_000L);
            motes.clear();
            spawnRevealDriftMotes();
            stepMotes(elapsedRevealNs / 1_000_000_000f);
        }

        private void startAutoUnseal(long nowNs) {
            if (reducedMotion) {
                triggerReveal(nowNs);
                return;
            }
            phase = Phase.AUTO_UNSEALING;
            autoStartNs = nowNs;
            dragDir = 1f;
            if (!tensionPlayed) {
                tensionPlayed = true;
                pendingSounds.add(SoundCue.TENSION);
            }
            if (!crackFleckSpawned) {
                crackFleckSpawned = true;
                spawnWaxCrackFlecks();
            }
        }

        private void triggerReveal(long nowNs) {
            if (phase == Phase.REVEALED) return;
            phase = Phase.REVEALED;
            visualDrag = 1f;
            dragProgress = 1f;
            dragSpring.snap(1f);
            revealedAtNs = nowNs;
            stampPlayed = false;
            stampSettleSpring.snap(0f);
            pendingSounds.add(SoundCue.UNSEAL);
            spawnRevealDriftMotes();
        }

        float revealSeconds(long nowNs) {
            if (phase != Phase.REVEALED) return 0f;
            return Math.max(0f, (nowNs - revealedAtNs) / 1_000_000_000f);
        }

        void step(long nowNs) {
            float dt = clamp((nowNs - lastFrameNs) / 1_000_000_000f, 0.001f, 0.05f);
            lastFrameNs = nowNs;

            float targetTiltX =
                    reducedMotion ? 0f : clamp((lastMouseX - LOGICAL_W / 2f) / 460f, -1f, 1f);
            float targetTiltY =
                    reducedMotion ? 0f : clamp((lastMouseY - LOGICAL_H / 2f) / 420f, -1f, 1f);
            float lerp = 1f - (float) Math.exp(-9.0f * dt);
            tiltX += (targetTiltX - tiltX) * lerp;
            tiltY += (targetTiltY - tiltY) * lerp;

            boolean hoveringSeal =
                    phase == Phase.SEALED && !dragging && isOverSealZone(lastMouseX, lastMouseY);
            if (reducedMotion) {
                sealHoverSpring.snap(hoveringSeal ? 1f : 0f);
            } else {
                sealHoverSpring.drive(hoveringSeal ? 1f : 0f, 210f, 22f, dt);
            }

            if (phase == Phase.SEALED) {
                if (reducedMotion) {
                    dragSpring.snap(dragProgress);
                } else if (dragging) {
                    dragSpring.drive(dragProgress, 480f, 34f, dt);
                } else {
                    // Elastic spring snap-back when released below threshold
                    dragSpring.drive(0f, 220f, 20f, dt);
                }
                visualDrag = clamp(dragSpring.value, 0f, 1f);
            } else if (phase == Phase.AUTO_UNSEALING) {
                float p = clamp((nowNs - autoStartNs) / 400_000_000f, 0f, 1f);
                visualDrag = HubMotion.bezier(p, .28f, .05f, .20f, 1f);
                dragSpring.snap(visualDrag);
                if (rng.nextFloat() < 0.28f) spawnSeamFoil(1);
                if (p >= 1f) triggerReveal(nowNs);
            } else if (phase == Phase.REVEALED) {
                float rev = revealSeconds(nowNs);
                Palette pal = palette(fortune.grade());
                if (!stampPlayed && rev >= STAMP_IMPACT_SEC) {
                    stampPlayed = true;
                    pendingSounds.add(SoundCue.STAMP);
                    if (!reducedMotion) {
                        // Weighty single vertical desk-press impulse (replaces harsh high-freq
                        // jitter)
                        stampSettleSpring.velocity = pal.prestige() ? 42f : 32f;
                        spawnStampImpactFlecks(pal);
                    }
                }
                if (reducedMotion) {
                    stampSettleSpring.snap(0f);
                } else {
                    stampSettleSpring.drive(0f, 320f, 22f, dt);
                }
                if (!reducedMotion
                        && motes.size() < pal.moteCount()
                        && rng.nextFloat() < dt * (pal.prestige() ? 4.8f : 2.2f)) {
                    spawnAmbientRevealedMote(pal);
                }
            }
            stepMotes(dt);
        }

        private void stepMotes(float dt) {
            for (int i = motes.size() - 1; i >= 0; i--) {
                Mote m = motes.get(i);
                m.life += dt;
                if (m.life >= m.maxLife) {
                    motes.remove(i);
                    continue;
                }
                m.x += m.vx * dt;
                m.y += m.vy * dt;
                m.vx *= (float) Math.pow(0.42f, dt);
                m.vy *= (float) Math.pow(0.48f, dt);
                m.vy -= (m.foil ? 6.5f : 9.5f) * dt;
                m.angle += m.vAngle * dt;
            }
        }

        private void seedAmbientSealedMotes() {
            if (reducedMotion) return;
            Palette pal = palette(fortune.grade());
            for (int i = 0; i < 6; i++) {
                Mote m = new Mote();
                m.x = LOGICAL_W / 2f + (rng.nextFloat() - 0.5f) * 380f;
                m.y = envelopeCenterY() + (rng.nextFloat() - 0.5f) * 440f;
                m.vx = (rng.nextFloat() - 0.5f) * 9f;
                m.vy = -4f - rng.nextFloat() * 8f;
                m.w = 1.9f + rng.nextFloat() * 2.4f;
                m.h = 1.0f + rng.nextFloat() * 1.4f;
                m.angle = rng.nextFloat() * 360f;
                m.vAngle = (rng.nextFloat() - 0.5f) * 38f;
                m.life = rng.nextFloat() * 2f;
                m.maxLife = 4.8f + rng.nextFloat() * 3.2f;
                m.phase = rng.nextFloat() * 6.28f;
                m.color = i % 2 == 0 ? 0xffe4c57b : pal.moteColorA();
                m.foil = i % 2 == 0;
                motes.add(m);
            }
        }

        private void spawnWaxCrackFlecks() {
            if (reducedMotion) return;
            float cx = LOGICAL_W / 2f;
            float cy = envelopeBandCenterY();
            for (int i = 0; i < 4; i++) {
                Mote m = new Mote();
                double theta = (Math.PI * 2.0 * i / 4.0) + (rng.nextDouble() - 0.5) * 0.6;
                float speed = 34f + rng.nextFloat() * 44f;
                m.x = cx + (float) Math.cos(theta) * 14f;
                m.y = cy + (float) Math.sin(theta) * 12f;
                m.vx = (float) Math.cos(theta) * speed + dragDir * 16f;
                m.vy = (float) Math.sin(theta) * speed - 14f;
                m.w = 2.0f + rng.nextFloat() * 2.2f;
                m.h = 1.4f + rng.nextFloat() * 1.4f;
                m.angle = rng.nextFloat() * 360f;
                m.vAngle = (rng.nextFloat() - 0.5f) * 180f;
                m.life = 0f;
                m.maxLife = 0.65f + rng.nextFloat() * 0.45f;
                m.phase = rng.nextFloat() * 6.28f;
                m.color = i < 2 ? 0xffb83227 : 0xffe6c274; // subtle cinnabar wax + gold dust
                m.foil = i >= 2;
                motes.add(m);
            }
        }

        private void spawnSeamFoil(int count) {
            if (reducedMotion) return;
            Palette pal = palette(fortune.grade());
            float cx = LOGICAL_W / 2f;
            float cy = envelopeBandCenterY();
            float halfW = envelopeWidth(dark) * 0.5f;
            for (int i = 0; i < count; i++) {
                Mote m = new Mote();
                float edge =
                        (rng.nextBoolean() ? 1f : -1f) * (halfW * (0.35f + 0.55f * visualDrag));
                m.x = cx + edge;
                m.y = cy + (rng.nextFloat() - 0.5f) * 16f;
                m.vx = Math.signum(edge) * (24f + rng.nextFloat() * 36f);
                m.vy = (rng.nextFloat() - 0.5f) * 42f - 14f;
                m.w = 2.1f + rng.nextFloat() * 2.8f;
                m.h = 1.1f + rng.nextFloat() * 1.6f;
                m.angle = rng.nextFloat() * 360f;
                m.vAngle = (rng.nextFloat() - 0.5f) * 120f;
                m.life = 0f;
                m.maxLife = 0.75f + rng.nextFloat() * 0.75f;
                m.phase = rng.nextFloat() * 6.28f;
                m.color = rng.nextFloat() < 0.75f ? pal.moteColorA() : pal.moteColorB();
                m.foil = rng.nextFloat() < 0.8f;
                motes.add(m);
            }
        }

        private void spawnRevealDriftMotes() {
            if (reducedMotion) return;
            Palette pal = palette(fortune.grade());
            float cx = LOGICAL_W / 2f;
            float cy = scrollCenterY();
            int total = pal.moteCount();
            for (int i = 0; i < total; i++) {
                Mote m = new Mote();
                double theta = (Math.PI * 2.0 * i / total) + (rng.nextDouble() - 0.5) * 0.35;
                float speed = (pal.prestige() ? 92f : 60f) + rng.nextFloat() * 115f;
                m.x = cx + (float) Math.cos(theta) * (62f + rng.nextFloat() * 96f);
                m.y = cy + (float) Math.sin(theta) * (84f + rng.nextFloat() * 118f);
                m.vx = (float) Math.cos(theta) * speed;
                m.vy = (float) Math.sin(theta) * speed - 20f;
                m.w = 2.1f + rng.nextFloat() * 3.6f;
                m.h = 1.0f + rng.nextFloat() * 1.9f;
                m.angle = rng.nextFloat() * 360f;
                m.vAngle = (rng.nextFloat() - 0.5f) * 110f;
                m.life = 0f;
                m.maxLife = 2.0f + rng.nextFloat() * 2.2f;
                m.phase = rng.nextFloat() * 6.28f;
                m.color = i % 3 == 0 ? pal.moteColorA() : pal.moteColorB();
                m.foil = i % 3 != 2;
                motes.add(m);
            }
        }

        private void spawnStampImpactFlecks(Palette pal) {
            float sw = scrollWidth(dark, pal.prestige());
            float sx = LOGICAL_W / 2f + sw * 0.362f - 38f;
            float sy = scrollCenterY() - SCROLL_H * 0.5f + SCROLL_H * 0.198f;
            for (int i = 0; i < 5; i++) {
                Mote m = new Mote();
                double theta = (Math.PI * 2.0 * i / 5.0) + rng.nextDouble() * 0.5;
                float speed = 32f + rng.nextFloat() * 38f;
                m.x = sx + (float) Math.cos(theta) * 20f;
                m.y = sy + (float) Math.sin(theta) * 12f;
                m.vx = (float) Math.cos(theta) * speed;
                m.vy = (float) Math.sin(theta) * speed - 12f;
                m.w = 2.0f + rng.nextFloat() * 2.4f;
                m.h = 1.1f + rng.nextFloat() * 1.5f;
                m.angle = rng.nextFloat() * 360f;
                m.vAngle = (rng.nextFloat() - 0.5f) * 130f;
                m.life = 0f;
                m.maxLife = 0.85f + rng.nextFloat() * 0.65f;
                m.phase = rng.nextFloat() * 6.28f;
                m.color = i % 2 == 0 ? pal.moteColorA() : pal.sealBg();
                m.foil = i % 2 == 0;
                motes.add(m);
            }
        }

        private void spawnAmbientRevealedMote(Palette pal) {
            Mote m = new Mote();
            m.x = LOGICAL_W / 2f + (rng.nextFloat() - 0.5f) * 480f;
            m.y = scrollCenterY() + 150f + rng.nextFloat() * 130f;
            m.vx = (rng.nextFloat() - 0.5f) * 14f;
            m.vy = -14f - rng.nextFloat() * 20f;
            m.w = 2.0f + rng.nextFloat() * 3.0f;
            m.h = 1.0f + rng.nextFloat() * 1.6f;
            m.angle = rng.nextFloat() * 360f;
            m.vAngle = (rng.nextFloat() - 0.5f) * 65f;
            m.life = 0f;
            m.maxLife = 3.2f + rng.nextFloat() * 2.4f;
            m.phase = rng.nextFloat() * 6.28f;
            m.color = rng.nextBoolean() ? pal.moteColorA() : pal.moteColorB();
            m.foil = rng.nextFloat() < 0.68f;
            motes.add(m);
        }

        private float envelopeCenterY() {
            return previewMode ? 402f : 415f;
        }

        private float envelopeBandCenterY() {
            float bandRatio = dark ? 0.590f : 0.654f;
            return envelopeCenterY() + (bandRatio - 0.5f) * ENV_H;
        }

        private float scrollCenterY() {
            return previewMode ? 402f : 418f;
        }

        private boolean isOverEnvelope(float lx, float ly) {
            float ew = envelopeWidth(dark);
            float x = (LOGICAL_W - ew) / 2f;
            float y = envelopeCenterY() - ENV_H / 2f;
            return lx >= x - 20f && lx <= x + ew + 20f && ly >= y - 14f && ly <= y + ENV_H + 14f;
        }

        private boolean isOverSealZone(float lx, float ly) {
            if (phase != Phase.SEALED) return false;
            float cx = LOGICAL_W / 2f;
            float cy = envelopeBandCenterY();
            float halfW = envelopeWidth(dark) * 0.52f;
            return Math.abs(lx - cx) <= halfW && Math.abs(ly - cy) <= 56f;
        }

        private boolean isOverRevealedScroll(float lx, float ly) {
            Palette pal = palette(fortune.grade());
            float sw = scrollWidth(dark, pal.prestige());
            float x = (LOGICAL_W - sw) / 2f;
            float y = scrollCenterY() - SCROLL_H / 2f;
            return lx >= x && lx <= x + sw && ly >= y && ly <= y + SCROLL_H;
        }

        private void updateHover(float lx, float ly) {
            hoveredButton = "";
            for (ButtonRect b : buttons) {
                if (b.contains(lx, ly)) {
                    hoveredButton = b.id();
                    return;
                }
            }
        }
    }

    private static float envelopeWidth(boolean dark) {
        return dark ? ENV_W_DARK : ENV_W_LIGHT;
    }

    private static float scrollWidth(boolean dark, boolean prestige) {
        if (dark) return prestige ? SCROLL_W_DARK_GILDED : SCROLL_W_DARK_PLAIN;
        return prestige ? SCROLL_W_LIGHT_GILDED : SCROLL_W_LIGHT_PLAIN;
    }

    public static Palette palette(String grade) {
        return switch (grade == null ? "" : grade) {
            case "上上签" ->
                    new Palette(
                            "supreme",
                            "天赐嘉瑞 · 大吉大利",
                            0xffa33827,
                            0xffe4c37b,
                            0xffad2b21,
                            0xfffbf2e0,
                            0.98f,
                            0.84f,
                            0.50f,
                            0.88f,
                            0xffe8c26b,
                            0xfff6e2ae,
                            22,
                            true);
            case "上吉签" ->
                    new Palette(
                            "auspicious",
                            "清风得意 · 顺遂安康",
                            0xff2f6f58,
                            0xff8bceb4,
                            0xff2d6d54,
                            0xfff5faf6,
                            0.46f,
                            0.88f,
                            0.74f,
                            0.76f,
                            0xff9ed6be,
                            0xffe6d096,
                            18,
                            true);
            case "中平签" ->
                    new Palette(
                            "calm",
                            "守常知足 · 静水流深",
                            0xff456680,
                            0xff9dbad4,
                            0xff486882,
                            0xfff4f8fc,
                            0.60f,
                            0.78f,
                            0.92f,
                            0.56f,
                            0xffb3cadc,
                            0xffd9e1e6,
                            11,
                            false);
            case "小凶签" ->
                    new Palette(
                            "caution",
                            "慎言缓行 · 逢险化夷",
                            0xff8e5a2b,
                            0xffd6a874,
                            0xff8c5126,
                            0xfffcf4ea,
                            0.88f,
                            0.68f,
                            0.45f,
                            0.52f,
                            0xffd6a674,
                            0xffe5ccab,
                            10,
                            false);
            default ->
                    new Palette(
                            "ominous",
                            "潜龙勿用 · 蓄势待时",
                            0xff832c31,
                            0xffd1888d,
                            0xff7f272d,
                            0xfffdf0ee,
                            0.84f,
                            0.45f,
                            0.49f,
                            0.54f,
                            0xffc97d7e,
                            0xffbfa9a4,
                            11,
                            false);
        };
    }

    public static void render(
            HubDraw d,
            State state,
            float viewportX,
            float viewportY,
            float viewportW,
            float viewportH,
            long nowNs) {
        state.step(nowNs);
        state.buttons.clear();
        Palette pal = palette(state.fortune.grade());
        float cx = LOGICAL_W / 2f;
        float cy = LOGICAL_H / 2f;

        boolean prevLiteral = d.literalColors(true);
        try {
            // Restrained warm/indigo ink-wash vignette over the live Minecraft world
            d.radialGradientRoundRect(
                    viewportX,
                    viewportY,
                    viewportW,
                    viewportH,
                    0,
                    cx,
                    cy,
                    viewportW * 0.65f,
                    viewportH * 0.72f,
                    new int[] {
                        state.dark ? 0x700b101b : 0x50121318, state.dark ? 0xd4060911 : 0xb0090b10
                    },
                    new float[] {0f, 1f});

            if (state.phase != State.Phase.REVEALED) {
                renderSealedStage(d, state, pal, nowNs);
                renderMotes(d, state, nowNs);
            } else {
                float rev = state.revealSeconds(nowNs);
                renderInkAuraBackdrop(d, state, pal, nowNs);

                // Stage 2: Overlapping extraction — retiring unsealed envelope settles gracefully
                // downward behind the emerging fortune slip (completely eliminates 1-frame jump
                // cut!)
                float retireDur = state.reducedMotion ? 0.24f : 0.36f;
                if (rev < retireDur) {
                    float rp = clamp(rev / retireDur, 0f, 1f);
                    float rease =
                            state.reducedMotion ? rp : HubMotion.bezier(rp, 0.40f, 0f, 0.20f, 1f);
                    float retireAlpha = 1f - rease;
                    float retireY = state.reducedMotion ? 0f : 56f * rease;
                    float retireScale = state.reducedMotion ? 1f : (1.02f - 0.09f * rease);
                    float retireRot = state.reducedMotion ? 0f : (-1.8f * rease);
                    renderEnvelopeLayer(
                            d,
                            state,
                            pal,
                            nowNs,
                            1f,
                            retireAlpha,
                            retireY,
                            retireScale,
                            retireRot,
                            false);
                }

                renderRevealedScroll(d, state, pal, nowNs);
                renderMotes(d, state, nowNs);
                renderSubtleFooterHint(d, state, nowNs);
            }

            if (state.previewMode) {
                renderPreviewBar(d, state);
            }
        } finally {
            d.literalColors(prevLiteral);
        }
    }

    private static void renderSealedStage(HubDraw d, State state, Palette pal, long nowNs) {
        float t = (nowNs - state.openedAtNs) / 1_000_000_000f;
        float enter =
                state.reducedMotion
                        ? 1f
                        : HubMotion.bezier(clamp(t / 0.44f, 0f, 1f), .22f, 1f, .36f, 1f);
        float drag = clamp(state.visualDrag, 0f, 1f);

        float cx = LOGICAL_W / 2f;
        float cy = state.envelopeCenterY();

        // Ambient pure-monochrome sumi-e ink mist strictly BEHIND the envelope (never staining the
        // front paper!)
        Image auraImg = d.imageResource(IMG_INK_AURA);
        float auraSize = 460f + 170f * drag;
        float auraAlpha = (0.20f + 0.42f * drag) * enter * (state.dark ? 0.78f : 0.90f);
        drawTintedAura(
                d.canvas(),
                auraImg,
                cx,
                cy,
                auraSize,
                t * 3.0f,
                pal.auraR(),
                pal.auraG(),
                pal.auraB(),
                auraAlpha);

        float enterScale = (0.90f + 0.10f * enter) * (1f + drag * 0.020f);
        float bobY = state.reducedMotion ? 0f : (float) Math.sin(t * 1.55f) * 3.0f * (1f - drag);

        renderEnvelopeLayer(d, state, pal, nowNs, drag, enter, bobY, enterScale, 0f, true);
    }

    /**
     * Renders the V3 Xuan-paper fortune envelope with Scheme-A wax-seal lift-off and strictly
     * edge-clipped swallowtail silk sash retraction (reused seamlessly for the retiring fade-out
     * during reveal extraction).
     */
    private static void renderEnvelopeLayer(
            HubDraw d,
            State state,
            Palette pal,
            long nowNs,
            float drag,
            float alpha,
            float extraY,
            float scaleMul,
            float extraRotateDeg,
            boolean drawHint) {
        if (alpha <= 0.01f) return;
        float t = (nowNs - state.openedAtNs) / 1_000_000_000f;
        float cx = LOGICAL_W / 2f;
        float cy = state.envelopeCenterY();

        // Subtle tactile tremor only while actively pulling past stiction
        float tremor =
                (!state.reducedMotion && state.phase != State.Phase.REVEALED && drag > 0.14f)
                        ? clamp((drag - 0.14f) * 1.8f, 0f, 1.4f)
                        : 0f;
        float shakeX = tremor * (float) Math.sin(t * 48f);
        float shakeY = tremor * (float) Math.cos(t * 40f);

        float envW = envelopeWidth(state.dark);
        float envH = ENV_H;

        d.save();
        Canvas c = d.canvas();
        c.translate(cx + shakeX + state.tiltX * 6f, cy + extraY + shakeY + state.tiltY * 4.5f);
        c.scale(
                scaleMul * (1f - Math.abs(state.tiltX) * 0.016f),
                scaleMul * (1f - Math.abs(state.tiltY) * 0.012f));
        c.rotate(state.tiltX * 1.5f + extraRotateDeg);

        float x = -envW / 2f;
        float y = -envH / 2f;

        // 1) Dedicated Light or Indigo-Gold Dark Xuan-paper envelope (ZERO darkening filter!)
        Image envImg = d.imageResource(state.dark ? IMG_ENVELOPE_DARK : IMG_ENVELOPE_LIGHT);
        drawImageShadow(
                c,
                envImg,
                x,
                y,
                envW,
                envH,
                5f,
                16f,
                20f,
                HubView.withAlpha(0xff04060b, 0.54f * alpha));
        drawImageRect(c, envImg, x, y, envW, envH, null, alpha);

        // 2) Vertical calligraphy strictly centered inside each illustration's measured cartouche
        int inkCol = state.dark ? 0xfff0e4c8 : 0xff271f1a;
        int mutedInk = state.dark ? 0xffa8b4cb : 0xff6e6053;

        float cartoucheCx = x + envW * (state.dark ? 0.5027f : 0.4984f);
        float cartoucheTop = y + envH * (state.dark ? 0.2809f : 0.2119f);
        float cartoucheBottom = y + envH * (state.dark ? 0.4614f : 0.5234f);
        float cartoucheMidY = (cartoucheTop + cartoucheBottom) * 0.5f;

        String[] headerChars = {"今", "日", "问", "签"};
        float charSize = state.dark ? 15.8f : 21.0f;
        float charStep = state.dark ? 19.5f : 31.0f;
        for (int i = 0; i < headerChars.length; i++) {
            String ch = headerChars[i];
            float cw = d.textWidthSerif(ch, charSize, true);
            float baselineY = cartoucheMidY + (i - 1.5f) * charStep + 0.32f * charSize;
            d.textSerif(
                    ch,
                    cartoucheCx - cw / 2f,
                    baselineY,
                    charSize,
                    HubView.withAlpha(inkCol, alpha),
                    700);
        }

        // Traditional date inscription nestled neatly beneath cartouche, clear of the sash
        String dateText =
                state.fortune.date().isEmpty() ? "岁时记事" : state.fortune.date().replace("-", " · ");
        float dateSize = state.dark ? 9.5f : 10.0f;
        float dw = d.textWidthMono(dateText, dateSize, 1.0f);
        float dateY = y + envH * (state.dark ? 0.512f : 0.562f);
        d.textMono(
                dateText,
                cartoucheCx - dw / 2f,
                dateY,
                dateSize,
                HubView.withAlpha(mutedInk, alpha * 0.92f),
                1.0f);

        // 3) Scheme A: Edge-wrapped silk brocade sash with swallowtail retraction inside paper
        // width
        float bandY = y + envH * (state.dark ? 0.590f : 0.654f);
        float bandH = state.dark ? 41f : 44f;
        float sealSize = state.dark ? 64f : 68f;
        // Tuck strictly inside the feathered deckle contour so zero rectangular ribbon corner
        // ever pokes outside the handmade Xuan paper edge.
        float wrapHalfW = envW * 0.5f - (state.dark ? 2.0f : 3.2f);

        // Subtle soft-blurred pressed wax blush left briefly on paper after seal lifts off
        if (drag > 0.16f && drag < 0.84f) {
            float ghostFade =
                    clamp((drag - 0.16f) / 0.16f, 0f, 1f) * clamp((0.84f - drag) / 0.34f, 0f, 1f);
            float blushAlpha = ghostFade * alpha * (state.dark ? 0.11f : 0.10f);
            try (Paint bp = new Paint();
                    Shader bs =
                            Shader.makeRadialGradient(
                                    0f,
                                    bandY,
                                    sealSize * 0.42f,
                                    new int[] {
                                        HubView.withAlpha(
                                                state.dark ? 0xff7a2a24 : 0xff9c3528, blushAlpha),
                                        HubView.withAlpha(state.dark ? 0xff7a2a24 : 0xff9c3528, 0f)
                                    },
                                    new float[] {0.35f, 1f})) {
                bp.setAntiAlias(true);
                bp.setShader(bs);
                c.drawOval(
                        Rect.makeXYWH(
                                -sealSize * 0.42f,
                                bandY - sealSize * 0.42f,
                                sealSize * 0.84f,
                                sealSize * 0.84f),
                        bp);
            }
        }

        Image ribImg = d.imageResource(IMG_RIBBON);
        float retract = HubMotion.bezier(drag, 0.24f, 0.04f, 0.24f, 1f) * (wrapHalfW * 0.95f);
        float ribAlpha = alpha * clamp(1f - Math.max(0f, drag - 0.72f) / 0.28f, 0f, 1f);
        if (ribAlpha > 0.02f) {
            float bandTop = bandY - bandH * 0.5f;
            float notchDepth = bandH * 0.25f;
            float hemAlpha = clamp((drag - 0.04f) / 0.16f, 0f, 1f) * ribAlpha;
            float srcHalfW = ribImg.getWidth() * 0.5f;
            float srcH = ribImg.getHeight();
            Rect srcLeft = Rect.makeXYWH(0f, 0f, srcHalfW, srcH);
            Rect srcRight = Rect.makeXYWH(srcHalfW, 0f, srcHalfW, srcH);

            // Strictly lock ribbon & its shadow inside paper width so ZERO strip ever floats in
            // mid-air!
            c.save();
            c.clipRect(
                    Rect.makeXYWH(-wrapHalfW, bandY - bandH * 0.9f, wrapHalfW * 2f, bandH * 1.8f));

            // Left silk half (retracting smoothly left into paper edge wrap shadow)
            float leftTipX = 12f - retract;
            if (leftTipX > -wrapHalfW + 1f) {
                float leftStartX = leftTipX - wrapHalfW;
                Rect dstLeft = Rect.makeXYWH(leftStartX, bandTop, wrapHalfW, bandH);
                drawSwallowtailRibbonHalf(
                        c,
                        ribImg,
                        srcLeft,
                        dstLeft,
                        true,
                        notchDepth,
                        ribAlpha,
                        hemAlpha,
                        -wrapHalfW,
                        wrapHalfW);
            }

            // Right silk half (retracting smoothly right into paper edge wrap shadow)
            float rightTipX = -12f + retract;
            if (rightTipX < wrapHalfW - 1f) {
                Rect dstRight = Rect.makeXYWH(rightTipX, bandTop, wrapHalfW, bandH);
                drawSwallowtailRibbonHalf(
                        c,
                        ribImg,
                        srcRight,
                        dstRight,
                        false,
                        notchDepth,
                        ribAlpha,
                        hemAlpha,
                        -wrapHalfW,
                        wrapHalfW);
            }

            // Central dimple shadow pressed by the wax seal onto the brocade at rest
            if (drag < 0.30f) {
                float pressA = (1f - drag / 0.30f) * ribAlpha * 0.36f;
                try (Paint p = new Paint();
                        Shader sh =
                                Shader.makeRadialGradient(
                                        0f,
                                        bandY,
                                        sealSize * 0.58f,
                                        new int[] {
                                            HubView.withAlpha(0xff0b0302, pressA),
                                            HubView.withAlpha(0xff0b0302, 0f)
                                        },
                                        new float[] {0.42f, 1f})) {
                    p.setAntiAlias(true);
                    p.setShader(sh);
                    c.drawRect(Rect.makeXYWH(-wrapHalfW, bandTop, wrapHalfW * 2f, bandH), p);
                }
            }

            c.restore();
        }

        // 4) Handcrafted 3D sculpted molten wax seal (already bears embossed antique-gold 「启」)
        float liftP = clamp((drag - 0.16f) / 0.56f, 0f, 1f);
        float liftEase = HubMotion.bezier(liftP, 0.22f, 0.72f, 0.32f, 1f);
        // Keep full rich solid molten-wax presence up through the 50% release threshold; fade
        // smoothly only once committed past 50%.
        float sealAlpha = alpha * clamp(1f - Math.max(0f, drag - 0.50f) / 0.36f, 0f, 1f);
        if (sealAlpha > 0.02f) {
            Image sealImg = d.imageResource(IMG_WAX_SEAL);
            float stictionP = clamp(drag / 0.16f, 0f, 1f);
            float hoverBoost = state.sealHoverSpring.value * (1f - clamp(drag * 4f, 0f, 1f));
            float breath =
                    state.reducedMotion ? 0f : 0.018f * (float) Math.sin(t * 2.1f) * (1f - drag);
            float liftArc = (float) Math.sin(liftEase * Math.PI);
            float sealScale =
                    (1f + 0.045f * hoverBoost + breath) * (1f + 0.08f * liftArc - 0.05f * liftEase);
            float sealX = state.dragDir * (3.5f * stictionP + 26f * liftEase);
            float sealY = bandY + 2.5f * liftEase;
            float sealRot = state.dragDir * (2.2f * stictionP + 11f * liftEase);

            d.save();
            c.translate(sealX, sealY);
            c.rotate(sealRot);
            c.scale(sealScale, sealScale);

            // Subtle warm gold hover halo around wax seal when pointer rests on seal
            if (hoverBoost > 0.02f) {
                try (Paint hp = new Paint();
                        Shader hs =
                                Shader.makeRadialGradient(
                                        0f,
                                        0f,
                                        sealSize * 0.72f,
                                        new int[] {
                                            HubView.withAlpha(
                                                    0xffecc97e, 0.30f * hoverBoost * sealAlpha),
                                            HubView.withAlpha(0xffecc97e, 0f)
                                        },
                                        new float[] {0.52f, 1f})) {
                    hp.setAntiAlias(true);
                    hp.setShader(hs);
                    c.drawOval(
                            Rect.makeXYWH(
                                    -sealSize * 0.72f,
                                    -sealSize * 0.72f,
                                    sealSize * 1.44f,
                                    sealSize * 1.44f),
                            hp);
                }
            }

            // Dynamic lift-off shadow: drops lower & softens as the seal peels away from paper
            drawImageShadow(
                    c,
                    sealImg,
                    -sealSize / 2f,
                    -sealSize / 2f,
                    sealSize,
                    sealSize,
                    1.5f + state.dragDir * 2.5f * liftEase,
                    4.5f + 15f * liftEase,
                    7.5f + 13f * liftEase,
                    HubView.withAlpha(0xff0b0302, 0.56f * (1f - 0.60f * liftEase) * sealAlpha));
            drawImageRect(
                    c,
                    sealImg,
                    -sealSize / 2f,
                    -sealSize / 2f,
                    sealSize,
                    sealSize,
                    null,
                    sealAlpha);

            // Subtle momentary tension micro-glint along seal rim right as wax releases
            if (drag > 0.10f && drag < 0.28f) {
                float crackA =
                        clamp((drag - 0.10f) / 0.06f, 0f, 1f)
                                * clamp((0.28f - drag) / 0.12f, 0f, 1f)
                                * sealAlpha
                                * 0.55f;
                try (Paint cp = new Paint()) {
                    cp.setAntiAlias(true);
                    cp.setMode(PaintMode.STROKE);
                    cp.setStrokeWidth(1.1f);
                    cp.setColor(HubView.withAlpha(0xff3e0b08, crackA));
                    c.drawLine(
                            -sealSize * 0.24f,
                            -sealSize * 0.34f,
                            -sealSize * 0.11f,
                            -sealSize * 0.19f,
                            cp);
                    c.drawLine(
                            sealSize * 0.15f,
                            sealSize * 0.22f,
                            sealSize * 0.28f,
                            sealSize * 0.34f,
                            cp);
                }
            }

            d.restore();
        }

        // Restrained animated gold chevron guide on right brocade ribbon at idle
        float guideAlpha = clamp((1f - drag * 4.2f) * alpha, 0f, 1f);
        if (drawHint && guideAlpha > 0.02f) {
            float slide = (t * 20f) % 22f;
            float ax = sealSize * 0.68f + slide;
            float aAlpha = guideAlpha * (1f - Math.abs(slide - 11f) / 11f) * 0.68f;
            drawChevronRight(c, ax, bandY, 5.2f, HubView.withAlpha(0xfff6dfa8, aAlpha));
            drawChevronRight(
                    c, ax + 8.5f, bandY, 5.2f, HubView.withAlpha(0xfff6dfa8, aAlpha * 0.52f));
        }

        d.restore();

        // Whisper-quiet guidance line below envelope
        if (drawHint) {
            float hintPulse = 0.64f + 0.26f * (float) Math.sin(t * 2.0f);
            String hint =
                    drag > 0.08f ? (drag >= 0.50f ? "松手启签" : "轻划解封…") : "按住轻划腰封，或轻点「启」字火漆印 · 按空格亦可";
            float hw = d.textWidthSerif(hint, 12.5f, false);
            d.textSerif(
                    hint,
                    cx - hw / 2f,
                    cy + ENV_H / 2f + 28f,
                    12.5f,
                    HubView.withAlpha(state.dark ? 0xffd8e0ef : 0xffefe3cc, alpha * hintPulse),
                    400);
        }
    }

    /**
     * Draws one half of the silk brocade ribbon clipped to a 15-degree swallowtail inner finish,
     * complete with subtle gold hem stitching, contact shadow, and position-fixed paper-edge wrap
     * shading so the silk convincingly folds around the paper edge into the back.
     */
    private static void drawSwallowtailRibbonHalf(
            Canvas c,
            Image ribImg,
            Rect src,
            Rect dst,
            boolean isLeft,
            float notchDepth,
            float alpha,
            float hemAlpha,
            float paperLeftX,
            float paperRightX) {
        float x0 = dst.getLeft();
        float x1 = dst.getRight();
        float y0 = dst.getTop();
        float y1 = dst.getBottom();
        float ym = (y0 + y1) * 0.5f;

        try (PathBuilder pb = new PathBuilder()) {
            if (isLeft) {
                pb.moveTo(x0, y0);
                pb.lineTo(x1, y0);
                pb.lineTo(x1 - notchDepth, ym);
                pb.lineTo(x1, y1);
                pb.lineTo(x0, y1);
            } else {
                pb.moveTo(x0, y0);
                pb.lineTo(x1, y0);
                pb.lineTo(x1, y1);
                pb.lineTo(x0, y1);
                pb.lineTo(x0 + notchDepth, ym);
            }
            pb.closePath();

            try (Path ribPath = pb.build()) {
                // 1) Soft contact drop shadow under the silk ribbon (already clipped to paper
                // width)
                try (Paint sp = new Paint();
                        ImageFilter shadow =
                                ImageFilter.makeDropShadowOnly(
                                        0f,
                                        3.5f,
                                        4.2f,
                                        4.2f,
                                        HubView.withAlpha(0xff0a0403, 0.44f * alpha))) {
                    sp.setAntiAlias(true);
                    sp.setColor(0xff000000);
                    sp.setImageFilter(shadow);
                    c.drawPath(ribPath, sp);
                }

                // 2) Silk brocade texture clipped cleanly to the swallowtail contour
                c.save();
                c.clipPath(ribPath, true);
                try (Paint p = new Paint()) {
                    p.setAntiAlias(true);
                    p.setAlphaf(clamp(alpha, 0f, 1f));
                    c.drawImageRect(ribImg, src, dst, SMOOTH, p, false);
                }

                // 3) Position-fixed paper-edge wrap-around shading anchored at the paper boundary
                float wrapSpan = 18f;
                if (isLeft) {
                    try (Paint wp = new Paint();
                            Shader ws =
                                    Shader.makeLinearGradient(
                                            paperLeftX,
                                            ym,
                                            paperLeftX + wrapSpan,
                                            ym,
                                            new int[] {
                                                HubView.withAlpha(0xff090303, 0.66f * alpha),
                                                HubView.withAlpha(0xff090303, 0.22f * alpha),
                                                HubView.withAlpha(0xff090303, 0f)
                                            },
                                            new float[] {0f, 0.36f, 1f})) {
                        wp.setShader(ws);
                        c.drawRect(Rect.makeXYWH(paperLeftX, y0, wrapSpan, y1 - y0), wp);
                    }
                    // Faint vertical silk bend highlight just inside left paper edge
                    try (Paint hl = new Paint()) {
                        hl.setColor(HubView.withAlpha(0xfff6dda2, 0.16f * alpha));
                        c.drawRect(
                                Rect.makeXYWH(paperLeftX + 3.2f, y0 + 2f, 1.4f, y1 - y0 - 4f), hl);
                    }
                } else {
                    try (Paint wp = new Paint();
                            Shader ws =
                                    Shader.makeLinearGradient(
                                            paperRightX - wrapSpan,
                                            ym,
                                            paperRightX,
                                            ym,
                                            new int[] {
                                                HubView.withAlpha(0xff090303, 0f),
                                                HubView.withAlpha(0xff090303, 0.22f * alpha),
                                                HubView.withAlpha(0xff090303, 0.66f * alpha)
                                            },
                                            new float[] {0f, 0.64f, 1f})) {
                        wp.setShader(ws);
                        c.drawRect(
                                Rect.makeXYWH(paperRightX - wrapSpan, y0, wrapSpan, y1 - y0), wp);
                    }
                    try (Paint hl = new Paint()) {
                        hl.setColor(HubView.withAlpha(0xfff6dda2, 0.16f * alpha));
                        c.drawRect(
                                Rect.makeXYWH(paperRightX - 4.6f, y0 + 2f, 1.4f, y1 - y0 - 4f), hl);
                    }
                }
                c.restore();

                // 4) Fine antique-gold stitched trim along the V-cut swallowtail inner edge
                if (hemAlpha > 0.02f) {
                    try (Paint hp = new Paint()) {
                        hp.setAntiAlias(true);
                        hp.setMode(PaintMode.STROKE);
                        hp.setStrokeWidth(1.1f);
                        hp.setStrokeCap(PaintStrokeCap.ROUND);
                        hp.setColor(HubView.withAlpha(0xffe5c179, 0.85f * hemAlpha));
                        if (isLeft) {
                            c.drawLine(x1 - 0.5f, y0 + 1f, x1 - notchDepth + 0.5f, ym, hp);
                            c.drawLine(x1 - notchDepth + 0.5f, ym, x1 - 0.5f, y1 - 1f, hp);
                        } else {
                            c.drawLine(x0 + 0.5f, y0 + 1f, x0 + notchDepth - 0.5f, ym, hp);
                            c.drawLine(x0 + notchDepth - 0.5f, ym, x0 + 0.5f, y1 - 1f, hp);
                        }
                    }
                }
            }
        }
    }

    private static void renderInkAuraBackdrop(HubDraw d, State state, Palette pal, long nowNs) {
        float rev = state.revealSeconds(nowNs);
        float cx = LOGICAL_W / 2f;
        float cy = state.scrollCenterY();
        Image auraImg = d.imageResource(IMG_INK_AURA);
        Canvas c = d.canvas();

        // Stage 3: Pure neutral sumi-e ink-mist blooming cleanly behind the slip (zero muddy tint)
        float bloomP =
                state.reducedMotion
                        ? 1f
                        : HubMotion.bezier(
                                clamp((rev - 0.04f) / 0.90f, 0f, 1f), .16f, 1f, .30f, 1f);
        float fadeIn = clamp((rev - 0.02f) / 0.34f, 0f, 1f);
        float breath = state.reducedMotion ? 1f : (1f + 0.03f * (float) Math.sin(rev * 1.1f));

        // Layer 1: wide outer atmospheric sumi-e cloud drifting slowly counter-clockwise
        float outerSize = (540f + 190f * bloomP) * breath;
        float outerAlpha = fadeIn * pal.auraStrength() * (state.dark ? 0.50f : 0.62f);
        drawTintedAura(
                c,
                auraImg,
                cx,
                cy,
                outerSize,
                state.reducedMotion ? -10f : -10f - rev * 2.6f,
                pal.auraR(),
                pal.auraG(),
                pal.auraB(),
                outerAlpha);

        // Layer 2: inner subtle mist ring drifting slowly clockwise
        float innerSize = (410f + 140f * bloomP) * (1f + 0.06f * (float) Math.exp(-rev * 2.2f));
        float innerAlpha =
                fadeIn
                        * pal.auraStrength()
                        * (pal.prestige() ? 0.48f : 0.30f)
                        * (state.dark ? 0.80f : 0.92f)
                        * (0.76f + 0.24f * (float) Math.exp(-rev * 1.8f));
        drawTintedAura(
                c,
                auraImg,
                cx,
                cy - 8f,
                innerSize,
                state.reducedMotion ? 24f : 24f + rev * 3.4f,
                clamp(pal.auraR() * 1.04f, 0f, 1f),
                clamp(pal.auraG() * 1.03f, 0f, 1f),
                clamp(pal.auraB() * 1.02f, 0f, 1f),
                innerAlpha);
    }

    private static void renderRevealedScroll(HubDraw d, State state, Palette pal, long nowNs) {
        float rev = state.revealSeconds(nowNs);

        // Stage 2: Smooth upward extraction & gentle horizontal expansion out of the envelope
        float extractRaw = clamp((rev - 0.04f) / 0.38f, 0f, 1f);
        float extract =
                state.reducedMotion
                        ? clamp(rev / 0.24f, 0f, 1f)
                        : HubMotion.bezier(extractRaw, 0.22f, 1.0f, 0.36f, 1.0f);
        float scrollAlpha = state.reducedMotion ? extract : clamp((rev - 0.02f) / 0.20f, 0f, 1f);
        if (scrollAlpha <= 0.01f) return;

        float extractY = state.reducedMotion ? 0f : 38f * (1f - extract);
        float scaleX = state.reducedMotion ? 1f : (0.94f + 0.06f * extract);
        float scaleY = state.reducedMotion ? 1f : (0.90f + 0.10f * extract);

        // Stage 5: Weighty vertical desk-press micro-settle driven by HubMotion.Spring
        float settleY = state.reducedMotion ? 0f : state.stampSettleSpring.value * 0.55f;

        float scrollW = scrollWidth(state.dark, pal.prestige());
        float scrollH = SCROLL_H;
        float cx = LOGICAL_W / 2f;
        float cy = state.scrollCenterY();

        d.save();
        Canvas c = d.canvas();
        c.translate(cx + state.tiltX * 3.0f, cy + extractY + settleY + state.tiltY * 2.2f);
        c.scale(scaleX, scaleY);
        c.rotate(state.tiltX * 0.6f);

        float x = -scrollW / 2f;
        float y = -scrollH / 2f;

        // 1) Tiered & themed Xuan-paper scroll (Light Gilded/Plain or Indigo-Gold Dark
        // Gilded/Plain)
        String scrollRes =
                state.dark
                        ? (pal.prestige() ? IMG_SCROLL_DARK_GILDED : IMG_SCROLL_DARK_PLAIN)
                        : (pal.prestige() ? IMG_SCROLL_LIGHT_GILDED : IMG_SCROLL_LIGHT_PLAIN);
        Image scrollImg = d.imageResource(scrollRes);
        drawImageShadow(
                c,
                scrollImg,
                x,
                y,
                scrollW,
                scrollH,
                5f,
                18f,
                24f,
                HubView.withAlpha(0xff040509, 0.56f * scrollAlpha));
        drawImageRect(c, scrollImg, x, y, scrollW, scrollH, null, scrollAlpha);

        // Authentic Light vs Indigo-Gold Dark calligraphy palette
        int ink = state.dark ? 0xffece6d8 : 0xff261e19;
        int subInk = state.dark ? 0xff9aa8c2 : 0xff6e6053;
        int accentCol =
                state.dark ? HubView.mix(0xffdfbd7d, pal.darkAccent(), 0.35f) : pal.accent();
        int stampPaperFleck = state.dark ? 0xff252f40 : 0xfff3ead6;

        // Safe inner typography columns inside the red/gold fretwork borders
        float inX = x + scrollW * (state.dark ? 0.145f : 0.138f);
        float inRight = x + scrollW * (state.dark ? 0.855f : 0.862f);
        float inW = inRight - inX;

        // 2) Top header row: 「第 X 签」 + date + center-outward brush hairline (0.22s .. 0.44s)
        float headerP =
                state.reducedMotion
                        ? scrollAlpha
                        : HubMotion.easeOut(clamp((rev - 0.22f) / 0.22f, 0f, 1f));
        if (headerP > 0.01f) {
            float hy = y + scrollH * 0.130f;
            String numLabel =
                    state.fortune.id() > 0 ? "第 " + chineseNum(state.fortune.id()) + " 签" : "今日一签";
            d.textSerif(numLabel, inX, hy, 12.2f, HubView.withAlpha(accentCol, headerP), 700);
            String dateLabel = state.fortune.date().replace('-', '/');
            if (!dateLabel.isEmpty()) {
                float dw = d.textWidthMono(dateLabel, 10.2f, 0.8f);
                d.textMono(
                        dateLabel,
                        inRight - dw,
                        hy - 1f,
                        10.2f,
                        HubView.withAlpha(subInk, headerP * 0.90f),
                        0.8f);
            }
            float lineHalf = (inRight - inX) * 0.5f * headerP;
            float midX = (inX + inRight) * 0.5f;
            drawFadeHairline(
                    c,
                    midX - lineHalf,
                    hy + 12f,
                    midX + lineHalf,
                    HubView.withAlpha(accentCol, (state.dark ? 0.42f : 0.34f) * headerP));
        }

        // 3) Stage 4a: Poetic title & 8-character tier subtitle with ink-wash reveal (0.28s ..
        // 0.52s)
        float titleP =
                state.reducedMotion
                        ? scrollAlpha
                        : HubMotion.easeOut(clamp((rev - 0.28f) / 0.24f, 0f, 1f));
        if (titleP > 0.01f) {
            float ty = y + scrollH * 0.204f + (state.reducedMotion ? 0f : 4f * (1f - titleP));
            Rect titleBounds = Rect.makeXYWH(inX - 6f, ty - 34f, inW * 0.72f, 68f);
            drawInkRevealBlock(
                    c,
                    titleBounds,
                    state.reducedMotion ? 1f : titleP,
                    () -> {
                        d.textSerif(
                                state.fortune.title(),
                                inX,
                                ty,
                                26.5f,
                                HubView.withAlpha(ink, titleP),
                                700);
                        d.textSerif(
                                pal.tierSubtitle(),
                                inX + 1f,
                                ty + 20f,
                                11.5f,
                                HubView.withAlpha(subInk, titleP * 0.90f),
                                400);
                    });
        }

        // 4) Stage 5: Carved Chinese stone-seal grade stamp pressing onto paper at 0.58s
        float stampElapsed = rev - STAMP_IMPACT_SEC;
        float stampRaw = clamp((rev - 0.46f) / 0.12f, 0f, 1f);
        if (stampRaw > 0.01f) {
            float stampScale;
            float stampYOffset;
            float stampAlpha;
            if (state.reducedMotion) {
                stampScale = 1f;
                stampYOffset = 0f;
                stampAlpha = scrollAlpha;
            } else if (rev < STAMP_IMPACT_SEC) {
                float downEase = HubMotion.bezier(stampRaw, 0.36f, 0f, 0.20f, 1f);
                stampScale = 1.65f - 0.69f * downEase; // 1.65 -> 0.96 on impact
                stampYOffset = -10f * (1f - downEase);
                stampAlpha = clamp(stampRaw * 1.45f, 0f, 1f);
            } else {
                float reboundP = clamp(stampElapsed / 0.10f, 0f, 1f);
                stampScale = 0.96f + 0.04f * HubMotion.easeOut(reboundP);
                stampYOffset = 0f;
                stampAlpha = 1f;
            }
            float sx = inRight - 38f;
            float sy = y + scrollH * 0.198f + stampYOffset;

            // Soft ink-bleed halo (feathered blur, NOT a hard geometric wireframe circle)
            if (!state.reducedMotion && stampElapsed > 0f && stampElapsed < 0.34f) {
                float p = stampElapsed / 0.34f;
                float haloAlpha = (1f - p) * (1f - p) * 0.34f;
                try (Paint hp = new Paint();
                        MaskFilter mf = MaskFilter.makeBlur(FilterBlurMode.NORMAL, 4.5f + 4f * p)) {
                    hp.setAntiAlias(true);
                    hp.setMode(PaintMode.STROKE);
                    hp.setStrokeWidth(2.6f * (1f - p * 0.5f));
                    hp.setMaskFilter(mf);
                    hp.setColor(HubView.withAlpha(pal.sealBg(), haloAlpha));
                    float r = 24f + 22f * p;
                    c.drawOval(
                            Rect.makeXYWH(sx - r * 1.25f, sy - r * 0.78f, r * 2.5f, r * 1.56f), hp);
                }
            }
            drawCarvedChineseStamp(
                    d,
                    c,
                    sx,
                    sy,
                    stampScale,
                    state.fortune.grade(),
                    pal.sealBg(),
                    pal.sealInk(),
                    stampPaperFleck,
                    stampAlpha);
        }

        // 5) Stage 4b: Four-line poem with staggered brush-ink sweep reveal (0.36s .. 0.84s)
        float poemTop = y + scrollH * 0.270f;
        float poemBottom = y + scrollH * 0.478f;
        float poemFrameP =
                state.reducedMotion
                        ? scrollAlpha
                        : HubMotion.easeOut(clamp((rev - 0.34f) / 0.22f, 0f, 1f));
        if (poemFrameP > 0.01f) {
            float divHalf = (inRight - inX - 16f) * 0.5f * poemFrameP;
            float divMid = (inX + inRight) * 0.5f;
            int divCol = HubView.withAlpha(accentCol, (state.dark ? 0.46f : 0.38f) * poemFrameP);
            drawOrnamentDivider(c, divMid - divHalf, poemTop, divMid + divHalf, divCol);
            drawOrnamentDivider(c, divMid - divHalf, poemBottom, divMid + divHalf, divCol);

            List<String> poem = state.fortune.poem();
            int lines = Math.min(4, poem.size());
            float stepY = 27.5f;
            float blockH = Math.max(0, lines - 1) * stepY;
            float startY = (poemTop + poemBottom) * 0.5f - blockH * 0.5f + 5.5f;
            for (int i = 0; i < lines; i++) {
                float lineP =
                        state.reducedMotion
                                ? scrollAlpha
                                : HubMotion.easeOut(
                                        clamp((rev - (0.40f + i * 0.08f)) / 0.24f, 0f, 1f));
                if (lineP <= 0.01f) continue;
                String line = poem.get(i);
                float lw = d.textWidthTracked(line, 16.5f, 500, 1.3f, true);
                float ly = startY + i * stepY + (state.reducedMotion ? 0f : 3f * (1f - lineP));
                Rect lineBounds = Rect.makeXYWH(-lw / 2f - 8f, ly - 22f, lw + 16f, 32f);
                drawInkRevealBlock(
                        c,
                        lineBounds,
                        state.reducedMotion ? 1f : lineP,
                        () ->
                                d.textTracked(
                                        line,
                                        -lw / 2f,
                                        ly,
                                        16.5f,
                                        HubView.withAlpha(ink, lineP),
                                        500,
                                        1.3f,
                                        true));
            }
        }

        // 6) Stage 4c: Concise 「解 签语」 prose strictly clear of bottom plum/bamboo artwork (0.64s
        // .. 0.94s)
        float interpP =
                state.reducedMotion
                        ? scrollAlpha
                        : HubMotion.easeOut(clamp((rev - 0.64f) / 0.28f, 0f, 1f));
        if (interpP > 0.01f) {
            float iy = y + scrollH * 0.526f;
            // Mini square chop 「解」 appears crisply first
            float chopP = state.reducedMotion ? scrollAlpha : clamp((rev - 0.60f) / 0.14f, 0f, 1f);
            float chop = 16.5f;
            d.roundRect(
                    inX,
                    iy - 13.5f,
                    chop,
                    chop,
                    2.4f,
                    HubView.withAlpha(pal.sealBg(), 0.92f * chopP));
            float jw = d.textWidthSerif("解", 10.5f, true);
            d.textSerif(
                    "解",
                    inX + (chop - jw) / 2f,
                    iy - 1.5f,
                    10.5f,
                    HubView.withAlpha(pal.sealInk(), chopP),
                    700);
            d.textSerif(
                    "签语",
                    inX + chop + 6.5f,
                    iy - 1f,
                    12.4f,
                    HubView.withAlpha(accentCol, interpP),
                    700);
            drawFadeHairline(
                    c,
                    inX + chop + 38f,
                    iy - 5.2f,
                    inRight,
                    HubView.withAlpha(accentCol, (state.dark ? 0.34f : 0.26f) * interpP));

            List<String> wrapped =
                    wrapTextSerif(d, state.fortune.interpretation(), 12.2f, inW - 4f, 4);
            float lineY = iy + 18.5f;
            for (int i = 0; i < wrapped.size(); i++) {
                float lp =
                        state.reducedMotion
                                ? scrollAlpha
                                : HubMotion.easeOut(
                                        clamp((rev - (0.68f + i * 0.05f)) / 0.22f, 0f, 1f));
                if (lp <= 0.01f) continue;
                String line = wrapped.get(i);
                d.textSerif(
                        line,
                        inX + 2f,
                        lineY + (state.reducedMotion ? 0f : 2.5f * (1f - lp)),
                        12.2f,
                        HubView.withAlpha(ink, lp * 0.93f),
                        400);
                lineY += 18.0f;
            }
        }

        // 7) Subtle calligraphic colophon centered inside each scroll's measured blank bottom strip
        float footP =
                state.reducedMotion
                        ? scrollAlpha
                        : HubMotion.easeOut(clamp((rev - 0.78f) / 0.24f, 0f, 1f));
        if (footP > 0.01f) {
            // Exact measured colophon baselines:
            // Light gilded/plain: blank strip [0.855..0.925] -> 0.898
            // Dark gilded: gold divider at 0.8190, optical center 0.8720 -> baseline 0.878
            // Dark plain: gold divider at 0.8225, optical center 0.8760 -> baseline 0.882
            float colophonRatio = state.dark ? (pal.prestige() ? 0.878f : 0.882f) : 0.898f;
            float fy = y + scrollH * colophonRatio;
            String note =
                    state.fortune.owner().isEmpty()
                            ? "已自动收录至旅人手册 · 我的签笺"
                            : state.fortune.owner() + " 所得  ·  已入旅人手册签历";
            float nw = d.textWidthSerif(note, 10.2f, false);
            d.textSerif(note, -nw / 2f, fy, 10.2f, HubView.withAlpha(subInk, footP * 0.88f), 400);
        }

        d.restore();
    }

    /**
     * Sweeps calligraphy from left to right with a soft feathered ink-bleed edge during animation,
     * falling back to zero-overhead direct drawing once settled.
     */
    private static void drawInkRevealBlock(
            Canvas c, Rect bounds, float progress, Runnable drawContent) {
        if (progress <= 0.005f) return;
        if (progress >= 0.995f) {
            drawContent.run();
            return;
        }
        c.saveLayer(bounds, null);
        drawContent.run();
        float feather = 42f;
        float x0 = bounds.getLeft();
        float x1 = bounds.getRight();
        float sweepEnd = x0 + (x1 - x0 + feather) * progress;
        float sweepStart = sweepEnd - feather;
        try (Paint mask = new Paint();
                Shader sh =
                        Shader.makeLinearGradient(
                                sweepStart,
                                bounds.getTop(),
                                sweepEnd,
                                bounds.getTop(),
                                new int[] {0xffffffff, 0x00ffffff},
                                new float[] {0f, 1f})) {
            mask.setBlendMode(BlendMode.DST_IN);
            mask.setShader(sh);
            c.drawRect(bounds, mask);
        }
        c.restore();
    }

    /** Draws a traditional weathered Chinese stone seal with realistic paper-grain ink texture. */
    private static void drawCarvedChineseStamp(
            HubDraw d,
            Canvas c,
            float cx,
            float cy,
            float scale,
            String text,
            int sealBg,
            int sealInk,
            int paperColor,
            float alpha) {
        d.save();
        c.translate(cx, cy);
        c.rotate(-6.0f);
        c.scale(scale, scale);

        float sw = 76f;
        float sh = 31f;

        // Slightly muted cinnabar/mineral paste fill
        d.roundRect(-sw / 2f, -sh / 2f, sw, sh, 3.0f, HubView.withAlpha(sealBg, 0.93f * alpha));
        // Double carved border impression
        drawStrokeRoundRect(
                c,
                -sw / 2f + 2.2f,
                -sh / 2f + 2.2f,
                sw - 4.4f,
                sh - 4.4f,
                2.0f,
                1.05f,
                HubView.withAlpha(sealInk, 0.82f * alpha));

        // Bold Song-serif seal text
        float gw = d.textWidthTracked(text, 14.5f, 700, 1.4f, true);
        d.textTracked(
                text,
                -gw / 2f,
                5.4f,
                14.5f,
                HubView.withAlpha(sealInk, 0.96f * alpha),
                700,
                1.4f,
                true);

        // Deterministic dry-brush / paper-fiber weathering flecks matching actual light/dark paper
        try (Paint fleck = new Paint()) {
            fleck.setAntiAlias(true);
            fleck.setColor(HubView.withAlpha(paperColor, 0.34f * alpha));
            int seed = text.hashCode() * 7919 + 17;
            for (int i = 0; i < 24; i++) {
                seed = seed * 1664525 + 1013904223;
                float fx = (((seed >>> 16) & 0xff) / 255f - 0.5f) * (sw - 4f);
                seed = seed * 1664525 + 1013904223;
                float fy = (((seed >>> 16) & 0xff) / 255f - 0.5f) * (sh - 4f);
                float r = 0.65f + ((seed & 7) / 7f) * 1.0f;
                c.drawOval(Rect.makeXYWH(fx - r, fy - r * 0.7f, r * 2f, r * 1.4f), fleck);
            }
        }
        d.restore();
    }

    private static void renderSubtleFooterHint(HubDraw d, State state, long nowNs) {
        float rev = state.revealSeconds(nowNs);
        float alpha = clamp((rev - 0.80f) / 0.28f, 0f, 1f) * 0.72f;
        if (alpha <= 0.01f) return;

        String hint = "点击空白处或按 ESC 收起  ·  按 H 查看签历";
        float hw = d.textWidthSerif(hint, 12.0f, false);
        float hy = state.scrollCenterY() + SCROLL_H / 2f + 26f;
        d.textSerif(
                hint,
                LOGICAL_W / 2f - hw / 2f,
                hy,
                12.0f,
                HubView.withAlpha(state.dark ? 0xffd6dfef : 0xffefe3cc, alpha),
                400);
    }

    private static void renderPreviewBar(HubDraw d, State state) {
        String[][] specs = {
            {"preview:上上签", "上上签"},
            {"preview:上吉签", "上吉签"},
            {"preview:中平签", "中平签"},
            {"preview:小凶签", "小凶签"},
            {"preview:下下签", "下下签"},
            {"preview:theme", state.dark ? "切浅色" : "切深色"},
            {"preview:replay", "重抽再划"}
        };
        float pillH = 28f;
        float gap = 8f;
        float[] widths = new float[specs.length];
        float totalW = 0f;
        for (int i = 0; i < specs.length; i++) {
            widths[i] = d.textWidth(specs[i][1], 11.5f, true) + 20f;
            totalW += widths[i] + (i > 0 ? gap : 0f);
        }
        float x = (LOGICAL_W - totalW) / 2f;
        float y = LOGICAL_H - 42f;
        d.roundRect(x - 10f, y - 5f, totalW + 20f, pillH + 10f, 19f, 0xbc111319);
        drawStrokeRoundRect(
                d.canvas(), x - 10f, y - 5f, totalW + 20f, pillH + 10f, 19f, 1f, 0x3de8d1a4);
        for (int i = 0; i < specs.length; i++) {
            ButtonRect btn = new ButtonRect(specs[i][0], specs[i][1], x, y, widths[i], pillH);
            state.buttons.add(btn);
            boolean active = specs[i][1].equals(state.fortune.grade());
            boolean hovered = btn.id().equals(state.hoveredButton);
            int bg = active ? 0xffd7ab59 : (hovered ? 0x3cffffff : 0x16ffffff);
            int fg = active ? 0xff1c150e : 0xffe8dfd0;
            d.roundRect(btn.x(), btn.y(), btn.w(), btn.h(), 14f, bg);
            float tw = d.textWidth(btn.label(), 11.5f, true);
            d.text(
                    btn.label(),
                    btn.x() + (btn.w() - tw) / 2f,
                    btn.y() + 18f,
                    11.5f,
                    fg,
                    active ? 700 : 500);
            x += widths[i] + gap;
        }
    }

    /**
     * Renders organic fluttering gold-leaf flecks and delicate ink/wax dust (zero 4-point cartoon
     * stars).
     */
    private static void renderMotes(HubDraw d, State state, long nowNs) {
        if (state.motes.isEmpty()) return;
        float t = nowNs / 1_000_000_000f;
        Canvas c = d.canvas();
        for (Mote m : state.motes) {
            float p = clamp(m.life / m.maxLife, 0f, 1f);
            float fade = Math.min(1f, p * 4f) * (1f - p * p);
            float shimmer = 0.55f + 0.45f * (float) Math.sin(t * 4.5f + m.phase);
            float alpha = fade * shimmer * (m.foil ? 0.72f : 0.46f);
            if (alpha <= 0.02f) continue;
            int col = HubView.withAlpha(m.color, alpha);
            if (m.foil) {
                float flip = 0.35f + 0.65f * Math.abs((float) Math.cos(t * 2.8f + m.phase));
                c.save();
                c.translate(m.x, m.y);
                c.rotate(m.angle);
                try (Paint paint = new Paint()) {
                    paint.setAntiAlias(true);
                    paint.setColor(col);
                    c.drawOval(
                            Rect.makeXYWH(-m.w * 0.5f, -m.h * flip * 0.5f, m.w, m.h * flip), paint);
                }
                c.restore();
            } else {
                d.circle(m.x, m.y, m.w * 0.36f, col);
            }
        }
    }

    // ---- Authentic Image & Atmospheric Helpers ----

    private static void drawImageRect(
            Canvas c,
            Image img,
            float x,
            float y,
            float w,
            float h,
            ColorMatrix matrix,
            float alpha) {
        if (alpha <= 0.005f) return;
        try (Paint p = new Paint();
                ColorFilter cf = matrix != null ? ColorFilter.makeMatrix(matrix) : null) {
            p.setAntiAlias(true);
            p.setAlphaf(clamp(alpha, 0f, 1f));
            if (cf != null) p.setColorFilter(cf);
            c.drawImageRect(
                    img,
                    Rect.makeWH(img.getWidth(), img.getHeight()),
                    Rect.makeXYWH(x, y, w, h),
                    SMOOTH,
                    p,
                    false);
        }
    }

    private static void drawImageShadow(
            Canvas c,
            Image img,
            float x,
            float y,
            float w,
            float h,
            float dx,
            float dy,
            float blur,
            int shadowColor) {
        try (Paint p = new Paint();
                ImageFilter filter =
                        ImageFilter.makeDropShadowOnly(
                                dx, dy, blur * 0.5f, blur * 0.5f, shadowColor)) {
            p.setAntiAlias(true);
            p.setImageFilter(filter);
            c.drawImageRect(
                    img,
                    Rect.makeWH(img.getWidth(), img.getHeight()),
                    Rect.makeXYWH(x, y, w, h),
                    SMOOTH,
                    p,
                    false);
        }
    }

    private static void drawTintedAura(
            Canvas c,
            Image auraImg,
            float cx,
            float cy,
            float size,
            float rotateDeg,
            float rScale,
            float gScale,
            float bScale,
            float alpha) {
        if (alpha <= 0.01f || size <= 1f) return;
        c.save();
        c.translate(cx, cy);
        c.rotate(rotateDeg);
        ColorMatrix m =
                new ColorMatrix(
                        rScale, 0f, 0f, 0f, 0f, 0f, gScale, 0f, 0f, 0f, 0f, 0f, bScale, 0f, 0f, 0f,
                        0f, 0f, 1f, 0f);
        try (Paint p = new Paint();
                ColorFilter cf = ColorFilter.makeMatrix(m)) {
            p.setAntiAlias(true);
            p.setAlphaf(clamp(alpha, 0f, 1f));
            p.setColorFilter(cf);
            c.drawImageRect(
                    auraImg,
                    Rect.makeWH(auraImg.getWidth(), auraImg.getHeight()),
                    Rect.makeXYWH(-size / 2f, -size / 2f, size, size),
                    SMOOTH,
                    p,
                    false);
        }
        c.restore();
    }

    private static void drawFadeHairline(Canvas c, float x1, float y, float x2, int color) {
        if (x2 <= x1 + 2f) return;
        int clear = color & 0x00ffffff;
        try (Paint p = new Paint();
                Shader s =
                        Shader.makeLinearGradient(
                                x1,
                                y,
                                x2,
                                y,
                                new int[] {clear, color, color, clear},
                                new float[] {0f, 0.14f, 0.86f, 1f})) {
            p.setAntiAlias(true);
            p.setStrokeWidth(0.95f);
            p.setShader(s);
            c.drawLine(x1, y, x2, y, p);
        }
    }

    private static void drawOrnamentDivider(Canvas c, float x1, float y, float x2, int color) {
        if (x2 <= x1 + 20f) return;
        float mid = (x1 + x2) * 0.5f;
        drawFadeHairline(c, x1, y, mid - 8f, color);
        drawFadeHairline(c, mid + 8f, y, x2, color);
        try (PathBuilder pb = new PathBuilder();
                Paint p = new Paint()) {
            pb.moveTo(mid, y - 2.8f);
            pb.lineTo(mid + 3.8f, y);
            pb.lineTo(mid, y + 2.8f);
            pb.lineTo(mid - 3.8f, y);
            pb.closePath();
            try (Path path = pb.build()) {
                p.setAntiAlias(true);
                p.setMode(PaintMode.STROKE);
                p.setStrokeWidth(0.95f);
                p.setColor(color);
                c.drawPath(path, p);
            }
        }
    }

    private static void drawChevronRight(Canvas c, float x, float y, float s, int color) {
        try (Paint paint = new Paint()) {
            paint.setAntiAlias(true);
            paint.setMode(PaintMode.STROKE);
            paint.setStrokeWidth(1.6f);
            paint.setStrokeCap(PaintStrokeCap.ROUND);
            paint.setColor(color);
            c.drawLine(x - s * 0.4f, y - s * 0.65f, x + s * 0.4f, y, paint);
            c.drawLine(x + s * 0.4f, y, x - s * 0.4f, y + s * 0.65f, paint);
        }
    }

    private static void drawStrokeRoundRect(
            Canvas c, float x, float y, float w, float h, float r, float strokeWidth, int color) {
        try (Paint paint = new Paint()) {
            paint.setAntiAlias(true);
            paint.setMode(PaintMode.STROKE);
            paint.setStrokeWidth(strokeWidth);
            paint.setColor(color);
            c.drawRRect(RRect.makeXYWH(x, y, w, h, r), paint);
        }
    }

    private static List<String> wrapTextSerif(
            HubDraw d, String text, float size, float maxW, int maxLines) {
        List<String> lines = new ArrayList<>();
        if (text == null || text.isEmpty()) return lines;
        StringBuilder current = new StringBuilder();
        int i = 0;
        while (i < text.length()) {
            int cp = text.codePointAt(i);
            String ch = new String(Character.toChars(cp));
            i += Character.charCount(cp);
            if ("\n".equals(ch)) {
                lines.add(current.toString());
                current.setLength(0);
                if (lines.size() >= maxLines) break;
                continue;
            }
            if (d.textWidthSerif(current + ch, size, false) > maxW && !current.isEmpty()) {
                // Keep trailing Chinese punctuation attached to the end of the line (avoid orphan
                // punctuation at line start).
                if ("，。、；：！？）》」】".contains(ch)) {
                    current.append(ch);
                    lines.add(current.toString());
                    current.setLength(0);
                    if (lines.size() >= maxLines) return lines;
                    continue;
                }
                lines.add(current.toString());
                current.setLength(0);
                if (lines.size() >= maxLines) {
                    String last = lines.get(lines.size() - 1);
                    if (last.length() > 1)
                        lines.set(lines.size() - 1, last.substring(0, last.length() - 1) + "…");
                    return lines;
                }
            }
            current.append(ch);
        }
        if (!current.isEmpty() && lines.size() < maxLines) lines.add(current.toString());
        return lines;
    }

    private static String chineseNum(int n) {
        String[] digits = {"零", "一", "二", "三", "四", "五", "六", "七", "八", "九"};
        if (n < 10) return digits[Math.max(0, n)];
        if (n < 100)
            return (n / 10 == 1 ? "" : digits[n / 10]) + "十" + (n % 10 == 0 ? "" : digits[n % 10]);
        return String.valueOf(n);
    }

    private static float clamp(float v, float lo, float hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    public static Fortune demoFortune(String grade) {
        return switch (grade == null ? "上上签" : grade) {
            case "上上签" ->
                    new Fortune(
                            1,
                            "松窗听雪",
                            "上上签",
                            List.of("寒松映月雪初晴，", "远道归帆万里明。", "莫问前程何处去，", "一盏温茶待春生。"),
                            "今日气运极佳，诸事顺遂。无论是下矿寻宝、远行探索还是建屋种田，皆易得意外收获，宜大胆一试。",
                            "2026-12-06",
                            "旅人",
                            "none");
            case "上吉签" ->
                    new Fortune(
                            8,
                            "林外花沟",
                            "上吉签",
                            List.of("溪水绕林花半开，", "清风拂袖故人来。", "不须苦觅桃源路，", "步履从容福自徊。"),
                            "清风得意之象，所谋渐成。与好友同行或互访串门常有喜事相随，平稳推进手头计划最稳妥。",
                            "2026-12-06",
                            "旅人",
                            "none");
            case "中平签" ->
                    new Fortune(
                            19,
                            "静水浮萍",
                            "中平签",
                            List.of("秋水无波镜面平，", "轻舟缓渡听蛙声。", "守常自有安然意，", "不必强求风浪惊。"),
                            "平顺安稳的一日，虽无大起大落，但整理仓库、打理农田、细水长流地积累资源正合时宜。",
                            "2026-12-06",
                            "旅人",
                            "none");
            case "小凶签" ->
                    new Fortune(
                            27,
                            "雾锁寒桥",
                            "小凶签",
                            List.of("薄雾朦胧掩石桥，", "行深莫忘系归标。", "暂收锐气三分稳，", "待得云开日正高。"),
                            "略有波折之兆，下洞或进下界前记得备足火把、食物与回程手段，放慢节奏便能化险为夷。",
                            "2026-12-06",
                            "旅人",
                            "none");
            default ->
                    new Fortune(
                            36,
                            "霜夜孤灯",
                            "下下签",
                            List.of("夜深霜重瓦生寒，", "孤火摇风且自安。", "莫与强敌争寸铁，", "明朝晴色破云端。"),
                            "今日宜守不宜攻，暂避高危 Boss 与深渊险境。留在营地添柴做菜、修整装备，明日自有转机。",
                            "2026-12-06",
                            "旅人",
                            "none");
        };
    }

    private HubFortuneRevealArt() {}
}
