"""Local Android/KSU package build; no Gradle or target-app APK repacking.

Linux and Windows are both supported. Toolchain locations come from
ANDROID_HOME/ANDROID_SDK_ROOT, JAVA_HOME and (in build_native.py) NDK_HOME;
on Linux they default to ~/workspace/tools/{android-sdk,jdk-21*} when the
environment variables are unset. Optional overrides:
ANDROID_BUILD_TOOLS_VERSION (e.g. 36.0.0), ANDROID_PLATFORM (e.g. android-36).
Use --dry-run to print the resolved toolchain without building.
"""
from pathlib import Path
import argparse, hashlib, os, re, shutil, subprocess, sys, zipfile
import xml.etree.ElementTree as ET
from release_metadata import read_releases, render_manifest, render_module_prop
from prepare_dependencies import prepare

ROOT = Path(__file__).resolve().parent
IS_WINDOWS = os.name == 'nt'
LOCAL_TOOLS = Path.home() / 'workspace/tools'

def _default_sdk():
    if IS_WINDOWS:
        return Path(os.environ.get('LOCALAPPDATA', Path.home()/'AppData/Local'))/'Android/Sdk'
    local = LOCAL_TOOLS/'android-sdk'
    return local if local.is_dir() else Path.home()/'Android/Sdk'

def _default_java_home():
    if not IS_WINDOWS:
        for candidate in sorted(LOCAL_TOOLS.glob('jdk-21*'), reverse=True):
            if (candidate/'bin/javac').is_file():
                return candidate
    return None

SDK = Path(os.environ.get('ANDROID_SDK_ROOT') or os.environ.get('ANDROID_HOME') or _default_sdk())
JAVA_HOME = Path(os.environ['JAVA_HOME']) if os.environ.get('JAVA_HOME') else _default_java_home()

def _version_key(name):
    return tuple(int(p) for p in re.findall(r'\d+', name)) or (0,)

def _pick_dir(parent, preferred, pattern):
    """Env/preferred directory if present, else the highest installed version."""
    if (parent/preferred).is_dir():
        return parent/preferred
    installed = [p for p in parent.glob(pattern) if p.is_dir()] if parent.is_dir() else []
    return max(installed, key=lambda p: _version_key(p.name)) if installed else parent/preferred

# Linux toolchain here is build-tools 36.0.0 + platform android-36; a Windows
# checkout with only 37.x installed still resolves via the fallback above.
# Note: android-36/android.jar has no SDK 37 APIs, so sources must not use
# APIs newer than 36 when building against it (targetSdkVersion may stay 37).
TOOLS = _pick_dir(SDK/'build-tools', os.environ.get('ANDROID_BUILD_TOOLS_VERSION', '36.0.0'), '*.*.*')
ANDROID = _pick_dir(SDK/'platforms', os.environ.get('ANDROID_PLATFORM', 'android-36'), 'android-*')/'android.jar'
BUILD = ROOT / 'build'
DIST = ROOT / 'dist'

_WINDOWS_EXT = {'d8': '.bat', 'apksigner': '.bat', 'aapt2': '.exe', 'zipalign': '.exe'}

def sdk_tool(name):
    return TOOLS/(name + (_WINDOWS_EXT.get(name, '.exe') if IS_WINDOWS else ''))

def java_tool(name):
    if JAVA_HOME and (JAVA_HOME/'bin'/name).exists():
        return JAVA_HOME/'bin'/name
    return Path(name + ('.exe' if IS_WINDOWS else ''))

def run(*args):
    env = dict(os.environ)
    if JAVA_HOME:
        # d8/apksigner launcher scripts need java via JAVA_HOME or PATH.
        env['JAVA_HOME'] = str(JAVA_HOME)
        env['PATH'] = str(JAVA_HOME/'bin') + os.pathsep + env.get('PATH', '')
    subprocess.run([str(a) for a in args], cwd=ROOT, check=True, env=env)

def toolchain_report():
    items = [('SDK', SDK), ('build-tools', TOOLS), ('android.jar', ANDROID),
             ('JAVA_HOME', JAVA_HOME), ('javac', java_tool('javac')),
             ('keytool', java_tool('keytool'))]
    items += [(name, sdk_tool(name)) for name in ('aapt2', 'd8', 'zipalign', 'apksigner')]
    lines, ok = [], True
    for label, path in items:
        found = path is not None and (Path(path).exists() or shutil.which(str(path)) is not None)
        ok = ok and found
        lines.append(f"{label}: {path} [{'ok' if found else 'MISSING'}]")
    return lines, ok

def source_build_id():
    digest=hashlib.sha256()
    for path in sorted((ROOT/'src').rglob('*')):
        if path.is_file():digest.update(path.relative_to(ROOT).as_posix().encode());digest.update(path.read_bytes().replace(b'\r\n',b'\n'))
    return digest.hexdigest()

