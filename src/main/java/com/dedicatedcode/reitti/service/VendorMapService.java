package com.dedicatedcode.reitti.service;

import com.dedicatedcode.reitti.dto.MapVendor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads geo-located eagledrive pet-care providers (kind = 'pet_services') from
 * the postgres_fdw foreign tables (db/geome-fdw.sql) for the pet map layer.
 * Geo is the home-based provider's approximate point, falling back to a venue.
 * Mirrors EventMapService.
 */
@Service
public class VendorMapService {

    // pet.rate_<unit> values live in the attributes jsonb as strings, e.g.
    // {"pet.rate_walk":"20","pet.services":"dog_walking"}. We surface the
    // cheapest as a hint for the popup; missing → null.
    private static final Pattern RATE = Pattern.compile("\"pet\\.rate_[^\"]+\"\\s*:\\s*\"?([0-9]+(?:\\.[0-9]+)?)\"?");

    private final JdbcTemplate jdbc;

    public VendorMapService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * Live pet-care providers (not closed/discarded) that have a plottable
     * point, optionally filtered to a bounding box.
     */
    public List<MapVendor> petProviders(Double minLat, Double maxLat, Double minLng, Double maxLng) {
        StringBuilder sql = new StringBuilder(
                "SELECT v.id, v.slug, v.name, v.subkind, v.image_url, v.attributes::text AS attrs, " +
                "       COALESCE(ven.lat, v.approx_lat) AS lat, " +
                "       COALESCE(ven.lng, v.approx_lng) AS lng, " +
                "       COALESCE(ven.city, v.town) AS city " +
                "FROM eagledrive.vendors v " +
                "LEFT JOIN eagledrive.venues ven ON ven.id = v.venue_id " +
                "WHERE v.kind = 'pet_services' " +
                "  AND v.closed_at IS NULL " +
                "  AND v.discarded_at IS NULL " +
                "  AND COALESCE(ven.lat, v.approx_lat) IS NOT NULL " +
                "  AND COALESCE(ven.lng, v.approx_lng) IS NOT NULL ");
        List<Object> args = new ArrayList<>();
        if (minLat != null && maxLat != null && minLng != null && maxLng != null) {
            sql.append(" AND COALESCE(ven.lat, v.approx_lat) BETWEEN ? AND ? ")
               .append(" AND COALESCE(ven.lng, v.approx_lng) BETWEEN ? AND ? ");
            args.add(minLat);
            args.add(maxLat);
            args.add(minLng);
            args.add(maxLng);
        }
        sql.append(" ORDER BY v.name ASC LIMIT 1000");

        return jdbc.query(sql.toString(), (rs, n) -> new MapVendor(
                rs.getString("id"),
                rs.getString("slug"),
                rs.getString("name"),
                rs.getString("subkind"),
                rs.getDouble("lat"),
                rs.getDouble("lng"),
                rs.getString("city"),
                rs.getString("image_url"),
                cheapestRate(rs.getString("attrs"))), args.toArray());
    }

    private Double cheapestRate(String attrsJson) {
        if (attrsJson == null || attrsJson.isBlank()) {
            return null;
        }
        Double min = null;
        Matcher m = RATE.matcher(attrsJson);
        while (m.find()) {
            try {
                double v = Double.parseDouble(m.group(1));
                if (min == null || v < min) {
                    min = v;
                }
            } catch (NumberFormatException ignored) {
                // skip malformed rate
            }
        }
        return min;
    }
}
