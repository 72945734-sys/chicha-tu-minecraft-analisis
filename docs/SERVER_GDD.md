# Documento Maestro de Diseño y Arquitectura (GDD)
## **Chicha tu Minecraft** — Servidor Minecraft Semi-Vanilla RPG + Economía (Clientes 100% Vanilla)

> **Versión:** 3.0 (Fases 1–7 Completadas — 100% Sincronizado)  
> **Nombre oficial del servidor:** **Chicha tu Minecraft**  
> **Namespace técnico unificado:** `ctm:` · **Plugin propio:** `ChichaTuMinecraftCore` (Java 25 + Paper API 26.3 + Gradle 9.1.0)  
> **Público objetivo:** 5 a 10 amigos en Minecraft Java Edition **26.3** (cliente 100% Vanilla + Resource Pack automático).  
> **Tono:** Híbrido — épico/histórico en jefes, progresión y rangos nobiliarios + humor peruano y chistes internos en consumibles, NPCs, aldea especial y eventos.

---

## 1. Pilares de Diseño y Reglas de Oro

1. **Clientes 100% Vanilla:** Ningún jugador instala mods; todo lo visual (modelos 3D, armaduras, bloques, muebles, HUDs, GUIs y sonidos `.ogg`) viaja por el Resource Pack unificado de **CraftEngine**.
2. **Progresión sin romper el Survival ("No OP"):** Las armas y sets custom son **sidegrades especializados por clase** alrededor de Netherita (`Ligera`, `Pesada`, `Mágica`) + 1 tier **Reliquia** moderado (+10%–12%), con cooldowns en efectos elementales, escalado del 65% en PvP y `AttributeModifier` independientes para vida máxima (techo máximo combinado `30 HP`).
3. **Economía sana en Soles (`S/`) para 5–10 amigos:** Jobs con desbloqueo y subida pagada (`400 × nivel S/`) que aumenta el tope diario personal (`6,000 → 12,000 S/`), `/vender` con tope diario + precios dinámicos suaves, **impuesto `8%/12%` en `/mercado`**, Tienda Oficial estrictamente en **2 ramas estéticas**, bloques de protección nativos, rangos, Pase Minero y **Las Cucardas**.
4. **Cacería Orgánica de Jefes (Sin Arenas Fijas):** Los 3 Jefes Mayores (`El Muki`, `El Tunche`, `Amaru`) y los 3 Mini-Jefes spawnean naturalmente en el mundo con probabilidades bajas; los Jefes Mayores tienen **cooldown global de 3 horas**, **brillo (`Glowing`) visible a través de paredes**, **anuncio global con sonido `ctm:event.boss_warning` y coordenadas `[X, Y, Z]`** y **loot instanciado (`≥5%` daño)**.
5. **Estándar estricto de UI/UX:** Todas las interfaces custom (CraftEngine GUI + BetterHud) cumplen [UI_UX_RULES.md](UI_UX_RULES.md). El Menú Central (`/menu`) es accesible siempre por comando y mediante el **Libro Guía (`ctm:guia_del_servidor`)**; **Pedro Castillo** y **La Paisana Jacinta** cumplen roles enfocados de guía/información.
6. **Estructuras clave vía `.schem` (WorldEdit 7.4.6+):** Únicamente **2 schematics manuales** (`spawn_overworld.schem` y `campamento_rinconada.schem`). La aldea especial **Las Cucardas** ya no requiere `.schem`: se genera como **1 sola Mega-Aldea** al tamaño máximo de Minecraft 26.3 y se transforma automáticamente con bloques `ctm:`, muebles 3D, `FancyNpcs` y `WorldGuard`.

---

## 2. Ciclo de Juego Global (Core Gameplay Loop)

