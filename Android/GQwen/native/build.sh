#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
test "$(git -C "$LLAMA_DIR" rev-parse HEAD)" = '279ba5e94eafd82b0ef120dcfae8ba09af4ddc12'
ndk="$ANDROID_HOME/ndk/28.2.13676358"
if [[ ! -f "$ndk/build/cmake/android.toolchain.cmake" ]]; then
  "$ANDROID_HOME/cmdline-tools/latest/bin/sdkmanager" "ndk;28.2.13676358"
fi
cmake -S . -B tmp -G Ninja -DLLAMA_DIR="$LLAMA_DIR" \
  -DCMAKE_TOOLCHAIN_FILE="$ndk/build/cmake/android.toolchain.cmake" \
  -DANDROID_ABI=arm64-v8a -DANDROID_PLATFORM=android-31 -DANDROID_STL=c++_static \
  -DCMAKE_BUILD_TYPE=Release -DCMAKE_LIBRARY_OUTPUT_DIRECTORY="$PWD/bin"
cmake --build tmp --target gqwen --parallel 4
"$ndk/toolchains/llvm/prebuilt/linux-x86_64/bin/llvm-strip" --strip-unneeded bin/libgqwen.so
readelf -d bin/libgqwen.so | grep NEEDED
readelf -W -l bin/libgqwen.so | grep LOAD
readelf -Ws bin/libgqwen.so | grep 'Java_com_alesssz_gqwen_InferenceService_generate'
sha256sum bin/libgqwen.so
