# Especificación 01 — Minerales, Bloques de Protección, Decoración Peruana, Consumibles e Ítems Especiales

> **Servidor:** Chicha tu Minecraft · **Namespace:** `ctm:` · **Versión:** v2.1 (Auditada)  
> **Pilares:** CraftEngine 26.11 (`blocks`, `items`, `furniture`, `recipes`, `sounds`) + Datapack 26.3 (`placed_feature`) + `WorldGuard API` + `BetterTeams` + `ChichaTuMinecraftCore`.

---

## 1. Matriz General de Minerales Custom (5 Metales)

| Mineral | Bloque Mena / Crudo (`raw`) / Lingote | Dimensión | Rango Y | Veta / Chunks | `break_power` / Pico | Fortune | Rol en la Progresión |
| :--- | :--- | :--- | :---: | :---: | :---: | :---: | :--- |
| **Cobalto** | `ctm:cobalt_ore` / `ctm:raw_cobalt` / `ctm:cobalt_ingot` | Overworld (profundo) | `-48` a `8` | `4–7` · `5/chunk` | `2` (Hierro+) | Sí (`1–3`) | Armadura **Mágica T2**, Bastones, Mate de Coca y Apacheta `25×25` |
| **Titanio** | `ctm:titanium_ore` / `ctm:raw_titanium` / `ctm:titanium_ingot` | **La Rinconada** | `10` a `85` | `4–6` · `6/chunk` | `3` (Diamante+) | Sí (`1–3`) | Armadura **Ligera T2**, Guadañas y Espadas rápidas |
| **Tungsteno (Wolframio)** | `ctm:tungsten_ore` / `ctm:raw_tungsten` / `ctm:tungsten_ingot` | **La Rinconada** | `-35` a `25` | `3–5` · `5/chunk` | `3` (Diamante+) | Sí (`1–2`) | Armadura **Pesada T2**, Espadas pesadas y Pico del Muki |
| **Osmio** | `ctm:osmium_ore` / `ctm:raw_osmium` / `ctm:osmium_ingot` | **La Rinconada** (profundo) | `-56` a `-8` | `2–4` · `3/chunk` | `4` (Netherita/T2) | Sí (`1–2`) | Catalizador elemental y núcleo del **Monolito `50×50`** |
| **Iridio / Platino** | `ctm:iridium_ore` / `ctm:raw_iridium` / `ctm:iridium_ingot` | **La Rinconada** (ultra raro) + **Jefes** + **Subastas Oficiales** | `-60` a `-24` | `1–2` · `1/3 chunks` | `4` (Netherita/T2) | **No** (siempre `1`) | **Tier 3 Reliquia** (aleado con Núcleos de Jefes Mayores) |

### Detalles Técnicos de Fundición y Física
- **Cobalto (`ctm:cobalt_ore` → `ctm:raw_cobalt` → `ctm:cobalt_ingot`):** `hardness 4.0`, `luminance 3`, horno (`200t`) o alto horno (`100t`), `1.2 XP`.
- **Titanio (`ctm:titanium_ore` → `ctm:raw_titanium` → `ctm:titanium_ingot`):** `hardness 5.5`, solo **Alto Horno** (`160t`, `1.8 XP`).
- **Tungsteno (`ctm:tungsten_ore` → `ctm:raw_tungsten` → `ctm:tungsten_ingot`):** `hardness 8.0`, `resistance 15.0`, solo **Alto Horno** (`200t`, `2.2 XP`).
- **Osmio (`ctm:osmium_ore` → `ctm:raw_osmium` → `ctm:osmium_ingot`):** `hardness 12.0`, `luminance 4`, solo **Alto Horno** (`240t`, `3.0 XP`).
- **Iridio/Platino (`ctm:iridium_ore` → `ctm:raw_iridium` → `ctm:iridium_ingot`):** `hardness 20.0`, `resistance 1200.0`, `luminance 6`, inamovible por pistones, Silk Touch válido, sin Fortune (`1` crudo fijo), solo **Alto Horno** (`300t`, `4.0 XP`).

---

## 2. Bloques de Protección Nativos (`ChichaTuMinecraftCore` + `WorldGuard API` + `BetterTeams`)

