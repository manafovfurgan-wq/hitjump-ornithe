package com.slate.hud;

import com.slate.core.Module;
import com.slate.core.SlateClient;
import com.slate.core.SlateGlState;
import com.slate.core.SlateRenderBridge;
import com.slate.manager.ProfileManager;
import com.slate.ui.SlateClickGuiScreen;
import com.slate.ui.SlateGuiHelper;
import com.slate.ui.SlateTheme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screen.Screen;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

import java.util.ArrayList;
import java.util.List;

public class HudEditorScreen extends Screen {
    private HudModule draggingHud = null;
    private float dragOffX = 0.0F;
    private float dragOffY = 0.0F;

    private boolean wasLeftDown = false;
    private boolean wasRightDown = false;
    private boolean snapXActive = false;
    private boolean snapYActive = false;

    public boolean isPauseScreen() { return false; }
    public boolean shouldPauseGame() { return false; }

    public void init() {
        wasLeftDown = Mouse.isButtonDown(0);
        wasRightDown = Mouse.isButtonDown(1);
        List<HudModule> huds = collectHudModules();
        for (int i = 0; i < huds.size(); i++) {
            huds.get(i).loadHudLayout();
        }
    }

    public void removed() { saveAll(); }
    public void onClose() { saveAll(); }

    private void saveAll() {
        List<HudModule> huds = collectHudModules();
        for (int i = 0; i < huds.size(); i++) {
            huds.get(i).saveHudLayout();
        }
        ProfileManager.get().saveActiveProfile();
    }

    private List<HudModule> collectHudModules() {
        List<HudModule> out = new ArrayList<HudModule>();
        List<Module> all = SlateClient.get().getModules();
        for (int i = 0; i < all.size(); i++) {
            if (all.get(i) instanceof HudModule) {
                out.add((HudModule) all.get(i));
            }
        }
        return out;
    }

