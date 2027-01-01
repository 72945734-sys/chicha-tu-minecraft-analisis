# Bitácora Técnica de Despliegue al VPS — Chicha tu Minecraft

Registro auditado de **todo lo que ocurrió y se ajustó** durante el montaje en producción sobre el VPS Linux (**Ubuntu 24.04 LTS · 3 vCPU AMD Ryzen 9 9950X · 12 GB RAM / 11 GiB utilizables · Paper 26.3 · Java 25**), diferenciando claramente entre **cambios subidos al repositorio GitHub** y **ajustes aplicados únicamente en el servidor VPS (`/opt/chicha-mc`)**.

---

## 1. Cambios Subidos al Repositorio GitHub

### 1.1 Orden de compilación en `tools/package_prod.sh` (Commit `03a8a9a`)
- **Qué pasó:** Al ejecutar `./tools/package_prod.sh` en un clon limpio en el VPS, `plugin-core` falló en `:compileJava` porque `PhoneManager.java` y `PhoneGuiManager.java` importan `com.elfr8d.customframes.CustomFramesPlugin` y `FrameRecord`, y `CustomFrames.jar` todavía no existía dentro de `server-local/plugins/`.
- **Solución aplicada:** Se reordenó `tools/package_prod.sh` para compilar y desplegar primero `custom-frames` (`./gradlew test deployPlugin --no-daemon`) y luego `plugin-core` (`./gradlew test deployPlugin --no-daemon`).
- **Resultado:** Ambos módulos compilaron con **`BUILD SUCCESSFUL`** bajo Temurin JDK 25 y pasaron todas las pruebas JUnit (`EconomyConfigTest`, `NickWhitelistManagerTest`, `CombatMathTest`, `EconomyMathTest`, `WorldPersistenceTest`), generando `dist/ctm-prod.tar.gz` (`65 MB`).

### 1.2 Fusión de cambios paralelos en VPS + Balance de Jobs (2026-12-09)
- **Qué pasó:** El `2026-12-09 19:20 PET` se subió directamente al VPS un `ChichaTuMinecraftCore.jar` compilado desde un repo local previo al commit `eed65a1`, lo que sobrescribió temporalmente el balance de `jobs.payouts.*` y los anti-exploits en `JobManager` / `EconomyConfig`, aunque incorporó mejoras legítimas nuevas (`JobPerksManager`, `AuthBridge`, fix de `RIGHT_CLICK_AIR` en listeners de interacción sin `ignoreCancelled = true`, bandera `.rinconada_purged` + reintento de pegado en `RinconadaResetManager`) y ajustes reales en el VPS (topes diarios `8000 / 200 / 20000` en `economy.yml`, `server-icon.png`, spawn real en `config.yml`, regiones reales en `WorldGuard` y posiciones/skins finales en `FancyNpcs/npcs.yml`).
- **Solución aplicada:** Se extrajeron e integraron todas las mejoras Java del compañero sobre `eed65a1` (preservando el balance de menas y los anti-exploits), se sincronizaron al repositorio las configs válidas del VPS (manteniendo fuera secretos, IPs de VPS, `.jar`, `.db` y `whitelist.yml` privada), se recompiló/probó el JAR unificado y se desplegó limpiamente en `/opt/chicha-mc`.
- **Regla operativa:** Ejecutar siempre `git pull origin main` antes de compilar `ChichaTuMinecraftCore.jar` o subir cambios directos al VPS para evitar regresiones cruzadas.

### 1.3 Auditoría Anti-Exploit y Blindaje en Producción — Fases 1, 2 y 3 (2026-12-10, Commit `d420f84`)
- **Qué pasó:** Se auditó todo el código (`plugin-core`, `custom-frames`), `CraftEngine` y configuraciones activas del VPS (`docs/PLAN_AUDITORIA_ANTI_EXPLOIT.md`), detectando 15 vectores de progresión acelerada y bypass (desfase de `economy.yml` de `7fea093`, TPs gratis 0s en `EssentialsX`/`BetterTeams`, `/team echest` y `/team deposit` gratis, `anti-xray` en modo 1 sin ofuscar menas custom, bloques colocados solo en RAM, pagos de mobs de La Rinconada sin tope diario, cheeseo de jefes en botes y límites de cuadros/homes por rango inactivos).
- **Solución aplicada (100% desplegada):**
  - **En caliente (VPS + repo):** sincronizada curva Anti-Rush (`6,000 → 12,000 S/` jobs, `5,000 S/` `/vender`), ajustado `/vender` anti-AFK (`COPPER_INGOT: 0.6`, `IRON_INGOT: 2.5`, `GOLD_INGOT: 4.0`, `SUGAR_CANE: 0.35`, `PUMPKIN: 0.6`, `MELON_SLICE: 0.25`, `dynamic_step_items: 320`), `zAuctionHouse` al `8%` + filtro `ctm:`, `EssentialsX` (`teleport-delay: 5`, `teleport-cooldown: 30`, `min-money: 0`, tiers `n1..n5`), `LuckPerms` (retirados `/tpa`/`/spawn` gratis de `default`), `BetterTeams` (`echest/deposit/withdraw/warp: false`, `tpDelay: 5`, `noMove: true`) y `AuthMe` (`teleportUnAuthedToSpawn: true`, `minPasswordLength: 8`).
  - **Compilado y desplegado (`CustomFrames.jar` `73K` + `ChichaTuMinecraftCore.jar` `416K`):** persistencia de bloques en `Chunk` PDC, mobs de La Rinconada sujetos al tope diario + anti-grinder, guardián de `La Rinconada` en TP/comandos, anti-botes y reparto escalado (máx. 2 núcleos) en jefes, `/bounty` en SQLite con reembolso 90% y bloqueo de clanes, Combat-Tag con proyectiles, *remove-before-grant* en `/recompensas` y Lápidas, caché RAM en `DatabaseManager`, `AuthBridge` en comandos, `essentials.sethome.multiple.n<rank>` y límite por rango en `CustomFrames`.
  - **Anti-Xray y CraftEngine:** `paper-world-defaults.yml` actualizado a `engine-mode: 3` (`max-block-height: 96`, `lava-obscures: true`, `note_block`), `nerf-pigmen-from-nether-portals: true`, `ores_populator.yml` con exposición reducida y armas Reliquia T3 migradas a `smithing_transform`.
