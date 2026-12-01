package com.slate.ui;

import com.slate.core.Category;
import com.slate.core.SlateClient;
import com.slate.manager.ProfileManager;

public class SlateWindow {
    public static final int HEADER_HEIGHT = 24;

    public final String id;
    public final String title;
    public final Category category; // null for Hub / Profiles / Macros / Settings / Credits
    public final int accentRgb;

    public float x;
    public float y;
    public int width;
    public int maxBodyHeight;

    public boolean open;
    public boolean collapsed;
    public float openAnim;
    public float scrollOffset;
    public float targetScroll;
    public int lastContentHeight;

    public boolean dragging;
    public float dragOffsetX;
    public float dragOffsetY;

    public SlateWindow(String id, String title, Category category, int accentRgb,
                       float defaultX, float defaultY, int width, int maxBodyHeight, boolean defaultOpen) {
        this.id = id;
        this.title = title;
        this.category = category;
        this.accentRgb = accentRgb & 0xFFFFFF;
        this.x = defaultX;
        this.y = defaultY;
        this.width = width;
        this.maxBodyHeight = maxBodyHeight;
        this.open = defaultOpen;
        this.openAnim = defaultOpen ? 1.0F : 0.0F;
        loadLayoutIfSaved();
    }

    public void loadLayoutIfSaved() {
        if (!SlateClient.get().rememberMenuPos) return;
        int[] saved = ProfileManager.get().windowLayouts.get(id);
        if (saved != null && saved.length >= 3) {
            this.x = saved[0];
            this.y = saved[1];
            this.open = (saved[2] != 0);
            if (saved.length >= 4) {
                this.collapsed = (saved[3] != 0);
            }
        }
    }

    public void saveLayout() {
        ProfileManager.get().windowLayouts.put(id, new int[]{
                Math.round(x), Math.round(y), open ? 1 : 0, collapsed ? 1 : 0
        });
    }

    public void updateAnimation(int screenW, int screenH) {
        openAnim = SlateTheme.approach(openAnim, open ? 1.0F : 0.0F, 14.0F);
        scrollOffset = SlateTheme.approach(scrollOffset, targetScroll, 16.0F);
        clampToScreen(screenW, screenH);
    }

    public void clampToScreen(int screenW, int screenH) {
        float minX = 6.0F;
        float maxX = Math.max(minX, screenW - width - 6.0F);
        float minY = 6.0F;
        float maxY = Math.max(minY, screenH - HEADER_HEIGHT - 6.0F);
        if (x < minX) x = minX;
        if (x > maxX) x = maxX;
        if (y < minY) y = minY;
        if (y > maxY) y = maxY;
    }

    public void scrollBy(int wheelDelta) {
        int maxScroll = Math.max(0, lastContentHeight - getVisibleBodyHeight());
        targetScroll -= wheelDelta * 0.22F;
        if (targetScroll < 0.0F) targetScroll = 0.0F;
        if (targetScroll > maxScroll) targetScroll = maxScroll;
    }

    public int getVisibleBodyHeight() {
        if (collapsed) return 0;
        return Math.min(maxBodyHeight, Math.max(24, lastContentHeight));
    }

    public boolean isHeaderHovered(int mx, int my) {
        return mx >= x && mx <= x + width && my >= y && my <= y + HEADER_HEIGHT;
    }

    public boolean isBodyHovered(int mx, int my) {
        if (collapsed) return false;
        int bh = getVisibleBodyHeight();
        return mx >= x && mx <= x + width && my > y + HEADER_HEIGHT && my <= y + HEADER_HEIGHT + bh;
    }

    public boolean isAnywhereHovered(int mx, int my) {
        return isHeaderHovered(mx, my) || isBodyHovered(mx, my);
    }
}
