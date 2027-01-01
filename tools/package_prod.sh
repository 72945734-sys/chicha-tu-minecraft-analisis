#!/usr/bin/env bash
# ==============================================================================
# Chicha tu Minecraft — Empaquetador Limpio de Producción (VPS Linux)
# Uso:
#   ./tools/package_prod.sh
#   ./tools/package_prod.sh --sync user@ip:/ruta/servidor
#   ./tools/package_prod.sh --skip-build
# ==============================================================================
set -euo pipefail

REPO_ROOT="$(cd "$(dirname "$0")/.." && pwd)"
SERVER_SRC="${REPO_ROOT}/server-local"
DIST_ROOT="${REPO_ROOT}/dist"
STAGE_DIR="${DIST_ROOT}/server-prod"
TAR_PATH="${DIST_ROOT}/ctm-prod.tar.gz"

SYNC_TARGET=""
SKIP_BUILD=0

while [[ $# -gt 0 ]]; do
  case "$1" in
    --sync)
      if [[ $# -lt 2 ]]; then
        echo "[package_prod] ERROR: --sync requiere <user@ip:/ruta/servidor>" >&2
        exit 1
      fi
      SYNC_TARGET="$2"
      shift 2
      ;;
    --skip-build)
      SKIP_BUILD=1
      shift
      ;;
    -h|--help)
      echo "Uso: $0 [--sync user@ip:/ruta/servidor] [--skip-build]"
      exit 0
      ;;
    *)
      echo "[package_prod] Argumento desconocido: $1" >&2
      exit 1
      ;;
  esac
done

if [[ "$SKIP_BUILD" -eq 0 ]]; then
  echo "[package_prod] Compilando y ejecutando tests de custom-frames..."
  (cd "${REPO_ROOT}/custom-frames" && ./gradlew test deployPlugin --no-daemon)

  echo "[package_prod] Compilando y ejecutando tests de plugin-core..."
  (cd "${REPO_ROOT}/plugin-core" && ./gradlew test deployPlugin --no-daemon)
else
  echo "[package_prod] --skip-build activo: omitiendo compilación Gradle."
fi

echo "[package_prod] Preparando ${STAGE_DIR}..."
rm -rf "$STAGE_DIR"
mkdir -p "${STAGE_DIR}/plugins" "${STAGE_DIR}/world/datapacks/ctm_world"

# 1. Archivos raíz del servidor
ROOT_FILES=(
  "run_server.sh"
  "eula.txt"
  "server.properties"
  "bukkit.yml"
  "spigot.yml"
  "commands.yml"
  "wepif.yml"
  "allowed_symlinks.txt"
)
for f in "${ROOT_FILES[@]}"; do
  if [[ -f "${SERVER_SRC}/${f}" ]]; then
    cp -a "${SERVER_SRC}/${f}" "${STAGE_DIR}/${f}"
  fi
done
if [[ -f "${STAGE_DIR}/run_server.sh" ]]; then
  chmod +x "${STAGE_DIR}/run_server.sh"
fi

# Script de backup diario en raíz del servidor
cp -a "${REPO_ROOT}/tools/backup_vps.sh" "${STAGE_DIR}/backup_vps.sh"
chmod +x "${STAGE_DIR}/backup_vps.sh"

# Configs de Paper
if [[ -d "${SERVER_SRC}/config" ]]; then
  cp -a "${SERVER_SRC}/config" "${STAGE_DIR}/config"
fi

# 2. JARs de plugins (terceros + compilados propios)
shopt -s nullglob
for jar in "${SERVER_SRC}/plugins/"*.jar; do
  cp -a "$jar" "${STAGE_DIR}/plugins/"
done
shopt -u nullglob

CORE_JAR="${REPO_ROOT}/plugin-core/build/libs/ChichaTuMinecraftCore.jar"
FRAMES_JAR="${REPO_ROOT}/custom-frames/build/libs/CustomFrames.jar"
[[ -f "$CORE_JAR" ]] && cp -a "$CORE_JAR" "${STAGE_DIR}/plugins/ChichaTuMinecraftCore.jar"
[[ -f "$FRAMES_JAR" ]] && cp -a "$FRAMES_JAR" "${STAGE_DIR}/plugins/CustomFrames.jar"

