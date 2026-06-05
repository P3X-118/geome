// eagledrive event-map layer. Self-contained + robust: waits for the MapLibre
// map (window.mapRenderer.map) regardless of the rest of the page's state,
// fetches /api/v1/events, and plots geo-located events as pins colored by
// lifecycle state (live / happening_soon / upcoming). Phase 2 of the geome
// event-map repurpose. See EventApiController / EventMapService.
(function () {
    // A specific non-events layer can be requested (e.g. ?layer=pet for the
    // eagledrive app's pet-section embed) — skip events then so only that layer
    // shows. No param (the default event map) or ?layer=events/all → load.
    var _layer = (new URLSearchParams(window.location.search).get('layer') || '').toLowerCase();
    if (_layer && _layer !== 'all' && _layer.indexOf('event') === -1) {
        return;
    }

    function esc(s) {
        return String(s == null ? '' : s).replace(/[&<>"]/g, function (c) {
            return { '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;' }[c];
        });
    }

    function plot(map, events) {
        var features = (events || [])
            .filter(function (e) { return e && e.lat != null && e.lng != null; })
            .map(function (e) {
                return {
                    type: 'Feature',
                    geometry: { type: 'Point', coordinates: [e.lng, e.lat] },
                    properties: {
                        title: e.title || '', state: e.state || '',
                        venue: e.venueName || '', city: e.city || '',
                        category: e.category || '', startsAt: e.startsAt || ''
                    }
                };
            });
        var data = { type: 'FeatureCollection', features: features };

        if (map.getSource('edrive-events')) {
            map.getSource('edrive-events').setData(data);
            return;
        }
        map.addSource('edrive-events', { type: 'geojson', data: data });
        map.addLayer({
            id: 'edrive-events',
            type: 'circle',
            source: 'edrive-events',
            paint: {
                'circle-radius': ['interpolate', ['linear'], ['zoom'], 8, 6, 14, 11],
                'circle-color': ['match', ['get', 'state'],
                    'live', '#e0245e',
                    'happening_soon', '#f5a623',
                    'upcoming', '#1d9bf0',
                    '#888888'],
                'circle-stroke-width': 2,
                'circle-stroke-color': '#ffffff'
            }
        });
        map.on('click', 'edrive-events', function (ev) {
            var p = ev.features[0].properties;
            var c = ev.features[0].geometry.coordinates.slice();
            var when = p.startsAt ? new Date(p.startsAt).toLocaleString() : '';
            var html = '<div style="font:13px/1.4 sans-serif;max-width:220px">' +
                '<strong>' + esc(p.title) + '</strong>' +
                '<br><span style="text-transform:uppercase;font-size:11px;letter-spacing:.5px">' +
                esc(String(p.state).replace('_', ' ')) + '</span>' +
                (p.venue ? '<br>' + esc(p.venue) : '') +
                (p.city ? (p.venue ? ', ' : '<br>') + esc(p.city) : '') +
                (when ? '<br>' + esc(when) : '') + '</div>';
            new maplibregl.Popup({ closeButton: true, offset: 12 })
                .setLngLat(c).setHTML(html).addTo(map);
        });
        map.on('mouseenter', 'edrive-events', function () { map.getCanvas().style.cursor = 'pointer'; });
        map.on('mouseleave', 'edrive-events', function () { map.getCanvas().style.cursor = ''; });
        if (window.console) console.log('[eagledrive] plotted ' + features.length + ' events');
    }

    var cachedEvents = null;
    function load(map) {
        fetch((window.contextPath || '') + '/api/v1/events', { credentials: 'same-origin' })
            .then(function (r) { return r.ok ? r.json() : []; })
            .then(function (events) { cachedEvents = events; plot(map, events); })
            .catch(function (e) { if (window.console) console.error('[eagledrive] events layer failed', e); });
    }

    // Re-assert the layer when the map style reloads. A signed-in user's
    // personal-timeline data can trigger a style reload that drops custom
    // sources/layers — without this the public events vanish once you sign in.
    // The personal timeline + the public map should coexist.
    function watchStyle(map) {
        map.on('styledata', function () {
            if (cachedEvents && !map.getSource('edrive-events')) { plot(map, cachedEvents); }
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
