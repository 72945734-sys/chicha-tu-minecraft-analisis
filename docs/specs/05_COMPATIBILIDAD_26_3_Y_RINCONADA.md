# Especificación 05 — Compatibilidad Paper 26.3, Datapacks Vanilla+, La Rinconada y `.schem`

> **Versión:** v2.1 (Auditada) · **Entorno verificado:** Paper **26.3** (Java **25**, `data_major: 121`, `resource_major: 97.1`).  
> **Nota importante sobre Paper 26.x:** Desde Minecraft 26.1/26.3 cambiaron el formato de `worldgen/biome` (`attributes`), el almacenamiento de dimensiones y las firmas internas de WorldEdit. Toda dependencia debe usar su **versión explícita 26.3**.

---

## 1. Matriz de Compatibilidad Verificada (Paper 26.3 + Java 25)

### 1.1 Datapacks Vanilla+ (Overworld Mejorado)
| Datapack | Autor / Fuente | Estado 26.3 (`data_major: 121`) | Función y Recomendación de Rendimiento |
| :--- | :--- | :---: | :--- |
| **Terralith** | Stardust Labs (Modrinth) | Verificar archivo `26.3` en Modrinth | Mejora terreno y añade biomas variados. *Nota:* Si el rendimiento en CPU/RAM se eleva al generar muchos chunks simultáneos con 10 amigos, pregenerar radio `3000×3000` con **Chunky** antes de abrir el servidor. |
| **Structory** | Stardust Labs (Modrinth) | **Confirmado 26.1 / 26.3** | Ruinas, campamentos y estructuras ligeras acordes al Vanilla+. Impacto en rendimiento muy bajo. |
| **Towns and Towers** | Biban_Auriu (Modrinth) | Verificar build `26.3` (o usar `Structory: Towers`) | Aldeas mejoradas, puestos y barcos. Requiere validar en log local 0 errores de `worldgen/biome` al arrancar. |
| **Dungeons and Taverns** | NovaWostra (Modrinth) | **Confirmado 26.1 / 26.2 / 26.3** | Mazmorras, tabernas y estructuras de combate que alimentan el trabajo de Explorador. |

> **Regla de validación en local:** Antes de generar el mundo definitivo, cargaremos los datapacks uno por uno en `server-local/` y verificaremos **0 errores de JSON/registro** en `logs/latest.log`. Si alguno aún no tiene release para `data_major: 121`, se pospone hasta su actualización para no corromper el `level.dat`.

### 1.2 Plugins Base del Ecosistema (Paper 26.3 + Java 25)
| Categoría | Plugin | Estado 26.3 | Notas Críticas / Alternativa |
| :--- | :--- | :---: | :--- |
| **Core RP / Ítems / Bloques** | **CraftEngine 26.11** | **Validado en vivo** | Hub de Resource Pack (`127.0.0.1:8163` local), ítems, bloques, muebles y GUIs. |
| **Modelos 3D / Jefes** | **BetterModel 3.8.0** | **Validado en vivo** | Modelos `.bbmodel` v5.0 con animaciones y brillo cromático para Jefes Mayores y Mini-Jefes. |
| **HUD en Pantalla** | **BetterHud 2.2.0-SNAPSHOT** | **Validado en vivo** | Barra de Maná, Soroche, Saldo `S/`, Rango y banner de spawn de Jefes. |
| **NPCs con Skins 64×64** | **FancyNpcs** (build 26.x) | **Compatible 26.3** | Gratuito, ultraligero (basado en paquetes) y con soporte nativo para skins personalizadas `64×64 PNG` (**Pedro Castillo**, **La Paisana Jacinta** y **Las Cucardas**). *Alternativa:* `BetterModel` si algún NPC requiere modelo 3D custom. |
| **Plugin Propio** | **ChichaTuMinecraftCore (Java 25)** | **Nativo 26.3** | SQLite, Jobs con tope escalable (`6,000 → 12,000 S/`), Tienda 2 ramas + `/vender`, **Bloques de Protección nativos (`ClaimManager`)**, Lápidas `15+5m`, Jefes de spawn natural raro (`3h CD` + Glowing + coords), Habilidades, Soroche, Guía/Glosario + Libro Guía, Las Cucardas y Menú Central `/menu`. |
| **Permisos** | **LuckPerms** (última CI/release) | **Compatible 26.3** | Grupos de rangos `Chasqui→Inca` / `Hidalgo→Virrey` y permisos de comandos. |
| **API Economía** | **VaultUnlocked** | **Compatible 26.3** | Reemplazo moderno drop-in de Vault para Paper 26.x. |
| **Economía + Utilidades** | **EssentialsX** (build 26.x) | **Compatible 26.3** | Saldo en Soles (`S/`), `/home`, `/tpa`, `/spawn`, `/pay`, `/baltop`. |
| **Edición / `.schem`** | **WorldEdit 7.4.6+** | **¡Obligatorio 7.4.6+!** | Versiones anteriores a 7.4.x crashean Paper 26.3 al iniciar. Necesario para pegar los 2 `.schem` y como base de WorldGuard. |
| **Regiones + Parcelas** | **WorldGuard** (build 26.3) + **`ClaimManager` nativo** | **Compatible 26.3** | Protege Spawn, Campamento de La Rinconada, Las Cucardas y sirve de motor directo para los 3 bloques de protección custom (`ctm:claim_10/25/50`) gestionados nativamente por `ChichaTuMinecraftCore` (sin depender de plugins puente de terceros). |
| **Clanes** | **BetterTeams** (reciente) | **Compatible 26.3** | Clanes, chat, sin fuego amigo (`friendly-fire: false`) e integración directa con `ClaimManager` (permisos automáticos de clan en parcelas). |
| **Mercado P2P** | **`MarketManager` nativo** (`/mercado`) | **Compatible 26.3** | Comercio entre jugadores unificado en el Celular Chicha (ventas + encargos, impuesto `8%/12%`). `QuickShop-Hikari` y `zAuctionHouse` retirados. |
| **Pregeneración (Opcional)** | **Chunky** | **Compatible 26.3** | Pregenerar Overworld `3000×3000` antes de abrir para cero tirones con 5–10 jugadores. |

