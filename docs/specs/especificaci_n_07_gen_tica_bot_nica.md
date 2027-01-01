# 07 — Genética Botánica (Cultivo Recreativo y Laboratorio Genético)

> **Estado:** Especificación de diseño v1.0  
> **Ámbito:** `plugin-core` (Paper `26.3`), CraftEngine `26.11`, SQLite (`ctm.db`), `economy.yml`  
> **Tono:** Humorístico / recreativo. No sustituye a los consumibles tradicionales (`Mate de Coca`, `Inca Kola`, `Ceviche`, `Causa Limeña`), sino que ocupa el nicho de **ráfagas cortas de alto impacto (4–35 s) con riesgo biológico inevitable (El Bajón) y sumidero de materiales**.

---

## 1. Resumen del Bucle de Juego

1. **Obtención:** El Comerciante Errante (*Wandering Trader*) trae siempre una oferta garantizada de **Semilla Silvestre** a cambio de esmeraldas.
2. **Desbloqueo:** Al desbloquear el oficio **`Agricultor`**, el jugador obtiene acceso a la app **Laboratorio Genético** en el celular (`/cel`).
3. **Manipulación (Cirugía y Cruce):** En el celular, el cultivador gasta `S/` + minerales/metales (`Diamante`, `Cobalto`, `Titanio`, `Netherita`, `Tungsteno`, `Osmio`, `Iridio`) para intentar limpiar efectos negativos, potenciar positivos o cruzar **Semilla A + Semilla B → Semilla C**.
4. **Firma de Cultivador:** Toda semilla modificada o cruzada queda vinculada permanentemente a su creador (`breeder_uuid`). Solo el creador puede plantarla y cosecharla con sus efectos positivos; los **cogollos cosechados** sí son 100% libres para consumir o vender en `/mercado`.
5. **Consumo (Viaje → Bajón):** Fumar un cogollo otorga buffs breves pero muy deseables (Fortuna, Botín, XP, Invulnerabilidad, Maná, etc.) seguidos de un bajón recíproco que no puede limpiarse con leche ni reconectando.

---

## 2. Progresión vinculada al Oficio `Agricultor`

La app **Laboratorio Genético** permanece bloqueada en el celular hasta que el jugador desbloquea el oficio `Agricultor` en `JobManager`.

### Mejoras por Nivel de `Agricultor`

Cada nivel de `Agricultor` amplía la capacidad productiva del cultivador sin regalar probabilidades rotas:

| Nivel de `Agricultor` | Plantas Genéticas Activas Simultáneas | Ventaja adicional |
| :---: | :---: | :--- |
| **Sin oficio** | `0` (solo puede plantar silvestres sin modificar) | App bloqueada en `/cel` (muestra requisito de desbloqueo). |
| **Nivel 1** | `2` plantas genéticas | Desbloquea la app **Laboratorio Genético** (Cirugía + Cruce). |
| **Nivel 2** | `3` plantas genéticas | `-5%` tiempo de crecimiento en plantas propias. |
| **Nivel 3** | `4` plantas genéticas | `-5%` costo en `S/` en el Laboratorio. |
| **Nivel 4** | `5` plantas genéticas | `-10%` tiempo de crecimiento en plantas propias. |
| **Nivel 5** | `6` plantas genéticas | `+5%` probabilidad de obtener `2` semillas al cosechar plantas T1/T2. |
| **Nivel $N$ ($N \ge 1$)** | $\min(N + 1,\; \text{max\_slots})$ | Escala `+1` espacio por nivel hasta el tope configurable en `economy.yml` (recomendado: `12`). |

> **Nota:** Las semillas silvestres sin modificar no consumen espacios de plantas genéticas, pero tampoco pueden producir efectos T2/T3 limpios.

---

## 3. Obtención: Comerciante Errante (*Wandering Trader*)

