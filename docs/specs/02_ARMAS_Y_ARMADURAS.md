# Especificación 02 — Sets de Armadura por Clase y Armas Elementales

> **Versión:** v2.1 (Auditada) · **Principio rector de balance:** *"Sidegrades especializados alrededor de Netherita + 1 Tier Reliquia moderado (sin romper el juego)"*.  
> Ningún arma ni set hace *instakill* ni vuelve inmortal al jugador. Todas las pasivas y efectos elementales tienen **cooldown interno** y en PvP las habilidades mágicas aplican un **factor de escala del 65%**.

---

## 1. Tabla Comparativa de Armaduras (Referencia vs Vanilla)

| Set / Clase | Tier | Material Principal | Armadura Total | Dureza (`Toughness`) | Empuje (`KB Res`) | Modificador Pasivo de Atributos | Bono 2 Piezas | Bono 4 Piezas (Set Completo) | Contrapeso de Balance |
| :--- | :---: | :--- | :---: | :---: | :---: | :--- | :--- | :--- | :--- |
| *Diamante (Ref.)* | *T0* | *Diamante* | *20* | *8* | *0.0* | *—* | *—* | *—* | *Base vanilla* |
| *Netherita (Ref.)* | *T0* | *Netherita* | *20* | *12* | *0.4* | *—* | *—* | *—* | *Base vanilla* |
| **Set Ligero de Titanio** | **T2** | `ctm:titanium_ingot` + `ctm:tunche_whistling_soul` (pechera) | **18** | **10** | **0.1** | **+12% Vel. Movimiento** · **+8% Vel. Ataque** | +5% probabilidad de golpe crítico (+25% daño) | **Paso del Tunche:** Al esquivar/correr tras golpear, ganas +10% velocidad 2s y 12% probabilidad de evadir 40% del daño de proyectiles (`CD 6s`) | Menos armadura y dureza que Netherita |
| **Set Pesado de Tungsteno** | **T2** | `ctm:tungsten_ingot` + `ctm:muki_osmium_heart` (pechera) | **22** | **14** | **0.6** | **+4 HP (+2 corazones vía `AttributeModifier`)** · **-6% Vel. Movimiento** | Inmunidad a empuje de explosiones menores y -15% daño de fuego | **Baluarte Andino:** Al bajar de 40% HP recibes un escudo de `4 HP` (Absorción II, 6s) y reduces 20% el daño de *slam* de jefes (`CD 25s`) | Más lento (-6% velocidad) y no otorga Maná extra |
| **Set Mágico de Cobalto** | **T2** | `ctm:cobalt_ingot` + `ctm:osmium_ingot` (pechera) | **18** | **10** | **0.2** | **+40 Maná Máx. (140)** · **+2 Maná/s regen** | -15% costo de Maná en habilidades de armas | **Resonancia Arcana:** Tus habilidades elementales tienen -15% cooldown y un 20% de probabilidad de recuperar 10 de Maná al impactar (`CD 5s`) | Defensa similar a Diamante reforzado; frágil cuerpo a cuerpo |
| **Set Reliquia de Iridio/Platino** *(Conserva clase Ligera, Pesada o Mágica)* | **T3** | `ctm:iridium_ingot` + `ctm:amaru_scale` + `ctm:smithing_template_andino` + pieza T2 | **+1** sobre su variante T2 | **+2** sobre su variante T2 | **+0.1** sobre su variante T2 | Mantiene la identidad de su clase T2 + **Inmunidad pasiva al Soroche** en La Rinconada | Mejora en +25% la pasiva de 2 piezas de su clase | **Aura del Sol y la Ceniza:** Partículas sutiles al entrar en combate + **+8% resistencia al daño de Jefes Mayores** + mantiene el bono de 4 piezas de su clase mejorado | Máximo +10%–12% sobre T2/Netherita; requiere jefes naturales + Iridio |

### 1.1 Registro Explícito de los 16 IDs de Armadura y Recetas Balanceadas (5–10 amigos)

> **Calibrado para grupo pequeño (5–10 jugadores):** Solo la **pechera** pide un núcleo de Jefe Mayor, evitando tener que farmear 4–12 kills del mismo jefe para armar un solo set.

