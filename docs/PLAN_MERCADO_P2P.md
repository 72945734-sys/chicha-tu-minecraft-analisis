# Plan de Diseño — App Unificada `/mercado` P2P (Ventas + Encargos en el Celular)

> **Estado:** **Fases 0, 1 y 2 IMPLEMENTADAS** (`MarketRepository`, `MarketCatalogIndex`, `MarketManager`, `MarketGuiManager` y comando `/mercado` completo con tests unitarios y de concurrencia anti-dupe en verde).  
> **Nota:** `QuickShop-Hikari` y `zAuctionHouse` fueron retirados en Fase 0; `/mercado` opera como única vía de comercio P2P en el Celular Chicha (`ctm:gui_cel_app`).

---

## 1. Decisiones de Diseño

1. **App 100% Unificada en el Celular Chicha (`/mercado`):**
   - Tanto **Ventas directas (`SELL`)** como **Encargos pagados en custodia (`BUY` / "¡Busco y Pago!")** vivirán dentro de una misma App nativa del **Celular Chicha** (`ctm:gui_cel_app`, `0` texturas nuevas, sin recargar Resource Pack).
   - Conectada con **Crepy Bank** (recibos), **Whasacarft** (notificaciones automáticas) y **`/recompensas`** (buzón con reclamo parcial seguro sin tirar ítems al suelo aunque el comprador esté desconectado).
2. **Encargos (`BUY`) Abiertos a Todo Ítem Obtenible en Survival (Vanilla + `ctm:`):**
   - En lugar de un catálogo cerrado, los jugadores pueden encargar **cualquier ítem obtenible en Survival** (~`1,450` ítems entre Vanilla y `CraftEngine`), desde tierra, piedra o madera hasta armaduras, herramientas y materiales `ctm:`, filtrados mediante una **blacklist de 4 capas**.
   - **Entregas Parciales:** varios jugadores pueden completar por partes un encargo grande (ej. entregar `10` de `1,728` bloques de piedra o troncos y cobrar al instante).
3. **Validación Estricta `ctm:` vs Vanilla y Metadatos:**
   - Identificación por `CraftEngineItems.getCustomItemId(item)` (inmune a yunques) y `PersistentDataContainer` vacío para ítems vanilla.
   - En `BUY`, armas/herramientas/armaduras exigen **durabilidad al 100%**, **0 encantamientos** y **sin renombrado de yunque**; Shulker Boxes y Sacos deben estar **100% vacíos**; libros encantados, pociones, flechas con efecto y cohetes se comercian únicamente en **`SELL`** (donde se serializa el `ItemStack` exacto).
4. **Impuestos Progresivos, Límites Anti-Spam y Anti-Mochila:**
   - **Impuesto:** **`8%` base** y **`12%` de impuesto de lujo** si el total original de la orden (`qty_total × unit_price`) es `>= 25,000 S/` (evaluado y fijado al crear la orden para evitar fraccionamiento). **El impuesto se descuenta automáticamente del pago que recibe el vendedor (en `SELL`) o el entregador (en `BUY`)**; el comprador paga el total bruto.
   - **Límites:** `2 + Rango` órdenes activas (`2` en Viajero N0 … `7` en Rango N5), cantidad máxima `27 × maxStackSize` (`1,728` si apila a 64; `432` si apila a 16; `1` si no apila, salvo Shulker vacía/Tótem = `4`), precio mínimo **`250.0 S/`** y máximo **`1,500,000.0 S/`** (`min_price_soles` / `max_price_soles` en `economy.yml`).
   - **Candados:** **Bloqueado en combate PvP (`15s`) y en La Rinconada fuera de la Cúpula Blanca** (evita usar `/mercado` como mochila infinita en cuevas); **Rango mínimo N1 (`Chasqui/Hidalgo`)** para publicar o encargar equipo T2–T3, drops de Jefes, Netherita, Élitros y Tótems.
   - **Expiración (`72h`) y Cancelación:** expira a las `72h` reembolsando el **`100%`** del `escrow_soles` restante; cancelar manualmente antes de **`30 min`** retiene **`2%` (mín. `5 S/`)**.

