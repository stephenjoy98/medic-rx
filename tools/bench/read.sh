#!/bin/bash
# Reads every <of>th box from <part> on with the whole app, on a running emulator: read.sh <apk> <boxes> <part> <of> [without]
# without: with the text reader alone, to compare.
# <boxes> is the folder stamps of github.com/stephenjoy98/training: made-up boxes, no photos.
set -u
PKG=io.github.stephenjoy98.medicrx; rm -rf in; mkdir -p out in
i=0; for f in "$2"/test/*.jpg "$2"/fresh2/*.jpg "$2"/busy/*.jpg; do s=$(basename "$(dirname "$f")"); [ $((i % $4)) = "$3" ] && cp "$f" "in/$s-$(basename "$f")"; i=$((i + 1)); done
adb logcat -G 16M; adb install -g "$1" > /dev/null
adb shell am start -W -n $PKG/.ui.MainActivity > /dev/null; sleep 8
adb push in /data/local/tmp/ > /dev/null; adb shell chmod -R a+rX /data/local/tmp/in
adb shell run-as $PKG mkdir -p files/bench; adb shell "run-as $PKG sh -c 'cp /data/local/tmp/in/* files/bench/'"
adb logcat -c; adb shell am start -n $PKG/.ui.MainActivity --es bench bench --ez without_stamps "$([ "${5:-}" = without ] && echo true || echo false)"
for t in $(seq 170); do sleep 10; adb logcat -d -s Bench | grep -q " END" && break; done
adb logcat -d -s Bench Readers > "out/$3.txt"; adb logcat -d -b crash > "out/crash-$3.txt"
echo "$(grep -c DONE "out/$3.txt") of $(ls in | wc -l) read"; cat "out/crash-$3.txt" | head -30
[ "$(grep -c DONE "out/$3.txt")" = "$(ls in | wc -l)" ]
