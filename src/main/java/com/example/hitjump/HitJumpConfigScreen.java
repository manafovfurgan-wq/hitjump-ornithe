package com.example.hitjump;

import net.minecraft.client.gui.screen.Screen;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.Display;
import org.lwjgl.opengl.GL11;

import java.awt.Color;
import java.util.ArrayList;
import java.util.List;

public class HitJumpConfigScreen extends Screen {
    private static final String HEADER_TITLE = "Skill Issue+ v7.0 | Main menu";
    private static final String[] TAB_NAMES = {
            "Combat", "Movement", "Building", "Visuals", "Animations",
            "HUD", "Coach", "Analytics", "Audio", "Settings"
    };

    private static final int TAB_COMBAT = 0;
    private static final int TAB_MOVEMENT = 1;
    private static final int TAB_BUILDING = 2;
    private static final int TAB_VISUALS = 3;
    private static final int TAB_ANIMATIONS = 4;
    private static final int TAB_HUD = 5;
    private static final int TAB_COACH = 6;
    private static final int TAB_ANALYTICS = 7;
    private static final int TAB_AUDIO = 8;
    private static final int TAB_SETTINGS = 9;

    private static final String[][] SUB_TABS = {
            {},
            {"QoL & Sprint", "Delays & NoSlow"},
            {},
            {"Hitboxes & Auras", "Blocks & World", "Tags & Enchants", "Particles & Pets", "Bow & Team"},
            {},
            {"Layout & Glow", "FPS / CPS / Keys", "Potions & Doll", "Vanilla & Parody"},
            {"Style & Voice", "Focus Arrows", "Coach HUD"},
            {"Overview", "Checklist", "Combat Stats", "Habits"},
            {},
            {"Privacy & Nick", "Menu & Config"}
    };

    // Menu Position Memory (persists across menu opens)
    private static int savedActiveTab = TAB_COMBAT;
    private static final int[] savedSubTabs = new int[TAB_NAMES.length];
    private static final int[][] savedScrolls = new int[TAB_NAMES.length][6];

    // Bind targets: 1=MenuKey, 2=MenuMod, 3=GodPlace, 4=Sprint, 5=Explain, 6=FocusNext, 7=FocusAck, 8=FocusToggle
    private int waitingBindTarget = 0;
    private final boolean[] keysHeldAtClick = new boolean[256];
    private final boolean[] mouseHeldAtClick = new boolean[16];

    // Text input focus: 1=Search, 2=ParodyHeader, 3=NewParodyLine, 4=SpoofedNick
    private int focusedInput = 0;
    private String searchQuery = "";
    private String newParodyLineDraft = "";
    private final boolean[] typingKeyPrev = new boolean[256];
    private long backspaceDownMs = 0L;
    private long lastBackspaceRepeatMs = 0L;

    private final Screen parent;
    private int activeTab = TAB_COMBAT;
    private int activeSubTab = 0;
    private int scrollOffset = 0;
    private int maxScroll = 0;

    private boolean wasLeftDown = false;
    private boolean leftJustClicked = false;
    private boolean leftDown = false;
    private int activeSliderId = -1;
    private int activePickerDrag = 0;
    private boolean draggingScrollbar = false;

    private int viewX, viewY, viewW, viewH;
    private boolean mouseInViewport = false;

    private String hoveredTooltip = null;
    private int tooltipX = 0;
    private int tooltipY = 0;

    // 0=FPS, 1=CPS, 2=Keystrokes, 3=CoachTheme, 4=Scoreboard, 5=Chat, 6=Tab, 7=Potions
    private final boolean[] hudEditBgColor = new boolean[8];

    // 0=Invis, 1=Nametag, 2=HitColor, 3=BlockOutline, 4=ParodyHUD, 5=BlockOverlay
    // 6..13=HUD Text, 14..21=HUD Bg, 22=HitboxAnim, 23=BowTrail, 24=FocusArrow, 25=FocusOutline
    private final float[][] pickerHsb = new float[26][3];

    public HitJumpConfigScreen(Screen parent) {
        this.parent = parent;
    }

    @Override
    public void init() {
        this.buttons.clear();
        this.waitingBindTarget = 0;
        this.focusedInput = 0;
        this.activeSliderId = -1;
        this.activePickerDrag = 0;
        this.draggingScrollbar = false;
        HitJumpConfig c = HitJumpConfig.getInstance();
        if (c.rememberMenuPosition) {
            this.activeTab = clampInt(savedActiveTab, 0, TAB_NAMES.length - 1);
            int maxSub = Math.max(0, SUB_TABS[this.activeTab].length - 1);
            this.activeSubTab = clampInt(savedSubTabs[this.activeTab], 0, maxSub);
            this.scrollOffset = Math.max(0, savedScrolls[this.activeTab][this.activeSubTab]);
        } else {
            this.activeTab = TAB_COMBAT;
            this.activeSubTab = 0;
            this.scrollOffset = 0;
        }
        snapshotTypingKeys();
        syncPickersFromConfig();
    }

    private void syncPickersFromConfig() {
        HitJumpConfig c = HitJumpConfig.getInstance();
        rgbToPicker(0, c.invisHitboxColor);
        rgbToPicker(1, c.nametagBgColor);
        rgbToPicker(2, c.customHitColor);
        rgbToPicker(3, c.blockOutlineColor);
        rgbToPicker(4, c.parodyTextColor);
        rgbToPicker(5, c.blockOverlayColor);
        rgbToPicker(6, c.fpsColor);          rgbToPicker(14, c.fpsBgColor);
        rgbToPicker(7, c.cpsColor);          rgbToPicker(15, c.cpsBgColor);
        rgbToPicker(8, c.keystrokesColor);   rgbToPicker(16, c.keystrokesBgColor);
        rgbToPicker(9, c.bedwarsTipsColor);  rgbToPicker(17, c.bedwarsTipsBgColor);
        rgbToPicker(10, c.scoreboardColor);  rgbToPicker(18, c.scoreboardBgColor);
        rgbToPicker(11, c.chatHudColor);     rgbToPicker(19, c.chatHudBgColor);
        rgbToPicker(12, c.tabHudColor);      rgbToPicker(20, c.tabHudBgColor);
        rgbToPicker(13, c.potionHudColor);   rgbToPicker(21, c.potionHudBgColor);
        rgbToPicker(22, c.hitboxAnimColor);
        rgbToPicker(23, c.bowTrailColor);
        rgbToPicker(24, c.focusArrowsColor);
        rgbToPicker(25, c.focusArrowsOutlineColor);
    }

    private void rgbToPicker(int idx, int rgb) {
        Color.RGBtoHSB((rgb >> 16) & 0xFF, (rgb >> 8) & 0xFF, rgb & 0xFF, pickerHsb[idx]);
    }

    private void savePositionState() {
        savedActiveTab = this.activeTab;
        if (this.activeTab >= 0 && this.activeTab < TAB_NAMES.length) {
            int st = clampInt(this.activeSubTab, 0, 5);
            savedSubTabs[this.activeTab] = st;
            savedScrolls[this.activeTab][st] = Math.max(0, this.scrollOffset);
        }
    }

    @Override
    public void render(int mouseX, int mouseY, float tickDelta) {
        HitJumpConfig config = HitJumpConfig.getInstance();

        if (this.waitingBindTarget != 0) handleKeyRebinding(config);
        else handleTextTyping(config);

        boolean curLeft = false;
        try { curLeft = Mouse.isButtonDown(0); } catch (Throwable ignored) {}
        this.leftJustClicked = curLeft && !this.wasLeftDown;
        this.leftDown = curLeft;
        this.hoveredTooltip = null;

        if (!this.leftDown) {
            if (this.activeSliderId != -1 || this.activePickerDrag != 0) HitJumpConfig.save();
            this.activeSliderId = -1;
            this.activePickerDrag = 0;
            this.draggingScrollbar = false;
        }

        if (this.waitingBindTarget == 0) {
            try {
                int wheel = Mouse.getDWheel();
                if (wheel != 0) this.scrollOffset -= (wheel > 0 ? 22 : -22);
            } catch (Throwable ignored) {}
            if (this.focusedInput == 0) {
                if (isKeySafe(Keyboard.KEY_DOWN)) this.scrollOffset += 5;
                if (isKeySafe(Keyboard.KEY_UP)) this.scrollOffset -= 5;
                if (isKeySafe(Keyboard.KEY_NEXT)) this.scrollOffset += 14;
                if (isKeySafe(Keyboard.KEY_PRIOR)) this.scrollOffset -= 14;
            }
        }
        this.scrollOffset = clampInt(this.scrollOffset, 0, this.maxScroll);

        int panelW = Math.min(560, this.width - 16);
        int panelH = Math.min(324, this.height - 14);
        int panelX = (this.width - panelW) / 2;
        int panelY = (this.height - panelH) / 2;
        int headerH = 26;
        int sideW = 104;

        boolean searching = !this.searchQuery.trim().isEmpty();
        String[] subTabs = SUB_TABS[this.activeTab];
        boolean hasSubBar = !searching && subTabs.length > 0;
        int subBarH = hasSubBar ? 22 : 0;

        this.viewX = panelX + sideW + 8;
        this.viewY = panelY + headerH + 6 + subBarH;
        this.viewW = panelW - sideW - 22;
        this.viewH = panelH - headerH - 12 - subBarH;
        this.mouseInViewport = mouseX >= viewX && mouseX <= viewX + viewW && mouseY >= viewY && mouseY <= viewY + viewH;

        this.renderBackground();
        ParodyHudRenderer.renderPreview(this.width, this.height);

        fillRect(panelX - 1, panelY - 1, panelX + panelW + 1, panelY + panelH + 1, 0.30F, 0.32F, 0.36F, 0.95F);
        fillRect(panelX, panelY, panelX + panelW, panelY + panelH, 0.08F, 0.09F, 0.11F, 0.96F);

        fillRect(panelX, panelY, panelX + panelW, panelY + headerH, 0.11F, 0.12F, 0.15F, 1.0F);
        fillRect(panelX, panelY + headerH - 1, panelX + panelW, panelY + headerH, 0.25F, 0.27F, 0.32F, 1.0F);
        drawLeftText(HEADER_TITLE, panelX + 10, panelY + 9, 0xFFFFFF);

        // Search bar
        int closeX = panelX + panelW - 24;
        int closeY = panelY + 4;
        int searchW = Math.min(176, Math.max(96, panelW - 270));
        int searchX = closeX - searchW - 8;
        int searchY = panelY + 4;
        boolean hoverSearch = isInside(mouseX, mouseY, searchX, searchY, searchW, 18);
        boolean searchFocused = (this.focusedInput == 1);
        fillRect(searchX - 1, searchY - 1, searchX + searchW + 1, searchY + 19,
                searchFocused ? 0.48F : 0.24F, searchFocused ? 0.62F : 0.26F, searchFocused ? 0.85F : 0.32F, 1.0F);
        fillRect(searchX, searchY, searchX + searchW, searchY + 18, 0.06F, 0.07F, 0.09F, 1.0F);

        boolean hasSearch = !this.searchQuery.isEmpty();
        int clearSearchX = searchX + searchW - 15;
        boolean hoverClearSearch = hasSearch && isInside(mouseX, mouseY, clearSearchX, searchY, 15, 18);
        if (this.leftJustClicked) {
            if (hoverClearSearch) { this.searchQuery = ""; this.scrollOffset = 0; this.focusedInput = 1; }
            else if (hoverSearch) { this.focusedInput = 1; this.waitingBindTarget = 0; }
            else if (this.focusedInput == 1) { this.focusedInput = 0; }
        }
        String searchDisp = hasSearch
                ? trimToWidth(this.searchQuery, searchW - 22) + (searchFocused && blinkCursor() ? "_" : "")
                : (searchFocused && blinkCursor() ? "_" : "Search all options...");
        drawLeftText(searchDisp, searchX + 5, searchY + 5, hasSearch ? 0xFFFFFF : 0x7A8290);
        if (hasSearch) {
            this.drawCenteredString(this.textRenderer, "x", clearSearchX + 7, searchY + 5, hoverClearSearch ? 0xFF7070 : 0xA8B0BC);
        }

        // Close button
        boolean hoverClose = isInside(mouseX, mouseY, closeX, closeY, 18, 18);
        fillRect(closeX, closeY, closeX + 18, closeY + 18,
                hoverClose ? 0.65F : 0.20F, hoverClose ? 0.18F : 0.21F, hoverClose ? 0.18F : 0.25F, 1.0F);
        this.drawCenteredString(this.textRenderer, "X", closeX + 9, closeY + 5, 0xFFFFFF);
        if (this.leftJustClicked && hoverClose) {
            savePositionState();
            HitJumpConfig.save();
            this.minecraft.openScreen(this.parent);
            this.wasLeftDown = curLeft;
            return;
        }

        // Sidebar (10 sections, dynamically spaced to always fit cleanly)
        fillRect(panelX, panelY + headerH, panelX + sideW, panelY + panelH, 0.06F, 0.07F, 0.09F, 1.0F);
        fillRect(panelX + sideW, panelY + headerH, panelX + sideW + 1, panelY + panelH, 0.22F, 0.24F, 0.28F, 1.0F);

        int saveY = panelY + panelH - 25;
        int sideStartY = panelY + headerH + 5;
        int availSideH = Math.max(150, saveY - sideStartY - 4);
        int tabStep = Math.min(23, Math.max(17, availSideH / TAB_NAMES.length));
        int tabH = Math.max(15, tabStep - 3);

        for (int i = 0; i < TAB_NAMES.length; i++) {
            int ty = sideStartY + i * tabStep;
            boolean selected = !searching && (i == this.activeTab);
            boolean hovered = isInside(mouseX, mouseY, panelX + 5, ty, sideW - 10, tabH);
            if (selected) {
                fillRect(panelX + 5, ty, panelX + sideW - 5, ty + tabH, 0.22F, 0.26F, 0.34F, 1.0F);
                fillRect(panelX + 5, ty, panelX + 8, ty + tabH, 0.90F, 0.92F, 0.98F, 1.0F);
            } else if (hovered) {
                fillRect(panelX + 5, ty, panelX + sideW - 5, ty + tabH, 0.14F, 0.15F, 0.19F, 1.0F);
            }
            drawLeftText(TAB_NAMES[i], panelX + 13, ty + (tabH - 8) / 2, selected ? 0xFFFFFF : 0xB8BDC7);
            if (this.leftJustClicked && hovered) {
                savePositionState();
                this.activeTab = i;
                this.searchQuery = "";
                int maxSub = Math.max(0, SUB_TABS[i].length - 1);
                this.activeSubTab = config.rememberMenuPosition ? clampInt(savedSubTabs[i], 0, maxSub) : 0;
                this.scrollOffset = config.rememberMenuPosition ? Math.max(0, savedScrolls[i][this.activeSubTab]) : 0;
                this.waitingBindTarget = 0;
                this.focusedInput = 0;
            }
        }

        boolean hoverSave = isInside(mouseX, mouseY, panelX + 7, saveY, sideW - 14, 19);
        fillRect(panelX + 7, saveY, panelX + sideW - 7, saveY + 19,
                hoverSave ? 0.22F : 0.15F, hoverSave ? 0.48F : 0.36F, hoverSave ? 0.28F : 0.20F, 1.0F);
        this.drawCenteredString(this.textRenderer, "Save & Done", panelX + sideW / 2, saveY + 5, 0xFFFFFF);
        if (this.leftJustClicked && hoverSave) {
            savePositionState();
            HitJumpConfig.save();
            this.minecraft.openScreen(this.parent);
            this.wasLeftDown = curLeft;
            return;
        }

        // Pinned horizontal Sub-Tab bar
        if (hasSubBar) {
            int sbY = panelY + headerH + 5;
            int count = subTabs.length;
            int gap = 4;
            int pillW = (this.viewW - gap * (count - 1)) / count;
            for (int s = 0; s < count; s++) {
                int sx = this.viewX + s * (pillW + gap);
                int sw = (s == count - 1) ? (this.viewX + this.viewW - sx) : pillW;
                boolean sel = (s == this.activeSubTab);
                boolean hov = isInside(mouseX, mouseY, sx, sbY, sw, 18);
                fillRect(sx, sbY, sx + sw, sbY + 18,
                        sel ? 0.24F : (hov ? 0.16F : 0.11F),
                        sel ? 0.34F : (hov ? 0.18F : 0.12F),
                        sel ? 0.50F : (hov ? 0.23F : 0.16F), 1.0F);
                if (sel) fillRect(sx, sbY + 16, sx + sw, sbY + 18, 0.50F, 0.78F, 1.00F, 1.0F);
                this.drawCenteredString(this.textRenderer, trimToWidth(subTabs[s], sw - 6),
                        sx + sw / 2, sbY + 5, sel ? 0xFFFFFF : 0xB4BCC8);
                if (this.leftJustClicked && hov && !sel) {
                    savePositionState();
                    this.activeSubTab = s;
                    this.scrollOffset = config.rememberMenuPosition ? Math.max(0, savedScrolls[this.activeTab][s]) : 0;
                    this.focusedInput = 0;
                    this.waitingBindTarget = 0;
                }
            }
        }

        enableScissor(this.viewX, this.viewY, this.viewW, this.viewH);
        int startY = this.viewY - this.scrollOffset;
        int endY;
        if (searching) {
            String filter = this.searchQuery.trim().toLowerCase();
            int curY = startY;
            curY = renderCombatTab(config, this.viewX, curY, this.viewW, mouseX, mouseY, filter);
            curY = renderMovementTab(config, -1, this.viewX, curY, this.viewW, mouseX, mouseY, filter);
            curY = renderBuildingTab(config, this.viewX, curY, this.viewW, mouseX, mouseY, filter);
            curY = renderVisualsTab(config, -1, this.viewX, curY, this.viewW, mouseX, mouseY, filter);
            curY = renderAnimationsTab(config, this.viewX, curY, this.viewW, mouseX, mouseY, filter);
            curY = renderHudTab(config, -1, this.viewX, curY, this.viewW, mouseX, mouseY, filter);
            curY = renderCoachTab(config, -1, this.viewX, curY, this.viewW, mouseX, mouseY, filter);
            curY = renderAnalyticsTab(config, -1, this.viewX, curY, this.viewW, mouseX, mouseY, filter);
            curY = renderAudioTab(config, this.viewX, curY, this.viewW, mouseX, mouseY, filter);
            curY = renderSettingsTab(config, -1, this.viewX, curY, this.viewW, mouseX, mouseY, filter);
            if (curY == startY) {
                this.drawCenteredString(this.textRenderer,
                        "No options match \"" + this.searchQuery.trim() + "\"",
                        this.viewX + this.viewW / 2, startY + 24, 0x9AA2B0);
                curY = startY + 46;
            }
            endY = curY;
        } else {
            endY = renderActiveTabContent(config, this.viewX, startY, this.viewW, mouseX, mouseY);
        }
        GL11.glDisable(GL11.GL_SCISSOR_TEST);

        int contentH = endY - startY;
        this.maxScroll = Math.max(0, contentH - this.viewH);
        this.scrollOffset = clampInt(this.scrollOffset, 0, this.maxScroll);
        if (!searching) savePositionState();

        renderScrollbar(panelX + panelW - 10, this.viewY, 6, this.viewH, contentH, mouseX, mouseY);
        if (this.hoveredTooltip != null) drawInfoTooltip(this.hoveredTooltip, this.tooltipX, this.tooltipY);
        this.wasLeftDown = curLeft;
    }