---

## 1.5 Estado de Implementación por Fases

- [x] **Fase 0 — Retiro de plugins legados y configuración viva:** desinstalación de `QuickShop-Hikari` y `zAuctionHouse`, sección `market.*` en `economy.yml` (`EconomyConfig.java`) y acceso unificado desde el Celular Chicha.
- [x] **Fase 1 — Ventas directas (`SELL`):** listado de ítems a precio fijo con serialización segura (`item_bytes_b64`), búsqueda en RAM (`MarketCatalogIndex`), cobro de impuesto `8%/12%` descontado al vendedor, acreditación vía `/recompensas` + `offline_payouts` y vistas `Ventas` / `Mis Ventas` en `MarketGuiManager.java`.
- [x] **Fase 2 — Encargos asíncronos (`BUY`):** órdenes de compra con *escrow* (`escrow_soles`), validación estricta de pureza, entregas parciales atómicas sin fuga de centavos (`applyPartialDeliveryAtomic`), contador unificado `SELL + BUY` contra `RankManager.marketOrders`, expiración `72h` / cancelación con reembolso del *escrow* restante, UI completa (`Encargos`, `Entrega rápida`, `Nuevo Encargo`, `Mis Encargos`) y subcomandos CLI (`/mercado encargos`, `/mercado misencargos`, `/mercado encargar <item_id> <cantidad> <precio_total>`) con *tab-completion*.
- [ ] **Pendiente (post-Fase 2) — Subastas Oficiales del Servidor:** las subastas del servidor (sábados `21:00 PET`, lotes exclusivos como `ctm:iridium_ingot` o `ctm:smithing_template_andino`) se re-implementarán **después de la Fase 2**, **sin pujas (*bidding*) por ahora**. No forman parte del alcance de `SELL`/`BUY`.

### Arquitectura de UI Obligatoria

Toda la interfaz gráfica del mercado vivirá en una clase nueva e independiente **`MarketGuiManager.java`** (`plugin-core/src/main/java/com/elfr8d/chichatuminecraft/ui/MarketGuiManager.java`), respetando estrictamente [`UI_UX_RULES.md`](UI_UX_RULES.md) y [`specs/06_HUD_Y_MENUS.md`](specs/06_HUD_Y_MENUS.md). En **`PhoneGuiManager.java`** y **`GuiManager.java`** **solo** se añadirá el botón de acceso a `/mercado`; ningún menú del mercado se definirá fuera de `MarketGuiManager`.

---

## 2. UX de Selección entre +1,400 Ítems e Impacto en RAM/TPS

### Flujo UX Híbrido (Paper `26.3` + [`UI_UX_RULES.md`](UI_UX_RULES.md) ≤ 3 pasos)
En Paper `26.3`, `DialogInput.singleOption` renderiza un botón cíclico lineal (inviable para 1,400 ítems), pero `DialogBody.item(ItemStack)` permite mostrar el **ícono real 2D/3D con su tooltip nativo** dentro de cualquier formulario. Por eso el selector ofrece **3 entradas rápidas** que desembocan en **un único Dialog final** (`DialogBody.item(stack)` + `Cantidad` + `Precio unitario S/`):
1. **🔍 Buscador por texto (`DialogInput.text` en Español/Inglés):** `1` coincidencia exacta abre directo el formulario; múltiples coincidencias abren la grilla visual paginada (`27` por página) en `ctm:gui_cel_app`.
2. **🗂 Explorador por 6 Categorías + "Ítem en mi mano":** `Custom CTM`, `Bloques/Tierra`, `Minerales/Drops`, `Equipo/Útiles`, `Comida/Agro`, `Redstone/Varios` + botón rápido **"✋ Encargar más del ítem en mi mano"**.
3. **⌨ Atajo CLI con Tab-Complete:** `/mercado encargar <item_id> <cantidad> <precio_total>` (además de `/mercado encargos` y `/mercado misencargos`).

