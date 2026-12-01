package com.slate.core;

public enum Category {
    COMBAT("Combat", 0xFFEF5350),
    MOVEMENT("Movement", 0xFF42A5F5),
    VISUALS("Visuals", 0xFFAB47BC),
    HUD("HUD", 0xFF26C6DA),
    COACH("Coach", 0xFF66BB6A),
    MISC("Misc", 0xFFFFCA28);

    public final String displayName;
    public final int accentColor;

    Category(String displayName, int accentColor) {
        this.displayName = displayName;
        this.accentColor = accentColor;
    }
}
