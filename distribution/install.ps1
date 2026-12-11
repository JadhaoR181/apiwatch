param([switch]$NoPathUpdate)
$ErrorActionPreference = 'Stop'
$source = $PSScriptRoot
$version = (Get-Content -LiteralPath (Join-Path $source 'VERSION') -Raw).Trim()
if ($version -notmatch '^\d+\.\d+\.\d+$') { throw 'Invalid package version' }
$root = Join-Path $env:LOCALAPPDATA 'APIWatch'
$versions = Join-Path $root 'versions'
$bin = Join-Path $root 'bin'
$dest = Join-Path $versions $version
$shim = Join-Path $bin 'apiwatch.cmd'
foreach ($required in @('bin\apiwatch.cmd','runtime\bin\java.exe','lib\apiwatch.jar')) {
    if (-not (Test-Path -LiteralPath (Join-Path $source $required) -PathType Leaf)) { throw "Incomplete package: $required" }
}
New-Item -ItemType Directory -Path $versions,$bin -Force | Out-Null
if (Test-Path -LiteralPath $shim) {
    if ((Get-Item -LiteralPath $shim -Force).Attributes -band [IO.FileAttributes]::ReparsePoint) { throw "Refusing to replace link: $shim" }
    if (-not ((Get-Content -LiteralPath $shim) -contains 'REM APIWatch managed launcher')) { throw "Refusing to overwrite $shim" }
}
if (Test-Path -LiteralPath $dest) { throw "Version already installed at $dest; stop APIWatch before removing an existing copy." }
$stage = Join-Path $versions ('.install-' + [Guid]::NewGuid().ToString('N'))
$tempShim = Join-Path $bin ('.apiwatch-' + [Guid]::NewGuid().ToString('N') + '.cmd')
try {
    New-Item -ItemType Directory -Path $stage | Out-Null
    Get-ChildItem -LiteralPath $source -Force | Copy-Item -Destination $stage -Recurse -Force
    & (Join-Path $stage 'bin\apiwatch.cmd') --version
    if ($LASTEXITCODE -ne 0) { throw 'Bundled runtime check failed' }
    Move-Item -LiteralPath $stage -Destination $dest
    @('@echo off','REM APIWatch managed launcher',('"%~dp0..\versions\' + $version + '\bin\apiwatch.cmd" %*')) | Set-Content -LiteralPath $tempShim -Encoding Ascii
    Move-Item -LiteralPath $tempShim -Destination $shim -Force
    if (-not $NoPathUpdate) {
        $userPath = [Environment]::GetEnvironmentVariable('Path','User')
        $parts = @($userPath -split ';' | Where-Object { $_ -ne '' })
        if ($parts -notcontains $bin) {
            [Environment]::SetEnvironmentVariable('Path', (($parts + $bin) -join ';'), 'User')
        }
    }
    if (($env:Path -split ';') -notcontains $bin) { $env:Path = "$bin;$env:Path" }
    Write-Host "Installed APIWatch $version at $dest"
    Write-Host 'Open a new terminal if apiwatch is not on PATH.'
} finally {
    if (Test-Path -LiteralPath $stage) { Remove-Item -LiteralPath $stage -Recurse -Force }
    if (Test-Path -LiteralPath $tempShim) { Remove-Item -LiteralPath $tempShim -Force }
}