> **Arquitectura nativa Paper 26.3:** Para evitar cualquier fricción de compatibilidad con plugins puente de terceros sobre bloques custom de CraftEngine, **`ChichaTuMinecraftCore` gestiona estos 3 bloques directamente sobre `WorldGuard API` + `BetterTeams`**.  
> **Dónde se compran:** Exclusivamente desde la sección dedicada **"Parcelas y Clanes"** (`/parcelas` o dentro de `/menu`), **no** en `/tienda`. Protegen de Bedrock a cielo, con **PvP OFF**, explosiones **OFF** y permisos compartidos automáticamente con los miembros del clan (`BetterTeams`).

| Bloque | ID | Radio | Precio / Costo | Rango mín. | Estética |
| :--- | :--- | :---: | :---: | :---: | :--- |
| **Hito de Piedra** | `ctm:claim_10` | `10×10` (`r=5`) | `3,500 S/` | Ninguno | Mojón andino de andesita tallada con cinta roja |
| **Apacheta de Cobalto** | `ctm:claim_25` | `25×25` (`r=12`) | `18,000 S/` | N1 (`Chasqui`/`Hidalgo`) | Piedras andinas apiladas con gema brillante de Cobalto |
| **Monolito de Osmio** | `ctm:claim_50` | `50×50` (`r=25`) | `75,000 S/` + `4 ctm:osmium_ingot` | N3 (`Curaca`/`Conquistador`) | Obelisco ceremonial con runas luminosas de Osmio y oro |

---

## 3. Catálogo de Bloques de Construcción y Muebles Decorativos Peruanos (`CraftEngine`)

> Diseñados específicamente para alimentar las **2 ramas estrictas de la Tienda Oficial (`/tienda`)**: (1) **Ítems decorativos personalizados** y (2) **Bloques de construcción puramente estéticos** (cero ventaja de granja/combate; puro estilo y sumidero sano de `S/`).

### 3.1 Rama Construcción (Bloques Sólidos `auto_state: solid`, sin utilidad mecánica)
| Bloque | ID | Precio Tienda (x16) | Inspiración y Acabado Visual |
| :--- | :--- | :---: | :--- |
| **Piedra Inca de Sacsayhuamán** | `ctm:sacsayhuaman_stone` | `320 S/` | Bloques megalíticos poligonales perfectamente encajados en gris cálido |
| **Sillar Arequipeño** | `ctm:sillar_block` | `280 S/` | Piedra volcánica blanca/crema porosa con textura colonial |
| **Sillar Tallado Colonial** | `ctm:carved_sillar` | `400 S/` | Sillar blanco con relieves geométricos de balcones y arcos |
| **Ladrillo de Adobe Andino** | `ctm:adobe_brick` | `220 S/` | Adobe cálido terroso con ligeras fibras de paja (ichu) |
| **Teja Andina de Arcilla** | `ctm:andean_roof_tile` | `260 S/` | Tejas curvas terracota envejecidas para techos serranos |
| **Madera de Algarrobo** | `ctm:algarrobo_planks` | `240 S/` | Tablones de madera oscura rojiza con veta cálida elegante |
| **Losa de Pizarra de Puno** | `ctm:puno_slate` | `260 S/` | Pizarra azul-gris oscura ideal para patios y bases mineras |
| **Tapiz Textil Andino (Aguayo)** | `ctm:aguayo_block` | `380 S/` | Bloque textil multicolor (rojo carmesí, turquesa, oro y negro con patrón chakana) |

### 3.2 Rama Decoración y Muebles 3D (`CraftEngine` Furniture / Bloques Decorativos)
| Decoración / Mueble | ID | Precio Tienda (x1) | Función / Estética |
| :--- | :--- | :---: | :--- |
| **Farol Minero de Bronce** | `ctm:miner_lantern` | `650 S/` | Lámpara 3D cálida (`luminance: 14`), colocable en suelo o techo |
| **Mesa de Chichería / Fonda** | `ctm:chicheria_table` | `900 S/` | Mesa rústica de algarrobo con mantelito andino (furniture 3D) |
| **Banca de Algarrobo** | `ctm:algarrobo_bench` | `750 S/` | Mueble 3D **sentable** para 1–2 jugadores |
| **Estela Chavín (Cabeza Clava)** | `ctm:cabeza_clava` | `1,800 S/` | Escultura 3D montable en muro o pedestal; pieza icónica para entradas de clan |
| **Bandera del Perú (Estandarte 3D)** | `ctm:bandera_peru` | `1,200 S/` | Mástil 3D rojo-blanco-rojo con escudo simplificado para colocar en tu parcela |
| **Cajón de Cerveza / Chicha** | `ctm:jaba_chicha` | `850 S/` | Decoración 3D humorística de madera con botellas verdes/doradas |
| **Cartel de Neón "Chicha tu Minecraft"** | `ctm:neon_sign_chicha` | `2,500 S/` | Letrero luminoso estilo chicha peruana (fucsia/amarillo/verde fosforescente) para tiendas de jugadores |
| **Retablo Ayacuchano** | `ctm:retablo_ayacuchano` | `2,200 S/` | Caja 3D pintada con flores andinas para interiores de casa |

