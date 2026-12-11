# Release maintainer runbook

This source snapshot is a **release candidate**, with Maven version 1.0.0. Passing local Maven tests is necessary, not sufficient to publish. No public release or Git tag is created by this bundle.

## Build locally (Java 21 JDK + Python 3.12 recommended)

1. Ensure `JAVA_HOME` points to the full Java 21 JDK including `jlink` and `jmods`.
2. Run `mvnw.cmd clean verify` (Windows) or `bash ./mvnw clean verify` (Unix).
3. Run `python scripts/package-release.py` from the project. It validates the Boot JAR and version, links a runtime for the actual build JDK OS/architecture, copies third-party notices, and produces the archive and matching SHA-256 in `target/release/`.
4. Run `python scripts/smoke-release.py target/release/<archive>` (replace placeholder). It validates checksum, extracts trusted local artifact, installs to a temporary home, tests CLI success/failure exit codes, JSON assertions, YAML, scheduling and SQLite persistence. It does not test a real interactive TUI on all OSes; do that separately.
5. To inspect runtime dependencies: `mvnw.cmd dependency:tree -Dscope=runtime -DoutputFile=target/runtime-dependencies.txt` (or Unix wrapper). Review against current advisories and dependency licenses. Check Spring Boot support and patch availability before tagging. Spring Boot 4.0.10 is a deliberately conservative patch update, not a certification that every dependency is secure. Run the entire suite again after any approved update. Check the bundled Temurin Java patch and its redistribution terms. Keep `runtime/legal` and original dependency notices. Review `third-party/dependencies.txt` and add any missing required notices/source offers. Decide and add a project LICENSE before distributing it as open source. Confirm APIWatch name/trademark availability; no name clearance has been performed.

## GitHub

- Open a PR to develop. CI verifies Java 21 on three operating systems; release workflow separately builds and smoke-tests four native archives on PRs touching release files (and on explicit workflow dispatch).
- Review all workflows, third-party action versions and permissions, test reports, and the package assets. Pin action revisions to reviewed commit SHAs if required by your release policy. Verify that no credentials, databases, demo flags, or generated reports are tracked. Exercise the dashboard manually in Windows Terminal, Linux and macOS. Check startup, failure, recovery and Ctrl+C restoration. Verify a real authorized API in a real project.
- Merge develop into main by PR only after release gates pass. Verify the main commit and clean checkout. Only then create an annotated tag `v1.0.0` and push it. Do not reuse a published tag for modified binaries.
- The release workflow builds on the tag and creates a **draft** GitHub Release only after the matrix package tests pass. It does not publish automatically. Review all four archives and checksums in the draft and download/test at least the appropriate OS artifact again. After final licensing, security, compatibility and naming review, publish the draft manually. If the repository is private the release remains private; making the repository public is a separate, deliberate choice.

## Known boundaries

No signed installers or notarization; runtime/platform compatibility must be tested. Linux x64 package targets glibc, not Alpine. CLI-only local trusted configuration, no hosted multi-user service. Monitoring needs an active process; automatic background service installation is out of scope. Notifications are generic at-least-once webhooks with manual retry. The TUI remains a live display, not a keyboard-driven editor. No vulnerability scan, published artifacts or external adoption is claimed by merely completing this sprint.
