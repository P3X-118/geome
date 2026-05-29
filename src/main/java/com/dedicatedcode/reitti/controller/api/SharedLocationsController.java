package com.dedicatedcode.reitti.controller.api;

import com.dedicatedcode.reitti.dto.SharedLocation;
import com.dedicatedcode.reitti.model.security.User;
import com.dedicatedcode.reitti.repository.UserJdbcService;
import com.dedicatedcode.reitti.service.LocationScopeService;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Optional;

/**
 * Phase-3 read endpoint: the shared-location pins the current viewer is
 * permitted to see (their family/friends/team circles + direct user shares).
 *
 * Anonymous viewers receive an empty array — the public event feed at
 * /api/v1/events is the only thing they see; personal layers are additive
 * for authenticated viewers and never gate the default.
 *
 * The endpoint is permitted at the security layer (see SecurityConfig) so the
 * frontend can call it unconditionally without an auth pre-check; anonymous
 * gating happens here in the controller.
 */
@RestController
public class SharedLocationsController {

    private final LocationScopeService scope;
    private final UserJdbcService users;

    public SharedLocationsController(LocationScopeService scope, UserJdbcService users) {
        this.scope = scope;
        this.users = users;
    }

    @GetMapping("/api/v1/shared-locations")
    public List<SharedLocation> sharedLocations() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || auth instanceof AnonymousAuthenticationToken) {
            return List.of();
        }
        Optional<User> viewer = users.findByUsername(auth.getName());
        return viewer.map(u -> scope.visibleSharedLocations(u.getId())).orElseGet(List::of);
    }
}