| Set | IDs Explícitos de las 4 Piezas | Receta Casco / Pantalones / Botas | Receta Pechera (Pieza Clave) |
| :--- | :--- | :--- | :--- |
| **Ligero de Titanio (T2)** | `ctm:titanium_helmet`, `ctm:titanium_chestplate`, `ctm:titanium_leggings`, `ctm:titanium_boots` | Patrón vanilla de armadura con `ctm:titanium_ingot` (`5 / 7 / 4`) | `7 ctm:titanium_ingot` + `1 ctm:tunche_whistling_soul` (centro) |
| **Pesado de Tungsteno (T2)** | `ctm:tungsten_helmet`, `ctm:tungsten_chestplate`, `ctm:tungsten_leggings`, `ctm:tungsten_boots` | Patrón vanilla de armadura con `ctm:tungsten_ingot` (`5 / 7 / 4`) | `7 ctm:tungsten_ingot` + `1 ctm:muki_osmium_heart` (centro) |
| **Mágico de Cobalto (T2)** | `ctm:cobalt_helmet`, `ctm:cobalt_chestplate`, `ctm:cobalt_leggings`, `ctm:cobalt_boots` | Patrón vanilla de armadura con `ctm:cobalt_ingot` (`5 / 7 / 4`) | `6 ctm:cobalt_ingot` + `2 ctm:osmium_ingot` (columna central) |
| **Reliquia de Iridio (T3)** | `ctm:iridium_helmet`, `ctm:iridium_chestplate`, `ctm:iridium_leggings`, `ctm:iridium_boots` *(guardan variante `light` / `heavy` / `magic` en PDC `ctm:armor_class`)* | **Mesa de Herrería (`smithing_transform`):** `ctm:smithing_template_andino` + Pieza T2 + `1 ctm:iridium_ingot` *(preserva encantamientos)* | **Mesa de Herrería (`smithing_transform`):** `ctm:smithing_template_andino` + Pechera T2 + `1 ctm:amaru_scale` *(preserva encantamientos)* |

> **Coherencia con el Juego:**
> - Puedes mezclar 2 piezas de una clase + 2 de otra para builds híbridas (ej. 2 Titanio + 2 Cobalto = velocidad + menor costo de Maná).
> - El **Tier 3 Reliquia** usa recetas nativas de 3 ranuras en **Mesa de Herrería** (Plantilla + Pieza T2 + Adición), **preservando todos tus encantamientos vanilla** y costando en total `3 ctm:iridium_ingot` + `1 ctm:amaru_scale` + `4 ctm:smithing_template_andino` (duplicables con diamantes y obsidiana).

---

## 2. Armas Elementales y Tipos de Arma (CraftEngine + `ChichaTuMinecraftCore`)

Todas las armas usan modelos 3D propios en el Resource Pack `ctm:` de CraftEngine, sonidos `.ogg` mono únicos por acción y estadísticas calibradas contra la Espada de Netherita (`8.0 daño`, `1.6 vel. ataque` → `12.8 DPS` base):

### 2.1 Espadas Elementales (Versátiles — Combate directo)

| Arma (`ID`) | Tier | Daño / Vel. | Elemento | Pasiva (al golpear) | Habilidad Activa (`Shift + Clic Der.`) | Costo Maná / CD | Crafteo / Requisitos |
| :--- | :---: | :---: | :---: | :--- | :--- | :---: | :--- |
| **Espada de Fuego Andino** (`ctm:solar_blade`) | T2 | `8.5` / `1.6` | **Fuego** | `25%` prob. de infligir quemadura intensa (`3s`, +2 daño extra a mobs helados de La Rinconada; `CD 4s`) | **Arco Solar:** Lanza un abanico corto de llamas (`7m`, `6 HP` daño, prende fuego `3s`, `65%` en PvP) | `25 Maná` / `7s` | `2 ctm:tungsten_ingot` + `1 ctm:osmium_ingot` + `2 Polvo de Blaze` + `1 ctm:sulfur_catalyst` (Supay de Azufre) |
| **Espada de Escarcha Glaciar** (`ctm:frost_blade`) | T2 | `8.2` / `1.65` | **Hielo** | `25%` prob. de aplicar `Slowness II` (`2.5s`) + efecto visual de escarcha (`CD 5s`) | **Estaca de Hielo:** Proyectil rápido (`10m`) que hace `6.5 HP` y congela movilidad `Slowness III` (`2s`) | `25 Maná` / `8s` | `2 ctm:titanium_ingot` + `1 ctm:osmium_ingot` + `2 Hielo Azul` + `1 ctm:tunche_whistling_soul` (El Tunche) |
| **Hoja Reliquia de Inti** (`ctm:inti_relic_sword`) | **T3** | `9.2` / `1.65` | **Fuego / Rayo** | `30%` prob. de descarga solar (+3 daño verdadero a mobs, +1.5 en PvP; `CD 5s`) | **Juicio del Inti:** Tajo de energía dorado-cian (`12m`, `9.5 HP` PvE / `6.0 HP` PvP) + destello de rayo cosmético | `35 Maná` / `9s` | Espada T2 (`ctm:solar_blade` o `ctm:frost_blade`) + `2 ctm:iridium_ingot` + `1 ctm:amaru_scale` + `1 ctm:smithing_template_andino` |