* **Evento:** `CreatureSpawnEvent` cuando `entity instanceof WanderingTrader`.
* **Inyección:** Se añade una `MerchantRecipe` garantizada al inicio de su lista de intercambios:
  * **Costo:** `14` Esmeraldas (configurable en `economy.yml`).
  * **Producto:** `1× Semilla Silvestre` (`ctm:weed_seed`).
  * **Usos máximos por aparición:** `2` (evita inflación masiva con un solo aldeano).
* **Genética inicial aleatoria:**
  * `1` efecto positivo aleatorio (**70% T1**, **25% T2**, **5% T3**) en **Nivel I**.
  * `1` efecto negativo aleatorio del **mismo Tier de severidad** en **Nivel I** (o Nivel II en un 20% de los casos).
  * `1` color aleatorio de la **Paleta Estándar**.
  * `breeder_uuid = null` (propiedad libre hasta su primera intervención en el celular).

---

## 4. Catálogo de Efectos Positivos y Bajones Recíprocos

Cada efecto existe en **Nivel I, II o III**. Regla fundamental: **a mayor Tier de efecto positivo, mayor severidad del bajón asignado al nacer**.

### 4.1. Efectos Positivos ("El Viaje")

| Tier | ID interno | Nombre visible | Efecto (Nv. I / II / III) | Duración base | Candados anti-exploit |
| :---: | :--- | :--- | :--- | :---: | :--- |
| **T1** | `FISHER_LUCK` | **Suerte de Pescador** | `LUCK` alto + picada más rápida y mayor % de tesoros al pescar. | `25 / 30 / 35 s` | Respeta el anti-AFK de pesca en `JobManager`. |
| **T1** | `FLOATY` | **Voladora** | `JUMP_BOOST II–III` + `SLOW_FALLING` + `SPEED II` + humor leve en chat. | `20 / 25 / 30 s` | Ninguno. |
| **T1** | `HOT_HANDS` | **Manos Calientes** | `HASTE III / IV / IV+` (picado ultra rápido). | `18 / 22 / 25 s` | Compatible con `IMPULSO` de la Forja. |
| **T2** | `XP_SURGE` | **Lluvia de XP** | Multiplica la XP ganada (`×2.0 / ×3.5 / ×5.0`). | `15 / 18 / 22 s` | Ignora botellas de XP lanzadas por jugadores. |
| **T2** | `MEGA_FORTUNE` | **Fortuna Desmedida** | `+1 / +2 / +3` niveles virtuales de Fortuna (encima de Fortuna III). | `15 / 18 / 20 s` | Bloqueado con `SILK_TOUCH`, contenedores, `placed_blocks` y **`ctm:iridium_ore`**. |
| **T2** | `MEGA_LOOTING` | **Botín Desmesurado** | `+1 / +2 / +3` tiradas extra de loot al matar mobs. | `15 / 18 / 20 s` | No duplica loot instanciado de Jefes Mayores ni pagos directos en `S/`. |
| **T2** | `BLOOD_THIRST` | **Sed de Sangre** | Robo de vida por golpe (`15% / 25% / 35%` del daño). | `12 / 15 / 18 s` | Respeta techo global de `30.0 HP`. |
| **T3** | `MANA_OVERFLOW` | **Maná Desbordado** | Regeneración extrema de Maná y `-50%` cooldown de habilidades de armas 3D. | `10 / 12 / 15 s` | Integrado con `ManaManager` y `WeaponAbilityListener`. |
| **T3** | `CRIT_FURY` | **Furia Crítica** | Todo golpe cuerpo a cuerpo es crítico garantizado (`+25% / +40% / +60%` daño). | `8 / 10 / 12 s` | En PvP el bonus se recorta al 50% para evitar *one-shots*. |
| **T3** | `UNTOUCHABLE` | **Intocable** | Inmunidad total a todo tipo de daño (físico, lava, caída, jefes). | `4 / 6 / 8 s` | Cooldown/tolerancia estricta; opcionalmente desactivable en zonas PvP. |

### 4.2. Efectos Negativos ("El Bajón")

Se disparan automáticamente al expirar el viaje. **No se pueden limpiar con leche** (`MILK_BUCKET` interceptado en `PlayerItemConsumeEvent`, igual que `CucardasManager`) ni desconectándose (estado persistido en `ctm.db`).

