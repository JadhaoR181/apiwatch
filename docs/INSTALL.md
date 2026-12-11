# Install APIWatch v1.0.0

## Choose a release

Use the matching archive and its `.sha256` file from the maintainer's reviewed GitHub Release. These are portable, OS/CPU-specific archives with a bundled Java 21 runtime. Users need neither Java, Maven nor Python to run APIWatch. Python is optional for the local example fixture. No admin/root privileges are needed. The supported build targets are Windows x64, Linux x64 (glibc), macOS x64 and macOS arm64. Linux distributions must support the bundled runtime's system-library requirements; Alpine/musl is not supported by this build.

### Windows x64

Download `apiwatch-1.0.0-windows-x64.zip` and its matching `.sha256` to a directory. In PowerShell in that directory:

```powershell
$archive = 'apiwatch-1.0.0-windows-x64.zip'
$expected = (Get-Content "$archive.sha256" -Raw).Trim().Split(' ')[0]
if ((Get-FileHash $archive -Algorithm SHA256).Hash -ine $expected) { throw 'Checksum mismatch' }
Expand-Archive $archive -DestinationPath .\apiwatch-release
cd .\apiwatch-release\apiwatch-1.0.0-windows-x64
# Inspect install.ps1 before running it. It copies the runtime and sets the user PATH.
.\install.ps1
apiwatch --version
```

If script execution policy blocks the verified local installer, inspect it first and run `powershell.exe -NoProfile -ExecutionPolicy Bypass -File .\install.ps1` (process only). Reopen the terminal to pick up the user PATH; if VS Code does not inherit it, restart VS Code. The installer creates `%LOCALAPPDATA%\APIWatch\versions\1.0.0` and a stable `%LOCALAPPDATA%\APIWatch\bin\apiwatch.cmd`. No registry system-PATH changes or admin privileges. If another `apiwatch` is earlier in PATH, inspect `Get-Command apiwatch -All`. Portable use: `.\bin\apiwatch.cmd --version` from the extracted folder. Windows batch launchers have cmd.exe quoting constraints; quote ordinary arguments, avoid shell metacharacters in CLI values, and use YAML for complex values.

### Linux x64

```sh
archive=apiwatch-1.0.0-linux-x64.tar.gz
sha256sum -c "$archive.sha256"
tar -xzf "$archive"
cd apiwatch-1.0.0-linux-x64
sh ./install.sh
export PATH="$HOME/.local/bin:$PATH"
apiwatch --version
```

### macOS (Intel or Apple Silicon)

Check `uname -m`: use `macos-arm64` for arm64, `macos-x64` for x86_64. Verify with `shasum -a 256 -c "$archive.sha256"` instead of `sha256sum`, then extract and install as above (replace archive and directory names). These are unsigned/not-notarized portable archives: OS security policy may block them. Do not disable system security to run an untrusted package. Native signing/notarization would be a separate distribution step.

Unix installs go to `$HOME/.local/share/apiwatch/versions/1.0.0` with a managed launcher at `$HOME/.local/bin/apiwatch`. Add the latter directory to your shell profile yourself if it is not in PATH. Portable use: `./bin/apiwatch --version`.

Checksums verify transfer integrity against the release's checksum file; they are not a substitute for trusting the publisher. No code signing is included.

## First monitoring project

Run from your project directory:

```sh
apiwatch init
# Edit apiwatch.yml; the generated configuration points at a local demo.
apiwatch validate
apiwatch monitor list
apiwatch run
apiwatch start --ui dashboard
```

For an instant authorized check: `apiwatch check https://example.com --timeout 10`. For automation: `apiwatch run --env staging --config apiwatch.yml` with a reviewed config. Use `--ui plain` when redirecting `start` output. Press Ctrl+C to stop live monitoring.

APIWatch stores a SQLite database next to the YAML configuration. Keep this file outside source control; back it up with all writers stopped before upgrading. Tokens belong in environment variables; review configuration and imported monitors before running them. See README.md and SECURITY.md.

## Update or remove

Stop monitoring before changing installs. Extract a newer verified release and run its installer. The stable launcher is switched to the new version; older installed version folders remain so you can keep a backup. Reinstalling the same version is refused to prevent overwriting a running install. To remove a version after stopping it, remove its exact version folder and the managed shim if it points to that version. Remove the APIWatch bin directory from your user PATH if no installs remain. Do not delete your project YAML or SQLite history unless you intend to remove your data. Unix installer does not edit profile files. Windows installer supports `-NoPathUpdate` to avoid updating persistent PATH.