    private int renderActiveTabContent(HitJumpConfig c, int x, int y, int w, int mx, int my) {
        switch (this.activeTab) {
            case TAB_COMBAT: return renderCombatTab(c, x, y, w, mx, my, "");
            case TAB_MOVEMENT: return renderMovementTab(c, this.activeSubTab, x, y, w, mx, my, "");
            case TAB_BUILDING: return renderBuildingTab(c, x, y, w, mx, my, "");
            case TAB_VISUALS: return renderVisualsTab(c, this.activeSubTab, x, y, w, mx, my, "");
            case TAB_ANIMATIONS: return renderAnimationsTab(c, x, y, w, mx, my, "");
            case TAB_HUD: return renderHudTab(c, this.activeSubTab, x, y, w, mx, my, "");
            case TAB_COACH: return renderCoachTab(c, this.activeSubTab, x, y, w, mx, my, "");
            case TAB_ANALYTICS: return renderAnalyticsTab(c, this.activeSubTab, x, y, w, mx, my, "");
            case TAB_AUDIO: return renderAudioTab(c, x, y, w, mx, my, "");
            case TAB_SETTINGS: return renderSettingsTab(c, this.activeSubTab, x, y, w, mx, my, "");
            default: return y;
        }
    }

    private boolean showSub(int sub, int target) {
        return sub < 0 || sub == target;
    }

    // ---------- 1. COMBAT ----------

    private int renderCombatTab(HitJumpConfig c, int x, int y, int w, int mx, int my, String filter) {
        if (matchesFilter(filter, "combat hitjump jump reset knockback frequency latency players")) {
            int cardH = 114;
            drawCard(x, y, w, cardH, "HitJump (Jump Reset)");
            int iy = y + 24;
            c.enabled = drawToggleRow(x + 10, iy, w - 20, "HitJump Module", c.enabled, true,
                    "Automatically jumps on combat knockback hits to reduce knockback. Ignores fall and fire damage.", mx, my);
            iy += 22;
            if (drawCycleRow(x + 10, iy, w - 20, "Trigger Target",
                    c.hitJumpPlayersOnly ? "Players Only" : "All Knockback",
                    "Players Only jumps near enemy players; All Knockback also triggers on mobs and projectiles.", mx, my)) {
                c.hitJumpPlayersOnly = !c.hitJumpPlayersOnly;
            }
            iy += 22;
            c.jumpFrequency = drawSliderRow(101, x + 10, iy, w - 20, "Jump Frequency",
                    c.jumpFrequency, 0, 100, c.jumpFrequency + "%",
                    "Chance (0-100%) to trigger a jump reset when you take knockback.", mx, my);
            iy += 22;
            c.latencyTicks = drawSliderRow(102, x + 10, iy, w - 20, "Jump Latency",
                    c.latencyTicks, 0, 10, c.latencyTicks + "t (" + (c.latencyTicks * 50) + "ms)",
                    "Optional delay in ticks before jumping after a hit (1 tick = 50 ms).", mx, my);
            y += cardH + 8;
        }
        if (matchesFilter(filter, "combat nohitdelay hit delay miss penalty click 1.8.9")) {
            int cardH = 70;
            drawCard(x, y, w, cardH, "NoHitDelay (1.8.9 Miss Fix)");
            int iy = y + 24;
            c.noHitDelayEnabled = drawToggleRow(x + 10, iy, w - 20, "NoHitDelay Module", c.noHitDelayEnabled, true,
                    "Removes 1.8.9's 10-tick left-click freeze after missing a swing while keeping GUI-close protection.", mx, my);
            iy += 22;
            c.hitDelayTicks = drawSliderRow(103, x + 10, iy, w - 20, "Hit Delay Cap",
                    c.hitDelayTicks, 0, 10, c.hitDelayTicks + "t (" + (c.hitDelayTicks * 50) + "ms)",
                    "Maximum remaining miss penalty in ticks (0t = instant 1.7-style clicking).", mx, my);
            y += cardH + 8;
        }
        return y;
    }

    // ---------- 2. MOVEMENT ----------

    private int renderMovementTab(HitJumpConfig c, int sub, int x, int y, int w, int mx, int my, String filter) {
        if (showSub(sub, 0)) {
            if (matchesFilter(filter, "movement qol keep moving gui inventory resume no scroll hotbar wheel")) {
                int cardH = 70;
                drawCard(x, y, w, cardH, "Movement & Input QoL");
                int iy = y + 24;
                c.keepMovingAfterGuiEnabled = drawToggleRow(x + 10, iy, w - 20, "Keep Moving After GUI", c.keepMovingAfterGuiEnabled, true,
                        "Resumes movement immediately when closing inventory, chests, or menus if holding WASD.", mx, my);
                iy += 22;
                c.noScrollEnabled = drawToggleRow(x + 10, iy, w - 20, "No Hotbar Scroll", c.noScrollEnabled, true,
                        "Locks hotbar wheel scrolling cleanly with zero flicker while keeping hotbar keys 1-9 instant.", mx, my);
                y += cardH + 8;
            }
            if (matchesFilter(filter, "movement togglesprint toggle sprint run hotkey keybind")) {
                int cardH = 92;
                drawCard(x, y, w, cardH, "Toggle Sprint");
                int iy = y + 24;
                c.toggleSprintEnabled = drawToggleRow(x + 10, iy, w - 20, "Toggle Sprint Module", c.toggleSprintEnabled, true,
                        "Automatically holds Sprint for you whenever you move forward.", mx, my);
                iy += 22;
                c.toggleSprintActive = drawToggleRow(x + 10, iy, w - 20, "Sprint Lock Active", c.toggleSprintActive, false,
                        "Current sprint lock state. Can also be flipped in-game with your Toggle Sprint Hotkey.", mx, my);
                iy += 22;
                drawBindRow(4, x + 10, iy, w - 20, "Toggle Sprint Hotkey", c.toggleSprintKeyCode,
                        "Key or mouse button to toggle Sprint Lock ON/OFF during gameplay.", mx, my);
                y += cardH + 8;
            }
        }
        if (showSub(sub, 1)) {
            if (matchesFilter(filter, "movement nojumpdelay jump delay cooldown ceiling")) {
                int cardH = 70;
                drawCard(x, y, w, cardH, "NoJumpDelay");
                int iy = y + 24;
                c.noJumpDelayEnabled = drawToggleRow(x + 10, iy, w - 20, "NoJumpDelay Module", c.noJumpDelayEnabled, true,
                        "Removes vanilla's 10-tick pause between consecutive jumps while holding Spacebar.", mx, my);
                iy += 22;
                c.jumpDelayTicks = drawSliderRow(201, x + 10, iy, w - 20, "Jump Cooldown Cap",
                        c.jumpDelayTicks, 0, 10, c.jumpDelayTicks + "t (" + (c.jumpDelayTicks * 50) + "ms)",
                        "Maximum delay in ticks between held jumps (0t = instant bounce).", mx, my);
                y += cardH + 8;
            }
            if (matchesFilter(filter, "movement noslow noslowdown eating bow sword block cobwebs soul sand")) {
                int cardH = 114;
                drawCard(x, y, w, cardH, "NoSlow (NoSlowDown)");
                int iy = y + 24;
                c.noSlowEnabled = drawToggleRow(x + 10, iy, w - 20, "NoSlow Module", c.noSlowEnabled, true,
                        "Prevents movement slowdown. Warning: modifies movement speed and may flag multiplayer anti-cheats.", mx, my);
                iy += 22;
                c.noSlowItems = drawToggleRow(x + 10, iy, w - 20, "Eating / Bow / Sword Block", c.noSlowItems, false,
                        "Keeps normal walking speed while eating, drinking, drawing a bow, or blocking.", mx, my);
                iy += 22;
                c.noSlowCobwebs = drawToggleRow(x + 10, iy, w - 20, "Cobwebs (SP Only)", c.noSlowCobwebs, false,
                        "Removes cobweb slowdown in singleplayer. Multiplayer servers check web speed server-side.", mx, my);
                iy += 22;
                c.noSlowSoulSand = drawToggleRow(x + 10, iy, w - 20, "Soul Sand", c.noSlowSoulSand, false,
                        "Restores full walking/sprinting velocity across Soul Sand.", mx, my);
                y += cardH + 8;
            }
        }
        return y;
    }

    // ---------- 3. BUILDING ----------

    private int renderBuildingTab(HitJumpConfig c, int x, int y, int w, int mx, int my, String filter) {
        if (matchesFilter(filter, "building godplace fastplace right click middle mouse place block delay face lock straight line indicator")) {
            int cardH = 136;
            drawCard(x, y, w, cardH, "GodPlace (Hold Key FastPlace)");
            int iy = y + 24;
            c.godPlaceEnabled = drawToggleRow(x + 10, iy, w - 20, "GodPlace Module", c.godPlaceEnabled, true,
                    "Bypasses the 4-tick block placement cooldown only while holding your dedicated GodPlace key.", mx, my);
            iy += 22;
            if (drawCycleRow(x + 10, iy, w - 20, "Placement Mode",
                    c.godPlaceMode == 1 ? "Face-Lock Line" : "Regular",
                    "Regular fast-places anywhere; Face-Lock Line locks onto the clicked block face axis for fast straight lines.", mx, my)) {
                c.godPlaceMode = (c.godPlaceMode + 1) % 2;
                HitJumpConfig.save();
            }
            iy += 22;
            c.godPlaceLockIndicator = drawToggleRow(x + 10, iy, w - 20, "Face-Lock Indicator", c.godPlaceLockIndicator, false,
                    "Shows a subtle indicator when Face-Lock Line is actively locked onto a block face.", mx, my);
            iy += 22;
            drawBindRow(3, x + 10, iy, w - 20, "GodPlace Hold Key", c.godPlaceKeyCode,
                    "Hold this key/mouse button to fast-place blocks while normal Right Click stays vanilla.", mx, my);
            iy += 22;
            c.godPlaceDelayTicks = drawSliderRow(301, x + 10, iy, w - 20, "Placement Delay",
                    c.godPlaceDelayTicks, 0, 3, c.godPlaceDelayTicks + "t (" + (c.godPlaceDelayTicks * 50) + "ms)",
                    "Cooldown between placements while held (0t = 20 blocks/sec, 3t = vanilla speed).", mx, my);
            y += cardH + 8;
        }
        return y;
    }

    // ---------- 4. VISUALS (5 Sub-Tabs) ----------

