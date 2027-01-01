# 08 — Hechicería y Lenguaje Rúnico (`SPEC_SORCERY`)

> **Estado:** Especificación maestra v1.0 (lista para implementación por fases)  
> **Ámbito:** `plugin-core` (Paper `26.3`), CraftEngine `26.11` (`ctm:`), BetterModel `3.8.0`, BetterHud `2.2.0`, PacketEvents `2.14.0`, WorldGuard, AuthMe, SQLite (`ctm.db`), `economy.yml`  
> **Principio de diseño:** *Ningún hechizo está prefabricado.* La magia funciona mediante un seudo-lenguaje de programación visual sobre cinta rúnica (cursor implícito `pos/dir/target` + registros `A/B/C` + control de flujo hasta `FIN`). Fácil para crear una chispa en 2 runas; profundo para construir meteoritos, vórtices, trampas, bucles y combos condicionales.

---

## 0. Principios Inviolables y Restricciones de Stack

Todo desarrollo derivado de esta especificación debe cumplir sin excepción:

1. **Stack exacto:** Paper `26.3` (`server-local/`, `TZ=America/Lima`), Java `25`, Gradle `9.1.0`, JUnit Jupiter `5.11.4`, SQLite (`ctm.db`), Python 3 (`tools/`), `CraftEngine 26.11`, `BetterModel 3.8.0`, `BetterHud 2.2.0`, `PacketEvents 2.14.0`, `VaultUnlocked`, `LuckPerms`, `WorldGuard`, `AuthMe`.
2. **Vida y atributos de jugador:** Prohibido llamar a `AttributeInstance.setBaseValue()` en jugadores. Solo usar `AttributeModifier` respetando el techo global combinado de **`30.0 HP` (15 corazones)** gestionado por `ArmorSetManager.MAX_COMBINED_HP`.
3. **Validación de ítems custom:** Identificar siempre ítems de CraftEngine mediante `ItemUtil.getCustomId(item)` (nunca por `displayName` ni `material` solo).
4. **Eventos e interacción segura:**
   - Verificar `AuthBridge.isAuthenticated(player)` antes de ejecutar magia, abrir estaciones o procesar transacciones.
   - Prohibido usar `ignoreCancelled = true` en `PlayerInteractEvent` (los eventos `RIGHT_CLICK_AIR` llegan cancelados por defecto en Paper `26.3`).
5. **Testabilidad pura en JUnit 5:** En Paper `26.3`, `Material.isItem()` y `new ItemStack(Material)` fallan sin `RegistryAccess`. Toda la lógica de compilación, VM, fórmulas T1–T5, firmas de círculos mágicos, validación de recetas y reglas de mercado debe residir en clases puras sin imports de Bukkit/Paper.
6. **Cumplimiento de [`docs/UI_UX_RULES.md`](UI_UX_RULES.md):**
   - **Regla de 3 pasos:** castear, compilar o transmutar nunca requiere más de 3 clics.
   - **Ley de Hick:** máximo 5–7 pestañas/controles primarios por pantalla.
   - **Jerarquía:** exactamente **1 botón CTA primario** por GUI; acciones destructivas (borrar cinta, desencantar, sobrescribir imbuición) en rojo, separadas y con confirmación explícita (y siempre confirmación si el costo `≥ 15,000 S/`).
   - **Estados obligatorios:** `Empty State` (cinta vacía / sin recetas / sin báculo), `Error State` (error exacto de compilación con slot y causa humana + acción sugerida), `Feedback` (sonido + badge/lore + toast en chat).
7. **Seguridad de mundo y PvP:** Toda acción de daño, empuje, teletransporte, explosión o bloque pasa por `WorldGuardBridge` (`canBuild`, `isPvpDenied`, `isInAnyProtectedRegion`). Nunca destruir terreno real permanentemente ni afectar spawn/claims ajenos.
8. **Compatibilidad con `economy.yml`:** Todos los precios, costos base de maná, pagos de XP/Soles, multiplicadores T1–T5 y cooldowns deben vivir bajo una sección `sorcery:` en `economy.yml` (recargable con `/ctm reload`).

---

## 1. Profesión `sorcerer` ("Hechicero") y Progresión (Nv. 1 → 10)

### 1.1 Registro en `JobManager.java`

Se agrega como profesión base accesible desde Early Game (sin requisitos de otros oficios):

| Propiedad | Valor exacto |
| :--- | :--- |
| `id` | `"sorcerer"` (constante `SORCERER_JOB_ID = "sorcerer"`) |
| `displayName` | `"Hechicero"` |
| `icon` | `Material.AMETHYST_SHARD` |
| `unlockCost` | `1000.0` S/ (o gratis si es el primer oficio base según `isFirstBaseJobFree`) |
| `moneyPctPerLvl` | `0.10` (`+10%` pago/nv.) |
| `xpPctPerLvl` | `0.02` (`+2%` XP/nv.) |
| `perkDescription` | `"+15 Maná máx. y +0.6/s regen/nv. · +slots Mesa de Tejido · Encargos arcanos"` |
| `actionsPerTier` | `20` |
| `actionLabel` | `"artes arcanas"` |
| `MAX_JOB_LEVEL` | `10` (mismo tope global de `JobManager`) |
| Requisito previo | Ninguno (incluido en `baseJobs()`, **no** en `clandestineJobs()`). |

> **Regla de accesibilidad:** Un jugador sin el oficio `sorcerer` puede **comprar y usar Pergaminos** (Abiertos o Sellados) y beber pociones de maná, pero requiere `sorcerer` Nv.1 para programar en la **Mesa de Tejido Rúnico**, realizar transmutaciones arcanas avanzadas y recibir encargos diarios arcanos.

### 1.2 Tabla de Progresión Nivel por Nivel (`Nv. 1 → Nv. 10`)

| Nv. | Bonus Maná Máx. (`+15 × nv`) | Bonus Regen (`+0.6/s × nv`) | Slots Mesa de Tejido | Tier Runas / Transmutación | Registros Memoria | Desbloqueos Clave |
| :---: | :---: | :---: | :---: | :---: | :---: | :--- |
| **1** | `+15` | `+0.6/s` | **`6`** | **T1** (GUI) | — | Mesa de Tejido, Mesa de Transmutación, `ctm:algarrobo_wand`, Pergaminos Abiertos, `/hechizo debug`. |
| **2** | `+30` | `+1.2/s` | **`8`** | **T1** (GUI) | — | Poción de Maná Menor, `ctm:copper_amethyst_wand`, Imbuición Elemental **T1**. |
| **3** | `+45` | `+1.8/s` | **`10`** | **T2** (GUI) | **`A`** | Pergaminos **Sellados (ofuscados)**, Copiar Pergamino, Imbuición Reactiva (`ON_HIT`/`ON_MINE`). |
| **4** | `+60` | `+2.4/s` | **`12`** | **T2** (GUI) | **`A`** | Elixir de Maná Refinado, Encargos Diarios Arcanos, Imbuición **T2**. |
| **5** | `+75` | `+3.0/s` | **`14`** | **T3** (GUI) | **`A`, `B`** | Sub-bloques `AL_IMPACTAR` profundidad `2`, Imbuición Reactiva (`ON_DAMAGED`/`ON_KILL`), Imbuición **T3**. |
| **6** | `+90` | `+3.6/s` | **`16`** | **T3** (GUI + Altar) | **`A`, `B`** | Desbloqueo del **Altar Arcano** (rituales físicos en el mundo). |
| **7** | `+105` | `+4.2/s` | **`18`** | **T4** (Altar) | **`A`, `B`** | Runas T4 (sobre `ctm:osmium_rune_plate`), Néctar de Sobrecarga, Imbuición **T4**. |
| **8** | `+120` | `+4.8/s` | **`20`** | **T4** (Altar) | **`A`, `B`, `C`** | **`Modo Bucle` (`LOOP`)** habilitado en Pergaminos y Báculos compatibles. |
| **9** | `+135` | `+5.4/s` | **`22`** | **T5** (Altar) | **`A`, `B`, `C`** | Runas T5 (sobre `ctm:iridium_rune_plate`), `-5%` costo global de sellado/copia. |
| **10** | `+150` | `+6.0/s` | **`24`** | **T5** (Altar) | **`A`, `B`, `C`** | Imbuición **T5**, `-10%` costo de transmutación y Ritual de Despertar Reliquias (`ctm:amaru_staff`). |

### 1.3 Fuentes de XP y Soles (`JobManager`)

Todas las ganancias respetan `BASE_DAILY_CAP = 6000.0`, `CAP_PER_LEVEL = 200.0`, `MAX_DAILY_CAP = 8000.0` y `SPAWNER_PAY_RATIO = 0.15` (mobs con tag `ctm_spawner_mob`):

| Acción | XP de Oficio (`sorcerer`) | Pago Base (S/) | Anti-Exploit |
| :--- | :---: | :---: | :--- |
| Transmutar reactivo / poción (GUI) | `2 – 6` | `15 – 45` | Solo recetas con consumo real de insumos (no loops reversibles). |
| Grabar Runa T1 / T2 / T3 (GUI) | `5 / 10 / 18` | `30 / 60 / 110` | Requiere `ctm:blank_rune_stone` + reactivos. |
| Completar Ritual Físico T4 / T5 / Despertar | `35 / 60 / 80` | `200 / 380 / 500` | Solo al concluir el ritual completo en Altar. |
| Sellar Pergamino (Abierto / Sellado) | `6 / 12` | `25 / 60` | Cooldown XP de `10s` por mismo hash de programa; sin pago por recompilar vacío. |
| Matar mob común con daño de VM Rúnica | `4` | `35` (`×0.15` si spawner) | Sujeto a anti-grinder de `JobManager` (`KillSample`). |
| Matar Mini-Jefe / Jefe Mayor con daño VM | `25 / 60` | `250 / 600` | Mínimo `20%` del daño infligido por el jugador. |
| Encargo Diario Arcano (1–3 por día, Nv.4+) | `25 – 75` | `350 – 1200` | Registro único diario en `sorcery_commission_claims`. |

---

## 2. Sistema de Maná Expandido, Pociones y Meditación

### 2.1 Integración con `ManaManager.java`

Se preserva **100% de compatibilidad** con el código actual (`BASE_MAX_MANA = 100.0`, `BASE_REGEN_PER_SEC = 4.0`, `rankBonus = +10` en rangos N4/N5, `armorSetBonus = magic * 10.0`, `armorSetRegen = magic * 0.5`, `BotanyCombatMath.manaOverflowBonusRegenPerSec`, `ctm:mate_de_coca +15` y `ctm:inca_kola +45`).

#### Fórmula Aditiva de Maná Máximo
```text
maxMana = BASE_MAX_MANA (100.0)
        + armorSetBonus      // ArmorSetManager (0..40)
        + rankBonus          // +10 si Rango >= 4
        + jobBonus           // +15.0 * nivel_sorcerer (0..150)
        + grimoireBonus      // Grimorio equipado en offhand (0..120)
        + staffBonus         // Báculo/Varita en mainhand (0..80)
        + armorImbueBonus    // Sellos de Maná en armadura (0..140; máx. 4 piezas * 35)
        + tempOvermana       // Buff temporal de Néctar de Sobrecarga (0..120)
```

