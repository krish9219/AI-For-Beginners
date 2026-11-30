#!/bin/sh
# Builds the face parity harness against the real U8g2 C sources (run from the project root).
set -e
U=$(ls -d .pio/libdeps/*/U8g2/src/clib | head -1)
mkdir -p /tmp/reo_host
for f in $U/*.c; do gcc -O1 -c -I$U $f -o /tmp/reo_host/$(basename $f .c).o & done; wait
g++ -std=c++17 -O1 -Wall -Isrc -I$U host/faces_host.cpp /tmp/reo_host/*.o -o /tmp/reo_host/faces_host
echo built /tmp/reo_host/faces_host