    private int renderVisualsTab(HitJumpConfig c, int sub, int x, int y, int w, int mx, int my, String filter) {
        // Sub 0: Hitboxes & Auras
        if (showSub(sub, 0)) {
            if (matchesFilter(filter, "visuals 3d glow world bloom strength opacity hitbox block outline")) {
                int cardH = 92;
                drawCard(x, y, w, cardH, "3D World Glow Engine");
                int iy = y + 24;
                c.worldGlowEnabled = drawToggleRow(x + 10, iy, w - 20, "3D World Glow", c.worldGlowEnabled, true,
                        "Adds a lightweight additive bloom around 3D Hitboxes, Block Outlines, Auras, and Teammate Locators.", mx, my);
                iy += 22;
                c.worldGlowStrength = drawSliderRow(420, x + 10, iy, w - 20, "Glow Strength",
                        c.worldGlowStrength, 1, 5, "Level " + c.worldGlowStrength,
                        "Controls glow spread/intensity from 1 (subtle) to 5 (strong bloom).", mx, my);
                iy += 22;
                c.worldGlowOpacity = drawSliderRow(421, x + 10, iy, w - 20, "Glow Opacity",
                        c.worldGlowOpacity, 0, 100, c.worldGlowOpacity + "%",
                        "Adjusts brightness/opacity of 3D glow passes.", mx, my);
                y += cardH + 8;
            }
            if (matchesFilter(filter, "visuals hitbox hitboxes wall see through walls eye line entity filter range")) {
                int cardH = 136;
                drawCard(x, y, w, cardH, "Entity Hitboxes & Eye Line");
                int iy = y + 24;
                c.wallHitboxesEnabled = drawToggleRow(x + 10, iy, w - 20, "Hitbox Wireframe", c.wallHitboxesEnabled, true,
                        "Draws crisp wireframe hitboxes around entities within your chosen render range.", mx, my);
                iy += 22;
                c.hitboxThroughWalls = drawToggleRow(x + 10, iy, w - 20, "See Through Walls", c.hitboxThroughWalls, false,
                        "When ON, hitboxes and animations show through walls. Turn OFF for line-of-sight only.", mx, my);
                iy += 22;
                c.hitboxEyeLineEnabled = drawToggleRow(x + 10, iy, w - 20, "Eye-Level Line", c.hitboxEyeLineEnabled, true,
                        "Independent toggle for the red eye-height band; works with or without the outer hitbox.", mx, my);
                iy += 22;
                String targetStr = (c.hitboxTargetMode == 1) ? "Players Only"
                        : (c.hitboxTargetMode == 2 ? "All Entities" : "Players & Mobs");
                if (drawCycleRow(x + 10, iy, w - 20, "Entity Filter", targetStr,
                        "Choose whether hitboxes and animations render on Players & Mobs, Players Only, or All Entities.", mx, my)) {
                    c.hitboxTargetMode = (c.hitboxTargetMode + 1) % 3;
                }
                iy += 22;
                c.hitboxRange = drawSliderRow(401, x + 10, iy, w - 20, "Hitbox Render Range",
                        c.hitboxRange, 4, 256, c.hitboxRange + "m",
                        "Maximum distance in blocks to render hitboxes & hitbox animations (try 8m for combat lock-on!).", mx, my);
                y += cardH + 8;
            }
            if (matchesFilter(filter, "visuals hitbox animation aura ring spiral helix halo brackets vortex radar satellites crystal shockwave opacity ease in chroma")) {
                int cardH = 332;
                drawCard(x, y, w, cardH, "Hitbox Animations (Ragebait Aura)");
                int iy = y + 24;
                c.hitboxAnimEnabled = drawToggleRow(x + 10, iy, w - 20, "Hitbox Animation", c.hitboxAnimEnabled, true,
                        "Spins animated 3D rings, spirals, or lock-on shapes around targets within Hitbox Render Range.", mx, my);
                iy += 22;
                String[] styles = {"Target Ring", "Orbiting Halo", "Double Helix", "Lock Brackets", "Vortex Rings",
                        "Radar Sweep", "Orbital Cubes", "Crystal Cage", "Shockwave"};
                if (drawCycleRow(x + 10, iy, w - 20, "Animation Style", styles[clampInt(c.hitboxAnimStyle, 0, styles.length - 1)],
                        "Cycle through 9 animated 3D hitbox aura styles (styles 6-9 expand in Wave 6).", mx, my)) {
                    c.hitboxAnimStyle = (c.hitboxAnimStyle + 1) % styles.length;
                    HitJumpConfig.save();
                }
                iy += 22;
                c.hitboxAnimSpeed = drawSliderRow(404, x + 10, iy, w - 20, "Animation Speed",
                        c.hitboxAnimSpeed, 25, 300, String.format("%.2fx", c.hitboxAnimSpeed / 100.0F),
                        "Controls how fast the aura spins or sweeps up and down.", mx, my);
                iy += 22;
                c.hitboxAnimRadiusPad = drawSliderRow(405, x + 10, iy, w - 20, "Ring Radius Pad",
                        c.hitboxAnimRadiusPad, 0, 40, String.format("+%.2fb", c.hitboxAnimRadiusPad / 100.0F),
                        "Expands the aura outward around the entity hitbox.", mx, my);
                iy += 22;
                c.hitboxAnimLineWidth = drawSliderRow(406, x + 10, iy, w - 20, "Line Thickness",
                        c.hitboxAnimLineWidth, 10, 50, String.format("%.1fpx", c.hitboxAnimLineWidth / 10.0F),
                        "Adjusts the stroke thickness of the animated shapes.", mx, my);
                iy += 22;
                c.hitboxAnimFadeIn = drawToggleRow(x + 10, iy, w - 20, "Proximity Ease-In", c.hitboxAnimFadeIn, false,
                        "Smoothly scales and fades the aura in when an entity enters your hitbox range.", mx, my);
                iy += 22;
                c.hitboxAnimEaseInMs = drawSliderRow(422, x + 10, iy, w - 20, "Ease-In Duration",
                        c.hitboxAnimEaseInMs, 0, 1500, c.hitboxAnimEaseInMs + "ms",
                        "Customize how fast or slow the aura materializes (0ms = instant, 1500ms = slow dramatic fade).", mx, my);
                iy += 22;
                c.hitboxAnimShowSelf = drawToggleRow(x + 10, iy, w - 20, "Preview on Self (F5)", c.hitboxAnimShowSelf, false,
                        "Shows the hitbox animation around your own character in third-person (F5).", mx, my);
                iy += 22;
                c.hitboxAnimChroma = drawToggleRow(x + 10, iy, w - 20, "Chroma Wave", c.hitboxAnimChroma, false,
                        "Flows a smooth rainbow wave around the ring instead of using the static color below.", mx, my);
                iy += 24;
                int[] animCol = drawInlineColorPicker(22, x + 10, iy, w - 20, c.hitboxAnimColor, c.hitboxAnimOpacity, null, mx, my);
                c.hitboxAnimColor = animCol[0];
                c.hitboxAnimOpacity = animCol[1];
                y += cardH + 8;
            }
            if (matchesFilter(filter, "visuals invisible invis entity hitbox color picker")) {
                int cardH = 136;
                drawCard(x, y, w, cardH, "Invisible Entity Hitbox Color");
                int iy = y + 24;
                c.invisHitboxEnabled = drawToggleRow(x + 10, iy, w - 20, "Highlight Invisible Entities", c.invisHitboxEnabled, true,
                        "Recolors hitboxes of players or mobs with Invisibility so they stand out immediately.", mx, my);
                iy += 24;
                c.invisHitboxColor = drawInlineColorPicker(0, x + 10, iy, w - 20, c.invisHitboxColor, -1, null, mx, my)[0];
                y += cardH + 8;
            }
        }

        // Sub 1: Blocks & World
        if (showSub(sub, 1)) {
            if (matchesFilter(filter, "visuals block outline highlight accurate full cube thickness width opacity color")) {
                int cardH = 202;
                drawCard(x, y, w, cardH, "Custom Block Outline");
                int iy = y + 24;
                c.blockOutlineEnabled = drawToggleRow(x + 10, iy, w - 20, "Custom Block Outline", c.blockOutlineEnabled, true,
                        "Draws a customizable colored outline around the block your crosshair is pointing at.", mx, my);
                iy += 22;
                if (drawCycleRow(x + 10, iy, w - 20, "Outline Shape Mode",
                        c.blockOutlineFullBlock ? "Full Block" : "Accurate",
                        "Accurate hugs exact slabs/stairs/chests/beds; Full Block always draws a full 1x1x1 cube.", mx, my)) {
                    c.blockOutlineFullBlock = !c.blockOutlineFullBlock;
                    HitJumpConfig.save();
                }
                iy += 22;
                c.blockOutlineWidth = drawSliderRow(403, x + 10, iy, w - 20, "Outline Thickness",
                        c.blockOutlineWidth, 5, 80, String.format("%.1fpx", c.blockOutlineWidth / 10.0F),
                        "Adjusts the line thickness of the targeted block outline (0.5px to 8.0px).", mx, my);
                iy += 24;
                int[] outCol = drawInlineColorPicker(3, x + 10, iy, w - 20, c.blockOutlineColor, c.blockOutlineOpacity, null, mx, my);
                c.blockOutlineColor = outCol[0];
                c.blockOutlineOpacity = outCol[1];
                y += cardH + 8;
            }
            if (matchesFilter(filter, "visuals block overlay fill face cube blending normal additive invert opacity")) {
                int cardH = 202;
                drawCard(x, y, w, cardH, "Custom Block Overlay");
                int iy = y + 24;
                c.blockOverlayEnabled = drawToggleRow(x + 10, iy, w - 20, "Block Overlay Fill", c.blockOverlayEnabled, true,
                        "Fills the aimed block with a translucent highlight using your chosen color, opacity, and blend mode.", mx, my);
                iy += 22;
                if (drawCycleRow(x + 10, iy, w - 20, "Overlay Display",
                        c.blockOverlayFaceOnly ? "Block Face" : "Full Cube",
                        "Block Face highlights only the side you aim at; Full Cube renders a see-through highlighted cube.", mx, my)) {
                    c.blockOverlayFaceOnly = !c.blockOverlayFaceOnly;
                    HitJumpConfig.save();
                }
                iy += 22;
                String blendLabel = (c.blockOverlayBlendMode == 1) ? "Additive"
                        : (c.blockOverlayBlendMode == 2 ? "Invert" : "Normal");
                if (drawCycleRow(x + 10, iy, w - 20, "Blending Mode", blendLabel,
                        "Normal = standard translucency; Additive = luminous glow; Invert = high-contrast color flip.", mx, my)) {
                    c.blockOverlayBlendMode = (c.blockOverlayBlendMode + 1) % 3;
                    HitJumpConfig.save();
                }
                iy += 24;
                int[] ovCol = drawInlineColorPicker(5, x + 10, iy, w - 20, c.blockOverlayColor, c.blockOverlayOpacity, null, mx, my);
                c.blockOverlayColor = ovCol[0];
                c.blockOverlayOpacity = ovCol[1];
                y += cardH + 8;
            }
            if (matchesFilter(filter, "visuals time changer weather sky day night sunset noon rain thunder clear snow")) {
                int cardH = 114;
                drawCard(x, y, w, cardH, "Time & Weather Changer");
                int iy = y + 24;
                c.timeChangerEnabled = drawToggleRow(x + 10, iy, w - 20, "Client Time Changer", c.timeChangerEnabled, true,
                        "Locks the skybox to your preferred time of day client-side regardless of server time.", mx, my);
                iy += 22;
                if (drawCycleRow(x + 10, iy, w - 20, "Time Preset", formatTimePreset(c.customTimeTicks),
                        "Quickly cycle between Dawn (1000), Noon (6000), Sunset (12500), and Midnight (18000).", mx, my)) {
                    c.customTimeTicks = nextTimePreset(c.customTimeTicks);
                    HitJumpConfig.save();
                }
                iy += 22;
                c.customTimeTicks = drawSliderRow(411, x + 10, iy, w - 20, "Exact Time",
                        c.customTimeTicks, 0, 24000, c.customTimeTicks + "t",
                        "Fine-tune the exact sky time in ticks (0-24000).", mx, my);
                iy += 22;
                String[] weathers = {"Server Default", "Clear", "Rain", "Thunder", "Snow"};
                if (drawCycleRow(x + 10, iy, w - 20, "Weather Changer", weathers[clampInt(c.weatherMode, 0, 4)],
                        "Override local weather to Clear, Rain, Thunder, or All-Biome Snow.", mx, my)) {
                    c.weatherMode = (c.weatherMode + 1) % 5;
                    HitJumpConfig.save();
                }
                y += cardH + 8;
            }
            if (matchesFilter(filter, "visuals night vision fullbright gamma brightness center inventory potion shift parallax fix camera")) {
                int cardH = 92;
                drawCard(x, y, w, cardH, "Lighting, Interface & Camera");
                int iy = y + 24;
                c.nightVisionEnabled = drawToggleRow(x + 10, iy, w - 20, "Night Vision (Fullbright)", c.nightVisionEnabled, true,
                        "Boosts client brightness to maximum so caves, shadows, and night maps are fully lit.", mx, my);
                iy += 22;
                c.centerInventoryEnabled = drawToggleRow(x + 10, iy, w - 20, "Center Inventory (No Shift)", c.centerInventoryEnabled, true,
                        "Keeps your inventory centered instead of pushing it right when potion effects are active.", mx, my);
                iy += 22;
                c.parallaxFixEnabled = drawToggleRow(x + 10, iy, w - 20, "Parallax Fix (MC-1846)", c.parallaxFixEnabled, true,
                        "Removes 1.8.9's -0.1 block backward first-person camera offset for true eye alignment.", mx, my);
                y += cardH + 8;
            }
        }

        // Sub 2: Tags & Enchants
        if (showSub(sub, 2)) {
            if (matchesFilter(filter, "visuals nametag nametags double override vanilla filter holograms background color opacity")) {
                int cardH = 246;
                drawCard(x, y, w, cardH, "Wall Nametags & Entity Filter");
                int iy = y + 24;
                c.wallNametagsEnabled = drawToggleRow(x + 10, iy, w - 20, "Through-Wall Nametags", c.wallNametagsEnabled, true,
                        "Draws crisp nametags visible through walls and terrain.", mx, my);
                iy += 22;
                c.overrideVanillaNametags = drawToggleRow(x + 10, iy, w - 20, "Override Vanilla Names", c.overrideVanillaNametags, false,
                        "Hides Minecraft's duplicate default nametag layer so only your custom nametag appears.", mx, my);
                iy += 22;
                String ntFilter = (c.nametagTargetMode == 1) ? "Players Only"
                        : (c.nametagTargetMode == 2 ? "All Entities" : "Players & Mobs");
                if (drawCycleRow(x + 10, iy, w - 20, "Nametag Entity Filter", ntFilter,
                        "Controls which entities get custom nametags and distance tags.", mx, my)) {
                    c.nametagTargetMode = (c.nametagTargetMode + 1) % 3;
                    HitJumpConfig.save();
                }
                iy += 22;
                c.nametagIgnoreHolograms = drawToggleRow(x + 10, iy, w - 20, "Ignore Holograms", c.nametagIgnoreHolograms, false,
                        "Skips ArmorStand holograms (Bedwars shop/generator text) from through-wall tags.", mx, my);
                iy += 22;
                c.nametagRange = drawSliderRow(402, x + 10, iy, w - 20, "Nametag Render Range",
                        c.nametagRange, 8, 256, c.nametagRange + "m",
                        "Maximum distance to render through-wall nametags and TNT timers.", mx, my);
                iy += 24;
                int[] tagCol = drawInlineColorPicker(1, x + 10, iy, w - 20, c.nametagBgColor, c.nametagBgOpacity,
                        NickSpoofer.sanitize("Thewier"), mx, my);
                c.nametagBgColor = tagCol[0];
                c.nametagBgOpacity = tagCol[1];
                y += cardH + 8;
            }
            if (matchesFilter(filter, "visuals distance standalone meters blocks range offset padding")) {
                int cardH = 114;
                drawCard(x, y, w, cardH, "Standalone Player Distance Tag");
                int iy = y + 24;
                c.showDistanceTag = drawToggleRow(x + 10, iy, w - 20, "Player Distance Tag", c.showDistanceTag, true,
                        "Independent distance readout above entities—works even when Through-Wall Nametags are OFF.", mx, my);
                iy += 22;
                c.distanceRange = drawSliderRow(414, x + 10, iy, w - 20, "Distance Range",
                        c.distanceRange, 8, 256, c.distanceRange + "m",
                        "Maximum distance at which the standalone distance tag renders.", mx, my);
                iy += 22;
                c.distanceOffsetY = drawSliderRow(415, x + 10, iy, w - 20, "Vertical Padding",
                        c.distanceOffsetY, -24, 24, (c.distanceOffsetY >= 0 ? "+" : "") + c.distanceOffsetY + "px",
                        "Nudges the distance tag higher (+px) or lower (-px) relative to the entity's name.", mx, my);
                iy += 22;
                if (drawCycleRow(x + 10, iy, w - 20, "Distance Unit",
                        c.distanceUnitBlocks ? "B (Blocks)" : "M (Meters)",
                        "Switch the distance suffix between M (Meters) and B (Blocks).", mx, my)) {
                    c.distanceUnitBlocks = !c.distanceUnitBlocks;
                }
                y += cardH + 8;
            }
            if (matchesFilter(filter, "visuals armor weapon sharpness enchantment info protection range padding tnt fuse timer")) {
                int cardH = 136;
                drawCard(x, y, w, cardH, "Enchantment Info & TNT Timer");
                int iy = y + 24;
                c.armorEnchantInfoEnabled = drawToggleRow(x + 10, iy, w - 20, "Enchantment Info", c.armorEnchantInfoEnabled, true,
                        "Shows equipped armor protection (e.g. P2) and held weapon enchants above nearby players.", mx, my);
                iy += 22;
                c.enchantShowWeapon = drawToggleRow(x + 10, iy, w - 20, "Show Held Sharpness", c.enchantShowWeapon, false,
                        "Adds held sword/bow enchants (S1-S5, KB, FA, Power) next to armor levels.", mx, my);
                iy += 22;
                c.enchantRange = drawSliderRow(416, x + 10, iy, w - 20, "Enchant Render Range",
                        c.enchantRange, 4, 128, c.enchantRange + "m",
                        "Controls how far away enchantment info stays visible.", mx, my);
                iy += 22;
                c.enchantOffsetY = drawSliderRow(417, x + 10, iy, w - 20, "Enchant Vertical Pad",
                        c.enchantOffsetY, -24, 24, (c.enchantOffsetY >= 0 ? "+" : "") + c.enchantOffsetY + "px",
                        "Moves enchantment info higher (+px) or closer/below (-px) relative to the player name.", mx, my);
                iy += 22;
                c.tntTimerEnabled = drawToggleRow(x + 10, iy, w - 20, "TNT Fuse Countdown Tag", c.tntTimerEnabled, true,
                        "Displays a live color-coded countdown timer directly above ignited TNT.", mx, my);
                y += cardH + 8;
            }
            if (matchesFilter(filter, "visuals custom hit color damage flash tint opacity picker")) {
                int cardH = 158;
                drawCard(x, y, w, cardH, "Custom Hit Color");
                int iy = y + 24;
                c.customHitColorEnabled = drawToggleRow(x + 10, iy, w - 20, "Custom Hit Color", c.customHitColorEnabled, true,
                        "Highlights damaged players and mobs with your custom color and opacity.", mx, my);
                iy += 24;
                int[] hitCol = drawInlineColorPicker(2, x + 10, iy, w - 20, c.customHitColor, c.customHitOpacity, null, mx, my);
                c.customHitColor = hitCol[0];
                c.customHitOpacity = hitCol[1];
                y += cardH + 8;
            }
        }

        // Sub 3: Particles & Pets
        if (showSub(sub, 3)) {
            if (matchesFilter(filter, "visuals particle optimizer sharpness crit crits always show size scale amount")) {
                int cardH = 180;
                drawCard(x, y, w, cardH, "Particle Optimizer (Sharpness & Crits)");
                int iy = y + 24;
                c.particleOptEnabled = drawToggleRow(x + 10, iy, w - 20, "Particle Optimizer", c.particleOptEnabled, true,
                        "Customize the amount and size of Sharpness and Critical Hit particles on melee hits.", mx, my);
                iy += 22;
                c.critAlwaysShow = drawToggleRow(x + 10, iy, w - 20, "Always Crit Particles", c.critAlwaysShow, false,
                        "Always spawns client-side critical hit particles on every melee hit (activates in Wave 6).", mx, my);
                iy += 22;
                c.critParticleAmount = drawSliderRow(407, x + 10, iy, w - 20, "Crit Amount",
                        c.critParticleAmount, 0, 500, c.critParticleAmount + "%",
                        "Scales critical hit particle count from 0% (off) up to 500% (5x).", mx, my);
                iy += 22;
                c.critParticleScale = drawSliderRow(408, x + 10, iy, w - 20, "Crit Size",
                        c.critParticleScale, 25, 250, String.format("%.2fx", c.critParticleScale / 100.0F),
                        "Scales critical hit particle size from 0.25x to 2.50x.", mx, my);
                iy += 22;
                c.sharpAlwaysShow = drawToggleRow(x + 10, iy, w - 20, "Always Sharpness Particles", c.sharpAlwaysShow, false,
                        "Always spawns client-side Sharpness particles on hits even on unenchanted swords (Wave 6).", mx, my);
                iy += 22;
                c.sharpParticleAmount = drawSliderRow(409, x + 10, iy, w - 20, "Sharpness Amount",
                        c.sharpParticleAmount, 0, 500, c.sharpParticleAmount + "%",
                        "Scales Sharpness/enchant hit particle count from 0% (off) up to 500% (5x).", mx, my);
                iy += 22;
                c.sharpParticleScale = drawSliderRow(410, x + 10, iy, w - 20, "Sharpness Size",
                        c.sharpParticleScale, 25, 250, String.format("%.2fx", c.sharpParticleScale / 100.0F),
                        "Scales Sharpness/enchant hit particle size from 0.25x to 2.50x.", mx, my);
                y += cardH + 8;
            }
            if (matchesFilter(filter, "visuals companion pets black baby bunny rabbit small dragon follower hide first person f5")) {
                int cardH = 136;
                drawCard(x, y, w, cardH, "Companion Pets (Client-Side)");
                int iy = y + 24;
                c.petBunnyEnabled = drawToggleRow(x + 10, iy, w - 20, "Black Baby Bunny", c.petBunnyEnabled, true,
                        "Spawns a client-side black baby bunny that hops behind you everywhere (only visible to you).", mx, my);
                iy += 22;
                c.petBunnyScale = drawSliderRow(412, x + 10, iy, w - 20, "Bunny Size",
                        c.petBunnyScale, 50, 200, c.petBunnyScale + "%",
                        "Resizes your baby bunny companion from 50% to 200%.", mx, my);
                iy += 22;
                c.petDragonEnabled = drawToggleRow(x + 10, iy, w - 20, "Small Flapping Dragon", c.petDragonEnabled, true,
                        "Spawns a miniature flapping Ender-style dragon that flies beside your shoulder everywhere.", mx, my);
                iy += 22;
                c.petDragonScale = drawSliderRow(413, x + 10, iy, w - 20, "Dragon Size",
                        c.petDragonScale, 50, 200, c.petDragonScale + "%",
                        "Resizes your flying dragon companion from 50% to 200%.", mx, my);
                iy += 22;
                boolean hideFirstPerson = !c.petsShowFirstPerson;
                hideFirstPerson = drawToggleRow(x + 10, iy, w - 20, "Hide in 1st-Person (F5 Only)", hideFirstPerson, false,
                        "When ON, pets stay completely hidden in first-person and only appear when you press F5.", mx, my);
                c.petsShowFirstPerson = !hideFirstPerson;
                y += cardH + 8;
            }
        }

        // Sub 4: Bow & Team
        if (showSub(sub, 4)) {
            if (matchesFilter(filter, "visuals teammate locator icon bedwars through blocks walls distance")) {
                int cardH = 92;
                drawCard(x, y, w, cardH, "Teammate Locator Icon (Through Blocks)");
                int iy = y + 24;
                c.teamLocatorEnabled = drawToggleRow(x + 10, iy, w - 20, "Teammate Locator", c.teamLocatorEnabled, true,
                        "Shows a crisp team-colored diamond & chevron icon above your teammates visible through blocks.", mx, my);
                iy += 22;
                c.teamLocatorSize = drawSliderRow(423, x + 10, iy, w - 20, "Icon Size",
                        c.teamLocatorSize, 50, 200, c.teamLocatorSize + "%",
                        "Resizes the floating teammate marker icon.", mx, my);
                iy += 22;
                c.teamLocatorShowDist = drawToggleRow(x + 10, iy, w - 20, "Show Distance Under Icon", c.teamLocatorShowDist, false,
                        "Displays live distance in meters/blocks right underneath the teammate icon.", mx, my);
                y += cardH + 8;
            }
            if (matchesFilter(filter, "visuals bow trajectory arrow trail animation impact landing prediction color chroma")) {
                int cardH = 224;
                drawCard(x, y, w, cardH, "Bow Trajectory & Arrow Trails");
                int iy = y + 24;
                c.bowTrajectoryEnabled = drawToggleRow(x + 10, iy, w - 20, "Bow Trajectory & Impact", c.bowTrajectoryEnabled, true,
                        "Shows predicted arrow arc and exact landing ring while drawing a bow (renders in Wave 6).", mx, my);
                iy += 22;
                c.bowTrailsEnabled = drawToggleRow(x + 10, iy, w - 20, "Arrow Trail Animation", c.bowTrailsEnabled, true,
                        "Draws a glowing tapered 3D ribbon behind arrows in flight (renders in Wave 6).", mx, my);
                iy += 22;
                c.bowTrailLength = drawSliderRow(424, x + 10, iy, w - 20, "Trail Length",
                        c.bowTrailLength, 8, 60, c.bowTrailLength + " pts",
                        "Controls how long the animated trail ribbon follows behind each flying arrow.", mx, my);
                iy += 22;
                c.bowTrailChroma = drawToggleRow(x + 10, iy, w - 20, "Chroma Wave", c.bowTrailChroma, false,
                        "Flows a smooth rainbow wave along arrow trails and bow trajectory.", mx, my);
                iy += 24;
                int[] bowCol = drawInlineColorPicker(23, x + 10, iy, w - 20, c.bowTrailColor, c.bowTrailOpacity, null, mx, my);
                c.bowTrailColor = bowCol[0];
                c.bowTrailOpacity = bowCol[1];
                y += cardH + 8;
            }
        }
        return y;
    }

    // ---------- 5. ANIMATIONS ----------

    private int renderAnimationsTab(HitJumpConfig c, int x, int y, int w, int mx, int my, String filter) {
        if (matchesFilter(filter, "animations 1.7 swap dip blockhit sword smooth sneak head position fix viewmodel")) {
            int cardH = 114;
            drawCard(x, y, w, cardH, "1.7 & Viewmodel Animations");
            int iy = y + 24;
            c.noSwapDipEnabled = drawToggleRow(x + 10, iy, w - 20, "No Item-Swap Dip Animation", c.noSwapDipEnabled, true,
                    "Stops your held item from dropping down and popping up when rapidly switching hotbar slots.", mx, my);
            iy += 22;
            c.blockhitAnimEnabled = drawToggleRow(x + 10, iy, w - 20, "1.7 Blockhit Sword Animation", c.blockhitAnimEnabled, true,
                    "Restores the 1.7 visual sword swing while blocking (100% client-side, zero extra packets).", mx, my);
            iy += 22;
            c.smoothSneakEnabled = drawToggleRow(x + 10, iy, w - 20, "1.7 Smooth Sneak", c.smoothSneakEnabled, true,
                    "Smoothly animates your eye height when crouching instead of 1.8.9's instant snap.", mx, my);
            iy += 22;
            c.headFixEnabled = drawToggleRow(x + 10, iy, w - 20, "1.7 Head Position Fix", c.headFixEnabled, true,
                    "Fixes MC-67665 so your entity head yaw stays synced with your crosshair on fast flicks.", mx, my);
            y += cardH + 8;
        }
        return y;
    }

