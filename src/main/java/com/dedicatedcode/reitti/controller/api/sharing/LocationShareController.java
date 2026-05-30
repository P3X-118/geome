package com.dedicatedcode.reitti.controller.api.sharing;

import com.dedicatedcode.reitti.dto.sharing.LocationShare;
import com.dedicatedcode.reitti.dto.sharing.ShareMode;
import com.dedicatedcode.reitti.model.security.User;
import com.dedicatedcode.reitti.repository.sharing.CircleJdbcService;
import com.dedicatedcode.reitti.repository.sharing.LocationShareJdbcService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;

/**
 * Location-share CRUD. A share grants a circle (or a specific user) the right
 * to see the owner's user_positions row. Live mode requires the ROLE_EAGLEDRIVE_LIVE
 * capability tier (Authentik group `eagledrive-live`); pin_drop is open to any
 * authenticated user.
 */
@RestController
@RequestMapping("/api/v1/location-shares")
public class LocationShareController {

    private final LocationShareJdbcService shares;
    private final CircleJdbcService circles;

    public LocationShareController(LocationShareJdbcService shares, CircleJdbcService circles) {
        this.shares = shares;
        this.circles = circles;
    }

    @GetMapping
    public List<LocationShare> outgoing(@AuthenticationPrincipal User principal) {
        return shares.findOutgoing(principal.getId());
    }

    @PostMapping
    public LocationShare create(@AuthenticationPrincipal User principal,
                                Authentication auth,
                                @RequestBody CreateShareBody body) {
        if (body == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "body required");
        }
        boolean hasCircle = body.circleId != null;
        boolean hasUser = body.targetUserId != null;
        if (hasCircle == hasUser) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "exactly one of circleId or targetUserId must be set");
        }
        ShareMode mode;
        try {
            mode = body.mode == null ? ShareMode.PIN_DROP : ShareMode.valueOf(body.mode.toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "invalid mode");
        }
        if (mode == ShareMode.LIVE && !hasAuthority(auth, "ROLE_EAGLEDRIVE_LIVE")) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "live mode requires the eagledrive-live capability tier");
        }
        if (hasCircle && !circles.isOwner(body.circleId, principal.getId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "can only share via circles you own");
        }
        Instant expiresAt = null;
        if (body.expiresAtEpochSec != null) {
            expiresAt = Instant.ofEpochSecond(body.expiresAtEpochSec);
        }
        return shares.create(principal.getId(), body.circleId, body.targetUserId, mode, expiresAt);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> revoke(@AuthenticationPrincipal User principal, @PathVariable Long id) {
        LocationShare s = shares.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        if (!s.ownerUserId().equals(principal.getId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "not the share owner");
        }
        shares.delete(id);
        return ResponseEntity.noContent().build();
    }

    private static boolean hasAuthority(Authentication auth, String authority) {
        if (auth == null) return false;
        for (GrantedAuthority ga : auth.getAuthorities()) {
            if (authority.equals(ga.getAuthority())) return true;
        }
        return false;
    }

    public record CreateShareBody(
            Long circleId,
            Long targetUserId,
            String mode,            // pin_drop | live
            Long expiresAtEpochSec  // optional
    ) {}
}
