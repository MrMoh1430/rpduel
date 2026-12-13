#!/usr/bin/env bash
# ============================================================
#  Qalaa Craft server setup for Linux  |  تجهيز سيرفر القلعة
#  Usage: put this in an empty folder and run  ./setup-server.sh
# ============================================================
set -euo pipefail
cd "$(dirname "$0")"
MC_VERSION="1.20.1"; FORGE="47.3.0"
MOD_URL="https://github.com/MrMoh1430/rpduel/releases/download/latest/rpduel-1.0.0.jar"
c()  { printf '\033[1;36m  %s\033[0m\n' "$*"; }
dl() { if command -v curl >/dev/null; then curl -fL --progress-bar -o "$2" "$1"; else wget -q --show-progress -O "$2" "$1"; fi; }

# Java 17 (local copy if the system has none)
JAVA=""
if command -v java >/dev/null; then
  v="$(java -version 2>&1 | head -1 | sed -E 's/.*version "([0-9]+).*/\1/')"
  [ "${v:-0}" -eq 17 ] 2>/dev/null && JAVA="$(command -v java)"
fi
if [ -z "$JAVA" ]; then
  if [ ! -x java17/bin/java ]; then
    c "Downloading Java 17..."
    arch="$(uname -m)"; [ "$arch" = "aarch64" ] && arch=aarch64 || arch=x64
    mkdir -p java17
    dl "https://api.adoptium.net/v3/binary/latest/17/ga/linux/${arch}/jre/hotspot/normal/eclipse" jre.tar.gz
    tar -xzf jre.tar.gz -C java17 --strip-components=1 && rm jre.tar.gz
  fi
  JAVA="$PWD/java17/bin/java"
fi

if [ ! -f run.sh ]; then
  c "Installing Forge server ${MC_VERSION}-${FORGE}..."
  dl "https://maven.minecraftforge.net/net/minecraftforge/forge/${MC_VERSION}-${FORGE}/forge-${MC_VERSION}-${FORGE}-installer.jar" forge-installer.jar
  "$JAVA" -jar forge-installer.jar --installServer
  rm -f forge-installer.jar forge-installer.jar.log
fi

mkdir -p mods
c "Downloading the Qalaa Craft mod..."
dl "$MOD_URL" mods/rpduel-1.0.0.jar
echo "eula=true" > eula.txt
grep -q -- "-Xmx" user_jvm_args.txt 2>/dev/null || echo "-Xmx4G" >> user_jvm_args.txt
[ -f server.properties ] || cat > server.properties <<PROPS
motd=§bQalaa Craft §7- §6War of the Shards
online-mode=true
pvp=true
difficulty=normal
max-players=30
spawn-protection=0
PROPS

cat > start.sh <<START
#!/usr/bin/env bash
cd "\$(dirname "\$0")"
export PATH="$(dirname "$JAVA"):\$PATH"
exec ./run.sh nogui
START
chmod +x start.sh run.sh 2>/dev/null || true

echo
printf '\033[1;32m  Done!  Start the server:  ./start.sh\033[0m\n'
printf '\033[1;32m  خلصنا! شغّل السيرفر:  ./start.sh\033[0m\n'
echo "  Then type in the console:  op YOUR_NAME"
echo "  Open the port on Nobara/Fedora:  sudo firewall-cmd --add-port=25565/tcp --permanent && sudo firewall-cmd --reload"