    public void render(int mouseX, int mouseY, float tickDelta) {
        SlateTheme.beginFrame();

        boolean leftDown = Mouse.isButtonDown(0);
        boolean rightDown = Mouse.isButtonDown(1);
        boolean leftClicked = leftDown && !wasLeftDown;
        boolean rightClicked = rightDown && !wasRightDown;
        wasLeftDown = leftDown;
        wasRightDown = rightDown;
        if (!leftDown) draggingHud = null;

        int wheel = Mouse.getDWheel();
        List<HudModule> huds = collectHudModules();
        Minecraft mc = SlateRenderBridge.cachedClient;

        SlateGlState.push2D();
        try {
            // Subtle dark overlay so HUD widgets stand out cleanly
            SlateGlState.drawRect(0, 0, this.width, this.height, 0x5506080E);

            // Top Toolbar
            int barW = 290;
            int barX = (this.width - barW) / 2;
            int barY = 10;
            SlateGlState.drawRoundedRect(barX, barY, barW, 40, 6, SlateTheme.headerBg(0.95F));
            SlateGlState.drawRoundedOutline(barX, barY, barW, 40, 6, 1.0F, SlateTheme.accentArgb(180));
            SlateGuiHelper.drawCenteredText(this.textRenderer, "Slate.gg HUD Editor  |  Drag: Move  |  Scroll: Resize  |  RMB: Toggle",
                    this.width * 0.5F, barY + 6, SlateTheme.textPrimary(), false);

            int btnW = 100;
            int resetX = barX + 36;
            int backX = barX + barW - 36 - btnW;
            int btnY = barY + 20;

            boolean hoverReset = SlateGuiHelper.isInside(mouseX, mouseY, resetX, btnY, btnW, 15);
            SlateGlState.drawRoundedRect(resetX, btnY, btnW, 15, 4, hoverReset ? 0xEEB91C1C : 0xCC7F1D1D);
            SlateGuiHelper.drawCenteredText(this.textRenderer, "Reset Layout", resetX + btnW * 0.5F, btnY + 3.5F, 0xFFFFFFFF, false);
            if (hoverReset && leftClicked) {
                for (int i = 0; i < huds.size(); i++) huds.get(i).resetHudLayout();
                leftClicked = false;
            }

            boolean hoverBack = SlateGuiHelper.isInside(mouseX, mouseY, backX, btnY, btnW, 15);
            SlateGlState.drawRoundedRect(backX, btnY, btnW, 15, 4, (hoverBack ? 0xEE000000 : 0xCC000000) | SlateTheme.accentRgb());
            SlateGuiHelper.drawCenteredText(this.textRenderer, "Save & Back", backX + btnW * 0.5F, btnY + 3.5F, 0xFFFFFFFF, false);
            if (hoverBack && leftClicked) {
                saveAll();
                if (mc != null) SlateGuiHelper.openScreen(mc, new SlateClickGuiScreen());
                return;
            }

            // Drag & Snap Logic
            snapXActive = false;
            snapYActive = false;
            if (draggingHud != null) {
                draggingHud.hudX = mouseX - dragOffX;
                draggingHud.hudY = mouseY - dragOffY;

                float centerX = draggingHud.hudX + draggingHud.getScaledWidth() * 0.5F;
                float centerY = draggingHud.hudY + draggingHud.getScaledHeight() * 0.5F;
                if (Math.abs(centerX - this.width * 0.5F) < 6.0F) {
                    draggingHud.hudX = this.width * 0.5F - draggingHud.getScaledWidth() * 0.5F;
                    snapXActive = true;
                }
                if (Math.abs(centerY - this.height * 0.5F) < 6.0F) {
                    draggingHud.hudY = this.height * 0.5F - draggingHud.getScaledHeight() * 0.5F;
                    snapYActive = true;
                }
                draggingHud.clampToScreen(this.width, this.height);
            }

            // Draw center snapping guide lines when snapped
            if (snapXActive) SlateGlState.drawRect(this.width * 0.5D, 0, 1, this.height, SlateTheme.accentArgb(160));
            if (snapYActive) SlateGlState.drawRect(0, this.height * 0.5D, this.width, 1, SlateTheme.accentArgb(160));

            // Render & interact with all HUD Widgets
            for (int i = 0; i < huds.size(); i++) {
                HudModule hm = huds.get(i);
                hm.clampToScreen(this.width, this.height);
                hm.renderHudAtCurrentPos(mc, this.textRenderer, true);

                float x = hm.hudX;
                float y = hm.hudY;
                float w = hm.getScaledWidth();
                float h = hm.getScaledHeight();
                boolean hovered = SlateGuiHelper.isInside(mouseX, mouseY, x - 2, y - 2, w + 4, h + 4);

                int boxCol = hm.isEnabled()
                        ? (hovered ? SlateTheme.accentArgb(240) : SlateTheme.accentArgb(145))
                        : (hovered ? 0xEEEF4444 : 0x88EF4444);
                SlateGlState.drawRoundedOutline(x - 2, y - 2, w + 4, h + 4, 4, hovered ? 1.5F : 1.0F, boxCol);

                String tag = hm.name + (hm.isEnabled() ? " [ON]" : " [OFF]");
                SlateGuiHelper.drawText(this.textRenderer, tag, x, Math.max(2.0F, y - 11.0F),
                        hm.isEnabled() ? 0xFF4ADE80 : 0xFFF87171, true);

                if (hovered) {
                    if (leftClicked && draggingHud == null) {
                        draggingHud = hm;
                        dragOffX = mouseX - hm.hudX;
                        dragOffY = mouseY - hm.hudY;
                        leftClicked = false;
                    } else if (rightClicked) {
                        hm.toggle();
                        rightClicked = false;
                    } else if (wheel != 0) {
                        float delta = (wheel > 0) ? 0.08F : -0.08F;
                        hm.hudScale = Math.max(0.5F, Math.min(2.2F, hm.hudScale + delta));
                        hm.clampToScreen(this.width, this.height);
                        wheel = 0;
                    }
                }
            }
        } finally {
            SlateGlState.pop2D();
        }
    }

    protected void keyPressed(char chr, int key) { onKey(key); }
    protected void keyTyped(char chr, int key) { onKey(key); }

    private void onKey(int key) {
        if (key == Keyboard.KEY_ESCAPE) {
            saveAll();
            Minecraft mc = SlateRenderBridge.cachedClient;
            if (mc != null) SlateGuiHelper.openScreen(mc, new SlateClickGuiScreen());
        }
    }
}