```
┌──────────────────────────────────────────────────────────────────────────┐
│ ETAPA 1 — OVERWORLD VANILLA+ (Spawn "Pedro Castillo", Libro Guía, Jobs)  │
│ • Estructuras Vanilla+, Cobalto profundo, Jobs con tope escalable        │
│ • Soles (S/) → Hito 10×10 + Clan (BetterTeams) + Rango N1 + Las Cucardas │
└─────────────────────────────────┬────────────────────────────────────────┘
                                  │ Pase Minero (S/) + Mate de Coca
                                  ▼
┌──────────────────────────────────────────────────────────────────────────┐
│ ETAPA 2 — LA RINCONADA (Dimensión Nevada · Reinicio 6:00 AM · Jacinta)   │
│ • Riesgo: Soroche/Frío + Mobs + PvP + pérdida real de lápida a las 6 AM  │
│ • Botín: Titanio, Tungsteno, Osmio, Iridio y cacería natural de El Muki  │
└─────────────────────────────────┬────────────────────────────────────────┘
                                  │ Forja de Sets T2 + Consumibles Peruanos
                                  ▼
┌──────────────────────────────────────────────────────────────────────────┐
│ ETAPA 3 — CACERÍA NATURAL DE JEFES (Brillo Glowing + Anuncio Coords)     │
│ • Spawn raro natural + Cooldown 3h: El Muki, El Tunche, Amaru            │
│ • Mini-jefes (Chullachaqui, Supay, Centinela) + Loot Instanciado (≥5%)   │
└─────────────────────────────────┬────────────────────────────────────────┘
                                  │ Aleación Reliquia T3 + Mercado
                                  ▼
┌──────────────────────────────────────────────────────────────────────────┐
│ ETAPA 4 — ENDGAME, COMERCIO Y DOMINIO                                    │
│ • Sets/Armas Reliquia T3 · Decoración Peruana · Mercado P2P (8%/12% tax) │
│ • Monolito 50×50 · Rango Máximo Inca / Virrey · Subastas Oficiales Sáb.  │
└──────────────────────────────────────────────────────────────────────────┘
```

---

## 3. Reglas de PvP, Lápidas, NPCs y Humor Interno

- **PvP:** Libre fuera de zonas protegidas (`WorldGuard` + bloques `ctm:claim_*`) y fuera del Spawn/Campamento Base/Las Cucardas. **Fuego amigo desactivado** en `BetterTeams`.
- **Mensaje de muerte en PvP:** `"<jugador_x> fue detonado por <jugador_y>"` (usa sonido Vanilla, sin audio custom de muerte PvP).
- **Lápida Temporal (`GraveManager` en `ChichaTuMinecraftCore`):**
  1. `00:00 → 15:00` (**Gracia privada**): Solo el propietario puede abrirla.
  2. `15:00 → 20:00` (**Ventana pública**): Cualquier jugador puede abrirla y lootearla.
  3. `20:00`: La lápida desaparece definitivamente.
  4. **Regla de tensión en La Rinconada (6:00 AM):** Se avisa **30 minutos antes (`05:30 AM PET`)** que la dimensión se reinicia a las 6:00 AM y que cualquier lápida o ítem dejado dentro se perderá permanentemente al regenerar la dimensión.
- **Creeper Eléctrico (`Charged Creeper`):** Reproduce el sonido custom `ctm:entity.charged_creeper.explode` (`charged_creeper_explode.ogg`) al detonar.
- **Sonidos Globales Custom (`11_SONIDOS_GLOBALES/` — Completado, 3 audios `.ogg` MONO):** `ctm:entity.charged_creeper.explode` (Creeper eléctrico), `ctm:event.boss_warning` (spawn de Jefe Mayor) y `ctm:event.rank_up` (ascenso de rango). El resto de eventos globales/UI (PvP detonado, aviso 6:00 AM y clics de menú) usan sonidos Vanilla de Minecraft.
- **Libro Guía (`ctm:guia_del_servidor`):** Entregado al entrar (recuperable con `/guia` o Pedro Castillo); al hacer clic derecho abre la guía/glosario completo del servidor igual que Pedro Castillo.
- **NPCs Principales (`FancyNpcs` + skins `64×64`):**
  - **Overworld Spawn — Pedro Castillo:** Guía rápida e informativa de todas las mecánicas custom del servidor (sin monopolizar `/menu`, que siempre es accesible por comando).
  - **La Rinconada — La Paisana Jacinta:** Exclusivamente información y suministros de **La Rinconada** (alturas de minerales, Soroche, Mate de Coca, aviso del reset 6:00 AM y regreso al Spawn).
  - **Mega-Aldea Especial "Las Cucardas" (Única · Autogenerada y Transformada):** 1 sola mega-aldea en el Overworld (generada al tamaño máximo de Minecraft 26.3 y re-texturizada automáticamente con bloques `ctm:` y muebles 3D, ubicación elegida al configurar el mundo y visible en `/menu` y `/glosario`), poblada con **12 a 18 `FancyNpcs`** reutilizando los **6 diseños femeninos `64×64` (máx. 3 copias por skin)** con interacción **"Servicio"** (`S/` → partículas de corazones + `1/10` prob. de `+0.5 ♥` hasta `+3 ♥` máx. vía `AttributeModifier` `ctm:cucardas_extra_hp` + estado cosmético `"Deslechado"`, reiniciable al morir).