---

## 2. Especificación Técnica de la Dimensión "La Rinconada" (`ctm:la_rinconada`)

- **Datapack propio:** `datapack-world/` (`min_format: 121`, `max_format: 121`).
- **Tipo de dimensión (`data/ctm/dimension_type/la_rinconada.json`):**
  - `min_y: -64`, `height: 256` (`-64` a `192`), `has_skylight: true`, `has_ceiling: false`, `ambient_light: 0.12`.
  - `attributes` 26.3: `sky_color: "#4d5d73"`, `fog_color: "#7a8ba3"`, `ambient_light_color: "#8fa6c4"`, viento/ambiente helado, camas prohibidas (`can_sleep: "never"`).
- **Bioma único (`data/ctm/worldgen/biome/rinconada_glaciar.json`):**
  - Terreno montañoso nevado de alta cordillera (nieve, bloques de nieve, piedra congelada, hielo compacto, pizarra profunda debajo de `Y=0`).
  - **Cero estructuras vanilla** (sin aldeas, minas abandonadas, árboles ni animales pasivos).
  - **Partículas ambientales:** `minecraft:snowflake` (`probability: 0.06`) + `minecraft:white_ash` (`probability: 0.03`).
  - **Spawns de mobs:** Únicamente los 3 mobs hostiles de altura (`Minero Congelado`, `Golem de Escarcha`, `Espectro de Altura`) más el **spawn natural raro de El Muki** (`0.3%` en cuevas `Y < 30`, cooldown de 3h, `Glowing` cian y broadcast global con coordenadas).
  - **Vetas exclusivas:** `ctm:titanium_ore`, `ctm:tungsten_ore`, `ctm:osmium_ore` y `ctm:iridium_ore` (ubicadas según `01_MINERALES_Y_CONSUMIBLES.md`).
- **Zona Segura del Campamento Base ("Cúpula Blanca", `(0, y, 0)`, radio 20 bloques cubriendo el domo `40×56×38`):**
  - Protegida con WorldGuard (`pvp: deny`, `mob-spawning: deny`, `build: deny`).
  - Aquí aparece el jugador al usar su **Pase Minero**, encuentra a **La Paisana Jacinta** (`FancyNpcs`) y el portal/botón de retorno al Spawn.
- **Mecánica de Soroche / Frío Extremo (`SorocheManager`):**
  - Fuera del Campamento Base, si el jugador no tiene **Mate de Coca** activo ni **Set Reliquia T3**, su barra de Soroche (visible en BetterHud) sube `10%` cada `15 segundos`.
  - Al llegar a `50%`: `Slowness I` + efecto visual de congelamiento leve (`setFreezeTicks`).
  - Al llegar a `100%`: `Mining Fatigue I` + `1 HP` de daño por frío cada `5s` hasta beber Mate de Coca o volver al Campamento Base.

---

## 3. Pipeline Automatizado de Reinicio Diario (6:00 AM PET / UTC-5)

Para regenerar todos los minerales de La Rinconada sin inflar el peso del mundo ni dejar memoria colgada — preservando además la mecánica intencional de riesgo sobre lápidas no recogidas:

