package com.dedicatedcode.reitti.dto;

import java.time.Instant;

/**
 * A geo-located eagledrive event for the map, with its derived lifecycle
 * state. Read from the eagledrive events/venues foreign tables (postgres_fdw)
 * — see db/geome-fdw.sql and EventMapService.
 */
public record MapEvent(
        String id,
        String title,
        String description,
        String category,
        String subkind,
        Instant startsAt,
        Instant endsAt,
        String state,        // upcoming | happening_soon | live | ended
        String venueName,
        String city,
        double lat,
        double lng,
        String imageUrl,
        String sourceUrl
) {}
