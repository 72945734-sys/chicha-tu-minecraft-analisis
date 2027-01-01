# Guía de Despliegue Día 0 y Operación en VPS — Chicha tu Minecraft

Guía operativa para levantar **Chicha tu Minecraft (Paper 26.3 · Java 25 · No-Premium con Whitelist por Nick)** en un VPS Linux limpio usando el paquete generado por `tools/package_prod.sh`.

---

## 1. Requisitos del VPS Linux

- **SO recomendado:** Ubuntu 24.04 LTS o Debian 12 (6–8 GB RAM mínimo, CPU Ryzen/EPYC, 40+ GB NVMe).
- **Java 25 (headless) y utilidades:**
  ```bash
  sudo apt update && sudo apt install -y openjdk-25-jre-headless screen sqlite3 rsync tar
  ```
- **Zona horaria obligatoria (Lima / PET, crítico para reset 6:00 AM y topes diarios):**
  ```bash
  sudo timedatectl set-timezone America/Lima
  ```
- **Firewall (`ufw`):**
  ```bash
  sudo ufw allow 22/tcp
  sudo ufw allow 25565/tcp
  sudo ufw allow 8163/tcp
  sudo ufw enable
  ```
  > *Nota:* Usa `screen`/`tmux` o una unidad `systemd` para mantener Paper corriendo tras cerrar tu sesión SSH.

---

## 2. Plugins Externos a Instalar en el VPS (`plugins/`)

Copia en `plugins/` el `paper-26.3.jar`, los JARs base de terceros del proyecto y estos **4 plugins externos recomendados para producción** *(NO instalar GrimAC ni ClearLagg)*:

1. **AuthMeReloaded** (`plugins/AuthMe/config.yml`):
   ```yaml
   settings:
     security:
       passwordHash: BCRYPT
     restrictions:
       maxRegPerIp: 2
       allowMovement: false
       allowChat: false
       ForceSpawnLocOnJoin:
         enabled: false
       SaveQuitLocation: false
       teleportUnAuthedToSpawn: false
       allowCommands:
         - /login
         - /register
         - /l
         - /reg
       kickNonRegistered: false
     sessions:
       enabled: true
       timeout: 10
   ```
   > *Nota:* En `plugins/Essentials/config.yml`, mantén `respawn-listener-priority: none` para que `EssentialsXSpawn` no sobrescriba camas/nexos ni el respawn personalizado de `ChichaTuMinecraftCore`.
2. **SkinsRestorer**: Descargar el `.jar` compatible con Paper 26.3 para que los jugadores No-Premium mantengan sus skins (compatible de forma nativa con `BetterModel`).
3. **Spark**: Ya viene **integrado nativamente en Paper `26.3`** (`spark.enabled: true` en `config/paper-global.yml`) — no hace falta descargar JAR adicional (`/spark tps`, `/spark profiler start`).
4. **CoreProtect**: Auditoría y rollback anti-grief (`/co inspect`, `/co rollback`).

---

## 3. Ajuste Único en el VPS (Antes de Abrir)

1. **IP o dominio público para el Resource Pack** en `plugins/CraftEngine/config.yml`:
   ```yaml
   resource-pack:
     self-host:
       ip: "<IP_PUBLICA_O_DOMINIO>"
       port: 8163
       protocol: "http"
   ```
2. **Memoria JVM** en `run_server.sh` (ej. para VPS de 8 GB RAM: `-Xms4G -Xmx6G`; para 12 GB RAM: `-Xms6G -Xmx8G`):
   ```bash
   export JVM_MEM="-Xms4G -Xmx6G"
   ```
3. **Packs internos de CraftEngine (si es instalación nueva con `resources/ctm/` preexistente):**
   Al existir `plugins/CraftEngine/resources/ctm/`, CraftEngine no extrae automáticamente del `.jar` sus packs base (`default_templates`, `internal`, `legacy_armor`, `remove_shulker_head`). Si ves avisos `Invalid template 'default:loot_table/...'`, extráelos del `.jar` y limpia los `_index.json`:
   ```bash
   unzip -oq plugins/craft-engine-paper-plugin-26.11.jar \
     'resources/default_templates/*' 'resources/internal/*' \
     'resources/legacy_armor/*' 'resources/remove_shulker_head/*' \
     -d plugins/CraftEngine/
   find plugins/CraftEngine/resources/{default_templates,internal,legacy_armor,remove_shulker_head} -name "_index.json" -delete
   ```

---

## 4. Permisos Base en LuckPerms (`default`)

Ejecuta estos comandos en la consola de Paper al primer arranque para dar permisos estándar al grupo `default` (**0 permisos administrativos**):

