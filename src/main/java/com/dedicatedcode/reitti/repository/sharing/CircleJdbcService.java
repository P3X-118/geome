package com.dedicatedcode.reitti.repository.sharing;

import com.dedicatedcode.reitti.dto.sharing.Circle;
import com.dedicatedcode.reitti.dto.sharing.CircleKind;
import com.dedicatedcode.reitti.dto.sharing.CircleMember;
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
public class CircleJdbcService {

    private final JdbcTemplate jdbc;

    public CircleJdbcService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    private static final RowMapper<Circle> CIRCLE_ROW = (rs, n) -> new Circle(
            rs.getLong("id"),
            rs.getLong("owner_user_id"),
            CircleKind.fromDb(rs.getString("kind")),
            rs.getString("name"),
            ts(rs, "created_at")
    );

    private static final RowMapper<CircleMember> MEMBER_ROW = (rs, n) -> new CircleMember(
            rs.getLong("circle_id"),
            rs.getLong("member_user_id"),
            rs.getString("member_username"),
            rs.getString("member_display_name"),
            ts(rs, "added_at")
    );

    public Circle create(Long ownerUserId, CircleKind kind, String name) {
        Long id = jdbc.queryForObject(
                "INSERT INTO circles (owner_user_id, kind, name) VALUES (?, ?, ?) RETURNING id",
                Long.class, ownerUserId, kind.dbValue(), name);
        return findById(id).orElseThrow();
    }

    @Transactional(readOnly = true)
    public Optional<Circle> findById(Long id) {
        var rs = jdbc.query("SELECT * FROM circles WHERE id = ?", CIRCLE_ROW, id);
        return rs.stream().findFirst();
    }

    @Transactional(readOnly = true)
    public List<Circle> findOwnedBy(Long ownerUserId) {
        return jdbc.query("SELECT * FROM circles WHERE owner_user_id = ? ORDER BY created_at",
                CIRCLE_ROW, ownerUserId);
    }

    /** Circles where viewer is either the owner OR a member. */
    @Transactional(readOnly = true)
    public List<Circle> findReachableBy(Long viewerUserId) {
        return jdbc.query(
                "SELECT c.* FROM circles c " +
                "WHERE c.owner_user_id = ? " +
                "   OR c.id IN (SELECT circle_id FROM circle_members WHERE member_user_id = ?) " +
                "ORDER BY c.created_at",
                CIRCLE_ROW, viewerUserId, viewerUserId);
    }

    /** Delete a circle. Caller MUST verify ownership first. */
    public void delete(Long circleId) {
        jdbc.update("DELETE FROM circles WHERE id = ?", circleId);
    }

    public void addMember(Long circleId, Long memberUserId) {
        jdbc.update(
                "INSERT INTO circle_members (circle_id, member_user_id) VALUES (?, ?) " +
                "ON CONFLICT DO NOTHING",
                circleId, memberUserId);
    }

    public void removeMember(Long circleId, Long memberUserId) {
        jdbc.update("DELETE FROM circle_members WHERE circle_id = ? AND member_user_id = ?",
                circleId, memberUserId);
    }

    @Transactional(readOnly = true)
    public List<CircleMember> listMembers(Long circleId) {
        return jdbc.query(
                "SELECT cm.circle_id, cm.member_user_id, cm.added_at, " +
                "       u.username AS member_username, u.display_name AS member_display_name " +
                "FROM circle_members cm JOIN users u ON u.id = cm.member_user_id " +
                "WHERE cm.circle_id = ? ORDER BY cm.added_at",
                MEMBER_ROW, circleId);
    }

    @Transactional(readOnly = true)
    public boolean isMember(Long circleId, Long userId) {
        Integer n = jdbc.queryForObject(
                "SELECT count(*) FROM circle_members WHERE circle_id = ? AND member_user_id = ?",
                Integer.class, circleId, userId);
        return n != null && n > 0;
    }

    @Transactional(readOnly = true)
    public boolean isOwner(Long circleId, Long userId) {
        Integer n = jdbc.queryForObject(
                "SELECT count(*) FROM circles WHERE id = ? AND owner_user_id = ?",
                Integer.class, circleId, userId);
        return n != null && n > 0;
    }

    private static java.time.Instant ts(ResultSet rs, String col) throws SQLException {
        Timestamp t = rs.getTimestamp(col);
        return t == null ? null : t.toInstant();
    }
}
