package com.slate.ui;

import com.slate.core.Category;
import com.slate.core.Module;
import com.slate.core.Setting;
import com.slate.core.SlateClient;
import com.slate.core.SlateGlState;
import com.slate.core.SlateInput;
import com.slate.core.SlateRenderBridge;
import com.slate.manager.LocalNicker;
import com.slate.manager.MacroManager;
import com.slate.manager.ProfileManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screen.Screen;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

import java.util.ArrayList;
import java.util.List;

public class SlateClickGuiScreen extends Screen {
    private static final List<SlateWindow> WINDOWS = new ArrayList<SlateWindow>();
    private static boolean windowsCreated = false;
    private static boolean textInputCurrentlyFocused = false;

    public static boolean isTextFocused() {
        return textInputCurrentlyFocused;
    }

    private float openProgress = 0.0F;
    private boolean wasLeftDown = false;
    private boolean wasRightDown = false;
    private boolean leftJustClicked = false;
    private boolean rightJustClicked = false;

    // Active drag / edit / keybind states
    private SlateWindow draggingWindow = null;
    private Setting.NumberSetting draggingNumSetting = null;
    private Setting.ColorSetting draggingOpacityColor = null;
    private String draggingCustomSlider = null;
    private double sliderX = 0.0D, sliderW = 1.0D;

    private Module listeningModuleBind = null;
    private Setting.KeybindSetting listeningSettingBind = null;
    private ProfileManager.ProfileMeta listeningProfileBind = null;
    private MacroManager.MacroEntry listeningMacroBind = null;
    private boolean listeningMenuBind = false;

    // Text editing fields
    private String searchQuery = "";
    private String newProfileText = "";
    private String newMacroText = "";
    private String focusedInputId = null; // "search", "profile_new", "macro_new", "nicker", "setting:<mod>:<id>"
    private Setting.TextSetting focusedTextSetting = null;

    // Dual Info System: short hover tooltip + detailed "i" modal card
    private String hoverShortTooltip = null;
    private int hoverTipX = 0, hoverTipY = 0;
    private Module detailedInfoModule = null;

    private static final int[] COLOR_SWATCHES = {
            0xFFFFFF, 0x2DD4BF, 0x38BDF8, 0x818CF8, 0xF472B6, 0xEF4444, 0xFB923C, 0xFACC15, 0x4ADE80
    };

    public SlateClickGuiScreen() {
    }

    public boolean isPauseScreen() { return false; }
    public boolean shouldPauseGame() { return false; }

    public void init() {
        Keyboard.enableRepeatEvents(true);
        ensureWindowsInitialized();
        this.openProgress = 0.0F;
        this.wasLeftDown = Mouse.isButtonDown(0);
        this.wasRightDown = Mouse.isButtonDown(1);
    }

    public void removed() { onGuiClosedCleanup(); }
    public void onClose() { onGuiClosedCleanup(); }

    private void onGuiClosedCleanup() {
        textInputCurrentlyFocused = false;
        Keyboard.enableRepeatEvents(false);
        for (int i = 0; i < WINDOWS.size(); i++) {
            WINDOWS.get(i).saveLayout();
        }
        ProfileManager.get().saveActiveProfile();
        MacroManager.get().save();
    }

    private void ensureWindowsInitialized() {
        int sw = Math.max(480, this.width);
        if (windowsCreated) {
            for (int i = 0; i < WINDOWS.size(); i++) {
                WINDOWS.get(i).loadLayoutIfSaved();
            }
            return;
        }
        windowsCreated = true;
        WINDOWS.clear();

        // Master Hub on the right (Vape-inspired)
        WINDOWS.add(new SlateWindow("hub", SlateClient.CLIENT_NAME, null, SlateTheme.accentRgb(),
                sw - 148, 28, 136, 330, true));

        // Floating Category Windows
        Category[] cats = Category.values();
        for (int i = 0; i < cats.length; i++) {
            Category cat = cats[i];
            int col = i % 3;
            int row = i / 3;
            boolean defOpen = (i < 2);
            WINDOWS.add(new SlateWindow("cat_" + cat.name().toLowerCase(), cat.displayName, cat,
                    cat.accentColor, 18 + col * 158, 28 + row * 190, 148, 245, defOpen));
        }

        // Management Floating Windows
        WINDOWS.add(new SlateWindow("profiles", "Profiles", null, 0x38BDF8, 18, 220, 152, 210, false));
        WINDOWS.add(new SlateWindow("macros", "Macros", null, 0xFBBF24, 178, 220, 160, 210, false));
        WINDOWS.add(new SlateWindow("nicker", "Local Nicker", null, 0xF472B6, 346, 220, 154, 170, false));
        WINDOWS.add(new SlateWindow("ui_settings", "UI & Theme", null, 0x2DD4BF, 178, 36, 166, 255, false));
        WINDOWS.add(new SlateWindow("credits", "Credits", null, 0x818CF8, 352, 36, 156, 120, false));
    }

    private SlateWindow getWindow(String id) {
        for (int i = 0; i < WINDOWS.size(); i++) {
            if (WINDOWS.get(i).id.equals(id)) return WINDOWS.get(i);
        }
        return null;
    }