```text
lp group default permission set essentials.tpa true
lp group default permission set essentials.tpaccept true
lp group default permission set essentials.tpdeny true
lp group default permission set essentials.home true
lp group default permission set essentials.sethome true
lp group default permission set essentials.delhome true
lp group default permission set essentials.spawn true
lp group default permission set essentials.msg true
lp group default permission set skinsrestorer.command true
lp group default permission set skinsrestorer.command.set true
lp group default permission set customframes.use true
lp group default permission set ctm.player true
```

### 4.1. Roles de Staff desde el Día 0 (`soporte`, `builder`, `mod`, `admin`, `owner`)

La jerarquía completa y las reglas de seguridad están en [docs/LUCKPERMS_STAFF.md](file:///home/elfr8d/mc-custom-project/docs/LUCKPERMS_STAFF.md). Comandos rápidos para crear y asignar el rol `soporte` (whitelist `add`/`remove`/`list` + AuthMe protegido contra Staff/Admin):

```text
lp creategroup soporte
lp group soporte setweight 20
lp group soporte parent add default
lp group soporte permission set ctm.role.soporte true
lp group soporte permission set ctm.staff true
lp group soporte permission set ctm.whitelist true
lp group soporte permission set authme.admin.changepassword true
lp group soporte permission set authme.admin.unregister true
lp group soporte permission set authme.admin.accounts true
lp group soporte permission set essentials.whois true
lp group soporte permission set essentials.helpop.receive true
lp user <nick_soporte> parent add soporte
```

> [!WARNING]
> **Retiro de `QuickShop-Hikari` y `zAuctionHouse`:** el comercio P2P queda unificado en `/mercado` (ChichaTuMinecraftCore). En el próximo deploy al VPS, **borra sus `.jar`** (`QuickShop-Hikari-*.jar` y `zAuctionHouse-*.jar` de `plugins/`) **tras avisar a los jugadores** para que retiren sus ítems/tiendas pendientes antes del reinicio.

---

## 5. Secuencia Exacta de Primer Arranque (Día 0 — Mundo Fresco)

En tu PC local empaqueta y sube el servidor limpio:
```bash
./tools/package_prod.sh
scp dist/ctm-prod.tar.gz usuario@<IP_VPS>:/opt/chicha-mc/
```

En el VPS:
1. **Descomprimir y añadir binarios externos:**
   ```bash
   mkdir -p /opt/chicha-mc && cd /opt/chicha-mc
   tar -xzf ctm-prod.tar.gz
   chmod +x run_server.sh backup_vps.sh
   # Copia aquí paper-26.3.jar y los .jar de terceros (incluyendo AuthMe, SkinsRestorer, Spark, CoreProtect) en plugins/
   ```
2. **Arrancar el servidor** dentro de `screen -S mc`:
   ```bash
   ./run_server.sh
   ```
3. **Configurar admin, permisos base y whitelist por nick (en consola):**
   ```text
   op elfr8d
   ctm wl add <nick_amigo_1>
   ctm wl add <nick_amigo_2>
   ```
   *(Aplica también los comandos `lp group default permission set ...` de la Sección 4).*
4. **Recargar assets en el orden estricto:**
   ```text
   bettermodel reload
   betterhud reload
   ce reload all
   ```
5. **Entrar al juego como admin**, registrarte con `/register <clave> <clave>`, y pegar las estructuras y NPCs del mundo definitivo:
   ```text
   /ctm setspawn
   /ctm pastespawn
   /ctm pastecamp
   /ctm setupnpcs
   /ctm setupcucardas
   ```
6. **Pregenerar el Overworld antes de abrir** (evita lag de generación al explorar):
   ```text
   chunky world world
   chunky radius 3000
   chunky start
   ```
7. **Programar backup automático diario (`cron` a las 05:50 AM PET, 10 min antes de la purga de La Rinconada):**
   ```bash
   crontab -e
   ```
   Agregar:
   ```cron
   50 5 * * * TZ=America/Lima /opt/chicha-mc/backup_vps.sh >> /opt/chicha-mc/logs/backup.log 2>&1
   ```

---

## 6. Flujo Diario Post-Lanzamiento

- **Ajustar precios/topes/economía en vivo:**
  Edita `plugins/ChichaTuMinecraftCore/economy.yml` directamente en el VPS y ejecuta **`/ctm reload`** (efecto inmediato, sin reiniciar Paper).
- **Agregar o quitar jugadores:**
  `/ctm wl add <nick>` o `/ctm wl remove <nick>` *(nunca apagues la whitelist ni uses `/whitelist` vanilla)*.
- **Desplegar actualizaciones de código/assets desde GitHub:**
  ```bash
  ./tools/package_prod.sh --sync usuario@<IP_VPS>:/opt/chicha-mc
  ```
  Luego en consola del VPS: **`stop`** (nunca `kill -9`), esperar el reinicio de `run_server.sh` y validar con `bettermodel reload` → `betterhud reload` → `ce reload all`.
