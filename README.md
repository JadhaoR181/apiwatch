# APIWatch CLI — Sprint 0.2

Java 21 + Spring Boot 4.0.0 + Maven Wrapper. Non-web CLI, one synchronous GET per check.

## Windows build and run (PowerShell)

```powershell
java -version
.\mvnw.cmd -version
.\mvnw.cmd clean verify
java -jar .\target\apiwatch-0.2.0-SNAPSHOT.jar --help
java -jar .\target\apiwatch-0.2.0-SNAPSHOT.jar check https://example.com
$LASTEXITCODE
```

Use only endpoints you control or are authorized to check. Public network checks are
not required for the automated tests. Local HTTP targets are deliberately allowed
for development. Do not expose this CLI as a hosted endpoint without SSRF controls.
Do not include secrets in URLs; command arguments and terminal output are visible locally.

## Behavior

- Expected HTTP status: exactly 200 (other statuses, including 3xx, fail).
- Connect timeout: 5 seconds; request timeout: 10 seconds (response headers).
- Redirects disabled; JVM default TLS verification retained.
- GET only; response body is closed without buffering or validating it.
- Elapsed time measured using System.nanoTime, from transport call through header
  observation and stream close; not full-body latency or server-only processing time.
- Timeout and network errors produce no HTTP status. A failed check is an observation,
  not proof that the target is globally down. No retries, history, scheduler or alerts yet.
- Exit codes: 0 pass/help/version, 1 unsuccessful check, 2 invalid command/input,
  3 interrupted check. Unexpected application startup failures are not classified here.

## Structure

CLI -> MonitoringService -> HttpMonitorClient -> target API.
MonitorRequest and MonitorResult are immutable records; TargetUrl validates syntax.
MonitoringConfiguration wires the plain Java engine into Spring using @Bean methods.

Tests cover CLI routing, malformed inputs, status classification, interruption,
local HTTP responses, redirect handling and a delayed response header timeout.

## Deliberately deferred

Response body/JSON assertions, configurable CLI flags, continuous monitoring,
credentials, storage, incidents, notifications, hosted security and the web UI.