- **Resultado:** `BUILD SUCCESSFUL` en ambos módulos JUnit (`8s` y `7s`) y arranque limpio en `/opt/chicha-mc` (`Done (23.005s)!`, `0` errores).

---

## 2. Ajustes Realizados Únicamente en el VPS (`/opt/chicha-mc` y `/opt/chicha-build`)

### 2.1 Compilación de `BetterTeams 5.1.9` desde su repositorio oficial
- **Qué pasó:**
  1. La descarga automatizada desde SpigotMC devolvió `403 Forbidden` (protección anti-bot) y Modrinth `zYu5LsOD` correspondía a otro proyecto Fabric.
  2. Al clonar el tag oficial `5.1.9` de `booksaw/BetterTeams` y compilarlo con Maven en el VPS:
     - Falló por la dependencia opcional `com.songoda:UltimateClaims:3.1.0` (el repositorio Maven `repo.songoda.com` ya no está disponible).
     - Falló en JDK 25 porque Lombok en `5.1.9` requería Java 21 (como indica su workflow oficial).
- **Solución aplicada (temporal en `/tmp/bt-src`, ya eliminado):**
  - Se retiró únicamente la integración opcional no usada `UltimateClaimsManager` (en este servidor las parcelas se gestionan con `WorldGuard` + `ClaimManager`), se instaló temporalmente `openjdk-21-jdk-headless` y `maven`, y se compiló el shaded JAR oficial `BetterTeams-5.1.9.jar` (`2.3 MB`).
  - Tras validar el `.jar` con `jar tf`, se desinstalaron `openjdk-21-jdk-headless` y `maven` dejando únicamente **Temurin JDK `25.0.5.1`** en el VPS.

### 2.2 Extracción de packs base de `CraftEngine 26.11` y limpieza de `_index.json`
- **Qué pasó:**
  1. En el primer arranque, CraftEngine reportó errores de plantillas (`Invalid template 'default:loot_table/ore'`, `default:loot_table/self`, `default:loot_table/furniture`, `default:settings/deepslate_ore`) y, como consecuencia, no registró los 5 bloques de menas (`ctm:cobalt_ore`, `ctm:titanium_ore`, `ctm:tungsten_ore`, `ctm:osmium_ore`, `ctm:iridium_ore`) en `ores_populator.yml`.
  2. **Causa raíz:** Al existir ya la carpeta `plugins/CraftEngine/resources/ctm/` en un servidor limpio, CraftEngine omite extraer automáticamente del `.jar` sus packs internos (`default_templates`, `internal`, `legacy_armor`, `remove_shulker_head`, los cuales están en `.gitignore`).
  3. Al extraer esos 4 packs con `unzip`, también se copiaron archivos internos de manifiesto `_index.json`, lo que provocó el aviso `Duplicated files Found` entre `internal/resourcepack/_index.json` y `remove_shulker_head/resourcepack/_index.json`.
- **Solución aplicada:**
  - Se extrajeron desde `plugins/craft-engine-paper-plugin-26.11.jar` únicamente `resources/default_templates/*`, `resources/internal/*`, `resources/legacy_armor/*` y `resources/remove_shulker_head/*` (sin `default_assets`).
  - Se eliminaron todos los `_index.json` dentro de esos 4 directorios extraídos.
  - Se ejecutó la recarga en orden estricto (`bettermodel reload` → `betterhud reload` → `ce reload all`).
- **Resultado:** **`0` errores y `0` advertencias**: cargó `72` templates, `108` imágenes, `131` ítems, `21` bloques, `8` muebles 3D, `5` `placed_features` y generó/alojó `resource_pack.zip` (`6.8 MB`) en el puerto `8163`.

