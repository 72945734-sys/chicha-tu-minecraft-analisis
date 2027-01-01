# Especificación v1.0: Daño Mágico PvP, Requisitoriado, Choro, Asesino y Rondero/Policía

> **Estado:** Especificación completa v1.0 — Lista para implementación por fases  
> **Fecha de elaboración:** `2026-12-30`  
> **Alcance:** `plugin-core` (`SorceryMath`, `SpellVmExecutor`, `PvpDuelManager`, `PvpAbuseManager`, `ClandestineJobManager`, `JobManager`, `GraveManager`, `ChatAndTabManager`, `DatabaseManager`, `EconomyBridge`), configuración CraftEngine (`Ganzúa`, `Daga de Asesino`, `San Martín` / `Macana de Policía`), `config.yml`, `economy.yml` y tests JUnit 5.

## Resumen Ejecutivo

Este documento consolida la especificación final acordada para construir el ecosistema completo de **PvP justo, anti-abuso y triángulo Criminal–Ley** con identidad peruana en *Chicha tu Minecraft*:

1. **Daño mágico PvP limpio y proporcional** (`100%` puro en `/duelo` y `ctm_arena_pvp`, `45%` fijo sin cap en mundo libre).
2. **Sistema global anti-abuso (`Power Score` + Estado Requisitoriado)** con lápida protegida, bloqueo temporal de servicios (`40m` / `80m`), **bounty permanente con cobro diferido y deuda negativa en rojo**, y filtro anti-lavado por clan/IP.
3. **Rework de `Choro` (`Ganzúa`) y `Asesino` (`Daga de Asesino`)** con mayor incentivo, pasiva PvE, duelo forzado melee en domo, inmunidad de `3h`, tabloide por `Power Score`, detección escalada por desbalance y reparto de botín robado.
4. **Nuevo oficio de Ley: `Rondero` (Andina) / `Policía` (Española)** con `San Martín` / `Macana de Policía`, despacho aleatorio de `1–3` oficiales (`TP` a `15–20` bloques tras `10s`), redada en domo (Opción A) y progresión PvE exclusiva en **Raids e Illagers** con Looting extra.

---

## Parte 1 — Reformulación del Daño Mágico en PvP

El modelo anterior aplicaba `×0.45`, un escalado por Título Nobiliario (`0.15×`–`1.00×`), un *soft knee* desde `28.0 HP` y un techo duro de `52.0 HP` brutos por casteo incluso dentro de `/duelo`. Se reemplaza por dos reglas limpias:

| Modalidad | Multiplicador PvE → PvP | *Soft Knee* / Techo duro | Factor de Título Nobiliario | Defensas que aplican |
| :--- | :--- | :--- | :--- | :--- |
| **`/duelo` y arena (`ctm_arena_pvp`)** | **`100%` (`×1.00`)** | **Eliminados** | **Eliminado** | Solo Armor Trims (res. mágica), armadura imbuida (res. elemental), Corrosión Arcana y armadura/encantamientos vanilla |
| **Mundo Libre (fuera de duelo/arena)** | **`45%` (`×0.45`) fijo** | **Eliminados** | **Eliminado** | Mismas defensas propias del jugador |

### Principio de diseño
- **Sin techos planos:** un hechizo más fuerte **siempre** hace más daño proporcionalmente que uno débil (en mundo libre escala con `dañoPvE × 0.45`, sin estancarse en `28`–`52 HP`).
- **Duelo puro:** `/duelo` y `ctm_arena_pvp` no aplican ningún modificador artificial de daño más allá del equipo y las resistencias de cada duelista.

### Archivos afectados
- `plugin-core/src/main/java/com/elfr8d/chichatuminecraft/sorcery/core/SorceryMath.java`
- `plugin-core/src/main/java/com/elfr8d/chichatuminecraft/sorcery/runtime/SpellVmExecutor.java`
- Tests unitarios JUnit 5 puros (sin `RegistryAccess`).

---

## Parte 2 — Detección Global de Abuso PvP (`Power Score`, 0–100)

