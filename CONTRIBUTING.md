# Contributing to recve

Thanks for your interest! recve is early and there's lots to do.

## Ground rules

- **Build with JDK 17–21** (AGP doesn't support newer yet). See the README.
- Keep it **FOSS and on-device** — no proprietary SDKs (Firebase/Play Services/FCM), no analytics,
  no network calls beyond the declared data sources. This is a hard requirement for F-Droid.
- Run `./gradlew testDebugUnitTest` before opening a PR; add tests for new parsing/ranking logic.
- Conventional Commits (`feat:`, `fix:`, `docs:`, `test:`, `refactor:`, `chore:`).

## Good first issues

- A new OSV ecosystem or purl type in [`Purl`](app/src/main/java/com/recve/app/data/repository/Purl.kt).
- CVSS v4.0 support in [`CvssCalculator`](app/src/main/java/com/recve/app/domain/ranking/CvssCalculator.kt)
  (bring reference vectors).
- UI/UX polish on the Feed and Scan screens.

## How it fits together

See the Architecture section of the README. The core flow is
`VulnRepository: query (OSV/NVD) → enrich (EPSS + KEV) → rank`.

## Reporting bugs

Open an issue with the ecosystem/product, version, and what you expected vs saw. For anything
security-sensitive, follow [SECURITY.md](SECURITY.md) instead.
