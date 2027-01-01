# Especificación 03 — Jefes Mayores (Spawn Natural Raro), Mini-Jefes Aleatorios y Enemigos

> **Versión:** v2.1 (Auditada)  
> **Motor técnico:** **BetterModel 3.8.0** (modelos `.bbmodel` v5.0 con huesos articulados, animaciones y brillo cromático) + **`ChichaTuMinecraftCore`** (Java 25: spawn natural raro con cooldown de 3h en SQLite, `Glowing` a través de paredes, broadcast global de coordenadas, IA por fases, ataques telegrafiados, escalado de vida por jugadores, `BossBar` y **loot instanciado**).  
> **Principio de diseño:** Ningún jefe vive encerrado en una arena artificial ni es una "esponja de daño". Los 3 Jefes Mayores aparecen de forma orgánica al explorar el mundo con probabilidad baja, brillan a través de las paredes y anuncian sus coordenadas exactas para que los amigos organicen una cacería real en equipo.

---

## 1. Reglas Globales de Jefes Mayores (Sin Arenas Fijas — Spawn Natural Raro)

- **Mecánica de aparición natural:** Los 3 Jefes Mayores (`El Muki`, `El Tunche`, `Amaru`) **NO usan arenas fijas ni teletransporte**. Al generarse mobs hostiles naturales (`SpawnReason.NATURAL`) en su dimensión y hábitat correspondiente, `ChichaTuMinecraftCore` evalúa una **probabilidad baja** (`0.25% – 0.4%`) para transformar ese spawn en el Jefe Mayor.
  - Nunca se activa por spawners artificiales ni dentro de regiones protegidas de WorldGuard (Spawn, Campamento Base de La Rinconada, Las Cucardas o parcelas de jugadores).
- **Cooldown individual de 3 horas (`10,800,000 ms`):**
  - En cuanto un Jefe Mayor spawnea, se guarda su timestamp `last_spawn_ms` en SQLite (`boss_cooldowns`).
  - **Ese jefe NO podrá volver a spawnear hasta pasadas 3 horas completas** (aunque muera rápido o despawnee por inactividad). Los otros 2 Jefes Mayores llevan su propio reloj independiente de 3 horas.
- **Visibilidad Total al Spawnear (`Glowing` + Coordenadas Globales):**
  1. **Brillo a través de las paredes (`Glowing`):** El jefe nace con `entity.setGlowing(true)` y tintado RGB temático sobre el rig de BetterModel (**Cian** para El Muki, **Turquesa** para El Tunche, **Dorado** para Amaru), visible detrás de muros, rocas y árboles para ubicarlo en plena exploración.
  2. **Anuncio Global con Ubicación Exacta:** Broadcast inmediato en chat + sonido custom **`ctm:event.boss_warning`** (`boss_warning.ogg`) + notificación breve en BetterHud indicando el jefe, su dimensión y sus **coordenadas exactas `[X, Y, Z]`** (ej. *"⚡ ¡El Muki ha despertado en La Rinconada en `[X: -142, Y: -18, Z: 215]`! (Visible a través de las paredes)"*). Mientras esté vivo, `/boss` muestra su ubicación en tiempo real.
- **Escalado dinámico para 5–10 amigos:**
  - `HP_Final = HP_Base × (1 + 0.25 × max(0, Jugadores_Cercanos - 2))` (si pelean 1–2 jugadores = `100%` HP; si pelean 6 jugadores = `200%` HP).
- **Loot Instanciado (Cero robos entre amigos):**
  - El plugin registra el daño total infligido por cada jugador. Al morir el jefe, todo jugador que haya infligido **≥ 5% del daño total** recibe su **Botín personal** directamente en su inventario (o en el cofre virtual `/recompensas` si tiene el inventario lleno) + Soles (`S/`) vía **VaultUnlocked**.
- **Despawn por inactividad:** Si nadie lo golpea durante **20 minutos**, se retira limpiamente para no dejar entidades cargadas (manteniendo igualmente su cooldown de 3 horas ya consumido).

---

## 2. Los 3 Jefes Mayores (Mitología Andina)

