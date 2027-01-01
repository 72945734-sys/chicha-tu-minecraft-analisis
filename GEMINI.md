# Chicha tu Minecraft

- **Stack:** Paper `26.3` (`server-local/`, `online-mode=false`, whitelist por nick, `TZ=America/Lima`), Java 25, Gradle 9.1.0, JUnit Jupiter `5.11.4`, SQLite (`ctm.db`, `customframes.db`), Python 3 (`tools/`). Ecosistema: `CraftEngine 26.11` (`ctm:`), `BetterModel 3.8.0`, `BetterHud 2.2.0`, `PacketEvents 2.14.0`, `VaultUnlocked`, `LuckPerms`, `WorldGuard`, `AuthMe`.
- **Verify (quiet, `custom-frames` primero):**
  - Test (JUnit 5): `(cd custom-frames && ./gradlew test --no-daemon --console=plain -q) && (cd plugin-core && ./gradlew test --no-daemon --console=plain -q)`
  - Build + Deploy local: `cd custom-frames && ./gradlew test deployPlugin --no-daemon --console=plain -q && cd ../plugin-core && ./gradlew test deployPlugin --no-daemon --console=plain -q`

## Key Files
- `plugin-core/src/main/java/com/elfr8d/chichatuminecraft/ChichaTuMinecraftCore.java` (784L) — entrypoint del plugin core.
- `plugin-core/src/main/java/com/elfr8d/chichatuminecraft/db/DatabaseManager.java` (1328L) — esquema y consultas SQLite (`ctm.db`).
- `plugin-core/src/main/java/com/elfr8d/chichatuminecraft/phone/PhoneGuiManager.java` (1149L) & `ui/GuiManager.java` (1095L) — menús y celular.
- `custom-frames/src/main/java/com/elfr8d/customframes/service/FrameService.java` (641L) — servicio principal de `CustomFrames`.
- `plugin-core/src/main/resources/economy.yml` (espejo en `server-local/plugins/ChichaTuMinecraftCore/economy.yml`) — economía viva (`/ctm reload`).
- `server-local/plugins/CraftEngine/resources/ctm/configuration/{blocks,items,recipes,features}/*.yml` — configuración `ctm:` visible.

## Hidden Modules (`.antigravityignore` Section 2)
- `server-local/logs/` — logs Paper en vivo (`latest.log`); usar `tail -n 40` o comentar con `#` al depurar runtime.
- `logs/` — logs locales en raíz; comentar con `#` solo si un script escribe logs ahí.
- `assets-source/` — fuentes crudas 3D/texturas (jefes, armaduras); comentar con `#` solo al editar o reexportar assets fuente.
- `server-local/plugins/CraftEngine/resources/ctm/resourcepack/` — resourcepack compilado; comentar con `#` solo al depurar empaquetado (`configuration/*.yml` sigue visible).
- `tools/sculpt_*.py` — generadores 3D Python ya ejecutados (400–1100L); comentar con `#` solo al modificar o añadir modelos 3D.

## Project Notes
- **Operación Paper / Git:** `git pull origin main` antes de compilar/desplegar; detener Paper con `stop` (nunca `kill -9`); recargar assets en orden `bettermodel reload` → `betterhud reload` → `ce reload all`.
- **Inspección filtrada:** `.jar` con `unzip -p <jar> plugin.yml` o `jar tf`; SQLite en solo lectura (`?mode=ro`, `LIMIT 20`); docs vivas en `docs/CONTEXT.md` y `docs/DEPLOY_VPS.md`.
- **Reglas Paper 26.3 y seguridad:** nunca usar `AttributeInstance.setBaseValue()` en jugadores (solo `AttributeModifier`, techo `30.0 HP`); validar ítems custom con `ItemUtil.getCustomId()`; no usar `ignoreCancelled = true` en `PlayerInteractEvent` (`RIGHT_CLICK_AIR`, usar `AuthBridge.isAuthenticated(p)`); nunca subir IPs de VPS, contraseñas, llaves SSH ni `whitelist.yml` real.
- **JUnit Paper 26.3:** `Material.isItem()` y `new ItemStack(Material)` fallan sin `RegistryAccess`; extraer lógica testeable en helpers estáticos puros.