La protección anti-abuso aplica a **cualquier muerte PvP** (espadas, hachas, proyectiles, armas elementales, báculos o hechizos) y también se reutiliza para calcular detección y bonos de `Choro` y `Asesino`.

### 2.1 Índice de Poder (`PvpPowerScoreMath`)
Clase pura testeable sin dependencias de Bukkit/Paper:

| Componente | Máximo | Fuente / Lógica |
| :--- | :--- | :--- |
| **Rango Nobiliario (`N0`–`N5`)** | **`30 pts`** | Progreso de cuenta en `player_profiles.rank_level` (no se puede ocultar). |
| **Oficios y Jefes** | **`20 pts`** | Progreso acumulado en BD (niveles de oficios + kills de jefes/mini-jefes). |
| **Nivel de Equipo (*Gear Score*)** | **`50 pts`** | `max(tierArmaduraEquipada, tierArmaOBaculoUsado)` para neutralizar el truco de quitarse la armadura antes de atacar. |

> *Nota:* El dinero en efectivo no se usa para calcular `Power Score` (puede guardarse en cofres o transferirse); se reserva para escalar el costo del bounty.

### 2.2 Criterios de Brecha Justa vs. Abuso
- **Pelea justa (sin penalización):**
  - `PowerScore(atacante) - PowerScore(víctima) ≤ 25`, **o**
  - La víctima ya es un jugador avanzado (`PowerScore(víctima) ≥ 60`).
- **Kill abusivo (penalización activa):**
  - **Moderado:** diferencia `Δ` de `26` a `45` puntos.
  - **Grave:** diferencia `Δ > 45` puntos.

*(Umbrales y pesos parametrizables en `config.yml`.)*

### 2.3 Excepciones Obligatorias
1. **Defensa propia (anti *karma bombing*):** si la víctima atacó primero (daño físico o hechizo ofensivo en los últimos `45–60 s`), responder y matarla **no** cuenta como abuso.
2. **Duelos y arenas:** cualquier muerte dentro de `/duelo` o en `ctm_arena_pvp` queda exenta.
3. **Caza de Requisitoriados, `/bounty` y operativos policiales:** matar a un jugador con bounty activo o defenderse de un Rondero/Policía dentro de un operativo **nunca** penaliza por abuso.
4. **Alcance de mundos y futuras zonas sin ley:** inicialmente aplica en **todos los mundos actuales**, dejando listas en `config.yml` las claves para la futura dimensión de tier alto (autorregulada por dificultad/requisitos):
   ```yaml
   pvp_abuse:
     lawless_worlds: []
     lawless_regions:
       - "ctm_arena_pvp"
   ```

---

## Parte 3 — Penalizaciones: Requisitoriado, Deuda Negativa y Bounty Permanente

### 3.1 Lápida Protegida para la Víctima (`GraveManager`)
- Si la muerte es clasificada como abuso, la lápida de la víctima queda **`100%` protegida**:
  - Solo la víctima puede abrirla y reclamarla.
  - **No** se vuelve pública al cumplirse los 15 minutos habituales.

### 3.2 Restricciones Temporales de Servicios ("Estado Requisitoriado")
| Tipo de infracción | Duración (*tiempo online*) | Servicios bloqueados |
| :--- | :--- | :--- |
| **Kill abusivo normal** | **`40 minutos`** | Mercado/subastas (`/mercado`), `/vender`, tienda del celular y teletransportes cómodos (`/home`, `/spawn`, `/tpa`, Cofre Ender remoto) |
| **Reincidencia contra el mismo jugador** | **`80 minutos` (`1h 20m`, el doble)** | Mismos bloqueos |

- Al vencer los `40 min` o `80 min` *online*, el jugador recupera el acceso a estos servicios.
- **Importante:** vencer este temporizador **NO** borra el Bounty ni la condición de objetivo cazable.