    public void render(int mouseX, int mouseY, float tickDelta) {
        SlateTheme.beginFrame();
        ensureWindowsInitialized();
        this.openProgress = SlateTheme.approach(this.openProgress, 1.0F, 12.0F);

        // Poll Mouse buttons & wheel cleanly
        boolean leftDown = Mouse.isButtonDown(0);
        boolean rightDown = Mouse.isButtonDown(1);
        this.leftJustClicked = leftDown && !this.wasLeftDown;
        this.rightJustClicked = rightDown && !this.wasRightDown;
        this.wasLeftDown = leftDown;
        this.wasRightDown = rightDown;

        // Check mouse button binding when listening
        if (isListeningForBind()) {
            for (int btn = 0; btn < 5; btn++) {
                if (Mouse.isButtonDown(btn) && (btn >= 2 || this.leftJustClicked || this.rightJustClicked)) {
                    applyCapturedBind(SlateInput.encodeMouseButton(btn));
                    this.leftJustClicked = false;
                    this.rightJustClicked = false;
                    break;
                }
            }
        }

        if (!leftDown) {
            draggingWindow = null;
            draggingNumSetting = null;
            draggingOpacityColor = null;
            draggingCustomSlider = null;
        }

        updateActiveSliders(mouseX);

        int wheel = Mouse.getDWheel();
        if (wheel != 0) {
            for (int i = WINDOWS.size() - 1; i >= 0; i--) {
                SlateWindow win = WINDOWS.get(i);
                if (win.open && win.isBodyHovered(mouseX, mouseY)) {
                    win.scrollBy(wheel);
                    break;
                }
            }
        }

        this.hoverShortTooltip = null;
        textInputCurrentlyFocused = (this.focusedInputId != null);

        SlateGlState.push2D();
        try {
            SlateClient client = SlateClient.get();
            float eased = SlateTheme.easeOutCubic(this.openProgress);

            // 1. Modern Frosted Background Blur
            SlateBlur.renderBackdrop(this.width, this.height, client.uiBackgroundBlur, client.uiBlurRadius, eased);

            // 2. Handle clicking empty space to unfocus text boxes / close modal
            boolean clickedInsideAny = false;
            if (detailedInfoModule != null) {
                clickedInsideAny = true; // Modal consumes clicks first
            } else {
                for (int i = WINDOWS.size() - 1; i >= 0; i--) {
                    SlateWindow win = WINDOWS.get(i);
                    if (win.open && win.isAnywhereHovered(mouseX, mouseY)) {
                        clickedInsideAny = true;
                        if (this.leftJustClicked) {
                            // Bring clicked window to front
                            WINDOWS.remove(i);
                            WINDOWS.add(win);
                        }
                        break;
                    }
                }
            }
            if (this.leftJustClicked && !clickedInsideAny) {
                focusedInputId = null;
                focusedTextSetting = null;
            }

            // 3. Render all open floating windows
            for (int i = 0; i < WINDOWS.size(); i++) {
                SlateWindow win = WINDOWS.get(i);
                win.updateAnimation(this.width, this.height);
                if (win.openAnim <= 0.02F) continue;
                renderFloatingWindow(win, mouseX, mouseY, win.openAnim * eased);
            }

            // 4. If Search Query is active, render floating Search Results card (supports "Preview" search!)
            if (searchQuery != null && !searchQuery.trim().isEmpty()) {
                renderSearchResultsOverlay(mouseX, mouseY, eased);
            }

            // 5. Render Detailed "i" Info Modal if open
            if (detailedInfoModule != null) {
                renderDetailedInfoModal(mouseX, mouseY);
            } else if (hoverShortTooltip != null && !hoverShortTooltip.isEmpty()) {
                renderShortHoverTooltip(hoverShortTooltip, hoverTipX, hoverTipY);
            }

            // 6. Status Toast (Profile Switch / Keybind Listening)
            String toast = isListeningForBind()
                    ? "Press any Key or Mouse Button to bind (ESC to cancel, Backspace to clear)..."
                    : ProfileManager.get().getActiveNotification();
            if (!toast.isEmpty()) {
                int tw = SlateGuiHelper.textWidth(this.textRenderer, toast) + 18;
                int tx = (this.width - tw) / 2;
                int ty = this.height - 26;
                SlateGlState.drawRoundedRect(tx, ty, tw, 18, 5, SlateTheme.headerBg(0.95F));
                SlateGlState.drawRoundedOutline(tx, ty, tw, 18, 5, 1.0F, SlateTheme.accentArgb(180));
                SlateGuiHelper.drawCenteredText(this.textRenderer, toast, this.width * 0.5F, ty + 5, SlateTheme.textPrimary(), false);
            }
        } finally {
            SlateGlState.pop2D();
        }
    }

    // ---------- Floating Window Chrome ----------

    private void renderFloatingWindow(SlateWindow win, int mx, int my, float animAlpha) {
        if (draggingWindow == win) {
            win.x = mx - win.dragOffsetX;
            win.y = my - win.dragOffsetY;
            win.clampToScreen(this.width, this.height);
        }

        boolean hdrHover = (detailedInfoModule == null) && win.isHeaderHovered(mx, my);
        if (hdrHover && this.leftJustClicked && draggingWindow == null) {
            draggingWindow = win;
            win.dragOffsetX = mx - win.x;
            win.dragOffsetY = my - win.y;
        } else if (hdrHover && this.rightJustClicked) {
            win.collapsed = !win.collapsed;
        }

        int bodyH = win.getVisibleBodyHeight();
        int totalH = SlateWindow.HEADER_HEIGHT + (win.collapsed ? 0 : bodyH);

        // Subtle shadow + rounded body
        SlateGlState.drawRoundedRect(win.x - 1, win.y + 1, win.width + 2, totalH + 2, 7, 0x44000000);
        SlateGlState.drawRoundedRect(win.x, win.y, win.width, totalH, 6, SlateTheme.panelBg(animAlpha));
        SlateGlState.drawRoundedRect(win.x, win.y, win.width, SlateWindow.HEADER_HEIGHT, 6, SlateTheme.headerBg(animAlpha));

        // Accent indicator strip on header left
        SlateGlState.drawRoundedRect(win.x + 6, win.y + 6, 3, 12, 1.5D, 0xFF000000 | win.accentRgb);
        SlateGuiHelper.drawText(this.textRenderer, win.title, win.x + 14, win.y + 8, SlateTheme.textPrimary(), false);

        // Collapse chevron / close mark on non-hub headers
        if (!"hub".equals(win.id)) {
            boolean hoverClose = (detailedInfoModule == null)
                    && SlateGuiHelper.isInside(mx, my, win.x + win.width - 18, win.y + 4, 14, 16);
            SlateGuiHelper.drawText(this.textRenderer, "x", win.x + win.width - 13, win.y + 7,
                    hoverClose ? 0xFFF87171 : SlateTheme.textMuted(), false);
            if (hoverClose && this.leftJustClicked) {
                win.open = false;
                this.leftJustClicked = false;
            }
        } else {
            String profBadge = SlateGuiHelper.trimToWidth(this.textRenderer, ProfileManager.get().getActiveProfileName(), 48);
            int pw = SlateGuiHelper.textWidth(this.textRenderer, profBadge);
            SlateGuiHelper.drawText(this.textRenderer, profBadge, win.x + win.width - pw - 8, win.y + 8,
                    0xFF000000 | SlateTheme.accentRgb(), false);
        }

        // Crisp hairline border
        SlateGlState.drawRoundedOutline(win.x, win.y, win.width, totalH, 6, 1.0F, SlateTheme.border(animAlpha));

        if (win.collapsed) return;

        // Scissored body render
        double bodyTop = win.y + SlateWindow.HEADER_HEIGHT;
        boolean inputAllowed = (detailedInfoModule == null) && SlateGuiHelper.isInside(mx, my, win.x, bodyTop, win.width, bodyH);

        SlateGuiHelper.beginScissor(win.x, bodyTop, win.width, bodyH, this.width, this.height);
        try {
            int startY = (int) Math.round(bodyTop + 4 - win.scrollOffset);
            int endY;
            if ("hub".equals(win.id)) endY = renderHubBody(win, startY, mx, my, inputAllowed, animAlpha);
            else if (win.category != null) endY = renderCategoryBody(win, startY, mx, my, inputAllowed, animAlpha);
            else if ("profiles".equals(win.id)) endY = renderProfilesBody(win, startY, mx, my, inputAllowed);
            else if ("macros".equals(win.id)) endY = renderMacrosBody(win, startY, mx, my, inputAllowed);
            else if ("nicker".equals(win.id)) endY = renderNickerBody(win, startY, mx, my, inputAllowed);
            else if ("ui_settings".equals(win.id)) endY = renderUiSettingsBody(win, startY, mx, my, inputAllowed);
            else endY = renderCreditsBody(win, startY);

            win.lastContentHeight = Math.max(24, (endY - startY) + 8);
        } finally {
            SlateGuiHelper.endScissor();
        }
    }

