-- geome → eagledrive cross-DB foreign tables (postgres_fdw). Phase 2.
-- Idempotent. Lets the geome DB read eagledrive's events/venues directly
-- (both DBs live in the same postgres instance) instead of HTTP plumbing.
--
-- WHEN: run once after db/geome-init.sql, and any time eagledrive's events/
-- venues columns change. Requires the eagledrive DB password (the FDW user
-- mapping authenticates over a loopback postgres connection).
--
-- HOW (from the eagledrive.live repo root, password from the prod .env):
--   docker compose exec -T postgres \
--     psql -U eagledrive -d geome -v fdw_password="$POSTGRES_PASSWORD" \
--     < ../path/to/geome/db/geome-fdw.sql
-- (or over the t05 SSH tunnel per reference_prod_deploy_paths).
--
-- NOTE: events.category is the eagledrive `event_category` ENUM, which does
-- not exist in the geome DB — so the foreign tables map it to `text` with
-- explicit column lists (IMPORT FOREIGN SCHEMA would choke on the missing type).

\c geome

CREATE EXTENSION IF NOT EXISTS postgres_fdw;

DROP SERVER IF EXISTS eagledrive_src CASCADE;
CREATE SERVER eagledrive_src
  FOREIGN DATA WRAPPER postgres_fdw
  OPTIONS (host 'localhost', port '5432', dbname 'eagledrive');

CREATE USER MAPPING FOR CURRENT_USER
  SERVER eagledrive_src
  OPTIONS (user 'eagledrive', password :'fdw_password');

CREATE SCHEMA IF NOT EXISTS eagledrive;

CREATE FOREIGN TABLE eagledrive.events (
    id uuid,
    category text,
    title text,
    description text,
    starts_at timestamptz,
    ends_at timestamptz,
    venue_id uuid,
    source_url text,
    image_url text,
    event_subkind text,
    discarded_at timestamptz
) SERVER eagledrive_src OPTIONS (schema_name 'public', table_name 'events');

CREATE FOREIGN TABLE eagledrive.venues (
    id uuid,
    name text,
    city text,
    town text,
    lat double precision,
    lng double precision,
    discarded_at timestamptz
) SERVER eagledrive_src OPTIONS (schema_name 'public', table_name 'venues');

-- vendors: the pet-care providers layer. kind is the eagledrive vendor_kind
-- ENUM (absent in geome) → map to text, same trick as events.category.
-- approx_lat/lng is the home-based-provider point; venue geo is the fallback.
CREATE FOREIGN TABLE eagledrive.vendors (
    id uuid,
    slug text,
    name text,
    kind text,
    subkind text,
    image_url text,
    approx_lat double precision,
    approx_lng double precision,
    venue_id uuid,
    town text,
    attributes jsonb,
    closed_at timestamptz,
    discarded_at timestamptz
) SERVER eagledrive_src OPTIONS (schema_name 'public', table_name 'vendors');

-- Sanity: count geo-located, non-discarded upcoming/live events.
SELECT count(*) AS plottable_events
FROM eagledrive.events e
JOIN eagledrive.venues v ON v.id = e.venue_id
WHERE e.discarded_at IS NULL AND v.discarded_at IS NULL
  AND v.lat IS NOT NULL AND v.lng IS NOT NULL
  AND COALESCE(e.ends_at, e.starts_at + interval '3 hours') >= now();

-- Sanity: count plottable pet-care providers (corridor + adjacent, live).
SELECT count(*) AS plottable_pet_providers
FROM eagledrive.vendors v
LEFT JOIN eagledrive.venues ven ON ven.id = v.venue_id
WHERE v.kind = 'pet_services' AND v.closed_at IS NULL AND v.discarded_at IS NULL
  AND COALESCE(ven.lat, v.approx_lat) IS NOT NULL;
