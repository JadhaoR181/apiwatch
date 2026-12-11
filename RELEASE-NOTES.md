# APIWatch v1.0.0

First standalone release of the CLI-first API reliability toolkit. Download the archive matching your OS and CPU, verify its SHA-256 checksum, extract it, and run the included user-level installer. Each archive contains a Java 21 runtime.

## Features

- Instant GET/HEAD checks, status, latency, header and JSON scalar assertions.
- YAML monitoring-as-code, project environments, concurrent scheduled checks and live terminal dashboard.
- Persistent SQLite history, latest status, reliability reports, incident thresholds and recovery.
- Generic webhook notification queue with manual retry, JSON/CSV/HTML report exports.
- Conservative OpenAPI JSON import, environment comparisons and JSON structure baselines.
- Bearer tokens sourced from environment variables, configuration diagnostics and explicit retention cleanup.

## Supported release targets (subject to successful CI and manual verification)

Windows x64, Linux x64 (glibc), macOS Intel and Apple Silicon. Each archive is OS/CPU specific. Portable archives and user-level installers; not MSI, DEB, Homebrew, or notarized macOS packages. The tool is local-first; continuous monitoring stops when the process stops.

See docs/INSTALL.md for installation and examples/demo.yml for an optional local demo. Review configuration before execution; use HTTPS for remote authenticated endpoints. Generic webhook retries are manual and at-least-once. No multi-tenant/cloud service is included.
