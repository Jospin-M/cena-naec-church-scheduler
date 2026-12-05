\set ON_ERROR_STOP on
BEGIN;

CREATE TEMP TABLE benchmark_events (LIKE events) ON COMMIT DROP;
ALTER TABLE benchmark_events ADD PRIMARY KEY ("Id");
ALTER TABLE benchmark_events ADD UNIQUE ("TeamId", "Id");
CREATE INDEX ON benchmark_events ("TeamId");
INSERT INTO benchmark_events
    ("Id", "TeamId", "Title", "StartsAt", "EndsAt", "StartOffsetMinutes", "EndOffsetMinutes", "TimeZoneId", "Status")
SELECT lpad(i::text, 32, '0'), CASE WHEN i <= 60000 THEN 'large-team' ELSE 'team-' || (i % 99) END,
       'Sunday service',
       timestamptz '2020-01-01 00:00:00+00' + i * interval '1 hour',
       timestamptz '2020-01-01 01:30:00+00' + i * interval '1 hour',
       0, 0, 'UTC', 'PUBLISHED'
FROM generate_series(1, 120000) AS i;
ANALYZE benchmark_events;

CREATE TEMP TABLE benchmark_timings (variant text, milliseconds double precision) ON COMMIT DROP;
CREATE FUNCTION pg_temp.measure_upcoming(variant text) RETURNS void LANGUAGE plpgsql AS $$
DECLARE
    plan json;
BEGIN
    FOR run IN 1..35 LOOP
        EXECUTE $query$
            EXPLAIN (ANALYZE, BUFFERS, FORMAT JSON)
            SELECT *, xmin FROM benchmark_events
            WHERE "TeamId" = 'large-team' AND "StartsAt" >= '2026-10-01 00:00:00+00'
            ORDER BY "StartsAt", "Id"
        $query$ INTO plan;

        IF run = 35 THEN
            RAISE NOTICE '% plan: %', variant, plan;
        END IF;
        IF run > 5 THEN
            INSERT INTO benchmark_timings VALUES (variant, (plan->0->>'Execution Time')::double precision);
        END IF;
    END LOOP;
END;
$$;

SELECT pg_temp.measure_upcoming('baseline');
CREATE INDEX benchmark_upcoming ON benchmark_events ("TeamId", "StartsAt", "Id");
SELECT pg_temp.measure_upcoming('composite index');

SELECT variant, count(*) AS samples,
       round(percentile_cont(0.50) WITHIN GROUP (ORDER BY milliseconds)::numeric, 3) AS median_ms,
       round(percentile_cont(0.95) WITHIN GROUP (ORDER BY milliseconds)::numeric, 3) AS p95_ms
FROM benchmark_timings
GROUP BY variant
ORDER BY variant;

ROLLBACK;
