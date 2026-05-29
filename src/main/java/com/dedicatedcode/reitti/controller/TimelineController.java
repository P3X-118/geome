package com.dedicatedcode.reitti.controller;

import com.dedicatedcode.reitti.dto.TimelineData;
import com.dedicatedcode.reitti.dto.TimelineEntry;
import com.dedicatedcode.reitti.dto.UserTimelineData;
import com.dedicatedcode.reitti.model.TimeDisplayMode;
import com.dedicatedcode.reitti.model.security.User;
import com.dedicatedcode.reitti.model.security.UserSettings;
import com.dedicatedcode.reitti.repository.UserJdbcService;
import com.dedicatedcode.reitti.repository.UserSettingsJdbcService;
import com.dedicatedcode.reitti.service.AvatarService;
import com.dedicatedcode.reitti.service.TimelineService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.Objects;

/**
 * Phase 1: trip-edit, cross-user sharing, and Reitti-federation timeline
 * surfaces were stripped with the personal-tracker layer. What remains is the
 * day-of timeline shell for the current user, backed by the stubbed
 * TimelineService (empty entries). Phase 2 rewires this around eagledrive
 * events; Phase 3 re-adds tier-gated sharing on Authentik groups.
 */
@Controller
@RequestMapping("/timeline")
public class TimelineController {

    private final UserJdbcService userJdbcService;
    private final AvatarService avatarService;
    private final TimelineService timelineService;
    private final UserSettingsJdbcService userSettingsJdbcService;

    @Autowired
    public TimelineController(UserJdbcService userJdbcService,
                              AvatarService avatarService,
                              TimelineService timelineService,
                              UserSettingsJdbcService userSettingsJdbcService) {
        this.userJdbcService = userJdbcService;
        this.avatarService = avatarService;
        this.timelineService = timelineService;
        this.userSettingsJdbcService = userSettingsJdbcService;
    }

    @GetMapping("/content/range")
    public String getTimelineContentRange(@RequestParam LocalDate startDate,
                                          @RequestParam LocalDate endDate,
                                          @RequestParam(required = false, defaultValue = "UTC") String timezone,
                                          Authentication principal, Model model) {

        ZoneId userTimezone = ZoneId.of(timezone);

        // Anonymous / public viewers get an empty timeline (no personal data). The
        // event map is public; the date-picker's htmx load hits this endpoint, so it
        // must return a harmless empty fragment for anonymous instead of redirecting
        // to login (which caused an OIDC reload loop).
        Optional<User> userOpt = principal != null
                ? userJdbcService.findByUsername(principal.getName())
                : Optional.empty();
        if (userOpt.isEmpty()) {
            model.addAttribute("timelineData", new TimelineData(List.of()));
            model.addAttribute("startDate", startDate);
            model.addAttribute("endDate", endDate);
            model.addAttribute("timezone", timezone);
            model.addAttribute("isRange", true);
            model.addAttribute("timeDisplayMode", TimeDisplayMode.DEFAULT);
            return "fragments/timeline :: timeline-content";
        }
        List<String> authorities = principal.getAuthorities().stream().map(GrantedAuthority::getAuthority).toList();
        User user = userOpt.get();

        UserSettings userSettings = userSettingsJdbcService.getOrCreateDefaultSettings(user.getId());

        Instant startOfRange = startDate.atStartOfDay(userTimezone).toInstant();
        Instant endOfRange = endDate.plusDays(1).atStartOfDay(userTimezone).toInstant().minusMillis(1);

        List<UserTimelineData> allUsersData = new ArrayList<>();

        List<TimelineEntry> currentUserEntries;
        if (authorities.contains("ROLE_USER") || authorities.contains("ROLE_ADMIN")) {
            currentUserEntries = this.timelineService.buildTimelineEntries(user, userTimezone, startDate, startOfRange, endOfRange);
        } else {
            currentUserEntries = Collections.emptyList();
        }

        String currentUserProcessedVisitsUrl = String.format("/api/v1/visits/%d?startDate=%s&endDate=%s&timezone=%s", user.getId(), startDate, endDate, timezone);
        String mapMetaDataUrl = String.format("/api/v2/locations/metadata/%d?start=%s&end=%s&timezone=%s", user.getId(), startDate, endDate, timezone);
        String mapStreamDataUrl = String.format("/api/v2/locations/stream/%d?start=%s&end=%s&timezone=%s", user.getId(), startDate, endDate, timezone);
        String currentUserAvatarUrl = this.avatarService.getInfo(user.getId()).map(avatarInfo -> String.format("/avatars/%d?ts=%s", user.getId(), avatarInfo.updatedAt())).orElse(String.format("/avatars/%d", user.getId()));
        String currentUserInitials = this.avatarService.generateInitials(user.getDisplayName());
        allUsersData.add(new UserTimelineData(user.getId() + "",
                                              user.getDisplayName(),
                                              currentUserInitials,
                                              currentUserAvatarUrl,
                                              userSettings.getColor(),
                                              currentUserEntries,
                                              null,
                                              currentUserProcessedVisitsUrl,
                                              mapMetaDataUrl,
                                              mapStreamDataUrl));

        TimelineData timelineData = new TimelineData(allUsersData.stream().filter(Objects::nonNull).toList());

        model.addAttribute("timelineData", timelineData);
        model.addAttribute("startDate", startDate);
        model.addAttribute("endDate", endDate);
        model.addAttribute("timezone", timezone);
        model.addAttribute("isRange", true);
        model.addAttribute("timeDisplayMode", userSettings.getTimeDisplayMode());
        return "fragments/timeline :: timeline-content";
    }
}
