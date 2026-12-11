# APIWatch v1.0.0 — First standalone CLI release

APIWatch brings API validation, continuous monitoring, failure investigation and deployment health checks into one local-first developer toolkit.

## Highlights

- **Standalone CLI:** install at user level and run `apiwatch` directly. Portable distributions include a Java 21 runtime.
- **Live terminal dashboard:** animated status, latest HTTP results, latency, recent outcomes and incident events.
- **Monitoring as code:** YAML project configurations, multiple environments, saved monitors, GET/HEAD checks and configurable assertions.
- **Persistent reliability data:** SQLite check history, latest status, average/P95 latency, sampled check success rate and incident recovery tracking.
- **Incident notifications and reports:** generic JSON webhooks with a persistent queue and manual retry; text, JSON, CSV and HTML reports.
- **Developer integrations:** conservative OpenAPI JSON import, environment comparisons and JSON structural drift detection.
- **Operational controls:** environment-variable bearer tokens, configuration diagnostics, bounded response handling, cooperative writer locking and explicit retention cleanup.

## Installation

Choose the appropriate archive and its matching SHA-256 checksum from this release's assets, when published.

| Platform | Archive |
| --- | --- |
| Windows x64 | `apiwatch-1.0.0-windows-x64.zip` |
| Linux x64 (glibc) | `apiwatch-1.0.0-linux-x64.tar.gz` |
| macOS Intel | `apiwatch-1.0.0-macos-x64.tar.gz` |
| macOS Apple Silicon | `apiwatch-1.0.0-macos-arm64.tar.gz` |

Verify the checksum, extract the archive and follow the bundled `docs/INSTALL.md`. No separate Java, Maven or Python installation is required for normal CLI usage. Only rely on release assets that have actually passed the maintainer's verification.

## Quick start

```sh
apiwatch --version
apiwatch check https://example.com
apiwatch init
# Edit apiwatch.yml for your authorized endpoints before running.
apiwatch validate
apiwatch run
apiwatch start --ui dashboard
```

Stop continuous monitoring with `Ctrl+C`. For automated runs, use `run` or `start --ui plain` with finite `--cycles` as appropriate.

## Upgrading from development snapshots

Stop all monitoring processes, back up your YAML and SQLite database (including any sidecars), and install the verified distribution. Existing configuration and history are intended to remain usable; migrations are forward-only. Do not open an upgraded database with an older snapshot. Re-run `doctor` and `validate`, then verify your saved monitors before restarting continuous monitoring.

## Known limitations

- Local-first CLI only; no hosted service, multi-tenant access or automatic background daemon.
- Continuous monitoring requires a running process; config edits require a restart.
- GET responses are capped at 256 KiB; compressed content is not decompressed.
- OpenAPI imports cover a restricted subset of static GET operations and are disabled until reviewed.
- Drift detection checks structural fingerprints, not complete JSON Schema contracts or scalar values.
- Webhook retries are manual and delivery is at-least-once; native email, Slack and Discord integrations are not included.
- Portable installers are unsigned and macOS builds are not notarized. Linux x64 targets glibc, not Alpine/musl.

## Documentation and feedback

- [Project README](https://github.com/JadhaoR181/apiwatch)
- [Installation guide](https://github.com/JadhaoR181/apiwatch/blob/v1.0.0/docs/INSTALL.md)
- [CLI reference](https://github.com/JadhaoR181/apiwatch/blob/v1.0.0/docs/CLI-REFERENCE.md)
- [Security policy](https://github.com/JadhaoR181/apiwatch/blob/v1.0.0/SECURITY.md)
- [Issue tracker](https://github.com/JadhaoR181/apiwatch/issues)

The versioned documentation links resolve after the corresponding tag exists. Do not post security vulnerabilities, credentials or sensitive logs in public issues.

Thanks for trying APIWatch. Feedback from real monitoring workflows is especially welcome.