### 3.3 Bounty Permanente, Cobro Diferido y Deuda Negativa en Rojo
- **Cobro diferido:** al cometer el abuso, el monto **NO se descuenta en ese instante** de la billetera; se registra en SQLite como bounty pendiente y **recién se descuenta cuando otro jugador lo mata** en PvP.
- **Sin expiración temporal:** el estado de abusador y su bounty **no expiran nunca**; la **única forma de limpiarlos** es morir a manos de otro jugador válido.
- **Deuda negativa en rojo (`player_debt` en SQLite — Decisión cerrada):**
  - El jugador puede seguir gastando su dinero normal mientras esté vivo, pero la deuda se cobra sí o sí al morir.
  - *Ejemplo:* si tiene `6,000 S/` y un bounty de `3,000 S/`, y decide gastar los `6,000 S/` (quedando en `0 S/`), cuando alguien lo mate se le descuentan igual los `3,000 S/` y pasa a tener **`-3,000 S/` mostrados en rojo** en HUD/TAB/saldo.
  - Todo ingreso futuro (`/jobs`, `/vender`, `/mercado`, etc.) se **embarga automáticamente** para ir saldando la deuda hasta volver a `0 S/`; recién desde `0 S/` vuelve a acumular dinero positivo para comprar.
- **Crecimiento acumulado balanceado (`fijo + porcentaje del saldo`):**
  Editable en `economy.yml` / `config.yml`, con techo configurable por strike y techo total para que duela sin volverse matemáticamente impagable:

  | Reincidencia (*strike*) | Fórmula base propuesta |
  | :--- | :--- |
  | **Strike 1** | `1,000 S/ + 2%` del saldo actual |
  | **Strike 2** | `+2,000 S/ + 4%` del saldo actual |
  | **Strike 3** | `+4,000 S/ + 6%` del saldo actual |
  | **Strike 4+** | `+5,000 S/ + 8%` del saldo actual (escalado acotado) |

- **Visibilidad en TAB y `/bounty`:**
  - En `ChatAndTabManager`, todo jugador con bounty activo muestra etiqueta de **Requisitoriado + monto en `S/`** en el **TAB**.
  - Integrado automáticamente en `/bounty` sin expiración.

### 3.4 Anti-Lavado de Bounty (Decisión cerrada)
- Si el asesino y el Requisitoriado pertenecen al **mismo clan** o comparten **misma IP**, **NO** se considera kill válida para el bounty:
  - No se entrega recompensa al asesino.
  - No se descuenta el dinero/deuda al Requisitoriado.
  - No se limpia su bounty ni su penalización.
- Solo aplica si son de **clanes distintos** (o no pertenecen a ningún clan) y de **distinta IP**.

---

## Parte 4 — Rework de Oficios Clandestinos: `Choro` y `Asesino`

Tanto `Choro`, `Asesino` como `Rondero/Policía` muestran su **estado activo en TAB** (`ChatAndTabManager`).

### 4.1 `Choro` (Arma: `Ganzúa`)
1. **Robo mejorado:** incrementar tanto el **porcentaje de robo** como los **topes en Soles** escalando por nivel de Choro (parametrizado en `economy.yml`), manteniendo la penalización por víctima repetida.
2. **Pasiva PvE ("Mano Larga"):** a partir de niveles medios/altos de Choro, otorga un **bono balanceado de probabilidad de drops extra** al matar mobs y jefes (da utilidad real al oficio aunque no haya víctimas PvP conectadas).
3. **Detección escalada por `Δ PowerScore`:** la probabilidad base (`50% → 20%` según nivel) aumenta/se multiplica cuando el Choro roba a alguien de menor `Power Score`, llegando casi a `100%` en brechas muy grandes.
4. **Bounty extra subsidiado del servidor:** si el Choro roba a alguien con menor `Power Score`, el servidor agrega un extra de **`+200` a `+500 S/`** según `Δ PowerScore` sobre su bounty. *(Regla de balance: el costo total que pierde el Choro al ser capturado siempre debe superar este bono + bloqueo por misma IP/clan para impedir granjas).*
5. **Penalización al ser descubierto (`60s`):**
   - **Lentitud** (`15–20s`) + **Glowing rojo** (`60s`).
   - **Bloqueo total de escape (`60s`):** prohibido teletransportarse (`/home`, `/spawn`, `/tpa`, etc.), usar **Ender Pearls**, **volar** o usar **Elytra**; solo puede correr.
   - **Rebote suave en zonas seguras:** no puede entrar a regiones `WorldGuard PVP=DENY` mientras dure la alerta.
   - Dispara el despacho aleatorio de `1–3` Ronderos/Policías (Parte 5).
