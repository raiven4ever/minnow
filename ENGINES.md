# Minnow engine builds

The app runs offline. Both APKs contain a native UCI executable and the same Maia model. Android extracts the executable into the installation directory through legacy JNI packaging. The app copies the model to its own cache on first use.

## Stockfish 19

The [official Android arm64 archive](https://github.com/official-stockfish/Stockfish/releases/download/sf_19/stockfish-android-arm64-universal.tar.gz) contains the ARM executable and the source tree used for x86-64. Its SHA-256 is `ebb24051aa4a222b4daaf049b882ecf1163d370c128fe02316602643f4d5e426`. The ARM executable was copied unchanged to the arm64-v8a JNI directory as `libstockfish.so`.

For x86-64, unpack that archive and place [the default network](https://media.githubusercontent.com/media/official-stockfish/networks/master/nn-1a298aa575a0.nnue) in the extracted Stockfish src directory. Verify SHA-256 `1a298aa575a085434d29027978dc36867fe9c5bcea9376654b7a8eba1e52dfc2`. Run these commands in that directory with ANDROID_NDK_HOME pointing to Windows NDK r28c.

```powershell
$src = Get-ChildItem *.cpp,nnue/*.cpp,nnue/features/*.cpp,syzygy/*.cpp | Select-Object -ExpandProperty FullName
& "$env:ANDROID_NDK_HOME/toolchains/llvm/prebuilt/windows-x86_64/bin/clang++.exe" --target=x86_64-linux-android24 -std=c++17 -fno-exceptions -O3 -DNDEBUG -DIS_64BIT -DUSE_SSE2 -DUSE_SSSE3 -DUSE_SSE41 -DUSE_POPCNT '-msse4.2' -mpopcnt -static-libstdc++ -fPIE -pie -s '-Wl,-z,max-page-size=16384' -o libstockfish.so $src
```

Put the resulting executable in the x86_64 JNI directory. Keep both ABI builds separate. ARM translation on the x86-64 emulator crashed when running the standalone ARM executable.

## Maia and scoring

- [Maia 3 reference](https://github.com/CSSLab/maia3/tree/1e13597c42d4858b7cfd7cfdae01e297263364b2) with both ratings 2000. The 5M ONNX export comes from [maia3-js 0.2.0](https://registry.npmjs.org/maia3-js/-/maia3-js-0.2.0.tgz), member `package/models/maia3_5m.onnx`, SHA-256 `f7bd01b3e41dceb5e93eb9f4c61e9c4db8b35411effd1d8c984b006cd74bb804`.
- [Lichess judgments](https://github.com/lichess-org/lila/blob/9755ac6263a82997aa39c3c23808a4db04d8da93/modules/tree/src/main/Advice.scala), [accuracy](https://github.com/lichess-org/lila/blob/9755ac6263a82997aa39c3c23808a4db04d8da93/modules/analyse/src/main/AccuracyPercent.scala) and [win percentage](https://github.com/lichess-org/scalachess/blob/19e9ef9fb99d2bb4dff8968d733335850f4a99d1/core/src/main/scala/eval.scala) are pinned independently of Stockfish.
- The optional desktop EngineCheck main class accepts an executable path and an ONNX file path. Run it with the desktop ONNX Runtime JAR on the classpath. Windows testing used 1.20.0 after the newer desktop DLL failed to initialize. The Android APK uses 1.23.2 and was tested directly on the emulator.

## Before distribution

The project UNLICENSE does not cover third-party components. Keep the notices under assets, prepare the matching Stockfish source, network and build instructions for recipients, and confirm the rights for the Maia weights, conversion, reference code, other dependencies and any embedded Gotham faces. The [Maia model card](https://huggingface.co/UofTCSSLab/Maia3-5M) distinguishes the paper's license from code and weights. The included debug builds are for local testing.