    // ---------- 6. HUD (4 Sub-Tabs) ----------

    private interface HudWidgetConsumer {
        void apply(boolean enabled, int scale, boolean chroma, int textColor, int bgColor, int bgOpacity);
    }

    private int renderHudTab(final HitJumpConfig c, int sub, int x, int y, int w, int mx, int my, String filter) {
        if (showSub(sub, 0)) {
            if (matchesFilter(filter, "hud layout editor drag move resize position location")) {
                int cardH = 54;
                drawCard(x, y, w, cardH, "HUD Layout Editor");
                int by = y + 24;
                boolean hoverEdit = this.mouseInViewport && isInside(mx, my, x + 10, by, w - 20, 20);
                fillRect(x + 10, by, x + w - 10, by + 20,
                        hoverEdit ? 0.28F : 0.20F, hoverEdit ? 0.46F : 0.34F, hoverEdit ? 0.72F : 0.56F, 1.0F);
                this.drawCenteredString(this.textRenderer, "Edit HUD Layout (Drag & Resize All 16 Widgets)",
                        x + w / 2, by + 6, 0xFFFFFF);
                if (this.leftJustClicked && hoverEdit) {
                    savePositionState();
                    HitJumpConfig.save();
                    this.minecraft.openScreen(new HudEditorScreen(this));
                }
                y += cardH + 8;
            }
            if (matchesFilter(filter, "hud glow bloom effect intensity strength opacity")) {
                int cardH = 92;
                drawCard(x, y, w, cardH, "Universal HUD Glow Engine");
                int iy = y + 24;
                c.hudGlowEnabled = drawToggleRow(x + 10, iy, w - 20, "HUD Glow Effect", c.hudGlowEnabled, true,
                        "Wraps HUD widgets (FPS, CPS, Keystrokes, Potions, Coach Boxes, Focus Arrows) in a soft additive glow.", mx, my);
                iy += 22;
                c.hudGlowStrength = drawSliderRow(540, x + 10, iy, w - 20, "Glow Strength",
                        c.hudGlowStrength, 1, 5, "Level " + c.hudGlowStrength,
                        "Adjusts glow size from 1 (subtle halo) to 5 (wide bloom).", mx, my);
                iy += 22;
                c.hudGlowOpacity = drawSliderRow(541, x + 10, iy, w - 20, "Glow Opacity",
                        c.hudGlowOpacity, 0, 100, c.hudGlowOpacity + "%",
                        "Controls opacity of the additive glow behind HUD elements.", mx, my);
                y += cardH + 8;
            }
        }

        if (showSub(sub, 1)) {
            if (matchesFilter(filter, "hud fps frames counter color chroma scale background opacity")) {
                y = renderHudWidgetCard(0, "FPS Counter", x, y, w, mx, my,
                        c.fpsHudEnabled, c.fpsScale, c.fpsChroma, c.fpsColor, c.fpsBgColor, c.fpsBgOpacity,
                        "Displays your live framerate on the HUD.", 0, null,
                        new HudWidgetConsumer() {
                            public void apply(boolean en, int sc, boolean ch, int tc, int bc, int bo) {
                                c.fpsHudEnabled = en; c.fpsScale = sc; c.fpsChroma = ch;
                                c.fpsColor = tc; c.fpsBgColor = bc; c.fpsBgOpacity = bo;
                            }
                        });
            }
            if (matchesFilter(filter, "hud cps clicks per second lmb rmb left right mouse color chroma scale")) {
                y = renderHudWidgetCard(1, "CPS Counter", x, y, w, mx, my,
                        c.cpsHudEnabled, c.cpsScale, c.cpsChroma, c.cpsColor, c.cpsBgColor, c.cpsBgOpacity,
                        "Tracks live clicks per second over a rolling 1-second window.", 22,
                        new Runnable() {
                            public void run() {
                                String modeStr = (c.cpsMode == 1) ? "LMB Only" : (c.cpsMode == 2 ? "RMB Only" : "LMB | RMB");
                                if (drawCycleRow(extraX, extraY, extraW, "Click Display Mode", modeStr,
                                        "Choose between both buttons (LMB | RMB), Left Click only, or Right Click only.", extraMx, extraMy)) {
                                    c.cpsMode = (c.cpsMode + 1) % 3;
                                    HitJumpConfig.save();
                                }
                            }
                        },
                        new HudWidgetConsumer() {
                            public void apply(boolean en, int sc, boolean ch, int tc, int bc, int bo) {
                                c.cpsHudEnabled = en; c.cpsScale = sc; c.cpsChroma = ch;
                                c.cpsColor = tc; c.cpsBgColor = bc; c.cpsBgOpacity = bo;
                            }
                        });
            }
            if (matchesFilter(filter, "hud keystrokes wasd lmb rmb spacebar split pieces separate modular cps")) {
                y = renderHudWidgetCard(2, "Keystrokes (Modular)", x, y, w, mx, my,
                        c.keystrokesEnabled, c.keystrokesScale, c.keystrokesChroma, c.keystrokesColor, c.keystrokesBgColor, c.keystrokesBgOpacity,
                        "Toggle WASD, LMB/RMB, and Spacebar individually—or split them into separate draggable pieces.", 110,
                        new Runnable() {
                            public void run() {
                                c.keystrokesShowWasd = drawToggleRow(extraX, extraY, extraW, "Show W A S D", c.keystrokesShowWasd, false,
                                        "Shows W, A, S, D keys (turn Mouse & Space OFF for pure WASD-only keystrokes).", extraMx, extraMy);
                                c.keystrokesShowMouse = drawToggleRow(extraX, extraY + 22, extraW, "Show LMB / RMB", c.keystrokesShowMouse, false,
                                        "Shows Left and Right Mouse button boxes.", extraMx, extraMy);
                                c.keystrokesShowCps = drawToggleRow(extraX, extraY + 44, extraW, "Show CPS on LMB/RMB", c.keystrokesShowCps, false,
                                        "Displays live left and right click CPS inside LMB and RMB boxes.", extraMx, extraMy);
                                c.keystrokesShowSpace = drawToggleRow(extraX, extraY + 66, extraW, "Show Spacebar", c.keystrokesShowSpace, false,
                                        "Shows the Spacebar box.", extraMx, extraMy);
                                c.keystrokesSplitPieces = drawToggleRow(extraX, extraY + 88, extraW, "Separate Draggable Pieces", c.keystrokesSplitPieces, false,
                                        "Splits WASD, LMB/RMB, and Spacebar into 3 independent pieces inside Edit HUD Layout.", extraMx, extraMy);
                            }
                        },
                        new HudWidgetConsumer() {
                            public void apply(boolean en, int sc, boolean ch, int tc, int bc, int bo) {
                                c.keystrokesEnabled = en; c.keystrokesScale = sc; c.keystrokesChroma = ch;
                                c.keystrokesColor = tc; c.keystrokesBgColor = bc; c.keystrokesBgOpacity = bo;
                            }
                        });
            }
        }

        if (showSub(sub, 2)) {
            if (matchesFilter(filter, "hud potion effects status timer blink align right infinite color chroma scale")) {
                y = renderHudWidgetCard(7, "Potion Effects HUD", x, y, w, mx, my,
                        c.potionHudEnabled, c.potionHudScale, c.potionHudChroma, c.potionHudColor, c.potionHudBgColor, c.potionHudBgOpacity,
                        "Displays all active potion effects, Roman levels, and live MM:SS timers on your HUD.", 66,
                        new Runnable() {
                            public void run() {
                                if (drawCycleRow(extraX, extraY, extraW, "Alignment",
                                        c.potionHudRightAlign ? "Right-Aligned" : "Left-Aligned",
                                        "Aligns effect text and color bars to the left or right edge of the widget.", extraMx, extraMy)) {
                                    c.potionHudRightAlign = !c.potionHudRightAlign;
                                    HitJumpConfig.save();
                                }
                                c.potionHudLowTimeBlink = drawToggleRow(extraX, extraY + 22, extraW, "Low-Time Blink (<10s)", c.potionHudLowTimeBlink, false,
                                        "Flashes effects red/yellow when under 10 seconds remain.", extraMx, extraMy);
                                c.potionHudHideInfinite = drawToggleRow(extraX, extraY + 44, extraW, "Hide Infinite Effects", c.potionHudHideInfinite, false,
                                        "Hides permanent/infinite duration effects (**:**) to keep the list clean.", extraMx, extraMy);
                            }
                        },
                        new HudWidgetConsumer() {
                            public void apply(boolean en, int sc, boolean ch, int tc, int bc, int bo) {
                                c.potionHudEnabled = en; c.potionHudScale = sc; c.potionHudChroma = ch;
                                c.potionHudColor = tc; c.potionHudBgColor = bc; c.potionHudBgOpacity = bo;
                            }
                        });
            }
            if (matchesFilter(filter, "hud paper doll mini player bedrock skin cape animation")) {
                int cardH = 92;
                drawCard(x, y, w, cardH, "Bedrock Mini-Player (Paper Doll)");
                int iy = y + 24;
                c.paperDollEnabled = drawToggleRow(x + 10, iy, w - 20, "Mini-Player HUD", c.paperDollEnabled, true,
                        "Renders a live mini version of your character on the HUD with your skin and movement animations.", mx, my);
                iy += 22;
                if (drawCycleRow(x + 10, iy, w - 20, "Display Mode",
                        c.paperDollDynamic ? "Bedrock Dynamic" : "Always Visible",
                        "Bedrock Dynamic pops out while moving/sneaking/jumping and hides when idle.", mx, my)) {
                    c.paperDollDynamic = !c.paperDollDynamic;
                    HitJumpConfig.save();
                }
                iy += 22;
                c.paperDollScale = drawSliderRow(510, x + 10, iy, w - 20, "Model Scale",
                        c.paperDollScale, 50, 200, String.format("%.2fx", c.paperDollScale / 100.0F),
                        "Resizes the mini-player model.", mx, my);
                y += cardH + 8;
            }
        }

        if (showSub(sub, 3)) {
            if (matchesFilter(filter, "hud scoreboard sidebar numbers color chroma scale")) {
                y = renderHudWidgetCard(4, "Custom Scoreboard", x, y, w, mx, my,
                        c.scoreboardHudEnabled, c.scoreboardScale, c.scoreboardChroma, c.scoreboardColor, c.scoreboardBgColor, c.scoreboardBgOpacity,
                        "Draws a customizable, movable Sidebar scoreboard.", 22,
                        new Runnable() {
                            public void run() {
                                c.scoreboardHideNumbers = drawToggleRow(extraX, extraY, extraW, "Hide Red Numbers", c.scoreboardHideNumbers, false,
                                        "Removes the red line numbers on the right side of the scoreboard.", extraMx, extraMy);
                            }
                        },
                        new HudWidgetConsumer() {
                            public void apply(boolean en, int sc, boolean ch, int tc, int bc, int bo) {
                                c.scoreboardHudEnabled = en; c.scoreboardScale = sc; c.scoreboardChroma = ch;
                                c.scoreboardColor = tc; c.scoreboardBgColor = bc; c.scoreboardBgOpacity = bo;
                            }
                        });
            }
            if (matchesFilter(filter, "hud chat box background opacity transparent color chroma lines")) {
                y = renderHudWidgetCard(5, "Custom Chat Box", x, y, w, mx, my,
                        c.chatHudEnabled, c.chatHudScale, c.chatHudChroma, c.chatHudColor, c.chatHudBgColor, c.chatHudBgOpacity,
                        "Renders recent chat with adjustable background transparency.", 22,
                        new Runnable() {
                            public void run() {
                                c.chatHudMaxLines = drawSliderRow(530, extraX, extraY, extraW, "Max Visible Lines",
                                        c.chatHudMaxLines, 3, 16, c.chatHudMaxLines + " lines",
                                        "Number of recent chat messages displayed in the custom chat box.", extraMx, extraMy);
                            }
                        },
                        new HudWidgetConsumer() {
                            public void apply(boolean en, int sc, boolean ch, int tc, int bc, int bo) {
                                c.chatHudEnabled = en; c.chatHudScale = sc; c.chatHudChroma = ch;
                                c.chatHudColor = tc; c.chatHudBgColor = bc; c.chatHudBgOpacity = bo;
                            }
                        });
            }
            if (matchesFilter(filter, "hud tab player list overlay color chroma scale")) {
                y = renderHudWidgetCard(6, "Custom Tab List", x, y, w, mx, my,
                        c.tabHudEnabled, c.tabHudScale, c.tabHudChroma, c.tabHudColor, c.tabHudBgColor, c.tabHudBgOpacity,
                        "Displays a styled player list overlay while holding TAB.", 0, null,
                        new HudWidgetConsumer() {
                            public void apply(boolean en, int sc, boolean ch, int tc, int bc, int bo) {
                                c.tabHudEnabled = en; c.tabHudScale = sc; c.tabHudChroma = ch;
                                c.tabHudColor = tc; c.tabHudBgColor = bc; c.tabHudBgOpacity = bo;
                            }
                        });
            }
            if (matchesFilter(filter, "hud parody corner arraylist text position padding scale sort chroma shadow header lines")) {
                int cardH = 158;
                drawCard(x, y, w, cardH, "Parody HUD Layout & Placement");
                int iy = y + 24;
                c.parodyHudEnabled = drawToggleRow(x + 10, iy, w - 20, "Parody Corner HUD", c.parodyHudEnabled, true,
                        "Displays a parody text list in any corner of your HUD (100% visual, respects F1).", mx, my);
                iy += 22;
                String[] corners = {"Top-Left", "Top-Right", "Bottom-Left", "Bottom-Right"};
                if (drawCycleRow(x + 10, iy, w - 20, "Screen Corner", corners[c.parodyCorner],
                        "Select which corner of the screen the list anchors to.", mx, my)) {
                    c.parodyCorner = (c.parodyCorner + 1) % 4;
                    HitJumpConfig.save();
                }
                iy += 22;
                c.parodySortByWidth = drawToggleRow(x + 10, iy, w - 20, "Sort by Text Width", c.parodySortByWidth, false,
                        "Orders lines from longest to shortest.", mx, my);
                iy += 22;
                c.parodyOffsetX = drawSliderRow(501, x + 10, iy, w - 20, "Edge Padding X", c.parodyOffsetX, 0, 300, c.parodyOffsetX + "px",
                        "Horizontal edge padding.", mx, my);
                iy += 22;
                c.parodyOffsetY = drawSliderRow(502, x + 10, iy, w - 20, "Edge Padding Y", c.parodyOffsetY, 0, 300, c.parodyOffsetY + "px",
                        "Vertical edge padding.", mx, my);
                iy += 22;
                c.parodyScale = drawSliderRow(503, x + 10, iy, w - 20, "Text Scale", c.parodyScale, 50, 200,
                        String.format("%.2fx", c.parodyScale / 100.0F), "Scales the parody list.", mx, my);
                y += cardH + 8;

                int styleH = 246;
                drawCard(x, y, w, styleH, "Parody HUD Styling & Color");
                iy = y + 24;
                c.parodyTextShadow = drawToggleRow(x + 10, iy, w - 20, "Text Drop Shadow", c.parodyTextShadow, false,
                        "Adds a crisp shadow behind each line.", mx, my);
                iy += 22;
                c.parodyChromaWave = drawToggleRow(x + 10, iy, w - 20, "Chroma Wave Effect", c.parodyChromaWave, false,
                        "Cycles a rainbow wave down the list.", mx, my);
                iy += 22;
                c.parodyShowHeader = drawToggleRow(x + 10, iy, w - 20, "Show Header Title", c.parodyShowHeader, false,
                        "Displays a bold title line above the list.", mx, my);
                iy += 22;
                drawTextInputRow(2, x + 10, iy, w - 20, "Header Text", c.parodyHeaderText, "Skill Issue+",
                        "Click to edit the bold header title.", mx, my);
                iy += 22;
                c.parodyShowBackground = drawToggleRow(x + 10, iy, w - 20, "Subtle Background Bar", c.parodyShowBackground, false,
                        "Draws a translucent dark backing behind each line.", mx, my);
                iy += 24;
                int[] hudCol = drawInlineColorPicker(4, x + 10, iy, w - 20, c.parodyTextColor, c.parodyBgOpacity, null, mx, my);
                c.parodyTextColor = hudCol[0];
                c.parodyBgOpacity = hudCol[1];
                y += styleH + 8;

                int lineCount = (c.parodyLines != null) ? c.parodyLines.size() : 0;
                int lineCardH = 74 + (lineCount * 22);
                drawCard(x, y, w, lineCardH, "Parody Lines & Custom Text Editor");
                iy = y + 24;
                int addBtnW = 48;
                int inputW = w - 20 - addBtnW - 6;
                boolean focusNew = (this.focusedInput == 3);
                boolean hoverNew = this.mouseInViewport && isInside(mx, my, x + 10, iy, inputW, 18);
                fillRect(x + 9, iy - 1, x + 11 + inputW, iy + 19,
                        focusNew ? 0.48F : 0.24F, focusNew ? 0.62F : 0.26F, focusNew ? 0.85F : 0.32F, 1.0F);
                fillRect(x + 10, iy, x + 10 + inputW, iy + 18, 0.06F, 0.07F, 0.09F, 1.0F);
                if (this.leftJustClicked && hoverNew) { this.focusedInput = 3; this.waitingBindTarget = 0; }
                boolean hasDraft = !this.newParodyLineDraft.isEmpty();
                String draftDisp = hasDraft
                        ? trimToWidth(this.newParodyLineDraft, inputW - 10) + (focusNew && blinkCursor() ? "_" : "")
                        : (focusNew && blinkCursor() ? "_" : "Type custom funny text here...");
                drawLeftText(draftDisp, x + 15, iy + 5, hasDraft ? 0xFFFFFF : 0x7A8290);
                int addX = x + 10 + inputW + 6;
                boolean hoverAdd = this.mouseInViewport && isInside(mx, my, addX, iy, addBtnW, 18);
                fillRect(addX, iy, addX + addBtnW, iy + 18,
                        hoverAdd ? 0.22F : 0.16F, hoverAdd ? 0.56F : 0.44F, hoverAdd ? 0.30F : 0.24F, 1.0F);
                this.drawCenteredString(this.textRenderer, "+ Add", addX + addBtnW / 2, iy + 5, 0xFFFFFF);
                if (this.leftJustClicked && hoverAdd) commitNewParodyLine(c);
                iy += 24;

                int deleteIndex = -1;
                if (c.parodyLines != null) {
                    for (int i = 0; i < c.parodyLines.size(); i++) {
                        HitJumpConfig.ParodyLine line = c.parodyLines.get(i);
                        if (line == null) continue;
                        int delW = 20, togW = 42;
                        int delX = x + w - 10 - delW, togX = delX - 4 - togW;
                        drawLeftText(trimToWidth(line.text, Math.max(40, togX - (x + 14))), x + 10, iy + 5,
                                line.enabled ? 0xE6EAF2 : 0x7D8492);
                        boolean hoverTog = this.mouseInViewport && isInside(mx, my, togX, iy, togW, 18);
                        fillRect(togX, iy, togX + togW, iy + 18,
                                line.enabled ? (hoverTog ? 0.20F : 0.14F) : (hoverTog ? 0.36F : 0.24F),
                                line.enabled ? (hoverTog ? 0.56F : 0.45F) : (hoverTog ? 0.18F : 0.15F),
                                line.enabled ? (hoverTog ? 0.28F : 0.22F) : (hoverTog ? 0.18F : 0.16F), 1.0F);
                        this.drawCenteredString(this.textRenderer, line.enabled ? "ON" : "OFF", togX + togW / 2, iy + 5, 0xFFFFFF);
                        if (this.leftJustClicked && hoverTog) { line.enabled = !line.enabled; HitJumpConfig.save(); }
                        boolean hoverDel = this.mouseInViewport && isInside(mx, my, delX, iy, delW, 18);
                        fillRect(delX, iy, delX + delW, iy + 18,
                                hoverDel ? 0.58F : 0.28F, hoverDel ? 0.18F : 0.14F, hoverDel ? 0.18F : 0.15F, 1.0F);
                        this.drawCenteredString(this.textRenderer, "X", delX + delW / 2, iy + 5, 0xFFFFFF);
                        if (this.leftJustClicked && hoverDel) deleteIndex = i;
                        iy += 22;
                    }
                }
                if (deleteIndex >= 0 && c.parodyLines != null && deleteIndex < c.parodyLines.size()) {
                    c.parodyLines.remove(deleteIndex);
                    HitJumpConfig.save();
                }
                boolean hoverRestore = this.mouseInViewport && isInside(mx, my, x + 10, iy + 2, 126, 18);
                fillRect(x + 10, iy + 2, x + 136, iy + 20,
                        hoverRestore ? 0.25F : 0.18F, hoverRestore ? 0.28F : 0.20F, hoverRestore ? 0.36F : 0.26F, 1.0F);
                this.drawCenteredString(this.textRenderer, "Restore Presets", x + 73, iy + 7, 0xFFFFFF);
                if (this.leftJustClicked && hoverRestore) { c.parodyLines = HitJumpConfig.createDefaultParodyLines(); HitJumpConfig.save(); }
                y += lineCardH + 8;
            }
        }
        return y;
    }