| Tier | ID interno | Nombre visible | Consecuencia (Nv. I / II / III) | Duración |
| :---: | :--- | :--- | :--- | :---: |
| **T1** | `CLASSIC_MUNCHIES` | **Bajón Clásico** | `HUNGER II–III` + `SLOWNESS I`. | `25 / 30 / 35 s` |
| **T1** | `PARANOIA` | **Paranoia** | `DARKNESS` intermitente + sonidos falsos cercanos (Creeper, Enderman, *El Tunche*). | `20 / 25 / 30 s` |
| **T2** | `EMPTY_STOMACH` | **Estómago Vacío** | Saturación a `0` y hambre reducida de golpe a `2 / 1.5 / 1` muslos + `HUNGER II`. | Instantáneo + `20 s` |
| **T2** | `LEAD_BODY` | **Cuerpo de Plomo** | `SLOWNESS III` + `MINING_FATIGUE III` + sprint bloqueado. | `20 / 25 / 30 s` |
| **T2** | `MANA_BLACKOUT` | **Apagón Mágico** | Maná a `0` y habilidades de armas custom bloqueadas. | `25 / 30 / 35 s` |
| **T3** | `FAST_POISON` | **Veneno Rápido** | `POISON III–IV` acelerado que drena vida rápidamente hasta dejar al jugador a `1` corazón (configurable a `WITHER` letal). | `12 / 15 / 18 s` |
| **T3** | `GLASS_BONES` | **Cristal Roto** | Recibes `+60% / +80% / +100%` daño de cualquier fuente (`EntityDamageEvent`). | `15 / 20 / 25 s` |
| **T3** | `ACUTE_SOROCHE` | **Soroche Fulminante** | Congelamiento visual + `WEAKNESS III` + `NAUSEA` + drenaje de vida por ticks. | `15 / 18 / 20 s` |

### 4.3. Reglas de Consumo y Tolerancia
* **Sin apilamiento:** No se puede consumir otro cogollo mientras exista un **Viaje** o un **Bajón** activo.
* **Tolerancia (`240 s` por defecto):** Si el jugador consume otro cogollo antes de que termine su ventana de tolerancia, sufre **Sobredosis** (el viaje dura la mitad y el bajón dura el doble).

---

## 5. Laboratorio Genético en el Celular (`/cel`)

* **Ubicación en `PhoneLayoutSpec`:** Slot libre **`21`** (junto a Mercado/Tienda) o **`41`** (junto a Ajustes/Wiki).
* **UI/UX (según `UI_UX_RULES.md`):** Cabecera con 2 pestañas claras (**Cirugía** y **Cruce**), vista previa de probabilidades exactas antes de confirmar y un único botón CTA primario.

### 5.1. Pestaña 1: Cirugía / Alteración (1 Semilla + Catalizador)
* **Límite de estabilidad:** Cada semilla admite un máximo de **`3` cirugías** (`Cirugías: X/3`).
* **Regla de ruleta rusa:** El catalizador puede afectar tanto a efectos negativos como a positivos. Si una cirugía borra el último efecto positivo, la semilla se degrada instantáneamente a **Marchita / Bamba**.

| Catalizador | Costo en `S/` | Acción sobre 1 efecto al azar | Distribución de probabilidad |
| :--- | :---: | :--- | :--- |
| **Diamante** (`×1`) | `150 S/` | Debilita `-1` nivel (si es Nv. I, lo borra). | `55%` Negativo · `35%` Positivo · `10%` Sin cambios |
| **Cobalto / Titanio** (`×1`) | `300 S/` | Potencia `+1` nivel (máx. Nv. III). | `55%` Positivo · `35%` Negativo · `10%` Muta a otro efecto del mismo Tier |
| **Netherita** (`×1`) | `600 S/` | Elimina por completo `1` efecto entero. | `65%` borra Negativo · `35%` borra Positivo |
| **Tungsteno / Osmio** (`×1`) | `1,000 S/` | Elimina por completo `1` efecto con alta precisión. | `80%` borra Negativo · `20%` borra Positivo |
| **Iridio** (`×1`) | `2,500 S/` | Purificación Reliquia (elimina `1` efecto). | `92%` borra Negativo · `8%` borra Positivo |

