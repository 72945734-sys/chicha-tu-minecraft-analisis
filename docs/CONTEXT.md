# Contexto Maestro del Proyecto — **Chicha tu Minecraft** (Paper 26.3 Vanilla+)

> **Versión:** v3.0 (Producción VPS Activa · Economía Viva + Celular + Assets 3D Completos)  
> **Última actualización:** 2026-12-10  
> **Centro único de assets fuente:** `assets-source/` (autocontenido en el repositorio: categorías `01`–`13` + `audio/` + `skins/`)

---

## 1. Identidad y Stack Técnico en Producción

- **Nombre del servidor:** **Chicha tu Minecraft** — Survival Semi-Vanilla RPG temático peruano para **clientes 100% Vanilla (Minecraft Java 26.3)** sin mods, en modalidad **No-Premium (`online-mode=false`) con Whitelist nativa por Nick**.
- **Namespace técnico unificado:** `ctm:` · **Moneda oficial:** Soles (`S/`) vía `VaultUnlocked` + `EssentialsX`.
- **Motor y Compilación:**
  - **Paper `26.3`** (build `273`, `data_major: 121`, `resource_major: 97.1`, `Spark` integrado nativamente).
  - **Java `25` (Temurin LTS)** + **Gradle `9.1.0`** (orden obligatorio de build: primero `custom-frames/` → `CustomFrames.jar`, luego `plugin-core/` → `ChichaTuMinecraftCore.jar`).
  - **Empaquetado y Respaldos VPS:** `tools/package_prod.sh` (`dist/ctm-prod.tar.gz` + `--sync` seguro sin pisar datos vivos) y `tools/backup_vps.sh` (`cron` diario `05:50 AM PET`, `TZ=America/Lima`).
  - **Base de datos:** SQLite embebido (`plugins/ChichaTuMinecraftCore/ctm.db` en modo WAL y `plugins/CustomFrames/customframes.db`).
- **Ecosistema de Plugins en Producción (`21` plugins activos):**
  1. **Propios:** `ChichaTuMinecraftCore 1.0.0` y `CustomFrames 1.0.0`.
  2. **Resource Pack, 3D & Paquetes:** `CraftEngine 26.11` (hub HTTP en puerto `8163`, fusiona `BetterModel/build.zip` y `BetterHud/build.zip`), `BetterModel 3.8.0`, `BetterHud 2.2.0-SNAPSHOT-449`, `PacketEvents 2.14.0`.
  3. **Seguridad No-Premium & Auditoría:** `AuthMeReloaded 6.0.1-Paper` (`BCRYPT`), `SkinsRestorer 15.12.x`, `CoreProtect 24.1` + `NickWhitelistManager` (`/ctm wl`).
  4. **Economía, Mundo & Social:** `VaultUnlocked 2.20.3`, `EssentialsX 2.22.1`, `LuckPerms 5.5.71`, `WorldEdit 7.4.6`, `WorldGuard 7.0.21`, `BetterTeams 5.1.9`, `FancyNpcs 2.12.1` + `zMenu`, `PlaceholderAPI 2.12.3`, `Chunky 1.5.66`.

---

## 2. Sistemas Implementados en `ChichaTuMinecraftCore` y `CustomFrames`

- **Economía 100% Viva (`economy.yml` + `/ctm reload`):**
  - 6 oficios base (`Minero`, `Leñador`, `Cazador`, `Agricultor`, `Pescador`, `Explorador`) con pagos por material, protecciones anti-exploit (`Silk Touch`, pistones, polvo de hueso, granjas por densidad, pesca AFK) y perks pasivos de atributos (`JobPerksManager`).
  - 2 oficios clandestinos (`Choro` carterista PvP y `Asesino` con contratos `/bounty`).
  - Tienda oficial (`/tienda`: Decorativos 3D, Farmacia y Construcción peruana) y venta diaria con caída dinámica (`/vender`).
  - Árbol dual de Rangos Nobiliarios N1–N5 (`Andina` ↔ `Virreinal`) sincronizado con `LuckPerms`, y bloques nativos de protección (`10×10`, `25×25`, `50×50`) sobre `WorldGuard` + `BetterTeams`.
