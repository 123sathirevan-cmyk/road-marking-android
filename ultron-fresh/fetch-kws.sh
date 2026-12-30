#!/bin/bash
# Downloads offline KWS engine + model (binaries not committed to git).
set -eo pipefail
cd "$(dirname "$0")"
mkdir -p kws app/src/main/assets/kws app/libs/arm64-v8a
cd kws
[ -f model.tar.bz2 ] || curl -sL -o model.tar.bz2 https://github.com/k2-fsa/sherpa-onnx/releases/download/kws-models/sherpa-onnx-kws-zipformer-gigaspeech-3.3M-2024-01-01.tar.bz2
[ -f sherpa.aar ] || curl -sL -o sherpa.aar https://github.com/k2-fsa/sherpa-onnx/releases/download/v1.13.8/sherpa-onnx-1.13.8.aar
[ -f kotlin-stdlib.jar ] || curl -sL -o kotlin-stdlib.jar https://repo1.maven.org/maven2/org/jetbrains/kotlin/kotlin-stdlib/1.9.24/kotlin-stdlib-1.9.24.jar
tar xjf model.tar.bz2
mkdir -p aar && cd aar && unzip -qo ../sherpa.aar && cd ../..
M=kws/sherpa-onnx-kws-zipformer-gigaspeech-3.3M-2024-01-01
cp $M/encoder-epoch-12-avg-2-chunk-16-left-64.int8.onnx app/src/main/assets/kws/encoder.int8.onnx
cp $M/decoder-epoch-12-avg-2-chunk-16-left-64.int8.onnx app/src/main/assets/kws/decoder.int8.onnx
cp $M/joiner-epoch-12-avg-2-chunk-16-left-64.int8.onnx app/src/main/assets/kws/joiner.int8.onnx
cp $M/tokens.txt app/src/main/assets/kws/tokens.txt
printf '\xe2\x96\x81 UL T R ON\n\xe2\x96\x81 U L T R ON\n\xe2\x96\x81A L T R ON\n\xe2\x96\x81 UL T R O N\n' > app/src/main/assets/kws/keywords.txt
cp kws/aar/jni/arm64-v8a/libonnxruntime.so kws/aar/jni/arm64-v8a/libsherpa-onnx-jni.so app/libs/arm64-v8a/
cp kws/aar/classes.jar app/libs/sherpa-onnx.jar
cp kws/kotlin-stdlib.jar app/libs/
echo "KWS assets ready"