    // ---------- 7. COACH (3 Sub-Tabs: Style & Voice, Focus Arrows, Coach HUD) ----------

    private int renderCoachTab(final HitJumpConfig c, int sub, int x, int y, int w, int mx, int my, String filter) {
        if (showSub(sub, 0)) {
            if (matchesFilter(filter, "coach playstyle passive aggressive personality calm witty direct commentary intensity or alternatives mastery queue safe mode")) {
                int cardH = 268;
                drawCard(x, y, w, cardH, "Clever Coach — Style, Voice & Brain");
                int iy = y + 24;
                c.bedwarsTipsEnabled = drawToggleRow(x + 10, iy, w - 20, "Clever Coach Master", c.bedwarsTipsEnabled, true,
                        "Enables all 5 modular Coach HUD panels, Focus Arrows, and match intelligence.", mx, my);
                iy += 22;
                c.bedwarsTipsDemo = drawToggleRow(x + 10, iy, w - 20, "Preview Demo Callouts", c.bedwarsTipsDemo, false,
                        "Shows sample Timers, Micro, Macro, and Neglect Guard callouts outside a match for styling.", mx, my);
                iy += 22;
                String[] styles = {"Passive", "Passive-Aggressive", "Aggressive"};
                if (drawCycleRow(x + 10, iy, w - 20, "Strategic Playstyle", styles[c.coachPlaystyle],
                        "Controls risk preference & target priorities independently from wording tone.", mx, my)) {
                    c.coachPlaystyle = (c.coachPlaystyle + 1) % 3; HitJumpConfig.save();
                }
                iy += 22;
                String[] tones = {"Calm", "Witty", "Direct"};
                if (drawCycleRow(x + 10, iy, w - 20, "Voice Personality", tones[c.coachPersonality],
                        "Controls tone and wording style without changing underlying strategic facts.", mx, my)) {
                    c.coachPersonality = (c.coachPersonality + 1) % 3; HitJumpConfig.save();
                }
                iy += 22;
                String[] commNames = {"1 Minimal", "2 Concise", "3 Default", "4 Detailed", "5 Max Help"};
                c.coachCommentaryLevel = drawSliderRow(701, x + 10, iy, w - 20, "Commentary Level",
                        c.coachCommentaryLevel, 1, 5, commNames[c.coachCommentaryLevel - 1],
                        "Controls how frequently and thoroughly the coach speaks (1=Critical Only, 5=Max Help).", mx, my);
                iy += 22;
                String[] orNames = {"0 Off", "1 Simple OR", "2 Balanced", "3 Full Trade-Offs"};
                c.coachOrLevel = drawSliderRow(702, x + 10, iy, w - 20, "OR Alternatives",
                        c.coachOrLevel, 0, 3, orNames[c.coachOrLevel],
                        "Controls whether the coach suggests viable alternative plays alongside the primary call.", mx, my);
                iy += 22;
                String[] mastery = {"Apprentice", "Challenger", "Silent Shadow"};
                if (drawCycleRow(x + 10, iy, w - 20, "Learning Mastery Tier", mastery[c.coachMasteryMode],
                        "Apprentice = Full HUD; Challenger = Missed-window nudges; Silent Shadow = Post-match report only.", mx, my)) {
                    c.coachMasteryMode = (c.coachMasteryMode + 1) % 3; HitJumpConfig.save();
                }
                iy += 22;
                String[] queues = {"Auto-Detect", "1s / 2s", "3s / 4s", "4v4 / Ranked"};
                if (drawCycleRow(x + 10, iy, w - 20, "Queue / Format Mode", queues[c.coachQueueMode],
                        "Sets shop prices and strategy logic (4v4/Ranked disables 8-team distraction rules).", mx, my)) {
                    c.coachQueueMode = (c.coachQueueMode + 1) % 4; HitJumpConfig.save();
                }
                iy += 22;
                c.coachStrictSafeMode = drawToggleRow(x + 10, iy, w - 20, "Strict Server-Safe Mode", c.coachStrictSafeMode, false,
                        "Restricts the coach strictly to your own inventory, chat, scoreboard, and tab list.", mx, my);
                iy += 22;
                c.coachCombatQuiet = drawToggleRow(x + 10, iy, w - 20, "Combat Quiet Mode", c.coachCombatQuiet, false,
                        "Suppresses non-urgent Macro & Shop commentary during active PvP fights.", mx, my);
                iy += 22;
                drawBindRow(5, x + 10, iy, w - 20, "Hold Explain Keybind", c.coachExplainKeyCode,
                        "Hold this key in-game to display the non-blocking Why & OR Trade-Offs card.", mx, my);
                y += cardH + 8;
            }
            if (matchesFilter(filter, "coach neglect guard hotbar highlight intensity cooldown audio death autopsy post review")) {
                int cardH = 158;
                drawCard(x, y, w, cardH, "Neglect Guard & Review Settings");
                int iy = y + 24;
                c.coachNeglectHotbarHighlight = drawToggleRow(x + 10, iy, w - 20, "Hotbar Slot Highlights", c.coachNeglectHotbarHighlight, false,
                        "Draws a glowing red border on misplaced hotbar slots and green on your expected slot.", mx, my);
                iy += 22;
                c.coachNeglectIntensity = drawSliderRow(703, x + 10, iy, w - 20, "Neglect Warning Level",
                        c.coachNeglectIntensity, 1, 5, "Level " + c.coachNeglectIntensity,
                        "1 = Critical wrong-slot only, 5 = Full human-error shield & pre-rush checklists.", mx, my);
                iy += 22;
                c.coachCooldownSec = drawSliderRow(704, x + 10, iy, w - 20, "Alert Cooldown",
                        c.coachCooldownSec, 1, 15, c.coachCooldownSec + "s",
                        "Minimum repeat cooldown for identical alerts.", mx, my);
                iy += 22;
                c.coachAudioCues = drawToggleRow(x + 10, iy, w - 20, "Subtle Audio Cues", c.coachAudioCues, false,
                        "Plays subtle local note-block cues for urgent alerts (OFF by default).", mx, my);
                iy += 22;
                c.coachDeathAutopsy = drawToggleRow(x + 10, iy, w - 20, "5s Death Autopsy", c.coachDeathAutopsy, false,
                        "Shows a 1-line diagnosis on your 5-second respawn screen after dying.", mx, my);
                iy += 22;
                String[] rev = {"Off", "Summary", "Detailed", "Full"};
                if (drawCycleRow(x + 10, iy, w - 20, "Post-Match Chat Review", rev[c.coachPostReviewMode],
                        "Depth of the automatic coaching report printed locally when a match ends.", mx, my)) {
                    c.coachPostReviewMode = (c.coachPostReviewMode + 1) % 4; HitJumpConfig.save();
                }
                y += cardH + 8;
            }
        }

        // Sub 1: Focus Arrows
        if (showSub(sub, 1)) {
            if (matchesFilter(filter, "coach focus arrows crosshair navigator preset mode count demo preview")) {
                int cardH = 136;
                drawCard(x, y, w, cardH, "Focus Arrows — HUD Attention Navigator");
                int iy = y + 24;
                c.focusArrowsEnabled = drawToggleRow(x + 10, iy, w - 20, "Enable Focus Arrows", c.focusArrowsEnabled, true,
                        "Displays tiny 2D arrows around your crosshair pointing directly toward HUD panels needing attention.", mx, my);
                iy += 22;
                String[] presets = {"Competitive", "Balanced", "Informative", "Max Awareness", "Custom"};
                if (drawCycleRow(x + 10, iy, w - 20, "Quick Preset", presets[c.focusArrowsPreset],
                        "Apply a tuned preset for arrow count, size, animations, and combat protection.", mx, my)) {
                    int nextP = (c.focusArrowsPreset + 1) % 4;
                    c.applyFocusArrowsPreset(nextP);
                    HitJumpConfig.save();
                }
                iy += 22;
                String[] modes = {"Single Focus", "Multi Focus", "Priority Focus"};
                if (drawCycleRow(x + 10, iy, w - 20, "Display Mode", modes[c.focusArrowsMode],
                        "Single = top 1 arrow; Multi = up to Max Arrows; Priority = dims secondary arrows.", mx, my)) {
                    c.focusArrowsMode = (c.focusArrowsMode + 1) % 3;
                    c.focusArrowsPreset = 4; HitJumpConfig.save();
                }
                iy += 22;
                c.focusArrowsMaxCount = drawSliderRow(710, x + 10, iy, w - 20, "Max Active Arrows",
                        c.focusArrowsMaxCount, 1, 6, c.focusArrowsMaxCount + " arrows",
                        "Maximum simultaneous arrows orbiting the crosshair (default 2-3).", mx, my);
                iy += 22;
                c.focusArrowsDemoPreview = drawToggleRow(x + 10, iy, w - 20, "Live Demo Arrows", c.focusArrowsDemoPreview, false,
                        "Displays 3 sample arrows pointing to your Coach boxes so you can tune size, radius, and colors live.", mx, my);
                y += cardH + 8;
            }
            if (matchesFilter(filter, "coach focus arrows anchor radius offset spacing style size thickness color opacity outline")) {
                int cardH = 310;
                drawCard(x, y, w, cardH, "Focus Arrows — Anchor, Style & Color");
                int iy = y + 24;
                c.focusArrowsRadius = drawSliderRow(711, x + 10, iy, w - 20, "Anchor Radius",
                        c.focusArrowsRadius, 10, 80, c.focusArrowsRadius + "px",
                        "Distance from the crosshair center to the arrow orbit ring.", mx, my);
                iy += 22;
                c.focusArrowsSpacing = drawSliderRow(712, x + 10, iy, w - 20, "Multi-Arrow Spacing",
                        c.focusArrowsSpacing, 4, 40, c.focusArrowsSpacing + "px",
                        "Separation distance between simultaneous arrows so they never overlap.", mx, my);
                iy += 22;
                c.focusArrowsOffsetX = drawSliderRow(713, x + 10, iy, w - 20, "Center Offset X",
                        c.focusArrowsOffsetX, -120, 120, c.focusArrowsOffsetX + "px",
                        "Horizontal offset from screen center.", mx, my);
                iy += 22;
                c.focusArrowsOffsetY = drawSliderRow(714, x + 10, iy, w - 20, "Center Offset Y",
                        c.focusArrowsOffsetY, -120, 120, c.focusArrowsOffsetY + "px",
                        "Vertical offset from screen center.", mx, my);
                iy += 22;
                String[] aStyles = {"Chevron", "Pointer Dart", "Triangle"};
                if (drawCycleRow(x + 10, iy, w - 20, "Arrow Style", aStyles[c.focusArrowsStyle],
                        "Choose arrowhead geometry.", mx, my)) {
                    c.focusArrowsStyle = (c.focusArrowsStyle + 1) % 3; HitJumpConfig.save();
                }
                iy += 22;
                c.focusArrowsSize = drawSliderRow(715, x + 10, iy, w - 20, "Arrow Size",
                        c.focusArrowsSize, 50, 200, c.focusArrowsSize + "%",
                        "Scales arrow dimensions from 50% (tiny) to 200% (large).", mx, my);
                iy += 22;
                c.focusArrowsThickness = drawSliderRow(716, x + 10, iy, w - 20, "Stroke Thickness",
                        c.focusArrowsThickness, 10, 40, String.format("%.1fpx", c.focusArrowsThickness / 10.0F),
                        "Line thickness for Chevron style arrows.", mx, my);
                iy += 22;
                String[] colModes = {"Global Color", "Per-Module", "Per-Priority"};
                if (drawCycleRow(x + 10, iy, w - 20, "Color Mode", colModes[c.focusArrowsColorMode],
                        "Per-Module tints Neglect orange, Micro red, Macro cyan; Global uses your custom picker below.", mx, my)) {
                    c.focusArrowsColorMode = (c.focusArrowsColorMode + 1) % 3; HitJumpConfig.save();
                }
                iy += 22;
                c.focusArrowsOutline = drawToggleRow(x + 10, iy, w - 20, "Crisp Dark Outline", c.focusArrowsOutline, false,
                        "Adds a dark outline around arrows so they stay readable against bright skies.", mx, my);
                iy += 24;
                int[] faCol = drawInlineColorPicker(24, x + 10, iy, w - 20, c.focusArrowsColor, c.focusArrowsBaseOpacity, null, mx, my);
                c.focusArrowsColor = faCol[0];
                c.focusArrowsBaseOpacity = faCol[1];
                y += cardH + 8;
            }
            if (matchesFilter(filter, "coach focus arrows animation fade in out duration pulse combat opacity labels ring keybinds")) {
                int cardH = 310;
                drawCard(x, y, w, cardH, "Focus Arrows — Animations, Combat & Keys");
                int iy = y + 24;
                c.focusArrowsFadeIn = drawToggleRow(x + 10, iy, w - 20, "Fade-In Animation", c.focusArrowsFadeIn, false,
                        "Smoothly fades arrows in when a new module needs attention.", mx, my);
                iy += 22;
                c.focusArrowsFadeInMs = drawSliderRow(717, x + 10, iy, w - 20, "Fade-In Duration",
                        c.focusArrowsFadeInMs, 0, 1000, c.focusArrowsFadeInMs + "ms",
                        "Duration of the fade-in transition in milliseconds.", mx, my);
                iy += 22;
                c.focusArrowsFadeOut = drawToggleRow(x + 10, iy, w - 20, "Fade-Out Animation", c.focusArrowsFadeOut, false,
                        "Smoothly fades arrows out when acknowledged or resolved.", mx, my);
                iy += 22;
                c.focusArrowsFadeOutMs = drawSliderRow(718, x + 10, iy, w - 20, "Fade-Out Duration",
                        c.focusArrowsFadeOutMs, 0, 1500, c.focusArrowsFadeOutMs + "ms",
                        "Duration of the fade-out transition in milliseconds.", mx, my);
                iy += 22;
                c.focusArrowsPulse = drawToggleRow(x + 10, iy, w - 20, "Gentle Pulse", c.focusArrowsPulse, false,
                        "Subtly pulses active arrows (turn OFF for zero-distraction competitive play).", mx, my);
                iy += 22;
                c.focusArrowsPulseMs = drawSliderRow(719, x + 10, iy, w - 20, "Pulse Speed",
                        c.focusArrowsPulseMs, 400, 3000, c.focusArrowsPulseMs + "ms",
                        "Pulse cycle period in milliseconds (lower = faster).", mx, my);
                iy += 22;
                c.focusArrowsCombatOpacity = drawSliderRow(720, x + 10, iy, w - 20, "Combat Opacity",
                        c.focusArrowsCombatOpacity, 0, 100, c.focusArrowsCombatOpacity + "%",
                        "Arrow opacity while you are taking/dealing hits in combat.", mx, my);
                iy += 22;
                c.focusArrowsCombatHideNormal = drawToggleRow(x + 10, iy, w - 20, "Hide Normal in Combat", c.focusArrowsCombatHideNormal, false,
                        "Hides non-urgent arrows while fighting while keeping critical alerts visible.", mx, my);
                iy += 22;
                c.focusArrowsShowLabels = drawToggleRow(x + 10, iy, w - 20, "Show Mini Task Labels", c.focusArrowsShowLabels, false,
                        "Displays compact module tags (e.g. NEGLECT [2]) next to each arrow.", mx, my);
                iy += 22;
                c.focusArrowsUrgencyRing = drawToggleRow(x + 10, iy, w - 20, "Urgency Countdown Ring", c.focusArrowsUrgencyRing, false,
                        "Draws a shrinking countdown ring around high-priority/urgent arrows.", mx, my);
                iy += 22;
                drawBindRow(6, x + 10, iy, w - 20, "Cycle Focus Arrow", c.focusArrowsNextKey,
                        "Cycles which active focus arrow is selected.", mx, my);
                iy += 22;
                drawBindRow(7, x + 10, iy, w - 20, "Acknowledge Arrow", c.focusArrowsAckKey,
                        "Dismisses/acknowledges the currently selected focus arrow.", mx, my);
                iy += 22;
                drawBindRow(8, x + 10, iy, w - 20, "Toggle Focus Arrows", c.focusArrowsToggleKey,
                        "Quickly toggles Focus Arrows ON/OFF mid-game.", mx, my);
                y += cardH + 8;
            }
        }

        // Sub 2: Coach HUD (5 Independent Draggable Boxes + Shared Theme)
        if (showSub(sub, 2)) {
            if (matchesFilter(filter, "coach hud boxes timers micro macro neglect explain theme color chroma scale")) {
                int cardH = 136;
                drawCard(x, y, w, cardH, "Modular Coach Boxes (Drag in HUD Editor)");
                int iy = y + 24;
                c.coachTimersEnabled = drawToggleRow(x + 10, iy, w - 20, "1. Timer Strip Box", c.coachTimersEnabled, true,
                        "Compact bar showing Diamond/Emerald timers, active traps, and match phase.", mx, my);
                iy += 22;
                c.coachMicroEnabled = drawToggleRow(x + 10, iy, w - 20, "2. Micro / Combat Box", c.coachMicroEnabled, true,
                        "Urgent P0/P1 combat, GApple, Trap, Pearl/TNT, and DC/Respawn alerts.", mx, my);
                iy += 22;
                c.coachMacroEnabled = drawToggleRow(x + 10, iy, w - 20, "3. Macro / Strategy Box", c.coachMacroEnabled, true,
                        "Primary objective, OR alternatives, Phase Economy, and Safe Fallbacks.", mx, my);
                iy += 22;
                c.coachNeglectEnabled = drawToggleRow(x + 10, iy, w - 20, "4. Neglect Guard Box", c.coachNeglectEnabled, true,
                        "Wrong-slot purchase alerts, main-inventory clutch traps, and prep checklists.", mx, my);
                iy += 22;
                c.coachExplainEnabled = drawToggleRow(x + 10, iy, w - 20, "5. Explain / Autopsy Box", c.coachExplainEnabled, true,
                        "Shows Why & OR Trade-Offs while holding your Explain key, plus 5s Death Autopsy.", mx, my);
                y += cardH + 8;

                y = renderHudWidgetCard(3, "Coach Shared Theme", x, y, w, mx, my,
                        c.bedwarsTipsEnabled, c.coachMacroScale, c.bedwarsTipsChroma, c.bedwarsTipsColor, c.bedwarsTipsBgColor, c.bedwarsTipsBgOpacity,
                        "Controls the shared text color, chroma, background color, and opacity across all 5 Coach boxes.", 0, null,
                        new HudWidgetConsumer() {
                            public void apply(boolean en, int sc, boolean ch, int tc, int bc, int bo) {
                                c.bedwarsTipsEnabled = en; c.coachMacroScale = sc; c.bedwarsTipsChroma = ch;
                                c.bedwarsTipsColor = tc; c.bedwarsTipsBgColor = bc; c.bedwarsTipsBgOpacity = bo;
                            }
                        });
            }
        }
        return y;
    }

