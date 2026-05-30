package com.dedicatedcode.reitti.repository.sharing;

import com.dedicatedcode.reitti.dto.sharing.LocationShare;
import com.dedicatedcode.reitti.dto.sharing.ShareMode;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

@Service
@Transactional
public class LocationShareJdbcService {

    private final JdbcTemplate jdbc;

    public LocationShareJdbcService(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    private static final RowMapper<LocationShare> ROW = (rs, n) -> new LocationShare(
            rs.getLong("id"),
            rs.getLong("owner_user_id"),
            (Long) rs.getObject("circle_id"),
            (Long) rs.getObject("target_user_id"),
            ShareMode.fromDb(rs.getString("mode")),
            ts(rs, "expires_at"),
            ts(rs, "created_at")
    );

    /**
     * Exactly one of circleId / targetUserId must be non-null (DB CHECK
     * enforces). Returns the inserted row. Caller must verify capability
     * (e.g., live mode requires ROLE_EAGLEDRIVE_LIVE).
     */
    public LocationShare create(Long ownerUserId, Long circleId, Long targetUserId,
                                ShareMode mode, Instant expiresAt) {
        Long id = jdbc.queryForObject(
                "INSERT INTO location_shares (owner_user_id, circle_id, target_user_id, mode, expires_at) " +
                "VALUES (?, ?, ?, ?, ?) RETURNING id",
                Long.class,
                ownerUserId, circleId, targetUserId, mode.dbValue(),
                expiresAt == null ? null : Timestamp.from(expiresAt));
        return findById(id).orElseThrow();
    }

    @Transactional(readOnly = true)
    public Optional<LocationShare> findById(Long id) {
        var rs = jdbc.query("SELECT * FROM location_shares WHERE id = ?", ROW, id);
        return rs.stream().findFirst();
    }

    @Transactional(readOnly = true)
    public List<LocationShare> findOutgoing(Long ownerUserId) {
        return jdbc.query(
                "SELECT * FROM location_shares WHERE owner_user_id = ? ORDER BY created_at",
                ROW, ownerUserId);
    }

    /** Revoke a share. Caller MUST verify ownership first. */
    public void delete(Long shareId) {
        jdbc.update("DELETE FROM location_shares WHERE id = ?", shareId);
    }

    private static Instant ts(ResultSet rs, String col) throws SQLException {
        Timestamp t = rs.getTimestamp(col);
        return t == null ? null : t.toInstant();
    }
}
