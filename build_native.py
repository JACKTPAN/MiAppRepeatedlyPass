"""Build runtime recognizers and the pre-mount system-library preparer; no ROM inputs.

Linux and Windows are both supported. The NDK comes from NDK_HOME /
ANDROID_NDK_HOME / NDK_ROOT, else <SDK>/ndk/<newest>, defaulting on Linux to
~/workspace/tools/android-sdk/ndk/27.3.13750724 (NDK r27d). Use --dry-run to
print the resolved compiler without building.
"""
from pathlib import Path
import argparse,subprocess,os,re,sys
ROOT=Path(__file__).resolve().parent
IS_WINDOWS=os.name=='nt'
LOCAL_TOOLS=Path.home()/'workspace/tools'

def _default_sdk():
    if IS_WINDOWS:
        return Path(os.environ.get('LOCALAPPDATA', Path.home()/'AppData/Local'))/'Android/Sdk'
    local=LOCAL_TOOLS/'android-sdk'
    return local if local.is_dir() else Path.home()/'Android/Sdk'

SDK=Path(os.environ.get('ANDROID_SDK_ROOT') or os.environ.get('ANDROID_HOME') or _default_sdk())

def _find_ndk():
    for name in ('NDK_HOME','ANDROID_NDK_HOME','NDK_ROOT'):
        if os.environ.get(name):
            return Path(os.environ[name])
    ndk_root=SDK/'ndk'
    preferred=ndk_root/('30.0.16248370' if IS_WINDOWS else '27.3.13750724')
    if preferred.is_dir():
        return preferred
    installed=[p for p in ndk_root.glob('*') if (p/'toolchains/llvm/prebuilt').is_dir()] if ndk_root.is_dir() else []
    if installed:
        return max(installed,key=lambda p: tuple(int(x) for x in re.findall(r'\d+',p.name)) or (0,))
    return preferred

NDK=_find_ndk()
_HOST='windows-x86_64' if IS_WINDOWS else 'darwin-x86_64' if sys.platform=='darwin' else 'linux-x86_64'
BIN=NDK/'toolchains/llvm/prebuilt'/_HOST/'bin'
OUT=ROOT/'module/system/system_ext/lib64'
CLANG=BIN/('aarch64-linux-android30-clang++.cmd' if IS_WINDOWS else 'aarch64-linux-android30-clang++')
READELF=BIN/('llvm-readelf.exe' if IS_WINDOWS else 'llvm-readelf')

def main(argv=None):
    parser=argparse.ArgumentParser(description='Build native libraries with the Android NDK (Linux/Windows).')
    parser.add_argument('--dry-run',action='store_true',
                        help='print the resolved NDK/compiler, then exit without building')
    args=parser.parse_args(argv)
    if args.dry_run:
        ok=CLANG.is_file() and READELF.is_file()
        print(f'NDK: {NDK} [{"ok" if NDK.is_dir() else "MISSING"}]')
        print(f'compiler: {CLANG} [{"ok" if CLANG.is_file() else "MISSING"}]')
        print(f'readelf: {READELF} [{"ok" if READELF.is_file() else "MISSING"}]')
        print('dry-run: nothing was built')
        return 0 if ok else 1
    if not CLANG.is_file():
        raise SystemExit(f'NDK compiler not found: {CLANG}\nSet NDK_HOME to an NDK r27d+ install.')
    return _build()