### 5.2. Pestaña 2: Cruce Genético (Semilla A + Semilla B + Catalizador → Semilla C)
* Consume **Semilla A + Semilla B + Catalizador + `S/`** y produce **1× Semilla C** (reseteando su contador de cirugías a `0/3` e incrementando su generación en $\max(\text{gen}_A, \text{gen}_B) + 1$).
* **Tope de efectos en Semilla C:** Hasta **`2` positivos** (`3` solo por Mutación Silvestre con Iridio) y hasta **`3` negativos**.

| Catalizador de Cruce | Costo `S/` | Pura (Solo Positivos A+B, `0` Negativos) | Híbrida (Mezcla 50/50 A y B) | Dominante (Solo A o Solo B) | Maldita / Bamba (Solo Negativos) |
| :--- | :---: | :---: | :---: | :---: | :---: |
| **Sin catalizador** | `200 S/` | `5%` | `45%` | `25%` | `25%` |
| **Diamante** (`×2`) | `300 S/` | `12%` | `50%` | `23%` | `15%` |
| **Cobalto / Titanio** (`×2`) | `500 S/` | `18%` | `52%` | `20%` | `10%` |
| **Netherita** (`×1`) | `800 S/` | `28%` | `47%` | `17%` | `8%` |
| **Osmio** (`×1`) | `1,500 S/` | `38%` | `44%` | `13%` | `5%` |
| **Iridio** (`×1`) | `3,000 S/` | `50%` | `38%` | `9%` | `3%` |

* **Mutación Silvestre (`5%` en cualquier cruce):** Añade `1` efecto sorpresa adicional que ninguno de los padres tenía (positivo o negativo).

---

## 6. Firma de Cultivador (Propiedad y Anti-Clonación)

Para evitar que una semilla perfecta se regale a todo un clan o al servidor entero, la genética modificada queda vinculada a su creador:

* **Semilla Silvestre (`breeder_uuid == null`):** Propiedad libre; cualquiera puede plantarla, venderla o meterla al Laboratorio.
* **Semilla Genética (`breeder_uuid != null`):** Se firma automáticamente al jugador en su primera cirugía o cruce.
  1. **Si otro jugador la planta:** La planta se marca como `corrupted = 1` (visual **Marchita / Bamba**). Al madurar pierde **todos los efectos positivos** (conserva solo los negativos o da un cogollo inútil) y **no** devuelve la semilla buena.
  2. **Si otro jugador intenta cosechar una planta ajena:** Bloqueado (o solo extrae producto marchito sin efectos positivos).
  3. **Si otro jugador la mete al Laboratorio del Celular:** Rechazado con aviso claro (*«Genética desconocida: solo su cultivador original puede manipular esta cepa»*).
  4. **Producto final (Cogollo):** **100% libre para tradear y vender en `/mercado`**, mostrando en el lore la firma de autoría (*«Cosechado por `<Nombre>`»*).

---

## 7. Sistema Visual: Diseño por Calidad + Color de Puntas

### 7.1. Técnica de 2 Capas en CraftEngine (`26.11`) + Paper (`26.3`)
Cada ítem (`ctm:weed_seed` y `ctm:weed_bud`) usa un modelo con **2 capas PNG `16×16`**:
* **`layer0` (fija):** Cuerpo verde de la hoja/semilla y contorno (o marco dorado/platino en Reliquia).
* **`layer1` (escala de grises, tintada dinámicamente):** Puntas de la hoja, tricomas/cristales o vetas de la semilla, enlazadas a `minecraft:custom_model_data` (`colors[0]`) desde el `RGB` guardado en PDC (`ctm:weed_tint_rgb`).

### 7.2. Categorías Visuales (Diseño de Hoja)

