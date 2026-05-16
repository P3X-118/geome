package com.dedicatedcode.reitti.controller;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

/**
 * Exposes the SGC-deployment map-bounds restriction to the front-end.
 *
 * The geome-ar Ansible role passes GEOME_MAP_* env vars into the
 * container; this advice surfaces them as a `geomeMapConfig` model
 * attribute that index.html publishes to window.geomeMapConfig, which
 * map-renderer.js reads to clamp MapLibre's maxBounds / zoom / center.
 *
 * Defaults below frame the eagledrive.live coverage area: the viewport
 * is centered on Mont Belvieu (77523) but cannot be panned wider than a
 * Houston ↔ Beaumont box. Upstream Reitti has no such concept — this
 * class is a fork addition.
 */
@ControllerAdvice
public class GeomeMapBoundsAdvice {

    public record GeomeMapConfig(
            double swLat, double swLng,
            double neLat, double neLng,
            double centerLat, double centerLng,
            int minZoom, int maxZoom, int defaultZoom,
            boolean strict) {}

    // Hard pan limit — Houston (SW) to Beaumont (NE), with margin.
    @Value("${GEOME_MAP_BOUNDS_SW_LAT:29.45}")  private double swLat;
    @Value("${GEOME_MAP_BOUNDS_SW_LNG:-95.65}") private double swLng;
    @Value("${GEOME_MAP_BOUNDS_NE_LAT:30.35}")  private double neLat;
    @Value("${GEOME_MAP_BOUNDS_NE_LNG:-93.95}") private double neLng;

    // Default framing — Mont Belvieu / 77523.
    @Value("${GEOME_MAP_CENTER_LAT:29.844}")    private double centerLat;
    @Value("${GEOME_MAP_CENTER_LNG:-94.890}")   private double centerLng;

    @Value("${GEOME_MAP_MIN_ZOOM:9}")           private int minZoom;
    @Value("${GEOME_MAP_MAX_ZOOM:18}")          private int maxZoom;
    @Value("${GEOME_MAP_DEFAULT_ZOOM:11}")      private int defaultZoom;

    @Value("${GEOME_MAP_BOUNDS_STRICT:true}")   private boolean strict;

    @ModelAttribute("geomeMapConfig")
    public GeomeMapConfig geomeMapConfig() {
        return new GeomeMapConfig(
                swLat, swLng, neLat, neLng,
                centerLat, centerLng,
                minZoom, maxZoom, defaultZoom,
                strict);
    }
}