1. **05:30 AM (Aviso 30 minutos antes):** `ChichaTuMinecraftCore` emite anuncio global destacado:
   > *"⚠ [La Rinconada] En 30 minutos (6:00 AM) colapsará y se reiniciará la mina. Recoge tus cosas y tus lápidas: todo lo que quede dentro se perderá permanentemente."*
2. **05:45 AM y 05:50 AM:** Recordatorios globales con el mismo aviso de pérdida definitiva de ítems/lápidas en La Rinconada.
3. **05:55 AM y 05:59 AM:** Cuenta regresiva + sonido de alerta Vanilla (campana/noteblock de Minecraft, sin audio custom) directo a quienes permanezcan dentro de `ctm:la_rinconada`.
4. **05:59:50 AM:** El plugin teletransporta automáticamente al **Spawn del Overworld** a todo jugador vivo dentro de `ctm:la_rinconada`, guarda SQLite y ejecuta un cierre limpio (`Bukkit.shutdown()`).
5. **06:00:00 AM (Script `run_server.sh` / Schedule Pterodactyl):**
   - Antes de relanzar Java 25, ejecuta la purga quirúrgica **solo de los chunks de La Rinconada**:
     ```bash
     rm -rf world/dimensions/ctm/la_rinconada/region \
            world/dimensions/ctm/la_rinconada/entities \
            world/dimensions/ctm/la_rinconada/poi
     ```
   - Arranca Paper 26.3.
   - Al arrancar (`onEnable` tras cargar mundos), `ChichaTuMinecraftCore`:
     - Purga de SQLite cualquier lápida que hubiera quedado sin recoger dentro de `ctm:la_rinconada` (riesgo intencional ya advertido desde las 05:30 AM).
     - Pega automáticamente **`campamento_rinconada.schem`** en `(0, y, 0)` usando la API de WorldEdit 7.4.6+ y reaplica la región WorldGuard segura.
     - Vuelve a ubicar a **La Paisana Jacinta** vía `FancyNpcs` en su puesto del Campamento Base.
     - Reinicia los topes diarios de Jobs (`6,000 → 12,000 S/` según nivel acumulado), Tienda `/vender` (`5,000 S/`) y los precios dinámicos al `100%`, y caduca los Pases Mineros del día anterior.

---

## 4. Plan de Schematics (Únicamente 2 `.schem` Manuales) + Mega-Aldea "Las Cucardas"

Al pasar los 3 Jefes Mayores a **spawn natural raro en mundo abierto** y la aldea **Las Cucardas** a **generación automática tipo aldea gigante**, el equipo solo necesita construir y entregar **2 archivos `.schem`** en `assets-source/12_SCHEMATICS_WORLDEDIT/`:

1. **`spawn_overworld.schem`** — Plaza central del servidor (con puesto para **Pedro Castillo**, zona de carteles/portales, área de mercado de jugadores `/mercado` y punto de aparición inicial).
2. **`campamento_rinconada.schem`** — Pequeño refugio nevado de entrada en `(0, y, 0)` para **La Paisana Jacinta** y zona segura sin PvP de La Rinconada (se repega automáticamente cada mañana a las 6:00 AM).

### 4.1 Generación Automática de la Mega-Aldea "Las Cucardas" (Sin `.schem`)
- Al preparar el mundo definitivo, `ChichaTuMinecraftCore` ejecuta `/ctm setupcucardas` en una ubicación plana y accesible del Overworld elegida automáticamente (`400–700` bloques del Spawn):
  1. Genera **1 sola Mega-Aldea** usando el motor Jigsaw de aldeas normales al tamaño máximo de Minecraft 26.3 (`/place jigsaw` con `max_depth` máximo o variante grande de *Towns and Towers*).
  2. Transforma automáticamente sus materiales mediante `CraftEngineBlocks` + WorldEdit (bloques de `03_CONSTRUCCION_PERUANA/` + escaleras/losas Vanilla afines) y coloca muebles 3D de `04_DECORACION_Y_MUEBLES/` (`CraftEngineFurniture`: `neon_sign_chicha`, `chicheria_table`, `algarrobo_bench`, `jaba_chicha`, `miner_lantern`).
  3. Limpia aldeanos Vanilla, despliega **12 a 18 `FancyNpcs`** repartidos por la plaza y casas reutilizando los **6 diseños `64×64 PNG` (máx. 3 copias por diseño)**, protege el área completa con `WorldGuard` (`PvP OFF`, `build OFF`, `mob-spawning OFF`) y registra las coordenadas `[X, Y, Z]` en SQLite para mostrarlas automáticamente en `/menu` (Slot 22), `/glosario` (Cap. 8) y `gui_cucardas`.
