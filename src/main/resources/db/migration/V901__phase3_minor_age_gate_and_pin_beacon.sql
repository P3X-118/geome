-- Phase 3 follow-on to V900: minor age-gate scaffolding + the pin-drop public
-- beacon flag. Split out from V900 because V900 was already applied to the
-- geome DB; mutating it would trip Flyway's checksum validation.

-- Pin-drop public beacon: when TRUE the user's last position is published
-- as a static pin to any viewer (no live-follow). Independent of circle
-- shares — a user can be public-pin AND share live-mode to family.
ALTER TABLE user_positions ADD COLUMN public_pin BOOLEAN NOT NULL DEFAULT FALSE;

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