def _build():
    OUT.mkdir(parents=True,exist_ok=True)
    generated=ROOT/'build/native-generated';generated.mkdir(parents=True,exist_ok=True)
    java=ROOT/'src/main/java/io/github/isxlan0/miappxspace'
    arrays=re.findall(r'static final int\[\] (\w+)\s*=\s*\{([^}]+)\}',(java/'NativePatterns.java').read_text())
    badges=re.search(r'int\[\]\[\] BADGES=\{(.*?)\n    \};',(java/'NativePrepare.java').read_text(),re.S)
    if not arrays or not badges:raise ValueError('Native recognition patterns missing')
    arrays += [('BADGE_'+str(i),body) for i,body in enumerate(re.findall(r'\{([^}]+)\}',badges[1]))]
    header='#pragma once\n#include <cstdint>\nnamespace miapp {\n'
    header+=''.join('inline constexpr uint32_t '+name+'[]={'+body+'};\n' for name,body in arrays)+'}\n'
    (generated/'native_patterns.h').write_text(header,encoding='utf-8')
    compiler=CLANG
    includes=['-I'+str(generated),'-I'+str(ROOT/'src/native')]
    from build import source_build_id
    build_id=source_build_id()
    (generated/'build_identity.h').write_text('#define MIAPP_BUILD_ID "'+build_id+'"\n',encoding='ascii')
    includes+=['-include',str(generated/'build_identity.h')]
    subprocess.run([str(compiler),'-fPIE','-pie','-std=c++17','-O2',*includes,str(ROOT/'src/native/prepare_system.cpp'),'-static-libstdc++','-o',str(ROOT/'module/bin/prepare-system')],check=True)
    # These empty libraries supply DT_NEEDED names to the linker only. They are
    # never packaged. Real dependencies come from the target ROM during install.
    stubs=ROOT/'build/native-link-stubs';stubs.mkdir(parents=True,exist_ok=True)
    source=stubs/'empty.cpp';source.write_text('extern "C" void miapp_link_placeholder() {}\n',encoding='utf-8')
    for name in ('libmiapp_security_original.so','libmiapp_bundle_original.so','libmiapp_bundle_private_orig.so'):
        subprocess.run([str(CLANG),'-shared','-fPIC','-nostdlib','-Wl,-soname,'+name,str(source),'-o',str(stubs/name)],check=True)
    subprocess.run([str(compiler),'-shared','-fPIC','-std=c++17','-O2','-fvisibility=hidden',*includes,'-Wl,-soname,libhyper_os_security_public.so','-Wl,--no-as-needed','-L'+str(stubs),'-lmiapp_security_original','-Wl,--as-needed','-Wl,--allow-shlib-undefined',str(ROOT/'src/native/security_badge.cpp'),str(ROOT/'src/native/dart_badge.cpp'),str(ROOT/'src/native/dart_badge.S'),str(ROOT/'src/native/runtime_titles.cpp'),str(ROOT/'src/native/runtime_scan.cpp'),'-lbinder_ndk','-ldl','-llog','-static-libstdc++','-o',str(OUT/'libhyper_os_security_public.so')],check=True)
    subprocess.run([str(READELF),'-d',str(OUT/'libhyper_os_security_public.so')],check=True)
    subprocess.run([str(CLANG),'-shared','-fPIC','-std=c++17','-O2','-fvisibility=hidden','-Wl,-soname,libhyper_os_bundle_public.so','-Wl,--no-as-needed','-L'+str(stubs),'-L'+str(OUT),'-lmiapp_bundle_original','-lhyper_os_security_public','-Wl,--as-needed','-Wl,--allow-shlib-undefined',str(ROOT/'src/native/bundle_badge.cpp'),'-ldl','-o',str(OUT/'libhyper_os_bundle_public.so')],check=True)
    subprocess.run([str(CLANG),'-shared','-fPIC','-std=c++17','-O2','-fvisibility=hidden',*includes,'-Wl,-soname,libhyper_os_bundle_private.dylib.so','-Wl,--no-as-needed','-L'+str(stubs),'-lmiapp_bundle_private_orig','-Wl,--as-needed','-Wl,--allow-shlib-undefined',str(ROOT/'src/native/bundle_private_badge.cpp'),'-ldl','-llog','-o',str(OUT/'libhyper_os_bundle_private.dylib.so')],check=True)
if __name__=='__main__':raise SystemExit(main())