### 2.1 Jefe Mayor 1 — **El Muki, Señor de las Vetas** (Dificultad: Media-Alta)
- **Hábitat y Spawn Natural:** Dimensión **`ctm:la_rinconada`**, cuevas profundas (`Y < 30`) fuera del Campamento Base · Probabilidad: **`0.3%`** por spawn hostil natural · **Cooldown: `3 horas`** · **Glow:** **Cian eléctrico**.
- **Modelo 3D (`el_muki.bbmodel`):** Duende minero andino acorazado (~2.1 bloques de altura), casco minero de bronce con linterna de Osmio brillante en la frente, barba metálica, mochila repleta de cristales y gran pico-martillo rúnico en mano derecha.
- **Animaciones BetterModel:** `idle`, `walk`, `slam`, `lantern_flash`, `summon`, `death`.
- **Atributos base:** `HP Base: 450` · `Vel.: 0.28` · `Daño melee: 9 HP` · `KB Res: 0.8` · Inmune a caída, asfixia, bloques de nieve polvo y barcos/vagonetas.

| Fase | Habilidad | Telegrafía (aviso) | Efecto y Daño | Cooldown |
| :---: | :--- | :--- | :--- | :---: |
| `100%–50%` | **Golpe de Socavón** | Animación `slam` (`0.8s`) + anillo naranja-azul en el suelo + sonido `ctm:boss.muki.slam` | Onda expansiva (`6.5m`), `9 HP` + empuje (sin destruir bloques) | `7s` |
| `100%–0%` | **Destello de Linterna** | Animación `lantern_flash` (`0.7s`) + haz amarillo hacia jugadores mirando al jefe | Aplica `Blindness` (`2.5s`) + `Slowness I` (`3s`) a quienes estén frente a él (`8m`) | `14s` |
| `<50%` | **Derrumbe de Estalactitas** | 5 círculos rojos en el suelo bajo los jugadores (`1.1s` de aviso) + sonido de roca crujiendo | Caen bloque-display/partículas causando `10 HP` en cada círculo (`2.2m` radio) | `12s` |
| `50% (1 vez)` | **Llamado de la Mina** | Animación `summon` + rugido `ctm:boss.muki.summon` | Invoca 3 *Mineros Corruptos* (mobs rápidos con poca vida que distraen) | `Única` |

- **Tabla de Loot Instanciado (por participante con ≥5% daño):**
  - `2,000 – 3,000 S/` (`100%`) vía `VaultUnlocked`
  - `ctm:osmium_ingot` × `1–3` (`100%`)
  - `ctm:muki_osmium_heart` (**Corazón de Osmio** — crafteo Pechera Pesada T2 / Pico del Muki) × `1` (`100%`)
  - `ctm:iridium_ingot` × `1` (`35%`)
  - `ctm:smithing_template_andino` (Plantilla de Herrería T3) × `1` (`15%`)

---

### 2.2 Jefe Mayor 2 — **El Tunche, Espectro del Silbido** (Dificultad: Alta)
- **Hábitat y Spawn Natural:** **Overworld de noche**, biomas de Bosque Oscuro, Selva, Pantano o Taiga Antigua (lejos de parcelas protegidas y Spawn) · Probabilidad: **`0.25%`** por spawn hostil natural · **Cooldown: `3 horas`** · **Glow:** **Turquesa fantasmal**.
- **Modelo 3D (`el_tunche.bbmodel`):** Figura espectral alta y delgada (~2.9 bloques), túnica raída flotante oscura-turquesa, cráneo velado con ojos cian fantasmal y garras largas de escarcha.
- **Audio `.ogg` exclusivo:** `ctm:boss.tunche.whistle` — un **silbido espectral largo e inquietante** que se escucha en amplio radio 1 segundo antes de cada ataque letal.
- **Animaciones BetterModel:** `idle`, `walk` (flote siniestro), `whistle`, `dash`, `scythe_arc`, `death`.
- **Atributos base:** `HP Base: 550` · `Vel.: 0.34` (rápido) · `Daño melee: 10 HP` · `KB Res: 0.65`.