    // ---------- 1. Master Hub Body ----------

    private int renderHubBody(SlateWindow win, int y, int mx, int my, boolean allow, float alpha) {
        int x = (int) win.x + 6;
        int w = win.width - 12;

        // Search input box ("Search or type 'Preview'...")
        y = drawTextBox("search", x, y, w, searchQuery, "Search / 'Preview'...", mx, my, allow);
        y += 6;

        // Category launcher buttons
        Category[] cats = Category.values();
        for (int i = 0; i < cats.length; i++) {
            Category cat = cats[i];
            SlateWindow cw = getWindow("cat_" + cat.name().toLowerCase());
            boolean isOpen = (cw != null && cw.open);
            int enabledCount = countEnabled(cat);
            String badge = enabledCount > 0 ? String.valueOf(enabledCount) : ">";
            if (drawHubRow(x, y, w, cat.displayName, badge, isOpen, cat.accentColor, mx, my, allow, alpha)) {
                if (cw != null) {
                    cw.open = !cw.open;
                    if (cw.open) bringToFront(cw);
                }
            }
            y += 20;
        }

        // Divider
        SlateGlState.drawRect(x + 4, y + 3, w - 8, 1, SlateTheme.border(alpha));
        y += 9;

        // Direct HUD Layout Editor launcher
        if (drawHubRow(x, y, w, "HUD Editor", "[]", false, 0x26C6DA, mx, my, allow, alpha)) {
            onGuiClosedCleanup();
            Minecraft mc = SlateRenderBridge.cachedClient;
            if (mc != null) SlateGuiHelper.openScreen(mc, new com.slate.hud.HudEditorScreen());
            return y + 20;
        }
        y += 19;

        // Management windows
        String[][] mgmt = {
                {"profiles", "Profiles"},
                {"macros", "Macros"},
                {"nicker", "Local Nicker"},
                {"ui_settings", "UI & Theme"},
                {"credits", "Credits"}
        };
        for (int i = 0; i < mgmt.length; i++) {
            SlateWindow mw = getWindow(mgmt[i][0]);
            boolean isOpen = (mw != null && mw.open);
            if (drawHubRow(x, y, w, mgmt[i][1], isOpen ? "*" : ">", isOpen, SlateTheme.accentRgb(), mx, my, allow, alpha)) {
                if (mw != null) {
                    mw.open = !mw.open;
                    if (mw.open) bringToFront(mw);
                }
            }
            y += 19;
        }
        return y;
    }

    private boolean drawHubRow(int x, int y, int w, String label, String rightText, boolean active,
                               int accentRgb, int mx, int my, boolean allow, float alpha) {
        boolean hover = allow && SlateGuiHelper.isInside(mx, my, x, y, w, 17);
        int bg = SlateTheme.rowBg(hover ? 1.0F : 0.0F, active, alpha);
        SlateGlState.drawRoundedRect(x, y, w, 17, 4, bg);
        if (active) {
            SlateGlState.drawRoundedRect(x, y + 3, 2.5D, 11, 1.2D, 0xFF000000 | accentRgb);
        }
        SlateGuiHelper.drawText(this.textRenderer, label, x + 7, y + 5,
                active ? SlateTheme.textPrimary() : SlateTheme.textMuted(), false);
        int rw = SlateGuiHelper.textWidth(this.textRenderer, rightText);
        SlateGuiHelper.drawText(this.textRenderer, rightText, x + w - rw - 6, y + 5,
                active ? (0xFF000000 | accentRgb) : SlateTheme.textMuted(), false);
        return hover && this.leftJustClicked;
    }

    // ---------- 2. Category Window Body (Compact Rows + 3-Dot Drawers + Dual Info) ----------

    private int renderCategoryBody(SlateWindow win, int y, int mx, int my, boolean allow, float alpha) {
        int x = (int) win.x + 5;
        int w = win.width - 10;
        List<Module> list = SlateClient.get().getModulesByCategory(win.category);

        if (list.isEmpty()) {
            SlateGuiHelper.drawText(this.textRenderer, "Modules arrive in Wave 3+", x + 4, y + 6, SlateTheme.textMuted(), false);
            return y + 22;
        }

        for (int i = 0; i < list.size(); i++) {
            Module mod = list.get(i);
            y = renderModuleRowAndDrawer(mod, x, y, w, mx, my, allow, alpha);
        }
        return y;
    }

    private int renderModuleRowAndDrawer(Module mod, int x, int y, int w, int mx, int my, boolean allow, float alpha) {
        mod.toggleAnim = SlateTheme.approach(mod.toggleAnim, mod.isEnabled() ? 1.0F : 0.0F, 14.0F);
        boolean rowHover = allow && SlateGuiHelper.isInside(mx, my, x, y, w, 19);
        mod.hoverAnim = SlateTheme.approach(mod.hoverAnim, rowHover ? 1.0F : 0.0F, 16.0F);

        int bg = SlateTheme.rowBg(mod.hoverAnim, mod.isEnabled(), alpha);
        SlateGlState.drawRoundedRect(x, y, w, 19, 4, bg);
        if (mod.toggleAnim > 0.02F) {
            SlateGlState.drawRoundedRect(x, y + 3, 2.5D, 13 * mod.toggleAnim, 1.2D, 0xFF000000 | mod.category.accentColor);
        }

        // Hit regions: [i button] and [3-dot button] on the right
        int dotsX = x + w - 14;
        int infoX = x + w - 27;
        boolean dotsHover = allow && SlateGuiHelper.isInside(mx, my, dotsX - 2, y, 16, 19);
        boolean infoHover = allow && SlateGuiHelper.isInside(mx, my, infoX - 2, y, 13, 19);

        String displayName = SlateGuiHelper.trimToWidth(this.textRenderer, mod.name, w - 36);
        SlateGuiHelper.drawText(this.textRenderer, displayName, x + 7, y + 6,
                mod.isEnabled() ? SlateTheme.textPrimary() : SlateTheme.textMuted(), false);

        // Info "i" icon
        SlateGuiHelper.drawText(this.textRenderer, "i", infoX + 2, y + 6,
                infoHover ? (0xFF000000 | SlateTheme.accentRgb()) : SlateTheme.textMuted(), false);

        // 3-dot drawer toggle icon
        SlateGuiHelper.drawText(this.textRenderer, mod.expandedInGui ? "-" : ":", dotsX + 3, y + 6,
                (dotsHover || mod.expandedInGui) ? SlateTheme.textPrimary() : SlateTheme.textMuted(), false);

        // Hover short tooltip over module name
        if (rowHover && !dotsHover && !infoHover && !mod.shortInfo.isEmpty()) {
            this.hoverShortTooltip = mod.shortInfo;
            this.hoverTipX = mx + 10;
            this.hoverTipY = my + 10;
        }

        if (infoHover && this.leftJustClicked) {
            this.detailedInfoModule = mod;
            this.leftJustClicked = false;
        } else if (dotsHover && this.leftJustClicked) {
            mod.expandedInGui = !mod.expandedInGui;
            this.leftJustClicked = false;
        } else if (rowHover && this.leftJustClicked) {
            mod.toggle();
            ProfileManager.get().saveActiveProfile();
            this.leftJustClicked = false;
        } else if (rowHover && this.rightJustClicked) {
            mod.expandedInGui = !mod.expandedInGui;
            this.rightJustClicked = false;
        }

        y += 21;

        // Inline Settings Drawer (Universal Customization Engine)
        if (mod.expandedInGui) {
            int drawerStartY = y;
            int dy = y + 4;
            int dx = x + 4;
            int dw = w - 8;

            // Module Keybind Row
            String bindLabel = (listeningModuleBind == mod) ? "> Press Key <" : SlateInput.getBindName(mod.getKeyCode());
            if (drawMiniActionRow(dx, dy, dw, "Keybind", bindLabel, mx, my, allow)) {
                clearBindListeners();
                listeningModuleBind = mod;
            }
            dy += 16;

            // Auto-render all declared Settings
            List<Setting> settings = mod.getSettings();
            for (int s = 0; s < settings.size(); s++) {
                dy = renderSettingControl(mod, settings.get(s), dx, dy, dw, mx, my, allow);
            }

            // Reset Module button
            if (drawMiniActionRow(dx, dy, dw, "Defaults", "Reset", mx, my, allow)) {
                mod.resetSettings();
                ProfileManager.get().saveActiveProfile();
            }
            dy += 18;

            // Draw subtle recessed drawer outline behind controls
            SlateGlState.drawRoundedOutline(x + 1, drawerStartY, w - 2, dy - drawerStartY, 4, 1.0F, SlateTheme.border(alpha * 0.7F));
            y = dy + 4;
        }
        return y;
    }

