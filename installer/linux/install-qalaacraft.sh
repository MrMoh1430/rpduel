#!/usr/bin/env bash
# ============================================================
#  Qalaa Craft installer for Linux (Nobara / Fedora / any distro)
#  مثبّت قلعة كرافت للينكس
#  Usage:  ./install-qalaacraft.sh [server-address]
#  Supports: official Minecraft Launcher (native/Flatpak) and Prism Launcher (native/Flatpak)
# ============================================================
set -euo pipefail

SERVER_ADDRESS="${1:-PUT-SERVER-ADDRESS-HERE}"   # admin: put your server address here
SERVER_NAME="Qalaa Craft"
MC_VERSION="1.20.1"
FORGE="47.3.0"
FORGE_ID="${MC_VERSION}-forge-${FORGE}"
MOD_URL="https://github.com/MrMoh1430/rpduel/releases/download/latest/rpduel-1.0.0.jar"
ICON_B64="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"

c()  { printf '\033[1;36m  %s\033[0m\n' "$*"; }
ok() { printf '\033[1;32m  %s\033[0m\n' "$*"; }
die(){ printf '\033[1;31m  X %s\033[0m\n' "$*"; exit 1; }
dl() { if command -v curl >/dev/null; then curl -fL --progress-bar -o "$2" "$1"; else wget -q --show-progress -O "$2" "$1"; fi; }

echo; printf '\033[1;32m   QALAA CRAFT  -  War of the Shards\033[0m\n\n'
TMP="$(mktemp -d)"; trap 'rm -rf "$TMP"' EXIT
echo "$ICON_B64" | base64 -d > "$TMP/qalaacraft.png"
c "Downloading the Qalaa Craft mod...  |  أنزّل مود القلعة..."
dl "$MOD_URL" "$TMP/rpduel-1.0.0.jar"

write_config() { # $1 = game dir
  mkdir -p "$1/mods" "$1/config"
  rm -f "$1"/mods/rpduel-*.jar
  cp "$TMP/rpduel-1.0.0.jar" "$1/mods/"
  printf '[server]\n\t#Address of the Qalaa Craft server\n\taddress = "%s"\n\tname = "%s"\n' "$SERVER_ADDRESS" "$SERVER_NAME" > "$1/config/rpduel-client.toml"
  [ -f "$1/options.txt" ] || echo "lang:ar_sa" > "$1/options.txt"
}

find_java() { # java 17+ : launcher runtime, system, or download Temurin 17
  local j
  for j in "$@" "$(command -v java 2>/dev/null || true)"; do
    [ -n "$j" ] && [ -x "$j" ] || continue
    local v; v="$("$j" -version 2>&1 | head -1 | sed -E 's/.*version "([0-9]+).*/\1/')"
    if [ "${v:-0}" -ge 17 ] 2>/dev/null; then echo "$j"; return; fi
  done
  local dir="$HOME/.cache/qalaacraft/jre17"
  if [ ! -x "$dir/bin/java" ]; then
    c "Downloading Java 17...  |  أنزّل جافا 17..." >&2
    local arch; arch="$(uname -m)"; [ "$arch" = "aarch64" ] && arch=aarch64 || arch=x64
    mkdir -p "$dir"
    dl "https://api.adoptium.net/v3/binary/latest/17/ga/linux/${arch}/jre/hotspot/normal/eclipse" "$TMP/jre.tar.gz" >&2
    tar -xzf "$TMP/jre.tar.gz" -C "$dir" --strip-components=1
  fi
  echo "$dir/bin/java"
}

DONE=0