### 2.2 Guadañas (Especialidad de Clase Ligera — Alcance y Barrido)

| Arma (`ID`) | Tier | Daño / Vel. | Elemento | Pasiva (al golpear) | Habilidad Activa (`Shift + Clic Der.`) | Costo Maná / CD | Crafteo / Requisitos |
| :--- | :---: | :---: | :---: | :--- | :--- | :---: | :--- |
| **Guadaña de Titanio** (`ctm:titanium_scythe`) | T2 | `7.8` / `1.8` | **Viento / Sangrado** | Barrido amplio (`+0.5m` alcance de tajo) + `20%` prob. de sangrado suave (`1 HP/s` × `3s`, `CD 6s`) | **Corte Ciclónico:** Giro en `360°` (`3.5m` radio) haciendo `6 HP` + empuje leve a enemigos alrededor | `25 Maná` / `8s` | `3 ctm:titanium_ingot` + `1 ctm:osmium_ingot` + `2 Varas de Brisa / Palos` |
| **Guadaña del Tunche** (`ctm:tunche_scythe`) | **T3** | `8.8` / `1.85` | **Hielo / Espectro** | Al golpear por la espalda o en crítico aplica `Slowness II` (`2s`) + sonido de silbido tenue (`CD 5s`) | **Paso Espectral:** Impulso rápido hacia adelante (`6m`) atravesando enemigos, causando `8 HP` (PvE) / `5 HP` (PvP) y partículas de niebla | `35 Maná` / `10s` | `ctm:titanium_scythe` + `2 ctm:iridium_ingot` + `2 ctm:tunche_whistling_soul` + `1 ctm:smithing_template_andino` |

### 2.3 Bastones Mágicos (Especialidad de Clase Mágica — Distancia y Soporte)

| Arma (`ID`) | Tier | Daño melee | Elemento | Disparo Básico (`Clic Der.`) | Habilidad Cargada (`Shift + Clic Der.`) | Costo Maná / CD | Crafteo / Requisitos |
| :--- | :---: | :---: | :---: | :--- | :--- | :---: | :--- |
| **Bastón de Cobalto** (`ctm:cobalt_staff`) | T2 | `4.5` | **Arcano / Rayo** | Orbe de cobalto (`14m`, `5.5 HP`, `10 Maná`, `CD 1.2s`) | **Pulso Magnético:** Onda en cono (`8m`, `7 HP` + `Weakness I` 3s a mobs) | `30 Maná` / `8s` | `3 ctm:cobalt_ingot` + `1 ctm:osmium_ingot` + `2 Fragmentos de Amatista` + `1 Vara de Blaze` |
| **Báculo de Amaru** (`ctm:amaru_staff`) | **T3** | `5.0` | **Tormenta / Fuego** | Proyectil dual fuego/rayo (`16m`, `6.8 HP` PvE / `4.5 HP` PvP, `12 Maná`, `CD 1.1s`) | **Cólera de los Dos Mundos:** Invoca 3 pilares telegrafiados de rayo+fuego en la posición mirada (`3.5m` radio, `9.5 HP` PvE / `6 HP` PvP tras 0.8s de aviso) | `45 Maná` / `12s` | `ctm:cobalt_staff` + `2 ctm:iridium_ingot` + `2 ctm:amaru_scale` + `1 ctm:smithing_template_andino` |

### 2.4 Herramienta Especializada Minera
- **Pico del Muki (`ctm:muki_pickaxe` — T2.5):** Base `netherite_pickaxe`, `break_power: 4` (puede minar Osmio e Iridio), durabilidad `2800`, pasiva **Ojo del Socavón**: al agacharte y hacer clic derecho (`20 Maná`, `CD 15s`) emite un pulso sonoro que revela con partículas brillantes si hay un mineral custom a menos de 6 bloques. Crafteo: `3 ctm:tungsten_ingot` + `1 ctm:muki_osmium_heart` (El Muki) + `2 Palos de Roble Oscuro`.

---

## 3. Reglas Técnicas de Balance, Atributos y Encantamientos

