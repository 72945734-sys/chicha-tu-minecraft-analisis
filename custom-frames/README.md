# CustomFrames (Paper 26.3 · Chicha tu Minecraft)

Plugin independiente para crear cuadros de imágenes estáticas (`PNG`/`JPG`) y `GIF` animados en paredes de Item Frames / Glow Item Frames, con economía **Vault**, protección **WorldGuard**, renderizado por paquetes **PacketEvents** (`radio 24 bloques`), protección **Anti-SSRF** y persistencia **SQLite + caché `.cfbin.gz`**.

## Requisitos
- **PaperMC / Purpur `26.3`** · **Java `25`**
- **Vault** (obligatorio, ej. `VaultUnlocked` + `EssentialsX`)
- **PacketEvents** (recomendado para streaming asíncrono de GIFs a 20 TPS)
- **WorldGuard** (opcional, recomendado para validar permisos de construcción)

## Compilación e instalación
```bash
cd custom-frames
./gradlew build
```
Esto compila, ejecuta las pruebas unitarias JUnit y copia automáticamente `CustomFrames.jar` en `server-local/plugins/CustomFrames.jar`.

## Comandos y permisos
- `/cuadro crear <nombre> <url> <ancho> <alto>` — Crea un cuadro mirando una pared de marcos (`customframes.use`).
- `/cuadro lista` — Lista tus cuadros activos y cupos (`0/2` a `2/2`).
- `/cuadro eliminar <nombre>` — Limpia los marcos, libera 1 cupo y aplica reembolso configurable.
- `/cuadro reload` — Recarga `config.yml` y `messages.yml` (`customframes.admin`).
- Permiso `customframes.bypass.limit`: omite el límite de 2 cuadros simultáneos.
