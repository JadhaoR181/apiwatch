# Security Policy

## Reporting a vulnerability

Please report suspected security vulnerabilities privately. Do not open a public GitHub issue containing an exploit, credentials, private endpoints, customer data or other sensitive details.

If private vulnerability reporting is enabled, use the repository's [Security advisories page](https://github.com/JadhaoR181/apiwatch/security/advisories) and select **Report a vulnerability**. If that option is unavailable, contact the maintainer through an established private channel, or request a private reporting method without disclosing the vulnerability publicly.

Include, where possible:

- APIWatch version, operating system and Java runtime version.
- A concise description of the affected command or component and its impact.
- Minimal reproduction steps using a test endpoint you control.
- Sanitized logs or configuration, with all secrets and private data removed.

The maintainer should acknowledge and triage reports, coordinate a fix where appropriate, and agree on responsible disclosure. No guaranteed response time or paid bounty is currently offered by this policy.

## Version policy

The intended maintenance target is the latest published stable APIWatch release in the v1.x line. Development snapshots and older releases are not guaranteed security fixes. Check [GitHub Releases](https://github.com/JadhaoR181/apiwatch/releases) for available updates. This policy does not establish a fixed support period or certify that a release is vulnerability-free.

## Trust model and safe operation

APIWatch is a trusted local CLI, not a public URL-fetching service. It can access private and loopback endpoints. Run it only against services you own or are authorized to monitor.

- Review YAML, imported OpenAPI definitions, target URLs and webhook destinations before running checks. Never run an untrusted configuration with your credentials available.
- Keep bearer tokens and webhook URLs in named environment variables or a trusted secret manager. Do not put secrets in URLs, CLI values, assertions or committed YAML. Environment variables are not an encrypted vault.
- Remote authenticated monitoring requires HTTPS; literal `http://127.0.0.1` is allowed for local testing. TLS validation is not intentionally bypassed and redirects are disabled.
- Treat local databases, reports, configuration and terminal logs as sensitive. Avoid sharing or committing them without review. Back up databases with all writers stopped and keep SQLite sidecars together.
- Webhook notifications may send project, environment, monitor and incident metadata to a configured receiver. Review that destination and use HTTPS for remote receivers. Delivery is at-least-once; deduplicate events where necessary.

Do not expose this CLI directly to untrusted users or wrap it in a public service without a separate security design covering SSRF, egress restrictions, tenant isolation, authorization, quotas and abuse protection.

## Distribution and dependencies

Download packages and matching SHA-256 checksums from the trusted maintainer's [GitHub Releases](https://github.com/JadhaoR181/apiwatch/releases). Verify the checksum before extraction, inspect installers, and run only trusted builds. Checksums verify integrity against a trusted checksum file; they do not authenticate the publisher on their own.

Portable installers are unsigned, and macOS packages are not notarized. Do not disable operating-system security controls to run an untrusted archive. Distributions bundle a Java 21 runtime, so security updates to Java require rebuilding and reinstalling the appropriate package as well as updating affected Java dependencies.

For maintainers, review the effective runtime dependency inventory, upstream advisories, supported dependency versions, CI results, Java runtime patch level and applicable third-party license/redistribution requirements before publishing. Keep required notices with the distribution. See [the release runbook](docs/RELEASE.md).

The project includes protective controls and regression tests, but this is not a claim of an independent security audit, penetration test or production certification.
