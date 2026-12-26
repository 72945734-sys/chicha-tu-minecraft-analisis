# Especificación 04 — Economía (Jobs y Tiendas), Lápidas PvP, NPCs (`FancyNpcs`) y Aldea "Las Cucardas"

> **Servidor:** Chicha tu Minecraft · **Versión:** v2.1 (Auditada) · **Moneda:** Soles (`S/`) vía **VaultUnlocked + EssentialsX**  
> **Módulos Java (`ChichaTuMinecraftCore`):** `JobManager`, `ShopManager`, `ClaimManager`, `GraveManager`, `HumorEventsListener`, `NpcGuideManager`, `CucardasManager`.

---

## 1. Sistema de Trabajos (`Jobs`) — Desbloqueo, Niveles Pagados y Tope Diario Escalable

> **Decisión técnica clave:** En lugar de forzar `Jobs Reborn` con hacks para cobrar `S/` al desbloquear cada trabajo y comprar niveles con multiplicadores exactos, implementaremos **`JobManager` nativamente en `ChichaTuMinecraftCore`** (persistido en SQLite y con GUI custom siguiendo `UI_UX_RULES.md`). Así tendrás control total, 0 conflictos con bloques custom de CraftEngine y cero lag.

### Reglas del Sistema (Calibrado Anti-Paradoja Económica)
- El jugador puede tener **todos los trabajos activos a la vez** (sin límite de slots simultáneos).
- Cada trabajo inicia **Bloqueado (Nivel 0)** y se **desbloquea pagando Soles (`S/`)** desde `/jobs` (o el Menú Central `/menu`).
- **Costo unificado de subida de nivel (`Nv. 2 → Nv. 10`):** **`400 × nivel S/`** (`Nv. 2 = 800 S/`, `Nv. 3 = 1,200 S/`, ..., `Nv. 10 = 4,000 S/` → **total `21,600 S/`** para maxear por completo un Job de `Nv. 1` a `Nv. 10`).
- **Tope diario personal escalable (Retorno real sin inflación):**
  - Todo jugador empieza con un tope base de **`6,000 S/ / día`** en ingresos por Jobs.
  - Por **cada nivel de Job acumulado** (sumando los niveles de tus 6 trabajos), tu tope diario personal sube **`+100 S/ / día`**, hasta un **techo máximo absoluto de `12,000 S/ / día`** (al alcanzar `60` niveles acumulados en total).
  - Reinicio automático diario a las **6:00 AM PET**. Bloques colocados por jugadores nunca pagan; mobs de spawner pagan solo `15%`.
- **Multiplicadores deliberadamente moderados (Anti-OP):** Dan progresión tangible y retorno claro sobre la inversión (`21,600 S/` se amortizan con juego regular y mayor tope diario) sin romper el survival.

| Trabajo (`ID`) | Costo Desbloqueo (`Nv.1`) | Acciones que pagan | Pago base (`Nv.1`) | Costo subir nivel (`Nv.2 → Nv.10`) | Beneficio por Nivel (Mínimo / Balanceado) | Máximo en `Nv.10` |
| :--- | :---: | :--- | :--- | :---: | :--- | :--- |
| **Minero** (`miner`) | `1,000 S/` | Minar minerales vanilla y custom (`Cobalto`, `Titanio`, `Tungsteno`, `Osmio`, `Iridio`) | `6 – 45 S/` | `400 × nivel S/` *(total `21,600 S/`)* | `+2%` dinero · `+2%` XP · `+1.5%` vel. minado · `+100 S/` tope diario | `+18%` `S/` · `+18%` XP · `+13.5%` vel. minado |
| **Leñador** (`woodcutter`) | `800 S/` | Talar troncos naturales (excl. colocados por jugador) | `5 – 10 S/` | `400 × nivel S/` *(total `21,600 S/`)* | `+2%` dinero · `+2%` XP · `+1.5%` vel. hacha · `+100 S/` tope diario | `+18%` `S/` · `+18%` XP · `+13.5%` vel. tala |
| **Cazador** (`hunter`) | `1,200 S/` | Matar mobs hostiles naturales, mobs de La Rinconada y Jefes | `10 – 80 S/` | `400 × nivel S/` *(total `21,600 S/`)* | `+2%` dinero · `+2%` XP · `+1%` daño PvE común (no PvP) · `+100 S/` tope diario | `+18%` `S/` · `+18%` XP · `+9%` daño PvE |
| **Agricultor** (`farmer`) | `800 S/` | Cosechar cultivos maduros (`age=max`) plantados manualmente | `4 – 8 S/` | `400 × nivel S/` *(total `21,600 S/`)* | `+2%` dinero · `+2%` XP · `+2%` prob. cultivo extra manual · `+100 S/` tope diario | `+18%` `S/` · `+18%` XP · `+18%` cosecha extra |
| **Pescador** (`fisher`) | `600 S/` | Pescar peces, tesoros e ingredientes para Ceviche | `15 – 40 S/` | `400 × nivel S/` *(total `21,600 S/`)* | `+2.5%` dinero · `+2%` XP · `+1.5%` suerte pesca · `+100 S/` tope diario | `+22.5%` `S/` · `+18%` XP · `+13.5%` suerte |
| **Explorador** (`explorer`) | `1,000 S/` | Abrir cofres de estructuras Vanilla+ no saqueados y descubrir biomas | `30 – 120 S/` | `400 × nivel S/` *(total `21,600 S/`)* | `+2.5%` dinero · `+2%` XP · `+1%` vel. fuera de combate · `+100 S/` tope diario | `+22.5%` `S/` · `+18%` XP · `+9%` vel. viaje |