    private int renderSettingControl(Module mod, Setting setting, int x, int y, int w, int mx, int my, boolean allow) {
        boolean hover = allow && SlateGuiHelper.isInside(mx, my, x, y, w, 16);
        if (hover && !setting.description.isEmpty()) {
            this.hoverShortTooltip = setting.description;
            this.hoverTipX = mx + 10;
            this.hoverTipY = my + 10;
        }

        if (setting instanceof Setting.BoolSetting) {
            Setting.BoolSetting bs = (Setting.BoolSetting) setting;
            bs.animProgress = SlateTheme.approach(bs.animProgress, bs.get() ? 1.0F : 0.0F, 16.0F);
            SlateGuiHelper.drawText(this.textRenderer, SlateGuiHelper.trimToWidth(this.textRenderer, bs.name, w - 28),
                    x + 2, y + 4, SlateTheme.textPrimary(), false);
            SlateGuiHelper.drawTogglePill(x + w - 23, y + 2.5D, bs.animProgress, SlateTheme.accentRgb());
            if (hover && this.leftJustClicked) {
                bs.toggle();
                ProfileManager.get().saveActiveProfile();
                this.leftJustClicked = false;
            }
            return y + 17;
        }

        if (setting instanceof Setting.NumberSetting) {
            Setting.NumberSetting ns = (Setting.NumberSetting) setting;
            String valStr = ns.formatValue();
            int vw = SlateGuiHelper.textWidth(this.textRenderer, valStr);
            SlateGuiHelper.drawText(this.textRenderer, SlateGuiHelper.trimToWidth(this.textRenderer, ns.name, w - vw - 6),
                    x + 2, y + 2, SlateTheme.textMuted(), false);
            SlateGuiHelper.drawText(this.textRenderer, valStr, x + w - vw - 2, y + 2, SlateTheme.textPrimary(), false);

            int barY = y + 13;
            SlateGlState.drawRoundedRect(x + 2, barY, w - 4, 4, 2, SlateTheme.isLight() ? 0xFFCBD5E1 : 0xFF252C3D);
            double fillW = Math.max(4.0D, (w - 4) * ns.getNormalized());
            SlateGlState.drawRoundedRect(x + 2, barY, fillW, 4, 2, 0xFF000000 | SlateTheme.accentRgb());

            boolean barHover = allow && SlateGuiHelper.isInside(mx, my, x, y + 9, w, 12);
            if (barHover && this.leftJustClicked) {
                draggingNumSetting = ns;
                sliderX = x + 2;
                sliderW = Math.max(10, w - 4);
                this.leftJustClicked = false;
            }
            return y + 22;
        }

        if (setting instanceof Setting.ModeSetting) {
            Setting.ModeSetting ms = (Setting.ModeSetting) setting;
            if (drawMiniActionRow(x, y, w, ms.name, ms.getMode(), mx, my, allow)) {
                ms.cycle();
                ProfileManager.get().saveActiveProfile();
            }
            return y + 17;
        }

        if (setting instanceof Setting.ColorSetting) {
            Setting.ColorSetting cs = (Setting.ColorSetting) setting;
            SlateGuiHelper.drawText(this.textRenderer, SlateGuiHelper.trimToWidth(this.textRenderer, cs.name, w - 48),
                    x + 2, y + 2, SlateTheme.textMuted(), false);
            // Chroma toggle pill
            boolean chHover = allow && SlateGuiHelper.isInside(mx, my, x + w - 44, y, 42, 12);
            SlateGuiHelper.drawText(this.textRenderer, cs.isChroma() ? "Chroma*" : "Chroma",
                    x + w - 42, y + 2, cs.isChroma() ? (0xFF000000 | SlateTheme.accentRgb()) : SlateTheme.textMuted(), false);
            if (chHover && this.leftJustClicked) {
                cs.setChroma(!cs.isChroma());
                ProfileManager.get().saveActiveProfile();
                this.leftJustClicked = false;
            }
            // Swatches
            int sy = y + 13;
            int swSize = Math.max(9, (w - 4) / COLOR_SWATCHES.length - 2);
            for (int c = 0; c < COLOR_SWATCHES.length; c++) {
                int sx = x + 2 + c * (swSize + 2);
                int rgb = COLOR_SWATCHES[c];
                SlateGlState.drawRoundedRect(sx, sy, swSize, 8, 2, 0xFF000000 | rgb);
                if (cs.getRawRgb() == rgb && !cs.isChroma()) {
                    SlateGlState.drawRoundedOutline(sx - 1, sy - 1, swSize + 2, 10, 2, 1.0F, 0xFFFFFFFF);
                }
                if (allow && SlateGuiHelper.isInside(mx, my, sx, sy, swSize, 9) && this.leftJustClicked) {
                    cs.setChroma(false);
                    cs.setRgb(rgb);
                    ProfileManager.get().saveActiveProfile();
                    this.leftJustClicked = false;
                }
            }
            // Opacity bar
            int oy = sy + 11;
            SlateGlState.drawRoundedRect(x + 2, oy, w - 4, 4, 2, SlateTheme.isLight() ? 0xFFCBD5E1 : 0xFF252C3D);
            SlateGlState.drawRoundedRect(x + 2, oy, (w - 4) * (cs.getOpacity() / 100.0D), 4, 2, 0xFF000000 | cs.resolveRgb(0.0F));
            if (allow && SlateGuiHelper.isInside(mx, my, x, oy - 3, w, 10) && this.leftJustClicked) {
                draggingOpacityColor = cs;
                sliderX = x + 2;
                sliderW = Math.max(10, w - 4);
                this.leftJustClicked = false;
            }
            return oy + 10;
        }

        if (setting instanceof Setting.KeybindSetting) {
            Setting.KeybindSetting ks = (Setting.KeybindSetting) setting;
            String val = (listeningSettingBind == ks) ? "> Press <" : SlateInput.getBindName(ks.getKeyCode());
            if (drawMiniActionRow(x, y, w, ks.name, val, mx, my, allow)) {
                clearBindListeners();
                listeningSettingBind = ks;
            }
            return y + 17;
        }

        if (setting instanceof Setting.TextSetting) {
            Setting.TextSetting ts = (Setting.TextSetting) setting;
            SlateGuiHelper.drawText(this.textRenderer, ts.name, x + 2, y + 1, SlateTheme.textMuted(), false);
            String tid = "setting:" + mod.id + ":" + ts.id;
            int nextY = drawTextBox(tid, x, y + 11, w, ts.get(), "Type here...", mx, my, allow);
            if (tid.equals(focusedInputId)) {
                focusedTextSetting = ts;
            }
            return nextY + 3;
        }

        return y + 16;
    }

