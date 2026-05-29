package com.dedicatedcode.reitti.dto;

import java.time.Instant;

/**
 * A location share resolved for a specific viewer: the owner's current
 * position plus the share mode that authorized the visibility.
 *
 * Built by {@link com.dedicatedcode.reitti.repository.SharingGraphJdbcService}
 * by joining location_shares (the ACL) with user_positions (the data) and
 * users (display name for the UI). One row per owner — if multiple shares
 * to the same viewer exist (e.g. via family AND friends circle), the most
 * recent share wins via DISTINCT ON in the query.
 */
public record SharedLocation(
        long ownerUserId,
        String ownerDisplayName,
        String mode,           // "pin_drop" | "live"
        double lat,
        double lng,
        Double accuracyM,
        Instant updatedAt
) {}