6. **Reparto de lo robado al capturar/matar al Choro descubierto (Decisión cerrada):**
   - **Solo la víctima mata al Choro:** la víctima recupera el **`100%`** de lo robado.
   - **Solo el Rondero/Policía captura/mata al Choro:** **`50%`** de lo robado vuelve a la víctima y **`50%`** va para el Rondero/Policía (aparte del bounty/bono del operativo).
   - **Asistido (víctima + Rondero/Policía hacen daño):** lo robado se **reparte proporcionalmente al porcentaje de daño** realizado por cada uno (quien hizo más daño recibe mayor porcentaje de la devolución).

### 4.2 `Asesino` (Arma: `Daga de Asesino`)
1. **Ítem exclusivo:** **`Daga de Asesino`** (equivalente a la `Ganzúa` del Choro).
2. **Modo Duelo Asesino:**
   - Al activarlo, el Asesino **brilla en rojo** (`Glowing` rojo) como señal visual clara.
   - Si conecta al menos **`1` de daño melee** con la `Daga de Asesino` (espada/puño/hacha/daga — **no magia**) en una zona no protegida, inicia un **duelo forzado** que la víctima **no puede rechazar**.
3. **Regla de `Power Score` e Inmunidad (Decisión cerrada):**
   - Solo se **bloquea** el duelo forzado si la diferencia es extrema (veterano vs. novato, ej. `Δ > 45`).
   - En diferencias medias/loables el duelo **sí se permite**, pero **cuanto mayor sea `Δ PowerScore`, mayor será la probabilidad de ser descubierto** tras matar y mayor el bono extra del servidor (`+200` a `+500 S/`).
   - **Inmunidad de `3 horas` (`180 min`)** para la víctima tras sufrir un duelo forzado (impide acoso encadenado).
   - Si la víctima **sobrevive** el temporizador del duelo (ej. `90–120s`), escapa y el Asesino falla.
4. **Domo / Barrera exclusiva de duelo:**
   - Anillo/domo visual con partículas en Paper `26.3` (sin colocar bloques reales en el mapa).
   - Solo encierra y frena a los **participantes del duelo** (bloquea salir del borde y bloquea Ender Pearl/Chorus/TP).
   - Otros jugadores pueden **entrar y salir libremente**, pero **no pueden dañar ni interferir** con los duelistas.
   - **Combat Log** (desconexión) dentro del domo = **derrota automática** y cobro inmediato.
5. **Tabloide de Objetivos + Recompensas por Tier (`Power Score`):**
   - Al activar Asesino, muestra un **tabloide** con los jugadores conectados ordenados por la recompensa estimada según su `Power Score`/equipo.
   - Aplica tanto en duelo forzado como en asesinato libre fuera de duelo.
   - **Anti-colusión para recompensas del servidor (Tabloide):** `0 S/` si hay misma IP, mismo clan o víctima repetida en `24h`, además de un **tope diario** de cacerías pagadas por el servidor. Los contratos `/bounty` financiados por jugadores o por deuda de abusivos **no tienen tope diario**.
6. **Detección al asesinar:**
   - Igual que el Choro, al concretar un asesinato tiene una probabilidad de ser descubierto (multiplicada/aumentada según `Δ PowerScore`).
   - Si es descubierto: **Glowing rojo**, **bloqueo de escape (`60s` sin TP/Pearl/vuelo/Elytra/zona segura)** y **despacho aleatorio de `1–3` Ronderos/Policías**.

---

## Parte 5 — Nuevo Oficio de Ley: `Rondero` (Andina) / `Policía` (Española)

Un solo oficio técnico cuya identidad visual, etiqueta en TAB y nombre de arma dependen de la **rama del Título Nobiliario** (`rankBranch`):
- **Rama Andina:** **`Rondero`** — arma **`San Martín`**.
- **Rama Española:** **`Policía`** — arma **`Macana de Policía`**.
- *(El arma permite alternar aspecto visual con un botón/interacción entre `San Martín` y `Macana`, compartiendo exactamente la misma mecánica).*