| Categoría | Condición genética | Diseño del Sprite | Glint y Título |
| :--- | :--- | :--- | :--- |
| **Marchita / Bamba** | `0` positivos (quemada o plantada por ajeno) | Hoja seca y quebrada en marrón/gris; sin `layer1`. | Sin glint · Gris/marrón apagado. |
| **Común / Silvestre** | Solo efectos **T1** o `2+` negativos | Hoja delgada con puntas tintadas discretas. | Sin glint · Verde claro. |
| **Selecta** | Al menos `1` efecto **T2** (sin T3) y `≤ 1` negativo | Hoja frondosa y simétrica con puntas marcadas. | Sin glint · Color de la cepa. |
| **Premium** | Al menos `1` **T3** (con negativo) **o** `2+` positivos T1/T2 con **`0` negativos** | Hoja ancha con **tricomas/cristales gruesos** en las puntas. | **Glint activo** · Negrita + `✦`. |
| **Reliquia Pura** | Al menos `1` **T3** **Y `0` negativos** (o `3` positivos con `0` negativos) | Diseño Premium + **tallo y bordes en oro/platino** + cristales luminosos. | **Glint activo** · Dorado/platino + `★ PURA ★`. |

### 7.3. Paletas de Color (Asignación Aleatoria Reservada)
* **Paleta Estándar** (Común y Selecta): Verde Menta (`#6EE7B7`), Lima Suave (`#A3E635`), Azul Acero (`#60A5FA`), Lavanda (`#C4B5FD`), Turquesa Suave (`#5EEAD4`), Durazno (`#FDBA74`), Ámbar Pálido (`#FDE68A`), Rosa Palo (`#F9A8D4`).
* **Paleta Reservada Premium / Reliquia** *(nunca aparece en semillas comunes)*:
  * **Dorado Solar (`#FACC15`)**, **Rojo Rubí (`#EF4444`)**, **Púrpura Imperial (`#A855F7`)**, **Cian Eléctrico (`#22D3EE`)**, **Magenta Neón (`#EC4899`)**, y **Platino Diamante (`#F8FAFC`, exclusivo de Reliquia Pura)**.
* **Evolución automática:**
  * Al ascender por primera vez a **Premium** o **Reliquia Pura**, la semilla recibe un **color aleatorio de la Paleta Reservada**.
  * Al descender (p. ej. si una cirugía borra el efecto T3), pierde el sprite Premium y vuelve a un color Estándar o a Marchita.
  * Al cruzar A + B, hereda el color del padre dominante (o uno al azar en híbridos), salvo que ascienda de categoría.
  * El **cogollo** hereda exactamente el mismo sprite y color `RGB` de su semilla madre.

### 7.4. Diferenciación Plantada en el Suelo
* **3 bloques en CraftEngine** (4 etapas `0–3` cada uno): `ctm:weed_crop_common`, `ctm:weed_crop_premium` y `ctm:weed_crop_withered`.
* Al llegar a etapa madura (`3`), una tarea ligera emite `1–2` partículas `Particle.DUST` con el **color `RGB` exacto de la cepa** solo cuando hay un jugador a `< 16` bloques (más chispas doradas si es Reliquia Pura).

---

## 8. Reglas de Cultivo y Anti-Exploits

* **Tiempos de crecimiento por Tier máximo:** T1: `12 min` · T2: `25 min` · T3: `45 min` (ajustables en `economy.yml` y reducidos por nivel de `Agricultor`).
* **Polvo de hueso (*Bone Meal*):** Bloqueado en plantas genéticas (o configurable para acelerar a cambio de añadir/empeorar un efecto negativo).
* **Agua y Pistones:** Si la planta se rompe por física (agua, pistón, caída del bloque inferior) sin cosecha manual del jugador, suelta `0` cogollos y `1` semilla marchita.
* **Cosecha manual madura:** Devuelve `1` cogollo con la genética intacta + `1` semilla hija (con pequeña probabilidad de `2.ª` semilla según nivel de `Agricultor` en T1/T2; en T3 siempre `1` semilla para controlar la expansión).

---

## 9. Arquitectura Técnica en `ChichaTuMinecraftCore`

