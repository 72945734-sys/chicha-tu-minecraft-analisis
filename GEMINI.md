# GEMINI.md — Chicha tu Minecraft (Paper 26.3 · Java 25 · Gradle 9.1.0)

## 1. Stack Detectado
- **Servidor:** Minecraft **Paper `26.3`** (`server-local/`, `online-mode=false`, Whitelist por nick, `TZ=America/Lima`, `Spark` integrado).
- **Plugins propios (Java 25 / Gradle 9.1.0):** `custom-frames/` (`CustomFrames.jar`) y `plugin-core/` (`ChichaTuMinecraftCore.jar`).
- **Ecosistema:** `CraftEngine 26.11` (`ctm:`), `BetterModel 3.8.0`, `BetterHud 2.2.0`, `PacketEvents 2.14.0`, `SQLite` (`ctm.db`, `customframes.db`), `VaultUnlocked` + `EssentialsX`, `LuckPerms`, `WorldGuard`, `BetterTeams`, `FancyNpcs`, `QuickShop-Hikari`, `zAuctionHouse`, `AuthMe`, `SkinsRestorer`, `CoreProtect`.

## 2. Reglas Estrictas de Ahorro de Tokens
1. **Prohibido leer archivos excluidos en `.geminiignore`:** nunca abras ni leas binarios, `.jar`, mundos, bases `.db`, cachés, logs completos, `assets-source/`, `resourcepack/` ni `tools/sculpt_*.py` (salvo que el usuario pida explícitamente editar un asset/script concreto).
2. **Inspección filtrada obligatoria:**
   - **Logs:** usar `tail -n 40`, `grep` o `Select-String` (jamás leer `latest.log` completo ni `.log.gz` sin filtrar).
   - **Metadatos de `.jar`:** usar `unzip -p <archivo.jar> plugin.yml` o `jar tf <archivo.jar> | grep <patrón>`.
   - **SQLite:** consultas puntuales en solo lectura (`?mode=ro`) con `LIMIT 20`.
3. **Lectura quirúrgica en archivos grandes (>300 líneas):** en `DatabaseManager.java`, `PhoneGuiManager.java`, `GuiManager.java` y `CraftEngine/config.yml`, localiza primero la línea con `grep -n` / `Select-String` y lee solo el rango `StartLine..EndLine` necesario.
4. **Cero exploraciones redundantes:** usa el mapa de la Sección 3 para ir directo al archivo exacto.

## 3. Mapa Rápido de Módulos (Ir Directo)
- **Economía viva (`/ctm reload`):** `plugin-core/src/main/resources/economy.yml` (espejo en `server-local/plugins/ChichaTuMinecraftCore/economy.yml`) + `economy/EconomyConfig.java`.
- **Jobs, Tienda, Rangos, Claims, Lápidas:** `plugin-core/src/main/java/com/elfr8d/chichatuminecraft/economy/` (`JobManager`, `JobPerksManager`, `ClandestineJobManager`, `ShopManager`, `RankManager`, `ClaimManager`, `GraveManager`).
- **Combate, Jefes y La Rinconada:** `boss/` (`BossCombatManager`, `BossSpawnManager`, `RinconadaMobManager`), `combat/` (`WeaponAbilityListener`, `ArmorSetManager`, `ConsumableListener`, `ManaManager`), `world/` (`RinconadaResetManager`, `SorocheManager`, `MountManager`, `CucardasManager`, `NickWhitelistManager`).
- **Celular, GUIs y Cosméticos:** `phone/` (`PhoneManager`, `PhoneGuiManager`, `PhoneDialogFactory`, `PhonePacketMaskManager`), `ui/` (`GuiManager`, `CosmeticManager`, `ScoreboardManager`).
- **Ítems, Menas y Recetas CraftEngine:** `server-local/plugins/CraftEngine/resources/ctm/configuration/{blocks,items,recipes,features}/*.yml`.
- **Cuadros/GIFs:** `custom-frames/src/main/java/com/elfr8d/customframes/`.
- **Docs vivas:** `docs/CONTEXT.md`, `docs/GUIA_ECONOMIA.md`, `docs/DEPLOY_VPS.md`, `docs/BITACORA_DESPLIEGUE_VPS.md`.

## 4. Reglas Operativas Inviolables
- **Antes de compilar o desplegar:** ejecutar siempre `git pull origin main`.
- **Orden de build obligatorio (`custom-frames` primero):**
  `cd custom-frames && ./gradlew test deployPlugin --no-daemon && cd ../plugin-core && ./gradlew test deployPlugin --no-daemon`
- **Paper en vivo:** detener siempre con `stop` (nunca `kill -9`); recargar assets en orden `bettermodel reload` → `betterhud reload` → `ce reload all`.
- **Seguridad Git y API:** nunca subir IPs de VPS, contraseñas, llaves SSH ni `whitelist.yml` real; nunca usar `AttributeInstance.setBaseValue()` en jugadores (solo `AttributeModifier`, techo `30.0 HP`); validar ítems custom con `ItemUtil.getCustomId()` y no poner `ignoreCancelled = true` en `PlayerInteractEvent` de `RIGHT_CLICK_AIR` (usar `AuthBridge.isAuthenticated(p)`).
