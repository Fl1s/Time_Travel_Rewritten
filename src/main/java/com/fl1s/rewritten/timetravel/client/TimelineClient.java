package com.fl1s.rewritten.timetravel.client;

import com.fl1s.rewritten.timetravel.TimeTravelConfig;
import com.fl1s.rewritten.timetravel.net.*;
import com.fl1s.rewritten.timetravel.net.payload.JumpRequestPayload;
import com.fl1s.rewritten.timetravel.net.payload.TimelineHistoryPayload;
import com.fl1s.rewritten.timetravel.net.payload.TimelineSyncPayload;
import com.fl1s.rewritten.timetravel.net.payload.ToggleTimelinePayload;
import com.fl1s.rewritten.timetravel.util.TimeFormat;
import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

public final class TimelineClient {
    private TimelineClient() {
    }

    private static final String CATEGORY = "key.categories.timetravel_rewritten";

    public static final KeyMapping KEY_BACK = new KeyMapping("key.timetravel_rewritten.back", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_LEFT_BRACKET, CATEGORY);
    public static final KeyMapping KEY_FORWARD = new KeyMapping("key.timetravel_rewritten.forward", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_RIGHT_BRACKET, CATEGORY);
    public static final KeyMapping KEY_CONFIRM = new KeyMapping("key.timetravel_rewritten.confirm", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_ENTER, CATEGORY);
    public static final KeyMapping KEY_CANCEL = new KeyMapping("key.timetravel_rewritten.cancel", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_BACKSPACE, CATEGORY);
    public static final KeyMapping KEY_RETURN = new KeyMapping("key.timetravel_rewritten.return", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_APOSTROPHE, CATEGORY);
    public static final KeyMapping KEY_TOGGLE = new KeyMapping("key.timetravel_rewritten.toggle", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_BACKSLASH, CATEGORY);
    public static final KeyMapping[] ALL_KEYS = {KEY_TOGGLE, KEY_RETURN, KEY_BACK, KEY_FORWARD, KEY_CONFIRM, KEY_CANCEL};

    private static final long NO_PREVIEW = -1L;

    private static final int MAX_LOCAL_HISTORY = 50;

    private record JumpRecord(long from, long to) {
    }

    private static final List<JumpRecord> history = new ArrayList<>();

    private static final ResourceLocation HUD_NORMAL_TEXTURE = ResourceLocation.fromNamespaceAndPath("timetravel_rewritten", "textures/gui/hud.png");
    //this texture is soo bad omg dont use it now its for the future
    private static final ResourceLocation HUD_NETHER_TEXTURE = ResourceLocation.fromNamespaceAndPath("timetravel_rewritten", "textures/gui/nether_hud.png");

    private static ResourceLocation getHudTexture() {
        return TimeTravelConfig.isNetherHud() ? HUD_NETHER_TEXTURE : HUD_NORMAL_TEXTURE;
    }

    private static final int TEX_W = 112;
    private static final int TEX_H = 87;
    private static final int TEX_NORMAL_V = 0;
    private static final int TEX_PREVIEW_V = 34;

    private static final int TEX_ARROW_SIZE = 7;
    private static final int TEX_ARROW_UP_U = 0;
    private static final int TEX_ARROW_UP_V = 80;
    private static final int TEX_ARROW_DOWN_U = 7;
    private static final int TEX_ARROW_DOWN_V = 80;

    private static final int PANEL_W = 112;
    private static final int PANEL_H_NORMAL = 34;
    private static final int PANEL_H_PREVIEW = 46;
    private static final int SCREEN_MARGIN = 4;
    private static final int TOP_MARGIN = 10;

    private static final int WINDOW_LEFT = 2;
    private static final int WINDOW_RIGHT = 110;
    private static final int WINDOW_TOP = 2;
    private static final int WINDOW_BOTTOM_NORMAL = 31;
    private static final int WINDOW_BOTTOM_PREVIEW = 43;
    private static final int WINDOW_FILL = 0x80000000;

    private static final int COLOR_TEXT = 0xFFE0E0E0;
    private static final int COLOR_BAR_BG = 0xFF3A3A3A;
    private static final int COLOR_START = 0xFFE0E0E0;
    private static final int COLOR_NOW = 0xFFFFFFFF;
    private static final int COLOR_PAST = 0xFF55AAFF;
    private static final int COLOR_FUTURE = 0xFFFFDD00;
    private static final int COLOR_RETURN = 0xFFAAAAAA;
    private static final int COLOR_TICK = 0x40FFFFFF;

