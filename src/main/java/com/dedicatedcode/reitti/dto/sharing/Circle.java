package com.dedicatedcode.reitti.dto.sharing;

import java.time.Instant;

public record Circle(
        Long id,
        Long ownerUserId,
        CircleKind kind,
        String name,
        Instant createdAt
) {}