    // ---------- 8. ANALYTICS (Live & Saved Match Telemetry) ----------

    private int renderAnalyticsTab(HitJumpConfig c, int sub, int x, int y, int w, int mx, int my, String filter) {
        CoachAnalytics.HistoryData hist = CoachAnalytics.getHistory();
        CoachAnalytics.MatchRecord live = CoachAnalytics.getCurrentMatch();
        CoachAnalytics.MatchRecord viewRec = (live != null && (live.kills > 0 || live.finalKills > 0
                || live.bedsBroken > 0 || live.deaths > 0 || live.blocksUsed > 0 || live.itemsBought > 0
                || live.healthDealt > 0.0F || live.healthTaken > 0.0F))
                ? live
                : (!hist.matches.isEmpty() ? hist.matches.get(hist.matches.size() - 1) : live);

        // Sub 0: Overview (Ratings, Summary Counts, Next Focus)
        if (showSub(sub, 0) && matchesFilter(filter, "analytics overview pvp rating gamesense compliance consistency kills finals beds deaths focus")) {
            int cardH = 128;
            drawCard(x, y, w, cardH, "Match Overview — Ratings & Summary");
            int iy = y + 25;
            String pvpStr = viewRec.pvpRating + "/100 (" + gradeForScore(viewRec.pvpRating) + ")";
            String gsStr = viewRec.gamesenseRating + "/100 (" + gradeForScore(viewRec.gamesenseRating) + ")";
            drawLeftText("PvP Rating: \u00A7b" + pvpStr + " \u00A7f| Gamesense: \u00A7a" + gsStr, x + 12, iy, 0xE6EAF2);
            iy += 15;
            drawLeftText("Compliance: \u00A7e" + viewRec.complianceRating + "% \u00A7f| Hotbar Consistency: \u00A7d" + viewRec.hotbarConsistency + "%", x + 12, iy, 0xE6EAF2);
            iy += 15;
            drawLeftText("Kills: " + viewRec.kills + "  |  Final Kills: " + viewRec.finalKills
                    + "  |  Beds Broken: " + viewRec.bedsBroken + "  |  Deaths: " + viewRec.deaths, x + 12, iy, 0xD0D6E0);
            iy += 15;
            String goal = (viewRec.focusGoal != null && !viewRec.focusGoal.isEmpty()) ? viewRec.focusGoal : hist.currentFocusGoal;
            drawLeftText("Focus Goal: \u00A7e" + trimToWidth(goal, w - 86), x + 12, iy, 0xE6EAF2);
            iy += 15;
            drawLeftText("Result: " + viewRec.result + " (" + hist.matches.size() + " saved matches)", x + 12, iy, 0x9AA2B0);
            y += cardH + 8;
        }

        // Sub 1: Checklist & Timeline
        if (showSub(sub, 1) && matchesFilter(filter, "analytics checklist compliance followed missed timeline events history")) {
            List<CoachAnalytics.ChecklistEntry> checks = CoachAnalytics.getChecklist();
            int checkRows = Math.min(8, checks.size());
            int checkCardH = 44 + Math.max(1, checkRows) * 14;
            drawCard(x, y, w, checkCardH, "Coach Checklist (" + live.checklistFollowed + " Followed / " + live.checklistMissed + " Missed)");
            int iy = y + 24;
            if (checks.isEmpty()) {
                drawLeftText("No live checklist prompts yet — play a Bedwars match to track calls.", x + 12, iy, 0x9AA2B0);
            } else {
                int start = Math.max(0, checks.size() - checkRows);
                for (int i = checks.size() - 1; i >= start; i--) {
                    CoachAnalytics.ChecklistEntry ce = checks.get(i);
                    String badge = (ce.status == CoachAnalytics.STATUS_FOLLOWED) ? "\u00A7a[V] "
                            : (ce.status == CoachAnalytics.STATUS_MISSED ? "\u00A7c[X] " : "\u00A7e[..] ");
                    drawLeftText(badge + "\u00A7f" + trimToWidth(ce.summary, w - 34), x + 12, iy, 0xE6EAF2);
                    iy += 14;
                }
            }
            y += checkCardH + 8;

            List<CoachAnalytics.TimelineEvent> events = CoachAnalytics.getTimeline();
            int evRows = Math.min(8, events.size());
            int evCardH = 44 + Math.max(1, evRows) * 14;
            drawCard(x, y, w, evCardH, "Timestamped Match Timeline");
            iy = y + 24;
            if (events.isEmpty()) {
                drawLeftText("Timeline populates automatically with kills, beds, deaths & checklist checks.", x + 12, iy, 0x9AA2B0);
            } else {
                for (int i = 0; i < evRows; i++) {
                    CoachAnalytics.TimelineEvent ev = events.get(i);
                    drawLeftText("\u00A77[" + ev.matchClock + "] \u00A7b" + ev.tag + " \u00A7f" + trimToWidth(ev.text, w - 80),
                            x + 12, iy, 0xE6EAF2);
                    iy += 14;
                }
            }
            y += evCardH + 8;
        }

        // Sub 2: Combat & Economy Telemetry
        if (showSub(sub, 2) && matchesFilter(filter, "analytics combat stats health dealt taken regenerated blocks used items bought loot lost")) {
            int cardH = 128;
            drawCard(x, y, w, cardH, "Combat & Economy Telemetry");
            int iy = y + 25;
            drawLeftText("Health Dealt: \u00A7c" + String.format("%.1f", viewRec.healthDealt)
                    + " HP \u00A7f| Health Taken: \u00A76" + String.format("%.1f", viewRec.healthTaken) + " HP", x + 12, iy, 0xE6EAF2);
            iy += 15;
            drawLeftText("Health Regenerated: \u00A7a" + String.format("%.1f", viewRec.healthRegenerated) + " HP", x + 12, iy, 0xE6EAF2);
            iy += 15;
            drawLeftText("Blocks Used: \u00A7e" + viewRec.blocksUsed
                    + " \u00A7f| Items Bought: \u00A7b" + viewRec.itemsBought, x + 12, iy, 0xE6EAF2);
            iy += 15;
            drawLeftText("Loot Lost on Death: \u00A7b" + viewRec.diamondsLostOnDeath + "d  "
                    + "\u00A7a" + viewRec.emeraldsLostOnDeath + "e  "
                    + "\u00A76" + viewRec.goldLostOnDeath + "g", x + 12, iy, 0xE6EAF2);
            iy += 15;
            drawLeftText("Saved locally to config/hitjump_coach_history.json", x + 12, iy, 0x9AA2B0);
            y += cardH + 8;
        }

        // Sub 3: Career Habits & History Management
        if (showSub(sub, 3) && matchesFilter(filter, "analytics career habits averages history clear reset anti tilt")) {
            int count = hist.matches.size();
            int avgPvp = 75, avgGs = 75, avgComp = 100;
            if (count > 0) {
                int sPvp = 0, sGs = 0, sComp = 0;
                for (int i = 0; i < count; i++) {
                    CoachAnalytics.MatchRecord mr = hist.matches.get(i);
                    sPvp += mr.pvpRating;
                    sGs += mr.gamesenseRating;
                    sComp += mr.complianceRating;
                }
                avgPvp = Math.round(sPvp / (float) count);
                avgGs = Math.round(sGs / (float) count);
                avgComp = Math.round(sComp / (float) count);
            }
            int cardH = 128;
            drawCard(x, y, w, cardH, "Career Habits (" + count + " Matches Recorded)");
            int iy = y + 25;
            drawLeftText("Avg PvP: \u00A7b" + avgPvp + " \u00A7f| Avg Gamesense: \u00A7a" + avgGs
                    + " \u00A7f| Avg Compliance: \u00A7e" + avgComp + "%", x + 12, iy, 0xE6EAF2);
            iy += 15;
            drawLeftText("Active Habit Goal: \u00A7e" + trimToWidth(hist.currentFocusGoal, w - 102), x + 12, iy, 0xE6EAF2);
            iy += 15;
            drawLeftText("Quick-Loss Streak: " + hist.consecutiveQuickLosses, x + 12, iy, 0xD0D6E0);
            iy += 20;

            boolean hoverClear = this.mouseInViewport && isInside(mx, my, x + 10, iy, 136, 18);
            fillRect(x + 10, iy, x + 146, iy + 18,
                    hoverClear ? 0.56F : 0.34F, hoverClear ? 0.18F : 0.14F, hoverClear ? 0.18F : 0.15F, 1.0F);
            this.drawCenteredString(this.textRenderer, "Clear Match History", x + 78, iy + 5, 0xFFFFFF);
            if (this.leftJustClicked && hoverClear) {
                CoachAnalytics.clearHistory();
            }
            y += cardH + 8;
        }

        return y;
    }

    private String gradeForScore(int score) {
        if (score >= 92) return "S+";
        if (score >= 85) return "A";
        if (score >= 72) return "B";
        if (score >= 55) return "C";
        return "D";
    }

    // ---------- 9. AUDIO ----------

    private int renderAudioTab(final HitJumpConfig c, int x, int y, int w, int mx, int my, String filter) {
        if (matchesFilter(filter, "audio sound mixer master volume pitch mute")) {
            int cardH = 48;
            drawCard(x, y, w, cardH, "Custom Sound Mixer");
            c.soundMixerEnabled = drawToggleRow(x + 10, y + 24, w - 20, "Sound Mixer Master", c.soundMixerEnabled, true,
                    "Master switch for per-category sound muting, volume scaling, and pitch control.", mx, my);
            y += cardH + 8;
        }
        if (matchesFilter(filter, "audio sound hit hurt damage pitch volume mute")) {
            y = renderSoundCard(600, "Hit & Hurt Sounds", x, y, w, mx, my,
                    c.soundHitEnabled, c.soundHitMuted, c.soundHitVolume, c.soundHitPitch,
                    new SoundConsumer() { public void apply(boolean e, boolean m, int v, int p) { c.soundHitEnabled = e; c.soundHitMuted = m; c.soundHitVolume = v; c.soundHitPitch = p; } });
        }
        if (matchesFilter(filter, "audio sound explosion tnt fireball pitch volume mute")) {
            y = renderSoundCard(610, "Explosions (TNT / Fireballs)", x, y, w, mx, my,
                    c.soundExplosionEnabled, c.soundExplosionMuted, c.soundExplosionVolume, c.soundExplosionPitch,
                    new SoundConsumer() { public void apply(boolean e, boolean m, int v, int p) { c.soundExplosionEnabled = e; c.soundExplosionMuted = m; c.soundExplosionVolume = v; c.soundExplosionPitch = p; } });
        }
        if (matchesFilter(filter, "audio sound lightning thunder storm pitch volume mute")) {
            y = renderSoundCard(620, "Lightning & Thunder", x, y, w, mx, my,
                    c.soundLightningEnabled, c.soundLightningMuted, c.soundLightningVolume, c.soundLightningPitch,
                    new SoundConsumer() { public void apply(boolean e, boolean m, int v, int p) { c.soundLightningEnabled = e; c.soundLightningMuted = m; c.soundLightningVolume = v; c.soundLightningPitch = p; } });
        }
        if (matchesFilter(filter, "audio sound weather rain pitch volume mute")) {
            y = renderSoundCard(630, "Weather & Rain", x, y, w, mx, my,
                    c.soundRainEnabled, c.soundRainMuted, c.soundRainVolume, c.soundRainPitch,
                    new SoundConsumer() { public void apply(boolean e, boolean m, int v, int p) { c.soundRainEnabled = e; c.soundRainMuted = m; c.soundRainVolume = v; c.soundRainPitch = p; } });
        }
        if (matchesFilter(filter, "audio sound nether portal pitch volume mute")) {
            y = renderSoundCard(640, "Nether Portals", x, y, w, mx, my,
                    c.soundPortalEnabled, c.soundPortalMuted, c.soundPortalVolume, c.soundPortalPitch,
                    new SoundConsumer() { public void apply(boolean e, boolean m, int v, int p) { c.soundPortalEnabled = e; c.soundPortalMuted = m; c.soundPortalVolume = v; c.soundPortalPitch = p; } });
        }
        if (matchesFilter(filter, "audio sound ghast blaze fireball scream pitch volume mute")) {
            y = renderSoundCard(650, "Ghast & Fireball Screams", x, y, w, mx, my,
                    c.soundGhastEnabled, c.soundGhastMuted, c.soundGhastVolume, c.soundGhastPitch,
                    new SoundConsumer() { public void apply(boolean e, boolean m, int v, int p) { c.soundGhastEnabled = e; c.soundGhastMuted = m; c.soundGhastVolume = v; c.soundGhastPitch = p; } });
        }
        return y;
    }

    // ---------- 10. SETTINGS (2 Sub-Tabs: Privacy & Nick, Menu & Config) ----------

    private int renderSettingsTab(HitJumpConfig c, int sub, int x, int y, int w, int mx, int my, String filter) {
        if (showSub(sub, 0)) {
            if (matchesFilter(filter, "settings privacy local nicker hide your nick spoof username recording stream other players")) {
                int cardH = 140;
                drawCard(x, y, w, cardH, "100% Local Nicker (Hide Your Nick)");
                int iy = y + 24;
                c.nickSpooferEnabled = drawToggleRow(x + 10, iy, w - 20, "Hide Your Nick (Local)", c.nickSpooferEnabled, true,
                        "Replaces your real IGN locally across Chat, Tab, Scoreboard, and Nametags for recording/streaming privacy.", mx, my);
                iy += 22;
                drawTextInputRow(4, x + 10, iy, w - 20, "Custom Fake Name", c.spoofedNick, "WashedPlayer",
                        "Click to type any fake username shown locally in place of your real IGN.", mx, my);
                iy += 22;
                c.nickWordBoundaryGuard = drawToggleRow(x + 10, iy, w - 20, "Word-Boundary Guard", c.nickWordBoundaryGuard, false,
                        "Prevents short usernames from accidentally replacing letters inside normal English words.", mx, my);
                iy += 22;
                c.hideOtherPlayers = drawToggleRow(x + 10, iy, w - 20, "Hide Other Players Too", c.hideOtherPlayers, false,
                        "Optionally anonymizes other players as Player_1, Player_2 for full recording privacy.", mx, my);
                iy += 22;
                int btnW = (w - 28) / 2;
                boolean hoverRand = this.mouseInViewport && isInside(mx, my, x + 10, iy, btnW, 18);
                fillRect(x + 10, iy, x + 10 + btnW, iy + 18,
                        hoverRand ? 0.24F : 0.17F, hoverRand ? 0.36F : 0.26F, hoverRand ? 0.56F : 0.42F, 1.0F);
                this.drawCenteredString(this.textRenderer, "Randomize Nick", x + 10 + btnW / 2, iy + 5, 0xFFFFFF);
                if (this.leftJustClicked && hoverRand) {
                    c.spoofedNick = NickSpoofer.pickRandomNick(c.spoofedNick);
                    HitJumpConfig.save();
                }
                int rx = x + 18 + btnW;
                boolean hoverClear = this.mouseInViewport && isInside(mx, my, rx, iy, btnW, 18);
                fillRect(rx, iy, rx + btnW, iy + 18,
                        hoverClear ? 0.28F : 0.19F, hoverClear ? 0.24F : 0.18F, hoverClear ? 0.34F : 0.24F, 1.0F);
                this.drawCenteredString(this.textRenderer, "Reset Player Aliases", rx + btnW / 2, iy + 5, 0xFFFFFF);
                if (this.leftJustClicked && hoverClear) {
                    NickSpoofer.clearOtherAliases();
                }
                y += cardH + 8;
            }
        }
        if (showSub(sub, 1)) {
            if (matchesFilter(filter, "settings menu key trigger double tap modifier remember position memory")) {
                int cardH = 114;
                drawCard(x, y, w, cardH, "Menu Open & Position Memory");
                int iy = y + 24;
                c.rememberMenuPosition = drawToggleRow(x + 10, iy, w - 20, "Remember Last Position", c.rememberMenuPosition, true,
                        "Reopens the menu on the exact tab, sub-tab, and scroll position where you left off.", mx, my);
                iy += 22;
                String modeLabel = (c.menuTriggerMode == 0) ? "Double-Tap"
                        : (c.menuTriggerMode == 1 ? "Modifier + Key" : "Single Press");
                if (drawCycleRow(x + 10, iy, w - 20, "Trigger Mode", modeLabel,
                        "Prevents accidental menu opens: require Double-Tap, Modifier + Key, or Single Press.", mx, my)) {
                    c.menuTriggerMode = (c.menuTriggerMode + 1) % 3;
                    HitJumpConfig.save();
                }
                iy += 22;
                drawBindRow(1, x + 10, iy, w - 20, "Menu Key", c.menuKeyCode,
                        "Primary key used to open Skill Issue+ v7.0 | Main menu.", mx, my);
                iy += 22;
                drawBindRow(2, x + 10, iy, w - 20, "Modifier Key (Combo)", c.menuModifierKey,
                        "Key to hold alongside Menu Key when Trigger Mode is set to Modifier + Key.", mx, my);
                y += cardH + 8;
            }
            if (matchesFilter(filter, "settings configuration reset defaults save config json")) {
                int cardH = 54;
                drawCard(x, y, w, cardH, "Configuration");
                int btnW = (w - 28) / 2;
                int by = y + 24;
                boolean hoverReset = this.mouseInViewport && isInside(mx, my, x + 10, by, btnW, 20);
                fillRect(x + 10, by, x + 10 + btnW, by + 20,
                        hoverReset ? 0.55F : 0.36F, hoverReset ? 0.18F : 0.14F, hoverReset ? 0.18F : 0.14F, 1.0F);
                this.drawCenteredString(this.textRenderer, "Reset All Defaults", x + 10 + btnW / 2, by + 6, 0xFFFFFF);
                if (this.leftJustClicked && hoverReset) {
                    c.resetDefaults();
                    HitJumpConfig.save();
                    syncPickersFromConfig();
                }
                int sx = x + 18 + btnW;
                boolean hoverSave = this.mouseInViewport && isInside(mx, my, sx, by, btnW, 20);
                fillRect(sx, by, sx + btnW, by + 20,
                        hoverSave ? 0.22F : 0.15F, hoverSave ? 0.48F : 0.36F, hoverSave ? 0.28F : 0.20F, 1.0F);
                this.drawCenteredString(this.textRenderer, "Save Config Now", sx + btnW / 2, by + 6, 0xFFFFFF);
                if (this.leftJustClicked && hoverSave) HitJumpConfig.save();
                y += cardH + 8;
            }
        }
        return y;
    }