---

## 2. Tienda Oficial (`/tienda` y `/vender`), Parcelas (`/parcelas`) y Mercado P2P (`/mercado`)

### 2.1 Tienda Oficial de Compra (`/tienda`) — Estrictamente 2 Ramas
Las compras al servidor **nunca venden minerales endgame ni armas de combate** (eso se consigue jugando o comerciando entre jugadores). `/tienda` contiene **únicamente estas 2 ramas de compra** (más acceso directo a `/vender`):
1. **Rama 1 — Ítems Decorativos Personalizados:**
   - Todos los muebles 3D y decoraciones peruanas de [01_MINERALES_Y_CONSUMIBLES.md](01_MINERALES_Y_CONSUMIBLES.md) (`Farol Minero`, `Mesa de Chichería`, `Banca de Algarrobo`, `Estela Chavín`, `Bandera del Perú`, `Cajón de Chicha`, `Cartel Neón Chicha tu Minecraft`, `Retablo Ayacuchano`).
2. **Rama 2 — Bloques de Construcción (Solo Estéticos, Cero Utilidad Mecánica):**
   - Los 8 bloques peruanos custom (`Piedra Inca de Sacsayhuamán`, `Sillar Arequipeño`, `Sillar Tallado`, `Adobe Andino`, `Teja Andina`, `Madera de Algarrobo`, `Pizarra de Puno`, `Tapiz Aguayo`) + bloques constructivos vanilla puramente estéticos (terracotas, concreto, calcita, toba, ladrillos de barro/piedra negra pulida, vidrio tintado) — **nunca** tolvas, pistones, redstone, bloques de minerales, tierra fértil ni ítems usables en granjas.

### 2.2 Sección Dedicada "Parcelas y Clanes" (`/parcelas` y dentro de `/menu`)
- **Separada limpiamente de `/tienda`:** Aquí se adquieren los 3 bloques de protección nativos (`ctm:claim_10`, `ctm:claim_25`, `ctm:claim_50`) gestionados por `ClaimManager` (`ChichaTuMinecraftCore` + `WorldGuard API` + `BetterTeams`), se consulta el límite de parcelas de tu rango actual y se accede a la administración rápida del clan.
- Los suministros exclusivos de expedición (`Mate de Coca`, `Inca Kola`, `Ceviche`, `Causa Limeña`, `Pase Minero`) se craftean en survival o se compran con **La Paisana Jacinta** en La Rinconada.

