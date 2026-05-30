package com.dedicatedcode.reitti.model.security;

import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.core.oidc.OidcIdToken;
import org.springframework.security.oauth2.core.oidc.OidcUserInfo;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;

public class ExternalUser extends User implements OidcUser {

    private final OidcIdToken token;
    private final OidcUserInfo userInfo;
    private final Map<String, Object> attributes;
    private final Map<String, Object> claims;
    // eagledrive capability authorities derived from the OIDC `groups` claim
    // (ROLE_EAGLEDRIVE_MEMBER/-MINOR/-MODERATOR/-LIVE/-OWNER/-FAMILY/-FRIENDS/-TEAM,
    // etc.). Merged with the base ROLE_USER/ROLE_ADMIN at getAuthorities().
    private final List<GrantedAuthority> extraAuthorities;

    public ExternalUser(User user, OidcUser oidcUser) {
        this(user, oidcUser, List.of());
    }

    public ExternalUser(User user, OidcUser oidcUser, Collection<? extends GrantedAuthority> extraAuthorities) {
        super(user.getId(), user.getUsername(), user.getPassword(), user.getDisplayName(), user.getProfileUrl(), user.getExternalId(), user.getRole(), user.getVersion());
        this.token = oidcUser.getIdToken();
        this.userInfo = oidcUser.getUserInfo();
        this.attributes = oidcUser.getAttributes();
        this.claims = oidcUser.getClaims();
        this.extraAuthorities = extraAuthorities == null ? List.of() : List.copyOf(extraAuthorities);
    }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        List<GrantedAuthority> all = new ArrayList<>(super.getAuthorities());
        all.addAll(this.extraAuthorities);
        return List.copyOf(all);
    }

    @Override
    public Map<String, Object> getClaims() {
        return this.claims;
    }

    @Override
    public OidcUserInfo getUserInfo() {
        return this.userInfo;
    }

    @Override
    public OidcIdToken getIdToken() {
        return this.token;
    }

    @Override
    public Map<String, Object> getAttributes() {
        return this.attributes;
    }

    @Override
    public String getName() {
        return super.getUsername();
    }
}
