#!/usr/bin/env bash
# ==============================================================================
# Chicha tu Minecraft — Wrapper de Arranque + Purga Quirúrgica 6:00 AM PET
# ==============================================================================
set -euo pipefail

cd "$(dirname "$0")"
if [[ -z "${JAVA_BIN:-}" ]]; then
  if [[ -x "/usr/lib/jvm/java-25-openjdk/bin/java" ]]; then
    JAVA_BIN="/usr/lib/jvm/java-25-openjdk/bin/java"
  else
    JAVA_BIN="java"
  fi
fi
JVM_MEM="${JVM_MEM:--Xms2G -Xmx4G}"
PURGE_FLAG="world/dimensions/ctm/la_rinconada"

purge_rinconada() {
  echo "[run_server] Purgando chunks de La Rinconada (region, entities, poi, craftengine)..."
  rm -rf "${PURGE_FLAG}/region" "${PURGE_FLAG}/entities" "${PURGE_FLAG}/poi" "${PURGE_FLAG}/craftengine"
  mkdir -p "plugins/ChichaTuMinecraftCore"
  touch "plugins/ChichaTuMinecraftCore/.rinconada_purged"
}

if [[ "${1:-}" == "--purge-rinconada" ]]; then
  purge_rinconada
fi

while true; do
  HOUR_PET="$(TZ=America/Lima date +%H)"
  MIN_PET="$(TZ=America/Lima date +%M)"
  if [[ "$HOUR_PET" == "06" && "$MIN_PET" -le 5 ]]; then
    purge_rinconada
  fi

  echo "[run_server] Iniciando Paper 26.3..."
  "$JAVA_BIN" $JVM_MEM -XX:+UseZGC -jar paper-26.3.jar --nogui || true

  if [[ "${NO_AUTO_RESTART:-0}" == "1" ]]; then
    break
  fi
  echo "[run_server] Servidor detenido. Reiniciando en 5 segundos (Ctrl+C para cancelar)..."
  sleep 5
done
