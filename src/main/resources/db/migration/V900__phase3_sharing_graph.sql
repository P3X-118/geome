-- Phase 3 foundation: per-user sharing graph for the geome event map.
--
-- The locked hybrid sharing model:
--   * Authentik GROUPS (eagledrive-member/-minor/-moderator/-live/-owner/-family/
--     -friends/-team) are CAPABILITY tiers — checked at request time from the
--     OIDC groups claim. They gate WHAT a viewer can do (e.g. only -live may
--     publish a continuous position; -minor blocks adult-only shares).
--   * The tables in this migration are the per-user SHARING GRAPH — who sees
--     whom. A user owns one or more CIRCLES (family/friends/team/custom),
--     adds members to each, and creates LOCATION_SHARES that name either a
--     whole circle or a specific user. The two layers compose: a viewer must
--     have the capability AND be on the share's ACL.
--
-- Invariant Phase 3 must preserve: anonymous viewers always see the public
-- event feed; auth only ADDS circle-scoped events/locations on top — never
-- gates the default. The tables below are only consulted for AUTHENTICATED
-- viewers; the anonymous /api/v1/events path doesn't touch them.
--
-- V900-series prefix: stays clear of upstream Reitti's V0..V99 range so future
-- upstream syncs don't collide with eagledrive-specific schema.

-- A named sharing circle owned by one user.
-- kind is purely a hint (preset family/friends/team or user-named custom);
-- access decisions don't switch on kind, they switch on circle_id membership.
CREATE TABLE circles (
    id              BIGSERIAL PRIMARY KEY,
    owner_user_id   BIGINT      NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    kind            TEXT        NOT NULL CHECK (kind IN ('family','friends','team','custom')),
    name            TEXT        NOT NULL,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (owner_user_id, name)
);
CREATE INDEX circles_owner_idx ON circles(owner_user_id);

-- Membership in a circle. Composite PK (no dup membership). The owner is not
-- implicitly a member — they are the controller, separate role.
CREATE TABLE circle_members (
    circle_id        BIGINT      NOT NULL REFERENCES circles(id) ON DELETE CASCADE,
    member_user_id   BIGINT      NOT NULL REFERENCES users(id)  ON DELETE CASCADE,
    added_at         TIMESTAMPTZ NOT NULL DEFAULT now(),
    PRIMARY KEY (circle_id, member_user_id)
);
CREATE INDEX circle_members_member_idx ON circle_members(member_user_id);

-- A share record: a user (owner) authorizes a circle OR a single target user
-- to see their location. Exactly one of (circle_id, target_user_id) is set.
--   mode = 'pin_drop'  — viewers see a static last-drop pin (low-fidelity).
--   mode = 'live'      — viewers see the freshly-updated user_positions row
--                        (live capability tier gating enforced in code, not SQL).
-- expires_at lets a share auto-time-out (NULL = no expiry).
CREATE TABLE location_shares (
    id                BIGSERIAL PRIMARY KEY,
    owner_user_id     BIGINT      NOT NULL REFERENCES users(id)   ON DELETE CASCADE,
    circle_id         BIGINT      REFERENCES circles(id) ON DELETE CASCADE,
    target_user_id    BIGINT      REFERENCES users(id)   ON DELETE CASCADE,
    mode              TEXT        NOT NULL CHECK (mode IN ('pin_drop','live')),
    expires_at        TIMESTAMPTZ,
    created_at        TIMESTAMPTZ NOT NULL DEFAULT now(),
    CHECK ((circle_id IS NOT NULL) <> (target_user_id IS NOT NULL))
);
CREATE INDEX location_shares_owner_idx     ON location_shares(owner_user_id);
CREATE INDEX location_shares_circle_idx    ON location_shares(circle_id)     WHERE circle_id     IS NOT NULL;
CREATE INDEX location_shares_target_idx    ON location_shares(target_user_id) WHERE target_user_id IS NOT NULL;

-- A user's current position (single row per user — overwritten on update).
-- For pin_drop shares, the read path returns this row's lat/lng as-is.
-- For live shares, the same row is read continuously. Heavier history (if we
-- want a day-of trail later) would go in a separate user_position_history.
CREATE TABLE user_positions (
    user_id      BIGINT PRIMARY KEY REFERENCES users(id) ON DELETE CASCADE,
    lat          DOUBLE PRECISION NOT NULL,
    lng          DOUBLE PRECISION NOT NULL,
    accuracy_m   DOUBLE PRECISION,
    updated_at   TIMESTAMPTZ NOT NULL DEFAULT now(),
    -- Pin-drop public beacon: when TRUE the user's last position is published
    -- as a static pin to any viewer (no live-follow). Independent of circle
    -- shares — a user can be public-pin AND share live-mode to family.
    public_pin   BOOLEAN NOT NULL DEFAULT FALSE
);

-- Minor age-gate. is_minor is the authoritative flag (set on account creation
-- from the OIDC age claim or guardian setup); birth_year is informational only.
-- Application enforces: a minor's location is auto-shared to all their
-- guardians (cannot be revoked by the minor) and adult-only shares refuse a
-- minor target.
ALTER TABLE users ADD COLUMN is_minor   BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE users ADD COLUMN birth_year INTEGER;

-- A minor ↔ guardian relationship. Many-to-many (a minor may have multiple
-- guardians; a guardian may oversee multiple minors). established_by_user_id
-- captures who approved the link (audit trail for the parental tier).
CREATE TABLE guardianships (
    minor_user_id           BIGINT      NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    guardian_user_id        BIGINT      NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    established_at          TIMESTAMPTZ NOT NULL DEFAULT now(),
    established_by_user_id  BIGINT      REFERENCES users(id) ON DELETE SET NULL,
    PRIMARY KEY (minor_user_id, guardian_user_id),
    CHECK (minor_user_id <> guardian_user_id)
);
CREATE INDEX guardianships_guardian_idx ON guardianships(guardian_user_id);
