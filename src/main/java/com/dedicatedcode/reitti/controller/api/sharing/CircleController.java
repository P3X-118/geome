package com.dedicatedcode.reitti.controller.api.sharing;

import com.dedicatedcode.reitti.dto.sharing.Circle;
import com.dedicatedcode.reitti.dto.sharing.CircleKind;
import com.dedicatedcode.reitti.dto.sharing.CircleMember;
import com.dedicatedcode.reitti.model.security.User;
import com.dedicatedcode.reitti.repository.UserJdbcService;
import com.dedicatedcode.reitti.repository.sharing.CircleJdbcService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Map;

/**
 * CRUD for a user's sharing circles + memberships. Circle ownership is
 * single-user (owner_user_id); only the owner may mutate the circle or its
 * membership. Members can list the circles they're in but not mutate them.
 */
@RestController
@RequestMapping("/api/v1/circles")
public class CircleController {

    private final CircleJdbcService circles;
    private final UserJdbcService users;

    public CircleController(CircleJdbcService circles, UserJdbcService users) {
        this.circles = circles;
        this.users = users;
    }

    @GetMapping
    public List<Circle> list(@AuthenticationPrincipal User principal) {
        return circles.findReachableBy(principal.getId());
    }

    @PostMapping
    public Circle create(@AuthenticationPrincipal User principal,
                         @RequestBody CreateCircleBody body) {
        if (body == null || body.name == null || body.name.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "name required");
        }
        CircleKind kind;
        try {
            kind = body.kind == null ? CircleKind.CUSTOM : CircleKind.valueOf(body.kind.toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "invalid kind");
        }
        return circles.create(principal.getId(), kind, body.name.trim());
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@AuthenticationPrincipal User principal, @PathVariable Long id) {
        requireOwner(principal, id);
        circles.delete(id);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/{id}/members")
    public List<CircleMember> listMembers(@AuthenticationPrincipal User principal, @PathVariable Long id) {
        requireOwnerOrMember(principal, id);
        return circles.listMembers(id);
    }

    @PostMapping("/{id}/members")
    public ResponseEntity<Map<String, Object>> addMember(@AuthenticationPrincipal User principal,
                                                        @PathVariable Long id,
                                                        @RequestBody AddMemberBody body) {
        requireOwner(principal, id);
        if (body == null || body.username == null || body.username.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "username required");
        }
        User target = users.findByUsername(body.username.trim())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "user not found"));
        if (target.getId().equals(principal.getId())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "owner is not a member");
        }
        circles.addMember(id, target.getId());
        return ResponseEntity.ok(Map.of("circleId", id, "memberUserId", target.getId()));
    }

    @DeleteMapping("/{id}/members/{userId}")
    public ResponseEntity<Void> removeMember(@AuthenticationPrincipal User principal,
                                             @PathVariable Long id,
                                             @PathVariable Long userId) {
        requireOwner(principal, id);
        circles.removeMember(id, userId);
        return ResponseEntity.noContent().build();
    }

    private void requireOwner(User principal, Long circleId) {
        if (!circles.isOwner(circleId, principal.getId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "not the circle owner");
        }
    }

    private void requireOwnerOrMember(User principal, Long circleId) {
        if (!circles.isOwner(circleId, principal.getId()) && !circles.isMember(circleId, principal.getId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "not a member");
        }
    }

    public record CreateCircleBody(String kind, String name) {}
    public record AddMemberBody(String username) {}
}
