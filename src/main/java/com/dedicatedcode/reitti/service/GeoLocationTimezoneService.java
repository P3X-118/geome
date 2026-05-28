package com.dedicatedcode.reitti.service;

import net.iakovlev.timeshape.TimeZoneEngine;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.ZoneId;
import java.util.Optional;

/**
 * Phase 1: the SignificantPlace timezone-backfill (@PostConstruct + bulk
 * update) was removed with the place-detection layer. The generic
 * lat/lng → ZoneId lookup remains (used by the raw-location stream).
 */
@Service
public class GeoLocationTimezoneService {
    private static final Logger log = LoggerFactory.getLogger(GeoLocationTimezoneService.class);
    private final TimeZoneEngine engine;

    public GeoLocationTimezoneService() {
        this.engine = TimeZoneEngine.initialize();
    }

    public Optional<ZoneId> getTimezone(Double latitude, Double longitude) {
        Optional<ZoneId> zoneId = this.engine.query(latitude, longitude);
        if (zoneId.isEmpty()) {
            log.warn("Unable to find timezone for [{},{}]", latitude, longitude);
        }
        return zoneId;
    }
}
