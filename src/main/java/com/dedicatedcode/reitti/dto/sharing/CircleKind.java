package com.dedicatedcode.reitti.dto.sharing;

import java.util.Locale;

/**
 * Preset hint for a user's sharing circle. Access decisions don't switch on
 * kind — only on circle_id membership. The preset just gives the UI sensible
 * starting buckets (one family / friends / team auto-circle per user) plus
 * arbitrary "custom" circles.
 */
public enum CircleKind {
    FAMILY, FRIENDS, TEAM, CUSTOM;

    public String dbValue() { return name().toLowerCase(Locale.ROOT); }

    public static CircleKind fromDb(String v) {
        if (v == null) return CUSTOM;
        return CircleKind.valueOf(v.toUpperCase(Locale.ROOT));
    }
}