---

## 4. Consumibles Peruanos (Humor + Utilidad Mecánica Real)

> Los suministros de altura (`Mate de Coca` y comidas de expedición) se craftean en survival o se compran con **La Paisana Jacinta** en el Campamento Base de La Rinconada (nunca rompen la regla de 2 ramas de `/tienda`).

| Consumible | ID | Precio (Jacinta) / Crafteo | Efectos Mecánicos | Cooldown | Sonido (Vanilla) |
| :--- | :--- | :--- | :--- | :---: | :--- |
| **Mate de Coca** | `ctm:mate_de_coca` | `300 S/` o crafteo (`2 hojas + botella agua + azúcar + 1 ctm:raw_cobalt`) | **Inmunidad total al Soroche/Frío** en La Rinconada (`10 min`) + `Speed I` (`30s`) + `+15 Maná` | `30s` | `minecraft:entity.generic.drink` *(Vanilla)* |
| **Inca Kola** | `ctm:inca_kola` | `550 S/` o crafteo (`botella agua + azúcar + flor amarilla + pepita de oro + amatista`) | **`+45 Maná` instantáneo** + `Haste I` (`45s`) + `Speed I` (`20s`) + partículas doradas | `45s` | `minecraft:entity.generic.drink` *(Vanilla)* |
| **Ceviche** | `ctm:ceviche` | `800 S/` o crafteo (`pescado + papa + trigo + cuenco + baya dulce`) | Nutrición `10` / Sat `12.0` + `Strength I` (`90s`) + **`+10%` daño PvE a Jefes** (`90s`) + partículas de ají | `120s` | `minecraft:entity.generic.eat` *(Vanilla)* |
| **Causa Limeña** | `ctm:causa_limena` | `750 S/` o crafteo (`2 papa horneada + pollo cocido + huevo + cuenco`) | Nutrición `12` / Sat `14.4` + `Resistance I` (`60s`) + `Absorption I` (`45s`, +2 corazones dorados) | `120s` | `minecraft:entity.generic.eat` *(Vanilla)* |

---

## 5. Ítems Especiales del Servidor (`assets-source/13_ITEMS_ESPECIALES/`)

| Ítem | ID | Obtención | Función Mecánica | Notas Técnicas |
| :--- | :--- | :--- | :--- | :--- |
| **Plantilla de Herrería Andina (T3)** | `ctm:smithing_template_andino` | Drop de Jefes Mayores (`15%–35%`) y Subastas Oficiales (sábados 21:00 PET) | Permite mejorar armaduras Tier 2 → **Tier 3 Reliquia** en la **Mesa de Herrería** preservando encantamientos vanilla | **Duplicable** en mesa de crafteo igual que la plantilla de Netherita: `7 Diamantes + 1 Obsidiana + 1 ctm:smithing_template_andino → 2` |
| **Pase Minero de La Rinconada** | `ctm:pase_minero` | Compra con **La Paisana Jacinta** o en `/boss` (`1,500 S/`, `0 S/` en Rango N5) | Credencial diaria que habilita la entrada ilimitada a `ctm:la_rinconada` hasta el reinicio de las **6:00 AM PET** | También actúa como ícono custom en las GUIs `/boss` y `/menu` |
| **Guía de Chicha tu Minecraft** | `ctm:guia_del_servidor` | Entregado gratis al entrar por primera vez; recuperable vía `/guia` o hablando con **Pedro Castillo** | Al hacer **clic derecho** abre exactamente la misma **Guía / Glosario visual interactivo** de todo el contenido custom del servidor que ofrece Pedro Castillo | Inborrable accidentalmente de `/guia`; sin uso de combate ni durabilidad |
