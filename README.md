# APIWatch v1.0.0 — API Reliability Toolkit

A local CLI-first API monitoring engine built with Java 21 and Spring Boot 4.0.10.

## Install and get started

Download the matching OS/architecture archive from the reviewed GitHub release, verify its SHA-256 checksum, extract it, and run the included installer. A Java 21 runtime is included; Maven and Python are not needed by end users. See [installation](docs/INSTALL.md) and [release verification](docs/RELEASE.md).

```sh
apiwatch --version
apiwatch init
# Edit apiwatch.yml to point to your actual, authorized endpoints.
apiwatch validate
apiwatch run
apiwatch start --ui auto
```

Use `--ui dashboard` for the live display in a compatible terminal or `--ui plain` for logs. Continuous monitoring requires a running process. The bundled configuration is a local example, not a real production service. See `examples/` for a deterministic optional Python fixture.

## Build

```powershell
.\mvnw.cmd clean verify
java -jar .\target\apiwatch-1.0.0.jar --help
```

## Check

```powershell
java -jar .\target\apiwatch-1.0.0.jar check http://127.0.0.1:8765/health --expect-status 200 --timeout 5 --max-latency 1000 --expect-header 'Content-Type=application/json' --expect-json '/status=UP'
```

Default status 200 and timeout 10 seconds. Header names are case-insensitive, expected values match exactly; JSON assertions compare scalar text, not JSON types. JSON Pointer supports nested fields and arrays, with a top-level key shorthand. Repeated header and JSON options are supported, up to 32 additional assertions. All assertions must pass. GET responses are capped at 256 KiB; compressed content is not decompressed. Timeout includes body transfer. Full response bodies and header values are not printed; URL query strings are redacted. Avoid secrets in URLs, arguments or command history.

Sprint 0.4 adds `--method GET|HEAD`, `--format text|json`, `check --help`, dedicated parser and formatter, and Maven-filtered version metadata. HEAD cannot be combined with JSON assertions. JSON output contains only whitelisted fields; usage errors remain text on stderr.

## Exit codes

0 success, 1 check failed, 2 invalid input, 3 interrupted.

## Project configuration

Run `init --config demo.yml` (refuses to overwrite), edit the generated YAML, then `validate --config demo.yml` and `monitor list --config demo.yml`. `run --config demo.yml` executes enabled monitors once and exits nonzero if any fail. Use `--env NAME` to select an environment, and `--monitor NAME` to select one enabled monitor. The default path is `apiwatch.yml` in the current directory.

```yaml
project: example-api
default-environment: local
environments:
  local:
    base-url: http://127.0.0.1:8765
  staging:
    base-url: https://example.com
monitors:
  - name: health
    path: /health
    method: GET
    enabled: true
    interval: 5s
    timeout: 5s
    expect:
      status: 200
      max-latency: 2000ms
      headers:
        Content-Type: application/json
      json:
        status: UP
        /data/ready: true
```

`url` is an absolute URL and applies unchanged to all environments; `path` is resolved against the selected environment origin. Specify exactly one. Quote strings resembling YAML booleans, dates or numbers when they are intended as strings. JSON expectations compare scalar text; header values must be quoted strings if ambiguous. Defaults: GET, enabled, 60s interval, 10s timeout, status 200. Limits: 100 monitors, 20 environments, 32 extra assertions per monitor, 256 KiB config, intervals 1–86400s. Unknown fields, invalid URLs and duplicate monitor names are rejected. The trusted local YAML is parsed with SnakeYAML SafeConstructor and limits; bearer credentials use a named environment variable; general environment variable expansion is not supported. Do not put secrets in the YAML or URLs.

`monitor add NAME --path /health --interval 10s --config demo.yml` or `--url URL` creates a basic GET monitor. `monitor remove NAME --config demo.yml` deletes a definition. These commands atomically replace the configuration on supporting file systems, normalize formatting and discard comments. Edit the YAML manually if comments matter; use one writer at a time. Use `enabled: false` to disable a monitor. `validate` and `monitor list` do not send HTTP requests.

## Continuous monitoring

`start --config demo.yml` runs until Ctrl+C. `start --config demo.yml --cycles 3 --interval 1s --workers 2` runs three checks per enabled monitor, then exits. The interval override applies to all selected monitors; otherwise each uses its configured interval. There are 1–16 workers (default 4), capped by monitor count. Checks for an individual monitor never overlap; the interval is measured after the previous check completes. Different monitors may execute concurrently. Each check produces a timestamped line plus failed assertion details. Failed checks do not stop later checks. Finite runs exit 1 if any check failed; Ctrl+C stops the scheduler and attempts to cancel running HTTP exchanges. OS-level signal exit codes may differ. Config is loaded once per command; restart after editing. No daemon or live configuration reload yet. History and incident persistence are described below.