---

## 4. Jerarquía de Rangos Nobiliarios (Doble Rama Cultural)

Elección estética libre entre **Rama Andina** y **Rama Virreinal** desde `/rangos` (beneficios mecánicos idénticos):

| Nivel | Rama Andina | Rama Virreinal | Costo (`S/`) | Requisito adicional | Beneficios desbloqueados |
| :---: | :--- | :--- | :---: | :--- | :--- |
| **N1** | `Chasqui` | `Hidalgo` | `5,000 S/` | Ninguno | `2` homes · `3` órdenes `/mercado` · Máx. `2` protecciones · `/hat` |
| **N2** | `Sinchi` | `Conde` | `15,000 S/` | Minar 16 de Cobalto o Titanio | `3` homes · `4` órdenes `/mercado` · Máx. `3` protecciones · -10% Pase Minero |
| **N3** | `Curaca` | `Conquistador` | `40,000 S/` | Derrotar 1 Jefe (Mayor o Mini-Jefe) | `5` homes · `5` órdenes `/mercado` · Máx. `4` protecciones · `/workbench` |
| **N4** | `Apu` | `Duque` | `100,000 S/` | Derrotar a El Muki y El Tunche | `7` homes · `6` órdenes `/mercado` · Máx. `5` protecciones · `/enderchest` · +10 Maná máx. |
| **N5** | `Inca` | `Virrey` | `250,000 S/` | Derrotar a los 3 Jefes Mayores (incl. Amaru) | `10` homes · `7` órdenes `/mercado` · Máx. `6` protecciones · Aura cosmética · Pase Minero gratis |

---

## 5. Estrategia de Hosting y Migración (Local → Producción)

| Aspecto | Desarrollo Local (`server-local/`) | VPS Linux (ej. Hetzner/OVH/Oracle) | Hosting MC (Pterodactyl) |
| :--- | :--- | :--- | :--- |
| **Resource Pack (CraftEngine)** | `self-host` en `127.0.0.1:8163` | `self-host` en `<IP_VPS>:8163` (TCP 8163) o Nginx HTTPS | Puerto extra del panel o upload automático (`lobfile` / Cloudflare R2) |
| **Reset La Rinconada (6:00 AM PET)** | Script local `start.sh` | `systemd` timer a las 06:00 PET + purga `region/` y `entities/` | Schedule Pterodactyl 06:00 PET + purga antes del arranque |
| **Base de Datos** | SQLite (`plugins/ChichaTuMinecraftCore/ctm.db`) | SQLite (ideal para 5–10 jugadores, 0 RAM extra) + backup diario | SQLite en disco local + backups del panel |
| **RAM recomendada** | 4 GB (`-Xms2G -Xmx4G`) | **6–8 GB RAM** + CPU moderno (Ryzen/EPYC) | Plan **6–8 GB RAM** |

---

## 6. Índice Completo de Especificaciones (`docs/specs/`)

