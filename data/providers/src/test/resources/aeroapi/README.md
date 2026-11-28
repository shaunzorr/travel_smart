# AeroAPI fixtures

Hand-built to the AeroAPI v4 response schema (field names/types as documented for
`GET /flights/{ident}` and `GET /schedules/{date_start}/{date_end}`). They are **synthetic**:
no live API calls were made while building Waypoint. Replace with genuinely recorded
responses once you have a key (`curl -H "x-apikey: $KEY" ...  > file.json`), keeping the
file names; the tests assert behaviour, not exact values, where that matters.

Scenario: PR218 Perth (PER, UTC+8) → Manila (MNL, UTC+8), sched 23:55 → 05:20+1.
