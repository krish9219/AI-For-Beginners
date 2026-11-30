#!/usr/bin/env bash
# Builds every firmware variant and writes release/: app images, merged images (flash at 0x0 over USB),
# the signed OTA package + update.json, and SHA256SUMS.txt.
#   tools/make_release.sh 3.2.0 3.1.0 "release notes"
set -euo pipefail
cd "$(dirname "$0")/.."
VER=${1:?version, e.g. 3.2.0}; MINFROM=${2:-0.0.0}; NOTES=${3:-}
SHORT=v${VER%.*}                       # 3.2.0 -> v3.2
ESPTOOL="python3 $HOME/.platformio/packages/tool-esptoolpy/esptool.py"
BOOT_APP0=$HOME/.platformio/packages/framework-arduinoespressif32/tools/partitions/boot_app0.bin
mkdir -p release
for env in pocket-reo pocket-reo-hardswitch pocket-reo-legacy-pins pocket-reo-wokwi; do
  pio run -e "$env" >/dev/null
  b=.pio/build/$env
  cp "$b/firmware.bin" "release/PocketReo-$SHORT-$env-firmware.bin"
  $ESPTOOL --chip esp32c3 merge_bin -o "release/PocketReo-$SHORT-$env-merged.bin" --flash_mode dio --flash_size 4MB \
    0x0 "$b/bootloader.bin" 0x8000 "$b/partitions.bin" 0xe000 "$BOOT_APP0" 0x10000 "$b/firmware.bin" >/dev/null
  echo "built $env"
done
# The over-the-air package is made from the main board image (the hard-switch build cannot update over the air).
python3 tools/ota_sign.py "release/PocketReo-$SHORT-pocket-reo-firmware.bin" --version "$VER" --min-from "$MINFROM" \
  --notes "$NOTES" --key keys/vendor_private.pem --out "release/PocketReo-$VER.reo"
cp "release/PocketReo-$VER.json" release/update.json
(cd release && sha256sum PocketReo-*.bin PocketReo-*.reo > SHA256SUMS.txt)
echo "release/ ready"
