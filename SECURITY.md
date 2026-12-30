# Security Policy

recve is a vulnerability-awareness tool, so we take its own security seriously.

## Reporting a vulnerability

Please **do not** open a public issue for a security problem in recve itself.

Instead, use GitHub's [private vulnerability reporting](https://github.com/alex-poor/recve/security/advisories/new)
(Security → Report a vulnerability). We'll acknowledge within a few days.

## Scope

In scope:
- The app's handling of the GitHub OAuth token and any stored data.
- Request construction / data leakage to the upstream APIs.
- Parsing of untrusted API responses (purl, CPE, SBOM, CVE JSON).

Out of scope:
- Vulnerabilities in the upstream data itself (report those to NVD/OSV/the vendor).
- Issues requiring a rooted device or a malicious local app with elevated privileges.

## Note on data

recve only talks to OSV, NVD, FIRST, CISA and (if you connect it) GitHub. It sends no telemetry and
has no backend. The GitHub token is encrypted at rest with an AES-256-GCM key in the AndroidKeyStore
(hardware-backed where available); the key never leaves the Keystore.
