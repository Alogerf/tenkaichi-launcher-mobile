#!/bin/bash
# Monta o pacote Tenkaichi (mods + config + Forge 47.4.10) a partir do bundled-pack do Launcher PC
set -e
S=/home/alogerf/dmz-tools/stage
P='/home/alogerf/Documentos/Launcher pc/bundled-pack'
OUT=/home/alogerf/dmz-pojav/app_pojavlauncher/src/main/assets/dmz

rm -rf "$S"
mkdir -p "$S/mods" "$S/versions" "$OUT"

cp "$P"/mods/*.jar "$S/mods/"
rm -f "$S"/mods/reforgedplaymod-*.jar
for dir in config defaultconfigs coremods resourcepacks shaderpacks; do
    if [ -d "$P/$dir" ]; then
        cp -r "$P/$dir" "$S/"
    fi
done
if [ -f "$S/config/oculus.properties" ]; then
    sed -i 's/enableShaders=true/enableShaders=false/g' "$S/config/oculus.properties"
fi
for f in servers.dat options.txt; do
    if [ -f "$P/$f" ]; then
        cp "$P/$f" "$S/"
    fi
done

cp -r /home/alogerf/dmz-tools/forge/mc/libraries "$S/"
cp -r /home/alogerf/dmz-tools/forge/mc/versions/1.20.1-forge-47.4.10 "$S/versions/"
cp -r /home/alogerf/dmz-tools/forge/mc/versions/1.20.1 "$S/versions/"

rm -f "$OUT/pack.zip"
cd "$S"
zip -qr -0 "$OUT/pack.zip" .
date +%Y%m%d%H%M%S > "$OUT/version.txt"

echo "Mods count: $(ls "$S/mods" | wc -l)"
echo "Unpacked bytes: $(du -sb "$S" | awk '{print $1}')"
ls -lh "$OUT"