def release_metadata():
    release = read_releases(ROOT/'CHANGELOG.md')[0]
    manifest = ET.parse(ROOT/'src/main/AndroidManifest.xml').getroot()
    version, code = release.version, str(release.version_code)
    package = manifest.get('package')
    if not package or not re.fullmatch(r'[a-zA-Z_]\w*(?:\.[a-zA-Z_]\w*)+', package):
        raise ValueError('Invalid Android package name')
    entry = (ROOT/'src/main/resources/META-INF/xposed/java_init.list').read_text(encoding='utf-8').strip()
    if entry != package+'.ProfileHook':
        raise ValueError('java_init.list must match the Android package')
    return version, code, package

def signing_key():
    explicit_key = os.environ.get('MIAPP_SIGNING_KEYSTORE')
    ci = any(os.environ.get(name, '').lower() == 'true' for name in ('CI', 'GITHUB_ACTIONS'))
    if ci and (not explicit_key or not os.environ.get('MIAPP_SIGNING_PASSWORD')):
        raise RuntimeError('CI requires MIAPP_SIGNING_KEYSTORE and MIAPP_SIGNING_PASSWORD; configure signing Secrets')
    if explicit_key:
        key = Path(explicit_key)
        if not key.is_file():
            raise RuntimeError('Configured signing keystore does not exist')
        if not os.environ.get('MIAPP_SIGNING_PASSWORD'):
            raise RuntimeError('An explicit signing keystore requires MIAPP_SIGNING_PASSWORD')
        return key
    # Auto-generated local key: keep .local/signing.p12 to reuse the same
    # signature. A bridge.apk signed with a different key cannot update an
    # installed copy (pm install -r fails with
    # INSTALL_FAILED_UPDATE_INCOMPATIBLE); uninstall first or point
    # MIAPP_SIGNING_KEYSTORE/MIAPP_SIGNING_PASSWORD at the original key.
    key = ROOT/'.local/signing.p12'
    key.parent.mkdir(exist_ok=True)
    os.environ.setdefault('MIAPP_SIGNING_PASSWORD', 'miapp-local-build')
    old_key = BUILD/'local-build.p12'
    if not key.exists() and old_key.exists():
        shutil.move(old_key, key)
    if not key.exists():
        run(java_tool('keytool'), '-genkeypair', '-keystore', key, '-storetype', 'PKCS12',
            '-storepass:env', 'MIAPP_SIGNING_PASSWORD', '-keypass:env', 'MIAPP_SIGNING_PASSWORD',
            '-alias', 'miapp', '-keyalg', 'RSA', '-keysize', '2048', '-validity', '3650',
            '-dname', 'CN=MiApp XSpace local build')
    return key

def build_apk(source, name):
    dependencies=prepare()
    classes=BUILD/(name+'-classes'); dex=BUILD/(name+'-dex')
    for output in (classes,dex):
        if output.resolve().parent!=BUILD.resolve():raise ValueError('Build output escaped workspace build directory')
        if output.exists():shutil.rmtree(output)
    classes.mkdir(parents=True,exist_ok=True); dex.mkdir(parents=True,exist_ok=True)
    version, code, package = release_metadata()
    config=BUILD/'generated'/Path(*package.split('.'))/'BuildConfig.java'
    config.parent.mkdir(parents=True, exist_ok=True)
    build_id=source_build_id()
    (BUILD/'build-id').write_text(build_id,encoding='ascii')
    config.write_text('package '+package+';\n\nfinal class BuildConfig {\n'
                      '    static final String VERSION_NAME = "'+version+'";\n'
                      '    static final int VERSION_CODE = '+str(int(code))+';\n'
                      '    static final String BUILD_ID = "'+build_id+'";\n}\n', encoding='utf-8')
    java=sorted((source/'java').rglob('*.java'))+[config]
    run(java_tool('javac'),'-J-Duser.language=en','-encoding','UTF-8','--release','17','-cp',os.pathsep.join(str(p) for p in [ANDROID,*dependencies.values()]),'-d',classes,*java)
    # A single JAR avoids cmd.exe's command-line limit in deeper Windows checkouts.
    compiled=BUILD/(name+'-classes.jar')
    with zipfile.ZipFile(compiled,'w',zipfile.ZIP_DEFLATED) as z:
        for path in sorted(classes.rglob('*.class')):z.write(path,path.relative_to(classes).as_posix())
    run(sdk_tool('d8'),'--min-api','26','--lib',ANDROID,'--classpath',dependencies['api'],'--output',dex,compiled,dependencies['service'],dependencies['interface'])
    manifest=BUILD/'generated'/(name+'-AndroidManifest.xml')
    manifest.write_text(render_manifest((source/'AndroidManifest.xml').read_text(encoding='utf-8'),
                                       read_releases(ROOT/'CHANGELOG.md')[0]), encoding='utf-8', newline='\n')
    link=['link','-I',ANDROID,'--manifest',manifest,'-o',BUILD/(name+'-unsigned.apk')]
    if (source/'res').is_dir():
        resources=BUILD/(name+'-resources.zip'); run(sdk_tool('aapt2'),'compile','--dir',source/'res','-o',resources); link.append(resources)
    if (source/'assets').is_dir():link+=['-A',source/'assets']
    run(sdk_tool('aapt2'),*link)
    with zipfile.ZipFile(BUILD/(name+'-unsigned.apk'),'a',zipfile.ZIP_DEFLATED) as z:
        for p in dex.glob('*.dex'):z.write(p,p.name)
        for p in sorted((source/'resources').rglob('*')):
            if p.is_file():z.write(p,p.relative_to(source/'resources').as_posix())
    run(sdk_tool('zipalign'),'-f','4',BUILD/(name+'-unsigned.apk'),BUILD/(name+'-aligned.apk'))
    key=signing_key()
    result=DIST/(name+'.apk')
    run(sdk_tool('apksigner'),'sign','--ks',key,'--ks-key-alias','miapp',
        '--ks-pass','env:MIAPP_SIGNING_PASSWORD','--key-pass','env:MIAPP_SIGNING_PASSWORD',
        '--out',result,BUILD/(name+'-aligned.apk'))
    run(sdk_tool('apksigner'),'verify','--verbose',result)
    return result

