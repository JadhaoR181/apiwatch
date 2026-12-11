<div align="center">

# APIWatch

**Know when your APIs fail. Understand what changed. Ship with confidence.**

A local-first API reliability toolkit for developers, built with Java 21 and Spring Boot.
Monitor endpoints, validate responses, track incidents and automate deployment health checks — directly from your terminal.

[Download releases](https://github.com/JadhaoR181/apiwatch/releases) · [Installation](docs/INSTALL.md) · [CLI reference](docs/CLI-REFERENCE.md) · [Security](SECURITY.md)

</div>

---

## Why APIWatch?

An HTTP `200 OK` does not always mean an API is healthy. A response can contain incorrect data, take too long, or change its structure unexpectedly. APIWatch checks the behavior you expect, not just whether a server responds.

Use it to:

- **Validate APIs during development** with status, latency, header and JSON field assertions.
- **Monitor deployed services continuously** from your machine or an always-on host, with a live terminal dashboard.
- **Investigate failures** using persisted check history, incident timelines and reliability reports.
- **Catch regressions before promotion** by running the same YAML-defined checks in CI/CD.

No cloud account or external database server is required. Your monitoring configuration and history stay local unless you configure a webhook to send incident metadata to an external receiver.

## Features

| Capability | What it does |
| --- | --- |
| API checks | GET and HEAD, timeouts, HTTP status, latency, headers and JSON scalar assertions |
| Monitoring as code | YAML configurations, named monitors and environment-specific base URLs |
| Continuous monitoring | Concurrent scheduled checks with per-monitor intervals and an animated terminal dashboard |
| History and analytics | Local SQLite storage, latest health, check success rate, average and P95 HTTP latency |
| Incident management | Configurable consecutive failure and recovery thresholds, persistent state |
| Notifications | Generic JSON webhooks, persistent delivery queue and manual retry |
| Reports | Text, JSON, CSV and standalone HTML aggregate reports |
| Developer integrations | OpenAPI JSON import, environment comparison and JSON structural drift detection |
| Operational controls | Environment-variable bearer tokens, diagnostics and explicit history cleanup |

## Install

Get the archive matching your operating system and CPU from [GitHub Releases](https://github.com/JadhaoR181/apiwatch/releases), when available. Download its matching `.sha256` file and follow the [installation guide](docs/INSTALL.md) to verify and install it.

| Platform | v1.0.0 distribution target |
| --- | --- |
| Windows x64 | `apiwatch-1.0.0-windows-x64.zip` |
| Linux x64 (glibc) | `apiwatch-1.0.0-linux-x64.tar.gz` |
| macOS Intel | `apiwatch-1.0.0-macos-x64.tar.gz` |
| macOS Apple Silicon | `apiwatch-1.0.0-macos-arm64.tar.gz` |

The portable distributions bundle Java 21 and include user-level installers. End users do not need Maven, Python or a separate Java installation. The optional demo fixture requires Python 3. Installers are unsigned; macOS packages are not notarized. See the release for verified assets and platform compatibility.

```sh
apiwatch --version
apiwatch --help
```

If release assets are not yet available, see [Build from source](#build-from-source).

## Quick start

### 1. Run an instant check

```sh
apiwatch check https://example.com --expect-status 200 --timeout 10
```

For a JSON health endpoint you own or are authorized to monitor, replace the URL below with your actual endpoint:

```sh
apiwatch check https://api.example.com/health --expect-status 200 --timeout 5 --max-latency 1000 --expect-json 'status=UP'
```

Use `--format json` for machine-readable output. For HEAD requests, use `--method HEAD` without JSON body assertions.

### 2. Configure a project

Run `apiwatch init` from your application's project directory. It creates an example `apiwatch.yml` without overwriting an existing file. Replace the generated example with a configuration for your authorized endpoints.

```yaml
project: my-service

default-environment: local

environments:
  local:
    base-url: http://127.0.0.1:8765
  staging:
    base-url: https://staging.example.com

monitors:
  - name: health
    path: /health
    method: GET
    interval: 30s
    timeout: 5s
    expect:
      status: 200
      max-latency: 1000ms
      json:
        status: UP

incidents:
  failure-threshold: 3
  recovery-threshold: 2
```

The local configuration above works with the [optional demo](#try-the-local-demo); the staging URL is a placeholder. Keep configuration in version control if it contains no secrets. Use a relative `path` to switch origins between environments, or an absolute `url` for an endpoint that stays the same.

### 3. Validate and monitor

```sh
apiwatch validate
apiwatch monitor list
apiwatch run
apiwatch start --ui dashboard
```

`run` checks enabled monitors once. `start` checks them repeatedly, using the configured intervals. Press `Ctrl+C` to stop. Use `--ui auto` for automatic terminal detection, or `--ui plain` for redirected logs and CI.

## Live terminal dashboard

The animated display refreshes in place, shows recent outcomes, and surfaces incident and notification events as checks run.

```text
 APIWATCH  v1.0.0  / LIVE
 demo-api / local
 Elapsed 42s | Workers 4 | Checks 48
 UP 3   FAILED 1   WAITING 0
 ----------------------------------------------------------------------------
 MONITOR                LAST CHECK           HTTP    LATENCY   RECENT
 health                 PASSED                200      12 ms ++++++++
 flaky                  STATUS_MISMATCH       503       8 ms +++++---
 drift-demo             PASSED                200       6 ms ++++++++
 private-api            PASSED                200      15 ms ++++++++
 ----------------------------------------------------------------------------
 Session: 45 passed | 3 failed | 0 interrupted
 Page 1/1 | Latest events
 INCIDENT OPENED | ID 1 | flaky
 Notification 1 delivered.
 ----------------------------------------------------------------------------
 Ctrl+C to stop | SQLite history persists
```

*Illustrative text preview, not a captured screenshot. Actual values depend on your checks. A compatible ANSI terminal of at least 76 columns by 24 rows is recommended.*

## Investigate and report

```sh
apiwatch status
apiwatch history --monitor health --last 24h --limit 20
apiwatch incidents list --status open
apiwatch incidents show 1
apiwatch report --last 24h
apiwatch report --last 24h --format html > report.html
```

Use an actual incident ID from the listing. The default incident policy opens an incident after three consecutive failures and resolves it after two consecutive passes. Incident state survives restarts.

The history database is stored beside the configuration as `apiwatch.yml.apiwatch.sqlite3` (or `<config filename>.apiwatch.sqlite3`). `run` and `start` record completed checks; instant `check` is stateless. Check success rate is a sampled measurement, not exact service uptime.

## Developer workflows

### Deployment health checks

Run this command after deploying to a configured staging environment:

```sh
apiwatch run --env staging --config apiwatch.yml
```

A failed check returns a nonzero exit code, allowing a CI pipeline to block promotion. See the [example CI step](examples/ci-example.yml).

### Compare environments and detect response drift

```sh
apiwatch compare --monitor health --from local --to staging
apiwatch drift capture --monitor health
apiwatch drift check --monitor health
```

Comparison executes one check in each environment. Drift detection uses a saved JSON structural fingerprint to identify changes such as missing fields or changed value types. It does not compare scalar values or perform full JSON Schema validation. Capture baselines only from reviewed responses; normal assertions should still be executed with `run`.

### Import an OpenAPI specification

```sh
apiwatch import openapi ./openapi.json --base-url https://api.example.com --project my-api --config imported.yml
apiwatch validate --config imported.yml
apiwatch monitor list --config imported.yml
```

The importer supports a conservative subset of local OpenAPI 3 JSON specifications. It generates disabled GET monitors so you can review paths, expectations and permissions before enabling them.

### Monitor authenticated endpoints and send alerts

For an authenticated monitor, use `bearer-token-env: MY_API_TOKEN` in its YAML definition, and supply that variable securely through your environment or CI secret store. Use HTTPS for remote authenticated requests.

To receive incident and recovery notifications, add the following at the top level of your configuration and set `APIWATCH_WEBHOOK_URL` to a trusted generic JSON webhook receiver:

```yaml
notifications:
  webhook-env: APIWATCH_WEBHOOK_URL
```

```sh
apiwatch notify pending
apiwatch notify flush
```

Retries are manual and delivery is at-least-once. Stop monitoring before manually flushing the queue. Read [Security](SECURITY.md) and the [CLI reference](docs/CLI-REFERENCE.md) before configuring credentials or webhooks.

## Try the local demo

The [examples directory](examples/) contains a deterministic fixture with healthy, failing, protected and structurally changing endpoints. From a source checkout or extracted distribution, start the server in one terminal:

```sh
python examples/local_fixture.py
```

In another terminal, with APIWatch on PATH, run the following from the same directory (PowerShell):

```powershell
$env:APIWATCH_WEBHOOK_URL = 'http://127.0.0.1:8765/webhook'
$env:APIWATCH_DEMO_TOKEN = 'apiwatch-demo-token'
apiwatch doctor --config examples/demo.yml
apiwatch start --config examples/demo.yml --ui dashboard --interval 1s
```

On Linux/macOS, use `export APIWATCH_WEBHOOK_URL=http://127.0.0.1:8765/webhook` and `export APIWATCH_DEMO_TOKEN=apiwatch-demo-token` instead of the PowerShell assignments.

Create `examples/fixture-down.flag` from a third terminal to simulate HTTP 503 on the `flaky` monitor. Remove the flag to restore it. Watch the incident open after three failures and resolve after two successful checks. Stop the dashboard and the fixture with `Ctrl+C` when finished. These are demo-only credentials and endpoints.

## Command reference

| Command | Purpose |
| --- | --- |
| `check <url>` | Perform an instant check |
| `init`, `validate` | Create or validate configuration |
| `monitor add`, `monitor list`, `monitor remove` | Manage saved monitor definitions |
| `run`, `start` | Run once or monitor continuously |
| `status`, `history`, `report` | Inspect stored results and analytics |
| `incidents list`, `incidents show` | Investigate failures and recoveries |
| `notify pending`, `notify flush` | Inspect or retry queued webhook events |
| `compare` | Compare two configured environments |
| `drift capture`, `drift check` | Capture or verify JSON structure |
| `import openapi` | Generate draft monitor configuration |
| `doctor`, `prune` | Diagnose configuration and manage history retention |

Default configuration: `apiwatch.yml` in the current directory. Use `--config` to select another file. See the [complete CLI reference](docs/CLI-REFERENCE.md) for options, limits and examples.

| Exit code | Meaning |
| --- | --- |
| `0` | Success |
| `1` | Check or operation failed (including drift or notification delivery failure) |
| `2` | Invalid input, configuration or operational error |
| `3` | Interrupted (OS-level signal exit codes may differ) |

## Architecture

```mermaid
flowchart TD
    CLI[CLI and terminal dashboard] --> CFG[YAML configuration]
    CLI --> ENG[Monitoring service]
    CFG --> SCH[Bounded scheduler]
    SCH --> ENG
    ENG --> HTTP[Java HttpClient]
    HTTP --> API[Target API]
    ENG --> VAL[Response assertions]
    VAL --> RES[Structured check result]
    RES --> CLI
    RES --> DB[(SQLite history and incident state)]
    DB --> REP[Status and reports]
    DB --> OUT[Persistent notification queue]
    OUT --> WEB[Generic webhook receiver]
```

The diagram describes the logical flow for configured monitoring. Instant checks, comparisons and drift checks have distinct persistence behavior; see the reference.

**Stack:** Java 21, Spring Boot 4.0.10, Java HttpClient, Jackson, SnakeYAML, SQLite JDBC, Maven, JUnit, Mockito and GitHub Actions.

## Build from source

Requires a Java 21 JDK. Python 3 is needed only for the optional fixture and release packaging scripts.

```sh
git clone https://github.com/JadhaoR181/apiwatch.git
cd apiwatch
```

Windows:

```powershell
.\mvnw.cmd clean verify
java --enable-native-access=ALL-UNNAMED -jar .\target\apiwatch-1.0.0.jar --help
```

Linux/macOS:

```sh
bash ./mvnw clean verify
java --enable-native-access=ALL-UNNAMED -jar target/apiwatch-1.0.0.jar --help
```

Use the native-access flag only for trusted builds. For bundled runtime packaging and release verification, see the [maintainer runbook](docs/RELEASE.md).

## Scope and limitations

- APIWatch is a trusted, local-first CLI, not a multi-tenant or hosted monitoring service. It can reach private network endpoints.
- Continuous monitoring needs a running process. There is no installed background daemon or live configuration reload.
- GET response processing is bounded to 256 KiB; compressed content is not decompressed. HEAD checks cannot validate JSON bodies.
- JSON assertions compare scalar text; drift compares structure, not values. Environment comparison is a single observation, not a benchmark.
- Webhook delivery is generic, with manual retries. No native Slack, Discord or email adapter is included.
- A cooperative local writer lock is not a distributed lock. Use one writer per database and back up history with writers stopped.

## Contributing and security

Have a feature idea or a reproducible bug? Use [GitHub Issues](https://github.com/JadhaoR181/apiwatch/issues) where available. Include your APIWatch version, OS, redacted configuration and relevant error output. Do not include credentials or private response data.

For vulnerabilities, follow the private reporting guidance in [SECURITY.md](SECURITY.md), not a public issue.

## Release history and license

See [CHANGELOG.md](CHANGELOG.md) and [GitHub Releases](https://github.com/JadhaoR181/apiwatch/releases) for changes and distribution status. Check the repository's license and applicable third-party notices before redistributing the source or packages; no open-source license is implied by repository visibility alone.

---

Built by [Ravindra Jadhav](https://github.com/JadhaoR181) for developers who care about API reliability.