    // ---------- Shared Helpers & UI Primitives ----------

    private int extraX, extraY, extraW, extraMx, extraMy;

    private int renderHudWidgetCard(
            int widgetIdx, String title, int x, int y, int w, int mx, int my,
            boolean enabled, int scale, boolean chroma, int textColor, int bgColor, int bgOpacity,
            String info, int extraHeight, Runnable extraRows, HudWidgetConsumer out
    ) {
        int cardH = 224 + extraHeight;
        drawCard(x, y, w, cardH, title);
        int iy = y + 24;
        enabled = drawToggleRow(x + 10, iy, w - 20, title + " HUD", enabled, true, info, mx, my);
        iy += 22;
        if (extraRows != null && extraHeight > 0) {
            this.extraX = x + 10; this.extraY = iy; this.extraW = w - 20;
            this.extraMx = mx; this.extraMy = my;
            extraRows.run();
            iy += extraHeight;
        }
        scale = drawSliderRow(520 + widgetIdx, x + 10, iy, w - 20, "Text Scale",
                scale, 50, 200, String.format("%.2fx", scale / 100.0F),
                "Scales this HUD widget from 0.50x to 2.00x.", mx, my);
        iy += 22;
        chroma = drawToggleRow(x + 10, iy, w - 20, "Chroma Wave Effect", chroma, false,
                "Cycles a smooth rainbow gradient on this widget's text.", mx, my);
        iy += 22;
        boolean editBg = this.hudEditBgColor[widgetIdx];
        if (drawCycleRow(x + 10, iy, w - 20, "Color Picker Target",
                editBg ? "Background" : "Text Color",
                "Switch the color picker below between Text Color and Background Color.", mx, my)) {
            this.hudEditBgColor[widgetIdx] = !editBg;
            editBg = !editBg;
        }
        iy += 24;
        int pickerId = editBg ? (14 + widgetIdx) : (6 + widgetIdx);
        int activeRgb = editBg ? bgColor : textColor;
        int[] res = drawInlineColorPicker(pickerId, x + 10, iy, w - 20, activeRgb, bgOpacity, null, mx, my);
        if (editBg) bgColor = res[0];
        else textColor = res[0];
        bgOpacity = res[1];

        out.apply(enabled, scale, chroma, textColor, bgColor, bgOpacity);
        return y + cardH + 8;
    }

    private interface SoundConsumer {
        void apply(boolean enabled, boolean muted, int volume, int pitch);
    }

    private int renderSoundCard(int baseId, String title, int x, int y, int w, int mx, int my,
                                boolean enabled, boolean muted, int volume, int pitch, SoundConsumer out) {
        int cardH = 114;
        drawCard(x, y, w, cardH, title);
        int iy = y + 24;
        enabled = drawToggleRow(x + 10, iy, w - 20, "Custom Mix", enabled, true,
                "Enables custom mute, volume, and pitch overrides for " + title + ".", mx, my);
        iy += 22;
        if (drawCycleRow(x + 10, iy, w - 20, "Mute Audio", muted ? "MUTED" : "Active",
                "Silences this sound category completely when set to MUTED.", mx, my)) {
            muted = !muted;
            HitJumpConfig.save();
        }
        iy += 22;
        volume = drawSliderRow(baseId + 1, x + 10, iy, w - 20, "Volume", volume, 0, 200, volume + "%",
                "Scales loudness for this sound category from 0% to 200%.", mx, my);
        iy += 22;
        pitch = drawSliderRow(baseId + 2, x + 10, iy, w - 20, "Pitch",
                pitch, 50, 200, String.format("%.2fx", pitch / 100.0F),
                "Lowers (0.50x) or raises (2.00x) pitch.", mx, my);
        out.apply(enabled, muted, volume, pitch);
        return y + cardH + 8;
    }

    private String formatTimePreset(int ticks) {
        if (ticks < 3000) return "Dawn";
        if (ticks < 10000) return "Noon";
        if (ticks < 15000) return "Sunset";
        return "Midnight";
    }

    private int nextTimePreset(int ticks) {
        if (ticks < 3000) return 6000;
        if (ticks < 10000) return 12500;
        if (ticks < 15000) return 18000;
        return 1000;
    }

    private void drawCard(int x, int y, int w, int h, String title) {
        fillRect(x, y, x + w, y + h, 0.12F, 0.13F, 0.16F, 0.95F);
        fillRect(x, y, x + w, y + 18, 0.15F, 0.17F, 0.21F, 1.0F);
        fillRect(x, y + 18, x + w, y + 19, 0.24F, 0.26F, 0.32F, 1.0F);
        drawLeftText(title, x + 10, y + 5, 0xFFFFFF);
    }

    private void drawInfoBadge(int labelX, int rowY, String label, int controlLeftX, String info, int mx, int my) {
        if (info == null || info.isEmpty()) return;
        int ix = labelX + HitJumpMod.getTextWidth(label) + 5;
        int iy = rowY + 3, sz = 11;
        if (ix + sz >= controlLeftX - 4) return;
        boolean hover = this.mouseInViewport && isInside(mx, my, ix - 1, iy - 1, sz + 2, sz + 2);
        fillRect(ix, iy, ix + sz, iy + sz,
                hover ? 0.34F : 0.20F, hover ? 0.50F : 0.24F, hover ? 0.74F : 0.33F, 1.0F);
        this.drawCenteredString(this.textRenderer, "i", ix + 6, iy + 2, hover ? 0xFFFFFF : 0xC6D0E0);
        if (hover) { this.hoveredTooltip = info; this.tooltipX = mx + 10; this.tooltipY = my + 10; }
    }

    private boolean drawToggleRow(int x, int y, int w, String label, boolean state, boolean useEnableText, String info, int mx, int my) {
        int pillW = 72, px = x + w - pillW;
        drawLeftText(label, x, y + 5, 0xD8DCE4);
        drawInfoBadge(x, y, label, px, info, mx, my);
        boolean hover = this.mouseInViewport && isInside(mx, my, px, y, pillW, 18);
        fillRect(px, y, px + pillW, y + 18,
                state ? (hover ? 0.20F : 0.14F) : (hover ? 0.36F : 0.24F),
                state ? (hover ? 0.56F : 0.45F) : (hover ? 0.18F : 0.15F),
                state ? (hover ? 0.28F : 0.22F) : (hover ? 0.18F : 0.16F), 1.0F);
        String text = useEnableText ? (state ? "Enabled" : "Disabled") : (state ? "ON" : "OFF");
        this.drawCenteredString(this.textRenderer, text, px + pillW / 2, y + 5, 0xFFFFFF);
        if (this.leftJustClicked && hover) { HitJumpConfig.save(); return !state; }
        return state;
    }

    private boolean drawCycleRow(int x, int y, int w, String label, String value, String info, int mx, int my) {
        int btnW = 108, bx = x + w - btnW;
        drawLeftText(label, x, y + 5, 0xD8DCE4);
        drawInfoBadge(x, y, label, bx, info, mx, my);
        boolean hover = this.mouseInViewport && isInside(mx, my, bx, y, btnW, 18);
        fillRect(bx, y, bx + btnW, y + 18,
                hover ? 0.24F : 0.18F, hover ? 0.27F : 0.20F, hover ? 0.34F : 0.26F, 1.0F);
        this.drawCenteredString(this.textRenderer, trimToWidth(value, btnW - 6), bx + btnW / 2, y + 5, 0xFFFFFF);
        return this.leftJustClicked && hover;
    }

    private void drawBindRow(int bindTarget, int x, int y, int w, String label, int keyCode, String info, int mx, int my) {
        int btnW = 114, bx = x + w - btnW;
        drawLeftText(label, x, y + 5, 0xD8DCE4);
        drawInfoBadge(x, y, label, bx, info, mx, my);
        boolean waiting = (this.waitingBindTarget == bindTarget);
        boolean hover = this.mouseInViewport && isInside(mx, my, bx, y, btnW, 18);
        fillRect(bx, y, bx + btnW, y + 18,
                waiting ? 0.38F : (hover ? 0.24F : 0.18F),
                waiting ? 0.32F : (hover ? 0.27F : 0.20F),
                waiting ? 0.14F : (hover ? 0.34F : 0.26F), 1.0F);
        String text = waiting ? "> Press Key <" : formatBindName(keyCode);
        this.drawCenteredString(this.textRenderer, text, bx + btnW / 2, y + 5, 0xFFFFFF);
        if (this.leftJustClicked && hover) {
            this.focusedInput = 0;
            if (waiting) this.waitingBindTarget = 0;
            else { this.waitingBindTarget = bindTarget; snapshotInputs(); }
        }
    }

    private void drawTextInputRow(int focusId, int x, int y, int w, String label, String value, String placeholder, String info, int mx, int my) {
        int boxW = 148, bx = x + w - boxW;
        drawLeftText(label, x, y + 5, 0xD8DCE4);
        drawInfoBadge(x, y, label, bx, info, mx, my);
        boolean focused = (this.focusedInput == focusId);
        boolean hover = this.mouseInViewport && isInside(mx, my, bx, y, boxW, 18);
        fillRect(bx - 1, y - 1, bx + boxW + 1, y + 19,
                focused ? 0.48F : 0.24F, focused ? 0.62F : 0.26F, focused ? 0.85F : 0.32F, 1.0F);
        fillRect(bx, y, bx + boxW, y + 18, 0.06F, 0.07F, 0.09F, 1.0F);
        if (this.leftJustClicked && hover) { this.focusedInput = focusId; this.waitingBindTarget = 0; }
        String val = (value != null) ? value : "";
        boolean hasVal = !val.isEmpty();
        String disp = hasVal
                ? trimToWidth(val, boxW - 10) + (focused && blinkCursor() ? "_" : "")
                : (focused && blinkCursor() ? "_" : placeholder);
        drawLeftText(disp, bx + 5, y + 5, hasVal ? 0xFFFFFF : 0x7A8290);
    }

    private int drawSliderRow(int id, int x, int y, int w, String label, int val, int min, int max, String readout, String info, int mx, int my) {
        int barW = 148, bx = x + w - barW, by = y + 2, bh = 14;
        drawLeftText(label, x, y + 5, 0xD8DCE4);
        drawInfoBadge(x, y, label, bx, info, mx, my);
        boolean hover = this.mouseInViewport && isInside(mx, my, bx, by, barW, bh);
        if (this.leftJustClicked && hover) { this.activeSliderId = id; this.focusedInput = 0; }
        if (this.leftDown && this.activeSliderId == id) {
            float ratio = clamp01((mx - bx) / (float) barW);
            val = min + Math.round(ratio * (max - min));
        }
        float pct = (max > min) ? ((val - min) / (float) (max - min)) : 0.0F;
        fillRect(bx, by, bx + barW, by + bh, 0.07F, 0.08F, 0.10F, 1.0F);
        fillRect(bx, by, bx + (int) (barW * pct), by + bh, 0.30F, 0.40F, 0.58F, 1.0F);
        this.drawCenteredString(this.textRenderer, readout, bx + barW / 2, by + 3, 0xFFFFFF);
        return clampInt(val, min, max);
    }

    private int[] drawInlineColorPicker(int pickerId, int x, int y, int w, int curRgb, int opacityOrNeg, String previewName, int mx, int my) {
        int svW = 156, svH = 74, hueX = x + svW + 6, hueW = 16;
        int infoX = hueX + hueW + 10, infoW = Math.max(80, w - (infoX - x));
        boolean hasAlpha = (opacityOrNeg >= 0);
        int alphaY = y + svH + 6, alphaW = svW + 6 + hueW, alphaH = 14;

        boolean isHudTextPicker = (pickerId == 4 || (pickerId >= 6 && pickerId <= 13));
        boolean isHudBgPicker = (pickerId >= 14 && pickerId <= 21);
        boolean isBgOpacityBar = isHudTextPicker || isHudBgPicker;

        int dragSv = pickerId * 10 + 1, dragHue = pickerId * 10 + 2, dragAlpha = pickerId * 10 + 3;

        if (this.leftJustClicked && this.mouseInViewport) {
            if (isInside(mx, my, x, y, svW, svH)) { this.activePickerDrag = dragSv; this.focusedInput = 0; }
            else if (isInside(mx, my, hueX, y, hueW, svH)) {
                this.activePickerDrag = dragHue; this.focusedInput = 0;
                if (pickerHsb[pickerId][2] < 0.08F) pickerHsb[pickerId][2] = 0.85F;
                if (pickerHsb[pickerId][1] < 0.08F) pickerHsb[pickerId][1] = 0.85F;
            } else if (hasAlpha && isInside(mx, my, x, alphaY, alphaW, alphaH)) {
                this.activePickerDrag = dragAlpha; this.focusedInput = 0;
            }
        }

        if (this.leftDown) {
            if (this.activePickerDrag == dragSv) {
                pickerHsb[pickerId][1] = clamp01((mx - x) / (float) svW);
                pickerHsb[pickerId][2] = 1.0F - clamp01((my - y) / (float) svH);
                curRgb = Color.HSBtoRGB(pickerHsb[pickerId][0], pickerHsb[pickerId][1], pickerHsb[pickerId][2]) & 0xFFFFFF;
            } else if (this.activePickerDrag == dragHue) {
                pickerHsb[pickerId][0] = clamp01((my - y) / (float) svH);
                curRgb = Color.HSBtoRGB(pickerHsb[pickerId][0], pickerHsb[pickerId][1], pickerHsb[pickerId][2]) & 0xFFFFFF;
            } else if (hasAlpha && this.activePickerDrag == dragAlpha) {
                opacityOrNeg = Math.round(clamp01((mx - x) / (float) alphaW) * 100.0F);
            }
        }

        int pureHue = Color.HSBtoRGB(pickerHsb[pickerId][0], 1.0F, 1.0F);
        float hr = ((pureHue >> 16) & 0xFF) / 255.0F, hg = ((pureHue >> 8) & 0xFF) / 255.0F, hb = (pureHue & 0xFF) / 255.0F;
        float cr = ((curRgb >> 16) & 0xFF) / 255.0F, cg = ((curRgb >> 8) & 0xFF) / 255.0F, cb = (curRgb & 0xFF) / 255.0F;
        float ca = hasAlpha ? (opacityOrNeg / 100.0F) : 1.0F;

        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_CURRENT_BIT | GL11.GL_LIGHTING_BIT);
        GL11.glDisable(GL11.GL_TEXTURE_2D);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        GL11.glShadeModel(GL11.GL_SMOOTH);

        drawQuad(x - 1, y - 1, x + svW + 1, y + svH + 1, 0.5F, 0.5F, 0.55F, 1.0F);
        GL11.glBegin(GL11.GL_QUADS);
        GL11.glColor4f(1, 1, 1, 1); GL11.glVertex2f(x, y);
        GL11.glColor4f(1, 1, 1, 1); GL11.glVertex2f(x, y + svH);
        GL11.glColor4f(hr, hg, hb, 1); GL11.glVertex2f(x + svW, y + svH);
        GL11.glColor4f(hr, hg, hb, 1); GL11.glVertex2f(x + svW, y);
        GL11.glEnd();
        GL11.glBegin(GL11.GL_QUADS);
        GL11.glColor4f(0, 0, 0, 0); GL11.glVertex2f(x, y);
        GL11.glColor4f(0, 0, 0, 1); GL11.glVertex2f(x, y + svH);
        GL11.glColor4f(0, 0, 0, 1); GL11.glVertex2f(x + svW, y + svH);
        GL11.glColor4f(0, 0, 0, 0); GL11.glVertex2f(x + svW, y);
        GL11.glEnd();

        float cx = x + pickerHsb[pickerId][1] * svW, cy = y + (1.0F - pickerHsb[pickerId][2]) * svH;
        drawQuad(cx - 3, cy - 3, cx + 3, cy + 3, 0, 0, 0, 1);
        drawQuad(cx - 2, cy - 2, cx + 2, cy + 2, 1, 1, 1, 1);

        drawQuad(hueX - 1, y - 1, hueX + hueW + 1, y + svH + 1, 0.5F, 0.5F, 0.55F, 1.0F);
        float[][] stops = {{1, 0, 0}, {1, 1, 0}, {0, 1, 0}, {0, 1, 1}, {0, 0, 1}, {1, 0, 1}, {1, 0, 0}};
        float segH = svH / 6.0F;
        for (int s = 0; s < 6; s++) {
            float y0 = y + s * segH, y1 = (s == 5) ? (y + svH) : (y + (s + 1) * segH);
            GL11.glBegin(GL11.GL_QUADS);
            GL11.glColor4f(stops[s][0], stops[s][1], stops[s][2], 1); GL11.glVertex2f(hueX, y0);
            GL11.glColor4f(stops[s + 1][0], stops[s + 1][1], stops[s + 1][2], 1); GL11.glVertex2f(hueX, y1);
            GL11.glColor4f(stops[s + 1][0], stops[s + 1][1], stops[s + 1][2], 1); GL11.glVertex2f(hueX + hueW, y1);
            GL11.glColor4f(stops[s][0], stops[s][1], stops[s][2], 1); GL11.glVertex2f(hueX + hueW, y0);
            GL11.glEnd();
        }
        float hy = y + pickerHsb[pickerId][0] * svH;
        drawQuad(hueX - 2, hy - 2, hueX + hueW + 2, hy + 2, 1, 1, 1, 1);
        drawQuad(hueX - 1, hy - 1, hueX + hueW + 1, hy + 1, 0, 0, 0, 1);