| Fase | Habilidad | Telegrafía (aviso) | Efecto y Daño | Cooldown |
| :---: | :--- | :--- | :--- | :---: |
| `100%–0%` | **Embestida del Silbido** | Sonido `ctm:boss.tunche.whistle` + animación `whistle` (`0.9s`) + línea de partículas cian hacia el objetivo | Se embiste (`10m`) en línea recta causando `11 HP` + `Slowness II` (`3s`) | `9s` |
| `100%–0%` | **Niebla Gélida** | Animación `scythe_arc` (`0.7s`) + nube gris-azul expandiéndose | Crea zona de escarcha (`5m`, dura `5s`) que hace `2 HP/s` + frío visual dentro | `13s` |
| `<50%` | **Espejismo de la Selva** | Desaparece `0.5s` en humo negro + silbido doble | Genera 2 clones ilusorios (`1 HP` cada uno) mientras el real flanquea; al golpear un clon explota en nieve (`4 HP`) | `20s` |

- **Tabla de Loot Instanciado:**
  - `2,800 – 4,000 S/` (`100%`) vía `VaultUnlocked`
  - `ctm:tunche_whistling_soul` (**Alma Silbante** — crafteo Pechera Ligera T2 / Espada Escarcha / Guadaña del Tunche) × `1` (`100%`)
  - `ctm:titanium_ingot` × `2–4` (`80%`)
  - `ctm:iridium_ingot` × `1` (`45%`)
  - `ctm:smithing_template_andino` × `1` (`20%`)

---

### 2.3 Jefe Mayor 3 — **Amaru, Serpiente de los Dos Mundos** (Dificultad: Máxima / Endgame)
- **Hábitat y Spawn Natural:** **El End (islas exteriores)** sobre superficie sólida abierta (el spawner verifica al menos un área sólida segura de `12×12` bloques alrededor del punto de aparición para no spawnear sobre el vacío) · Probabilidad: **`0.4%`** por spawn natural · **Cooldown: `3 horas`** · **Glow:** **Dorado solar**.
- **Modelo 3D (`amaru_boss.bbmodel`):** Gran serpiente alada andina (~4.5 bloques de envergadura), escamas doradas y amatista, cabeza con cresta solar, cola serpentina articulada y alas etéreas.
- **Animaciones BetterModel:** `idle`, `walk` (vuelo rasante), `solar_roar`, `storm_call`, `tail_sweep`, `death`.
- **Atributos base:** `HP Base: 750` · `Vel.: 0.30` · `Daño melee: 12 HP` · `KB Res: 0.9` · Inmune a fuego, rayos y caída.

| Fase | Habilidad | Telegrafía (aviso) | Efecto y Daño | Cooldown |
| :---: | :--- | :--- | :--- | :---: |
| **Fase Solar (`100%–60%`)** | **Llamarada del Inti** | Animación `solar_roar` (`1.0s`) + cono dorado brillante en el suelo | Cono de fuego (`10m`), `11 HP` + quemadura `4s` | `8s` |
| **Fase Solar** | **Barrido de Cola** | Animación `tail_sweep` (`0.65s`) + anillo amarillo (`5m`) | `10 HP` + empuje corto controlado (limitado para evitar arrojar injustamente al vacío en terreno abierto del End) | `10s` |
| **Fase Tormenta (`60%–25%`)** | **Juicio de la Cordillera** | Animación `storm_call` (`1.2s`) + 6 zonas marcadas con partículas azules/blancas | Caen rayos mágicos en cada zona (`12 HP`, radio `2.5m`, sin destruir terreno) | `11s` |
| **Fase Dual (`<25%`)** | **Pulso de los Dos Mundos** | BossBar cambia a rojo-dorado + sonido `ctm:boss.amaru.storm_call` (`1.3s`) | Onda concéntrica doble (anillo interior de fuego + anillo exterior de hielo) — obliga a saltar/posicionarse bien (`13 HP`) | `14s` |

- **Tabla de Loot Instanciado:**
  - `4,000 – 5,500 S/` (`100%`) vía `VaultUnlocked`
  - `ctm:amaru_scale` (**Escama de Amaru** — crafteo de todo el Tier 3 Reliquia) × `1–2` (`100%`)
  - `ctm:iridium_ingot` × `1–2` (`65%`)
  - `ctm:smithing_template_andino` × `1` (`35%`)
  - `ctm:inca_kola` × `2` (`50%` — guiño festivo de victoria)

---

## 3. Mini-Jefes Aleatorios de Dimensión (Spawn Natural por Probabilidad)

Spawnean de forma rara al explorar o combatir de noche/cuevas en su dimensión correspondiente (con cooldown individual de **`1 hora`** en SQLite, `Glowing` tenue visible a través de paredes, aviso con coordenadas a jugadores en `120 bloques` y no activables desde spawners artificiales):

