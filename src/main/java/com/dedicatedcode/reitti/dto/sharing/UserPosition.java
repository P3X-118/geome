package com.dedicatedcode.reitti.dto.sharing;

import java.time.Instant;

public record UserPosition(
        Long userId,
        double lat,
        double lng,
        Double accuracyM,
        Instant updatedAt,
        boolean publicPin
) {}