# ---------------------------------------------------------------- official launcher
for MC in "$HOME/.minecraft" "$HOME/.var/app/com.mojang.Minecraft/.minecraft"; do
  [ -f "$MC/launcher_profiles.json" ] || continue
  c "Official launcher found: $MC  |  لقيت اللانشر الرسمي"
  if [ ! -d "$MC/versions/$FORGE_ID" ]; then
    JAVA="$(find_java "$MC/runtime/java-runtime-gamma/linux/java-runtime-gamma/bin/java")"
    c "Installing Forge (1-3 min)...  |  أثبّت فورج..."
    dl "https://maven.minecraftforge.net/net/minecraftforge/forge/${MC_VERSION}-${FORGE}/forge-${MC_VERSION}-${FORGE}-installer.jar" "$TMP/forge.jar"
    (cd "$TMP" && "$JAVA" -jar forge.jar --installClient "$MC" >/dev/null 2>&1) || true
    if [ ! -d "$MC/versions/$FORGE_ID" ]; then
      c "A Forge window will open: choose 'Install client', set the folder to $MC and press OK."
      (cd "$TMP" && "$JAVA" -jar forge.jar) || true
    fi
    [ -d "$MC/versions/$FORGE_ID" ] || die "Forge was not installed.  |  ما انثبت فورج."
  fi
  GAME="$(dirname "$MC")/.qalaacraft"
  [ "$MC" = "$HOME/.minecraft" ] && GAME="$HOME/.qalaacraft"
  write_config "$GAME"
  cp "$MC/launcher_profiles.json" "$MC/launcher_profiles.json.qalaa-backup"
  python3 - "$MC/launcher_profiles.json" "$GAME" "$FORGE_ID" "$TMP/qalaacraft.png" <<'PY'
import json, sys, base64, datetime
path, game, ver, icon = sys.argv[1:5]
d = json.load(open(path, encoding="utf-8"))
now = datetime.datetime.utcnow().strftime("%Y-%m-%dT%H:%M:%S.000Z")
d.setdefault("profiles", {})["qalaacraft"] = {
    "name": "Qalaa Craft", "type": "custom", "lastVersionId": ver, "gameDir": game,
    "icon": "data:image/png;base64," + base64.b64encode(open(icon, "rb").read()).decode(),
    "javaArgs": "-Xmx4G -XX:+UseG1GC", "created": now, "lastUsed": now}
json.dump(d, open(path, "w", encoding="utf-8"), indent=2, ensure_ascii=False)
PY
  ok "Added profile 'Qalaa Craft' to the official launcher.  |  أضفت بروفايل Qalaa Craft"
  DONE=1
done

# ---------------------------------------------------------------- Prism Launcher
for P in "$HOME/.local/share/PrismLauncher" "$HOME/.var/app/org.prismlauncher.PrismLauncher/data/PrismLauncher"; do
  [ -d "$P" ] || continue
  c "Prism Launcher found: $P  |  لقيت Prism Launcher"
  INST="$P/instances/QalaaCraft"
  mkdir -p "$INST/.minecraft" "$P/icons"
  cp "$TMP/qalaacraft.png" "$P/icons/qalaacraft.png"
  cat > "$INST/mmc-pack.json" <<JSON
{
  "components": [
    { "uid": "net.minecraft", "version": "$MC_VERSION", "important": true },
    { "uid": "net.minecraftforge", "version": "$FORGE" }
  ],
  "formatVersion": 1
}
JSON
  cat > "$INST/instance.cfg" <<CFG
[General]
ConfigVersion=1.2
InstanceType=OneSix
name=Qalaa Craft
iconKey=qalaacraft
OverrideMemory=true
MinMemAlloc=1024
MaxMemAlloc=4096
CFG
  write_config "$INST/.minecraft"
  # desktop shortcut
  if [[ "$P" == *".var/app"* ]]; then EXEC="flatpak run org.prismlauncher.PrismLauncher -l QalaaCraft"; else EXEC="prismlauncher -l QalaaCraft"; fi
  mkdir -p "$HOME/.local/share/applications" "$HOME/.local/share/icons"
  cp "$TMP/qalaacraft.png" "$HOME/.local/share/icons/qalaacraft.png"
  cat > "$HOME/.local/share/applications/qalaacraft.desktop" <<DESK
[Desktop Entry]
Type=Application
Name=Qalaa Craft
Comment=War of the Shards
Exec=$EXEC
Icon=$HOME/.local/share/icons/qalaacraft.png
Categories=Game;
DESK
  ok "Created the 'Qalaa Craft' instance + app menu shortcut.  |  سويت نسخة Qalaa Craft واختصار في قائمة البرامج"
  DONE=1
done

[ "$DONE" = 1 ] || die "No Minecraft launcher found. Install Prism Launcher (flatpak install flathub org.prismlauncher.PrismLauncher) or the official launcher, open it once, then run this again."

echo
ok "DONE! Open your launcher, choose 'Qalaa Craft' and play."
ok "خلصنا! افتح اللانشر، اختر Qalaa Craft والعب."
ok "On the main menu press: Join the Qalaa Server"
echo