        if (hasAlpha) {
            drawQuad(x - 1, alphaY - 1, x + alphaW + 1, alphaY + alphaH + 1, 0.5F, 0.5F, 0.55F, 1.0F);
            drawQuad(x, alphaY, x + alphaW, alphaY + alphaH, 0.25F, 0.25F, 0.28F, 1.0F);
            GL11.glBegin(GL11.GL_QUADS);
            GL11.glColor4f(cr, cg, cb, 0); GL11.glVertex2f(x, alphaY);
            GL11.glColor4f(cr, cg, cb, 0); GL11.glVertex2f(x, alphaY + alphaH);
            GL11.glColor4f(cr, cg, cb, 1); GL11.glVertex2f(x + alphaW, alphaY + alphaH);
            GL11.glColor4f(cr, cg, cb, 1); GL11.glVertex2f(x + alphaW, alphaY);
            GL11.glEnd();
            float ax = x + ca * alphaW;
            drawQuad(ax - 2, alphaY - 1, ax + 2, alphaY + alphaH + 1, 1, 1, 1, 1);
        }

        drawQuad(infoX, y, infoX + infoW, y + 36, 0.16F, 0.18F, 0.22F, 1.0F);
        if (previewName != null) {
            int tw = HitJumpMod.getTextWidth(previewName);
            int midX = infoX + infoW / 2;
            drawQuad(midX - tw / 2 - 4, y + 11, midX + tw / 2 + 4, y + 25, cr, cg, cb, ca);
        } else {
            float swatchAlpha = (hasAlpha && !isHudTextPicker) ? ca : 1.0F;
            drawQuad(infoX + 4, y + 4, infoX + infoW - 4, y + 32, cr, cg, cb, swatchAlpha);
        }
        GL11.glPopAttrib();

        if (previewName != null) this.drawCenteredString(this.textRenderer, previewName, infoX + infoW / 2, y + 14, 0xFFFFFF);
        if (hasAlpha) {
            String alphaLabel = (isBgOpacityBar ? "Bg Opacity: " : "Opacity: ") + opacityOrNeg + "%";
            this.drawCenteredString(this.textRenderer, alphaLabel, x + alphaW / 2, alphaY + 3, 0xFFFFFF);
        }
        drawLeftText(String.format("Hex: #%06X", curRgb), infoX, y + 44, 0xD0D4DC);
        if (hasAlpha) drawLeftText((isBgOpacityBar ? "Bg: " : "Alpha: ") + opacityOrNeg + "%", infoX, y + 58, 0xA8B0BC);
        return new int[]{curRgb, opacityOrNeg};
    }

    private void drawInfoTooltip(String text, int rawX, int rawY) {
        List<String> lines = wrapText(text, 185);
        int maxW = 0;
        for (int i = 0; i < lines.size(); i++) {
            int lw = HitJumpMod.getTextWidth(lines.get(i));
            if (lw > maxW) maxW = lw;
        }
        int boxW = maxW + 12, boxH = (lines.size() * 10) + 10;
        int tx = rawX, ty = rawY;
        if (tx + boxW > this.width - 4) tx = this.width - boxW - 4;
        if (ty + boxH > this.height - 4) ty = rawY - boxH - 12;
        if (tx < 4) tx = 4;
        if (ty < 4) ty = 4;

        fillRect(tx - 1, ty - 1, tx + boxW + 1, ty + boxH + 1, 0.42F, 0.54F, 0.78F, 0.95F);
        fillRect(tx, ty, tx + boxW, ty + boxH, 0.06F, 0.07F, 0.10F, 0.97F);
        for (int i = 0; i < lines.size(); i++) drawLeftText(lines.get(i), tx + 6, ty + 5 + (i * 10), 0xEEF2F8);
    }

    private List<String> wrapText(String text, int maxWidth) {
        List<String> out = new ArrayList<String>();
        String[] words = text.split(" ");
        StringBuilder line = new StringBuilder();
        for (int i = 0; i < words.length; i++) {
            String candidate = (line.length() == 0) ? words[i] : (line.toString() + " " + words[i]);
            if (HitJumpMod.getTextWidth(candidate) <= maxWidth || line.length() == 0) {
                line.setLength(0); line.append(candidate);
            } else {
                out.add(line.toString()); line.setLength(0); line.append(words[i]);
            }
        }
        if (line.length() > 0) out.add(line.toString());
        return out;
    }

    private void renderScrollbar(int x, int y, int w, int h, int contentH, int mx, int my) {
        fillRect(x, y, x + w, y + h, 0.06F, 0.07F, 0.09F, 1.0F);
        if (this.maxScroll <= 0 || contentH <= 0) return;
        int thumbH = Math.max(24, (int) ((h / (float) contentH) * h));
        int trackRange = Math.max(1, h - thumbH);
        int thumbY = y + (int) ((this.scrollOffset / (float) this.maxScroll) * trackRange);

        boolean hover = isInside(mx, my, x - 2, y, w + 4, h);
        if (this.leftJustClicked && hover) this.draggingScrollbar = true;
        if (this.leftDown && this.draggingScrollbar) {
            float ratio = clamp01((my - y - thumbH / 2.0F) / (float) trackRange);
            this.scrollOffset = Math.round(ratio * this.maxScroll);
            thumbY = y + (int) (ratio * trackRange);
        }
        fillRect(x, thumbY, x + w, thumbY + thumbH,
                (hover || this.draggingScrollbar) ? 0.55F : 0.36F,
                (hover || this.draggingScrollbar) ? 0.60F : 0.40F,
                (hover || this.draggingScrollbar) ? 0.70F : 0.48F, 1.0F);
    }

    // ---------- Typing & Rebinding ----------

    private void handleTextTyping(HitJumpConfig config) {
        if (this.focusedInput == 0) { snapshotTypingKeys(); return; }
        boolean shift = isKeySafe(Keyboard.KEY_LSHIFT) || isKeySafe(Keyboard.KEY_RSHIFT);
        long now = System.currentTimeMillis();

        boolean backDown = isKeySafe(Keyboard.KEY_BACK);
        if (backDown && !this.typingKeyPrev[Keyboard.KEY_BACK]) {
            deleteLastChar(config); this.backspaceDownMs = now; this.lastBackspaceRepeatMs = now;
        } else if (backDown && (now - this.backspaceDownMs) > 360L && (now - this.lastBackspaceRepeatMs) > 55L) {
            deleteLastChar(config); this.lastBackspaceRepeatMs = now;
        }
        this.typingKeyPrev[Keyboard.KEY_BACK] = backDown;

        boolean enterDown = isKeySafe(Keyboard.KEY_RETURN) || isKeySafe(Keyboard.KEY_NUMPADENTER);
        if (enterDown && !this.typingKeyPrev[Keyboard.KEY_RETURN]) {
            if (this.focusedInput == 3) commitNewParodyLine(config);
            else { this.focusedInput = 0; HitJumpConfig.save(); }
        }
        this.typingKeyPrev[Keyboard.KEY_RETURN] = enterDown;

        for (int key = 1; key < 256; key++) {
            if (key == Keyboard.KEY_BACK || key == Keyboard.KEY_RETURN || key == Keyboard.KEY_NUMPADENTER) continue;
            boolean down = isKeySafe(key);
            if (down && !this.typingKeyPrev[key]) {
                char ch = mapKeyToChar(key, shift);
                if (ch != 0) appendChar(config, ch);
            }
            this.typingKeyPrev[key] = down;
        }
    }

    private void appendChar(HitJumpConfig c, char ch) {
        if (this.focusedInput == 1) {
            if (this.searchQuery.length() < 32) { this.searchQuery += ch; this.scrollOffset = 0; }
        } else if (this.focusedInput == 2) {
            if (c.parodyHeaderText == null) c.parodyHeaderText = "";
            if (c.parodyHeaderText.length() < 28) { c.parodyHeaderText += ch; HitJumpConfig.save(); }
        } else if (this.focusedInput == 3) {
            if (this.newParodyLineDraft.length() < 36) this.newParodyLineDraft += ch;
        } else if (this.focusedInput == 4) {
            if (c.spoofedNick == null) c.spoofedNick = "";
            if (c.spoofedNick.length() < 16 && ch != ' ') { c.spoofedNick += ch; HitJumpConfig.save(); }
        }
    }

    private void deleteLastChar(HitJumpConfig c) {
        if (this.focusedInput == 1 && !this.searchQuery.isEmpty()) {
            this.searchQuery = this.searchQuery.substring(0, this.searchQuery.length() - 1);
            this.scrollOffset = 0;
        } else if (this.focusedInput == 2 && c.parodyHeaderText != null && !c.parodyHeaderText.isEmpty()) {
            c.parodyHeaderText = c.parodyHeaderText.substring(0, c.parodyHeaderText.length() - 1);
            HitJumpConfig.save();
        } else if (this.focusedInput == 3 && !this.newParodyLineDraft.isEmpty()) {
            this.newParodyLineDraft = this.newParodyLineDraft.substring(0, this.newParodyLineDraft.length() - 1);
        } else if (this.focusedInput == 4 && c.spoofedNick != null && !c.spoofedNick.isEmpty()) {
            c.spoofedNick = c.spoofedNick.substring(0, c.spoofedNick.length() - 1);
            HitJumpConfig.save();
        }
    }

    private void commitNewParodyLine(HitJumpConfig c) {
        String trimmed = this.newParodyLineDraft.trim();
        if (trimmed.isEmpty()) return;
        if (c.parodyLines == null) c.parodyLines = new ArrayList<HitJumpConfig.ParodyLine>();
        c.parodyLines.add(new HitJumpConfig.ParodyLine(trimmed, true));
        this.newParodyLineDraft = "";
        HitJumpConfig.save();
    }

    private char mapKeyToChar(int key, boolean shift) {
        switch (key) {
            case Keyboard.KEY_SPACE: return ' ';
            case Keyboard.KEY_A: return shift ? 'A' : 'a'; case Keyboard.KEY_B: return shift ? 'B' : 'b';
            case Keyboard.KEY_C: return shift ? 'C' : 'c'; case Keyboard.KEY_D: return shift ? 'D' : 'd';
            case Keyboard.KEY_E: return shift ? 'E' : 'e'; case Keyboard.KEY_F: return shift ? 'F' : 'f';
            case Keyboard.KEY_G: return shift ? 'G' : 'g'; case Keyboard.KEY_H: return shift ? 'H' : 'h';
            case Keyboard.KEY_I: return shift ? 'I' : 'i'; case Keyboard.KEY_J: return shift ? 'J' : 'j';
            case Keyboard.KEY_K: return shift ? 'K' : 'k'; case Keyboard.KEY_L: return shift ? 'L' : 'l';
            case Keyboard.KEY_M: return shift ? 'M' : 'm'; case Keyboard.KEY_N: return shift ? 'N' : 'n';
            case Keyboard.KEY_O: return shift ? 'O' : 'o'; case Keyboard.KEY_P: return shift ? 'P' : 'p';
            case Keyboard.KEY_Q: return shift ? 'Q' : 'q'; case Keyboard.KEY_R: return shift ? 'R' : 'r';
            case Keyboard.KEY_S: return shift ? 'S' : 's'; case Keyboard.KEY_T: return shift ? 'T' : 't';
            case Keyboard.KEY_U: return shift ? 'U' : 'u'; case Keyboard.KEY_V: return shift ? 'V' : 'v';
            case Keyboard.KEY_W: return shift ? 'W' : 'w'; case Keyboard.KEY_X: return shift ? 'X' : 'x';
            case Keyboard.KEY_Y: return shift ? 'Y' : 'y'; case Keyboard.KEY_Z: return shift ? 'Z' : 'z';
            case Keyboard.KEY_0: return shift ? ')' : '0'; case Keyboard.KEY_1: return shift ? '!' : '1';
            case Keyboard.KEY_2: return shift ? '@' : '2'; case Keyboard.KEY_3: return shift ? '#' : '3';
            case Keyboard.KEY_4: return shift ? '$' : '4'; case Keyboard.KEY_5: return shift ? '%' : '5';
            case Keyboard.KEY_6: return shift ? '^' : '6'; case Keyboard.KEY_7: return shift ? '&' : '7';
            case Keyboard.KEY_8: return shift ? '*' : '8'; case Keyboard.KEY_9: return shift ? '(' : '9';
            case Keyboard.KEY_MINUS: return shift ? '_' : '-'; case Keyboard.KEY_EQUALS: return shift ? '+' : '=';
            case Keyboard.KEY_LBRACKET: return shift ? '{' : '['; case Keyboard.KEY_RBRACKET: return shift ? '}' : ']';
            case Keyboard.KEY_SEMICOLON: return shift ? ':' : ';'; case Keyboard.KEY_APOSTROPHE: return shift ? '"' : '\'';
            case Keyboard.KEY_COMMA: return shift ? '<' : ','; case Keyboard.KEY_PERIOD: return shift ? '>' : '.';
            case Keyboard.KEY_SLASH: return shift ? '?' : '/'; case Keyboard.KEY_BACKSLASH: return shift ? '|' : '\\';
            default: return 0;
        }
    }

    private void snapshotTypingKeys() {
        for (int k = 1; k < 256; k++) this.typingKeyPrev[k] = isKeySafe(k);
    }

    private void handleKeyRebinding(HitJumpConfig config) {
        if (this.waitingBindTarget == 0) return;
        boolean allowMouse = (this.waitingBindTarget == 3 || this.waitingBindTarget == 4 || this.waitingBindTarget == 5);

        for (int key = 1; key < 256; key++) {
            boolean down = isKeySafe(key);
            if (down && !this.keysHeldAtClick[key]) {
                if (key == Keyboard.KEY_ESCAPE) {
                    if (this.waitingBindTarget == 8) applyBoundCode(config, 0);
                } else {
                    applyBoundCode(config, key);
                }
                this.waitingBindTarget = 0;
                return;
            } else if (!down) this.keysHeldAtClick[key] = false;
        }

        if (allowMouse) {
            int btnCount = 0;
            try { btnCount = Math.min(Mouse.getButtonCount(), this.mouseHeldAtClick.length); } catch (Throwable ignored) {}
            for (int b = 1; b < btnCount; b++) {
                boolean down = false;
                try { down = Mouse.isButtonDown(b); } catch (Throwable ignored) {}
                if (down && !this.mouseHeldAtClick[b]) {
                    applyBoundCode(config, -100 + b);
                    this.waitingBindTarget = 0;
                    return;
                } else if (!down) this.mouseHeldAtClick[b] = false;
            }
        }
    }

    private void applyBoundCode(HitJumpConfig c, int code) {
        if (this.waitingBindTarget == 1) c.menuKeyCode = code;
        else if (this.waitingBindTarget == 2) c.menuModifierKey = code;
        else if (this.waitingBindTarget == 3) c.godPlaceKeyCode = code;
        else if (this.waitingBindTarget == 4) c.toggleSprintKeyCode = code;
        else if (this.waitingBindTarget == 5) c.coachExplainKeyCode = code;
        else if (this.waitingBindTarget == 6) c.focusArrowsNextKey = code;
        else if (this.waitingBindTarget == 7) c.focusArrowsAckKey = code;
        else if (this.waitingBindTarget == 8) c.focusArrowsToggleKey = code;
        HitJumpConfig.save();
    }

    private void snapshotInputs() {
        for (int k = 1; k < 256; k++) this.keysHeldAtClick[k] = isKeySafe(k);
        int btnCount = 0;
        try { btnCount = Math.min(Mouse.getButtonCount(), this.mouseHeldAtClick.length); } catch (Throwable ignored) {}
        for (int b = 0; b < this.mouseHeldAtClick.length; b++) {
            if (b < btnCount) {
                try { this.mouseHeldAtClick[b] = Mouse.isButtonDown(b); } catch (Throwable ignored) { this.mouseHeldAtClick[b] = false; }
            } else this.mouseHeldAtClick[b] = false;
        }
    }

    private boolean matchesFilter(String filter, String keywords) {
        if (filter == null || filter.isEmpty()) return true;
        String[] parts = filter.split("\\s+");
        for (int i = 0; i < parts.length; i++) {
            if (!parts[i].isEmpty() && !keywords.contains(parts[i])) return false;
        }
        return true;
    }

    private String trimToWidth(String text, int maxWidth) {
        if (text == null) return "";
        if (HitJumpMod.getTextWidth(text) <= maxWidth) return text;
        String s = text;
        while (s.length() > 1 && HitJumpMod.getTextWidth(s + "..") > maxWidth) s = s.substring(0, s.length() - 1);
        return s + "..";
    }

    private boolean blinkCursor() {
        return ((System.currentTimeMillis() / 480L) % 2L) == 0L;
    }

    private void enableScissor(int x, int y, int w, int h) {
        double scaleX = Display.getWidth() / (double) Math.max(1, this.width);
        double scaleY = Display.getHeight() / (double) Math.max(1, this.height);
        int sx = (int) Math.floor(x * scaleX);
        int sw = (int) Math.ceil(w * scaleX);
        int sy = (int) Math.floor((this.height - (y + h)) * scaleY);
        int sh = (int) Math.ceil(h * scaleY);
        GL11.glEnable(GL11.GL_SCISSOR_TEST);
        GL11.glScissor(Math.max(0, sx), Math.max(0, sy), Math.max(0, sw), Math.max(0, sh));
    }

    private void drawLeftText(String text, int x, int y, int color) {
        int w = HitJumpMod.getTextWidth(text);
        this.drawCenteredString(this.textRenderer, text, x + w / 2, y, color);
    }

    private void fillRect(float x0, float y0, float x1, float y1, float r, float g, float b, float a) {
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_CURRENT_BIT);
        GL11.glDisable(GL11.GL_TEXTURE_2D);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        drawQuad(x0, y0, x1, y1, r, g, b, a);
        GL11.glPopAttrib();
    }

    private void drawQuad(float x0, float y0, float x1, float y1, float r, float g, float b, float a) {
        GL11.glColor4f(r, g, b, a);
        GL11.glBegin(GL11.GL_QUADS);
        GL11.glVertex2f(x0, y0); GL11.glVertex2f(x0, y1);
        GL11.glVertex2f(x1, y1); GL11.glVertex2f(x1, y0);
        GL11.glEnd();
    }

    private boolean isInside(int mx, int my, int x, int y, int w, int h) {
        return mx >= x && mx <= x + w && my >= y && my <= y + h;
    }

    private boolean isKeySafe(int key) {
        try { return Keyboard.isKeyDown(key); } catch (Throwable ignored) { return false; }
    }

    private float clamp01(float v) {
        return v < 0.0F ? 0.0F : (v > 1.0F ? 1.0F : v);
    }

    private int clampInt(int v, int min, int max) {
        return v < min ? min : (v > max ? max : v);
    }

    private String formatBindName(int code) {
        if (code == 0) return "None";
        if (code < 0) {
            int btn = code + 100;
            if (btn == 0) return "Left Click";
            if (btn == 1) return "Right Click";
            if (btn == 2) return "Middle Mouse";
            return "Mouse " + (btn + 1);
        }
        String keyName = Keyboard.getKeyName(code);
        return keyName != null ? keyName : ("Key " + code);
    }

    @Override
    public void removed() {
        savePositionState();
        this.waitingBindTarget = 0;
        this.focusedInput = 0;
        HitJumpConfig.save();
    }
}
