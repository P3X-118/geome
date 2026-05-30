package com.dedicatedcode.reitti.controller.api.sharing;

import com.dedicatedcode.reitti.dto.sharing.UserPosition;
import com.dedicatedcode.reitti.dto.sharing.VisiblePosition;
import com.dedicatedcode.reitti.model.security.User;
import com.dedicatedcode.reitti.repository.sharing.UserPositionJdbcService;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

/**
 * Personal position write + the scoped visibility read.
 *   POST   /api/v1/positions/me            — upsert my position + public_pin
 *   PATCH  /api/v1/positions/me/public-pin — toggle public_pin only
 *   GET    /api/v1/positions/visible       — positions the viewer is permitted to see
 *
 * The scoped read composes (self / direct & circle shares / guardianships /
 * public_pin) with most-permissive-mode-wins — see UserPositionJdbcService.visibleTo.
 */
@RestController
@RequestMapping("/api/v1/positions")
public class PositionController {

    private final UserPositionJdbcService positions;

    public PositionController(UserPositionJdbcService positions) {
        this.positions = positions;
    }

    @PostMapping("/me")
    public UserPosition putMyPosition(@AuthenticationPrincipal User principal,
                                      @RequestBody PositionBody body) {
        if (body == null || !body.valid()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "lat (-90..90) and lng (-180..180) are required");
        }
        boolean publicPin = Boolean.TRUE.equals(body.publicPin);
        return positions.upsert(principal.getId(), body.lat, body.lng, body.accuracyM, publicPin);
    }

    @PatchMapping("/me/public-pin")
    public UserPosition togglePublicPin(@AuthenticationPrincipal User principal,
                                        @RequestBody PinBody body) {
        if (body == null || body.publicPin == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "publicPin required");
        }
        positions.findOne(principal.getId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "no position to flag; POST /api/v1/positions/me first"));
        positions.setPublicPin(principal.getId(), body.publicPin);
        return positions.findOne(principal.getId()).orElseThrow();
    }

    @GetMapping("/visible")
    public List<VisiblePosition> visible(@AuthenticationPrincipal User principal) {
        return positions.visibleTo(principal.getId());
    }

    /**
     * Public pin-drop beacons — opt-in, anonymous-readable. The locked Phase 3
     * model: "public sharing = pin-drop beacon (static, NOT live following)".
     * Permit-all (declared in SecurityConfig); returns only rows where the
     * user has set publicPin = true.
     */
    @GetMapping("/public")
    public List<VisiblePosition> publicBeacons() {
        return positions.publicPins();
    }

    public record PositionBody(double lat, double lng, Double accuracyM, Boolean publicPin) {
        boolean valid() {
            return lat >= -90 && lat <= 90 && lng >= -180 && lng <= 180;
        }
    }
    public record PinBody(Boolean publicPin) {}
}