## Scope and verification

Trusted local CLI only; localhost is allowed, redirects are disabled. Do not use as a public monitoring service without SSRF and abuse protections. Bearer-token requests are supported; a backend REST interface is deferred. Run all automated tests with Maven before committing. The full Maven build could not be run in the preparation environment because Maven Central was unreachable. No dependency stand-ins are included in this project.

## Sprint 0.7: SQLite history

`run` and `start` record completed checks in `<config filename>.apiwatch.sqlite3` next to the YAML file. Instant `check` remains stateless. No URLs, headers, response bodies or expected values are stored. Interrupted checks are excluded.

- `status --config demo.yml`: latest stored check for each configured monitor.
- `history --config demo.yml --monitor health --limit 20 --last 24h`: historical checks (newest first).
- `report --config demo.yml --last 24h`: check success rate and average/P95 response latency. Latency excludes transport failures without an HTTP response. Success rate is sampled check success, not exact uptime.

Database is local, isolated per YAML file and by project/environment/monitor name; rename a monitor to start a separate history. Stop the writer before moving/backing up its database; keep SQLite sidecars together. Explicit retention cleanup and a live dashboard are available in Sprint 0.11. Use a single monitoring writer per config.

## Sprint 0.8: Persistent incidents

Optional YAML top-level settings (existing configurations use these defaults):

```yaml
incidents:
  failure-threshold: 3
  recovery-threshold: 2
```

`run` and `start` persist incident counters and open/resolve transitions in the same SQLite transaction as history. Three consecutive failed checks open an incident, and two consecutive passing checks resolve it. Interrupted checks do not count. Counters persist across process restarts. A failure resets the recovery streak; a pass resets the failure streak. Incident thresholds are global per project configuration. History from Sprint 0.7 is retained, but not replayed into incident counters.

- `incidents list --config demo.yml --status open`
- `incidents list --config demo.yml --status resolved`
- `incidents show 1 --config demo.yml`

Incident state is keyed by project/environment/monitor name; changing the URL while reusing the name retains state. Use one writer per configuration; recovery is observed only when checks run. Automatic retention and internal root-cause analysis are not yet implemented. Explicit retention cleanup is available. Schema migration is forward only; back up the database with the monitoring process stopped before using 0.8.


## Sprint 0.9: Notifications and reports

Opt in by adding the following top-level configuration; the URL is supplied through the named environment variable, not YAML:

```yaml
notifications:
  webhook-env: APIWATCH_WEBHOOK_URL
```

PowerShell example for the local fixture:

```powershell
$env:APIWATCH_WEBHOOK_URL = "http://127.0.0.1:8765/webhook"
```

For real deployments use an HTTPS generic webhook receiver that accepts APIWatch's JSON POST payload. No redirects. Only HTTP 2xx counts as delivery. Incident events are queued transactionally alongside history when notifications are enabled; delivery is attempted after commit on open/recovery. A failed attempt remains pending and does not change the API check outcome. Delivery is at-least-once, not exactly-once: receivers should deduplicate using eventId within this database/configuration. Delivery can delay a monitoring worker by up to the request deadline per attempt. One monitoring/notification writer per configuration; stop monitoring before using manual flush. No background retry daemon or exponential backoff yet. No prior incidents are replayed automatically. If the configured environment variable changes, pending events for its previous name remain in the database.

- `notify pending --config demo.yml`: list up to 20 pending events for the configured destination name.
- `notify flush --config demo.yml --limit 20`: retry up to 20 pending events, stopping on the first failure. Repeat as needed. Successful command means that selected batch succeeded, not necessarily that every queued event has been drained.
- `report --config demo.yml --last 24h --format json` (or `csv`, `html`): export aggregate report to stdout. Redirect output to a file using your shell.

Schema 3 preserves existing history and incidents; back up SQLite with all processes stopped before migration. No raw API responses, webhook URLs or response headers are stored. JSON event payload contains project/environment/monitor identifiers and incident metadata. This is not a Slack/Discord-specific webhook payload or an email sender.

## Sprint 0.10: Developer integrations

