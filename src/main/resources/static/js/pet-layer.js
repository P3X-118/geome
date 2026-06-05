// eagledrive pet-care provider layer. Mirrors event-layer.js: waits for the
// MapLibre map (window.mapRenderer.map), fetches /api/v1/pet-providers, and
// plots geo-located pet sitters/walkers/boarders as pins, each linking to its
// Eagle Drive listing. Only activates when the URL requests the pet layer
// (?layer=pet) — so the default event map is unaffected; the eagledrive app
// embeds the pet section's map as <geome>/?layer=pet. See VendorApiController.
(function () {
    var layer = (new URLSearchParams(window.location.search).get('layer') || '').toLowerCase();
    if (layer.indexOf('pet') === -1) {
        return; // pet layer is opt-in via ?layer=pet
    }

    var EDRIVE = 'https://eagledrive.live';

    function esc(s) {
        return String(s == null ? '' : s).replace(/[&<>"]/g, function (c) {
            return { '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;' }[c];
        });
    }

    function humanize(s) {
        return String(s || '').replace(/_/g, ' ').replace(/\b\w/g, function (c) { return c.toUpperCase(); });
    }

    function plot(map, vendors) {
        var features = (vendors || [])
            .filter(function (v) { return v && v.lat != null && v.lng != null; })
            .map(function (v) {
                return {
                    type: 'Feature',
                    geometry: { type: 'Point', coordinates: [v.lng, v.lat] },
                    properties: {
                        name: v.name || '', slug: v.slug || '',
                        subkind: v.subkind || '', city: v.city || '',
                        rate: v.rate == null ? '' : String(v.rate)
                    }
                };
            });
        var data = { type: 'FeatureCollection', features: features };

        if (map.getSource('edrive-pets')) {
            map.getSource('edrive-pets').setData(data);
            return;
        }
        map.addSource('edrive-pets', { type: 'geojson', data: data });
        map.addLayer({
            id: 'edrive-pets',
            type: 'circle',
            source: 'edrive-pets',
            paint: {
                'circle-radius': ['interpolate', ['linear'], ['zoom'], 8, 6, 14, 11],
                'circle-color': '#14b8a6',           // teal — matches the Pet Care accent
                'circle-stroke-width': 2,
                'circle-stroke-color': '#ffffff'
            }
        });
        map.on('click', 'edrive-pets', function (ev) {
            var p = ev.features[0].properties;
            var c = ev.features[0].geometry.coordinates.slice();
            var href = EDRIVE + '/vendor/' + encodeURIComponent(p.slug);
            var html = '<div style="font:13px/1.4 sans-serif;max-width:230px">' +
                '<strong>' + esc(p.name) + '</strong>' +
                (p.subkind ? '<br><span style="text-transform:uppercase;font-size:11px;letter-spacing:.5px;color:#0f766e">' + esc(humanize(p.subkind)) + '</span>' : '') +
                (p.rate ? '<br>from $' + esc(p.rate) : '') +
                (p.city ? '<br>' + esc(p.city) : '') +
                '<br><a href="' + esc(href) + '" target="_top" style="display:inline-block;margin-top:6px;color:#0d9488;font-weight:600;text-decoration:none">View on Eagle Drive →</a>' +
                '</div>';
            new maplibregl.Popup({ closeButton: true, offset: 12 })
                .setLngLat(c).setHTML(html).addTo(map);
        });
        map.on('mouseenter', 'edrive-pets', function () { map.getCanvas().style.cursor = 'pointer'; });
        map.on('mouseleave', 'edrive-pets', function () { map.getCanvas().style.cursor = ''; });
        if (window.console) console.log('[eagledrive] plotted ' + features.length + ' pet providers');
    }

    var cachedVendors = null;
    function load(map) {
        fetch((window.contextPath || '') + '/api/v1/pet-providers', { credentials: 'same-origin' })
            .then(function (r) { return r.ok ? r.json() : []; })
            .then(function (vendors) { cachedVendors = vendors; plot(map, vendors); })
            .catch(function (e) { if (window.console) console.error('[eagledrive] pet layer failed', e); });
    }

    // Re-assert the layer when the map style reloads (a signed-in user's
    // personal-timeline data can reload the style and drop custom layers), so
    // the pet pins persist alongside the personal timeline.
    function watchStyle(map) {
        map.on('styledata', function () {
            if (cachedVendors && !map.getSource('edrive-pets')) { plot(map, cachedVendors); }
        });
    }

    var tries = 0;
    var iv = setInterval(function () {
        tries++;
        if (window.mapRenderer && window.mapRenderer.map) {
            clearInterval(iv);
            var m = window.mapRenderer.map;
            watchStyle(m);
            if (m.isStyleLoaded && m.isStyleLoaded()) { load(m); }
            else { m.on('load', function () { load(m); }); }
        } else if (tries > 150) {
            clearInterval(iv);
        }
    }, 100);
})();