### 2.3 Tienda de Venta (`/vender`) — Anti-Granja con Doble Candado
- **Tope diario por jugador:** **`5,000 S/ / día`** (reset a las 6:00 AM PET).
- **Precios dinámicos suaves:** Por cada `10 stacks` vendidos globalmente de un mismo ítem en el día, su precio baja `5%` hasta un piso mínimo del **`40%`** del precio base; cada **`24h` se recupera el `25%`** hacia el precio base.
- **Categorías aceptadas en `/vender`:** Minerales básicos vanilla (`carbón`, `cobre`, `hierro`, `oro`, `redstone`, `lapislázuli`, `cuarzo`, `amatista`), troncos vanilla, cultivos básicos (`trigo`, `papa`, `zanahoria`, `remolacha`, `caña`, `calabaza`, `sandía`) y pescado crudo.

### 2.4 Mercado de Jugadores P2P (`/mercado`) y Ruleta (`/ruleta`)
- **`/mercado` (App unificada en el Celular Chicha):** Todo el comercio entre jugadores —publicar, editar precio, retirar de forma segura y **ofertas privadas** (`/mercado vender <precio> [jugador]`), con entregas vía `/recompensas` e impuesto **`8%`** base y **`12%`** de lujo (`>= 25,000 S/`)— vive en `/mercado`. Especificación completa en [PLAN_MERCADO_P2P.md](../PLAN_MERCADO_P2P.md).
- **Ruleta / Pozo Acumulado (`/ruleta`):** Horario `America/Lima` (`12:00–21:30` apuestas, `22:00` sorteo diario), mínimo `2` participantes y **`S/ 500`** (incluye premio base diario), probabilidad proporcional, **`5%` de comisión** y premio especial de **Libros de Encantamiento Sobrecargados (`+1`)**.

---

## 3. Reglas de Lápidas PvP y Eventos de Humor Interno

### 3.1 Lápida Temporal (`GraveManager` en `ChichaTuMinecraftCore`)
- **Activación:** Al morir cualquier jugador en Overworld, Nether, End o La Rinconada (siempre que lleve al menos 1 ítem).
- **Representación visual:** Bloque/Entity display de lápida en el punto seguro más cercano (si muere en lava o vacío, se posiciona en el último bloque sólido seguro o 1 bloque sobre la lava con plataforma temporal de piedra) + holograma flotante con:
  - Línea 1: `✝ Lápida de <jugador>`
  - Línea 2 (0–15 min): `🔒 Solo dueño — 14:32`
  - Línea 2 (15–20 min): `🔓 ¡Pública! — Desaparece en 04:12`
- **Línea de tiempo exacta:**
  - `00:00 → 15:00` (**Gracia privada**): Solo el propietario puede abrirla (clic derecho devuelve el inventario automáticamente o abre la GUI de la lápida).
  - `15:00 → 20:00` (**Ventana pública**): Cualquier jugador puede abrirla y lootearla.
  - `20:00` (**Expiración**): La lápida y los ítems restantes desaparecen definitivamente; el holograma se elimina limpiamente.
- **Persistencia y Riesgo Intencional en La Rinconada (Reinicio 6:00 AM PET):**
  - Las lápidas activas en Overworld, Nether y End se persisten en SQLite para sobrevivir reinicios.
  - **En `ctm:la_rinconada`, las lápidas no recuperadas antes del reinicio de las 6:00 AM PET SE PIERDEN DEFINITIVAMENTE** como parte de la tensión y riesgo real de minar cerca del colapso diario de la mina. Para que sea 100% justo, el servidor emite avisos globales **con 30 minutos de anticipación (`05:30 AM PET`)** y recordatorios a las `05:45`, `05:50`, `05:55` y `05:59 AM`, advirtiendo expresamente que todo ítem o lápida dejada adentro desaparecerá al reiniciar.

### 3.2 Eventos de Humor Interno (`HumorEventsListener`)
1. **Mensaje de muerte en PvP:**
   - Al morir un jugador `X` a manos del jugador `Y` (cuerpo a cuerpo, arco, tridente o habilidad custom), se reemplaza el mensaje vanilla por:
     > `<red>💥 <yellow><jugador_x> <gray>fue <red><bold>detonado</bold> <gray>por <gold><jugador_y>`
   - Texto plano equivalente: `"jugador x fue detonado por jugador y"` (sonido Vanilla de Minecraft; sin audio custom `pvp_detonado`).