    private static boolean running = false;
    private static long displayTick = 0;
    private static long previewTick = NO_PREVIEW;
    private static long previewVisual = NO_PREVIEW;
    private static long viewCenterVisual = Long.MIN_VALUE;
    private static long returnTick = NO_PREVIEW;
    private static boolean synced = false;
    private static int holdBack = 0;
    private static int holdForward = 0;

    private static long cachedLine1Tick = Long.MIN_VALUE;
    private static boolean cachedLine1Ticks = false;
    private static Component cachedLine1;

    public static void onSync(TimelineSyncPayload payload) {
        running = payload.isLooping();
        if (synced && Math.abs(payload.tick() - displayTick) > 40) {
            if (payload.tick() == 0 && !payload.isLooping()) {
                history.clear();
            } else {
                returnTick = displayTick;
                history.add(new JumpRecord(displayTick, payload.tick()));
                while (history.size() > MAX_LOCAL_HISTORY) history.removeFirst();
            }
        }
        synced = true;
        displayTick = payload.tick();
        if (!running) {
            previewTick = NO_PREVIEW;
            previewVisual = NO_PREVIEW;
        }
    }

    public static void onSyncHistory(TimelineHistoryPayload payload) {
        history.clear();
        long[] a = payload.jumps();
        for (int i = 0; i + 1 < a.length; i += 2) {
            history.add(new JumpRecord(a[i], a[i + 1]));
        }
        returnTick = history.isEmpty() ? NO_PREVIEW : history.getLast().from();
        synced = true;
    }

    public static void onClearChat() {
        Minecraft.getInstance().gui.getChat().clearMessages(false);
    }

    public static void reset() {
        synced = false;
        returnTick = NO_PREVIEW;
        running = false;
        displayTick = 0;
        previewTick = NO_PREVIEW;
        previewVisual = NO_PREVIEW;
        viewCenterVisual = Long.MIN_VALUE;
        holdBack = holdForward = 0;
        cachedLine1Tick = Long.MIN_VALUE;
        history.clear();
        CloneVanishFx.clear();
    }

    private static long stepTicks() {
        if (Screen.hasAltDown()) return 20L * 600;
        if (Screen.hasControlDown()) return 20L * 60;
        if (Screen.hasShiftDown()) return 20L * 10;
        return 20L;
    }

    private static void scroll(int direction) {
        long base = (previewTick == NO_PREVIEW) ? displayTick : previewTick;
        long next = Math.max(0, base + direction * stepTicks());
        previewTick = (next == displayTick) ? NO_PREVIEW : next;
    }

    private static void handleScrollKey(KeyMapping key, int direction, boolean back) {
        boolean acted = false;
        while (key.consumeClick()) {
            scroll(direction);
            acted = true;
            if (back) holdBack = 0;
            else holdForward = 0;
        }
        int held = back ? holdBack : holdForward;
        if (key.isDown()) {
            held++;
            if (!acted && held > 10 && held % 2 == 0) scroll(direction);
        } else {
            held = 0;
        }
        if (back) holdBack = held;
        else holdForward = held;
    }

    public static void clientTick(Minecraft mc) {
        if (mc.player == null || mc.level == null) {
            reset();
            return;
        }

        if (running && !mc.isPaused()) displayTick++;

        updatePreviewVisual();
        updateViewCenter();

        while (KEY_TOGGLE.consumeClick()) {
            TimelineNet.sendToServer(new ToggleTimelinePayload());
            previewTick = NO_PREVIEW;
        }

        if (!running) {
            for (KeyMapping key : ALL_KEYS) while (key.consumeClick()) { /* ignore */ }
            return;
        }

        handleScrollKey(KEY_BACK, -1, true);
        handleScrollKey(KEY_FORWARD, +1, false);
        handleReturnKey();
        handleCancelKey();
        handleConfirmKey();
    }

    private static void updatePreviewVisual() {
        if (previewTick == NO_PREVIEW) {
            previewVisual = NO_PREVIEW;
            return;
        }
        if (previewVisual == NO_PREVIEW) previewVisual = displayTick;
        long diff = previewTick - previewVisual;
        if (Math.abs(diff) <= 2) previewVisual = previewTick;
        else previewVisual += diff / 4;
    }

