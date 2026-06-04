package com.dedicatedcode.reitti.dto;

/**
 * A geo-located eagledrive pet-care provider for the map. Read from the
 * eagledrive vendors/venues foreign tables (postgres_fdw) — see
 * db/geome-fdw.sql and VendorMapService. Mirrors MapEvent for the pet layer.
 */
public record MapVendor(
        String id,
        String slug,
        String name,
        String subkind,     // boarding | house_sitting | drop_in | dog_walking | daycare | grooming
        double lat,
        double lng,
        String city,
        String imageUrl,
        Double rate         // cheapest advertised pet.rate_* (USD), or null
) {}