1. **Encantamientos Vanilla permitidos:** Todas las armas y armaduras T2/T3 aceptan encantamientos normales (`Protección`, `Filo`, `Irrompibilidad`, `Reparación`), ya calibrados asumiendo `Protección IV` y `Filo V` en endgame.
2. **Reparación en Yunque:** Cada pieza se repara con su lingote principal (`titanium_ingot`, `tungsten_ingot`, `cobalt_ingot`, `iridium_ingot`) al `25%` por lingote.
3. **Respeto a Protección y Clanes:** Ninguna habilidad (`Arco Solar`, `Corte Ciclónico`, `Cólera de los Dos Mundos`) daña bloques, ni afecta jugadores dentro de una parcela protegida (`WorldGuard` gestionado por `ChichaTuMinecraftCore`), ni daña compañeros del mismo clan (`BetterTeams`).
4. **Identificación segura:** Todas las pasivas y habilidades leen el ID exacto vía `CraftEngineItems.getCustomItemId(item)` (imposible de falsificar renombrando ítems en un yunque).
5. **Regla estricta de Vida Máxima (`AttributeModifier` independientes — Cero Bugs de Stackeo):**
   - **Prohibido usar `AttributeInstance.setBaseValue()`** para bonos temporales o de equipo.
   - El bono de vida del Set Pesado de Tungsteno (o Reliquia Pesada) se aplica siempre como `AttributeModifier` aditivo con clave **`ctm:tungsten_set_hp`** (`+4.0 HP` / `+2 ♥`, `Operation.ADD_NUMBER`), añadido al equipar las 4 piezas y retirado al quitarse cualquier pieza.
   - El bono de corazones de la aldea **Las Cucardas** se aplica siempre como `AttributeModifier` independiente con clave **`ctm:cucardas_extra_hp`** (`+1.0` a `+6.0 HP` / hasta `+3 ♥`, `Operation.ADD_NUMBER`), persistido en SQLite y limpiado en `PlayerDeathEvent`.
   - **Techo máximo documentado:** `20 HP` base + `4 HP` (`ctm:tungsten_set_hp`) + `6 HP` (`ctm:cucardas_extra_hp`) = **`30 HP` (15 corazones)** (+ hasta `4 HP` temporales de Absorción vía Causa Limeña / Baluarte Andino). Es equilibrado porque el Set Pesado penaliza `-6%` velocidad y los corazones de Las Cucardas se pierden al morir.

---

## 4. Árbol Completo de Progresión de Crafteo

```
[Overworld: Cobalto] ───────────────────────────► Bastón de Cobalto (T2)
                                              ──► Set Mágico de Cobalto (T2)

[La Rinconada: Titanio] ────────────────────────► Guadaña de Titanio (T2)
                        + [El Tunche: Alma] ────► Espada de Escarcha (T2) & Pechera Ligera T2

[La Rinconada: Tungsteno] ──────────────────────► Casco/Pantalón/Botas Pesadas T2
                          + [Supay: Azufre] ────► Espada de Fuego Andino (T2)
                          + [El Muki: Corazón] ─► Pechera Pesada T2 & Pico del Muki (T2.5)

[Rinconada/Jefes/Subasta: Iridio + Plantilla Andina]
  + [Amaru: Escama] + [T2 Base] ────────────────► Set Reliquia (T3) / Hoja de Inti / Báculo de Amaru
  + [El Tunche: Alma] + [Guadaña Titanio] ──────► Guadaña del Tunche (T3)
```

---

## 5. Forja RPG (`/forja`, `/recetas`), Rarezas y 14 Efectos (Fase 5)

- **Acceso y Herrero:** Se desbloquea al tener **2 Jobs base en Nv. 3**. Abre con `/forja` o **`Shift + Clic Derecho` en Yunque**; cualquier jugador puede consultar recetas y stats en `/recetas`.
- **Escalera completa:** **Early** (`Hierro → Titanio`), **Mid** (`Diamante → Cobalto / Tungsteno`) y **Late** (`Netherite → Osmio / Iridio`).
- **Reforja (`40%` coste) y Encantamientos `+1`:** Permite reforjar piezas al **`40%`** del coste para buscar mejor rareza preservando **todos los encantamientos**, incluidos los **Libros Sobrecargados (`+1`)** de Ruleta.
- **4 Rarezas:** `Común` (`1.00x`, sin efecto), `Raro` (`1.06x`, efecto Nv. 1), `Épico` (`1.12x`, efecto Nv. 2), `Único` (`1.20x`, efecto Nv. 3 dorado).
- **14 Efectos Especiales (`ForgeEffect`):**
  - **Armas (6):** `Sanguinario`, `Verdugo`, `Matagigantes`, `Filo Crítico`, `Pulso Arcano`, `Inquebrantable`.
  - **Armaduras (5):** `Aliento Andino`, `Baluarte`, `Espinas del Apu`, `Paso Ligero`, `Vigor` (techo global `30.0 HP`).
  - **Herramientas (3):** `Veta Fértil`, `Templado`, `Impulso`.
