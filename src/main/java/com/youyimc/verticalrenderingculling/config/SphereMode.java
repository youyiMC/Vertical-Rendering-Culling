package com.youyimc.verticalrenderingculling.config;

import java.util.Locale;

/**
 * The three states of the Sodium cycle button.
 */
public enum SphereMode {
    OFF,
    NEAREST_POINT,
    CENTER;

    public static SphereMode parse(String raw) {
        if (raw == null) {
            return NEAREST_POINT;
        }
        return switch (raw.trim().toUpperCase(Locale.ROOT)) {
            case "OFF" -> OFF;
            case "CENTER", "CENTER_POINT", "SECTION_CENTER" -> CENTER;
            case "NEAREST", "NEAREST_POINT", "SECTION_NEAREST_POINT" -> NEAREST_POINT;
            default -> NEAREST_POINT;
        };
    }

    public static boolean isValid(String raw) {
        if (raw == null) {
            return false;
        }
        return switch (raw.trim().toUpperCase(Locale.ROOT)) {
            case "OFF", "CENTER", "CENTER_POINT", "SECTION_CENTER",
                 "NEAREST", "NEAREST_POINT", "SECTION_NEAREST_POINT" -> true;
            default -> false;
        };
    }
}