#### Fórmula Aditiva de Regeneración (`Maná / segundo`)
```text
regenPerSec = BASE_REGEN_PER_SEC (4.0)
            + armorSetRegen       // ArmorSetManager (0..2.0/s)
            + botanyOverflowRegen // BotanyCombatMath.manaOverflowBonusRegenPerSec
            + jobRegen            // +0.6 * nivel_sorcerer (0..6.0/s)
            + grimoireRegen       // Grimorio en offhand (0..5.0/s)
            + staffRegen          // Báculo/Varita en mainhand (0..3.0/s)
            + armorImbueRegen     // Sellos de Maná en armadura (0..4.0/s)
            + potionRegen         // Elixir de Maná Refinado (+6.0/s)
            + meditationRegen     // Meditación con Báculo (+20.0..+30.0/s)
```

> **Regla `MANA_BLACKOUT` (Botánica):** Si `botanyConsume().isManaBlackoutActive(uuid)` es `true`, la regeneración **se anula por completo** y `currentMana` permanece en `0.0` (misma prioridad inviolable actual).  
> **Regla de cambio de equipo:** Al desequipar un grimorio, báculo o pieza con sello de maná, `currentMana` se recorta (`clamp`) al nuevo `maxMana` sin generar maná gratis al re-equipar.

#### Reducción de Costo Combinada (`ManaManager.applyCostReduction`)
```text
totalReduction = min(0.50,
    staffCostReduction          // 0.00..0.25 según báculo
  + staffEssenceMatchReduction  // 0.00..0.12 si la esencia del báculo coincide con el elemento
  + runeEfficiencyBonus         // 0.10..0.25 por runa EFICIENCIA (solo 2 instrucciones siguientes)
)
finalCost = max(1.0, round1(baseCost * (1.0 - totalReduction)))
```
El techo global de **`0.50` (50%)** ya implementado en `ManaManager.applyCostReduction()` permanece intacto.

### 2.2 Consumibles de Maná y Meditación

| ID CraftEngine | Nombre | Efecto exacto | Duración | Cooldown | Receta (Mesa de Transmutación / GUI) |
| :--- | :--- | :--- | :---: | :---: | :--- |
| `ctm:mana_potion_minor` | **Poción de Maná Menor** | **`+65` Maná instantáneo** | Instantáneo | `12s` | `1× Glass Bottle` + `1× ctm:charged_amethyst` + `2× Lapis Lazuli` |
| `ctm:mana_elixir_refined` | **Elixir de Maná Refinado** | **`+150` Maná instantáneo** + **`+6.0/s` regen** | `20s` | `25s` | `1× ctm:mana_potion_minor` + `1× ctm:golden_nether_wart` + `2× ctm:energized_redstone` + `1× ctm:cobalt_ingot` |
| `ctm:arcane_overload_nectar` | **Néctar de Sobrecarga Arcana** | **`+240` Maná instantáneo** + **`+120` Sobremaná máx. temporal** | `30s` | `45s` | `1× ctm:mana_elixir_refined` + `1× ctm:recharged_diamond` + `1× ctm:osmium_ingot` + `1× Ghast Tear` + `1× ctm:essence_life` (T2+) |
| `ctm:meditation_incense` | **Incienso de Meditación** | Crea zona de aura `r=4m`: **+10.0/s regen extra** para aliados dentro (no stackea entre inciensos) | `25s` | `60s` | `1× ctm:golden_nether_wart` + `2× ctm:arcane_ink` + `1× Amethyst Shard` + `1× Charcoal` |

#### Mecánica: Meditación con Báculo
- **Activación:** Jugador agachado (`Shift`) + quieto (desplazamiento `< 0.15m/s` por `1.0s`) + sosteniendo cualquier varita/báculo en mano principal + **fuera de combate** (`≥ 5.0s` sin recibir ni infligir daño).
- **Efecto:** Despliega un sello sutil de meditación bajo los pies y añade **`meditationRegen`** según Tier de báculo: `T1 = +20/s`, `T2 = +22/s`, `T3 = +25/s`, `T4 = +27/s`, `T5 = +30/s`.
- **Cancelación instantánea:** Al soltar `Shift`, moverse, cambiar de ítem, recibir daño o lanzar un hechizo.

### 2.3 Curva Esperada de Maná por Etapa

| Etapa | Build Típica | Maná Máximo | Regen Pasiva | Puede sostener sin cortarse |
| :--- | :--- | :---: | :---: | :--- |
| **T1 Novato** | Sin equipo mágico (o `sorcerer` Nv.1) | `100 – 115` | `4.0 – 4.6/s` | Hechizos T1 (`15–45`), T2 pequeños (`50–95`) |
| **T2 Aprendiz** | Nv.3–4 + Varita Cobre + Grimorio T2 + 1 sello | `150 – 200` | `6.5 – 7.5/s` | Combos T2 (`50–95`) y T3 ligeros |
| **T3 Mago Mid** | Nv.5–6 + Báculo Cobalto/Azufre + Grimorio T3 + Set Cobalto | `240 – 300` | `10.5 – 12.0/s` | Hechizos T3 (`100–170`), T4 pequeños con poción |
| **T4 Archimago** | Nv.7–8 + Cetro Muki + Grimorio T4 + Sellos T3–T4 | `340 – 430` | `15.5 – 18.0/s` | Hechizos T4 (`180–280`) y `Modo Bucle` |
| **T5 Maestro** | Nv.10 + Báculo Amaru + Grimorio Iridio Oscuro + Sellos T5 + Néctar | `480 – 620` | `24.0 – 30.0/s` | Cataclismos T5 (`300–500+`) |

---

## 3. El Seudo-Lenguaje Rúnico (Gramática, Semántica, VM y Debug)

### 3.1 Estado de Ejecución (`SpellContext`)

Cada casteo instancia un `SpellContext` inmutable-por-rama en la VM:

| Campo | Tipo lógico | Valor inicial al lanzar | Descripción |
| :--- | :--- | :--- | :--- |
| `casterUuid` | `UUID` | Jugador que lanza | Dueño del casteo (respeta PvP, WorldGuard, anti-cheat y XP). |
| `pos` | `Vec3` (`world,x,y,z`) | Posición de ojos del lanzador | Cursor espacial; se mueve con `YO`, `MIRAR`, `MOVER_POS`, `CARGAR_MEM` o `AL_IMPACTAR`. |
| `dir` | `Vec3` (unitario) | Vector de mirada del lanzador | Dirección actual; se gira con `ROTAR_DIR` o se orienta con `APUNTAR_A`. |
| `target` | `EntityRef \| null` | `caster` (hasta que `MIRAR` o `PROYECTIL` golpee otra entidad) | Entidad activa sobre la que operan `DANO_*`, `ESTADO`, `IMPULSAR`, `APOYO`, `TELETRANSPORTAR`. |
| `targets` | `List<EntityRef>` | Lista vacía (`máx. 16`) | Lista poblada por `BUSCAR_ENTIDADES` y recorrida por `PARA_CADA`. |
| `memA`, `memB`, `memC` | `SpellValue \| null` | `null` | Registros de memoria (`Pos \| Entity \| Dir \| Number`), habilitados según nivel de `sorcerer` y báculo. |
| `opsUsed` / `opsLimit` | `int` | `0` / `min(64, staff.opsLimit)` | Contador de gas de ejecución (impide bucles infinitos). |
| `depth` | `int` | `0` (`máx. 2`) | Profundidad de anidación de `AL_IMPACTAR`. |
| `projectilesSpawned` | `int` | `0` (`máx. 12`) | Tope absoluto de proyectiles simultáneos generados por un casteo. |
| `hitCountsByEntity` | `Map<UUID, Integer>` | Vacío | Controla rendimientos decrecientes por multi-hit dentro del mismo casteo. |
| `nextEfficiencyRatio` | `double` / `int` | `0.0` / `0` ops restantes | Descuento de la última runa `EFICIENCIA` (aplica a las 2 instrucciones siguientes). |
| `nextMulticast` | `int` | `1` (`2` o `3` si precede `MULTICAST`) | Repite en abanico la siguiente acción `PROYECTIL` o `MIRAR`. |
| `debugTrace` | `List<DebugEntry>` | Vacío (solo si `/hechizo debug`) | Registro compacto de posiciones, ramas `SI` y costos por instrucción. |

### 3.2 Gramática Formal (EBNF) — Cinta Continua con Bloques Implícitos

La Mesa de Tejido Rúnico almacena una **cinta plana de slots `0..23`** (se lee izquierda → derecha, fila por fila). No se requieren runas `{`: las instrucciones compuestas abren bloque automáticamente y cierran con **`FIN`** (o implícitamente al terminar la cinta o al abrir `SINO`).

```ebnf
program       := mode_header? stmt* EOF ;
mode_header   := RUN_ONCE | LOOP(interval) | IMBUE_TRIGGER(trigger_type) ;

stmt          := simple_stmt
               | if_stmt
               | repeat_stmt
               | foreach_stmt
               | on_hit_stmt ;

simple_stmt   := YO | MIRAR(param) | MOVER_POS(param) | ROTAR_DIR(param)
               | APUNTAR_A(param) | BUSCAR_ENTIDADES(param)
               | GUARDAR_MEM(param) | CARGAR_MEM(param)
               | PROYECTIL(param) | SELLO_VISUAL(param)
               | DANO_FUEGO | DANO_HIELO | DANO_RAYO | DANO_ARCANO
               | EXPLOSION(param) | IMPULSAR(param) | ESTADO(param)
               | APOYO(param) | TELETRANSPORTAR
               | BLOQUE_TEMPORAL(param) | ALTERAR_BLOQUE(param)
               | ESPERAR(param) | MULTICAST(param) | EFICIENCIA(param) ;

if_stmt       := SI(condition) stmt* (SINO stmt*)? (FIN | EOF) ;
repeat_stmt   := REPETIR(count) stmt* (FIN | EOF) ;
foreach_stmt  := PARA_CADA stmt* (FIN | EOF) ;
on_hit_stmt   := AL_IMPACTAR stmt* (FIN | EOF) ;   (* debe seguir a PROYECTIL *)
```

**Reglas sintácticas de `on_hit_stmt`:**
- `AL_IMPACTAR` se enlaza al `PROYECTIL` inmediatamente anterior (puede haber un `ESPERAR` no; debe estar adyacente al `PROYECTIL`, o separado únicamente por modificadores ya aplicados al proyectil).
- Al impactar el proyectil en entidad o bloque sólido, la VM clona el contexto con `pos = hitPoint`, `target = hitEntity` (o `null` si fue bloque), `depth = parent.depth + 1` y ejecuta el sub-bloque.
- `BLOQUE` cerrado con `FIN` cierra el bloque abierto más interno (LIFO). Los bloques que queden abiertos al final de la cinta se cierran automáticamente (la vista previa avisa como `INFO`, no como error).

