package com.dedicatedcode.reitti.controller;

import com.dedicatedcode.reitti.dto.MapEvent;
import com.dedicatedcode.reitti.service.EventMapService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

/**
 * The left-hand timeline panel on the geome event map. Reitti's personal-GPS
 * visit/trip timeline was stripped; this now renders the selected day's
 * eagledrive events as an agenda (each row clickable to fly to its map pin).
 * Public — no auth required, events are public content.
 */
@Controller
@RequestMapping("/timeline")
public class TimelineController {

    private final EventMapService eventMapService;

    @Autowired
    public TimelineController(EventMapService eventMapService) {
        this.eventMapService = eventMapService;
    }

    @GetMapping("/content/range")
    public String getTimelineContentRange(@RequestParam LocalDate startDate,
                                          @RequestParam LocalDate endDate,
                                          @RequestParam(required = false, defaultValue = "UTC") String timezone,
                                          @RequestParam(required = false) String category,
                                          Model model) {
        ZoneId zone = ZoneId.of(timezone);
        Instant from = startDate.atStartOfDay(zone).toInstant();
        Instant to = endDate.plusDays(1).atStartOfDay(zone).toInstant();

        List<MapEvent> events = eventMapService.eventsForRange(from, to, category);

        model.addAttribute("events", events);
        model.addAttribute("zone", zone);
        return "fragments/event-timeline :: timeline-content";
    }
}