### 5.1 Restricciones y Estado Activo
- **Visible en TAB** al igual que `Choro` y `Asesino`.
- **Incompatibilidad de roles:** mutuamente excluyente con `Choro` y `Asesino` (no pueden estar activos simultáneamente).
- **Antecedentes limpios:** **bloqueado** entrar en servicio si el jugador tiene estado **Requisitoriado** o **deuda de bounty pendiente**.

### 5.2 Despacho Aleatorio de Refuerzos + TP Seguro (`15–20` bloques)
- Cuando un **Choro** o **Asesino** es descubierto, el servidor sortea el cupo máximo de oficiales (`1`, `2` o `3`) usando probabilidad ponderada por `Δ PowerScore` y monto del bounty:
  - Ejemplo base (ajustable en `config.yml`):
    - **Brecha leve:** `70%` → 1 oficial · `25%` → 2 · `5%` → 3.
    - **Brecha media:** `40%` → 1 oficial · `45%` → 2 · `15%` → 3.
    - **Brecha grave / bounty alto:** `15%` → 1 oficial · `45%` → 2 · `40%` → 3.
- El criminal recibe un aviso en pantalla/chat: *"🚨 Has sido detectado: hasta X rondero(s)/policía(s) pueden responder a tu posición"*.
- Pasados **`10 segundos`**, los oficiales en servicio (hasta completar el cupo sorteado) pueden aceptar un **TP opcional** hacia una posición segura a **`15–20` bloques** del criminal, acompañado de un indicador/rastreador y aviso al criminal (*"¡La ley viene en camino!"*).

### 5.3 Duelo Obligatorio de Redada (`San Martín / Macana` — Opción A cerrada)
- Válido contra **Choro descubierto, Asesino descubierto y Requisitoriados**.
- Al conectar un golpe melee con el `San Martín` o la `Macana de Policía`, inicia un **domo de redada**:
  - **Opción A (Redada):** el domo encierra al **criminal + los `1–3` oficiales asignados a esa alerta**, bloqueando la interferencia de terceros ajenos.
  - Durante el domo aplican las mismas reglas de contención: sin TP/Pearl/Chorus/Elytra; **Combat Log** = derrota automática.
- **Resultado de la redada:**
  - **Gana la Ley:** el bounty del operativo se reparte entre los oficiales participantes (si era Choro descubierto, lo robado se reparte según Parte 4.1: `100%` víctima sola / `50%-50%` policía solo / proporcional al daño si ambos participaron). Si era Requisitoriado, se cobra su bounty/deuda negativa y se limpia su estado.
  - **Gana el criminal (o sobrevive el tiempo):** no cuenta como abuso (defensa propia), se limpia su alerta temporal y escapa. Si era Requisitoriado, su bounty permanente simplemente sigue vigente para otro intento.

### 5.4 Progresión PvE Exclusiva: Raids e Illagers (Decisión cerrada)
Para que el oficio sea rentable y activo incluso sin criminales online:
- **Soles (`S/`) y XP de oficio** al defender **Raids** y eliminar **Illagers** (*Pillagers, Vindicators, Evokers, Ravagers, Witches* de raid).
- **Estadística de Looting extra exclusiva:** bono adicional de drops (tipo *Looting* extra) que **solo aplica contra mobs de Raid / Illagers** y **escala con el nivel de `Rondero / Policía`**.
- **Anti-Raid Farm:** respeta el **tope diario del oficio** en `JobManager` y exige **daño directo del jugador** (sin pagos por muerte AFK de caída/lava).

---

## Parte 6 — Hoja de Ruta de Implementación Técnica (Fases A–E)

### Fase A — Daño Mágico PvP sin Caps Artificiales
- Actualizar `SorceryMath.java` y `SpellVmExecutor.java`:
  - `/duelo` y `ctm_arena_pvp`: `100%` del daño mágico (sin `×0.45`, *soft knee*, techo `52 HP` ni factor de rango).
  - Mundo libre: `45%` fijo (`×0.45`) sin *soft knee* ni techo plano.
- Actualizar y ejecutar tests unitarios JUnit 5 puros.