    // ---------- 3. Management Windows (Profiles, Macros, Nicker, UI & Theme, Credits) ----------

    private int renderProfilesBody(SlateWindow win, int y, int mx, int my, boolean allow) {
        int x = (int) win.x + 6;
        int w = win.width - 12;

        y = drawTextBox("profile_new", x, y, w - 34, newProfileText, "New profile...", mx, my, allow);
        if (drawSmallButton(x + w - 31, y - 16, 31, 16, "+ Add", SlateTheme.accentRgb(), mx, my, allow)) {
            if (ProfileManager.get().createProfile(newProfileText)) {
                newProfileText = "";
                focusedInputId = null;
            }
        }
        y += 5;

        List<ProfileManager.ProfileMeta> list = ProfileManager.get().getProfiles();
        String active = ProfileManager.get().getActiveProfileName();
        for (int i = 0; i < list.size(); i++) {
            ProfileManager.ProfileMeta pm = list.get(i);
            boolean isAct = pm.name.equalsIgnoreCase(active);
            boolean rowHover = allow && SlateGuiHelper.isInside(mx, my, x, y, w - 42, 17);
            SlateGlState.drawRoundedRect(x, y, w, 17, 4, SlateTheme.rowBg(rowHover ? 1.0F : 0.0F, isAct, 1.0F));
            SlateGuiHelper.drawText(this.textRenderer, SlateGuiHelper.trimToWidth(this.textRenderer, pm.name, w - 52),
                    x + 5, y + 5, isAct ? SlateTheme.textPrimary() : SlateTheme.textMuted(), false);
            if (rowHover && this.leftJustClicked) {
                ProfileManager.get().loadProfile(pm.name);
                this.leftJustClicked = false;
            }
            String keyLbl = (listeningProfileBind == pm) ? "..." : SlateInput.getBindName(pm.keyCode);
            if (drawSmallButton(x + w - 42, y + 1, 26, 15, keyLbl, 0x334155, mx, my, allow)) {
                clearBindListeners();
                listeningProfileBind = pm;
            }
            if (list.size() > 1 && drawSmallButton(x + w - 14, y + 1, 14, 15, "x", 0x7F1D1D, mx, my, allow)) {
                ProfileManager.get().deleteProfile(pm.name);
                break;
            }
            y += 19;
        }
        return y;
    }

    private int renderMacrosBody(SlateWindow win, int y, int mx, int my, boolean allow) {
        int x = (int) win.x + 6;
        int w = win.width - 12;

        y = drawTextBox("macro_new", x, y, w - 34, newMacroText, "/ping or text...", mx, my, allow);
        if (drawSmallButton(x + w - 31, y - 16, 31, 16, "+ Add", SlateTheme.accentRgb(), mx, my, allow)) {
            if (!newMacroText.trim().isEmpty()) {
                MacroManager.get().addMacro(newMacroText.trim(), newMacroText.trim(), 0);
                newMacroText = "";
                focusedInputId = null;
            }
        }
        y += 5;

        List<MacroManager.MacroEntry> list = MacroManager.get().getMacros();
        for (int i = 0; i < list.size(); i++) {
            MacroManager.MacroEntry m = list.get(i);
            SlateGlState.drawRoundedRect(x, y, w, 17, 4, SlateTheme.rowBg(0.0F, m.enabled, 1.0F));
            SlateGuiHelper.drawText(this.textRenderer, SlateGuiHelper.trimToWidth(this.textRenderer, m.message, w - 52),
                    x + 5, y + 5, m.enabled ? SlateTheme.textPrimary() : SlateTheme.textMuted(), false);
            String keyLbl = (listeningMacroBind == m) ? "..." : SlateInput.getBindName(m.keyCode);
            if (drawSmallButton(x + w - 42, y + 1, 26, 15, keyLbl, 0x334155, mx, my, allow)) {
                clearBindListeners();
                listeningMacroBind = m;
            }
            if (drawSmallButton(x + w - 14, y + 1, 14, 15, "x", 0x7F1D1D, mx, my, allow)) {
                MacroManager.get().removeMacro(i);
                break;
            }
            y += 19;
        }
        return y;
    }

    private int renderNickerBody(SlateWindow win, int y, int mx, int my, boolean allow) {
        int x = (int) win.x + 6;
        int w = win.width - 12;
        LocalNicker n = LocalNicker.get();

        if (drawMiniActionRow(x, y, w, "Hide Your Nick", n.isEnabled() ? "ON" : "OFF", mx, my, allow)) {
            n.setEnabled(!n.isEnabled());
            ProfileManager.get().saveActiveProfile();
        }
        y += 18;

        SlateGuiHelper.drawText(this.textRenderer, "Fake Name (clearable):", x + 2, y, SlateTheme.textMuted(), false);
        y = drawTextBox("nicker", x, y + 10, w, n.getEditableFakeName(), "Enter fake name...", mx, my, allow);
        y += 4;

        if (drawMiniActionRow(x, y, w, "Word-Boundary", n.isWordBoundaryGuard() ? "ON" : "OFF", mx, my, allow)) {
            n.setWordBoundaryGuard(!n.isWordBoundaryGuard());
            ProfileManager.get().saveActiveProfile();
        }
        y += 17;
        if (drawMiniActionRow(x, y, w, "Hide Others", n.isHideOtherPlayers() ? "ON" : "OFF", mx, my, allow)) {
            n.setHideOtherPlayers(!n.isHideOtherPlayers());
            ProfileManager.get().saveActiveProfile();
        }
        y += 18;

        int half = (w - 4) / 2;
        if (drawSmallButton(x, y, half, 16, "Randomize", SlateTheme.accentRgb(), mx, my, allow)) {
            n.randomizeFakeName();
            ProfileManager.get().saveActiveProfile();
        }
        if (drawSmallButton(x + half + 4, y, half, 16, "Reset Alias", 0x334155, mx, my, allow)) {
            n.resetOtherAliases();
        }
        return y + 20;
    }

