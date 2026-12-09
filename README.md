# APIWatch CLI — Sprint 0.1

Java 21 + Spring Boot 4.0.0 + Maven Wrapper. Non-web command-line application.

## Build on Windows (PowerShell)

```powershell
java -version
.\mvnw.cmd -version
.\mvnw.cmd clean verify
java -jar .\target\apiwatch-0.1.0-SNAPSHOT.jar --help
java -jar .\target\apiwatch-0.1.0-SNAPSHOT.jar --version
java -jar .\target\apiwatch-0.1.0-SNAPSHOT.jar check https://example.com
```

`check` only validates the URL in this sprint. It makes no network request.
Exit codes: 0 = success, 2 = invalid command or input. Inspect `$LASTEXITCODE`
immediately after running the JAR.

Tests: Spring context smoke test and CLI routing/URL validation tests.
