// User-position markers on the map.
//
// Runs for everyone (anonymous + authenticated). Decides which endpoint to
// poll based on /api/v1/me:
//   - authenticated → /api/v1/positions/visible  (self + circle/direct shares
//                                                  + guardianships + public_pin,
//                                                  with best-mode resolution)
//   - anonymous     → /api/v1/positions/public   (public_pin = true only)
//
// Marker color by mode: self=green, live=azure, pin_drop=grey.
//
// sharing.js (auth-only write side) dispatches `ed:position-changed` after a
// successful POST/PATCH so this layer refreshes immediately.

(function () {
    const REFRESH_MS = 30000;
    const ME_URL = '/api/v1/me';
    const VISIBLE_URL = '/api/v1/positions/visible';
    const PUBLIC_URL = '/api/v1/positions/public';

    const markers = new Map(); // userId -> maplibregl.Marker
    let endpoint = PUBLIC_URL; // start with the safe-for-anon endpoint

    function waitForMap(cb) {
        const t = setInterval(() => {
            if (window.mapRenderer && window.mapRenderer.map) {
                clearInterval(t);
                cb();
            }
        }, 250);
    }

    async function refresh() {
        try {
            const res = await fetch(endpoint, { credentials: 'same-origin' });
            if (!res.ok) return;
            const positions = await res.json();
            const seen = new Set();
            for (const p of positions) {
                seen.add(p.userId);
                upsertMarker(p);
            }
            for (const [uid, m] of markers.entries()) {
                if (!seen.has(uid)) {
                    m.remove();
                    markers.delete(uid);
                }
            }
        } catch (e) {
            console.warn('[eagledrive] position-layer refresh failed', e);
        }
    }

    function upsertMarker(p) {
        const lngLat = [p.lng, p.lat];
        const title = `${p.displayName || p.username} · ${p.mode} · ${new Date(p.updatedAt).toLocaleString()}`;
        let m = markers.get(p.userId);
        if (m) {
            m.setLngLat(lngLat);
            const el = m.getElement();
            el.className = 'ed-pos-marker ed-pos-' + p.mode;
            el.title = title;
            return;
        }
        const el = document.createElement('div');
        el.className = 'ed-pos-marker ed-pos-' + p.mode;
        el.title = title;
        m = new maplibregl.Marker({ element: el }).setLngLat(lngLat).addTo(window.mapRenderer.map);
        markers.set(p.userId, m);
    }

    async function bootstrap() {
        try {
            const r = await fetch(ME_URL, { credentials: 'same-origin' });
            const me = await r.json();
            endpoint = (me && me.authenticated) ? VISIBLE_URL : PUBLIC_URL;
        } catch {
            endpoint = PUBLIC_URL;
        }
        waitForMap(() => {
            refresh();
            setInterval(refresh, REFRESH_MS);
        });
    }

    window.addEventListener('ed:position-changed', () => refresh());

    if (document.readyState === 'loading') {
        document.addEventListener('DOMContentLoaded', bootstrap);
    } else {
        bootstrap();
    }
})();