### 3.3 Códigos de Error Exactos del Compilador (`SorceryCompiler`)

| Código | Cuándo se dispara | Mensaje humano mostrado en la Mesa |
| :--- | :--- | :--- |
| `ERR_EMPTY_PROGRAM` | 0 runas colocadas en la cinta. | `"La cinta está vacía. Coloca al menos una runa (ej. Mirar + Fuego)."` |
| `ERR_SLOTS_EXCEEDED` | Runas colocadas `> min(jobMaxSlots, staffMaxSlots)`. | `"Excedes los {max} slots disponibles de tu báculo/nivel (slot #{idx})."` |
| `ERR_UNEXPECTED_ELSE` | `SINO` sin un `SI` abierto en el tope de la pila. | `"Slot #{idx}: 'SINO' no tiene un 'SI' abierto antes."` |
| `ERR_UNEXPECTED_END` | `FIN` con pila de bloques vacía. | `"Slot #{idx}: 'FIN' sobra; no hay ningún bloque abierto que cerrar."` |
| `ERR_MISSING_PROJECTILE_FOR_ON_HIT` | `AL_IMPACTAR` no sigue inmediatamente a `PROYECTIL`. | `"Slot #{idx}: 'Al Impactar' debe ir justo después de 'Proyectil'."` |
| `ERR_MAX_DEPTH` | `AL_IMPACTAR` anidado a profundidad `> 2`. | `"Slot #{idx}: Profundidad máxima (2) de 'Al Impactar' superada."` |
| `ERR_REQUIRES_REGISTER` | `GUARDAR_MEM` / `CARGAR_MEM` / `APUNTAR_A(A/B/C)` usa un registro no habilitado por el nivel o báculo. | `"Slot #{idx}: El registro {reg} requiere Hechicero Nv.{reqLvl} y báculo compatible."` |
| `ERR_LOOP_NOT_ALLOWED` | Modo `LOOP` activado sin nivel `≥ 8` o báculo sin soporte de bucle. | `"El Modo Bucle requiere Hechicero Nv.8 y un báculo compatible (ej. Amaru/Muki)."` |
| `ERR_IMBUE_TRIGGER_INVALID` | Modo `IMBUE_TRIGGER` sellado en un báculo en vez de un pergamino, o con `LOOP` simultáneo. | `"Los disparadores de imbuición solo pueden sellarse en Pergaminos (no en Modo Bucle)."` |

### 3.4 Los 3 Modos de Ejecución del Pergamino / Báculo

| Modo | Reglas exactas | Límites de seguridad |
| :--- | :--- | :--- |
| **`RUN_ONCE`** | Se ejecuta 1 vez al hacer `Click Derecho` con báculo o pergamino. | `opsLimit = min(64, staff.opsLimit)`. |
| **`LOOP`** | Repite la cinta cada `intervalo ∈ {0.5s, 1.0s, 1.5s, 2.0s}` mientras el jugador mantenga el toggle activo (`Shift + Click Izq.`) y tenga maná. | Duración máx. **`15s`** por activación; máx. **`1` bucle activo** por jugador; cobra maná **en cada ciclo**; se cancela al morir, desconectarse, entrar en región `PVP=DENY` (si tiene acciones dañinas), cambiar de mundo o quedarse sin maná. |
| **`IMBUE_TRIGGER`** | Solo en **Pergaminos** destinados a imbuir armas, armaduras o herramientas. Disparadores: `ON_HIT` (arma/arco), `ON_DAMAGED` (armadura), `ON_KILL` (arma), `ON_MINE` (herramienta). | CD interno obligatorio: `ON_HIT = 6s`, `ON_DAMAGED = 10s`, `ON_KILL = 8s`, `ON_MINE = 6s` (escala hasta `30s` si el programa es T4–T5). **No** admite `LOOP`. `opsLimit` máximo = `24` (imbuición) para evitar lag en combate masivo. |

### 3.5 Catálogo Cerrado de las 30 Runas Base

Todas las runas son **paramétricas dentro de la Mesa**: `Click Derecho` sobre la runa colocada cicla el parámetro principal; `Shift + Click Derecho` cicla el segundo parámetro (si tiene). Las runas `T1–T5` comparten el mismo `ID base` y guardan su tier (`1..5`) en PDC (`ctm:rune_tier`).

| # | ID lógico | ID CraftEngine | Categoría (Color) | Parámetros (`Click Der.` / `Shift+Der.`) | Maná T1 | Ops | Patrón / Color Círculo | Fase |
| :-: | :--- | :--- | :--- | :--- | :---: | :---: | :--- | :-: |
| 1 | `YO` | `ctm:rune_self` | Cursor (Cian `#22D3EE`) | — | `1` | `1` | `world` `#22D3EE` | F1 |
| 2 | `MIRAR` | `ctm:rune_look` | Cursor (Cian `#22D3EE`) | Alcance: `8 / 14 / 20 / 26m` | `3` | `1` | `trigger` `#38BDF8` | F1 |
| 3 | `MOVER_POS` | `ctm:rune_move_pos` | Cursor (Cian `#22D3EE`) | Dir: `arriba/abajo/adelante/atrás/izq/der` · Dist: `2/4/8/16/18m` | `3` | `1` | `gravity` `#38BDF8` | F1 |
| 4 | `ROTAR_DIR` | `ctm:rune_rotate_dir` | Cursor (Cian `#22D3EE`) | Eje: `yaw/pitch` · Ángulo: `+15/+30/+45/+90/-30/-45°` | `2` | `1` | `gravity` `#0EA5E9` | F1 |
| 5 | `APUNTAR_A` | `ctm:rune_aim_at` | Cursor (Cian `#22D3EE`) | Objetivo: `A / B / C / YO` | `2` | `1` | `trigger` `#67E8F9` | F1 |
| 6 | `BUSCAR_ENTIDADES` | `ctm:rune_search` | Cursor (Cian `#22D3EE`) | Radio: `3/5/7m` · Filtro: `enemigos/aliados/todos/jugadores` | `6` | `2` | `condition` `#06B6D4` | F1 |
| 7 | `GUARDAR_MEM` | `ctm:rune_mem_store` | Memoria (Dorado `#FACC15`) | Reg: `A / B / C` · Tipo: `POS / ENTIDAD / DIR` | `3` | `1` | `loop` `#FACC15` | F1 |
| 8 | `CARGAR_MEM` | `ctm:rune_mem_load` | Memoria (Dorado `#FACC15`) | Reg: `A / B / C` | `2` | `1` | `loop` `#FDE047` | F1 |
| 9 | `PROYECTIL` | `ctm:rune_projectile` | Forma (Azul `#60A5FA`) | Vel: `rápido/normal/pesado` · Trayectoria: `recto/gravedad/homing` | `7` | `2` | `trigger` `#60A5FA` | F1 |
| 10 | `SELLO_VISUAL` | `ctm:rune_seal_visual` | Forma (Azul `#60A5FA`) | Radio: `2/3/5m` · Dur: `1/2/3/5s` (`suelo/frontal`) | `4` | `1` | *(hereda sig.)* | F1 |
| 11 | `DANO_FUEGO` | `ctm:rune_dmg_fire` | Acción (Rojo `#F97316`) | Base PvE `T1`: `8.0` (+quemadura `2s`) | `9` | `1` | `fire` `#EF4444` | F1 |
| 12 | `DANO_HIELO` | `ctm:rune_dmg_ice` | Acción (Celeste `#38BDF8`) | Base PvE `T1`: `7.5` (+lentitud `1.5s`) | `8` | `1` | `ice` `#38BDF8` | F1 |
| 13 | `DANO_RAYO` | `ctm:rune_dmg_lightning` | Acción (Amarillo `#EAB308`) | Base PvE `T1`: `9.5` (rayo visual `strikeLightningEffect`) | `11` | `1` | `lightning` `#FACC15` | F1 |
| 14 | `DANO_ARCANO` | `ctm:rune_dmg_arcane` | Acción (Violeta `#A855F7`) | Base PvE `T1`: `8.5` (ignora `25%` armadura vanilla) | `10` | `1` | `umbra` `#A855F7` | F1 |
| 15 | `EXPLOSION` | `ctm:rune_explosion` | Acción (Naranja `#FB923C`) | Radio: `2.5/3.5/5.0m` · Elem: `fuego/hielo/rayo/arcano/umbra` | `14` | `2` | `fire`/`elem` `#F97316` | F1 |
| 16 | `IMPULSAR` | `ctm:rune_impulse` | Acción (Verde-Cian `#2DD4BF`) | Dir: `dir/arriba/abajo/hacia_pos/desde_pos` · Fuerza: `0.5/0.9/1.3/1.8` | `7` | `1` | `gravity` `#2DD4BF` | F1 |
| 17 | `ESTADO` | `ctm:rune_status` | Acción (Morado `#C084FC`) | Tipo: `quemar/congelar/levitar/cegar/silenciar/veneno/wither` · Dur: `1–4s` | `8` | `1` | `umbra` `#C084FC` | F1 |
| 18 | `APOYO` | `ctm:rune_support` | Acción (Verde `#4ADE80`) | Tipo: `curar/escudo/limpiar` (respeta techo `30.0 HP`) | `11` | `1` | `life` `#4ADE80` | F1 |
| 19 | `TELETRANSPORTAR` | `ctm:rune_teleport` | Acción (Fucsia `#E879F9`) | Sujeto: `target→pos` / `yo→pos` (chequeo de bloques sólidos + WG) | `16` | `2` | `gravity` `#E879F9` | F1 |
| 20 | `BLOQUE_TEMPORAL` | `ctm:rune_temp_block` | Mundo (Ámbar `#F59E0B`) | Tipo: `hielo/piedra_arcana/luz` · Dur: `3/6/9/12s` | `6` | `2` | `world` `#F59E0B` | F1 |
| 21 | `ALTERAR_BLOQUE` | `ctm:rune_alter_block` | Mundo (Ámbar `#F59E0B`) | Acción: `encender/congelar_agua/derretir/romper` (req. `WG canBuild`) | `8` | `2` | `world` `#D97706` | F1 |
| 22 | `AL_IMPACTAR` | `ctm:rune_on_hit` | Flujo (Amarillo `#FDE047`) | — (abre sub-bloque ejecutado al impactar `PROYECTIL`) | `4` | `1` | `trigger` `#FDE047` | F1 |
| 23 | `ESPERAR` | `ctm:rune_wait` | Flujo (Amarillo `#FDE047`) | Tiempo: `0.2 / 0.4 / 0.6 / 1.0 / 1.5 / 2.0 / 3.0s` | `2` | `1` | `loop` `#FCD34D` | F1 |
| 24 | `REPETIR` | `ctm:rune_repeat` | Flujo (Magenta `#EC4899`) | Conteo: `2 / 3 / 4 / 6 / 8` (capado por `opsLimit`) | `3` | `1` | `loop` `#EC4899` | F1 |
| 25 | `PARA_CADA` | `ctm:rune_foreach` | Flujo (Magenta `#EC4899`) | Máx. entidades iteradas: `4 / 8 / 12 / 16` | `4` | `1` | `condition` `#DB2777` | F1 |
| 26 | `SI` | `ctm:rune_if` | Flujo (Magenta `#EC4899`) | **13 condiciones** *(ver lista debajo)* | `2` | `1` | `condition` `#A855F7` | F1 |
| 27 | `SINO` | `ctm:rune_else` | Flujo (Magenta `#EC4899`) | — | `1` | `0` | `condition` `#9333EA` | F1 |
| 28 | `FIN` | `ctm:rune_end` | Flujo (Gris Claro `#CBD5E1`) | — | `0` | `0` | — | F1 |
| 29 | `MULTICAST` | `ctm:rune_multicast` | Modificador (Lima `#84CC16`) | Copias en abanico: `×2 / ×3` (solo afecta siguiente `PROYECTIL`/`MIRAR`) | `+4` *(base)* | `1` | `trigger` `#84CC16` | F1 |
| 30 | `EFICIENCIA` | `ctm:rune_efficiency` | Modificador (Lima `#84CC16`) | Descuento: `-10%/-15%/-20%/-25%` en las 2 siguientes instrucciones | `0` | `0` | `life` `#A3E635` | F1 |