| Mini-Jefe | Dimensión | Condición y Probabilidad de Spawn | HP / Dificultad | Mecánica Firma | Loot (% Dropeo) |
| :--- | :---: | :--- | :---: | :--- | :--- |
| **Chullachaqui** (`chullachaqui.bbmodel`) | **Overworld** (Bosques/Cuevas de noche) | `1.5%` al generarse un mob hostil natural lejos de parcelas protegidas | `160 HP` (Media) | Cambia de posición dejando un rastro de hojas y aplica `Confusion` breve (`3s`) | `400–700 S/` (`100%`) · `2–4 ctm:cobalt_ingot` (`85%`) · `1 ctm:mate_de_coca` (`40%`) |
| **Supay de Azufre** (`supay_nether.bbmodel`) | **Nether** (Basalt Deltas / Nether Wastes) | `2.0%` al generarse un mob hostil natural | `240 HP` (Alta) | Lanza 3 bolas de ceniza explosiva (sin romper bloques) y aura ígnea | `700–1,100 S/` (`100%`) · `1 ctm:sulfur_catalyst` (**Catalizador de Azufre** para Espada de Fuego, `70%`) · `1–2 ctm:tungsten_ingot` (`50%`) |
| **Centinela del Vacío** (`void_sentinel.bbmodel`) | **End** (Islas exteriores) | `2.5%` al generarse un Enderman natural | `320 HP` (Muy Alta) | Dispara rayo violeta telegrafiado (`1.0s`) + teletransporte corto | `1,000–1,500 S/` (`100%`) · `1–2 ctm:osmium_ingot` (`75%`) · `1 ctm:iridium_ingot` (`20%`) |

---

## 4. Mobs Hostiles Exclusivos de "La Rinconada"

Para que minar en La Rinconada tenga tensión real (y no sea solo picar en silencio), únicamente spawnean estos mobs hostiles en la dimensión:

1. **Minero Congelado (`Stray` / `Husk` potenciado):** `32 HP`, lleva casco de minero, sus golpes aplican `3s` de frío/escarcha. Dropea `15–30 S/`, carbón y `10%` `ctm:raw_titanium`.
2. **Golem de Escarcha (`IronGolem` hostil o modelo custom pequeño):** `70 HP`, lento pero pega fuerte (`8 HP` + empuje) cerca de vetas profundas (`Y < 10`). Dropea `60–100 S/` y `25%` `ctm:raw_tungsten` / `8%` `ctm:raw_osmium`.
3. **Espectro de Altura (`Phantom` / `Vex` nevado en superficie):** `24 HP`, acosa a jugadores en la superficie helada si no llevan Mate de Coca activo. Dropea `25–45 S/` y `15%` polvo luminoso/amatista.

---

## 5. Integración con Rangos y Economía

- Derrotar jefes actualiza automáticamente los contadores en SQLite (`bosses_killed`: `el_muki`, `el_tunche`, `amaru`, `random_bosses`), lo cual:
  1. Desbloquea los requisitos de **Rangos Nobiliarios N3 → N5** (`Curaca/Conquistador`, `Apu/Duque`, `Inca/Virrey`).
  2. Alimenta las estadísticas del perfil en `/menu` y el contexto de diálogos de **Pedro Castillo** y **La Paisana Jacinta** (ej. La Paisana Jacinta te bromea si El Muki te mandó de vuelta al Spawn).
  3. Inyecta materiales exclusivos al mercado de jugadores (`/mercado` con impuesto `8%/12%`) para que los jugadores mineros y los jugadores combatientes comercien entre sí.

---

## 6. Mobs Gran Recompensa y Protección Anti-Boss (Fase 6)

- **Mobs Gran Recompensa:** Variantes élite (`3%` de spawn natural) con **brillo dorado**, doble vida, mayor velocidad, mecánica de evasión, llamada de refuerzos y **pago directo de `150–900 S/`** al derrotarlos.
- **Protección Inicial (4h) y Amuleto Anti-Boss:** Los jugadores nuevos con `< 4h` jugadas tienen protección automática frente a spawns de World Bosses; tras superar las `4h`, pueden activar el **Amuleto Anti-Boss** (visible en la cabecera del Celular).
