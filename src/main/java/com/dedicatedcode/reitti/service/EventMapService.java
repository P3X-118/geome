package com.dedicatedcode.reitti.service;

import com.dedicatedcode.reitti.dto.MapEvent;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * Reads geo-located eagledrive events from the postgres_fdw foreign tables
 * (db/geome-fdw.sql) and derives each event's lifecycle state. This is the
 * core of the geome event map — events surface as the map's pins, colored by
 * state ("happening soon" → "live").
 */
@Service
public class EventMapService {

    // An event flips to "happening_soon" this long before it starts. Tunable.
    private static final Duration SOON_WINDOW = Duration.ofHours(3);
    // Assumed duration when an event has no ends_at, for the live→ended cutover.
    private static final Duration DEFAULT_DURATION = Duration.ofHours(3);

    private final JdbcTemplate jdbc;

    public EventMapService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * Events that are live now or still upcoming (haven't ended), optionally
     * filtered to a bounding box and/or category. Ended events are excluded —
     * the map shows what's happening soon and what's live.
     */
    public List<MapEvent> liveAndUpcoming(Double minLat, Double maxLat, Double minLng, Double maxLng, String category) {
        StringBuilder sql = new StringBuilder(
                "SELECT e.id, e.title, e.description, e.category, e.event_subkind, " +
                "       e.starts_at, e.ends_at, e.image_url, e.source_url, " +
                "       v.name AS venue_name, v.city, v.lat, v.lng " +
                "FROM eagledrive.events e " +
                "JOIN eagledrive.venues v ON v.id = e.venue_id " +
                "WHERE e.discarded_at IS NULL " +
                "  AND v.discarded_at IS NULL " +
                "  AND v.lat IS NOT NULL AND v.lng IS NOT NULL " +
                "  AND COALESCE(e.ends_at, e.starts_at + interval '3 hours') >= now() ");
        List<Object> args = new ArrayList<>();
        if (minLat != null && maxLat != null && minLng != null && maxLng != null) {
            sql.append(" AND v.lat BETWEEN ? AND ? AND v.lng BETWEEN ? AND ? ");
            args.add(minLat);
            args.add(maxLat);
            args.add(minLng);
            args.add(maxLng);
        }
        if (category != null && !category.isBlank()) {
            sql.append(" AND e.category = ? ");
            args.add(category);
        }
        sql.append(" ORDER BY e.starts_at ASC LIMIT 1000");

        Instant now = Instant.now();
        return jdbc.query(sql.toString(), (rs, n) -> mapRow(rs, now), args.toArray());
    }

    /**
     * The day's agenda: events whose start falls within [from, to), ordered by
     * start time. Backs the left-hand timeline panel on the event map (each row
     * is one event, clickable to fly to its pin). Ended events are kept here —
     * the timeline is a full-day view, not the "what's still on" map filter.
     */
    public List<MapEvent> eventsForRange(Instant from, Instant to, String category) {
        StringBuilder sql = new StringBuilder(
                "SELECT e.id, e.title, e.description, e.category, e.event_subkind, " +
                "       e.starts_at, e.ends_at, e.image_url, e.source_url, " +
                "       v.name AS venue_name, v.city, v.lat, v.lng " +
                "FROM eagledrive.events e " +
                "JOIN eagledrive.venues v ON v.id = e.venue_id " +
                "WHERE e.discarded_at IS NULL " +
                "  AND v.discarded_at IS NULL " +
                "  AND v.lat IS NOT NULL AND v.lng IS NOT NULL " +
                "  AND e.starts_at >= ? AND e.starts_at < ? ");
        List<Object> args = new ArrayList<>();
        args.add(Timestamp.from(from));
        args.add(Timestamp.from(to));
        if (category != null && !category.isBlank()) {
            sql.append(" AND e.category = ? ");
            args.add(category);
        }
        sql.append(" ORDER BY e.starts_at ASC LIMIT 1000");

        Instant now = Instant.now();
        return jdbc.query(sql.toString(), (rs, n) -> mapRow(rs, now), args.toArray());
    }

    private MapEvent mapRow(java.sql.ResultSet rs, Instant now) throws java.sql.SQLException {
        Instant startsAt = rs.getTimestamp("starts_at").toInstant();
        Timestamp endTs = rs.getTimestamp("ends_at");
        Instant endsAt = endTs != null ? endTs.toInstant() : null;
        return new MapEvent(
                rs.getString("id"),
                rs.getString("title"),
                rs.getString("description"),
                rs.getString("category"),
                rs.getString("event_subkind"),
                startsAt,
                endsAt,
                computeState(startsAt, endsAt, now),
                rs.getString("venue_name"),
                rs.getString("city"),
                rs.getDouble("lat"),
                rs.getDouble("lng"),
                rs.getString("image_url"),
                rs.getString("source_url"));
    }

    private String computeState(Instant startsAt, Instant endsAt, Instant now) {
        Instant effectiveEnd = endsAt != null ? endsAt : startsAt.plus(DEFAULT_DURATION);
        if (now.isAfter(effectiveEnd)) {
            return "ended";
        }
        if (!now.isBefore(startsAt)) {
            return "live";
        }
        if (!startsAt.isAfter(now.plus(SOON_WINDOW))) {
            return "happening_soon";
        }
        return "upcoming";
    }
}
