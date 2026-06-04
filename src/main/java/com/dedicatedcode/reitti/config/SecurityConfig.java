package com.dedicatedcode.reitti.config;

import com.dedicatedcode.reitti.model.Role;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.intercept.AuthorizationFilter;
import org.springframework.security.web.authentication.logout.LogoutSuccessHandler;

@Configuration
@EnableWebSecurity
public class SecurityConfig {

    @Autowired
    private CustomAuthenticationSuccessHandler customAuthenticationSuccessHandler;

    @Autowired
    private SetupFilter setupFilter;

    @Autowired
    private HtmxAuthenticationEntryPoint authenticationEntryPoint;

    // Present only when OIDC is enabled (Authentik). eagledrive runs OIDC-only;
    // form login is the local-dev fallback.
    @Autowired(required = false)
    private LogoutSuccessHandler oidcLogoutSuccessHandler;

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
                .authorizeHttpRequests(authorize -> authorize
                        // Public event-map content (north-star public board) — anonymous-viewable + embeddable.
                        // Personal layers (positions, timeline, check-in identities, sharing) stay gated below.
                        .requestMatchers("/", "/login", "/access", "/error", "/manifest.json").permitAll()
                        .requestMatchers("/css/**", "/js/**", "/images/**", "/img/**", "/fonts/**", "/setup/**").permitAll()
                        .requestMatchers("/map/**").permitAll()
                        .requestMatchers("/api/v1/events", "/api/v1/events/**").permitAll()
                        // Public pet-care provider layer — anonymous-viewable, like events.
                        .requestMatchers("/api/v1/pet-providers", "/api/v1/pet-providers/**").permitAll()
                        // /api/v1/me is permit-all: returns { authenticated: false } for
                        // anonymous so the share-controls JS can decide whether to mount
                        // anything without first being bounced to /login.
                        .requestMatchers("/api/v1/me").permitAll()
                        // Phase 3 public pin-drop beacons — opt-in, anonymous-readable.
                        // Only returns rows where the user set publicPin = true.
                        .requestMatchers("/api/v1/positions/public").permitAll()
                        // Phase 3 read endpoint — anonymous gating happens in
                        // SharedLocationsController (returns [] for anonymous);
                        // permit here so the frontend can always call it as JSON
                        // without first being bounced to /login.
                        .requestMatchers("/api/v1/shared-locations").permitAll()
                        .requestMatchers("/timeline/**").permitAll()
                        .requestMatchers("/actuator/health").permitAll()
                        .requestMatchers("/settings/logging", "/settings/logging/**").hasRole(Role.ADMIN.name())
                        .requestMatchers("/settings/**").hasAnyRole(Role.ADMIN.name(), Role.USER.name())
                        .anyRequest().authenticated()
                )
                .headers(headers -> headers
                        // geome is embedded in the eagledrive app's Map tab — allow framing from
                        // eagledrive.live (drop the default X-Frame-Options: DENY).
                        .frameOptions(frame -> frame.disable())
                        .contentSecurityPolicy(csp -> csp.policyDirectives(
                                "frame-ancestors 'self' https://eagledrive.live https://*.eagledrive.live")))
                .addFilterBefore(setupFilter, AuthorizationFilter.class)
                .csrf(AbstractHttpConfigurer::disable)
                .formLogin(form -> form
                        .loginPage("/login")
                        .successHandler(customAuthenticationSuccessHandler)
                )
                .rememberMe(rememberMe -> rememberMe
                        .key("uniqueAndSecretKey")
                        .tokenValiditySeconds(2592000) // 30 days
                        .rememberMeParameter("remember-me")
                        .useSecureCookie(false)
                )
                .exceptionHandling(exceptionHandling -> exceptionHandling.authenticationEntryPoint(authenticationEntryPoint))
                .logout(logout -> {
                    if (oidcLogoutSuccessHandler != null) {
                        logout.logoutSuccessHandler(oidcLogoutSuccessHandler);
                    }
                    logout.deleteCookies("JSESSIONID", "remember-me")
                          .permitAll();
                });

        // Apply OAuth2 configuration if OIDC is enabled
        if (oidcLogoutSuccessHandler != null) {
            http.oauth2Login(oauth2 -> oauth2
                    .loginPage("/login")
                    .successHandler(customAuthenticationSuccessHandler)
            )
            .oauth2Client(Customizer.withDefaults())
            .oidcLogout((logout) -> logout.backChannel(Customizer.withDefaults()));
        }

        return http.build();
    }
}
