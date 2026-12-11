#!/usr/bin/env python3
"""Build a native-platform release archive using the verified Maven JAR and Java 21 JDK.

Run after clean verify. Builds on the target OS/architecture, not a cross compiler.
Only Python's standard library is required. No network requests are made here.
"""
import argparse
import hashlib
import io
import os
from pathlib import Path
import re
import shutil
import subprocess
import tarfile
import tempfile
import xml.etree.ElementTree as ET
import zipfile

ROOT = Path(__file__).resolve().parent.parent
NS = {'m': 'http://maven.apache.org/POM/4.0.0'}
MODULES = ('java.se,jdk.crypto.ec,jdk.crypto.cryptoki,jdk.unsupported,jdk.management,'
           'jdk.management.agent,jdk.zipfs,jdk.charsets,jdk.localedata,jdk.naming.dns,'
           'jdk.naming.rmi,jdk.security.auth,jdk.security.jgss,jdk.jfr,jdk.attach')


def run(args):
    return subprocess.run([str(x) for x in args], check=True, text=True,
                          stdout=subprocess.PIPE, stderr=subprocess.STDOUT, timeout=240).stdout


def version():
    v = ET.parse(ROOT / 'pom.xml').findtext('m:version', namespaces=NS)
    if not v or not re.fullmatch(r'\d+\.\d+\.\d+', v):
        raise ValueError('Release builds require a numeric non-SNAPSHOT Maven version')
    return v


def sha256(path):
    with path.open('rb') as f:
        return hashlib.file_digest(f, 'sha256').hexdigest()


def verify_jar(jar, v):
    with zipfile.ZipFile(jar) as z:
        content = z.read('BOOT-INF/classes/apiwatch-version.properties').decode().strip()
        if content != 'version=' + v:
            raise ValueError('JAR version does not match Maven version')
        names = z.namelist()
        if 'BOOT-INF/classes/com/apiwatch/ApiwatchApplication.class' not in names or not any(
                n.startswith('BOOT-INF/lib/') and n.endswith('.jar') for n in names):
            raise ValueError('Expected a repackaged Spring Boot executable JAR')


def notices(jar, dest):
    dest.mkdir()
    inventory = []
    with zipfile.ZipFile(jar) as boot:
        for name in sorted(boot.namelist()):
            if not name.startswith('BOOT-INF/lib/') or not name.endswith('.jar'):
                continue
            label = Path(name).name
            inventory.append(label)
            with zipfile.ZipFile(io.BytesIO(boot.read(name))) as dep:
                # Copy original notice/license texts, without extracting arbitrary archive paths.
                for i, member in enumerate(dep.namelist()):
                    base = member.rsplit('/', 1)[-1]
                    if member.endswith('/') or not re.match(r'^(license|licence|notice|copying)([._-].*)?$', base, re.I):
                        continue
                    if not member.upper().startswith('META-INF/'):
                        continue
                    safe = re.sub(r'[^A-Za-z0-9._-]', '_', base)
                    folder = dest / label
                    folder.mkdir(exist_ok=True)
                    (folder / f'{i}-{safe}').write_bytes(dep.read(member))
    (dest / 'dependencies.txt').write_text('\n'.join(inventory) + '\n', encoding='utf-8')
    (dest / 'README.txt').write_text('Bundled dependency inventory and discovered META-INF license/notice texts.\n'
        'Java runtime legal notices are in runtime/legal. Maintainers must review all applicable redistribution obligations.\n', encoding='utf-8')