2. **Explosión de Creeper Eléctrico (`Charged Creeper`):**
   - Al detectarse `EntityExplodeEvent` de un `Creeper` con `creeper.isPowered() == true`, se silencia/complementa la explosión reproduciendo en radio amplio (`volume: 2.0`) el sonido custom **`ctm:entity.charged_creeper.explode`** (`charged_creeper_explode.ogg`, ya masterizado en `assets-source/audio/`).

---

## 4. NPCs del Servidor (`FancyNpcs`), Libro Guía y Aldea "Las Cucardas"

> **Motor de NPCs y Skins (`64×64 PNG`):** Todos los NPCs humanos del servidor (**Pedro Castillo**, **La Paisana Jacinta** y las habitantes de **Las Cucardas**) se renderizan con **FancyNpcs** (gratuito, basado en paquetes, ultraligero y compatible con Paper 26.x y skins personalizadas `64×64 PNG`; con `BetterModel` como alternativa si algún NPC requiere modelo 3D custom).  
> **Acceso libre al Menú Central:** El comando **`/menu`** funciona **en cualquier momento y lugar** para todos los jugadores — nunca está bloqueado detrás de un NPC.

### 4.1 NPC 1 — **Pedro Castillo** (Spawn del Overworld — Rol Puramente Informativo)
- **Ubicación:** Plaza principal del Spawn (`spawn_overworld.schem`).
- **Aspecto:** Skin `64×64 PNG` personalizada (sombrero chotano característico) gestionada con **FancyNpcs** (`AI=false`, invulnerable, gira la cabeza hacia jugadores cercanos).
- **Rol estricto:** **Informativo y guía del servidor** (NO es la tienda ni requisito para abrir `/menu`).
- **Interacción:**
  - **Clic derecho:** Saludo breve con su humor característico explicando las novedades de **Chicha tu Minecraft** y abre directamente el **Glosario / Guía Visual Completa (`/glosario`)** con todo el contenido extra del servidor + opción para entregarte una copia gratuita de la **Guía de Chicha tu Minecraft (`ctm:guia_del_servidor`)** si perdiste tu libro.
  - **Shift + Clic derecho (opcional con IA):** Si hay `api-key` de Gemini/OpenAI configurada en `config.yml`, responde preguntas libres sobre las mecánicas del servidor vía `HttpClient` asíncrono usando el contexto real del jugador; si no hay API Key, cicla consejos útiles del servidor.

### 4.2 Libro Guía de Bolsillo — **Guía de Chicha tu Minecraft (`ctm:guia_del_servidor`)**
- Entregado automáticamente a cada jugador nuevo al entrar por primera vez (y recuperable gratis en cualquier momento con **`/guia`** o hablando con **Pedro Castillo**).
- Al hacer **clic derecho** con el libro en mano, abre **exactamente la misma Guía / Glosario visual interactivo** que ofrece Pedro Castillo, detallando minerales, alturas, armaduras, armas, La Rinconada, Jefes Mayores, economía, parcelas, lápidas y Las Cucardas sin tener que volver al Spawn ni leer documentos externos.

### 4.3 NPC 2 — **La Paisana Jacinta** (Campamento Base de La Rinconada — Solo La Rinconada)
- **Ubicación:** Puesto seguro `(0, y, 0)` dentro de `campamento_rinconada.schem` en `ctm:la_rinconada` (reubicada automáticamente tras el reinicio de las 6:00 AM).
- **Aspecto:** Skin `64×64 PNG` personalizada vía **FancyNpcs** (`AI=false`, invulnerable, mira al jugador).
- **Rol estricto:** **Exclusivamente información y suministros de La Rinconada** (no maneja tienda general ni otras mecánicas globales).
- **Interacción:**
  - **Clic derecho:** Explica con su humor característico todo lo específico de **La Rinconada**: qué minerales aparecen y en qué capas `Y` (`Titanio`, `Tungsteno`, `Osmio`, `Iridio`), cómo combatir el **Soroche** con **Mate de Coca**, el spawn natural raro de **El Muki** en cuevas profundas (`Y < 30`), el **PvP libre** y el **reinicio diario de las 6:00 AM** (incluyendo el aviso de pérdida permanente de lápidas) — y ofrece la tienda rápida de **Suministros de Altura** (`Mate de Coca`, `Inca Kola`, `Ceviche`, `Causa Limeña`, compra/estado del `Pase Minero` y retorno seguro al Spawn).