# 3. Configs limpias de plugins (sin .db, caches ni modelos demo)
copy_tree_clean() {
  local src="$1"
  local dst="$2"
  shift 2
  [[ -d "$src" ]] || return 0
  mkdir -p "$dst"
  if command -v rsync >/dev/null 2>&1; then
    rsync -a "$@" "$src/" "$dst/"
  else
    cp -a "$src/." "$dst/"
  fi
}

copy_tree_clean "${SERVER_SRC}/plugins/ChichaTuMinecraftCore" "${STAGE_DIR}/plugins/ChichaTuMinecraftCore" \
  --exclude="*.db" --exclude="*.db-wal" --exclude="*.db-shm" --exclude="*.sqlite"
copy_tree_clean "${SERVER_SRC}/plugins/CustomFrames" "${STAGE_DIR}/plugins/CustomFrames" \
  --exclude="*.db" --exclude="*.db-wal" --exclude="*.db-shm" --exclude="cache/"

# CraftEngine (config + resources/ctm solamente)
if [[ -d "${SERVER_SRC}/plugins/CraftEngine" ]]; then
  mkdir -p "${STAGE_DIR}/plugins/CraftEngine/resources"
  for cf in config.yml commands.yml; do
    [[ -f "${SERVER_SRC}/plugins/CraftEngine/${cf}" ]] && cp -a "${SERVER_SRC}/plugins/CraftEngine/${cf}" "${STAGE_DIR}/plugins/CraftEngine/${cf}"
  done
  copy_tree_clean "${SERVER_SRC}/plugins/CraftEngine/resources/ctm" "${STAGE_DIR}/plugins/CraftEngine/resources/ctm" \
    --exclude="*.db" --exclude="*.spv"
fi

# BetterModel (config + models sin modelos demo)
if [[ -d "${SERVER_SRC}/plugins/BetterModel" ]]; then
  mkdir -p "${STAGE_DIR}/plugins/BetterModel"
  [[ -f "${SERVER_SRC}/plugins/BetterModel/config.yml" ]] && cp -a "${SERVER_SRC}/plugins/BetterModel/config.yml" "${STAGE_DIR}/plugins/BetterModel/config.yml"
  copy_tree_clean "${SERVER_SRC}/plugins/BetterModel/models" "${STAGE_DIR}/plugins/BetterModel/models" \
    --exclude="blue_wizard.bbmodel" --exclude="demon_knight.bbmodel"
fi

# BetterHud (sin .users/, build/, cache/, shaders/ temporales)
copy_tree_clean "${SERVER_SRC}/plugins/BetterHud" "${STAGE_DIR}/plugins/BetterHud" \
  --exclude=".users/" --exclude="build/" --exclude="cache/" --exclude="lang/" --exclude="shaders/" --exclude="version.txt"

# WorldEdit (config + schematics)
if [[ -d "${SERVER_SRC}/plugins/WorldEdit" ]]; then
  mkdir -p "${STAGE_DIR}/plugins/WorldEdit"
  [[ -f "${SERVER_SRC}/plugins/WorldEdit/config.yml" ]] && cp -a "${SERVER_SRC}/plugins/WorldEdit/config.yml" "${STAGE_DIR}/plugins/WorldEdit/config.yml"
  copy_tree_clean "${SERVER_SRC}/plugins/WorldEdit/schematics" "${STAGE_DIR}/plugins/WorldEdit/schematics"
fi

# Otros plugins de configuración
copy_tree_clean "${SERVER_SRC}/plugins/WorldGuard" "${STAGE_DIR}/plugins/WorldGuard"
copy_tree_clean "${SERVER_SRC}/plugins/Essentials" "${STAGE_DIR}/plugins/Essentials" \
  --exclude="userdata/" --exclude="usermap.bin" --exclude="uuids.bin"
copy_tree_clean "${SERVER_SRC}/plugins/LuckPerms" "${STAGE_DIR}/plugins/LuckPerms" \
  --exclude="*.db" --exclude="*.db-wal" --exclude="*.db-shm" --exclude="*.sqlite"
# QuickShop-Hikari y zAuctionHouse RETIRADOS: el comercio P2P vive unificado en /mercado (ChichaTuMinecraftCore)
copy_tree_clean "${SERVER_SRC}/plugins/zMenu" "${STAGE_DIR}/plugins/zMenu"
copy_tree_clean "${SERVER_SRC}/plugins/FancyNpcs" "${STAGE_DIR}/plugins/FancyNpcs" \
  --exclude="logs/" --exclude=".data/"
