package com.dedicatedcode.reitti.controller.api;

import com.dedicatedcode.reitti.model.security.User;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * "Who am I?" for the client. Public (permit-all) — anonymous viewers get
 * { authenticated: false } so the JS can decide to render share controls only
 * when a logged-in user is on the page. Authenticated viewers get their id +
 * username + display name + Spring authorities (used to gate UI like the
 * live-share option, which needs ROLE_EAGLEDRIVE_LIVE).
 */
@RestController
@RequestMapping("/api/v1/me")
public class MeController {

    @GetMapping
    public MeResponse me(Authentication auth) {
        if (auth == null || !auth.isAuthenticated() || !(auth.getPrincipal() instanceof User u)) {
            return new MeResponse(false, null, null, null, List.of());
        }
        List<String> authorities = auth.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .toList();
        return new MeResponse(true, u.getId(), u.getUsername(), u.getDisplayName(), authorities);
    }

    public record MeResponse(
            boolean authenticated,
            Long id,
            String username,
            String displayName,
            List<String> authorities
    ) {}
}