def main(argv=None):
    parser = argparse.ArgumentParser(description='Build the MiApp XSpace module ZIP (Linux/Windows).')
    parser.add_argument('--dry-run', action='store_true',
                        help='print the resolved toolchain and version, then exit without building')
    args = parser.parse_args(argv)
    version, code, package = release_metadata()
    lines, toolchain_ok = toolchain_report()
    if args.dry_run:
        print(f'version: {version} (versionCode {code}), package: {package}')
        print('\n'.join(lines))
        explicit = os.environ.get('MIAPP_SIGNING_KEYSTORE')
        local_key = ROOT/'.local/signing.p12'
        print(f"signing keystore: {explicit or local_key} "
              f"[{'ok' if explicit and Path(explicit).is_file() else 'exists' if not explicit and local_key.exists() else 'will be auto-generated on first build'}]")
        print('dry-run: nothing was built')
        return 0 if toolchain_ok else 1
    if not toolchain_ok:
        raise SystemExit('Missing build toolchain:\n' + '\n'.join(lines) +
                         '\nSet ANDROID_HOME / JAVA_HOME (and NDK_HOME for build_native.py), '
                         'or install under ~/workspace/tools/.')
    signing_key()  # Fail before compiling if CI signing Secrets are missing.
    BUILD.mkdir(exist_ok=True);DIST.mkdir(exist_ok=True)
    (BUILD/'build-id').write_text(source_build_id(),encoding='ascii')
    run(sys.executable,ROOT/'build_native.py')
    bridge=build_apk(ROOT/'src/main','bridge')
    archive=DIST/('MiAppXSpace-'+version+'.zip')
    with zipfile.ZipFile(archive,'w',zipfile.ZIP_DEFLATED) as z:
        for path in sorted((ROOT/'module').rglob('*')):
            if not path.is_file():continue
            # Originals are extracted from the target ROM at install time. The
            # Ignore leftovers from older checkouts as well as local install tests.
            if path.name in ('libmiapp_security_original.so','libmiapp_bundle_original.so','libmiapp_bundle_private_orig.so'):continue
            data=path.read_bytes()
            if path.relative_to(ROOT/'module').as_posix() == 'module.prop':
                data=render_module_prop(path.read_text(encoding='utf-8'), read_releases(ROOT/'CHANGELOG.md')[0]).encode('utf-8')
            if path.suffix in ('.sh','.prop','.md') or path.name=='miapp':data=data.replace(b'\r\n',b'\n')
            info=zipfile.ZipInfo(path.relative_to(ROOT/'module').as_posix());info.compress_type=zipfile.ZIP_DEFLATED
            info.create_system=3  # Preserve Unix executable modes when built on Windows.
            info.external_attr=(0o100755 if path.suffix=='.sh' or path.parent.name=='bin' else 0o100644)<<16
            z.writestr(info,data)
        info=zipfile.ZipInfo('bridge.apk');info.compress_type=zipfile.ZIP_DEFLATED
        info.create_system=3;info.external_attr=0o100644<<16
        z.writestr(info,bridge.read_bytes())
        info=zipfile.ZipInfo('build-id');info.compress_type=zipfile.ZIP_DEFLATED
        info.create_system=3;info.external_attr=0o100644<<16
        z.writestr(info,(BUILD/'build-id').read_bytes())
    print(archive)

if __name__=='__main__':main()
