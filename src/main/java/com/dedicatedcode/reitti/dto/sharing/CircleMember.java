package com.dedicatedcode.reitti.dto.sharing;

import java.time.Instant;

public record CircleMember(
        Long circleId,
        Long memberUserId,
        String memberUsername,
        String memberDisplayName,
        Instant addedAt
) {}