### 4.4 Mega-Aldea Especial — **"Las Cucardas"** (Única en Overworld · Autogenerada y Transformada)
- **Generación y Ubicación (sin `.schem` manual):**
  - Existe **una sola** Mega-Aldea **"Las Cucardas"** en todo el Overworld, generada usando el mismo motor Jigsaw de aldeas normales al **tamaño máximo de Minecraft 26.3** (`/place jigsaw` con `max_depth` máximo o mega-aldea de *Towns and Towers*) en una zona plana y accesible del Overworld elegida automáticamente al preparar el mundo definitivo (p. ej. a `400–700` bloques del Spawn).
  - Las coordenadas exactas `[X, Y, Z]` de su plaza central se guardan en SQLite/`config.yml` (`cucardas_location`) y **se muestran en vivo en `/menu` (Slot 22, icono `icon_cucardas.png`), `/glosario` (Capítulo 8) y `gui_cucardas`** (incluyendo distancia en bloques y dirección cardinal desde el jugador).
- **Transformación Automática de Materiales y Protección (`/ctm setupcucardas`):**
  - `ChichaTuMinecraftCore` transforma automáticamente todo el perímetro de la Mega-Aldea usando las APIs de CraftEngine 26.11 (`CraftEngineBlocks`, `CraftEngineFurniture`), WorldEdit y WorldGuard:
    - Reemplaza bloques completos Vanilla por bloques de `03_CONSTRUCCION_PERUANA/` (`ctm:adobe_brick`, `ctm:algarrobo_planks`, `ctm:sillar_block`, `ctm:carved_sillar`, `ctm:aguayo_block`, `ctm:andean_roof_tile`, `ctm:puno_slate`), escaleras/losas de techos por variantes Vanilla afines (`brick_stairs`, `mangrove_stairs`, `dark_oak_stairs`, `red_nether_brick_stairs`) y coloca mobiliario 3D de `04_DECORACION_Y_MUEBLES/` (`ctm:neon_sign_chicha`, `ctm:chicheria_table`, `ctm:algarrobo_bench`, `ctm:jaba_chicha`, `ctm:miner_lantern`).
    - Elimina los aldeanos Vanilla de la aldea y crea la región `WorldGuard` cubriendo todo el bounding box (`PvP OFF`, `build OFF`, `mob-spawning OFF`, sin spawn de Jefes Mayores).
- **Habitantes (`FancyNpcs` — 6 diseños únicos repetidos máx. 3 veces c/u):**
  - Se reutilizan los **6 diseños/skins femeninos únicos `64×64 PNG`** (`assets-source/09_NPCS_Y_SKINS/las_cucardas_aldeanas/cucarda_1..6.png`, también en `assets-source/skins/`) con un límite estricto de **máximo 3 repeticiones por diseño** (**12 a 18 NPCs** distribuidos por la plaza y las casas de la Mega-Aldea, con nombres distintos). Todos son invulnerables, renderizados con **FancyNpcs** y conectados al mismo `CucardasManager` y al mismo límite global por jugador (`+3 ♥` máx.).