copy_tree_clean "${SERVER_SRC}/plugins/BetterTeams" "${STAGE_DIR}/plugins/BetterTeams" \
  --exclude="teams.yml" --exclude="teamsBACKUP.yml"
copy_tree_clean "${SERVER_SRC}/plugins/Chunky" "${STAGE_DIR}/plugins/Chunky"
copy_tree_clean "${SERVER_SRC}/plugins/PlaceholderAPI" "${STAGE_DIR}/plugins/PlaceholderAPI"
copy_tree_clean "${SERVER_SRC}/plugins/Vault" "${STAGE_DIR}/plugins/Vault"

# Limpieza defensiva adicional (por si no hubo rsync en el entorno)
find "$STAGE_DIR" -type f \( \
  -name "*.db" -o -name "*.db-wal" -o -name "*.db-shm" -o -name "*.sqlite" \
  -o -name "*.log" -o -name "*.java" -o -name "*.py" -o -name "*.spv" \
  -o -name ".gitkeep" -o -name "ops.json" -o -name "usercache.json" \
  -o -name "blue_wizard.bbmodel" -o -name "demon_knight.bbmodel" \
\) -delete
rm -rf \
  "${STAGE_DIR}/plugins/BetterHud/.users" \
  "${STAGE_DIR}/plugins/BetterHud/build" \
  "${STAGE_DIR}/plugins/BetterHud/cache" \
  "${STAGE_DIR}/plugins/BetterHud/lang" \
  "${STAGE_DIR}/plugins/BetterHud/shaders" \
  "${STAGE_DIR}/plugins/BetterHud/version.txt" \
  "${STAGE_DIR}/plugins/CustomFrames/cache" \
  "${STAGE_DIR}/plugins/Essentials/userdata" \
  "${STAGE_DIR}/plugins/FancyNpcs/logs" \
  "${STAGE_DIR}/plugins/FancyNpcs/.data"

# 4. Datapack oficial -> world/datapacks/ctm_world/
copy_tree_clean "${REPO_ROOT}/datapack-world" "${STAGE_DIR}/world/datapacks/ctm_world" --exclude=".gitkeep"
find "${STAGE_DIR}/world/datapacks/ctm_world" -name ".gitkeep" -delete

# 5. Empaquetar tar.gz
rm -f "$TAR_PATH"
tar -czf "$TAR_PATH" -C "$STAGE_DIR" .
echo "[package_prod] Paquete listo: ${TAR_PATH} ($(du -h "$TAR_PATH" | cut -f1))"

# 6. Sincronización segura opcional hacia el VPS (nunca pisa estado vivo)
if [[ -n "$SYNC_TARGET" ]]; then
  if ! command -v rsync >/dev/null 2>&1; then
    echo "[package_prod] ERROR: rsync no está instalado en este sistema." >&2
    exit 1
  fi
  echo "[package_prod] Sincronizando con ${SYNC_TARGET} (protegiendo archivos vivos del VPS)..."
  rsync -avz \
    --exclude="plugins/ChichaTuMinecraftCore/economy.yml" \
    --exclude="plugins/ChichaTuMinecraftCore/whitelist.yml" \
    --exclude="plugins/ChichaTuMinecraftCore/config.yml" \
    --exclude="plugins/WorldGuard/" \
    --exclude="plugins/LuckPerms/" \
    --exclude="plugins/FancyNpcs/" \
    --exclude="run_server.sh" \
    --exclude="server.properties" \
    --exclude="plugins/CraftEngine/config.yml" \
    --exclude="world*/" \
    --exclude="*.db" \
    --exclude="*.db-wal" \
    --exclude="*.db-shm" \
    --exclude="ops.json" \
    --exclude="usercache.json" \
    --exclude="logs/" \
    --exclude="backups/" \
    "${STAGE_DIR}/" "${SYNC_TARGET}/"

  # Sincronizar únicamente el datapack dentro de world/datapacks/ctm_world sin tocar chunks del mundo
  rsync -avz \
    "${STAGE_DIR}/world/datapacks/ctm_world/" "${SYNC_TARGET}/world/datapacks/ctm_world/"

  echo "[package_prod] Sincronización completada. Reinicia Paper en el VPS con 'stop' para cargar los cambios."
fi