1. [01_MINERALES_Y_CONSUMIBLES.md](specs/01_MINERALES_Y_CONSUMIBLES.md) — 5 metales, ítems especiales (`ctm:smithing_template_andino`, `ctm:pase_minero`, `ctm:guia_del_servidor`), bloques de protección nativos, 8 bloques de construcción, 8 muebles 3D y 4 consumibles.
2. [02_ARMAS_Y_ARMADURAS.md](specs/02_ARMAS_Y_ARMADURAS.md) — Los 16 IDs de armaduras, recetas exactas T2/T3, regla de `AttributeModifier` (`30 HP` máx.) y 8 armas/herramientas elementales.
3. [03_JEFES_Y_ENEMIGOS.md](specs/03_JEFES_Y_ENEMIGOS.md) — Spawn natural raro + cooldown 3h + `Glowing` + anuncio con coordenadas para `El Muki`, `El Tunche` y `Amaru`, 3 Mini-Jefes y mobs de La Rinconada.
4. [04_ECONOMIA_TIENDAS_Y_NPCS.md](specs/04_ECONOMIA_TIENDAS_Y_NPCS.md) — Jobs escalables (`400 × nivel`, tope `6,000 → 12,000 S/`), Tienda Oficial estricta de 2 ramas + `/vender`, Lápidas (`15m + 5m` + riesgo 6 AM), Pedro Castillo, La Paisana Jacinta, Libro Guía y Las Cucardas.
5. [05_COMPATIBILIDAD_26_3_Y_RINCONADA.md](specs/05_COMPATIBILIDAD_26_3_Y_RINCONADA.md) — Matriz Paper 26.3 (`WorldEdit 7.4.6+`, `VaultUnlocked`, `FancyNpcs`, parcelas nativas sobre `WorldGuard API`), La Rinconada (aviso -30m, reset 6 AM), los **2 `.schem`** manuales y el setup automatizado de la Mega-Aldea **Las Cucardas**.
6. [06_HUD_Y_MENUS.md](specs/06_HUD_Y_MENUS.md) — BetterHud y suite completa de GUIs custom (`/menu`, `/tienda` 2 ramas, `/parcelas`, `/glosario` + Libro Guía, **Celular Modular 5 cols + Wiki Interactiva 8 capítulos**) bajo [UI_UX_RULES.md](UI_UX_RULES.md).

---

## 7. Sistemas de Fases 5–7 (Forja RPG, Ruleta, Celular Modular y Protección)

- **Forja RPG (`/forja`, `/recetas` y `Shift + Clic Der.` en Yunque):** Desbloqueable con **Herrero** (`2` Jobs base en Nv. 3). Escalera de materiales **Early** (Hierro → Titanio), **Mid** (Diamante → Cobalto/Tungsteno) y **Late** (Netherite → Osmio/Iridio). **Reforja al 40% del coste** preservando encantamientos (incluyendo **`+1`**), 4 rarezas (`Común`, `Raro`, `Épico`, `Único`) y **14 efectos especiales** (6 armas, 5 armaduras, 3 herramientas).
- **Ruleta / Pozo Acumulado (`/ruleta`):** Horario `America/Lima` (`12:00–21:30` apuestas, `22:00` sorteo diario), mínimo `2` participantes y `S/ 500` (incluye premio base diario), probabilidad proporcional, comisión `5%` y **Libros de Encantamiento Sobrecargados (`+1`)** aplicables en yunque.
- **Mobs Gran Recompensa y Protección:** Mobs élite con brillo dorado, evasión táctica, refuerzos y pago directo en `S/`. Los jugadores nuevos tienen **protección inicial de 4h** contra World Bosses y robos; tras las 4h pueden activar el **Amuleto Anti-Boss**.
- **Celular Modular (Bloques 7A–7B):** Vista angosta (`5` cols `2..6` + Dock `47/49/51`), **Wiki Interactiva completa de 8 capítulos** dentro del celular, *Crepy Bank* (Yapeo `S/`), *Whasacraft* (`/whasachat` / `salir`), *Ubícate P* (iconos por checkpoint), *Ender Drive* (TP y TP inverso), *Mesa de Crafteo* portátil (Rango N2+), y **Cosméticos de Partículas** híbridos (`S/` + Rango N1–N5, sigilo y `/particulas` anti-lag).
