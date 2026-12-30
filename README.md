<div align="center">

# recve

### The CVE feed that only shows you what actually matters.

Pick the tech you actually use — packages, libraries, frameworks, tools, operating systems —
and get a single, ranked view of the vulnerabilities that threaten *your* stack, with the noise
stripped out.

[![CI](https://github.com/alex-poor/recve/actions/workflows/ci.yml/badge.svg)](https://github.com/alex-poor/recve/actions/workflows/ci.yml)
[![License: GPL v3](https://img.shields.io/badge/license-GPL--3.0-blue.svg)](LICENSE)
![Platform](https://img.shields.io/badge/platform-Android-3DDC84.svg)
![Kotlin](https://img.shields.io/badge/Kotlin-2.0-7F52FF.svg)
![Jetpack Compose](https://img.shields.io/badge/UI-Jetpack%20Compose-4285F4.svg)
![minSdk](https://img.shields.io/badge/minSdk-26-informational.svg)
![Status](https://img.shields.io/badge/status-pre--release-orange.svg)

</div>

---

## Why recve?

A new CVE drops every few minutes. Almost none of them affect you. The ones that do are buried
under thousands that don't — and a raw CVSS score of 9.8 tells you nothing about whether anyone
is *actually* exploiting it.

**recve answers one question: _of everything disclosed, what should I care about right now?_**

- 🎯 **Scoped to your stack.** Track packages (npm, PyPI, Maven, Go, crates.io, …) *and* products
  (nginx, OpenSSL, Ubuntu, Docker, hardware). Version-aware — "affects your 3.5.7", not "there exists a CVE".
- 🔥 **Ranked by real-world risk, not just severity.** Confirmed exploitation (CISA KEV) and exploit
  probability (FIRST EPSS) outweigh raw CVSS. The thing being exploited *today* floats to the top.
- 🐙 **Import your whole stack from GitHub.** One tap reads your repos' dependency graphs and builds
  your watchlist for you.
- 🔔 **Tells you when it changes.** Background checks raise a notification when something newly
  critical shows up — no account, no server, no tracking.
- 🆓 **Free, open source, and private.** Everything runs on-device. No Firebase, no Play Services,
  no analytics. Built to pass F-Droid's inclusion criteria.

> **Status:** early pre-release (v0.1). Core loop works end-to-end; see the [roadmap](#roadmap).

## How "importance" is calculated

Every CVE is scored 0–100 from three authoritative signals, then bucketed into a tier:

| Signal | Source | What it tells you | Weight |
|-------|--------|-------------------|-------:|
| **CISA KEV** | [CISA catalogue](https://www.cisa.gov/known-exploited-vulnerabilities-catalog) | It is being exploited **right now** | +15 → forces CRITICAL |
| **EPSS** | [FIRST.org](https://www.first.org/epss/) | Probability of exploitation in 30 days | 40 |
| **CVSS base** | CVSS v3.x vector, scored on-device | Technical severity | 45 |

The weighting is deliberate: a 7.5 that's actively exploited should outrank a 9.8 that nobody has
ever touched. Logic lives in [`RankingEngine`](app/src/main/java/com/recve/app/domain/ranking/RankingEngine.kt)
and [`CvssCalculator`](app/src/main/java/com/recve/app/domain/ranking/CvssCalculator.kt) (both unit-tested).

## Data sources

| Source | Role |
|--------|------|
| [**OSV.dev**](https://osv.dev/) | Open-source package → vulnerabilities, with version-range matching solved |
| [**NVD 2.0**](https://nvd.nist.gov/developers) | Products/tools/OS via CPE (what OSV doesn't cover) |
| [**FIRST EPSS**](https://www.first.org/epss/) | Daily exploit-probability score per CVE |
| [**CISA KEV**](https://www.cisa.gov/known-exploited-vulnerabilities-catalog) | Authoritative "exploited in the wild" list |

## Screens

- **Scan** — pick a package *or* search for a product/version, see its ranked CVEs, add it to your watchlist.
- **Feed** — every important CVE across everything you track, highest-risk first.
- **Watching** — your tracked stack; import from GitHub here.

<div align="center">
<img src="docs/screenshots/scan-ranked.png" alt="recve scanning lodash 4.17.11 — CVEs ranked by importance" width="320">
</div>

> A live scan of `lodash@4.17.11`. Notice CVE-2021-23337 (score 41) ranks **above** CVE-2026-4800
> (38) even though its CVSS is *lower* (7.2 vs 8.1) — because its EPSS exploit probability is much
> higher (20.6% vs 3.0%). That's the whole point: importance, not raw severity.

## Build it

Requirements: Android SDK, and a **JDK 17–21** to launch Gradle (JDK 24+ is not yet supported by AGP).

```bash
git clone https://github.com/alex-poor/recve.git
cd recve
./gradlew assembleDebug        # or: ./gradlew installDebug  (device attached)
```

Two optional, **non-secret** build inputs (set in `~/.gradle/gradle.properties`):

```properties
# Enables GitHub import (register an OAuth App with "Enable Device Flow" ticked)
GITHUB_CLIENT_ID=Iv1.xxxxxxxxxxxx
# Raises the NVD rate limit from 5 to 50 requests / 30s
NVD_API_KEY=xxxxxxxx-xxxx-xxxx-xxxx-xxxxxxxxxxxx
```

The app works without either — GitHub import simply shows a "not configured" message.

## Architecture

Single module, MVVM, framework-free DI — intentionally simple and auditable for a security tool.

```
data/remote    Retrofit + kotlinx.serialization clients: OSV, NVD, EPSS, CISA KEV, GitHub
data/local     Room watchlist (the only persisted state)
data/repository VulnRepository (query → enrich → rank), GitHub import, purl/CPE parsers
domain         Ecosystem, Vulnerability, Tier; CvssCalculator, RankingEngine
ui             Compose: Feed / Scan / Watching + GitHub import
work           WorkManager periodic refresh + local notifications (no FCM)
```

## Roadmap

- [x] OSV package matching, EPSS + KEV ranking
- [x] GitHub dependency-graph import (device-flow OAuth)
- [x] Hybrid NVD/CPE product matching
- [x] Encrypt the GitHub token at rest (AES-256-GCM, AndroidKeyStore)
- [ ] CVSS v4.0 scoring
- [ ] "New since last seen" diffing surfaced in the Feed
- [ ] F-Droid submission
- [ ] Optional self-hostable backend (server-side ingest/rank + push)

## Contributing

Issues and PRs welcome — see [CONTRIBUTING.md](CONTRIBUTING.md). Security reports: [SECURITY.md](SECURITY.md).

## License

[GPL-3.0-or-later](LICENSE). recve aggregates public data from NVD, OSV, FIRST and CISA; it is not
affiliated with any of them and provides no warranty. Always verify against the upstream advisory
before acting.
