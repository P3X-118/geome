package com.dedicatedcode.reitti.controller.api;

import com.dedicatedcode.reitti.dto.MapEvent;
import com.dedicatedcode.reitti.service.EventMapService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Live + upcoming eagledrive events for the map. Optional bounding-box and
 * category filters. Each event carries its derived state (happening_soon /
 * live / upcoming). Backed by EventMapService over the eagledrive foreign
 * tables (db/geome-fdw.sql).
 */
@RestController
@RequestMapping("/api/v1/events")
public class EventApiController {

    private final EventMapService eventMapService;

    public EventApiController(EventMapService eventMapService) {
        this.eventMapService = eventMapService;
    }

    @GetMapping
    public List<MapEvent> events(@RequestParam(required = false) Double minLat,
                                 @RequestParam(required = false) Double maxLat,
                                 @RequestParam(required = false) Double minLng,
                                 @RequestParam(required = false) Double maxLng,
                                 @RequestParam(required = false) String category) {
        return eventMapService.liveAndUpcoming(minLat, maxLat, minLng, maxLng, category);
    }
}
