// Phase 3 sharing UI (WRITE side + management) for geome.
//
// Mounts a top-right floating control with
//   - Share location (browser geolocation -> POST /positions/me)
//   - Public pin-drop toggle (PATCH /positions/me/public-pin)
//   - Circles list + create / delete / invite / share / revoke
//
// Anonymous viewers never mount any of this. The READ side (rendering visible
// or public-pin markers on the map) lives in position-layer.js and runs for
// everyone; this file dispatches `ed:position-changed` after a successful
// write so that layer refreshes immediately.
//
// Live-mode shares are only offered if the user has ROLE_EAGLEDRIVE_LIVE
// (the server enforces too — UI gating is a courtesy).

(function () {
    const ME_URL = '/api/v1/me';
    const POSITION_URL = '/api/v1/positions/me';
    const PIN_URL = '/api/v1/positions/me/public-pin';
    const CIRCLES_URL = '/api/v1/circles';
    const SHARES_URL = '/api/v1/location-shares';

    let me = null;
    let watchId = null;
    let publishing = false;
    let firstShareDone = false;  // becomes true after the first successful POST in a session

    function notifyPositionChanged() {
        window.dispatchEvent(new CustomEvent('ed:position-changed'));
    }

    function updateSharingIndicator(active) {
        let pill = document.getElementById('ed-sharing-pill');
        if (!active) { if (pill) pill.remove(); return; }
        if (!pill) {
            pill = document.createElement('div');
            pill.id = 'ed-sharing-pill';
            document.body.appendChild(pill);
        }
        const pubBox = document.getElementById('ed-public-pin');
        const isPublic = pubBox && pubBox.checked;
        pill.className = 'ed-sharing-pill' + (isPublic ? ' ed-public' : '');
        pill.innerHTML = `<span class="ed-pill-dot"></span> ${isPublic ? 'Public pin · live' : 'Sharing'}`;
    }

    function showToast(msg, kind) {
        const t = document.createElement('div');
        t.className = 'ed-toast ed-toast-' + (kind || 'info');
        t.textContent = msg;
        document.body.appendChild(t);
        requestAnimationFrame(() => t.classList.add('show'));
        setTimeout(() => {
            t.classList.remove('show');
            setTimeout(() => t.remove(), 300);
        }, kind === 'error' ? 8000 : 4500);
    }

    async function api(method, url, body) {
        const opts = { method, credentials: 'same-origin', headers: {} };
        if (body != null) {
            opts.headers['content-type'] = 'application/json';
            opts.body = JSON.stringify(body);
        }
        const res = await fetch(url, opts);
        if (!res.ok) {
            const text = await res.text().catch(() => '');
            throw new Error(`${res.status} ${text || res.statusText}`);
        }
        const ct = res.headers.get('content-type') || '';
        return ct.includes('json') ? res.json() : res.text();
    }

    function hasAuthority(name) {
        return !!(me && me.authorities && me.authorities.includes(name));
    }

    function escapeHtml(s) {
        return String(s ?? '').replace(/[&<>"']/g, c => (
            { '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]
        ));
    }

    // -------- Share control (write) --------
    function mountControl() {
        const root = document.createElement('div');
        root.id = 'ed-sharing';
        root.innerHTML = `
            <button class="ed-sharing-fab" id="ed-sharing-fab" title="Sharing & circles" aria-label="Sharing">
                <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">
                    <path d="M21 10c0 7-9 13-9 13s-9-6-9-13a9 9 0 0 1 18 0z"/>
                    <circle cx="12" cy="10" r="3"/>
                </svg>
            </button>
            <div class="ed-sharing-panel" id="ed-sharing-panel" hidden>
                <header class="ed-sharing-h">
                    <span>Sharing</span>
                    <button id="ed-sharing-close" class="ed-x" aria-label="Close">&times;</button>
                </header>
                <section>
                    <h4>My location</h4>
                    <button id="ed-share-toggle" class="ed-btn ed-btn-accent">Start sharing</button>
                    <label class="ed-checkrow">
                        <input type="checkbox" id="ed-public-pin">
                        <span>Public pin-drop &mdash; anyone can see your last spot</span>
                    </label>
                    <div id="ed-share-status" class="ed-status"></div>
                </section>
                <section>
                    <h4>Circles</h4>
                    <div id="ed-circles-list"></div>
                    <div class="ed-row">
                        <input id="ed-new-circle-name" placeholder="Circle name (e.g. Family)">
                        <select id="ed-new-circle-kind">
                            <option value="family">Family</option>
                            <option value="friends">Friends</option>
                            <option value="team">Team</option>
                            <option value="custom">Custom</option>
                        </select>
                        <button id="ed-create-circle" class="ed-btn ed-btn-ghost">Create</button>
                    </div>
                </section>
                <section>
                    <h4>Active outgoing shares</h4>
                    <div id="ed-shares-list"></div>
                </section>
            </div>`;
        document.body.appendChild(root);

        document.getElementById('ed-sharing-fab').addEventListener('click', () => {
            const p = document.getElementById('ed-sharing-panel');
            const willOpen = p.hidden;
            p.hidden = !p.hidden;
            if (willOpen) { refreshCircles(); refreshShares(); }
        });
        document.getElementById('ed-sharing-close').addEventListener('click', () => {
            document.getElementById('ed-sharing-panel').hidden = true;
        });
        document.getElementById('ed-share-toggle').addEventListener('click', toggleSharing);
        document.getElementById('ed-public-pin').addEventListener('change', onPublicPin);
        document.getElementById('ed-create-circle').addEventListener('click', createCircle);
    }

    function setStatus(t) {
        const el = document.getElementById('ed-share-status');
        if (el) el.textContent = t || '';
    }

    async function publishPosition(pos) {
        try {
            const pubBox = document.getElementById('ed-public-pin');
            const isPublic = pubBox && pubBox.checked;
            await api('POST', POSITION_URL, {
                lat: pos.coords.latitude,
                lng: pos.coords.longitude,
                accuracyM: pos.coords.accuracy,
                publicPin: isPublic
            });
            setStatus(`Position shared at ${new Date().toLocaleTimeString()}`);
            notifyPositionChanged();
            updateSharingIndicator(true);
            if (!firstShareDone) {
                firstShareDone = true;
                try {
                    if (window.mapRenderer && window.mapRenderer.map) {
                        window.mapRenderer.map.flyTo({
                            center: [pos.coords.longitude, pos.coords.latitude],
                            zoom: 15,
                            duration: 1500
                        });
                    }
                } catch {}
                showToast(isPublic
                    ? 'Sharing your location · publicly visible'
                    : 'Sharing your location', 'success');
            }
        } catch (e) {
            setStatus('Share failed: ' + e.message);
            showToast('Share failed: ' + e.message, 'error');
        }
    }

    function geolocErrorMessage(err) {
        return ({
            1: 'Location permission denied. Click the lock / location icon in your browser address bar, allow location for this site, then click Start sharing again.',
            2: 'Your location is unavailable right now. Try again outdoors or check your device location services.',
            3: 'Locating you took too long. Click Start sharing to try again.'
        })[err && err.code] || ('Geolocation error: ' + ((err && err.message) || err));
    }

    function stopSharing() {
        const btn = document.getElementById('ed-share-toggle');
        if (watchId != null) navigator.geolocation.clearWatch(watchId);
        watchId = null;
        publishing = false;
        firstShareDone = false;
        if (btn) btn.textContent = 'Start sharing';
        updateSharingIndicator(false);
    }

    async function toggleSharing() {
        const btn = document.getElementById('ed-share-toggle');
        console.log('[eagledrive] toggleSharing clicked; publishing=', publishing);
        if (publishing) {
            stopSharing();
            setStatus('Sharing stopped.');
            return;
        }
        if (!navigator.geolocation) {
            const msg = 'Geolocation is not available in this browser.';
            setStatus(msg); showToast(msg, 'error');
            return;
        }
        // Proactive permission probe — gives instant feedback when the user has
        // previously denied location (browsers often suppress the prompt then,
        // and watchPosition just sits there silently).
        if (navigator.permissions && navigator.permissions.query) {
            try {
                const perm = await navigator.permissions.query({ name: 'geolocation' });
                console.log('[eagledrive] geolocation permission state:', perm.state);
                if (perm.state === 'denied') {
                    const msg = 'Location is BLOCKED for this site. Click the lock / location icon in your browser address bar, allow Location, then click Start sharing again.';
                    setStatus(msg); showToast(msg, 'error');
                    return;
                }
            } catch (e) {
                console.log('[eagledrive] permissions.query failed (non-fatal):', e);
            }
        }

        publishing = true;
        btn.textContent = 'Stop sharing';
        // Show the pill immediately so the user has visible feedback while we
        // wait on the browser's permission prompt + first GPS fix.
        updateSharingIndicator(true);
        const pill = document.getElementById('ed-sharing-pill');
        if (pill) {
            pill.innerHTML = '<span class="ed-pill-dot"></span> Locating…';
            pill.className = 'ed-sharing-pill';
        }
        setStatus('Requesting your location… grant the browser permission prompt to continue.');

        const opts = { enableHighAccuracy: true, maximumAge: 10000, timeout: 20000 };
        console.log('[eagledrive] calling getCurrentPosition then watchPosition with', opts);

        navigator.geolocation.getCurrentPosition(
            (pos) => {
                console.log('[eagledrive] first fix got', pos.coords);
                publishPosition(pos);
                // Now start watching for ongoing updates.
                watchId = navigator.geolocation.watchPosition(
                    publishPosition,
                    (err) => {
                        // Don't stop on transient timeout/unavailable mid-stream;
                        // just status it. Only stop on hard permission denial.
                        const msg = geolocErrorMessage(err);
                        console.warn('[eagledrive] watchPosition error', err);
                        setStatus(msg);
                        if (err && err.code === 1) {
                            stopSharing();
                            showToast(msg, 'error');
                        }
                    },
                    { enableHighAccuracy: true, maximumAge: 30000, timeout: 60000 }
                );
            },
            (err) => {
                const msg = geolocErrorMessage(err);
                console.warn('[eagledrive] getCurrentPosition error', err);
                setStatus(msg); showToast(msg, 'error');
                stopSharing();
            },
            opts
        );
    }

    async function onPublicPin(e) {
        try {
            await api('PATCH', PIN_URL, { publicPin: e.target.checked });
            notifyPositionChanged();
        } catch (err) {
            // No position yet -> 404. The next watchPosition POST will carry
            // this flag (read from the checkbox at POST time), so ignore.
        }
        if (publishing) updateSharingIndicator(true);
    }

    // -------- Circles --------
    async function refreshCircles() {
        const list = document.getElementById('ed-circles-list');
        list.textContent = 'Loading…';
        try {
            const circles = await api('GET', CIRCLES_URL);
            if (!circles.length) { list.textContent = '(no circles yet)'; return; }
            list.innerHTML = '';
            for (const c of circles) {
                const isOwner = c.ownerUserId === me.id;
                const row = document.createElement('div');
                row.className = 'ed-circle-row';
                row.innerHTML = `
                    <div class="ed-circle-head">
                        <span class="ed-pill ed-pill-${escapeHtml(c.kind.toLowerCase())}">${escapeHtml(c.kind.toLowerCase())}</span>
                        <strong>${escapeHtml(c.name)}</strong>
                        ${isOwner ? `<button class="ed-btn ed-btn-ghost ed-circle-del" data-id="${c.id}">delete</button>` : ''}
                    </div>
                    <div class="ed-circle-body">
                        <div class="ed-members"></div>
                        ${isOwner ? `
                            <div class="ed-row">
                                <input class="ed-add-member-name" placeholder="username to invite">
                                <button class="ed-btn ed-btn-ghost ed-add-member">Invite</button>
                            </div>
                            <div class="ed-row">
                                <select class="ed-share-mode">
                                    <option value="pin_drop">pin_drop</option>
                                    ${hasAuthority('ROLE_EAGLEDRIVE_LIVE') ? '<option value="live">live</option>' : ''}
                                </select>
                                <button class="ed-btn ed-btn-accent ed-share-with">Share my location with this circle</button>
                            </div>
                        ` : ''}
                    </div>`;
                list.appendChild(row);
                loadMembers(c.id, row.querySelector('.ed-members'));
                row.querySelector('.ed-add-member')?.addEventListener('click', () => addMember(c.id, row));
                row.querySelector('.ed-share-with')?.addEventListener('click', () => shareWithCircle(c.id, row));
                row.querySelector('.ed-circle-del')?.addEventListener('click', () => deleteCircle(c.id));
            }
        } catch (e) {
            list.textContent = 'Failed to load circles: ' + e.message;
        }
    }

    async function loadMembers(circleId, container) {
        try {
            const members = await api('GET', `${CIRCLES_URL}/${circleId}/members`);
            if (!members.length) { container.textContent = '(no members)'; return; }
            container.innerHTML = members.map(m => `
                <div class="ed-member">
                    <span>${escapeHtml(m.memberDisplayName || m.memberUsername)}</span>
                    <button class="ed-btn ed-btn-ghost ed-rm-member" data-cid="${m.circleId}" data-uid="${m.memberUserId}">remove</button>
                </div>`).join('');
            container.querySelectorAll('.ed-rm-member').forEach(btn => {
                btn.addEventListener('click', async () => {
                    try {
                        await api('DELETE', `${CIRCLES_URL}/${btn.dataset.cid}/members/${btn.dataset.uid}`);
                        loadMembers(circleId, container);
                    } catch (e) { alert('Remove failed: ' + e.message); }
                });
            });
        } catch (e) {
            container.textContent = 'Failed to load members';
        }
    }

    async function createCircle() {
        const name = document.getElementById('ed-new-circle-name').value.trim();
        const kind = document.getElementById('ed-new-circle-kind').value;
        if (!name) return;
        try {
            await api('POST', CIRCLES_URL, { kind, name });
            document.getElementById('ed-new-circle-name').value = '';
            refreshCircles();
        } catch (e) { alert('Create failed: ' + e.message); }
    }

    async function deleteCircle(id) {
        if (!confirm('Delete this circle (and remove all members + shares)?')) return;
        try {
            await api('DELETE', `${CIRCLES_URL}/${id}`);
            refreshCircles();
            refreshShares();
        } catch (e) { alert('Delete failed: ' + e.message); }
    }

    async function addMember(circleId, row) {
        const input = row.querySelector('.ed-add-member-name');
        const username = input.value.trim();
        if (!username) return;
        try {
            await api('POST', `${CIRCLES_URL}/${circleId}/members`, { username });
            input.value = '';
            loadMembers(circleId, row.querySelector('.ed-members'));
        } catch (e) { alert('Invite failed: ' + e.message); }
    }

    async function shareWithCircle(circleId, row) {
        const mode = row.querySelector('.ed-share-mode').value;
        try {
            await api('POST', SHARES_URL, { circleId, mode });
            refreshShares();
        } catch (e) { alert('Share failed: ' + e.message); }
    }

    // -------- Outgoing shares --------
    async function refreshShares() {
        const list = document.getElementById('ed-shares-list');
        list.textContent = 'Loading…';
        try {
            const shares = await api('GET', SHARES_URL);
            if (!shares.length) { list.textContent = '(no active outgoing shares)'; return; }
            list.innerHTML = shares.map(s => `
                <div class="ed-share-row">
                    <span class="ed-share-tgt">${s.circleId ? '→ circle #' + s.circleId : '→ user #' + s.targetUserId}</span>
                    <span class="ed-pill ed-pill-${escapeHtml(s.mode.toLowerCase())}">${escapeHtml(s.mode.toLowerCase())}</span>
                    <button class="ed-btn ed-btn-ghost ed-revoke" data-id="${s.id}">revoke</button>
                </div>`).join('');
            list.querySelectorAll('.ed-revoke').forEach(btn => {
                btn.addEventListener('click', async () => {
                    try { await api('DELETE', `${SHARES_URL}/${btn.dataset.id}`); refreshShares(); }
                    catch (e) { alert('Revoke failed: ' + e.message); }
                });
            });
        } catch (e) {
            list.textContent = 'Failed to load shares: ' + e.message;
        }
    }

    // -------- Bootstrap --------
    async function bootstrap() {
        try {
            const r = await fetch(ME_URL, { credentials: 'same-origin' });
            me = await r.json();
        } catch { me = { authenticated: false }; }
        if (!me || !me.authenticated) return;
        mountControl();
    }

    if (document.readyState === 'loading') {
        document.addEventListener('DOMContentLoaded', bootstrap);
    } else {
        bootstrap();
    }
})();
