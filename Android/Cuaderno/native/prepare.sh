#!/usr/bin/env bash
set -euo pipefail
# CPython supplied by python.org. Pin both ABI archives independently.
case "$abi" in
    arm64-v8a) arch=aarch64; triple=aarch64-linux-android; hash=7d4ee7897a964d7045a4f0938d19491583a5e747165d69ad25dfa038189e8ab4 ;;
    x86_64) arch=x86_64; triple=x86_64-linux-android; hash=01b813a6500a0408a5294883dec293ccd8aff1c8a906e4701aa097176c4b0cd0 ;;
    *) exit 1 ;;
esac
pkg="python-3.14.11-$arch-linux-android.tar.gz"
curl --retry 2 -fsSL "https://www.python.org/ftp/python/3.14.11/$pkg" -o "$OUT/$pkg"
echo "$hash  $OUT/$pkg" | sha256sum -c -
mkdir -p "$OUT/python" "$OUT/lib/$abi" "$OUT/assets/py"
tar -C "$OUT/python" -xzf "$OUT/$pkg"
dir=$(dirname "$(find "$OUT/python" -name libpython3.14.so | head -1)")
test -f "$dir/libpython3.14.so"
lib="$OUT/lib/$abi"
cp -L "$dir/libpython3.14.so" "$dir"/lib*_python.so "$lib/"
cp -RL "$dir/python3.14/." "$OUT/assets/py/"
cp native/cell.py "$OUT/assets/py/_notebook.py"
# Keep extensions in nativeLibraryDir. Do not extract executable files into writable app data.
for module in "$OUT"/assets/py/lib-dynload/*.so; do
    stem=$(basename "$module"); cp "$module" "$lib/libpy_${stem%%.*}.so"
done
rm -rf "$OUT/assets/py/lib-dynload" "$OUT/assets/py/test" "$OUT/assets/py/idlelib" "$OUT/assets/py/tkinter"
find "$OUT/assets/py" -name __pycache__ -prune -exec rm -r {} +
find "$OUT/python" -iname 'licen[sc]e*' -type f | head -15
test -f "$OUT/assets/py/encodings/__init__.py"
test -f "$OUT/assets/py/LICENSE.txt"
ndk="$ANDROID_HOME/ndk/28.2.13676358"
if [[ ! -f "$ndk/build/cmake/android.toolchain.cmake" ]]; then
  "$ANDROID_HOME/cmdline-tools/latest/bin/sdkmanager" "ndk;28.2.13676358"
fi
bin="$ndk/toolchains/llvm/prebuilt/linux-x86_64/bin"
"$bin/${triple}31-clang" -I"$dir/../include/python3.14" -fPIC -shared native/embed.c -L"$lib" -lpython3.14 \
    -Wl,-z,max-page-size=16384 -Wl,-z,common-page-size=16384 -Wl,-z,defs -o "$lib/libcell.so"
readelf -d "$lib/libcell.so" | grep NEEDED
du -sh "$lib" "$OUT/assets"