- **Combate, Jefes y Dimensión `ctm:la_rinconada`:**
  - 5 metales custom (`Cobalto`, `Titanio`, `Tungsteno`, `Osmio`, `Iridio`), 4 sets de armadura 3D PBR/POM (3 clases T2 + Reliquia T3), 8 armas/herramientas 3D con habilidades activas por Maná, 4 consumibles peruanos y techo estricto de `30 HP` vía `AttributeModifier`.
  - 3 Jefes Mayores (`El Muki`, `El Tunche`, `Amaru`), 3 Mini-Jefes (`Chullachaqui`, `Supay de Azufre`, `Centinela del Vacío`), 3 mobs de La Rinconada y mobs de expansión (`Esqueletos Chamos`, `Cuyes`), con botín instanciado en `/recompensas`.
  - Dimensión `ctm:la_rinconada` con Soroche, campamento seguro *Cúpula Blanca*, Pase Minero diario y reinicio automático a las `6:00 AM PET`, además de la Mega-Aldea *Las Cucardas* y sistema de Lápidas (`15m` privadas + `5m` públicas + `/tumba tp` en N5).
- **Celular Chicha (`/cel`), Cosméticos y Monturas:**
  - Interfaz de smartphone (vista angosta de 5 columnas con `PhonePacketMaskManager` y vista clásica ancha) con 5 fondos, *Whasacarft*, *Crepy Bank (Yape)*, *Habla Pe*, *Ubicatepe (GPS en vivo)*, *Cofre de Ender*, *Ender Drive*, *Monturas* (`Llama de Guerra`, `Cóndor Andino`), *Cuadros/GIFs* (`CustomFrames`) y *Cosméticos 3D Head-Bone* (`PacketEvents`, `0 ms` lag).

---

## 3. Estado del Catálogo de Assets (`assets-source/` y `CraftEngine`)

Todas las **13 categorías** están **100% integradas y operativas** en `server-local/plugins/CraftEngine/resources/ctm/` y `BetterModel`:

| Categoría | Contenido Verificado |
| :--- | :--- |
| **01–05 Minerales, Claims, Construcción, Muebles y Consumibles** | `20` sprites de metales, `9` texturas de bloques de protección, `8` bloques peruanos, `8` muebles 3D `.json` + atlas UV y `4` consumibles. |
| **06–07 Armaduras 3D y Armas 3D** | `16` piezas de armadura (sprites + `humanoid`/`humanoid_leggings` + cascos 3D `helm3d_*` + Core Shaders GLSL) y `8` armas/herramientas 3D + `32` sonidos `.ogg`. |
| **08 Jefes y Mobs (`.bbmodel`)** | `9/9` modelos 3D animados en `BetterModel` (`el_muki`, `el_tunche`, `amaru_boss`, `chullachaqui`, `supay_nether`, `void_sentinel`, `golem_escarcha`, `espectro_altura`, `minero_congelado`) + drops + `30` sonidos `.ogg`. |
| **09–13 NPCs, HUD/GUIs, Audios, Schematics e Ítems** | `8` skins `64×64`, `70/70` audios `.ogg` MONO `44.1 kHz`, `11` assets `BetterHud`, `11` menús GUI + chasis/apps del Celular, `5` sombreros cosméticos 3D, `2` monturas 3D y `2` schematics WorldEdit (`spawn_overworld.schem`, `campamento_rinconada.schem`). |

---

## 4. Reglas Inviolables de Desarrollo y Operación

1. **Orden de compilación:** Compilar siempre `custom-frames` **antes** que `plugin-core` (`PhoneManager` compila contra `CustomFrames.jar`).
2. **Atributos y Anti-Exploit:**
   - Prohibido usar `AttributeInstance.setBaseValue()` en jugadores; usar únicamente `AttributeModifier` con claves `NamespacedKey` propias (techo máximo `30.0 HP`).
   - Validar ítems custom exclusivamente con `CraftEngineItems.getCustomItemId(item)` (`ItemUtil.getCustomId`), nunca por nombre o lore.
   - En `PlayerInteractEvent` para clic derecho al aire (`RIGHT_CLICK_AIR`), **no** usar `ignoreCancelled = true`; proteger jugadores no autenticados con `AuthBridge.isAuthenticated(player)`.
3. **Seguridad de Git y Producción:**
   - Nunca subir IPs públicas del VPS, contraseñas, llaves SSH, `whitelist.yml` real de jugadores, `.jar`, `.db`, `world*/`, `logs/`, `backups/` ni `dist/`.
   - Detener Paper siempre con `stop` (avisando antes si hay jugadores conectados; nunca `kill -9`).
   - Orden estricto de recarga de assets en vivo: `bettermodel reload` → `betterhud reload` → `ce reload all`.