    private static void updateViewCenter() {
        long targetCenter = previewTick != NO_PREVIEW ? (previewVisual != NO_PREVIEW ? previewVisual : previewTick) : displayTick;

        if (viewCenterVisual == Long.MIN_VALUE) {
            viewCenterVisual = targetCenter;
            return;
        }
        long diff = targetCenter - viewCenterVisual;
        if (Math.abs(diff) <= 2) viewCenterVisual = targetCenter;
        else viewCenterVisual += diff / 4;
    }

    private static void handleReturnKey() {
        while (KEY_RETURN.consumeClick()) {
            if (returnTick != NO_PREVIEW) {
                TimelineNet.sendToServer(new JumpRequestPayload(returnTick));
                previewTick = NO_PREVIEW;
            }
        }
    }

    private static void handleCancelKey() {
        while (KEY_CANCEL.consumeClick()) {
            previewTick = NO_PREVIEW;
        }
    }

    private static void handleConfirmKey() {
        while (KEY_CONFIRM.consumeClick()) {
            if (previewTick != NO_PREVIEW) {
                TimelineNet.sendToServer(new JumpRequestPayload(previewTick));
                previewTick = NO_PREVIEW;
            }
        }
    }

    public static void render(GuiGraphics graphics, DeltaTracker deltaTracker) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui) return;
        if (!running || !TimeTravelConfig.CLIENT.showTimelineInfo.get()) return;
        if (mc.screen != null && !(mc.screen instanceof ChatScreen)) return;

        boolean showTicks = TimeTravelConfig.CLIENT.displayTimeInTicks.getAsBoolean();
        boolean previewing = previewTick != NO_PREVIEW;

        renderExpandedHud(graphics, mc, previewing, showTicks);
    }

    private static Component buildPreviewTargetLine(boolean showTicks) {
        String key = previewTick < displayTick ? "hud.timetravel_rewritten.target.past" : "hud.timetravel_rewritten.target.future";
        return Component.translatable(key, TimeFormat.format(previewTick, showTicks), TimeFormat.delta(previewTick - displayTick, showTicks));
    }

    private static void renderExpandedHud(GuiGraphics graphics, Minecraft mc, boolean previewing, boolean showTicks) {
        Component line1 = buildLine1(displayTick, showTicks);
        Component line2 = previewing ? buildPreviewTargetLine(showTicks) : null;

        int panelW = PANEL_W;
        int panelH = previewing ? PANEL_H_PREVIEW : PANEL_H_NORMAL;

        int gw = graphics.guiWidth();
        int gh = graphics.guiHeight();

        float s = TimeTravelConfig.CLIENT.hudScale.get().floatValue();
        int scaledW = (int) (panelW * s);
        int scaledH = (int) (panelH * s);

        TimeTravelConfig.HudAnchor anchor = TimeTravelConfig.CLIENT.hudAnchor.get();

        int rightMargin = SCREEN_MARGIN;
        if (anchor == TimeTravelConfig.HudAnchor.TOP_RIGHT && mc.player != null) {
            int beneficial = 0;
            int harmful = 0;
            for (var inst : mc.player.getActiveEffects()) {
                if (inst.showIcon()) {
                    if (inst.getEffect().value().isBeneficial()) beneficial++;
                    else harmful++;
                }
            }
            int maxRow = Math.max(beneficial, harmful);
            if (maxRow > 0) {
                rightMargin = maxRow * 25 + SCREEN_MARGIN;
            }
        }

        int baseX = switch (anchor) {
            case TOP_LEFT, BOTTOM_LEFT -> SCREEN_MARGIN;
            case TOP_CENTER, BOTTOM_CENTER -> (gw - scaledW) / 2;
            case TOP_RIGHT -> gw - scaledW - rightMargin;
            case BOTTOM_RIGHT -> gw - scaledW - SCREEN_MARGIN;
        };

        int bottomCenterMargin = (mc.gameMode != null && mc.gameMode.canHurtPlayer()) ? 60 : 30;
        int baseY = switch (anchor) {
            case TOP_LEFT, TOP_RIGHT, TOP_CENTER -> TOP_MARGIN;
            case BOTTOM_LEFT, BOTTOM_RIGHT -> gh - scaledH - SCREEN_MARGIN;
            case BOTTOM_CENTER -> gh - scaledH - bottomCenterMargin;
        };

        int px = Mth.clamp(baseX + TimeTravelConfig.CLIENT.hudOffsetX.get(), 0, Math.max(0, gw - scaledW));
        int py = Mth.clamp(baseY + TimeTravelConfig.CLIENT.hudOffsetY.get(), 0, Math.max(0, gh - scaledH));

        boolean scaled = Math.abs(s - 1.0f) > 1e-4f;
        if (scaled) {
            graphics.pose().pushPose();
            graphics.pose().translate(px, py, 0);
            graphics.pose().scale(s, s, 1f);
            px = 0;
            py = 0;
        }

        try {
            drawPanel(graphics, mc.font, line1, line2, previewing, px, py, panelW, panelH);
        } finally {
            if (scaled) graphics.pose().popPose();
        }
    }

    private static void drawPanel(GuiGraphics graphics, Font font, Component line1, Component line2, boolean previewing, int px, int py, int panelW, int panelH) {
        ResourceLocation tex = getHudTexture();
        int vOff = previewing ? TEX_PREVIEW_V : TEX_NORMAL_V;
        graphics.blit(tex, px, py, 0, vOff, panelW, panelH, TEX_W, TEX_H);

        int wb = previewing ? WINDOW_BOTTOM_PREVIEW : WINDOW_BOTTOM_NORMAL;
        graphics.fill(px + WINDOW_LEFT, py + WINDOW_TOP, px + WINDOW_RIGHT, py + wb, WINDOW_FILL);

        int cx = px + panelW / 2;
        drawCenteredNoShadow(graphics, font, line1, cx, py + 6, COLOR_TEXT);
        if (line2 != null) {
            drawCenteredNoShadow(graphics, font, line2, cx, py + 16, COLOR_TEXT);
        }

        long previewPos = previewing ? (previewVisual != NO_PREVIEW ? previewVisual : previewTick) : NO_PREVIEW;
        int barY = py + (previewing ? 35 : 25);
        renderTimelineBar(graphics, tex, cx, barY, panelW - 12, displayTick, viewCenterVisual, previewPos, returnTick, previewing);
    }

    private static void drawCenteredNoShadow(GuiGraphics graphics, Font font, Component text, int cx, int y, int color) {
        float baseScale = 0.85f;
        int w = font.width(text);
        float maxWidth = PANEL_W - 10;
        float textScale = (w * baseScale > maxWidth) ? (maxWidth / w) : baseScale;

        graphics.pose().pushPose();
        graphics.pose().translate(cx, y, 0);
        graphics.pose().scale(textScale, textScale, 1.0f);
        graphics.drawString(font, text, -w / 2, 0, color, false);
        graphics.pose().popPose();
    }

    private static int tickToX(long tick, long center, int cx, int width, long half) {
        long d = Math.max(-half, Math.min(half, tick - center));
        return cx + (int) Math.round(d * (width / 2.0) / half);
    }

    private static void renderTimelineBar(GuiGraphics g, ResourceLocation tex, int cx, int y, int width, long display, long center, long preview, long ret, boolean previewing) {
        if (width < 20) return;

        int x0 = cx - width / 2;
        int h = 4;
        long half = 1200L;

        g.fill(x0, y, x0 + width, y + h, COLOR_BAR_BG);

        drawTickMarks(g, cx, y, width, h, half, center, previewing);
        drawStartMarker(g, cx, y, width, h, half, center);
        drawReturnMarker(g, cx, y, width, h, half, center, ret);
        drawHistoryArrows(g, tex, cx, y, width, half, center, previewing);
        drawPreviewArrows(g, tex, cx, y, width, half, center, display, preview);
        drawNowMarker(g, cx, y, width, h, half, center, display);
    }

    private static void drawTickMarks(GuiGraphics g, int cx, int y, int width, int h, long half, long center, boolean previewing) {
        int alpha = previewing ? 0x40 : 0xFF;
        int dimTickColor = (COLOR_TICK & 0x00FFFFFF) | (alpha << 24);
        int x0 = cx - width / 2;

        g.fill(x0, y + h - 1, x0 + width, y + h, dimTickColor);

        long startTick = center - half;
        long endTick = center + half;
        long firstTick = Math.max(0, (startTick / 100) * 100);
        if (firstTick < startTick && firstTick > 0) firstTick += 100;

        for (long t = firstTick; t <= endTick; t += 100) {
            int px = cx + (int) Math.round((t - center) * (width / 2.0) / half);
            if (px < x0 || px >= x0 + width) continue;

            g.fill(px, y + h - 3, px + 1, y + h - 1, dimTickColor);
        }
    }

    private static void drawStartMarker(GuiGraphics g, int cx, int y, int width, int h, long half, long center) {
        int sx = tickToX(0, center, cx, width, half);
        g.fill(sx, y - 1, sx + 1, y + h + 1, COLOR_START);
    }

    private static void drawReturnMarker(GuiGraphics g, int cx, int y, int width, int h, long half, long center, long ret) {
        if (ret == NO_PREVIEW) return;
        int rx = tickToX(ret, center, cx, width, half);
        g.fill(rx - 1, y - 1, rx + 2, y + h + 1, COLOR_RETURN);
    }

    private static void drawNowMarker(GuiGraphics g, int cx, int y, int width, int h, long half, long center, long display) {
        int pxNow = tickToX(display, center, cx, width, half);
        g.fill(pxNow, y - 2, pxNow + 1, y + h + 2, COLOR_NOW);
    }

    private static void drawHistoryArrows(GuiGraphics g, ResourceLocation tex, int cx, int y, int width, long half, long center, boolean previewing) {
        int arrowY = y - TEX_ARROW_SIZE;
        int branchY = arrowY - 3;

        int hSize = history.size();
        for (int i = 0; i < hSize; i++) {
            JumpRecord j = history.get(i);
            int pxFrom = tickToX(j.from(), center, cx, width, half);
            int pxTo = tickToX(j.to(), center, cx, width, half);
            if (pxFrom == pxTo) continue;

            int jumpAlpha = historyArrowAlpha(i, hSize, previewing);
            int c = (j.to() < j.from() ? COLOR_PAST : COLOR_FUTURE) & 0x00FFFFFF | (jumpAlpha << 24);

            g.fill(pxFrom, arrowY, pxFrom + 1, branchY, c);
            g.fill(pxTo, arrowY, pxTo + 1, branchY, c);
            g.fill(Math.min(pxFrom, pxTo), branchY, Math.max(pxFrom, pxTo) + 1, branchY + 1, c);

            RenderSystem.setShaderColor(1f, 1f, 1f, jumpAlpha / 255f);
            g.blit(tex, pxFrom - 3, arrowY, TEX_ARROW_UP_U, TEX_ARROW_UP_V, TEX_ARROW_SIZE, TEX_ARROW_SIZE, TEX_W, TEX_H);
            g.blit(tex, pxTo - 3, arrowY, TEX_ARROW_DOWN_U, TEX_ARROW_DOWN_V, TEX_ARROW_SIZE, TEX_ARROW_SIZE, TEX_W, TEX_H);
            RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
        }
    }

    private static int historyArrowAlpha(int index, int total, boolean previewing) {
        float fade = total > 1 ? (0.15f + 0.85f * index / (float) (total - 1)) : 1.0f;
        int alpha = (int) (255 * fade);
        return previewing ? alpha / 4 : alpha;
    }

    private static void drawPreviewArrows(GuiGraphics g, ResourceLocation tex, int cx, int y, int width, long half, long center, long display, long preview) {
        if (preview == NO_PREVIEW) return;

        int arrowY = y - TEX_ARROW_SIZE;
        int branchY = arrowY - 3;

        int pxPreview = tickToX(preview, center, cx, width, half);
        int pxDisplay = tickToX(display, center, cx, width, half);
        int color = preview < display ? COLOR_PAST : COLOR_FUTURE;

        if (pxPreview != pxDisplay) {
            g.fill(pxDisplay, arrowY, pxDisplay + 1, branchY, color);
            g.fill(pxPreview, arrowY, pxPreview + 1, branchY, color);
            g.fill(Math.min(pxDisplay, pxPreview), branchY, Math.max(pxDisplay, pxPreview) + 1, branchY + 1, color);
        }

        RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
        g.blit(tex, pxDisplay - 3, arrowY, TEX_ARROW_UP_U, TEX_ARROW_UP_V, TEX_ARROW_SIZE, TEX_ARROW_SIZE, TEX_W, TEX_H);
        g.blit(tex, pxPreview - 3, arrowY, TEX_ARROW_DOWN_U, TEX_ARROW_DOWN_V, TEX_ARROW_SIZE, TEX_ARROW_SIZE, TEX_W, TEX_H);
    }

    private static Component buildLine1(long tick, boolean showTicks) {
        if (tick != cachedLine1Tick || showTicks != cachedLine1Ticks || cachedLine1 == null) {
            cachedLine1Tick = tick;
            cachedLine1Ticks = showTicks;
            cachedLine1 = Component.translatable("hud.timetravel_rewritten.time", TimeFormat.format(tick, showTicks));
        }
        return cachedLine1;
    }
}