> **Las 13 Condiciones de `SI` (`ctm:rune_if`):**
> `HAY_ENTIDAD` · `ES_ENEMIGO` · `ES_JUGADOR` · `ES_JEFE` · `EN_LLAMAS` · `CONGELADO` · `EN_EL_AIRE` · `EN_AGUA` · `VIDA_BAJA (<40%)` · `MANA_ALTO (>50%)` · `DE_NOCHE` · `LLUEVE` · `AZAR_50`.

### 3.6 Ejecución Parcial por Maná ("Quedarse a medias")

1. **Cobro en tiempo de ejecución (no prepago):** Cada instrucción cobra su costo (`applyCostReduction(baseCost * tierManaMult, totalReduction)`) **en el instante en que la VM intenta ejecutarla**.
2. **Al faltar maná (`currentMana < instrCost`):**
   - `currentMana` se fija en `0.0`.
   - El hilo actual y cualquier sub-bloque o proyectil hijo no lanzado **se detienen inmediatamente**.
   - Efecto visual/sonoro de **Fallo Arcano**: partículas `Particle.LARGE_SMOKE` + `Particle.ELECTRIC_SPARK` en `ctx.pos` y sonido `ENTITY_FIREWORK_ROCKET_BLAST` grave (`pitch 0.55`).
   - Feedback exacto al jugador en chat/actionbar: `"⚡ Maná agotado en paso #{idx} ({runeName}): necesitabas {req}, tenías {cur}."`
   - Si el déficit de la instrucción que falló es **`≥ 80.0` Maná**, se aplica **Sobrecarga Arcana**: `NAUSEA` visual `2s` (40 ticks) + bloqueo de casteo de `1.5s`.
3. **Advertencia preventiva en UI:** La Mesa de Tejido muestra el costo total estimado; si excede el `maxMana` actual del jugador, marca un badge naranja `⚠ Requiere más Maná` (no bloquea compilar ni sellar).

### 3.7 Modo Traza / Debug (`/hechizo debug`)

- Toggle por jugador (persistido en memoria de sesión; `sorcerer` Nv.1+, sin ventaja en combate).
- Al lanzar un hechizo con debug activo:
  - Dibuja marcadores de partículas por `1.5s` (`30` ticks) solo visibles para el lanzador:
    - Verde (`#4ADE80`): puntos `pos` alcanzados y flecha de `dir`.
    - Amarillo (`#FACC15`): evaluaciones `SI` y saltos de `CARGAR_MEM`.
    - Rojo (`#EF4444`): fallo por maná, `opsLimit` alcanzado o bloqueo de `WorldGuard`.
  - Mensaje compacto en chat:
    ```text
    [Debug] 14/36 ops · 118.4 Maná · #1 mirar→(124,65,-18) · #2 SI(en_aire)=TRUE · #3 rayo→Zombie(28.5 dmg)
    ```

### 3.8 Ejemplos de Programas Emergentes (Sin Hardcodeo)

1. **Chispa Básica (T1, 2 runas, `12 Maná`, `2 ops`, `8.0 PvE`):**
   ```text
   MIRAR(14m)
   DANO_FUEGO(T1)
   ```
   *Círculo:* 1 capa `trigger` cian → `fire` rojo (0.75× escala).

2. **Vórtice de Umbra (T3, 8 runas, `~155 Maná`, `26 ops`):**
   ```text
   MIRAR(16m)
   SELLO_VISUAL(r=5m, 3s)
   REPETIR(6)
     ESPERAR(0.4s)
     BUSCAR_ENTIDADES(5m, enemigos)
     PARA_CADA(4)
       IMPULSAR(hacia_pos, 0.9)
     FIN
   FIN
   ```
   *Círculo:* `trigger` cian (núcleo) → `loop` magenta (medio) → `gravity` turquesa (exterior).

3. **Nova de Escarcha 360° (T3, 7 runas, `~168 Maná`, `34 ops`):**
   ```text
   REPETIR(8)
     ROTAR_DIR(yaw, +45°)
     PROYECTIL(rapido, recto, T3)
     AL_IMPACTAR
       DANO_HIELO(T3)
       ESTADO(congelar, 2s)
     FIN
   FIN
   ```

4. **Cataclismo de Meteorito (T5, 13 runas, `~420 Maná`, `32 ops`, `~195–235 PvE`):**
   ```text
   MIRAR(24m)
   GUARDAR_MEM(A, POS)
   SELLO_VISUAL(r=5m, 2s, suelo)
   MOVER_POS(arriba, 18m)
   SELLO_VISUAL(r=5m, 1.5s, suelo)
   ESPERAR(1.0s)
   APUNTAR_A(A)
   PROYECTIL(pesado, recto, T5)
   AL_IMPACTAR
     EXPLOSION(r=5m, fuego, T5)
     BUSCAR_ENTIDADES(5m, enemigos)
     PARA_CADA(8)
       DANO_FUEGO(T5)
       ESTADO(quemar, 4s)
       IMPULSAR(desde_pos, 1.3)
     FIN
   FIN
   ```

---

## 4. Fórmulas de Balanceo en 5 Tiers (`T1 → T5`)

### 4.1 Referencia del Entorno Actual (`plugin-core`)

| Fuente actual | Daño PvE de referencia | HP Jefe / Jugador |
| :--- | :---: | :--- |
| Espada Iridio (melee T3) | `~16 – 18` | `CHULLACHAQUI`: **`160 HP`** (Overworld) |
| Habilidades armas (`WeaponAbilityListener`) | `6.0 – 9.5` por golpe | `SUPAY_AZUFRE`: **`240 HP`** (Nether) |
| `amaru_staff` actual (3 pilares `9.5`) | `~28.5` | `CENTINELA_VACIO`: **`320 HP`** (End) |
| Jugador (`ArmorSetManager.MAX_COMBINED_HP`) | Techo **`30.0 HP`** | `EL_MUKI`: **`450 HP`** · `EL_TUNCHE`: **`550 HP`** · `AMARU`: **`750 HP`** |

### 4.2 Tabla de Multiplicadores por Tier

| Tier | `dmgMult` (Daño PvE) | `manaMult` (Costo Maná) | `radiusMult` | `durationMult` | `impulseMult` | Daño típico combo | Maná típico combo |
| :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: |
| **T1 Común** | `1.00×` | `1.00×` | `1.00×` | `1.00×` | `1.00×` | `8 – 16` | `15 – 45` |
| **T2 Refinada** | `1.45×` | `1.40×` | `1.10×` | `1.15×` | `1.10×` | `18 – 34` | `50 – 95` |
| **T3 Arcana** | `2.10×` | `2.00×` | `1.20×` | `1.30×` | `1.20×` | `38 – 65` | `100 – 170` |
| **T4 Maestra** | `3.00×` | `2.85×` | `1.35×` | `1.45×` | `1.30×` | `75 – 120` | `180 – 280` |
| **T5 Cataclismo** | **`4.30×`** | **`4.00×`** | `1.50×` | `1.60×` | `1.40×` | **`140 – 240+`** | **`300 – 500+`** |

**Techos físicos absolutos (inviolables incluso con T5 + esencias):**
- Radio máximo de explosión / búsqueda: **`7.5 m`**.
- Fuerza máxima de `IMPULSAR`: **`1.8`**.
- Duración máxima de CC (`congelar`, `levitar`, `cegar`, `silenciar`): **`4.0 s` en PvE**, **`2.0 s` en PvP**.

### 4.3 Fórmulas Exactas de Daño, Rendimientos Decrecientes, PvP y Cooldown

```text
// 1. Daño PvE de una acción individual
rawPveDamage = baseActionDmg * tierDmgMult[tier]
             * (1.0 + staffPowerBonus)          // 0.00..0.25
             * (1.0 + matchingEssenceBonus)     // 0.00..0.35 (T1..T5)
             * (1.0 + armorImbueElementBonus)   // 0.00..0.15

// 2. Rendimiento decreciente por multi-hit al mismo objetivo en un mismo casteo
// hitIndex = 0 (1er golpe), 1 (2do), 2 (3ro), >=3 (4to+)
multiHitScale = [1.00, 0.75, 0.55, 0.40][min(hitIndex, 3)]
finalPveDamage = min(240.0 - targetAccumulatedDmgInCast, rawPveDamage * multiHitScale)

// 3. Daño PvP (respetando techo de 30.0 HP en jugadores — evita one-shot invisible)
finalPvpDamage = min(24.0 - targetAccumulatedPvpDmgInCast, finalPveDamage * 0.25)

// 4. Cooldown dinámico del casteo (compatible con BotanyCombatMath.applyManaOverflowCooldown)
multicastPenaltyMs = max(0, multicastTotalExtraCopies) * 900L
baseCooldownMs     = clamp(600L + (opsExecuted * 120L) + (tierMax * 1200L) + multicastPenaltyMs, 600L, 30_000L)
finalCooldownMs    = BotanyCombatMath.applyManaOverflowCooldown(baseCooldownMs, manaOverflowLevel)
```

- **Telegraph obligatorio:** Todo hechizo compilado cuyo daño potencial PvE supere **`60.0`** añade automáticamente un **círculo de aviso (`0.8s` en T3–T4, `1.2s` en T5)** antes de aplicar daño o detonar `EXPLOSION`/`DANO_RAYO` si el programa no incluyó ya un `ESPERAR ≥ 0.8s`.
- **Inmunidad de CC en PvP:** Un jugador afectado por `congelar`, `levitar`, `cegar` o `silenciar` gana **`4.0 s` de inmunidad** a ese mismo CC.

