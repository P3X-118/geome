package com.dedicatedcode.reitti.repository.sharing;

import com.dedicatedcode.reitti.dto.sharing.UserPosition;
import com.dedicatedcode.reitti.dto.sharing.VisiblePosition;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.List;
import java.util.Optional;

@Service
@Transactional
public class UserPositionJdbcService {

    private final JdbcTemplate jdbc;

    public UserPositionJdbcService(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    private static final RowMapper<UserPosition> POS_ROW = (rs, n) -> new UserPosition(
            rs.getLong("user_id"),
            rs.getDouble("lat"),
            rs.getDouble("lng"),
            (Double) rs.getObject("accuracy_m"),
            ts(rs, "updated_at"),
            rs.getBoolean("public_pin")
    );

    private static final RowMapper<VisiblePosition> VIS_ROW = (rs, n) -> new VisiblePosition(
            rs.getLong("user_id"),
            rs.getString("display_name"),
            rs.getString("username"),
            rs.getDouble("lat"),
            rs.getDouble("lng"),
            ts(rs, "updated_at"),
            rs.getString("mode")
    );

    /** Upsert the user's single current position. publicPin is updated too. */
    public UserPosition upsert(Long userId, double lat, double lng, Double accuracyM, boolean publicPin) {
        jdbc.update(
                "INSERT INTO user_positions (user_id, lat, lng, accuracy_m, public_pin, updated_at) " +
                "VALUES (?, ?, ?, ?, ?, now()) " +
                "ON CONFLICT (user_id) DO UPDATE SET " +
                "  lat = EXCLUDED.lat, lng = EXCLUDED.lng, accuracy_m = EXCLUDED.accuracy_m, " +
                "  public_pin = EXCLUDED.public_pin, updated_at = now()",
                userId, lat, lng, accuracyM, publicPin);
        return findOne(userId).orElseThrow();
    }

    /** Toggle only the public_pin flag (keeps current lat/lng/updated_at). */
    public void setPublicPin(Long userId, boolean publicPin) {
        jdbc.update("UPDATE user_positions SET public_pin = ? WHERE user_id = ?", publicPin, userId);
    }

    /**
     * Public pin-drop beacons. Anyone (including anonymous viewers) sees these
     * — they're the explicit "public sharing = pin-drop beacon" tier of the
     * locked Phase 3 model. No live mode here; pin_drop is the only fidelity
     * we expose without authentication.
     */
    @Transactional(readOnly = true)
    public List<VisiblePosition> publicPins() {
        String sql =
                "SELECT up.user_id, up.lat, up.lng, up.updated_at, " +
                "       COALESCE(u.display_name, u.username) AS display_name, u.username, " +
                "       'pin_drop' AS mode " +
                "FROM user_positions up JOIN users u ON u.id = up.user_id " +
                "WHERE up.public_pin = true " +
                "ORDER BY up.user_id";
        return jdbc.query(sql, VIS_ROW);
    }

    @Transactional(readOnly = true)
    public Optional<UserPosition> findOne(Long userId) {
        return jdbc.query("SELECT * FROM user_positions WHERE user_id = ?", POS_ROW, userId)
                .stream().findFirst();
    }

    /**
     * Positions a viewer is permitted to see. Union of:
     *   - viewer's own row (mode = "self")
     *   - any user with public_pin = true (mode = "pin_drop")
     *   - any user who has an unexpired share to viewer directly OR to a
     *     circle viewer is a member of (mode = "live" if any such share is
     *     live, else "pin_drop")
     *   - any minor whose guardian is viewer (mode = "live" — auto-share)
     *
     * Most-permissive mode wins per owner: live > pin_drop. Viewer's own row
     * is always "self".
     *
     * The capability tiers (ROLE_EAGLEDRIVE_LIVE etc.) are enforced at WRITE
     * time, not here — by the time a share row exists, the writer was
     * permitted; the read trusts the DB shape.
     */
    @Transactional(readOnly = true)
    public List<VisiblePosition> visibleTo(Long viewerUserId) {
        String sql =
                "WITH viewer_circles AS (" +
                "  SELECT circle_id FROM circle_members WHERE member_user_id = ?" +
                "), visibility AS (" +
                // Self
                "  SELECT user_id, 3 AS rank FROM user_positions WHERE user_id = ?" +
                "  UNION ALL " +
                // Direct or circle shares
                "  SELECT up.user_id, CASE ls.mode WHEN 'live' THEN 2 ELSE 1 END" +
                "  FROM user_positions up " +
                "  JOIN location_shares ls ON ls.owner_user_id = up.user_id" +
                "    AND (ls.expires_at IS NULL OR ls.expires_at > now())" +
                "    AND (ls.target_user_id = ? OR ls.circle_id IN (SELECT circle_id FROM viewer_circles))" +
                "  UNION ALL " +
                // Guardianship (parent auto-sees minor — live)
                "  SELECT up.user_id, 2 FROM user_positions up" +
                "  JOIN guardianships g ON g.minor_user_id = up.user_id AND g.guardian_user_id = ?" +
                "  UNION ALL " +
                // Public pin beacon
                "  SELECT user_id, 1 FROM user_positions WHERE public_pin = true" +
                "), best AS (" +
                "  SELECT user_id, MAX(rank) AS r FROM visibility GROUP BY user_id" +
                ") " +
                "SELECT up.user_id, up.lat, up.lng, up.updated_at, " +
                "       COALESCE(u.display_name, u.username) AS display_name, u.username, " +
                "       CASE b.r WHEN 3 THEN 'self' WHEN 2 THEN 'live' ELSE 'pin_drop' END AS mode " +
                "FROM best b " +
                "JOIN user_positions up ON up.user_id = b.user_id " +
                "JOIN users u ON u.id = up.user_id " +
                "ORDER BY up.user_id";
        return jdbc.query(sql, VIS_ROW, viewerUserId, viewerUserId, viewerUserId, viewerUserId);
    }

    private static java.time.Instant ts(ResultSet rs, String col) throws SQLException {
        Timestamp t = rs.getTimestamp(col);
        return t == null ? null : t.toInstant();
    }
}
