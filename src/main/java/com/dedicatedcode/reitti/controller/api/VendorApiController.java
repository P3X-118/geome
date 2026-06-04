package com.dedicatedcode.reitti.controller.api;

import com.dedicatedcode.reitti.dto.MapVendor;
import com.dedicatedcode.reitti.service.VendorMapService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Live eagledrive pet-care providers for the map's pet layer. Optional
 * bounding-box filter. Backed by VendorMapService over the eagledrive foreign
 * tables (db/geome-fdw.sql). Mirrors EventApiController; permitted anonymously
 * in SecurityConfig so the public pet layer renders without login.
 */
@RestController
@RequestMapping("/api/v1/pet-providers")
public class VendorApiController {

    private final VendorMapService vendorMapService;

    public VendorApiController(VendorMapService vendorMapService) {
        this.vendorMapService = vendorMapService;
    }

    @GetMapping
    public List<MapVendor> petProviders(@RequestParam(required = false) Double minLat,
                                        @RequestParam(required = false) Double maxLat,
                                        @RequestParam(required = false) Double minLng,
                                        @RequestParam(required = false) Double maxLng) {
        return vendorMapService.petProviders(minLat, maxLat, minLng, maxLng);
    }
}