### Impacto en Memoria y TPS (`MarketCatalogIndex`)
- **Volumen:** ~1,375 `Material` vanilla válidos + ~75 ítems obtenibles de `CraftEngineItems.loadedItems()` ≈ **`~1,450` entradas inmutables**.
- **RAM:** ~400 bytes/entrada → **`~580 KB` totales en Heap** (`< 0.01%` de la JVM).
- **TPS:** Se construye **1 sola vez** al arrancar (`runTaskLater(..., 40L)` tras cargar CraftEngine, y en `/ctm reload`) en `~10–15 ms`; cada búsqueda tarda **`< 0.08 ms`** con **`0` consultas a SQLite**.

---

## 3. Blacklist de 4 Capas para Encargos (`BUY`)

1. **Capa 1 — Registry técnico:** `!mat.isItem() || mat.isAir() || mat.isLegacy()`, sufijo `*_SPAWN_EGG`.
2. **Capa 2 — Creativo / Inobtenibles / Sub-variantes ambiguas:**
   - *Admin/Técnicos:* `BEDROCK`, `BARRIER`, `LIGHT`, `COMMAND_BLOCK*`, `STRUCTURE_BLOCK`, `STRUCTURE_VOID`, `JIGSAW`, `DEBUG_STICK`, `KNOWLEDGE_BOOK`, `TEST_BLOCK`, `TEST_INSTANCE_BLOCK`.
   - *Inobtenibles:* `SPAWNER`, `TRIAL_SPAWNER`, `VAULT`, `REINFORCED_DEEPSLATE`, `BUDDING_AMETHYST`, `END_PORTAL_FRAME`, `CHORUS_PLANT`, `FARMLAND`, `DIRT_PATH`, `INFESTED_*`, `PETRIFIED_OAK_SLAB`, `FROGSPAWN`, `PLAYER_HEAD`.
   - *Excluidos de `BUY` por ambigüedad (permitidos en `SELL`):* `FILLED_MAP`, `WRITTEN_BOOK`, `ENCHANTED_BOOK`, `POTION`, `SPLASH_POTION`, `LINGERING_POTION`, `TIPPED_ARROW`, `FIREWORK_ROCKET`, `FIREWORK_STAR`, `OMINOUS_BOTTLE`, `SUSPICIOUS_STEW`.
3. **Capa 3 — Ítems internos y cosméticos `ctm:`:** `ctm:icon_*`, `ctm:app_*`, `ctm:hat_*`, `ctm:helm3d_*`, `ctm:celular`, `ctm:guia_del_servidor`, `ctm:pase_minero`.
4. **Capa 4 — Lista negra viva en `economy.yml`:** `market.blacklist: []` recargable con `/ctm reload`.

---

## 4. Arquitectura Técnica de Implementación

### Módulo 1 — Esquema SQLite y Blindaje de `/recompensas` (`DatabaseManager.java`)
- **`market_orders` *(con índice `idx_market_active(order_type, expires_at)`)*:**
  - `id INTEGER PRIMARY KEY AUTOINCREMENT`
  - `order_type TEXT NOT NULL` (`'SELL'` | `'BUY'`)
  - `owner_uuid TEXT NOT NULL`, `owner_name TEXT NOT NULL`
  - `item_id TEXT NOT NULL`, `category TEXT NOT NULL` (`'CTM'` | `'BLOCKS'` | `'ORES'` | `'GEAR'` | `'FOOD'` | `'MISC'`)
  - `item_bytes_b64 TEXT NOT NULL DEFAULT ''` *(usado en `SELL` para preservar encantamientos/metadata exacta)*
  - `qty_total INTEGER NOT NULL`, `qty_remaining INTEGER NOT NULL`
  - `unit_price REAL NOT NULL`, `escrow_soles REAL NOT NULL DEFAULT 0.0`
  - `tax_rate REAL NOT NULL DEFAULT 0.08` *(fijado al crear según `qty_total * unit_price`)*
  - `created_at INTEGER NOT NULL`, `expires_at INTEGER NOT NULL`
