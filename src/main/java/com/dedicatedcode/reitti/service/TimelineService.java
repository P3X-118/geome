package com.dedicatedcode.reitti.service;

import com.dedicatedcode.reitti.dto.TimelineEntry;
import com.dedicatedcode.reitti.model.security.User;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Collections;
import java.util.List;

/**
 * Phase 1 stub. The upstream Reitti TimelineService stitched together
 * processed visits + trips + place data. All of those entities have been
 * deleted as part of the eagledrive event-map repurpose. Phase 2 will
 * rewire this around eagledrive events fed from the api service.
 */
@Service
public class TimelineService {

    public List<TimelineEntry> buildTimelineEntries(User user, String previewId, ZoneId userTimeZone, LocalDate selectedDate, Instant startOfDay, Instant endOfDay) {
        return Collections.emptyList();
    }

    public List<TimelineEntry> buildTimelineEntries(User user, ZoneId userTimeZone, LocalDate selectedDate, Instant startOfDay, Instant endOfDay) {
        return Collections.emptyList();
    }
}
