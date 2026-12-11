# Security and trusted use

APIWatch is a trusted local CLI, not a public URL fetcher or multi-tenant monitoring service. It can reach private endpoints. Review all configuration and imported OpenAPI monitor definitions before enabling them. Do not run a configuration from an untrusted repository with your credentials present. Keep tokens in environment variables, use HTTPS for authenticated remote endpoints, and avoid credentials in URLs or expected assertion values. Back up local history with all writers stopped. Report security issues privately to the maintainer; avoid posting secrets or exploit details in public issues. Before public release, complete dependency advisory review and verify any updates.

## Distribution

Use only release archives and checksums from the trusted project maintainer. Each archive bundles a Java runtime; rebuild promptly for approved Java and dependency security patches. Portable installers are not signed. Before publishing, review the complete effective dependency inventory, applicable redistribution terms, the current supported Spring Boot patch, and all CI results. No vulnerability audit is represented by the packaging checks alone.
