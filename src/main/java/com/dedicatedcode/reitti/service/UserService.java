package com.dedicatedcode.reitti.service;

import com.dedicatedcode.reitti.model.*;
import com.dedicatedcode.reitti.model.geo.GeoPoint;
import com.dedicatedcode.reitti.model.security.User;
import com.dedicatedcode.reitti.model.security.UserSettings;
import com.dedicatedcode.reitti.repository.UserJdbcService;
import com.dedicatedcode.reitti.repository.UserSettingsJdbcService;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.ZoneId;
import java.util.Optional;

@Service
public class UserService {
    private final UserJdbcService userJdbcService;
    private final UserSettingsJdbcService userSettingsJdbcService;
    private final PasswordEncoder passwordEncoder;
    private final JdbcTemplate jdbcTemplate;

    public UserService(UserJdbcService userJdbcService,
                       UserSettingsJdbcService userSettingsJdbcService,
                       PasswordEncoder passwordEncoder,
                       JdbcTemplate jdbcTemplate) {
        this.userJdbcService = userJdbcService;
        this.userSettingsJdbcService = userSettingsJdbcService;
        this.passwordEncoder = passwordEncoder;
        this.jdbcTemplate = jdbcTemplate;
    }

    public User createNewUser(String username,
                              String displayName,
                              String externalId,
                              String profileUrl) {
        User createdUser = userJdbcService.createUser(new User(username, displayName)
                .withPassword("")
                .withRole(Role.USER)
                .withExternalId(externalId)
                .withProfileUrl(profileUrl));
        UserSettings userSettings = UserSettings.defaultSettings(createdUser.getId());
        userSettings = addRandomHomeLocation(userSettings);
        this.userSettingsJdbcService.save(userSettings);
        return createdUser;
    }

    public User createNewUser(String username,
                              String displayName,
                              String password,
                              Role role,
                              UnitSystem unitSystem,
                              boolean preferColoredMap,
                              Language preferredLanguage,
                              Double homeLatitude,
                              Double homeLongitude,
                              String timezoneOverride,
                              TimeDisplayMode timeDisplayMode,
                              TimeMode timeMode,
                              String color) {
        User createdUser = userJdbcService.createUser(new User(username, displayName)
                .withPassword(passwordEncoder.encode(password))
                .withRole(role));

        UserSettings userSettings = new UserSettings(createdUser.getId(),
                                                     preferColoredMap,
                                                     preferredLanguage,
                                                     unitSystem,
                                                     homeLatitude,
                                                     homeLongitude,
                                                     StringUtils.hasText(timezoneOverride) ? ZoneId.of(timezoneOverride) : null,
                                                     timeDisplayMode,
                                                     timeMode,
                                                     null,
                                                     null,
                                                     color,
                                                     null);

        if (userSettings.getHomeLatitude() == null && userSettings.getHomeLongitude() == null) {
            userSettings = addRandomHomeLocation(userSettings);
        }

        userSettingsJdbcService.save(userSettings);
        return createdUser;
    }

    private UserSettings addRandomHomeLocation(UserSettings userSettings) {
        Optional<GeoPoint> geoPoint = this.jdbcTemplate.query("SELECT latitude, longitude FROM random_cities ORDER BY random() LIMIT 1", (rs, rowNum) -> new GeoPoint(rs.getDouble("latitude"), rs.getDouble("longitude"))).stream().findFirst();
        if (geoPoint.isPresent()) {
            userSettings = userSettings.withHomeCoordinates(geoPoint.get().latitude(), geoPoint.get().longitude());
        }
        return userSettings;
    }

    @Transactional
    public void deleteUser(User user) {
        this.userSettingsJdbcService.deleteFor(user);
        this.userJdbcService.deleteUser(user.getId());
    }

}
