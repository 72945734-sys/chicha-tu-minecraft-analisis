#!/usr/bin/env bash
# ==============================================================================
# Chicha tu Minecraft — Backup Diario Seguro para VPS Linux
# Cron sugerido (America/Lima, 10 min antes de la purga de La Rinconada):
#   50 5 * * * TZ=America/Lima /ruta/servidor/backup_vps.sh >> /ruta/servidor/logs/backup.log 2>&1
# ==============================================================================
set -euo pipefail

export TZ="America/Lima"

SCRIPT_DIR="$(cd "$(dirname "$0")" && pwd)"
SERVER_DIR="${1:-$SCRIPT_DIR}"
BACKUP_DIR="${BACKUP_DIR:-${SERVER_DIR}/backups}"
RETENTION_DAYS="${RETENTION_DAYS:-7}"
STAMP="$(date +%Y-%m-%d_%H%M)"
ARCHIVE_NAME="ctm-backup-${STAMP}.tar.gz"
ARCHIVE_PATH="${BACKUP_DIR}/${ARCHIVE_NAME}"

mkdir -p "$BACKUP_DIR"

TMP_STAGE="$(mktemp -d)"
cleanup() {
  rm -rf "$TMP_STAGE"
}
trap cleanup EXIT

copy_sqlite_safe() {
  local src="$1"
  local rel="$2"
  [[ -f "$src" ]] || return 0
  mkdir -p "${TMP_STAGE}/$(dirname "$rel")"
  if command -v sqlite3 >/dev/null 2>&1; then
    sqlite3 "$src" ".backup '${TMP_STAGE}/${rel}'"
  else
    cp -a "$src" "${TMP_STAGE}/${rel}"
  fi
}

echo "[backup_vps] (${STAMP} PET) Preparando respaldo en ${ARCHIVE_PATH}..."

# 1. Respaldo consistente de SQLite si existen
copy_sqlite_safe "${SERVER_DIR}/plugins/ChichaTuMinecraftCore/ctm.db" "plugins/ChichaTuMinecraftCore/ctm.db"
copy_sqlite_safe "${SERVER_DIR}/plugins/CustomFrames/customframes.db" "plugins/CustomFrames/customframes.db"

# 2. Copiar mundo y configuraciones críticas disponibles
TAR_INPUTS=()
add_if_exists() {
  local rel="$1"
  if [[ -e "${SERVER_DIR}/${rel}" ]]; then
    TAR_INPUTS+=("$rel")
  fi
}

add_if_exists "world"
add_if_exists "plugins/ChichaTuMinecraftCore/economy.yml"
add_if_exists "plugins/ChichaTuMinecraftCore/whitelist.yml"
add_if_exists "plugins/WorldGuard"
add_if_exists "plugins/LuckPerms"

if [[ ${#TAR_INPUTS[@]} -eq 0 && ! -d "${TMP_STAGE}/plugins" ]]; then
  echo "[backup_vps] ERROR: No se encontró mundo ni bases de datos en ${SERVER_DIR}" >&2
  exit 1
fi

# Copiar elementos vivos al staging para incluir las copias SQLite consistentes en un solo .tar.gz
for rel in "${TAR_INPUTS[@]}"; do
  mkdir -p "${TMP_STAGE}/$(dirname "$rel")"
  cp -a "${SERVER_DIR}/${rel}" "${TMP_STAGE}/${rel}"
done

tar -czf "$ARCHIVE_PATH" -C "$TMP_STAGE" .
echo "[backup_vps] Respaldo creado: ${ARCHIVE_PATH} ($(du -h "$ARCHIVE_PATH" | cut -f1))"

# 3. Retención: conservar únicamente los últimos RETENTION_DAYS respaldos
mapfile -t BACKUPS < <(ls -1t "${BACKUP_DIR}"/ctm-backup-*.tar.gz 2>/dev/null || true)
if [[ ${#BACKUPS[@]} -gt "$RETENTION_DAYS" ]]; then
  for old in "${BACKUPS[@]:$RETENTION_DAYS}"; do
    echo "[backup_vps] Eliminando respaldo antiguo: $(basename "$old")"
    rm -f "$old"
  done
fi

echo "[backup_vps] Completado. Respaldos retenidos: $(ls -1 "${BACKUP_DIR}"/ctm-backup-*.tar.gz 2>/dev/null | wc -l)/${RETENTION_DAYS}."