def main():
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument('--jdk', default=os.environ.get('JAVA_HOME'), help='Full Java 21 JDK directory (default JAVA_HOME)')
    p.add_argument('--output', type=Path, default=ROOT / 'target' / 'release')
    p.add_argument('--expect-platform', help='Fail if JDK platform differs, e.g. windows-x64')
    args = p.parse_args()
    v = version()
    if os.environ.get('GITHUB_REF_TYPE') == 'tag' and os.environ.get('GITHUB_REF_NAME') != 'v' + v:
        raise ValueError('Git tag must match Maven release version')
    if not args.jdk:
        raise ValueError('Set JAVA_HOME to a full Java 21 JDK or pass --jdk')
    jdk = Path(args.jdk).resolve()
    suffix = '.exe' if os.name == 'nt' else ''
    java, jlink = (jdk / 'bin' / (x + suffix) for x in ('java', 'jlink'))
    if not java.is_file() or not jlink.is_file() or not (jdk / 'jmods').is_dir():
        raise ValueError('Java 21 JDK with jlink and jmods required')
    settings = run([java, '-XshowSettings:properties', '-version'])
    def prop(key):
        m = re.search(r'^\s*' + re.escape(key) + r'\s*=\s*(.+)$', settings, re.M)
        if not m:
            raise ValueError('Missing JVM property ' + key)
        return m.group(1).strip()
    if prop('java.specification.version') != '21':
        raise ValueError('Use Java 21 for the bundled runtime')
    osname = prop('os.name').lower()
    platform = 'windows' if osname.startswith('windows') else 'macos' if osname.startswith('mac') else 'linux' if osname.startswith('linux') else None
    arch = {'amd64':'x64','x86_64':'x64','aarch64':'arm64','arm64':'arm64'}.get(prop('os.arch').lower())
    if not platform or not arch:
        raise ValueError('Unsupported packaging platform')
    platform_id = platform + '-' + arch
    if args.expect_platform and args.expect_platform != platform_id:
        raise ValueError(f'Expected {args.expect_platform}; detected {platform_id}')
    jar = ROOT / 'target' / f'apiwatch-{v}.jar'
    verify_jar(jar, v)
    output = args.output.resolve()
    output.mkdir(parents=True, exist_ok=True)
    name = f'apiwatch-{v}-{platform_id}'
    archive = output / (name + ('.zip' if platform == 'windows' else '.tar.gz'))
    checksum = output / (archive.name + '.sha256')
    if archive.exists() or checksum.exists():
        raise FileExistsError(f'Remove previous local build {archive.name} and checksum before repackaging')
    with tempfile.TemporaryDirectory(prefix='apiwatch-build-', dir=ROOT / 'target') as tmp:
        base = Path(tmp) / name
        base.mkdir()
        (base / 'lib').mkdir()
        (base / 'bin').mkdir()
        shutil.copy2(jar, base / 'lib' / 'apiwatch.jar')
        launcher = 'apiwatch.cmd' if platform == 'windows' else 'apiwatch'
        installer = 'install.ps1' if platform == 'windows' else 'install.sh'
        shutil.copy2(ROOT / 'distribution' / 'bin' / launcher, base / 'bin' / launcher)
        shutil.copy2(ROOT / 'distribution' / installer, base / installer)
        if platform != 'windows':
            (base / 'bin' / launcher).chmod(0o755)
            (base / installer).chmod(0o755)
        for file in ('README.md','SECURITY.md','LICENSE','CHANGELOG.md'):
            if (ROOT / file).is_file():
                shutil.copy2(ROOT / file, base / file)
        shutil.copytree(ROOT / 'docs', base / 'docs')
        shutil.copytree(ROOT / 'examples', base / 'examples', ignore=shutil.ignore_patterns('fixture-*.flag','*.sqlite3*','__pycache__'))
        (base / 'VERSION').write_text(v + '\n', encoding='ascii')
        (base / 'PLATFORM').write_text(platform_id + '\n', encoding='ascii')
        notices(jar, base / 'third-party')
        print('Linking Java 21 runtime for', platform_id, flush=True)
        print(run([jlink, '--module-path', jdk / 'jmods', '--add-modules', MODULES,
                   '--bind-services', '--strip-debug', '--no-header-files', '--no-man-pages',
                   '--compress=2', '--output', base / 'runtime']), end='')
        bundled_java = base / 'runtime' / 'bin' / ('java.exe' if platform == 'windows' else 'java')
        actual = run([bundled_java, '--enable-native-access=ALL-UNNAMED', '-jar', base / 'lib' / 'apiwatch.jar', '--version'])
        if actual.strip() != 'APIWatch v' + v:
            raise ValueError(f'Unexpected version from bundled runtime: {actual!r}')
        # Build in a temporary path; only move completed archives into the output folder.
        temp = Path(tmp) / archive.name
        if platform == 'windows':
            with zipfile.ZipFile(temp, 'w', zipfile.ZIP_DEFLATED, compresslevel=6) as z:
                for f in sorted(base.rglob('*')):
                    if f.is_file():
                        z.write(f, f.relative_to(base.parent).as_posix())
        else:
            # Tar preserves POSIX executable bits and JDK legal symlinks.
            with tarfile.open(temp, 'w:gz', compresslevel=6) as t:
                t.add(base, arcname=name)
        shutil.move(temp, archive)
        checksum.write_text(f'{sha256(archive)}  {archive.name}\n', encoding='ascii')
    print(f'Created {archive}\nChecksum: {checksum}')


if __name__ == '__main__':
    try:
        main()
    except subprocess.CalledProcessError as e:
        print(e.stdout or e.stderr or str(e))
        raise