- **`offline_payouts`:**
  - `id INTEGER PRIMARY KEY AUTOINCREMENT`, `uuid TEXT NOT NULL`, `amount REAL NOT NULL`, `reason TEXT NOT NULL`, `created_at INTEGER NOT NULL`
  - Se acredita automáticamente en `PlayerJoinEvent` si el jugador vendió o recibió un reembolso estando desconectado.
- **Actualización crítica en `pending_rewards` (soporte para pedidos masivos de 10–27 stacks):**
  - Migración idempotente: `ALTER TABLE pending_rewards ADD COLUMN item_bytes_b64 TEXT NOT NULL DEFAULT '';`.
  - **Stacking en BD (`addOrMergePendingReward`):** acumular entregas parciales del mismo `(uuid, source, item_id)` cuando `item_bytes_b64 = ''`.
  - **Reclamo parcial atómico (0 ítems al suelo):** corregir el truncamiento a `64` en `ItemUtil.buildItem` y evitar `giveOrDrop` al suelo en `/recompensas`. Calcular el espacio libre real en `getStorageContents()`, ejecutar primero `DELETE`/`UPDATE` atómico (`claimPendingRewardAmount` validando `rows == 1`) y entregar por lotes `<= maxStackSize`, dejando el resto guardado si el inventario se llena. Añadir paginación estándar (`Slots 45/48/49/53`).
- **Marcadores de Clan en `phone_waypoints`:**
  - Columnas `scope TEXT NOT NULL DEFAULT 'PERSONAL'` y `clan_name TEXT NOT NULL DEFAULT ''` para compartir ubicaciones con `BetterTeams` en *Ubicatepe*.

### Módulo 2 — Clases y Archivos a Crear / Modificar
- **`[NUEVO]`** `plugin-core/src/main/java/com/elfr8d/chichatuminecraft/economy/MarketCatalogIndex.java` — Índice en RAM (~580 KB), búsqueda ES/EN, blacklist de 4 capas y validador `matchesBuyOrder(...)`.
- **`[NUEVO]`** `plugin-core/src/main/java/com/elfr8d/chichatuminecraft/economy/MarketManager.java` — Escrow, entregas parciales/totales, `tax_rate`, expiración 72h, bloqueo PvP/La Rinconada e integración con Crepy Bank, Whasacarft y `/recompensas`.
- **`[NUEVO]`** `plugin-core/src/main/java/com/elfr8d/chichatuminecraft/ui/MarketGuiManager.java` — **Toda la UI del mercado** (listado, formulario de orden, seguimiento de entregas, reclamo), cumpliendo `UI_UX_RULES.md`; `PhoneGuiManager`/`GuiManager` solo exponen el botón de acceso.
- **`[MODIFICAR]`** `DatabaseManager.java`, `ItemUtil.java`, `GuiManager.java` (`/recompensas` paginado y reclamo parcial seguro), `PhoneGuiManager.java`, `PhoneDialogFactory.java`, `EconomyConfig.java`, `economy.yml` (sección `market.*`), `ChichaTuMinecraftCore.java` y `plugin.yml`.

### Riesgos a Vigilar en la Implementación
1. **Orden de carga con `CraftEngine`:** construir `MarketCatalogIndex` con `runTaskLater(..., 40L)` y reconstruirlo en `/ctm reload` para asegurar que `CraftEngineItems.loadedItems()` ya esté poblado.
2. **Reemplazo de `zAuctionHouse` (`/ah`) y `QuickShop-Hikari`:** ambos plugins fueron **retirados** del servidor; `/mercado` queda como **única** vía de comercio P2P (impuesto `8%/12%`). El botón del Celular apuntará directamente a `/mercado`.