### 9.1. Paquete `com.elfr8d.chichatuminecraft.botany`
* `BotanyEffect.java` & `BotanyTier.java`: Enums de positivos, negativos, tiers y severidades.
* `BotanyVisualTier.java` & `BotanyColorPalette.java`: Cálculo de categoría visual y paletas Estándar / Reservada.
* `BotanyGenome.java` & `BotanyGeneticsMath.java`: Lógica pura **sin Bukkit** (100% testeable en JUnit 5) para cirugía, cruce, herencia, mutación y ascensos visuales.
* `BotanyMetadata.java`: Lectura/escritura de PDC (`ctm:weed_*`) y renderizado idempotente de lore + `CustomModelData` (`colors[0]`).
* `BotanyCropManager.java`: Ciclo de cultivo, validación de `breeder_uuid`, límite por nivel de `Agricultor`, partículas RGB y guardias anti-exploit.
* `BotanyConsumeManager.java`: Gestión de Viaje → Bajón, bloqueo de `MILK_BUCKET`, tolerancia y hooks en `BlockBreakEvent`, `EntityDeathEvent`, `PlayerFishEvent`, `EntityDamageEvent` y `ManaManager`.
* `BotanyGuiManager.java`: Interfaz de 2 pestañas integrada en `PhoneLayoutSpec` / `PhoneHomeView`.
* `WanderingTraderListener.java`: Inyección garantizada de `Semilla Silvestre`.

### 9.2. Claves PDC (`NamespacedKey("ctm", ...)`)
* `weed_positives` (String, ej. `"UNTOUCHABLE:2,XP_SURGE:1"`)
* `weed_negatives` (String, ej. `"FAST_POISON:2"` o `""`)
* `weed_edits` (Integer `0..3`)
* `weed_generation` (Integer)
* `weed_tint_rgb` (Integer RGB)
* `weed_breeder_uuid` (String UUID o vacío)
* `weed_breeder_name` (String nick)

### 9.3. Tablas SQLite en `DatabaseManager` (`ctm.db`)
* `botany_crops(world, x, y, z, breeder_uuid, planter_uuid, corrupted, genome_json, stage, planted_at, next_stage_at)`
* `botany_player_state(uuid, active_until, crash_until, tolerance_until, active_payload, crash_payload)`

### 9.4. Bloque `botany:` en `economy.yml` (recargable con `/ctm reload`)
```yaml
botany:
  enabled: true
  trader_emerald_cost: 14
  trader_max_uses: 2
  max_surgeries_per_seed: 3
  max_active_crops_cap: 12
  tolerance_seconds: 240
  growth_minutes:
    tier1: 12
    tier2: 25
    tier3: 45
  surgery_costs_soles:
    diamond: 150
    cobalt_titanium: 300
    netherite: 600
    tungsten_osmium: 1000
    iridium: 2500
  cross_costs_soles:
    none: 200
    diamond: 300
    cobalt_titanium: 500
    netherite: 800
    osmio: 1500
    iridium: 3000
  wild_mutation_chance: 0.05
```

---

## 10. Plan de Implementación Sugerido

* **Bloque 7A (Core + Tests):** `BotanyGenome`, `BotanyGeneticsMath`, `BotanyMetadata`, `BotanyColorPalette`, tablas en `DatabaseManager` y suite JUnit 5 (`BotanyGeneticsTest`).
* **Bloque 7B (Mundo + Consumo):** `WanderingTraderListener`, `BotanyCropManager` (cultivo, propiedad, límite por `Agricultor`, partículas RGB) y `BotanyConsumeManager` (10 positivos, 8 bajones, bloqueo de leche y tolerancia).
* **Bloque 7C (Celular + Assets):** `BotanyGuiManager` (Cirugía + Cruce en `/cel`), integración en `PhoneLayoutSpec`/`PhoneWikiView` y sprites de 2 capas + 3 bloques en CraftEngine.
* **Fase 2 (Opcional futuro):** *Licencia / Tomo de Cepa* (ítem caro con Iridio que permite a un socio plantar semillas firmadas por un cultivador específico o transferir la patente).