    private int renderUiSettingsBody(SlateWindow win, int y, int mx, int my, boolean allow) {
        int x = (int) win.x + 6;
        int w = win.width - 12;
        SlateClient c = SlateClient.get();

        if (drawMiniActionRow(x, y, w, "Theme", SlateTheme.themeName(c.uiThemeMode), mx, my, allow)) {
            c.uiThemeMode = (c.uiThemeMode + 1) % 3;
            ProfileManager.get().saveActiveProfile();
        }
        y += 17;

        y = drawCustomSlider("ui_trans", "UI Opacity", c.uiTransparency + "%",
                (c.uiTransparency - 35) / 65.0D, x, y, w, mx, my, allow);

        if (drawMiniActionRow(x, y, w, "Menu Blur", c.uiBackgroundBlur ? "ON" : "OFF", mx, my, allow)) {
            c.uiBackgroundBlur = !c.uiBackgroundBlur;
            ProfileManager.get().saveActiveProfile();
        }
        y += 17;

        y = drawCustomSlider("blur_rad", "Blur Strength", c.uiBlurRadius + "px",
                (c.uiBlurRadius - 2) / 14.0D, x, y, w, mx, my, allow);

        // Accent Swatches
        SlateGuiHelper.drawText(this.textRenderer, "Accent Color", x + 2, y + 1, SlateTheme.textMuted(), false);
        y += 11;
        int sw = (w - 4) / SlateTheme.ACCENT_PRESETS.length - 2;
        for (int i = 0; i < SlateTheme.ACCENT_PRESETS.length; i++) {
            int sx = x + 2 + i * (sw + 2);
            int rgb = SlateTheme.ACCENT_PRESETS[i];
            SlateGlState.drawRoundedRect(sx, y, sw, 9, 2, 0xFF000000 | rgb);
            if (c.uiAccentRgb == rgb) {
                SlateGlState.drawRoundedOutline(sx - 1, y - 1, sw + 2, 11, 2, 1.0F, 0xFFFFFFFF);
            }
            if (allow && SlateGuiHelper.isInside(mx, my, sx, y, sw, 10) && this.leftJustClicked) {
                c.uiAccentRgb = rgb;
                ProfileManager.get().saveActiveProfile();
                this.leftJustClicked = false;
            }
        }
        y += 14;

        if (drawMiniActionRow(x, y, w, "HUD Subtle BG", c.universalHudSubtleBg ? "ON" : "OFF", mx, my, allow)) {
            c.universalHudSubtleBg = !c.universalHudSubtleBg;
            ProfileManager.get().saveActiveProfile();
        }
        y += 17;
        y = drawCustomSlider("hud_bg_op", "HUD BG Opacity", c.universalHudBgOpacity + "%",
                c.universalHudBgOpacity / 100.0D, x, y, w, mx, my, allow);

        if (drawMiniActionRow(x, y, w, "HUD Glow", c.universalHudGlow ? "ON" : "OFF", mx, my, allow)) {
            c.universalHudGlow = !c.universalHudGlow;
            ProfileManager.get().saveActiveProfile();
        }
        y += 17;
        y = drawCustomSlider("hud_glow_op", "HUD Glow Opacity", c.universalHudGlowOpacity + "%",
                c.universalHudGlowOpacity / 100.0D, x, y, w, mx, my, allow);

        String mkLbl = listeningMenuBind ? "> Press <" : SlateInput.getBindName(c.menuKeyCode);
        if (drawMiniActionRow(x, y, w, "Menu Key", mkLbl, mx, my, allow)) {
            clearBindListeners();
            listeningMenuBind = true;
        }
        return y + 18;
    }

    private int renderCreditsBody(SlateWindow win, int y) {
        int x = (int) win.x + 8;
        SlateGuiHelper.drawText(this.textRenderer, SlateClient.CLIENT_NAME + " v" + SlateClient.CLIENT_VERSION,
                x, y + 2, 0xFF000000 | SlateTheme.accentRgb(), false);
        SlateGuiHelper.drawText(this.textRenderer, "Creator: " + SlateClient.CREDITS_AUTHOR,
                x, y + 18, SlateTheme.textPrimary(), false);
        SlateGuiHelper.drawText(this.textRenderer, SlateClient.CREDITS_YOUTUBE,
                x, y + 32, SlateTheme.textMuted(), false);
        List<String> wrapped = SlateGuiHelper.wrapText(this.textRenderer, SlateClient.CREDITS_NOTE, win.width - 16);
        int cy = y + 48;
        for (int i = 0; i < wrapped.size(); i++) {
            SlateGuiHelper.drawText(this.textRenderer, wrapped.get(i), x, cy, SlateTheme.textMuted(), false);
            cy += 11;
        }
        return cy + 6;
    }

    // ---------- 4. Search & "Preview" Quick-Finder Overlay ----------

    private void renderSearchResultsOverlay(int mx, int my, float alpha) {
        List<Module> matches = SlateClient.get().searchModules(searchQuery);
        boolean previewSearch = searchQuery.trim().equalsIgnoreCase("preview") || searchQuery.trim().equalsIgnoreCase("previews");

        int w = 180;
        int x = Math.max(12, this.width - 148 - w - 10);
        int y = 28;
        int rowCount = Math.min(10, Math.max(1, matches.size()));
        int h = 26 + rowCount * 20;

        SlateGlState.drawRoundedRect(x, y, w, h, 6, SlateTheme.panelBg(alpha));
        SlateGlState.drawRoundedRect(x, y, w, 20, 6, SlateTheme.headerBg(alpha));
        SlateGlState.drawRoundedOutline(x, y, w, h, 6, 1.0F, SlateTheme.accentArgb(180));

        String title = previewSearch ? ("Preview Modules (" + matches.size() + ")") : ("Search (" + matches.size() + ")");
        SlateGuiHelper.drawText(this.textRenderer, title, x + 8, y + 6, 0xFF000000 | SlateTheme.accentRgb(), false);

        int ry = y + 24;
        if (matches.isEmpty()) {
            SlateGuiHelper.drawText(this.textRenderer, "No matching modules.", x + 8, ry + 4, SlateTheme.textMuted(), false);
            return;
        }

        for (int i = 0; i < matches.size() && i < 10; i++) {
            Module m = matches.get(i);
            boolean hover = (detailedInfoModule == null) && SlateGuiHelper.isInside(mx, my, x + 5, ry, w - 10, 17);
            SlateGlState.drawRoundedRect(x + 5, ry, w - 10, 17, 4, SlateTheme.rowBg(hover ? 1.0F : 0.0F, m.isEnabled(), alpha));
            SlateGuiHelper.drawText(this.textRenderer, SlateGuiHelper.trimToWidth(this.textRenderer, m.name, w - 68),
                    x + 10, ry + 5, SlateTheme.textPrimary(), false);

            if (previewSearch && m.getPreviewSetting() != null) {
                Setting.BoolSetting ps = m.getPreviewSetting();
                if (drawSmallButton(x + w - 54, ry + 1, 46, 15, ps.get() ? "Prev ON" : "Prev OFF",
                        ps.get() ? SlateTheme.accentRgb() : 0x334155, mx, my, detailedInfoModule == null)) {
                    ps.toggle();
                    ProfileManager.get().saveActiveProfile();
                }
            } else if (hover && this.leftJustClicked) {
                m.toggle();
                ProfileManager.get().saveActiveProfile();
                this.leftJustClicked = false;
            }
            ry += 19;
        }
    }

