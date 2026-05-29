package com.dedicatedcode.reitti.repository;

import com.dedicatedcode.reitti.dto.SharedLocation;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * Reads the Phase-3 sharing graph (V900 schema): circles, circle_members,
 * location_shares, user_positions. WRITE paths come once login is verified
 * end-to-end; this service is read-only for now.
 */
@Service
public class SharingGraphJdbcService {

    private final JdbcTemplate jdbc;

    public SharingGraphJdbcService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * The visibility query — given a viewer, return every owner whose location
     * the viewer is permitted to see. A share is visible when it either names
     * the viewer directly (target_user_id) OR names a circle the viewer is a
     * member of. Expired shares (expires_at &lt;= now) are excluded.
     *
     * DISTINCT ON collapses multiple shares from the same owner (e.g. via a
     * family circle AND a friends circle) to the most recent one, so the
     * caller sees one row per owner with the latest share's mode.
     *
     * Capability tiers (eagledrive-live etc.) are NOT enforced here — they
     * gate WRITES (whether you may create a live share). At read time the
     * graph alone determines visibility.
     */
    public List<SharedLocation> visibleSharedLocations(long viewerUserId) {
        String sql = """
                SELECT DISTINCT ON (ls.owner_user_id)
                       ls.owner_user_id,
                       u.display_name,
                       ls.mode,
                       up.lat,
                       up.lng,
                       up.accuracy_m,
                       up.updated_at
                FROM location_shares ls
                JOIN user_positions up ON up.user_id = ls.owner_user_id
                JOIN users u           ON u.id      = ls.owner_user_id
                WHERE (ls.expires_at IS NULL OR ls.expires_at > now())
                  AND ( ls.target_user_id = ?
                     OR ls.circle_id IN (
                            SELECT circle_id FROM circle_members WHERE member_user_id = ?
                        ) )
                ORDER BY ls.owner_user_id, ls.created_at DESC
                """;
        return jdbc.query(
                sql,
                (rs, n) -> new SharedLocation(
                        rs.getLong("owner_user_id"),
                        rs.getString("display_name"),
                        rs.getString("mode"),
                        rs.getDouble("lat"),
                        rs.getDouble("lng"),
                        (Double) rs.getObject("accuracy_m"),
                        rs.getTimestamp("updated_at").toInstant()),
                viewerUserId, viewerUserId);
    }
}