### Fase B — `Power Score`, Requisitoriado, Deuda Negativa y Anti-Lavado
- Crear `PvpPowerScoreMath.java` (clase pura sin imports de Bukkit/Paper): fórmula `0–100`, umbrales de brecha, cálculo acumulado de bounty (`fijo + %` con techos) y detección/bono escalado por `Δ PowerScore`.
- Añadir configuración en `config.yml` (`pvp_abuse.*`, `lawless_worlds`, `lawless_regions`, probabilidades `1–3` oficiales) y en `economy.yml` (montos/porcentajes/techos de bounty, pagos de Choro/Asesino/Rondero).
- Ampliar `DatabaseManager.java` (SQLite):
  - Estado Requisitoriado (`online_lock_sec`, `strikes`, historial reciente de víctimas).
  - Bounty automático acumulado (sin expiración, cobro diferido).
  - **Deuda negativa (`player_debt`)** + integración con `EconomyBridge` para embargo automático de ingresos futuros hasta llegar a `0 S/`.
  - Bandera de protección permanente en tabla `graves` para lápidas por abuso.
- Implementar `PvpAbuseManager.java` (defensa propia `45–60s`, filtro anti-lavado mismo clan/IP, ticker *online* `40m/80m`, liquidación al morir).
- Integrar en `GraveManager.java`, `ChatAndTabManager.java` (etiqueta TAB + deuda roja + bounty) y bloqueos temporales de `/mercado`, `/vender`, tienda celular y TPs/Ender Chest remoto.

### Fase C — Motor de Domo de Duelo / Redada
- Extender `PvpDuelManager.java` (o crear `DuelDomeService.java`) para soportar:
  - Contención selectiva por lista de participantes (`1v1` o `1vN` para redada de `1–3` oficiales).
  - Anillo/domo visual con partículas en Paper `26.3` sin modificar bloques del mundo.
  - Bloqueo de daño/hechizos hacia/desde terceros, bloqueo de TP/Ender Pearl/Chorus/Elytra/vuelo y rebote suave en `PVP=DENY` para criminales en alerta.
  - Manejo de *Combat Log* (derrota automática).

### Fase D — Rework de `Choro` y `Asesino`
- **`Choro`:** nuevos escalados de robo en `economy.yml`, pasiva PvE "Mano Larga", detección escalada por `Δ PowerScore`, bono extra servidor (`+200` a `+500 S/`), bloqueo de escape `60s` y reparto de lo robado (`100%` / `50%-50%` / proporcional al daño).
- **`Asesino`:** ítem CraftEngine `ctm:assassin_dagger` (`Daga de Asesino`), modo duelo con Glowing rojo y golpe melee obligatorio, bloqueo solo en brecha extrema, inmunidad de `3h` por víctima, tabloide por `Power Score` (con anti-colusión + tope diario del servidor) y detección escalada tras kill.

### Fase E — Nuevo Oficio `Rondero / Policía` y QA
- Registrar oficio en `JobManager.java` con presentación dinámica por `rankBranch` (`Rondero` / `Policía`), exclusión mutua con `Choro`/`Asesino` y bloqueo si es Requisitoriado o con deuda.
- Registrar ítems CraftEngine `San Martín` / `Macana de Policía` con toggle estético por botón.
- Implementar despacho aleatorio `1–3` oficiales con aviso al criminal y TP seguro `15–20` bloques tras `10s` + redada en domo (Opción A).
- Implementar pagos, XP y **Looting extra exclusivo contra Raids / Illagers** con tope diario y requisito de daño directo.
- Ejecutar verificación quieta:
  - `(cd custom-frames && ./gradlew test --no-daemon --console=plain -q) && (cd plugin-core && ./gradlew test --no-daemon --console=plain -q)`
- QA integral en `server-local` (duelo puro `100%`, libre `45%`, kill abusivo + deuda negativa en rojo, anti-lavado IP/clan, robo de Choro con reparto `100%/50-50/daño`, duelo forzado de Asesino + inmunidad `3h`, redada de `1–3` Ronderos/Policías con TP `15–20m`, y Raid PvE con Looting extra).
