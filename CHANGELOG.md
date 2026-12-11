# Changelog

Notable changes to APIWatch are recorded here. This history describes development milestones and the v1.0.0 release content; it does not establish publication dates or claim that every snapshot was publicly distributed.

## [1.0.0]

### Added
- Portable Java 21 runtime distributions and user-level install scripts for Windows x64, Linux x64 and macOS x64/arm64.
- Standalone `apiwatch` launcher, release packaging and installation smoke tests.
- GitHub release automation with SHA-256 checksums and draft release creation after successful package verification.
- Installation documentation, release runbook and optional local demo.

### Changed
- Maven project version and CLI version metadata use `1.0.0` instead of the development snapshot suffix.
- Spring Boot parent updated from 4.0.0 to 4.0.10.

## 0.11.0 — Stabilization

- Animated ANSI terminal dashboard with automatic and plain-text modes.
- Environment-variable bearer tokens, `doctor`, explicit history pruning and local writer lock.
- Java 21 cross-platform CI, dependency update configuration, explicit Mockito agent setup and line-ending normalization.

## 0.10.0 — Developer integrations

- Conservative OpenAPI 3 JSON import with disabled monitor drafts.
- Environment comparison and persisted JSON structural fingerprints for drift detection.
- CI/CD usage example.

## 0.9.0 — Notifications and reports

- Persistent generic webhook notification queue for incident opening and recovery.
- Manual notification retry and JSON, CSV and HTML report exports.

## 0.8.0 — Incident management

- Configurable consecutive failure and recovery thresholds, persistent incident state and incident inspection commands.

## 0.7.0 — History and analytics

- SQLite check history, latest monitor status, sampled check success rate and average/P95 HTTP latency reports.

## 0.6.0 — Continuous monitoring

- Bounded concurrent scheduling, per-monitor fixed-delay intervals, finite cycles and graceful shutdown handling.

## 0.5.0 — Configuration management

- YAML monitoring projects, named environments, monitor management, configuration validation and one-shot batch checks.

## 0.4.0 — Advanced CLI

- GET/HEAD selection, JSON output, command parsing, command-specific help and Maven-derived version metadata.

## 0.3.0 — Response validation

- Configurable expected status, timeout, latency, header and JSON scalar assertions.
- Bounded response bodies and full HTTP exchange timing.

## 0.2.0 — HTTP monitoring

- Single-request HTTP GET engine, response classification, timeout and network failure handling.

## 0.1.0 — CLI foundation

- Spring Boot command-line application, help and version output, and URL input validation.

[1.0.0]: https://github.com/JadhaoR181/apiwatch/releases/tag/v1.0.0