    // ---------- 5. Dual Info System (Short Hover Tooltip + Detailed "i" Modal) ----------

    private void renderShortHoverTooltip(String text, int tx, int ty) {
        int maxW = 190;
        List<String> lines = SlateGuiHelper.wrapText(this.textRenderer, text, maxW);
        if (lines.isEmpty()) return;
        int w = 0;
        for (int i = 0; i < lines.size(); i++) {
            w = Math.max(w, SlateGuiHelper.textWidth(this.textRenderer, lines.get(i)));
        }
        w += 14;
        int h = lines.size() * 11 + 10;
        if (tx + w > this.width - 6) tx = this.width - w - 6;
        if (ty + h > this.height - 6) ty = this.height - h - 6;

        SlateGlState.drawRoundedRect(tx, ty, w, h, 5, SlateTheme.headerBg(0.96F));
        SlateGlState.drawRoundedOutline(tx, ty, w, h, 5, 1.0F, SlateTheme.accentArgb(160));
        int ly = ty + 5;
        for (int i = 0; i < lines.size(); i++) {
            SlateGuiHelper.drawText(this.textRenderer, lines.get(i), tx + 7, ly, SlateTheme.textPrimary(), false);
            ly += 11;
        }
    }

    private void renderDetailedInfoModal(int mx, int my) {
        int w = Math.min(320, this.width - 40);
        List<String> lines = SlateGuiHelper.wrapText(this.textRenderer, detailedInfoModule.detailedInfo, w - 24);
        int h = Math.max(88, 56 + lines.size() * 12);
        int x = (this.width - w) / 2;
        int y = (this.height - h) / 2;

        SlateGlState.drawRect(0, 0, this.width, this.height, 0x66000000);
        SlateGlState.drawRoundedRect(x, y, w, h, 7, SlateTheme.panelBg(0.98F));
        SlateGlState.drawRoundedRect(x, y, w, 24, 7, SlateTheme.headerBg(0.98F));
        SlateGlState.drawRoundedOutline(x, y, w, h, 7, 1.2F, SlateTheme.accentArgb(210));

        SlateGuiHelper.drawText(this.textRenderer, detailedInfoModule.name + " — Detailed Info",
                x + 10, y + 8, 0xFF000000 | SlateTheme.accentRgb(), false);

        int ly = y + 32;
        for (int i = 0; i < lines.size(); i++) {
            SlateGuiHelper.drawText(this.textRenderer, lines.get(i), x + 12, ly, SlateTheme.textPrimary(), false);
            ly += 12;
        }

        if (drawSmallButton(x + w - 58, y + h - 22, 48, 16, "Close", SlateTheme.accentRgb(), mx, my, true)) {
            detailedInfoModule = null;
        } else if (this.leftJustClicked && !SlateGuiHelper.isInside(mx, my, x, y, w, h)) {
            detailedInfoModule = null;
            this.leftJustClicked = false;
        }
    }

    // ---------- Shared Micro-Controls & Input ----------

    private int drawTextBox(String id, int x, int y, int w, String value, String placeholder, int mx, int my, boolean allow) {
        boolean focused = id.equals(focusedInputId);
        boolean hover = allow && SlateGuiHelper.isInside(mx, my, x, y, w, 16);
        SlateGlState.drawRoundedRect(x, y, w, 16, 4, SlateTheme.inputBg(focused));
        SlateGlState.drawRoundedOutline(x, y, w, 16, 4, 1.0F, focused ? SlateTheme.accentArgb(220) : SlateTheme.border(0.8F));

        String shown = (value == null || value.isEmpty()) ? (focused ? "|" : placeholder)
                : (focused && (System.currentTimeMillis() / 450L) % 2L == 0L ? value + "|" : value);
        int col = (value == null || value.isEmpty()) ? SlateTheme.textMuted() : SlateTheme.textPrimary();
        SlateGuiHelper.drawText(this.textRenderer, SlateGuiHelper.trimToWidth(this.textRenderer, shown, w - 10),
                x + 5, y + 4, col, false);

        if (hover && this.leftJustClicked) {
            focusedInputId = id;
            if (!id.startsWith("setting:")) focusedTextSetting = null;
            this.leftJustClicked = false;
        }
        return y + 18;
    }

    private boolean drawMiniActionRow(int x, int y, int w, String left, String right, int mx, int my, boolean allow) {
        boolean hover = allow && SlateGuiHelper.isInside(mx, my, x, y, w, 15);
        if (hover) SlateGlState.drawRoundedRect(x, y, w, 15, 3, SlateTheme.rowBg(0.8F, false, 1.0F));
        SlateGuiHelper.drawText(this.textRenderer, SlateGuiHelper.trimToWidth(this.textRenderer, left, w - 52),
                x + 2, y + 4, SlateTheme.textMuted(), false);
        int rw = SlateGuiHelper.textWidth(this.textRenderer, right);
        SlateGuiHelper.drawText(this.textRenderer, right, x + w - rw - 3, y + 4, SlateTheme.textPrimary(), false);
        if (hover && this.leftJustClicked) {
            this.leftJustClicked = false;
            return true;
        }
        return false;
    }

    private boolean drawSmallButton(int x, int y, int w, int h, String label, int rgb, int mx, int my, boolean allow) {
        boolean hover = allow && SlateGuiHelper.isInside(mx, my, x, y, w, h);
        SlateGlState.drawRoundedRect(x, y, w, h, 3.5D, (hover ? 0xEE000000 : 0xBB000000) | (rgb & 0xFFFFFF));
        SlateGuiHelper.drawCenteredText(this.textRenderer, label, x + w * 0.5F, y + (h - 8) * 0.5F, 0xFFFFFFFF, false);
        if (hover && this.leftJustClicked) {
            this.leftJustClicked = false;
            return true;
        }
        return false;
    }

