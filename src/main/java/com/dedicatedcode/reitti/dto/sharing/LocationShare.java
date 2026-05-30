package com.dedicatedcode.reitti.dto.sharing;

import java.time.Instant;

/**
 * Exactly one of circleId / targetUserId is set (DB CHECK enforces).
 * expiresAt = null means no expiry.
 */
public record LocationShare(
        Long id,
        Long ownerUserId,
        Long circleId,
        Long targetUserId,
        ShareMode mode,
        Instant expiresAt,
        Instant createdAt
) {}