### 2.3 Ruta correcta de `maxRegPerIp` en `AuthMeReloaded 6.0.1-Paper`
- **Qué pasó:** Tras generar `plugins/AuthMe/config.yml` en el primer arranque controlado (`NO_AUTO_RESTART=1`), se verificó que en AuthMe `6.0.1-Paper` la clave `maxRegPerIp` vive bajo **`settings.restrictions.maxRegPerIp`** (valor por defecto `1`) y no bajo `settings.registration`.
- **Solución aplicada:** Se configuró `settings.restrictions.maxRegPerIp: 2` junto con `passwordHash: BCRYPT`, `allowMovement: false`, `allowChat: false`, `allowCommands: [/login, /register, /l, /reg]`, `kickNonRegistered: false`, `sessions.enabled: true` y `sessions.timeout: 10`.

### 2.4 `Spark` nativo en Paper `26.3` (sin JAR extra)
- **Qué pasó:** Paper `26.3` ya integra **Spark** de forma nativa (configurado con `spark.enabled: true` en `server-local/config/paper-global.yml`).
- **Decisión:** No se descargó un JAR externo adicional de Spark para evitar duplicidad de plugin.

### 2.5 Ajuste de RAM JVM (`-Xms6G -Xmx8G`) y limpieza Día 0 en `/opt/chicha-mc`
- **Memoria JVM:** Como el VPS cuenta con `11 GiB` de RAM utilizable y `0` swap, se ajustó `run_server.sh` a `JVM_MEM="${JVM_MEM:--Xms6G -Xmx8G}"` con `-XX:+UseZGC`, dejando ~`3 GiB` libres para el sistema operativo, ZGC, CraftEngine y Chunky.
- **Limpieza Día 0:** Se eliminó `plugins/WorldGuard/worlds/world/regions.yml` (región residual de pruebas), se configuró `CraftEngine/config.yml` → `self-host.ip: "<IP_VPS>"`, se mantuvo `whitelist.yml` activa (`elfr8d`) y se verificaron `online-mode=false`, `enforce-secure-profile=false`, `gamemode=survival`, `difficulty=hard` y `white-list=false` en `server.properties`.

### 2.6 Validación de arranque, `cron`, `Chunky` y conectividad externa
- **Permisos y recarga:** Se asignó `op elfr8d` y los **17 permisos base** de `LuckPerms` al grupo `default` (0 permisos admin).
- **Respaldo automático:** Configurado `cron` diario a las `05:50 AM PET` (`TZ=America/Lima`) ejecutando `/opt/chicha-mc/backup_vps.sh`; prueba manual exitosa (`ctm-backup-2026-12-08_2249.tar.gz`, `23 MB`).
- **Pregeneración:** `Chunky` iniciado en `minecraft:overworld` con radio `3000`.
- **Conectividad:** Puertos `25565/tcp` y `8163/tcp` verificados en estado `LISTEN` dentro del VPS y `OPEN` desde el exterior.

---

## 3. Versiones Exactas Instaladas en el VPS

| Componente / Plugin | Versión Exacta | Origen |
| :--- | :--- | :--- |
| **Paper** | `26.3` (build `273`) | PaperMC Fill v3 |
| **Java** | Temurin `25.0.5.1+2-LTS` | Adoptium APT (`noble`) |
| **ChichaTuMinecraftCore** | `1.0.0` | Compilado en VPS desde `plugin-core/` |
| **CustomFrames** | `1.0.0` | Compilado en VPS desde `custom-frames/` |
| **CraftEngine** | `26.11` | Modrinth (`craftengine`) |
| **BetterModel** | `3.8.0` | Modrinth (`bettermodel`) |
| **BetterHud** | `2.2.0-SNAPSHOT-449` | Modrinth (`betterhud2`) |
| **VaultUnlocked** | `2.20.3` | Modrinth (`vaultunlocked`) |
| **EssentialsX** | `2.22.1-dev+29-f25c56a` | CI Oficial `ci.ender.zone` |
| **LuckPerms** | `v5.5.71` | Modrinth (`luckperms`) |
| **WorldEdit** | `7.4.6+7648-00664b0` | Modrinth (`worldedit`) |
| **WorldGuard** | `7.0.21+2424-da30a99` | Modrinth (`worldguard`) |
| **BetterTeams** | `5.1.9` | Tag oficial GitHub (sin `UltimateClaims`) |
| **FancyNpcs** | `2.12.1+383` | Modrinth (`fancynpcs`) |
| **zMenu** | `1.1.2.1` | Modrinth (`zmenu`) |
| **PlaceholderAPI** | `2.12.3` | Modrinth (`placeholderapi`) |
| **PacketEvents** | `2.14.0` | Modrinth (`packetevents`) |
| **Chunky** | `1.5.66` | Modrinth (`chunky`) |
| **AuthMeReloaded** | `6.0.1-b2770` (`Paper`) | GitHub Releases (`AuthMe/AuthMeReloaded`) |
| **SkinsRestorer** | `15.12.6` | Modrinth (`skinsrestorer`) |
| **CoreProtect** | `24.1` (`CE`) | Modrinth (`coreprotect`) |