---

## 5. Materiales, Crafteo Híbrido, Herrero, Botín de Jefes e Imbuición

### 5.1 Catálogo de los 17 Reactivos y Materiales Arcanos

| # | ID CraftEngine | Nombre | Rama | Estación | Receta Exacta |
| :-: | :--- | :--- | :--- | :--- | :--- |
| 1 | `ctm:charged_amethyst` | **Amatista Cargada** | Alquimia | Transmutación GUI | `1× Amethyst Shard` + `1× Experience Bottle` |
| 2 | `ctm:arcane_ink` | **Tinta Arcana** | Alquimia | Transmutación GUI | `1× Glow Ink Sac` + `2× Lapis Lazuli` + `1× Glowstone Dust` |
| 3 | `ctm:void_ink` | **Tinta del Vacío** | Alquimia | Transmutación GUI / Altar | `1× ctm:arcane_ink` + `2× Chorus Fruit` + `1× ctm:void_sentinel_shard` |
| 4 | `ctm:golden_nether_wart` | **Verruga del Nether Dorada** | Alquimia | Transmutación GUI | `1× Nether Wart` + `4× Gold Nugget` + `1× Experience Bottle` |
| 5 | `ctm:recharged_diamond` | **Diamante Recargado** | Mineral | Transmutación GUI | `1× Diamond` + `3× Experience Bottle` + `1× ctm:cobalt_ingot` |
| 6 | `ctm:energized_redstone` | **Polvo de Redstone Energizado** | Redstone | Transmutación GUI | `4× Redstone` + `1× ctm:charged_amethyst` |
| 7 | `ctm:arcane_quartz_clock` | **Reloj de Cuarzo Arcano** | Redstone | Transmutación GUI | `2× Quartz` + `2× ctm:energized_redstone` + `1× Copper Ingot` |
| 8 | `ctm:memory_prism` | **Prisma de Memoria** | Redstone | Transmutación GUI | `1× Comparator` + `1× ctm:recharged_diamond` + `1× ctm:cobalt_ingot` |
| 9 | `ctm:resonant_echo_core` | **Núcleo de Eco Resonante** | Redstone | Altar Arcano (Ritual) | `2× Echo Shard` + `1× Ender Eye` + `2× ctm:osmium_ingot` + `1× ctm:memory_prism` |
| 10 | `ctm:crystalline_blaze_ash` | **Ceniza de Blaze Cristalina** | Alquimia | Transmutación GUI | `2× Blaze Powder` + `1× Magma Cream` + `1× Charcoal` |
| 11 | `ctm:eternal_andean_ice` | **Hielo Eterno Andino** | Alquimia | Transmutación GUI | `2× Blue Ice` + `2× Snowball` + `1× Lapis Lazuli` |
| 12 | `ctm:resonant_lightning_rod` | **Pararrayos Resonante** | Redstone | Transmutación GUI | `1× Lightning Rod` + `2× ctm:energized_redstone` + `1× Prismarine Shard` |
| 13 | `ctm:corrupted_soul_dust` | **Polvo de Alma Corrompida** | Alquimia | Transmutación GUI | `2× Soul Sand` + `1× Fermented Spider Eye` + `1× ctm:golden_nether_wart` |
| 14 | `ctm:blank_rune_stone` | **Piedra Rúnica Virgen** | Mineral | Transmutación GUI | `2× Smooth Stone` (o `ctm:sillar_block`) + `1× ctm:charged_amethyst` *(produce 2×)* |
| 15 | `ctm:osmium_rune_plate` | **Placa Rúnica de Osmio** | Herrero | Forja Herrero (`ForgeService`) | `2× ctm:osmium_ingot` + `1× ctm:recharged_diamond` + `1× ctm:blank_rune_stone` |
| 16 | `ctm:iridium_rune_plate` | **Placa Rúnica de Iridio** | Herrero | Forja Herrero (`ForgeService`) | `2× ctm:iridium_ingot` + `1× ctm:resonant_echo_core` + `1× ctm:osmium_rune_plate` |
| 17 | `ctm:blank_scroll` | **Pergamino Arcano Virgen** | Alquimia | Transmutación GUI | `2× Paper` + `1× ctm:arcane_ink` + `1× String` |

**Receta de mejora de Runas por Tier:**
- **T1:** `1× ctm:blank_rune_stone` + reactivo de rama (Transmutación GUI).
- **T2:** `1× Runa T1` + `1× ctm:recharged_diamond` (o `ctm:arcane_quartz_clock` para flujo) + `1× ctm:cobalt_ingot` (Transmutación GUI).
- **T3:** `1× Runa T2` + `1× ctm:titanium_ingot` o `ctm:tungsten_ingot` + reactivo elemental/jefe menor (Transmutación GUI).
- **T4:** `1× Runa T3` + `1× ctm:osmium_rune_plate` + drop de Jefe (`Muki`/`Tunche`/`Centinela`) (**Altar Arcano Ritual**).
- **T5:** `1× Runa T4` + `1× ctm:iridium_rune_plate` + `1× ctm:amaru_scale` + `1× Nether Star` o `Heart of the Sea` (**Altar Arcano Ritual**).

### 5.2 Botín RPG en los 6 Jefes Actuales (`BossSpawnManager`)

| Jefe | HP | Drop actual (preservado) | Drop nuevo / Bonus Hechicería | Probabilidad |
| :--- | :---: | :--- | :--- | :---: |
| **Chullachaqui** *(Mini, Overworld)* | `160` | Loot actual | **`ctm:chullachaqui_ancestral_root`** *(Raíz Ancestral)* + Runas T2 (`APOYO`, `BLOQUE_TEMPORAL`) | `100%` (1× raíz) · `35%` runa |
| **Supay de Azufre** *(Mini, Nether)* | `240` | `ctm:sulfur_catalyst` | Runas T2–T3 Fuego (`DANO_FUEGO`, `EXPLOSION`, `SI:EN_LLAMAS`) | `40%` runa |
| **Centinela del Vacío** *(Mini, End)* | `320` | Loot actual | **`ctm:void_sentinel_shard`** *(Fragmento del Vacío)* + Runas T2–T3 (`TELETRANSPORTAR`, `GUARDAR_MEM`) | `100%` (1× frag.) · `40%` runa |
| **El Muki** *(Mayor, La Rinconada)* | `450` | `ctm:muki_osmium_heart` | Runas T3–T4 (`IMPULSAR`, `ALTERAR_BLOQUE`, `REPETIR`) + `1–2× ctm:osmium_rune_plate` | `50%` runa · `30%` placa |
| **El Tunche** *(Mayor, Overworld)* | `550` | `ctm:tunche_whistling_soul` | Runas T3–T4 (`DANO_HIELO`, `ESTADO`, `SI:DE_NOCHE`) + `ctm:essence_umbra` (T3) | `50%` runa · `25%` esencia |
| **Amaru** *(Mayor, El End)* | `750` | `ctm:amaru_scale` | Runas T4–T5 (`AL_IMPACTAR`, `EXPLOSION`, `DANO_RAYO`) + `ctm:iridium_rune_plate` | `60%` runa · `25%` placa |

*(Mobs comunes, Nether y End tienen `2%–5%` de probabilidad de soltar `ctm:blank_rune_stone`, `ctm:arcane_ink` o `ctm:charged_amethyst` cuando mueren a manos de jugadores).*

### 5.3 Sinergia Bidireccional Herrero ↔ Hechicero

- **Herrero → Hechicero (`ForgeRecipeCatalog`):**
  - Forja los **armazones metálicos** (`ctm:frame_cobalt_staff`, `ctm:frame_sulfur_staff`, `ctm:frame_tunche_staff`, `ctm:frame_muki_scepter`, `ctm:frame_amaru_staff`), los **broches de grimorio** (`ctm:grimoire_clasp_titanium`, `ctm:grimoire_clasp_osmium`, `ctm:grimoire_clasp_iridium`) y las **placas rúnicas** (`ctm:osmium_rune_plate`, `ctm:iridium_rune_plate`).
  - Los armazones **no pueden castear** por sí solos: el Hechicero debe realizar el **Ritual de Despertar** en el Altar Arcano combinando el armazón con el núcleo mágico/drop del jefe.
- **Migración sin pérdida de báculos existentes:**
  - `ctm:cobalt_staff` y `ctm:amaru_staff` ya existen en `weapons.yml` y `ForgeRecipeCatalog.java` (`forge_cobalt_staff`, `forge_amaru_staff`).
  - Las recetas antiguas se actualizan para producir los nuevos armazones en nuevos crafteos; **los ejemplares ya existentes** en inventarios/cofres se detectan automáticamente al sostenerlos y se inicializan con su hechizo clásico equivalente precargado (*Pulso Magnético* T2 / *Cólera de los Dos Mundos* T4) sin pérdida de encantamientos ni `ForgeMetadata`.
- **Hechicero → Herrero y Guerreros:**
  - Produce **Esencias Elementales** (`T1–T5`), **Sellos de Maná** (`T1–T5`) y **Pergaminos de Imbuición Reactiva** (`ON_HIT`, `ON_DAMAGED`, `ON_KILL`, `ON_MINE`) que se aplican sobre cualquier espada, hacha, arco, armadura o herramienta forjada.

### 5.4 Tabla Maestra de Varitas, Báculos (7) y Grimorios (5)

| ID CraftEngine | Nombre | Tier | Obtención | Slots | Ops | Registros | Bucle | Bonus Maná / Regen | Potencia / Reducción Costo | Ranuras Esencia | Hechizos Guardados |
| :--- | :--- | :---: | :--- | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: |
| `ctm:algarrobo_wand` | **Varita de Algarrobo** | **T1** | Transmutación GUI | `6` | `16` | — | No | `+15` / `+0.5/s` | `+0%` / `-0%` | `0` | `1` |
| `ctm:copper_amethyst_wand` | **Varita de Cobre y Amatista** | **T2** | Transmutación GUI | `9` | `24` | `A` | No | `+25` / `+0.8/s` | `+5%` / `-5%` | `1` | `2` |
| `ctm:cobalt_staff` *(rework)* | **Bastón de Cobalto** | **T3** | `frame_cobalt_staff` + Ritual | `14` | `36` | `A, B` | No | `+40` / `+1.2/s` | `+10%` / `-12%` | `1` | `2` |
| `ctm:sulfur_staff` | **Báculo de Azufre** | **T3** | `frame_sulfur_staff` + Ritual (`sulfur_catalyst`) | `14` | `38` | `A, B` | No | `+35` / `+1.0/s` | `+12%` (+20% Fuego) / `-10%` | `2` | `3` |
| `ctm:tunche_staff` | **Báculo Silbante** | **T4** | `frame_tunche_staff` + Ritual (`tunche_whistling_soul`) | `16` | `46` | `A, B` | No | `+55` / `+1.8/s` | `+15%` (+20% Hielo/Umbra) / `-15%` | `2` | `3` |
| `ctm:muki_scepter` | **Cetro de Osmio del Muki** | **T4** | `frame_muki_scepter` + Ritual (`muki_osmium_heart`) | `20` | `64` | `A, B, C` | **Sí** | `+65` / `+2.4/s` | `+18%` (-20% costo `REPETIR`/Bloques) / `-18%` | `2` | `4` |
| `ctm:amaru_staff` *(rework)* | **Báculo de Amaru** | **T5** | `frame_amaru_staff` + Ritual (`amaru_scale`) | **`24`** | **`64`** | `A, B, C` | **Sí** | **`+80` / `+3.0/s`** | **`+25%` / `-25%`** | **`3`** | **`4`** |