    private int drawCustomSlider(String id, String label, String valStr, double norm,
                                 int x, int y, int w, int mx, int my, boolean allow) {
        int vw = SlateGuiHelper.textWidth(this.textRenderer, valStr);
        SlateGuiHelper.drawText(this.textRenderer, label, x + 2, y + 2, SlateTheme.textMuted(), false);
        SlateGuiHelper.drawText(this.textRenderer, valStr, x + w - vw - 2, y + 2, SlateTheme.textPrimary(), false);
        int barY = y + 12;
        SlateGlState.drawRoundedRect(x + 2, barY, w - 4, 4, 2, SlateTheme.isLight() ? 0xFFCBD5E1 : 0xFF252C3D);
        SlateGlState.drawRoundedRect(x + 2, barY, Math.max(4.0D, (w - 4) * Math.max(0.0D, Math.min(1.0D, norm))),
                4, 2, 0xFF000000 | SlateTheme.accentRgb());
        if (allow && SlateGuiHelper.isInside(mx, my, x, y + 8, w, 11) && this.leftJustClicked) {
            draggingCustomSlider = id;
            sliderX = x + 2;
            sliderW = Math.max(10, w - 4);
            this.leftJustClicked = false;
        }
        return y + 20;
    }

    private void updateActiveSliders(int mouseX) {
        if (draggingNumSetting != null) {
            double norm = Math.max(0.0D, Math.min(1.0D, (mouseX - sliderX) / sliderW));
            draggingNumSetting.set(draggingNumSetting.min + norm * (draggingNumSetting.max - draggingNumSetting.min));
        } else if (draggingOpacityColor != null) {
            double norm = Math.max(0.0D, Math.min(1.0D, (mouseX - sliderX) / sliderW));
            draggingOpacityColor.setOpacity((int) Math.round(norm * 100.0D));
        } else if (draggingCustomSlider != null) {
            double norm = Math.max(0.0D, Math.min(1.0D, (mouseX - sliderX) / sliderW));
            SlateClient c = SlateClient.get();
            if ("ui_trans".equals(draggingCustomSlider)) c.uiTransparency = 35 + (int) Math.round(norm * 65.0D);
            else if ("blur_rad".equals(draggingCustomSlider)) c.uiBlurRadius = 2 + (int) Math.round(norm * 14.0D);
            else if ("hud_bg_op".equals(draggingCustomSlider)) c.universalHudBgOpacity = (int) Math.round(norm * 100.0D);
            else if ("hud_glow_op".equals(draggingCustomSlider)) c.universalHudGlowOpacity = (int) Math.round(norm * 100.0D);
        }
    }

    // ---------- Keyboard Typing & Keybind Capture ----------

    protected void keyPressed(char chr, int key) { onKeyInput(chr, key); }
    protected void keyTyped(char chr, int key) { onKeyInput(chr, key); }

    private void onKeyInput(char chr, int key) {
        if (isListeningForBind()) {
            if (key == Keyboard.KEY_ESCAPE) {
                clearBindListeners();
            } else if (key == Keyboard.KEY_BACK || key == Keyboard.KEY_DELETE) {
                applyCapturedBind(0);
            } else if (key > 0) {
                applyCapturedBind(key);
            }
            return;
        }

        if (key == Keyboard.KEY_ESCAPE) {
            if (detailedInfoModule != null) { detailedInfoModule = null; return; }
            if (focusedInputId != null) { focusedInputId = null; focusedTextSetting = null; return; }
            closeSelf();
            return;
        }

        if (focusedInputId != null) {
            handleTextTyping(chr, key);
            return;
        }

        if (key == SlateClient.get().menuKeyCode) {
            closeSelf();
        }
    }

    private void handleTextTyping(char chr, int key) {
        String cur = getFocusedTextValue();
        if (key == Keyboard.KEY_BACK) {
            if (!cur.isEmpty()) setFocusedTextValue(cur.substring(0, cur.length() - 1));
            return;
        }
        if (key == Keyboard.KEY_RETURN) {
            if ("profile_new".equals(focusedInputId) && ProfileManager.get().createProfile(newProfileText)) {
                newProfileText = "";
            } else if ("macro_new".equals(focusedInputId) && !newMacroText.trim().isEmpty()) {
                MacroManager.get().addMacro(newMacroText.trim(), newMacroText.trim(), 0);
                newMacroText = "";
            }
            focusedInputId = null;
            focusedTextSetting = null;
            return;
        }
        if (chr >= 32 && chr != 127) {
            setFocusedTextValue(cur + chr);
        }
    }

    private String getFocusedTextValue() {
        if ("search".equals(focusedInputId)) return searchQuery;
        if ("profile_new".equals(focusedInputId)) return newProfileText;
        if ("macro_new".equals(focusedInputId)) return newMacroText;
        if ("nicker".equals(focusedInputId)) return LocalNicker.get().getEditableFakeName();
        if (focusedTextSetting != null) return focusedTextSetting.get();
        return "";
    }

    private void setFocusedTextValue(String val) {
        if ("search".equals(focusedInputId)) searchQuery = val;
        else if ("profile_new".equals(focusedInputId)) newProfileText = val.length() > 24 ? val.substring(0, 24) : val;
        else if ("macro_new".equals(focusedInputId)) newMacroText = val.length() > 64 ? val.substring(0, 64) : val;
        else if ("nicker".equals(focusedInputId)) {
            LocalNicker.get().setEditableFakeName(val);
            ProfileManager.get().saveActiveProfile();
        } else if (focusedTextSetting != null) {
            focusedTextSetting.set(val);
            ProfileManager.get().saveActiveProfile();
        }
    }

    private boolean isListeningForBind() {
        return listeningModuleBind != null || listeningSettingBind != null
                || listeningProfileBind != null || listeningMacroBind != null || listeningMenuBind;
    }

    private void clearBindListeners() {
        listeningModuleBind = null;
        listeningSettingBind = null;
        listeningProfileBind = null;
        listeningMacroBind = null;
        listeningMenuBind = false;
    }

    private void applyCapturedBind(int code) {
        if (listeningModuleBind != null) {
            listeningModuleBind.setKeyCode(code);
            ProfileManager.get().saveActiveProfile();
        } else if (listeningSettingBind != null) {
            listeningSettingBind.setKeyCode(code);
            ProfileManager.get().saveActiveProfile();
        } else if (listeningProfileBind != null) {
            ProfileManager.get().setProfileKeybind(listeningProfileBind.name, code);
        } else if (listeningMacroBind != null) {
            listeningMacroBind.keyCode = code;
            MacroManager.get().save();
        } else if (listeningMenuBind && code > 0) {
            SlateClient.get().menuKeyCode = code;
            ProfileManager.get().saveActiveProfile();
        }
        clearBindListeners();
    }

    private int countEnabled(Category cat) {
        List<Module> list = SlateClient.get().getModulesByCategory(cat);
        int c = 0;
        for (int i = 0; i < list.size(); i++) {
            if (list.get(i).isEnabled()) c++;
        }
        return c;
    }

    private void bringToFront(SlateWindow win) {
        WINDOWS.remove(win);
        WINDOWS.add(win);
    }

    private void closeSelf() {
        onGuiClosedCleanup();
        Minecraft mc = SlateRenderBridge.cachedClient;
        if (mc != null) SlateGuiHelper.openScreen(mc, null);
    }
}
