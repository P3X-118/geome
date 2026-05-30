package com.dedicatedcode.reitti.dto.sharing;

import java.time.Instant;

/**
 * Projection returned by the scoped position read: one row per visible user
 * (the viewer themselves, anyone whose share reaches the viewer, anyone whose
 * minor is under viewer's guardianship, and anyone with public_pin = true).
 * `mode` is the BEST mode the viewer is permitted at (live > pin_drop), and
 * "self" when the row is the viewer's own.
 */
public record VisiblePosition(
        Long userId,
        String displayName,
        String username,
        double lat,
        double lng,
        Instant updatedAt,
        String mode  // self | live | pin_drop
) {}