| ID CraftEngine (Offhand) | Nombre | Tier | Obtención | Bonus Maná / Regen | Pergaminos Rápidos | Pasiva |
| :--- | :--- | :---: | :--- | :---: | :---: | :--- |
| `ctm:grimoire_apprentice` | **Grimorio de Aprendiz** | **T1** | Transmutación GUI | `+20` / `+1.0/s` | `1` | — |
| `ctm:grimoire_cobalt` | **Grimorio de Cobalto** | **T2** | Transmutación GUI | `+40` / `+1.8/s` | `1` | `-5%` CD de cambio de hechizo |
| `ctm:grimoire_titanium` | **Grimorio de Titanio** | **T3** | `grimoire_clasp_titanium` + Ritual | `+65` / `+2.8/s` | `2` | `+5%` daño a objetivos con estado |
| `ctm:grimoire_osmium` | **Grimorio de Osmio** | **T4** | `grimoire_clasp_osmium` + Ritual | `+90` / `+3.8/s` | `2` | `+2` ops extra en `LOOP` (respeta cap `64`) |
| `ctm:grimoire_eclipse_iridium` | **Grimorio de Iridio Oscuro** | **T5** | `grimoire_clasp_iridium` + Ritual | **`+120` / `+5.0/s`** | **`3`** | `+10%` amplificación en combos de ≥2 elementos |

### 5.5 Esencias Elementales e Imbuición en Equipo

6 Esencias (`ctm:essence_fire`, `ctm:essence_ice`, `ctm:essence_lightning`, `ctm:essence_life`, `ctm:essence_gravity`, `ctm:essence_umbra`) en Tiers **I–V** + **`ctm:mana_seal`** (T1–T5):

- **En Varitas/Báculos (ranuras de esencia):**
  - Daño del elemento: `+7% / +14% / +21% / +28% / +35%` (T1–T5).
  - Reducción de costo del elemento: `-2% / -4% / -7% / -10% / -12%` (sujeto al cap global `-50%`).
- **En Armas / Armaduras (coexiste sin conflicto con `ForgeMetadata`):**
  - **Esencia en Arma:** `+1.0 / +2.0 / +3.0 / +4.0 / +5.0` daño elemental PvE (`×0.35` en PvP).
  - **Esencia en Armadura:** `+3% / +5% / +8% / +11% / +14%` resistencia a ese elemento (cap global `45%`).
  - **`ctm:mana_seal` en Armadura (1 por pieza):** `+10/+15/+22/+28/+35` Maná máx. y `+0.2/+0.4/+0.6/+0.8/+1.0/s` regen.
  - **Pergamino Reactivo (`IMBUE_TRIGGER`):** máximo **1 por pieza**, reemplazable con confirmación en la Mesa de Transmutación.

---

## 6. Círculos Mágicos Dinámicos Multicapa (`ItemDisplay` + CraftEngine + PacketEvents)

### 6.1 Texturas PNG Blancas con Transparencia (`tools/generate_sorcery_assets.py`)

Se generan **10 texturas base** `256×256` en **blanco puro (`#FFFFFF`) con canal alfa** (para teñido dinámico RGB), ubicadas en `server-local/plugins/CraftEngine/resources/ctm/resourcepack/assets/ctm/textures/item/magic_circles/`:

| Archivo PNG | ID Ítem CraftEngine | Uso / Patrón geométrico |
| :--- | :--- | :--- |
| `pattern_fire.png` | `ctm:circle_fire` | Puntas de llama radiales + triángulo ígneo interior |
| `pattern_ice.png` | `ctm:circle_ice` | Copo hexagonal cristalino + aristas de escarcha |
| `pattern_lightning.png` | `ctm:circle_lightning` | Anillo dentado + arcos eléctricos angulares |
| `pattern_life.png` | `ctm:circle_life` | Pétalos orgánicos concéntricos + nodos suaves |
| `pattern_umbra.png` | `ctm:circle_umbra` | Espiral sombría + lunas crecientes y espinas |
| `pattern_gravity.png` | `ctm:circle_gravity` | Órbitas elípticas + anillos planetarios |
| `pattern_condition.png` | `ctm:circle_condition` | Glifo geométrico de ojo / rombos de evaluación `SI` |
| `pattern_loop.png` | `ctm:circle_loop` | Doble cadena rúnica continua (para `REPETIR`/`LOOP`) |
| `pattern_world.png` | `ctm:circle_world` | Cuadrícula de compás y escuadra (bloques/entorno) |
| `pattern_trigger.png` | `ctm:circle_trigger` | Estrella de impacto de 8 puntas (`MIRAR`/`AL_IMPACTAR`) |

> **Nota de implementación (inicio de Fase 1):** Verificar en el resourcepack activo de `CraftEngine 26.11` la sintaxis exacta de `tints` dinámicos (`custom_model_data` / `dye` color component) al registrar `configuration/items/magic_circles.yml` y ejecutar `ce reload all`.

### 6.2 Algoritmo `MagicCircleSignatureExtractor` (Java Puro)

Al compilar un hechizo (o un sub-bloque `AL_IMPACTAR`), el extractor recorre las instrucciones **en orden de colocación**:

1. **Deduplicación consecutiva:** Ignora runas sin patrón (`FIN`) y no repite dos capas idénticas seguidas (`pattern + rgb`).
2. **Construcción de hasta 3 capas concéntricas** (en orden de aparición):
   - **Capa 1 (Núcleo interno):** `scale = 1.00 * tierScale`, `yOffset = +0.02`, `speed = +0.045 rad/tick`.
   - **Capa 2 (Anillo medio):** `scale = 1.55 * tierScale`, `yOffset = +0.04`, `speed = -0.028 rad/tick` *(contrarrotación)*.
   - **Capa 3 (Anillo exterior):** `scale = 2.20 * tierScale`, `yOffset = +0.06`, `speed = +0.015 rad/tick`.
3. **Multiplicador de escala por `tierMax`:** `T1 = 0.75×`, `T2 = 0.95×`, `T3 = 1.20×`, `T4 = 1.45×`, `T5 = 1.70×` (tope visual `5.5m` de radio en `SELLO_VISUAL`).
4. **Orientación:** `suelo` (plano horizontal `+Y`, conoffsets `+0.02/+0.04/+0.06` anti Z-fighting) o `frontal` (perpendicular a `ctx.dir`, proyectado `1.2m` frente a la varita).
5. **Ejemplo:** `SI(DE_NOCHE)` → `DANO_FUEGO` → `APOYO(curar)` produce:
   - Núcleo interno: `pattern_condition` `#A855F7` (índigo/violeta).
   - Anillo medio: `pattern_fire` `#EF4444` (rojo).
   - Anillo exterior: `pattern_life` `#4ADE80` (verde).

### 6.3 Renderizado `MagicCircleRenderer` vía `PacketEvents`

- Entidades virtuales `ITEM_DISPLAY` enviadas **solo por paquetes** (cero entidades persistentes en el mundo; imposible dejar círculos huérfanos tras un crash/restart).
- **Brillo máximo:** `Brightness(15, 15)` (emisivo total de noche y en cuevas).
- **Interpolación nativa:** `InterpolationDuration` en el cliente para crecimiento (`0.1 → 1.0 → 0.0`) y rotación suave a 60 FPS.
- **Límites anti-lag:**
  - Radio máximo de transmisión: **`32.0` bloques** (`CosmeticParticleGeometry.MAX_RENDER_RADIUS`).
  - Respeta `CosmeticManager.isThirdPartyParticlesHidden(viewerUuid)` (los propios siempre se ven; los de terceros se ocultan si el jugador activó el filtro anti-lag).
  - Máximo **`4` círculos activos simultáneos** por lanzador (el más antiguo se desvanece).
  - Máximo **`8` partículas `Particle.DUST`/tick** por círculo subiendo desde el borde.
  - Limpieza automática en `PlayerQuitEvent`, cambio de mundo y `onDisable()`.

---

## 7. Controles, GUIs (54 slots), Altar Físico y BetterHud

### 7.1 Controles en Combate

| Entrada | Condición | Acción |
| :--- | :--- | :--- |
| `Click Derecho` | Varita/Báculo o Pergamino en mano principal | Ejecuta el hechizo activo (`RUN_ONCE`). |
| `Tecla F` (`PlayerSwapHandItemsEvent`) | Varita/Báculo en mano principal (sin `Shift`) | Rota al siguiente hechizo guardado en el báculo (`event.setCancelled(true)` + feedback HUD/sonido). Con `Shift + F` permite el swap normal de offhand. |
| `Shift + Click Izquierdo` | Báculo con soporte `LOOP` en mano principal | Enciende / apaga `Modo Bucle`. |
| `Shift + Click Derecho` *(al aire)* | Varita/Báculo en mano principal | Abre el selector rápido de hechizos guardados (y acceso al slot de edición si tiene permiso). |

### 7.2 Mapa de Slots (`0–53`) — Mesa de Tejido Rúnico

Bloque custom `ctm:runic_loom` (o `/hechizo mesa`). Grilla de 6 filas × 9 columnas:

```text
[ 0][ 1][ 2][ 3][ 4][ 5][ 6] │ [ 7][ 8]   <- Fila 0: Cinta 0..5 + Slot 6 (Pergamino/Báculo) | 7: Modo (ONCE/LOOP/IMBUE) | 8: Estado
[ 9][10][11][12][13][14][15] │ [16][17]   <- Fila 1: Cinta 6..11 | 16: Copia | 17: Sellar Abierto/Sellado
[18][19][20][21][22][23][24] │ [25][26]   <- Fila 2: Cinta 12..17 | 25: Vista Círculo (3 capas) | 26: Debug/Info
[27][28][29][30][31][32][33] │ [34][35]   <- Fila 3: Cinta 18..23 | 34: Limpiar (Rojo + Confirm) | 35: Ayuda Gramática
[36][37][38][39][40][41][42] │ [43][44]   <- Fila 4: Separador / Pseudocódigo por bloque + Filtro
[45][46][47][48][49][50][51] │ [52][53]   <- Fila 5: [45] Cerrar | [46..48] Selector Hechizo del Báculo | [53] CTA: COMPILAR Y GRABAR
```

