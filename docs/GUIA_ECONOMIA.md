# Guía Maestra de Economía — Chicha tu Minecraft (v3.0)

> **Moneda oficial:** Soles (`S/`) vía `VaultUnlocked` + `EssentialsX`.  
> **Economía 100% viva:** El **100% de los precios, topes, rangos, catálogos, pagos por material, anti-exploits y tarifas** viven en **`plugins/ChichaTuMinecraftCore/economy.yml`** y se recargan al instante con **`/ctm reload`** sin recompilar Java ni reiniciar Paper.

---

## Cómo aplicar cambios en producción (VPS o Local)

| Tipo de archivo | Cómo se aplica el cambio |
| :--- | :--- |
| **`economy.yml`** (`plugins/ChichaTuMinecraftCore/economy.yml`) | Editar el YAML y ejecutar **`/ctm reload`** (recarga instantánea en memoria). |
| **`whitelist.yml`** (`plugins/ChichaTuMinecraftCore/whitelist.yml`) | Usar `/ctm wl add|remove <nick>` o editar el YAML y ejecutar **`/ctm reload`**. |
| **`CustomFrames/config.yml`** | Editar el YAML y ejecutar **`/cuadro reload`**. |
| **Plugins de 3ros (`EssentialsX`)** | Editar su YAML y usar su comando de recarga (`/ess reload`) o `stop` limpio. |

> **Nota sobre sincronización:** La plantilla base vive en [`plugin-core/src/main/resources/economy.yml`](../plugin-core/src/main/resources/economy.yml) (sincronizada con `server-local/plugins/ChichaTuMinecraftCore/economy.yml`). Al empaquetar con `tools/package_prod.sh --sync`, el `economy.yml` vivo del VPS no se sobrescribe automáticamente para proteger ajustes en caliente.

---

## 1. Mapa Completo de `economy.yml` (`ChichaTuMinecraftCore`)

### A) Tienda Oficial (`/tienda`) y Venta Diaria (`/vender`)
Sección `shop:` en `economy.yml`:

| Clave YAML | Valor vigente | Qué controla |
| :--- | :---: | :--- |
| `shop.confirm_threshold` | `15000.0 S/` | Pide confirmación modal antes de compras grandes (`/tienda`, `/parcelas`, `/rangos`) |
| `shop.sell_daily_cap` | `5000.0 S/` | Tope personal diario de ingresos en `/vender` (reinicio 6:00 AM PET) |
| `shop.dynamic_step_items` | `320` (`5 stacks`) | Volumen global vendido en el día para aplicar un escalón de caída |
| `shop.dynamic_drop_per_step` | `0.05` (`-5%`) | Caída porcentual por cada escalón global vendido |
| `shop.dynamic_floor` | `0.40` (`40%`) | Piso mínimo del precio dinámico en `/vender` (con recuperación del **`25%` cada `24h`**) |
| `shop.decoratives` | 10 ítems (`500`–`2,500 S/`) | 8 muebles peruanos 3D + Penicilina (`2,000 S/`) + Protección (`500 S/`) |
| `shop.construction` | 15 ítems (`120`–`400 S/` ×16) | 8 bloques peruanos custom + 7 bloques estéticos Vanilla (**solo compra, sin ítems de granjas**) |
| `shop.sellables` | 20 materiales (`0.5`–`6.0 S/` c/u) | Catálogo de recursos básicos aceptados en `/vender` |

### B) Trabajos (`/jobs`) y Oficios Clandestinos (`/choro`, `/asesino`, `/bounty`)
Secciones `jobs:` y `clandestine:` en `economy.yml`:

| Clave YAML | Valor vigente | Qué controla |
| :--- | :---: | :--- |
| `jobs.base_daily_cap` | `6000.0 S/` | Tope diario base de ingresos por `/jobs` |
| `jobs.cap_per_level` | `100.0 S/` | Bono al tope diario por cada nivel acumulado de oficio |
| `jobs.max_daily_cap` | `12000.0 S/` | Techo máximo diario personal en `/jobs` |
| `jobs.level_cost_multiplier` | `550.0 S/` | Costo de ascenso de nivel en oficios base (`550 × siguienteNivel`) |
| `jobs.spawner_pay_ratio` | `0.15` (`15%`) | Pago reducido para mobs de spawner o granjas por densidad |
| `jobs.unlock_costs.*` (base) | `600`–`1,200 S/` | `fisher: 600` · `woodcutter/farmer: 800` · `miner/explorer: 1000` · `hunter: 1200` |
| `jobs.unlock_costs.*` (clandestinos) | `3,500` / `6,500 S/` | `choro: 3500.0` (req: 3 jobs base Nv.3) · `asesino: 6500.0` (req: Choro Nv.2) |
| `jobs.anti_exploit.*` | Silk/Bonemeal `true` · Grinder `12 kills/60s/6m` · Pesca `10` | Protecciones anti-exploit de `Minero` (Toque de Seda y pistones), `Agricultor` (polvo de hueso), `Cazador` (densidad → 15%) y `Pescador` (anti-AFK) |
| `jobs.payouts.miner.*` | `stone_common: 0.0` · Menas `3.0`–`45.0 S/` | `cuarzo: 3`, `carbón/cobre: 4`, `oro nether: 5`, `hierro/redstone/lapis: 7`, `oro: 10`, `diamante/esmeralda: 20`, `debris: 35`, `cobalto: 18`, `titanio: 24`, `tungsteno: 28`, `osmio: 36`, `iridio: 45` |
| `jobs.payouts.woodcutter.log` | `3.0 S/` | Pago base por tronco/tallo natural (`+1` acción; 80 acciones/tier) |
| `jobs.payouts.farmer.*` | `crop: 2.5` · `nether_wart: 2.0 S/` | Pago base por cultivo maduro (`+1` acción; 80 acciones/tier) |
| `jobs.payouts.hunter.*` | Común `8` · Grinder `4` · Élite `14` · Rinconada `28` · Mini `60` · Jefe `120 S/` | Pagos base por baja según categoría de mob |
| `jobs.payouts.fisher.catch` | `18.0 S/` | Pago base por captura válida (`+1` acción; 25 acciones/tier) |
| `jobs.payouts.explorer.loot_chest` | `65.0 S/` | Pago base por contenedor con LootTable virgen |
| `clandestine.level_cost_multiplier` | `1200.0 S/` | Multiplicador de ascenso para niveles de `Choro` y `Asesino` |
| `clandestine.choro.*` | `1%–3%` (`10`–`500 S/`), CD `900–1200s` | Porcentaje, límites en Soles y cooldown aleatorio (`15–20 min`) de robo |
| `clandestine.asesino.*` | `min_bounty_soles: 4000.0` · `refund: 0.90` | Recompensa mínima en `/bounty` y ratio de reembolso (`90%`) al expirar |

#### Perks Pasivos por Nivel de Job (`JobPerksManager`)

| Job | Atributo / Efecto pasivo | Escalado por nivel |
| :--- | :--- | :--- |
| **Minero** (`miner`) | `Attribute.BLOCK_BREAK_SPEED` en menas, piedra y escombros ancestrales | `+1.5%` por cada nivel sobre Nv. 1 |
| **Leñador** (`woodcutter`) | `Attribute.BLOCK_BREAK_SPEED` en troncos y tallos naturales | `+1.5%` por cada nivel sobre Nv. 1 |
| **Cazador** (`hunter`) | Bono de daño cuerpo a cuerpo estrictamente PvE contra `Monster` | `+1.0%` por nivel |
| **Agricultor** (`farmer`) | Probabilidad de drop extra al cosechar cultivos maduros | `+2.0%` por nivel |
| **Explorador** (`explorer`) | `Attribute.MOVEMENT_SPEED` | `+1.0%` por cada nivel sobre Nv. 1 |
| **Pescador** (`fisher`) | `Attribute.LUCK` | `+1` (Nv. 4–6) · `+2` (Nv. 7–9) · `+3` (Nv. 10) |

### C) Rangos Nobiliarios (`/rangos`)
Sección `ranks:` en `economy.yml`:

| Rango | Andina / Virreinal | Costo (`ranks.costs.*`) | Requisito personal + Beneficios clave |
| :---: | :--- | :---: | :--- |
| **N1** | Chasqui / Hidalgo | `5000.0 S/` | Sin candado · 2 homes · 3 órdenes `/mercado` · 2 parcelas · 2 cuadros · `/hat` |
| **N2** | Sinchi / Conde | `15000.0 S/` | 16 Cobalto/Titanio minados · 3 homes · 4 órdenes `/mercado` · 3 parcelas · 3 cuadros · `-10%` Pase Minero |
| **N3** | Curaca / Conquistador | `40000.0 S/` | 1 Jefe derrotado · 5 homes · 5 órdenes `/mercado` · 4 parcelas · 4 cuadros · **Monturas** · `/workbench` |
| **N4** | Apu / Duque | `100000.0 S/` | El Muki + El Tunche · 7 homes · 6 órdenes `/mercado` · 5 parcelas · 5 cuadros · Cofre Ender gratis · `+10` Maná |
| **N5** | Inca / Virrey | `250000.0 S/` | Los 3 Jefes Mayores · 10 homes · 7 órdenes `/mercado` · 6 parcelas · 6 cuadros · **`/tumba tp`** · Pase Minero gratis |

### D) Parcelas (`/parcelas`) y Monturas (`/cel monturas`)
Secciones `claims:` y `mounts:` en `economy.yml`:

| Elemento | Clave YAML | Precio | Requisitos |
| :--- | :--- | :---: | :--- |
| **Hito de Piedra (`10×10`)** | `claims.claim_10` | `3500.0 S/` | Rango N0+ |
| **Apacheta de Cobalto (`25×25`)** | `claims.claim_25` | `18000.0 S/` | Rango N1+ |
| **Monolito de Osmio (`50×50`)** | `claims.claim_50` + `claim_50_osmium_cost` | `75000.0 S/` + `4` Osmio | Rango N3+ |
| **Llama de Guerra** (`llama`) | `mounts.llama.price` / `min_rank` | `25000.0 S/` | Rango N3+ |
| **Cóndor Andino** (`condor`) | `mounts.condor.price` / `min_rank` | `45000.0 S/` | Rango N3+ |

### E) Celular — Ender Drive, Cofre de Ender, Mercado y Servicios
Secciones `ender_drive:`, `market:` y `services:` en `economy.yml`:

| Concepto | Clave YAML | Valor vigente |
| :--- | :--- | :---: |
| Viaje a Las Cucardas (1ra vez / repetido) | `ender_drive.cucardas_first_visit` / `cucardas_repeat` | `500.0 S/` · `200.0 S/` |
| Viaje en el mismo mundo | `same_world_base` + dist × `same_world_per_block` (máx. `same_world_max`) | `15 + d × 0.12` (tope `250.0 S/`) |
| Viaje entre dimensiones | `ender_drive.cross_world` | `250.0 S/` |
| Cofre de Ender remoto | `ender_drive.ender_chest_fee` / `ender_chest_free_rank` | `250.0 S/` (gratis desde N4) |
| Impuesto Mercado P2P (`/mercado`) | `market.base_tax_rate` / `luxury_tax_rate` (`>= 25,000 S/`) | `8%` base · `12%` lujo |
| Rango de precios y expiración `/mercado` | `market.max_price_soles` / `expire_hours` | `0.01 – 1,500,000.0 S/` (precio total por lote) · `72h` |
| Cupo unificado `SELL + BUY` y candado raro | `market.base_max_orders` / `extra_orders_per_rank` / `min_rank_for_rare_orders` | `2 + Rango` (`2..7`) · Rango `N1+` |
| Pase Minero diario (La Rinconada) | `services.rinconada_mining_pass` | `1500.0 S/` *(N2+: `-10%`, N5: gratis)* |
| Servicio en Las Cucardas | `services.cucardas_service_cost` (`heart` / `venereal`) | `1000.0 S/` (`10%` +0.5 ♥ / `10%` venérea) |
| Teletransporte a Lápida (`/tumba tp`) | `services.grave_tp_cost` (`min_cost`, `cooldown_minutes`) | `20000.0 S/` (mín. `15000.0 S/`, CD `30m`) |

---

## 2. Otros Plugins con Configuración Económica Propia

- **`CustomFrames` (`plugins/CustomFrames/config.yml` → `/cuadro reload`):** `500.0 S/` por bloque de imagen estática, `1200.0 S/` por bloque de GIF animado, `50%` de reembolso al retirar y límite base `1 + Rango` vía LuckPerms (`customframes.limit.<N>`).
- **`EssentialsX` (`plugins/Essentials/config.yml` → `/ess reload`):** proveedor de cuentas `Vault` (`starting-balance: 0`).

> **Nota:** `QuickShop-Hikari` y `zAuctionHouse` (`/ah`) fueron **retirados**. El comercio entre jugadores vive unificado en **`/mercado`** (precio total fijo por lote, editar precio, retirar seguro, **ofertas privadas** `/mercado vender <precio_total> [jugador]` y encargos `BUY` con *escrow* vía `/mercado encargos` / `/mercado encargar <item_id> <cantidad> <precio_total>`, impuesto `8%/12%`), gestionado por `ChichaTuMinecraftCore` vía `economy.yml` (sección `market:`).

---

## 3. Fases 5–7 y La Tinka Chicha: Forja RPG, Ruleta, Gran Recompensa y Cosméticos Híbridos

- **Herrero y Forja RPG (`/forja`, `/recetas`):** Se desbloquea con **2 Jobs base en Nv. 3**. La **Reforja** cuesta el **`40%`** de los materiales originales y preserva todos los encantamientos (incluyendo **`+1`**).
- **La Tinka Chicha (`/tinka`):** Pozo comunitario semanal (Sábados `21:00` PET) alimentado por Ender Drive (`100%`), impuestos de `/mercado` (`50%`) y servicios (`25%`), con boletos extra (`tinka:` en `economy.yml`).
- **Ruleta / Pozo Diario (`/ruleta`):** Apuestas `12:00–21:30` y sorteo `22:00` (`America/Lima`), mínimo `2` participantes y **`S/ 500`** (con premio base diario), probabilidad proporcional, **`5%` de comisión** y premio de **Libros Sobrecargados (`+1`)**.
- **Mobs Gran Recompensa:** Otorgan pago directo en **`S/`** al derrotarlos (con brillo dorado, evasión y refuerzos).
- **Cosméticos de Partículas:** Compra híbrida en **`S/` + Rango N1–N5** desde el Celular, con respeto de sigilo y `/particulas` anti-lag.
