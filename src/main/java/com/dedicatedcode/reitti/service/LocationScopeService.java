package com.dedicatedcode.reitti.service;

import com.dedicatedcode.reitti.dto.SharedLocation;
import com.dedicatedcode.reitti.repository.SharingGraphJdbcService;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * Phase-3 visibility service. Today it is a thin pass-through to the JDBC
 * graph query; it exists so that as capability gating (eagledrive-live,
 * eagledrive-minor) and feature flags (pin-drop expiry policy, per-viewer
 * mode caps) come online they have a single seam to plug into.
 *
 * Invariant Phase 3 must preserve: anonymous viewers always see the public
 * event feed; this service is only invoked on AUTHENTICATED requests. It
 * never gates the default anonymous experience.
 */
@Service
public class LocationScopeService {

    private final SharingGraphJdbcService graph;

    public LocationScopeService(SharingGraphJdbcService graph) {
        this.graph = graph;
    }

    public List<SharedLocation> visibleSharedLocations(long viewerUserId) {
        return graph.visibleSharedLocations(viewerUserId);
    }
}
