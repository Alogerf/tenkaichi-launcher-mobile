#!/bin/bash
# Monta o pacote Tenkaichi Mobile BLINDADO (mods compativeis Android + config + Forge 47.4.10 + MC 1.20.1)
set -e
S=/home/alogerf/dmz-tools/stage
MODS_SRC=/home/alogerf/dmz-tools/gh-sync/mods-repo/client/mods
if [ ! -d "$MODS_SRC" ]; then
    MODS_SRC='/home/alogerf/Documentos/Launcher pc/bundled-pack/mods'
fi
P=/home/alogerf/dmz-tools/gh-sync/pc-launcher/bundled-pack
if [ ! -d "$P" ]; then
    P='/home/alogerf/Documentos/Launcher pc/bundled-pack'
fi
OUT=/home/alogerf/dmz-pojav/app_pojavlauncher/src/main/assets/dmz

rm -rf "$S"
mkdir -p "$S/mods" "$S/versions" "$OUT"

cp "$MODS_SRC"/*.jar "$S/mods/"
# Remove ReplayMod (PC-only, bundles lwjgl-tinyexr x64 which crashes JPMS on Pojav)
rm -f "$S"/mods/reforgedplaymod-*.jar
# WorldEdit roda no servidor; no celular só pesa
rm -f "$S"/mods/worldedit-mod-*.jar

for dir in config defaultconfigs coremods resourcepacks; do
    if [ -d "$P/$dir" ]; then
        cp -r "$P/$dir" "$S/"
    fi
done
for f in servers.dat options.txt; do
    if [ -f "$P/$f" ]; then
        cp "$P/$f" "$S/"
    fi
done

# Strip PC-only client mods from tenkaichi-modpack-1.0.0.jar Jar-in-Jar
python3 - <<'EOF'
import json, os, zipfile

jar_path = "/home/alogerf/dmz-tools/stage/mods/tenkaichi-modpack-1.0.0.jar"
tmp_path = jar_path + ".tmp"
DROP_PREFIXES = (
    "oculus-",
    "embeddium-",
    "Forgematica-",
    "MaFgLib-",
    "Kyoyu-",
    "dynamic-fps-",
    "jcpp-",
    "Jade-",
)

with zipfile.ZipFile(jar_path, "r") as zin, zipfile.ZipFile(tmp_path, "w", zipfile.ZIP_DEFLATED) as zout:
    removed = []
    for item in zin.infolist():
        name = item.filename
        if name.startswith("META-INF/jarjar/") and name.endswith(".jar"):
            base = os.path.basename(name)
            if base.startswith(DROP_PREFIXES):
                removed.append(name)
                continue
        if name == "META-INF/jarjar/metadata.json":
            meta = json.loads(zin.read(name).decode("utf-8"))
            before = len(meta.get("jars", []))
            meta["jars"] = [
                j for j in meta.get("jars", [])
                if not os.path.basename(j.get("path", "")).startswith(DROP_PREFIXES)
            ]
            print(f"metadata.json filtered: {before} -> {len(meta['jars'])} jars")
            zout.writestr(item, json.dumps(meta, indent=2).encode("utf-8"))
            continue
        zout.writestr(item, zin.read(name))

os.replace(tmp_path, jar_path)
print("Removed Jar-in-Jar entries:", removed)
EOF

# Remove obsolete desktop configs & shaderpacks
rm -rf "$S/shaderpacks" \
       "$S/resourcepacks/DMZ HD Texturepack 2.1.zip" \
       "$S/config/oculus.properties" \
       "$S/config/embeddium-"* \
       "$S/config/forgematica"* \
       "$S/config/mafglib.json" \
       "$S/config/dynamic_fps.json"

# Force earlyWindowControl = false (prevents GL 4.6 context crash on Samsung Xclipse/ANGLE/Mali)
if [ -f "$S/config/fml.toml" ]; then
    sed -i 's/earlyWindowControl *= *true/earlyWindowControl = false/g' "$S/config/fml.toml"
fi

# Mobile-safe options.txt overrides
if [ -f "$S/options.txt" ]; then
    python3 - <<'EOF'
p = "/home/alogerf/dmz-tools/stage/options.txt"
overrides = {
    "fullscreen": "false",
    "pauseOnLostFocus": "false",
    "mipmapLevels": "0",
    "entityShadows": "false",
    "renderDistance": "5",
    "simulationDistance": "5",
    "particles": "1",
    "graphicsMode": "0",
    "clouds": '"false"',
    "resourcePacks": '["vanilla","mod_resources","dmz_dragonballs_runtime","file/shuruis_dmz_resources.zip"]',
}
with open(p, "r", encoding="utf-8") as f:
    lines = f.read().splitlines()
seen = set()
out = []
for line in lines:
    if ":" in line:
        k = line.split(":", 1)[0]
        if k in overrides:
            out.append(f"{k}:{overrides[k]}")
            seen.add(k)
            continue
    out.append(line)
for k, v in overrides.items():
    if k not in seen:
        out.append(f"{k}:{v}")
with open(p, "w", encoding="utf-8") as f:
    f.write("\n".join(out) + "\n")
print("Patched mobile options.txt")
EOF
fi

cp -r /home/alogerf/dmz-tools/forge/mc/libraries "$S/"
cp -r /home/alogerf/dmz-tools/forge/mc/versions/1.20.1-forge-47.4.10 "$S/versions/"
cp -r /home/alogerf/dmz-tools/forge/mc/versions/1.20.1 "$S/versions/"

rm -f "$OUT/pack.zip"
cd "$S"
zip -qr -6 "$OUT/pack.zip" .
date +%Y%m%d%H%M%S > "$OUT/version.txt"

echo "Mods count: $(ls "$S/mods" | wc -l)"
echo "Unpacked bytes: $(du -sb "$S" | awk '{print $1}')"
ls -lh "$OUT"