*(Nota: los índices exactos de la cinta de 24 slots son `[0..5, 9..14, 18..23, 27..32]` — 4 filas × 6 columnas — dejando la columna 6 como separador visual y las columnas 7–8 como panel de compilación).*

- **Interacción en cinta:** `Click Izq.` coloca/recoge runa; `Click Der.` cicla parámetro 1; `Shift + Click Der.` cicla parámetro 2.
- **Báculo vs Pergamino:** Con báculo las runas **no se consumen** (estilo *Noita*). Con pergamino las runas **se consumen** al pulsar `[53] COMPILAR Y GRABAR` (con botón `[17]` para elegir *Abierto* o *Sellado/Ofuscado* usando `1× ctm:void_ink`).
- **Compilador en vivo:** El slot `[8]` (Semáforo) muestra `✅ Compila`, `⚠ Maná insuficiente`, o `❌ Código ERR_* en slot #X` más el **pseudocódigo indentado completo**, costo estimado de maná, daño PvE/PvP estimado, cooldown y capas del círculo mágico.
- **Confirmación:** Limpiar la cinta (`[34]`) o sellar con costo `≥ 15,000 S/` abre confirmación en 1 clic adicional.

### 7.3 Mapa de Slots (`0–53`) — Mesa de Transmutación

Bloque custom `ctm:transmutation_table`:
- **Fila 0 (`[0..4]`):** 5 pestañas según Ley de Hick: `[0] Reactivos` · `[1] Runas T1–T3` · `[2] Pociones & Tintas` · `[3] Varitas & Grimorios` · `[4] Imbuición & Guía de Rituales`. `[8]` = Balance de S/ y Nivel de `sorcerer`.
- **Filas 1–4 (`[9..44]`):** Catálogo filtrable de recetas visibles (con indicador verde `✔ Lista` o rojo `✖ Faltan insumos`).
- **Fila 5:** `[45]` Cerrar · `[46..47]` Anterior/Siguiente · `[49]` Vista previa de insumo/resultado · `[53]` CTA: `TRANSMUTAR` (transacción atómica con rollback; excedentes enviados a `/recompensas`).

### 7.4 Ritual Físico en el Altar Arcano (`ctm:arcane_altar`)

1. El jugador coloca el bloque `ctm:arcane_altar` (requiere `WorldGuardBridge.canBuild`).
2. `Click Derecho` con cada material requerido (o los lanza sobre el bloque): los ítems quedan **ligados al `ownerUuid`** del ritual en `sorcery_altars` y flotan en órbita visual como `ItemDisplay` virtuales (nadie más puede recogerlos).
3. Al tener la receta completa, `Click Derecho` con una varita/báculo válida dispara el ritual (`5.0 s`):
   - Despliega el círculo mágico multicapa sobre el altar, ascienden los ítems al centro, partículas `END_ROD`/`DUST` y sonido ascendente.
   - Al terminar, entrega el resultado directamente al inventario (o `/recompensas` si está lleno) y otorga XP/Soles de `sorcerer`.
4. **Timeout de seguridad (`60s`) y desconexión:** Si el jugador se desconecta, rompe el altar o pasan `60s` sin activar, todos los insumos regresan al inventario o a `/recompensas` (cero pérdida / cero duplicación).

### 7.5 Integración con `BetterHud` (`HudBridge.java`)

Se conserva el listener `ctm_mana` (`0.0–1.0`) y `ctm_mana_layout` existentes, y se añaden:

| Hook / Placeholder | Tipo | Valor devuelto |
| :--- | :--- | :--- |
| `ctm_mana` *(existente)* | Listener (`0.0–1.0`) | `ManaManager.getManaRatio(uuid)` (actualizado al nuevo `maxMana` escalado). |
| `ctm_mana_text` | String | `"{cur}/{max}"` (ej. `"248/340"`). |
| `ctm_active_spell` | String | Nombre del hechizo activo del báculo (ej. `"Meteorito v2"` o vacío sin báculo). |
| `ctm_spell_cost` | String | Costo estimado de maná (ej. `"142 M"` o `""`). |
| `ctm_spell_loop_active` | Boolean | `true` si el jugador tiene un `Modo Bucle` corriendo. |

---

## 8. Persistencia (PDC + SQLite), `/mercado` y Arquitectura de Paquetes

### 8.1 Claves PDC Exactas (`NamespacedKey("ctm", ...)`)

| Categoría | Clave PDC | Tipo | Contenido |
| :--- | :--- | :--- | :--- |
| Runa | `ctm:rune_id` | `STRING` | ID lógico (ej. `DANO_FUEGO`, `SI`). |
| Runa | `ctm:rune_tier` | `INTEGER` | Tier `1..5`. |
| Runa | `ctm:rune_param1` / `ctm:rune_param2` | `STRING` | Parámetros serializados (opcional). |
| Pergamino | `ctm:scroll_program` | `STRING` | JSON compacto del AST compilado (solo en item servidor; nunca expuesto en lore si está sellado). |
| Pergamino | `ctm:scroll_mode` | `STRING` | `RUN_ONCE` \| `LOOP` \| `IMBUE_TRIGGER`. |
| Pergamino | `ctm:scroll_sealed` | `BYTE` | `0` = Abierto, `1` = Sellado (ofuscado). |
| Pergamino | `ctm:scroll_charges` / `ctm:scroll_max_charges` | `INTEGER` | Cargas restantes y máximas (`5–20`). |
| Pergamino | `ctm:scroll_author` / `ctm:scroll_hash` | `STRING` | UUID/nombre del autor y SHA-256 corto (anti-exploit XP). |
| Varita/Báculo | `ctm:staff_tier` | `INTEGER` | Tier `1..5`. |
| Varita/Báculo | `ctm:staff_active_slot` | `INTEGER` | Índice de hechizo activo (`0..3`). |
| Varita/Báculo | `ctm:staff_slots_json` | `STRING` | Array JSON de hasta 4 programas compilados + runas insertadas. |
| Varita/Báculo | `ctm:staff_essences_json` | `STRING` | Array JSON de esencias engarzadas (`id, tier`). |
| Imbuición | `ctm:imbue_element` / `ctm:imbue_element_tier` | `STRING` / `INTEGER` | Esencia elemental pasiva en arma/armadura. |
| Imbuición | `ctm:imbue_mana_seal_tier` | `INTEGER` | Sello de maná en pieza de armadura (`1..5`). |
| Imbuición | `ctm:imbue_trigger_json` | `STRING` | Pergamino reactivo imbuido (`trigger, cooldownMs, programJson`). |

**Bloque de Lore Independiente:** `━━━ Imbuición Arcana ━━━` (cerrado con `━━━━━━━━━━━━━━━`), renderizado aparte de `ForgeMetadata.LORE_HEADER_PLAIN` (`━━━ Forja RPG ━━━`) para que reforjar una pieza en la Forja nunca borre su imbuición arcana (y viceversa).

### 8.2 Esquema SQL Exacto (`DatabaseManager.java` — `ctm.db`)

```sql
CREATE TABLE IF NOT EXISTS sorcery_player_state (
    uuid              TEXT PRIMARY KEY,
    debug_enabled     INTEGER NOT NULL DEFAULT 0,
    last_combat_ms    INTEGER NOT NULL DEFAULT 0,
    last_xp_hash      TEXT,
    last_xp_hash_ms   INTEGER NOT NULL DEFAULT 0,
    total_casts       INTEGER NOT NULL DEFAULT 0,
    total_rituals     INTEGER NOT NULL DEFAULT 0,
    updated_at_ms     INTEGER NOT NULL DEFAULT 0
);

CREATE TABLE IF NOT EXISTS sorcery_commission_claims (
    day_key           TEXT NOT NULL,
    uuid              TEXT NOT NULL,
    commission_id     TEXT NOT NULL,
    reward_soles      REAL NOT NULL,
    reward_xp         REAL NOT NULL,
    claimed_at_ms     INTEGER NOT NULL,
    PRIMARY KEY (day_key, uuid, commission_id)
);

CREATE TABLE IF NOT EXISTS sorcery_altars (
    world             TEXT NOT NULL,
    bx                INTEGER NOT NULL,
    by                INTEGER NOT NULL,
    bz                INTEGER NOT NULL,
    owner_uuid        TEXT,
    items_json        TEXT NOT NULL DEFAULT '[]',
    started_at_ms     INTEGER NOT NULL DEFAULT 0,
    state             TEXT NOT NULL DEFAULT 'IDLE',
    PRIMARY KEY (world, bx, by, bz)
);
```

### 8.3 Integración con `/mercado` (`MarketManager.java`)

En `MarketManager.java` se añade una excepción explícita y segura sin abrir brechas a ítems arbitrarios renombrados:
- **Permitidos en `SELL` (P2P directo por item):**
  - Pergaminos (`ctm:spell_scroll`) tanto **Abiertos** como **Sellados** (con cargas intactas `charges == maxCharges` si se listan como nuevos, o precio visible con cargas actuales en el listing).
  - Runas (`ctm:rune_*`), Esencias (`ctm:essence_*`), Sellos de Maná (`ctm:mana_seal`), Reactivos arcanos, Armazones (`ctm:frame_*`), Broches (`ctm:grimoire_clasp_*`), Placas rúnicas, Varitas, Báculos y Grimorios.
- **Regla `isPristineData` para entregas `BUY`:** Los ítems sin estado dinámico (reactivos, placas, armazones, broches, esencias/runas vírgenes del mismo tier) siguen exigiendo pureza estándar (`damage == 0`, sin encantamientos ni renombre). Los **Pergaminos Sellados** y **Báculos programados** se permiten en `SELL` preservando sus claves PDC `ctm:scroll_*` / `ctm:staff_*` y validando que su nombre no contenga caracteres de control ni spoofing.
- **Rareza:** Agregar `_wand`, `grimoire_`, `frame_`, `rune_plate` a `isRareItem()` cuando corresponda (T3–T5 requieren rango mínimo en `BUY`).

### 8.4 Arquitectura de Paquetes (`com.elfr8d.chichatuminecraft.sorcery`)