- **Interacción ("Servicio"):**
  - Al hacer clic derecho en un NPC de Las Cucardas, se abre una **interfaz GUI limpia estilo tradeo** (`ctm:gui_cucardas`, cumpliendo `UI_UX_RULES.md`) con el botón primario **"Solicitar Servicio"** + indicador de tu progreso actual de corazones extra (`0/3` a `3/3` corazones).
  - **Costo:** **`1,000 S/`** por servicio *(ajustable en `config.yml`)* cobrados vía `VaultUnlocked`. Cooldown breve de `5s` para evitar doble clic accidental.
  - **Efecto al realizar "Servicio":**
    1. El NPC emite un ramillete de partículas **`minecraft:heart`** (15 partículas alrededor) + reproduce el sonido custom **`ctm:npc.cucardas.servicio`** (`cucardas_servicio.ogg`).
    2. **Tirada de probabilidad `1 entre 10` (`10%`)**:
       - Si **acierta** y el jugador tiene menos de **`+3` corazones extra (`+6.0 HP`)**: suma **`+0.5` corazón (`+1.0 HP`)** aplicando un **`AttributeModifier` aditivo independiente con clave `ctm:cucardas_extra_hp`** sobre `Attribute.MAX_HEALTH` (**nunca `setBaseValue()`**, para convivir sin bugs con `ctm:tungsten_set_hp` hasta el techo documentado de **`30 HP` / 15 corazones**), reproduce **`ctm:npc.cucardas.corazon_extra`** (`cucardas_corazon_extra.ogg`) y otorga durante **5 minutos** el estado cosmético **"Deslechado"** (puramente visual, sin stats extra: emite partículas sutiles de `minecraft:heart` alrededor del jugador cada ~15 ticks con indicador en ActionBar/HUD). El valor acumulado (`0.0` a `6.0`) se guarda en SQLite y dura hasta la próxima muerte.
       - Si **no acierta** (`90%`): solo muestra las partículas de corazones y un mensaje humorístico (sin bono de vida esta vez).
       - Si el jugador **ya alcanzó el límite máximo (`+3` corazones / `+6.0 HP`)**: **puede seguir pidiendo el servicio** (se cobra `S/` y el NPC sigue botando corazones con mensaje gracioso), pero **no** suma más vida por encima de `+6.0 HP`.
    3. **Al morir el jugador (`PlayerDeathEvent`):** Se restablece `cucardas_extra_hp = 0` en SQLite y se remueve únicamente el modificador `ctm:cucardas_extra_hp` (dejando intacto `ctm:tungsten_set_hp` si lleva armadura pesada), quedando habilitado nuevamente para volver a ganar corazones desde `0/3`.


---

## 9. Expansión de Sistemas (v2.7)

- **Cuadros por Rango (`CustomFrames`):** Límite base `1` (Viajero) aumentando `+1` por cada mejora de rango (`customframes.limit.2` .. `customframes.limit.6`, sincronizado automáticamente en `RankManager`).
- **TP a tu Tumba (`/tumba tp`):** Desbloqueado desde **Rango 5** (`ctm.grave.tp`), costo `20,000 S/` con confirmación obligatoria (`≥ 15,000 S/`), cooldown `30 min`, bloqueado en combate.
- **Enfermedad Venérea (Las Cucardas):** `10%` de probabilidad por servicio; estado persistente en SQLite (`8 min`) con aviso en ActionBar y debuffs leves. La leche no lo cura; se cura con `ctm:penicilina` (`2,000 S/` en `/tienda`) y se previene con `ctm:proteccion_cucardas` (`500 S/`).
- **Profesión Choro (`/jobs`):** Requiere **3 profesiones base a Nivel 3** (ventana vulnerable de **`20 min`** tras cometer el robo). `Shift + Clic Derecho` por la espalda a otro jugador (fuera de zonas seguras y sin aliados de clan) para robar dinero (`1%–3%`, tope `500 S/`). Cooldown global aleatorio `15–20 min`; si falla, alerta a la víctima + `Glowing` `15s`.
- **Profesión Herrero (`/forja`):** Requiere **2 profesiones base a Nivel 3**; habilita la Forja RPG y mejora las probabilidades de rareza.
- **Profesión Asesino (`/asesino`, `/bounty`):** Requiere **Choro Nivel 2**. Activable/desactivable con `1h` jugable de cooldown; se auto-desactiva tras matar a un jugador (entrando en `1h` de cooldown). Visible en TAB (`[🗡]` + contador). Contratos `/bounty <jugador> <S/>`: solo cuenta el objetivo, aviso a las `2h` online, expira a las `5h` online (pausado si el objetivo está offline).
- **Esqueletos "Chamos" (5%):** Aspecto 100% visual coleccionable (`chamo_skeleton.bbmodel` + `ctm:fierro` + mochila Rappi naranja), manteniendo daño y flechas Vanilla intactos.
- **Cuyes (`cuy.bbmodel`):** Adultos y bebés (`0.55x` / `0.28x`), spawn en praderas/montañas, crías congelables con **Diente de León Dorado** (`26.1+`), drop `ctm:cuy_crudo` → `ctm:cuy_chactado`.
- **Monturas en el Celular (`/cel monturas`):** **Llama de Guerra** (`25,000 S/`) y **Cóndor Andino** (`45,000 S/`), comprables desde **Rango 3** e invocables/guardables desde el Celular.
