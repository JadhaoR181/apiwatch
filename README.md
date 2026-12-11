# APIWatch v0.4.0-SNAPSHOT — Advanced CLI Command System

A local CLI-first API monitoring engine built with Java 21 and Spring Boot 4.0.0.

## Build

```powershell
.\mvnw.cmd clean verify
java -jar .\target\apiwatch-0.4.0-SNAPSHOT.jar --help
```

## Check

```powershell
java -jar .\target\apiwatch-0.4.0-SNAPSHOT.jar check http://127.0.0.1:8765/health --expect-status 200 --timeout 5 --max-latency 1000 --expect-header 'Content-Type=application/json' --expect-json '/status=UP'
```

Default status 200 and timeout 10 seconds. Header names are case-insensitive, expected values match exactly; JSON assertions compare scalar text, not JSON types. JSON Pointer supports nested fields and arrays, with a top-level key shorthand. Repeated header and JSON options are supported, up to 32 additional assertions. All assertions must pass. GET responses are capped at 256 KiB; compressed content is not decompressed. Timeout includes body transfer. Full response bodies and header values are not printed; URL query strings are redacted. Avoid secrets in URLs, arguments or command history.

Sprint 0.4 adds `--method GET|HEAD`, `--format text|json`, `check --help`, dedicated parser and formatter, and Maven-filtered version metadata. HEAD cannot be combined with JSON assertions. JSON output contains only whitelisted fields; usage errors remain text on stderr.

## Exit codes

0 success, 1 check failed, 2 invalid input, 3 interrupted.

## Scope and verification

Trusted local CLI only; localhost is allowed, redirects are disabled. Do not use as a public monitoring service without SSRF and abuse protections. Persistence, continuous scheduling, authenticated requests and backend REST interfaces are deferred. Run all automated tests with Maven before committing. The full Maven build could not be run in the preparation environment because Maven Central was unreachable.
