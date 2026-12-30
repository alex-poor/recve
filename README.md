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
- **[NVD 2.0](https://nvd.nist.gov/developers)** — products/tools (nginx, OpenSSL, Ubuntu, Docker, OS, hardware) via CPE. Scan tab has a Package/Product toggle; products are searched in the CPE dictionary then matched by `cpeName`. An optional `NVD_API_KEY` (gradle property) raises the rate limit from 5 to 50 req/30s.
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

## GitHub import (device-flow)

Connect a GitHub account (Watchlist → **Import from GitHub**) to auto-populate the watchlist
from your repos' dependency graphs:

1. Device-flow OAuth — no client secret on device. You enter a code at `github.com/login/device`.
2. The app lists your repos; you pick which to import.
3. For each, it reads `GET /repos/{owner}/{repo}/dependency-graph/sbom` (SPDX), maps each
   package's purl → an OSV `(ecosystem, name, version)` watch item, de-dupes, and inserts.

Your own OSV + EPSS + KEV ranking then runs over the imported stack.

**Setup (one-time):** register a GitHub **OAuth App** (Settings → Developer settings → OAuth Apps)
with *Enable Device Flow* ticked, then build with the client id (it is not a secret):

```fish
# ~/.gradle/gradle.properties  (or the project gradle.properties)
echo 'GITHUB_CLIENT_ID=Iv1.xxxxxxxxxxxx' >> ~/.gradle/gradle.properties
```

Requested scope is `repo read:org` (needed to read private-repo dependency graphs). Without a
client id the import screen shows a "not configured" message; the rest of the app is unaffected.

Token storage is app-private SharedPreferences for v0.1 — see roadmap for encrypt-at-rest.

## Building

This machine has only JDK 27, which AGP/Gradle don't support yet. Build with JDK 17–21:

```fish
set -x JAVA_HOME /home/alex/.local/jdks/jdk-21.0.13.1+2
./gradlew assembleDebug
```

(Or `sudo pacman -S jdk21-openjdk` for a system JDK 21 and point `JAVA_HOME` at it.)

Install on a connected device: `./gradlew installDebug`.

## Roadmap

- [x] **GitHub import as the filter source** — device-flow OAuth + dependency-graph SBOM → watchlist. See above.
- [ ] Encrypt the GitHub token at rest (EncryptedSharedPreferences / Keystore).
- [x] **Hybrid matching** — NVD + CPE for products (nginx, Ubuntu, Docker, OS, hardware), alongside OSV packages. See the Package/Product toggle in the Scan tab.
- [ ] Watchlist-level "new since last seen" diffing in the UI (worker already tracks it).
- [ ] CVSS v4.0 scoring.
- [ ] Optional thin backend (ingest/normalise/rank server-side, push alerts) — migration path kept open.
- [ ] Choose a FOSS license (recommended: **GPL-3.0-or-later**) before any public/F-Droid release.
