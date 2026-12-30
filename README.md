# recve

An Android app that pulls authoritative CVE data, lets you declare the exact
tech/libraries/versions you depend on, and shows you only the vulnerabilities that
actually matter — ranked by *evidence of exploitation*, not just raw severity.

> Status: **v0.1 MVP** — package-ecosystem matching via OSV, enriched with EPSS and CISA KEV.

## Why ranking, not just a feed

"Most important CVEs relevant to you" is computed from three authoritative signals:

| Signal | Source | Meaning | Weight |
|-------|--------|---------|-------:|
| CVSS base | OSV (CVSS v3.x vector, scored on-device) | severity magnitude | 45 |
| EPSS | [FIRST.org](https://www.first.org/epss/) | probability of exploitation in next 30 days | 40 |
| CISA KEV | [CISA catalogue](https://www.cisa.gov/known-exploited-vulnerabilities-catalog) | confirmed exploited in the wild | +15, forces CRITICAL |

See `domain/ranking/RankingEngine.kt` and `CvssCalculator.kt` (unit-tested).

## Data sources

- **[OSV.dev](https://osv.dev/)** — package+version → vulnerabilities, affected-range logic solved. Covers npm, PyPI, Maven, Go, crates.io, RubyGems, NuGet, Packagist, Pub, Hex.
- **FIRST EPSS API** — exploit probability per CVE.
- **CISA KEV feed** — known-exploited CVE list (cached 6h).

## Architecture

Single-module, MVVM, framework-free DI (`di/ServiceLocator.kt`) to stay simple and auditable for F-Droid.

```
data/remote   Retrofit interfaces + kotlinx.serialization models (OSV, EPSS, KEV)
data/local    Room watchlist (the only persisted state)
data/repository  VulnRepository — query → enrich → rank
domain/model  Ecosystem, Vulnerability, Tier
domain/ranking  CvssCalculator, RankingEngine
ui/           Compose: Feed / Scan / Watchlist + VulnCard
work/         WorkManager periodic refresh + local notification (no FCM)
```

No Firebase / Google Play Services / FCM — kept deliberately FOSS for F-Droid.

## Building

This machine has only JDK 27, which AGP/Gradle don't support yet. Build with JDK 17–21:

```fish
set -x JAVA_HOME /home/alex/.local/jdks/jdk-21.0.13.1+2
./gradlew assembleDebug
```

(Or `sudo pacman -S jdk21-openjdk` for a system JDK 21 and point `JAVA_HOME` at it.)

Install on a connected device: `./gradlew installDebug`.

## Roadmap

- [ ] **GitHub import as the filter source** — connect a GitHub account and auto-populate the
      watchlist from the user's repos. Use the dependency-graph SBOM endpoint
      (`GET /repos/{owner}/{repo}/dependency-graph/sbom`, SPDX) → map each SPDX package to an
      OSV `(ecosystem, name, version)` watch item. Keeps our own OSV+EPSS+KEV ranking as the
      differentiator rather than deferring to GitHub's own alerts. Auth: OAuth device-flow
      (fits a no-backend F-Droid app) or a fine-grained PAT; **auth method is an open decision.**
      Seam: add a `WatchSource` abstraction alongside the manual entry path.
- [ ] **Hybrid matching** — add NVD + CPE so products (nginx, Ubuntu, Docker, OS, hardware) are covered, not just packages.
- [ ] Watchlist-level "new since last seen" diffing in the UI (worker already tracks it).
- [ ] CVSS v4.0 scoring.
- [ ] Optional thin backend (ingest/normalise/rank server-side, push alerts) — migration path kept open.
- [ ] Choose a FOSS license (recommended: **GPL-3.0-or-later**) before any public/F-Droid release.