```text
com.elfr8d.chichatuminecraft.sorcery/
├── core/   (JAVA PURO — 0 imports Bukkit/Paper — 100% testeable en JUnit 5)
│   ├── RuneType.java                    // Enum de las 30 runas base + metadata
│   ├── RuneCondition.java               // Enum de las 13 condiciones de SI
│   ├── RuneInstruction.java             // Record(type, tier, param1, param2)
│   ├── SpellProgram.java                // Programa compilado (AST, mode, hash, sig)
│   ├── SpellContext.java                // Cursor pos/dir/target/targets + memA/B/C + gas
│   ├── SorceryCompiler.java             // Compilador cinta -> AST + errores ERR_* + pseudocódigo
│   ├── SorceryMath.java                 // Fórmulas T1–T5, multi-hit, PvP cap, CD, maná
│   ├── MagicCircleSignatureExtractor.java // Orden de runas -> 1..3 capas (patrón, RGB, escala)
│   ├── SorceryRecipeCatalog.java        // Recetas GUI + Ritual Físico (validación pura)
│   └── SorceryMetadataLogic.java        // Validación pura PDC/lore/imbuición/market
├── runtime/ (Adaptadores Paper 26.3 / PacketEvents / WorldGuard)
│   ├── SorceryService.java              // Orquestador principal + lifecycle + comandos /hechizo
│   ├── SpellVmExecutor.java             // Ejecución tick-safe de AST, proyectiles, CC, debug
│   ├── MagicCircleRenderer.java         // ItemDisplay virtuales vía PacketEvents (32m, anti-lag)
│   ├── SorceryCombatListener.java       // Controles Click Der., F, Shift+Izq, triggers imbue, meditación
│   ├── SorceryLootListener.java         // Drops de los 6 jefes y mobs comunes
│   ├── SorceryMetadata.java             // Lectura/escritura PDC y lore de Imbuición Arcana
│   ├── SorceryAltarManager.java         // Rituales físicos en ctm:arcane_altar (60s timeout)
│   ├── SorceryConsumableListener.java   // Pociones de maná, Néctar de sobrecarga, Incienso
│   └── SorceryGuiManager.java           // GUIs 54 slots: Mesa de Tejido y Mesa de Transmutación
└── db/
    └── SorceryRepository.java           // Acceso SQLite a las 3 tablas sorcery_*
```

---

## 9. Matriz Anti-Exploit (12 Vectores)

| # | Vector de Exploit | Mitigación Exacta |
| :-: | :--- | :--- |
| 1 | **Bucle infinito / freeze de TPS** | Tope duro `opsLimit ≤ 64` por casteo; `LOOP` con intervalo mínimo `0.5s`, duración máx. `15s` y `1` bucle activo/jugador. |
| 2 | **Bomba exponencial (`MULTICAST` + `REPETIR` + `AL_IMPACTAR`)** | Profundidad máxima `depth ≤ 2`, `projectilesSpawned ≤ 12` por casteo, `targets.size() ≤ 16`. |
| 3 | **One-shot invisible en PvP** | Techo PvP `≤ 24.0 HP` por casteo (sobre `30.0 HP` máx.) + telegraph obligatorio `0.8–1.2s` cuando potencial `≥ 60 PvE`. |
| 4 | **Stunlock / levitación infinita en PvP** | CC máx. `2.0s` en PvP + inmunidad de `4.0s` al mismo efecto. |
| 5 | **Griefing de spawn / claims con `BLOQUE_TEMPORAL` o `ALTERAR_BLOQUE`** | `WorldGuardBridge.canBuild(p, loc)` obligatorio; `BLOQUE_TEMPORAL` nunca reemplaza bloques sólidos ni regiones protegidas y revierte siempre en `onDisable()`. |
| 6 | **Teleport a través de muros o hacia claims ajenos** | `TELETRANSPORTAR` verifica destino libre de bloques sólidos, fuera de vacío y respeta `WorldGuardBridge`. |
| 7 | **Dupeo de ítems en Transmutación / Altar / Tejido** | Transacciones atómicas con rollback (patrón `ForgeService`), `ownerUuid` por altar, timeout `60s`, overflow a `/recompensas`. |
| 8 | **Exploit de Maná infinito cambiando equipo** | Al cambiar báculo/grimorio/armadura se recorta `currentMana` al nuevo `maxMana`; `MANA_BLACKOUT` de Botánica siempre prevalece. |
| 9 | **Farm de XP/Soles compilando y borrando pergaminos** | Hash SHA-256 por programa + CD de XP `10s` por mismo hash + respeto estricto a `daily_cap` y `SPAWNER_PAY_RATIO = 0.15`. |
| 10 | **Lag masivo por círculos mágicos en eventos** | `PacketEvents` virtual (`ITEM_DISPLAY`), radio `32m`, tope `4` círculos/jugador, `≤ 8` partículas `DUST`/tick, respeta toggle anti-lag de `CosmeticManager`. |
| 11 | **Robo de recetas de Pergaminos Sellados** | Cuando `ctm:scroll_sealed == 1`, la GUI y el lore jamás envían el JSON ni el pseudocódigo al cliente (solo nombre, tier, costo y autor). |
| 12 | **Bypass de AuthMe o daño fuera de PvP** | `AuthBridge.isAuthenticated(p)` en cada listener/GUI y `WorldGuardBridge.isPvpDenied(loc)` tanto en lanzador como en objetivo. |

---

## 10. Plan por Fases, Pruebas JUnit 5 y Criterios de QA

### Fase 1 — Núcleo Jugable + Visuales Signature
- Profesión `sorcerer` en `JobManager` (`Nv. 1–10`) y expansión de `ManaManager` + placeholders BetterHud (`ctm_mana_text`, `ctm_active_spell`, `ctm_spell_cost`, `ctm_spell_loop_active`).
- Paquete `sorcery/core/` completo (30 runas, `SorceryCompiler`, `SorceryMath`, `MagicCircleSignatureExtractor`, `SorceryRecipeCatalog`).
- `SpellVmExecutor` con ejecución parcial por maná, `/hechizo debug` y seguridad `WorldGuardBridge`.
- `MagicCircleRenderer` vía `PacketEvents` + script Python `tools/generate_sorcery_assets.py` (10 PNGs blancos + íconos de runas T1–T2 + definición CraftEngine `magic_circles.yml`).
- Mesa de Tejido Rúnico (báculos + Pergaminos Abiertos y Sellados + Copiar) + Mesa de Transmutación (reactivos, runas T1–T2, pociones de maná, `ctm:algarrobo_wand`, `ctm:copper_amethyst_wand`, `ctm:grimoire_apprentice`).
- **Criterio de salida:** Compila limpio, JUnit 5 en verde, `ce reload all` sin errores de modelo/tint, un jugador Nv.1 puede craftear runas T1, programar un hechizo de 2–6 runas, ver el círculo multicapa y comprobar el corte parcial por maná.

### Fase 1.5 — Integración Total y Pulido de Fase 1 *(incorporado tras auditoría)*
- Sub-menú de **Hechicero** accesible desde `/jobs` (slot `0` → `openSorcererJob` con `renderJobCard` + accesos directos a Mesa de Tejido, Transmutación y Debug) y Clic Der. en `Jobs & Herrero` en `/cel`.
- Coordinación `WeaponAbilityListener` ↔ `SorceryCombatListener` en `ctm:cobalt_staff` y `ctm:amaru_staff` (sin doble disparo).
- Recetas vanilla en CraftEngine (`recipes/sorcery_recipes.yml`) para craftear `ctm:transmutation_table` y `ctm:runic_loom`.
- Pulido UX de `SorceryGuiManager`: **runas físicas movibles en báculo** (1 runa física = 1 slot, devuelta al retirarla, cero clonación), clic en `SLOT_TARGET` para retirar/cambiar destino, colocar báculo desde el inventario y 4.ª ranura (`slot 49`).
- Registro de `TabCompleter` para `/hechizo` (incluyendo sugerencias en `/hechizo dar`), sincronización inmediata de `ManaManager` al subir nivel de Hechicero o mover Grimorio a offhand, y entrada `jobs.unlock_costs.sorcerer` en `economy.yml`.
- Rediseño artístico **`32×32` en piedra tallada con 30 glifos únicos luminosos** para todas las runas base.

### Fase 2 — Ecosistema Mid/Late + Herrero + Jefes + Altar Físico
- `SorceryAltarManager` (`ctm:arcane_altar`, ritual de `5s`, timeout `60s`, rollback seguro).
- Runas **T3–T5**, placas rúnicas, armazones y broches en `ForgeRecipeCatalog` (Herrero).
- Rework y migración sin pérdida de `ctm:cobalt_staff` y `ctm:amaru_staff` + nuevos `ctm:sulfur_staff`, `ctm:tunche_staff`, `ctm:muki_scepter` y Grimorios T2–T5.
- Drops RPG en los 6 jefes (`ctm:chullachaqui_ancestral_root`, `ctm:void_sentinel_shard`, runas y placas).
- Esencias elementales T1–T5, `ctm:mana_seal` e **Imbuición Reactiva** (`ON_HIT`, `ON_DAMAGED`, `ON_KILL`, `ON_MINE`) coexistiendo con `ForgeMetadata`.
- `Néctar de Sobrecarga`, `Incienso de Meditación` y Meditación con báculo.

### Fase 3 — Economía P2P, Encargos y Pulido
- Excepción segura de Pergaminos/Runas/Esencias/Báculos en `MarketManager.java` (`/mercado`).
- Encargos Diarios Arcanos (`sorcery_commission_claims`) y balance fino en `economy.yml` según telemetría real.
- Modelos 3D dedicados (opcional en BetterModel/Blockbench) para las mesas, altar y báculos nuevos.

### Suite de Pruebas Unitarias JUnit 5 (Pure Core, sin `RegistryAccess`)
1. `SorceryCompilerTest`: bloques implícitos, `SI/SINO/FIN`, errores `ERR_*`, profundidad `AL_IMPACTAR`, límite de slots y registros `A/B/C`.
2. `SorceryVmTest`: `pos/dir/target`, `MEM A/B/C`, `REPETIR`, `PARA_CADA`, **ejecución parcial por maná** (corte exacto en paso `k`), `opsLimit ≤ 64`, `debugTrace`.
3. `SorceryMathTest`: multiplicadores T1–T5, multi-hit decreciente, techo PvE `240` y PvP `24`, techos de radio/impulso/CC, reducción de costo máx. `50%`, cooldown + `ManaOverflow`.
4. `MagicCircleSignatureExtractorTest`: orden de runas → capas (fuego→vida = rojo interno, verde externo), deduplicación consecutiva, escalado por tier y rotación alterna.
5. `SorceryMarketAndRecipeTest`: pureza en `MarketManager`, bloqueo de spoofing en Pergaminos Sellados, validación de recetas T1–T5.

### Checklist QA Manual (`server-local/`)
- Reload en orden obligatorio: `bettermodel reload` → `betterhud reload` → `ce reload all`.
- Ejecutar los 4 ejemplos de §3.8 con `/hechizo debug` y verificar círculos, partículas, `ops`, maná y daño en dummy/mobs.
- Intentar lanzar un **Meteorito T5** con un jugador Nv.1 (`100 Maná`) y confirmar que se queda a medias con humo, aviso exacto y sobrecarga.
- Probar PvP en zona normal vs región `PVP=DENY`, `BLOQUE_TEMPORAL` / `ALTERAR_BLOQUE` junto a un claim ajeno, y desconexión en mitad de un ritual en `ctm:arcane_altar`.
- Verificar coexistencia de `ForgeMetadata` + `Imbuición Arcana` al reforjar un báculo o espada en la Forja.
- Validar rendimiento con ≥ 4 jugadores lanzando círculos simultáneamente y con el toggle anti-lag activado.