- `import openapi ./openapi.json --base-url http://127.0.0.1:8765 --project demo-api --config imported.yml`: generates a new YAML file without executing network requests. Supports local OpenAPI 3 JSON (up to 1 MiB), static GET operations without declared authentication, required parameters, references or request bodies. Imports at most 100 monitors, all disabled and expecting HTTP 200. Review the draft and enable monitors manually. Server definitions and security schemes are not automatically resolved; choose a trusted base URL. Existing files are never overwritten.
- `compare --monitor health --from local --to staging --config demo.yml`: runs the configured check once per environment and compares status/outcome and latency; succeeds when both checks pass. It is stateless, does not compare bodies, and does not update incidents/history. Use relative `path` monitors to target different origins. A single timing difference is not a benchmark.
- `drift capture --monitor drift-demo --config demo.yml`: capture a known-good JSON structure baseline. `drift check --monitor drift-demo --config demo.yml`: compare the new JSON shape. `drift capture ... --replace true`: deliberately replace a baseline. Only GET, expected HTTP status and valid uncompressed bounded JSON are required for this command; configured extra assertions are not run by drift. Run `run --monitor ...` separately for normal validation. No history/incident side effects from drift checks. Stores a versioned SHA-256 structural fingerprint, not raw bodies or values. Object field order and scalar values are ignored, integer vs non-integer number types differ, arrays compare distinct element shapes regardless of order/length. Empty arrays versus populated arrays can produce drift. This is a structural heuristic, not full JSON Schema validation. A changed structure returns exit code 1; existing baselines are never silently replaced.

Schema 4 preserves existing checks, incidents and notification queue. For CI, use `run --config apiwatch.yml --env staging` and optionally `drift check ...` against an intentionally provisioned baseline database. Shell steps fail on non-zero exit codes. The bundle includes a sample pipeline step; the project CI workflow is included in Sprint 0.11. Actual CI verification and cross-platform release packaging remain release gates.


## Sprint 0.11: Live terminal dashboard and stabilization

Use a Java 21 runtime. `java --enable-native-access=ALL-UNNAMED -jar target/apiwatch-1.0.0.jar ...` permits the trusted SQLite JDBC native library; this flag also grants native access to other unnamed modules, so run only trusted builds. Surefire configures the Mockito agent explicitly; class-data-sharing warnings may still occur. The v1.0 release candidate updates the Spring Boot parent to 4.0.10; dependency advisories and CI still require verification. CI runs Java 21 builds on Linux, Windows and macOS. Dependabot configuration requests weekly Maven and Actions version checks once enabled on the default branch.

- `start --config demo.yml --ui dashboard`: refreshes an ANSI alternate-screen dashboard every 250 ms, with spinner, latest health, latency, up to eight recent outcomes per monitor, and incident/notification event messages. Pages rotate when more than seven monitors are selected. Use a terminal at least 76 columns wide and 24 rows high. Ctrl+C attempts to restore the screen and cancel checks. A process kill or terminal crash may prevent restoration. `--ui auto` (default) uses the dashboard when a suitable interactive console is detected; `--ui plain` is always safe for CI and redirected output. `NO_COLOR` disables automatic dashboard selection and dashboard colors. This is a live display, not a GUI framework or an interactive editor. A finite run restores the original screen and prints its summary.
- `check https://example.com/health --bearer-token-env APIWATCH_TOKEN`: token resolved at execution from the environment, not from the command arguments or YAML. For saved monitors, add `bearer-token-env: APIWATCH_TOKEN` at monitor level. Credentials are checked before selected checks run; validation only checks the configuration syntax and `doctor` checks credential availability. HTTPS is required except literal `http://127.0.0.1` for local testing. No redirects or insecure TLS bypass. Never run unreviewed monitoring configuration or place tokens in URLs or expected values. Environment variables are not an encrypted credential vault.
- `doctor --config demo.yml`: checks configuration, Java runtime information, enabled monitor credentials, optional webhook URL and presence of the history file without sending network requests. It does not verify database integrity or connectivity.
- `prune --config demo.yml --keep-days 30`: dry-run count of deletable checks in the selected project/environment. Add `--confirm true` to delete eligible rows. It preserves incident opening/resolving checks, latest check per monitor, all incident state, notification queue, and drift baselines. Stop monitoring, back up the database and sidecars together before applying. No automatic pruning or VACUUM.
- A cooperative local file lock blocks simultaneous upgraded `run`, `start`, `notify flush`, and confirmed `prune` for the same database path. Read commands remain available; this is not a distributed lock, does not protect against older versions or direct database writes, and should not be used on unreliable shared filesystems. The lock file may remain after exit; do not delete it while running.

### Release gates

Before publishing v1.0, verify the full Maven suite on Java 21, the CI matrix, manual terminal restoration on Windows/Linux/macOS, dependency advisories and approved patch upgrades (including Spring Boot), installer/distribution behavior and a real monitored service. The CLI remains local-first and trusted-config only, not a secure multi-tenant service. Generic webhook retries remain manual and at-least-once. No claim of a completed vulnerability audit or production certification is made.
