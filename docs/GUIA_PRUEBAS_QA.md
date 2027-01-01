# Guía de Pruebas QA — Chicha tu Minecraft (Paper 26.3 · Cliente 100% Vanilla)

Usa esta lista para demostrar en vivo que cada sistema del servidor funciona correctamente desde un cliente **Minecraft 26.3 100% Vanilla**. Marca `[x]` en cada punto conforme obtengas el **Resultado esperado**.

---

## 0. Arranque, Conexión y Resource Pack

- [x] **0.1 Arrancar el servidor con auto-reinicio**

  - **Comando (terminal Linux):**
    ```bash
    cd /home/elfr8d/mc-custom-project/server-local && ./run_server.sh
    ```
  - **Resultado esperado:** Arrancan los 18 plugins (incluido `ChichaTuMinecraftCore`, `CraftEngine`, `BetterModel`, `BetterHud`) y aparece `Done (...)! For help, type "help"`.

- [x] **0.2 Darte permisos OP y verificar estado del core**

  - **Comandos (en consola del servidor):**
    ```text
    op <TuUsuario>
    ctm info
    ```
  - **Resultado esperado:** Responde `ChichaTuMinecraftCore v1.0.0 · La Rinconada=world_ctm_la_rinconada (ctm:la_rinconada)`.

- [x] **0.3 Conexión Vanilla 26.3 y descarga del Resource Pack**

  - **Acción (cliente Minecraft 26.3):** Conéctate a `127.0.0.1:25565` y acepta el paquete de recursos (`127.0.0.1:8163`).

  - **Resultado esperado:** El paquete se aplica sin errores; al entrar por primera vez recibes automáticamente en tu inventario la **Guía de Chicha tu Minecraft** (`ctm:guia_del_servidor`) y ves el **HUD permanente** en pantalla.

    el hub no esta corretamente ubicado especificamente l;a parte de el dinero deveria estar mas a la derecha , ademas no quiero que aparesca esa brujula de arriba que indica el norte , las letras con la sifra de dinero estan chicandoy icluso la S/ y la moneda esta sobrepuesta

    

    ![](/home/elfr8d/.config/marktext/images/689107cad77470b1970e0aebf3c8f4af66c0f5a8.png)

    error en el hub de mana cuando hay mas corazones, el mana tambien deveria estar mejor alienado estan en el centro y se ve mal

    ![](/home/elfr8d/.config/marktext/images/2bdc122f8cea112ab45b5201f5b17546152320e4.png)![](/home/elfr8d/.config/marktext/images/84d59429afd72033c2025207b74dfcd6f3d53b51.png)

    

- [ ] **0.4 Inicialización única del mundo (Spawn, Campamento, NPCs y Las Cucardas)**

  - **Comandos (en el chat del juego):**

    ```text
    /ctm pastespawn
    /ctm pastecamp
    /ctm setupnpcs
    /ctm setupcucardas
    ```

  - **Resultado esperado:** Cada comando responde con `✔` o `true`; `/ctm setupcucardas` imprime las coordenadas `[X, Y, Z]` de la Mega-Aldea, cantidad de bloques transformados, 15 FancyNpcs y región WorldGuard `ctm_las_cucardas`.

  la aldea si se spawneo corretamente en esas cordenadas, tengo una duda el spawn siempre sera ai , el spanw de los jugadores deveria mover a un lugar enconcreto para que aparescan en el spawn personalizado, si es posibledame un comando para que pueda cambiar manualmente el spawn y tambien talves cambiar donde ponemos el spawn para que yo lo escoja manualmente  en donde mejor queda

  ![](/home/elfr8d/.config/marktext/images/46fd1fe248ab70e6fc82137fbdbf74f2dfc0ccd3.png)

las cuacarad nose genero la aldea, creo que  para  los npc seria bueno que tambien me des un comando para poner aca cada npc de las cucardas en en lufar especefico, denuevo la misma pregunta siempre spanwnea  en esas cordenad en espscifico?  
![](/home/elfr8d/.config/marktext/images/9c2bd6373a704b28894cfd1a00710abb7226cbb9.png)



- [x] **0.5 Saldo de prueba y formato en Soles (`S/`)**

  - **Comandos:**
    ```text
    /eco give <TuUsuario> 150000
    /bal
    ```
  - **Resultado esperado:** Tu saldo se muestra formateado en Soles (`S/`) y se actualiza en la tarjeta del HUD superior derecha.

---

## 1. Suite de 11 Menús GUI (CraftEngine) y HUD (BetterHud)

- [x] **1.1 Menú Central (`/menu`) y Slot 22 de Las Cucardas**

  - **Comando:** `/menu`
  - **Resultado esperado:** Fondo custom `176×167` alineado al píxel con tu cabeza en el centro superior, 7 secciones en la fila central, botón de Libro Guía (izquierda inferior) y en el **Slot 22** las coordenadas + dirección en vivo de **"Las Cucardas"**. Clic en cada ícono navega sin permitir retirar ítems (anti-duplicación).

- [x] **1.2 Libro Guía y Glosario (`/glosario` — 8 capítulos)**

  - **Acción:** Haz **clic derecho** con `ctm:guia_del_servidor` en mano (o ejecuta `/guia` y luego `/glosario`).
  - **Resultado esperado:** Abre el menú `176×221` con 8 pestañas clickeables (Minerales, Armaduras, Armas, La Rinconada, Jefes, Economía, Parcelas, Consumibles/Cucardas).
  - lo unico que mejorar es esta inteface deverian aparecer todos los comestibles y su forma de craftear![](/home/elfr8d/.config/marktext/images/e8087f129c6a02eb98136c8f88252e0dca217733.png)

- [x] **1.3 Tienda Oficial (solo 2 ramas) + Modal de confirmación `≥ 15,000 S/` + `/vender`**

  - **Comandos:** `/tienda` y `/vender`

  - **Acción:** Revisa las 3 pestañas (`Decorativos 3D`, `Construcción`, `Vender`). Haz **Shift + Clic** sobre un ítem cuyo lote cueste `≥ 15,000 S/` (por ejemplo `ctm:neon_sign_chicha` ×16) para disparar `gui_confirm`.

  - **Resultado esperado:** No existen ramas de minerales/armas/armaduras en `/tienda`; aparece el modal **Confirmar / Cancelar**; al vender bloques vanilla en `/vender` suma al tope diario de `5,000 S/`.

    corregir el menu de /tienda noes ta centrado los cuadritos de colores ,![](/home/elfr8d/.config/marktext/images/5f05e00084e546be55cc3438677a4a60ea18a481.png)

- [ ] **1.4 Resto de menús del jugador**

  - **Comandos:**

    ```text
    /parcelas
    /boss
    /jobs
    /rangos
    /recompensas
    ```

  - **Resultado esperado:** Los 5 menús abren con textura custom alineada sin solapar texto. `/recompensas` vacío muestra el **Empty State** con botón hacia `/boss`.

  - quisera unamejroa visual para el bloque cuando cambias la rama cultural , quiesra que tenga cambien el blioque cuando cambias la rama cultural en el apartado de rangos

    ![](/home/elfr8d/.config/marktext/images/a1cb34851893418fae29f5018610bf20aeab6a86.png)

  -  el menu de jobs esta mal distribuido ![](/home/elfr8d/.config/marktext/images/0369d829e1b546b6af01efcbbb04982d7ce706d6.png)
    una caosa mas seria bueno que de alguna maera visual se vea el radio de protecion de los bloques de parcelas 

- [ ] **1.5 HUD Permanente y toggle `/hud`**

  - **Comando:** `/hud` (dos veces)
  - **Resultado esperado:** La tarjeta superior derecha de Saldo + Rango se oculta y vuelve a aparecer; la barra de **Maná** inferior-centro no se solapa con corazones, armadura ni barra de XP.
  - la barra mde mana esta siempre  no desaparece con el comando /hub

---

## 2. Minerales, Reglas de Minado (`break_power`, Sin Fortuna) y Fundición

- [x] **2.1 Texturas de los 5 minerales y bloques**

  - **Comandos:**
    ```text
    /ctm give ctm:cobalt_ore 4
    /ctm give ctm:titanium_ore 4
    /ctm give ctm:tungsten_ore 4
    /ctm give ctm:osmium_ore 4
    /ctm give ctm:iridium_ore 4
    ```
  - **Resultado esperado:** Los 5 minerales tienen texturas custom nítidas en mano y al colocarlos en el mundo.

- [ ] **2.2 `break_power` y regla SIN Fortuna en Iridio**

  - **Acción (ponte en Survival con `/gamemode survival`):**

    1. Coloca `ctm:osmium_ore` y `ctm:iridium_ore`.
    2. Intenta minar Osmio con un pico de **Diamante** (`/give @s diamond_pickaxe`): NO debe dropear mena (requiere nivel 4).
    3. Encanta un pico de Netherita con Fortuna III:
       ```text
       /give @s netherite_pickaxe[enchantments={fortune:3}]
       ```
    4. Mina `ctm:cobalt_ore` (debe multiplicar drops con Fortuna) y luego mina 3 bloques de `ctm:iridium_ore`.

  - **Resultado esperado:** Cada `ctm:iridium_ore` dropea **exactamente 1 `ctm:raw_iridium`** (nunca multiplicado por Fortuna). Además, un pistón no puede empujar `ctm:iridium_ore`.

     estos minearales  `ctm:osmium_ore` y `ctm:iridium_ore`. si se pueden minar con pico de diamante 

- [x] **2.3 Fundición exclusiva en Alto Horno (Titanio a Iridio)**

  - **Comandos:**
    ```text
    /ctm give ctm:raw_cobalt 2
    /ctm give ctm:raw_titanium 2
    /ctm give ctm:raw_iridium 2
    /give @s furnace 1
    /give @s blast_furnace 1
    /give @s coal 16
    ```
  - **Acción:** Intenta fundir `raw_cobalt`, `raw_titanium` y `raw_iridium` en Horno normal y en Alto Horno.
  - **Resultado esperado:** `raw_cobalt` funde en **ambos**; `raw_titanium` y `raw_iridium` **solo** funden en Alto Horno (`blast_furnace`).

---

## 3. Bloques de Construcción y Muebles 3D Peruanos

- [x] **3.1 Los 8 bloques de construcción peruanos**

  - **Comandos:**
    ```text
    /ctm give ctm:sacsayhuaman_stone 4
    /ctm give ctm:sillar_block 4
    /ctm give ctm:carved_sillar 4
    /ctm give ctm:adobe_brick 4
    /ctm give ctm:andean_roof_tile 4
    /ctm give ctm:algarrobo_planks 4
    /ctm give ctm:puno_slate 4
    /ctm give ctm:aguayo_block 4
    ```
  - **Resultado esperado:** Todos se colocan, tienen texturas 16×16 nítidas y al romperlos en Survival devuelven el mismo bloque.

- [x] **3.2 Los 8 muebles 3D (luz, asientos y montaje en pared)**

  - **Comandos:**
    ```text
    /ctm give ctm:miner_lantern 1
    /ctm give ctm:chicheria_table 1
    /ctm give ctm:algarrobo_bench 1
    /ctm give ctm:cabeza_clava 1
    /ctm give ctm:bandera_peru 1
    /ctm give ctm:jaba_chicha 1
    /ctm give ctm:neon_sign_chicha 1
    /ctm give ctm:retablo_ayacuchano 1
    ```
  - **Acción:** Coloca todos los muebles (pon `cabeza_clava` y `neon_sign_chicha` contra una pared, haz `/time set midnight` junto a `miner_lantern` y clic derecho en `algarrobo_bench`).
  - **Resultado esperado:** Modelos 3D sin cubos morados/negros, `miner_lantern` ilumina el entorno (nivel 14), te puedes **sentar** en `algarrobo_bench` y al romperlos devuelven su ítem.

---

## 4. Consumibles Peruanos, Buffs en HUD y Sonido de Expiración

- [ ] **4.1 Consumir los 4 alimentos/bebidas**
  - **Comandos:**
    ```text
    /ctm give ctm:mate_de_coca 2
    /ctm give ctm:inca_kola 2
    /ctm give ctm:ceviche 2
    /ctm give ctm:causa_limena 2
    ```
  - **Acción:** En Survival, consume cada uno. Intenta consumir una segunda `inca_kola` enseguida.
  - **Resultado esperado:**
    - Cada consumible aplica sus efectos (Mate: inmunidad Soroche 10m + 15 Maná; Inca Kola: +45 Maná + Prisa I; Ceviche: Fuerza I + bono a Jefes; Causa: Resistencia I + Absorción +2 ♥).

    - El segundo intento inmediato se bloquea mostrando el cooldown en ActionBar (`30s / 45s / 120s`).

    - Los íconos y contadores aparecen en el **HUD inferior-derecho**; al expirar suena `ctm:consumable.buff_expira`.

      error en el diseno de el hub en el texto y solapacion de efetcos con el hub de dinero

    - ![](/home/elfr8d/.config/marktext/images/5552c58680c048aa76d92f09d5ea48bc65110564.png)

---

## 5. Armaduras T2 / T3 (Texturas 3D, Bonos de Set y Herrería)

- [ ] **5.1 Visual 3D de las 4 armaduras equipadas**

  - **Comandos (prueba un set a la vez en vista tercera persona `F5`):**

    ```text
    /ctm give ctm:titanium_helmet 1
    /ctm give ctm:titanium_chestplate 1
    /ctm give ctm:titanium_leggings 1
    /ctm give ctm:titanium_boots 1
    ```

    Repite con `tungsten_*`, `cobalt_*` e `iridium_*`.

  - **Resultado esperado:** Los 4 sets renderizan su textura propia `64×32` sobre el jugador (sin fallar a cuero/hierro ni píxeles negros transparentes).

    una cosa la calida de textura de las armaduras no me termina des gustar si tefijas y las compara con las banilla  parecen echas de papael las personalizadas

    ![](/home/elfr8d/.config/marktext/images/0280a132798e59b10661651e0b700fdcad570d06.png)

- [ ] **5.2 Bonos de set y modificador `ctm:tungsten_set_hp` (+2 corazones)**

  - **Acción:** Equipa el set completo de **Tungsteno** (4 piezas).
  - **Resultado esperado:** Tu vida máxima pasa de `20 HP` (10 ♥) a **`24 HP` (12 ♥)** gracias al `AttributeModifier` `ctm:tungsten_set_hp`. Al quitarte una pieza vuelve exactamente a `20 HP`.
  - **Comprobación extra:** Equipa **Cobalto** completo → tu Maná máximo sube a `140` (+40) y regenera más rápido.

- [ ] **5.3 Mejora T2 → T3 en Mesa de Herrería preservando encantamientos**

  - **Comandos:**
    ```text
    /give @s smithing_table 1
    /ctm give ctm:smithing_template_andino 2
    /ctm give ctm:tungsten_helmet 1
    /ctm give ctm:tungsten_chestplate 1
    /ctm give ctm:iridium_ingot 1
    /ctm give /enchant @s protection 4ctm:amaru_scale 1
    ```
  - **Acción:** Enctyanta el casco/pechera de Tungsteno (ej. con `/enchant @s protection 4`), ponlos en la Mesa de Herrería con `smithing_template_andino` + `iridium_ingot` (casco) o `amaru_scale` (pechera).
  - **Resultado esperado:** Se transforman en `ctm:iridium_helmet` y `ctm:iridium_chestplate` **manteniendo `Protección IV`** y heredando el linaje de clase (`ctm:armor_class`).

---

## 6. Armas Especiales, Pico del Muki, Maná y Audio 3D

- [ ] **6.1 Las 7 armas custom y sus habilidades (`Shift + Clic Derecho` / `Clic Derecho` en bastones)**

  - **Comandos:**
    ```text
    /ctm give ctm:solar_blade 1
    /ctm give ctm:frost_blade 1
    /ctm give ctm:inti_relic_sword 1
    /ctm give ctm:titanium_scythe 1
    /ctm give ctm:tunche_scythe 1
    /ctm give ctm:cobalt_staff 1
    /ctm give ctm:amaru_staff 1
    ```
  - **Acción:** Aléjate del spawn protegido, haz `/summon husk ~3 ~ ~` y activa cada habilidad.
  - **Resultado esperado:** Consumen **Maná** (la barra del HUD baja y se regenera), suenan sus audios 3D custom (`ctm:weapon.*`), aplican partículas/efectos/daño sin romper bloques del entorno y respetan zonas WorldGuard.

- [ ] **6.2 Pico del Muki (`Ojo del Socavón`)**

  - **Comandos:** `/ctm give ctm:muki_pickaxe 1`
  - **Acción:** Coloca un `ctm:osmium_ore` o `ctm:iridium_ore` cerca, haz **Shift + Clic Derecho** con el Pico del Muki y luego mínelo en Survival.
  - **Resultado esperado:** Se reproduce el ping sonoro y partículas revelando las vetas cercanas (radio 6m); el pico rompe Osmio e Iridio (`break_power: 4`).

---

## 7. Economía, Jobs, Rangos, Parcelas, Clanes, Mercado y Tiendas

- [x] **7.1 Jobs (`/jobs`) y anti-exploit de bloques colocados**

  - **Acción:** Abre `/jobs`, desbloquea **Minero** (y súbelo de nivel: cuesta `400 × nivel S/`). Verifica que tu **Tope Diario** aumenta `+100 S/` por nivel. En Survival, pica piedra natural (ganas `S/` y XP) y luego coloca una piedra tuya y vuélvela a picar (NO debe pagar).
  - **Resultado esperado:** Paga en bloques naturales, bloquea exploit de re-colocación y respeta el tope diario personal.

- [x] **7.2 Rangos Culturales (`/rangos`) y rama Andina ↔ Virreinal**

  - **Acción:** Abre `/rangos`, pulsa **Cambiar Rama Cultural** (cambia entre `Chasqui..Inca` y `Hidalgo..Virrey`), cumple requisitos y asciende a N1.
  - **Resultado esperado:** Suena `ctm:event.rank_up`, cambia tu prefijo/rango en el HUD (`%ctm_rank%`) y LuckPerms asigna los permisos del rango.

- [x] **7.3 Bloques de Protección (`/parcelas`) + WorldGuard + BetterTeams**

  - **Comandos:**
    ```text
    /team create PruebaClan
    /ctm give ctm:claim_10 1
    ```
  - **Acción:** Aléjate del Spawn (zona libre), coloca `ctm:claim_10` en el suelo y ejecuta `/rg info`.
  - **Resultado esperado:** Se crea una región WorldGuard `10×10` centrada en el bloque con `pvp=DENY`, `tnt=DENY`, `creeper-explosion=DENY` y tu clan sincronizado. Al romper el bloque, la región se elimina y te devuelve `ctm:claim_10`.

- [ ] **7.4 Mercado P2P Unificado (`/mercado` — Fase 1 `SELL` + Fase 2 `BUY` con Escrow)**

  - **Comandos de prueba rápida (2 cuentas: `JugadorA` y `JugadorB`):**
    ```text
    /mercado
    /mercado vender 500
    /mercado buscar diamante
    /mercado misventas
    /mercado encargos
    /mercado encargar minecraft:diamond 10 1000
    /mercado misencargos
    ```
  - **Checklist de verificación (`SELL` — Ventas directas):**
    1. Con `JugadorA`, sostén un ítem encantado o `ctm:` en la mano y publícalo con **`✋ Vender en mano`** o `/mercado vender 500` (verifica límites `250.0 – 1,500,000.0 S/`).
    2. Filtra por chips de categoría (`Custom CTM`, `Bloques`, `Minerales`, `Equipo`, `Comida`, `Varios`) y prueba **`🔍 Buscar`** en español/inglés (ej. `diamante`, `cobalto`).
    3. Intenta auto-comprar con `JugadorA` → debe bloquearse. Compra con `JugadorB` → `JugadorB` paga el bruto (`500 S/`), recibe el ítem exacto con su NBT/encantamientos intactos (o en `/recompensas` si tenía inventario lleno) y `JugadorA` recibe el neto (`460 S/` con `8%`, o `88%` si el total original es `≥ 25,000 S/`).
    4. Publica otra venta y cancélala desde **`📦 Mis Ventas`** (`/mercado misventas`) → el ítem regresa íntegro a `/recompensas`.
  - **Checklist de verificación (`BUY` — Encargos con custodia / *escrow* y entregas parciales):**
    1. Con `JugadorA`, abre **`🔮 Encargos (BUY)`** (`/mercado encargos`) → **`➕ Nuevo Encargo`** (o usa `/mercado encargar <TAB>` verificando autocompletado desde `MarketCatalogIndex` sin libros encantados, pociones ni ítems internos `ctm:`).
    2. Verifica que siendo Viajero (`N0`) los ítems raros (`netherite`, `elytra`, `totem`, armas/armaduras `ctm:`) aparecen bloqueados pidiendo **Rango `N1+`**.
    3. Crea un encargo de `10× minecraft:diamond` por **`1,000 S/`** totales → verifica que se descuentan y congelan `1,000 S/` en *escrow* al instante.
    4. Con `JugadorB` **sin diamantes puros** (o con un pico gastado / ítem renombrado / encantado / Shulker con ítems dentro), haz clic sobre el encargo → debe rechazar la entrega informando los **4 requisitos de pureza** (`100%` durabilidad, `0` encantamientos, sin renombre, Shulker vacía).
    5. Con `JugadorB` teniendo `4` diamantes limpios, haz clic en el encargo → verifica la pantalla de confirmación con desglose de **Bruto (`400 S/`), Comisión (`8% = -32 S/`) y Neto (`368 S/`)**, prueba **`✎ Cantidad personalizada…`** (entregando `4`) → `JugadorB` cobra `368 S/` al instante, `JugadorA` recibe `4×` diamantes en `/recompensas`, y el encargo actualiza su progreso a **`4/10 (40%)`** con **`600 S/`** de *escrow* restante.
    6. Con `JugadorA`, abre **`📋 Mis Encargos`** (`/mercado misencargos`): verifica que el contador unificado **`(SELL + BUY) / límite de rango`** coincide con `RankManager` (`2` en `N0`, `3` en `N1` … `7` en `N5`) y bloquea publicar más ventas o encargos al llenarse. Cancela el encargo parcial → debe reembolsar **únicamente los `600 S/` de *escrow* no consumido** (nunca los `1,000 S/` iniciales).
    7. **Candados anti-exploit:** verifica que ningún ítem de las GUIs se puede arrastrar/robar, y que `/mercado` se bloquea durante `15s` en combate PvP y dentro de `La Rinconada`.

  modificaion inportante para jobs no solo se rrei=uiere que compres el la subida de nievel sino tambien que por ejemplo para minero mines una cierta cantidad de minerales o bloques, actualizar esta informacion en el hub interfcae y en donde lo requiera 

---

## 8. Lápidas (`15m + 5m`) y Eventos de Humor

- [x] **8.1 Lápida persistente al morir**

  - **Acción:** En Survival con algunos ítems en el inventario (fuera del Spawn), ejecuta `/kill @s`.
  - **Resultado esperado:** Aparece tu lápida con holograma en el punto de muerte, recibes sus coordenadas en el chat y al hacer clic derecho sobre ella recuperas todos tus ítems intactos.

- [x] **8.2 Creeper Eléctrico con audio custom**

  - **Comandos:**
    ```text
    /summon minecraft:creeper ~3 ~ ~ {powered:1b}
    ```
  - **Acción:** Acércate en Survival (o préndelo con un mechero `/give @s flint_and_steel`).
  - **Resultado esperado:** Al detonar reproduce el audio custom **`ctm:entity.charged_creeper.explode`** (también verificable directo con `/playsound ctm:entity.charged_creeper.explode master @s`).

- [ ] **8.3 Mensaje PvP `"fue detonado por"`** *(requiere 2 jugadores)*

  - **Acción:** Si un segundo jugador mata a otro en zona PvP.
  - **Resultado esperado:** El mensaje de muerte global dice `<víctima> fue detonado por <atacante>`.
  - por verificar

---

## 9. Dimensión La Rinconada, Soroche, Campamento y Reset 6:00 AM

- [x] **9.1 Compra de Pase Minero y entrada a La Rinconada (`ctm:la_rinconada`)**

  - **Acción:** Abre `/boss`, compra el **Pase Minero** (`1,500 S/`) y vuelve a pulsar el botón **Viajar a La Rinconada** (o usa `/ctm give ctm:pase_minero 1` + clic derecho).
  - **Resultado esperado:** Te teletransporta dentro de la **Cúpula Blanca** (`campamento_rinconada.schem`, zona segura `ctm_rinconada_camp`), ves a **La Paisana Jacinta** y en el HUD aparece la barra de **Soroche** (`0%`).

- [x] **9.2 Mecánica de Soroche y cura con Mate de Coca**

  - **Acción:** En Survival, sal más de 25 bloques fuera de la Cúpula Blanca y espera ~30 segundos; luego bebe `ctm:mate_de_coca`.
  - **Resultado esperado:** La barra de Soroche sube progresivamente (`+10%` cada 15s) y a partir de `50%` aplica Lentitud; al beber **Mate de Coca** aparece el ícono verde de Coca junto a la barra y el Soroche baja a `0%`. (Con Set Reliquia de Iridio T3 completo también eres inmune).

- [x] **9.3 NPCs Pedro Castillo y La Paisana Jacinta**

  - **Acción:**
    1. En el Spawn del Overworld (`/spawn`), haz clic derecho en **Pedro Castillo** (y prueba **Shift + Clic Derecho** para consejos).
    2. En la Cúpula Blanca de La Rinconada, haz clic derecho en **La Paisana Jacinta**.
  - **Resultado esperado:** Pedro reproduce `ctm:npc.pedro.saludo` y abre `/glosario`; Jacinta reproduce `ctm:npc.jacinta.saludo` y abre `gui_jacinta` con los 4 consumibles, Pase Minero, cuenta regresiva a las 6:00 AM y botón **Volver al Spawn Seguro**.
  - la paisana esta fuera de la cupula cuando deveria estar al centro oalmesno dentro de la cupula , ademas cuando appareces apareces fuera de la cupula o en su uerta para se mas exato pero no dentro

  apaareces en estas cordenadas![](/home/elfr8d/.config/marktext/images/9dace5a695312182b8d797f3381bff41c6bfdefd.png)

  y el centro de la cupula es este , seria bueno que la paisana aparesca en el punto que estoy mirando ![](/home/elfr8d/.config/marktext/images/7e94488014f6a7470bd275a3dbe923190e0d4c91.png)

- [ ] **9.4 Prueba controlada del reinicio de La Rinconada**

  - **Comando:** `/ctm testreset`
  - **Resultado esperado:** Evacúa a cualquier jugador presente en La Rinconada hacia el Spawn del Overworld, reconstruye la Cúpula Blanca (`campamento_rinconada.schem`) y reactiva la región segura `ctm_rinconada_camp`.

---

## 10. Mega-Aldea "Las Cucardas" (`ctm:cucardas_extra_hp` + "Deslechado")

- [ ] **10.1 Visitar Las Cucardas y verificar transformación peruana**

  - **Acción:** Consulta las coordenadas exactas en `/menu` (Slot 22) o `/ctm info` y teletranspórtate con `/tp @s <X> <Y> <Z>`.
  - **Resultado esperado:** Mega-Aldea con bloques peruanos (adobe, sillar, algarrobo, aguayo), muebles 3D (letrero neón, mesas, bancas), 15 FancyNpcs femeninas, cero aldeanos vanilla y protección WorldGuard (`ctm_las_cucardas`).
  - como se menciona antes aprecen los npc pero no la aldeas cambiada

- [x] **10.2 Solicitar servicio, corazones extra y reinicio al morir**

  - **Acción:** Haz clic derecho en cualquiera de las NPCs de Las Cucardas y pulsa **Solicitar Servicio (`1,000 S/`)** repetidas veces (esperando el cooldown de 5s) hasta ganar al menos un `+0.5 ♥` (10% prob. por servicio).
  - **Resultado esperado:**
    - Suena `ctm:npc.cucardas.servicio` + partículas de corazones.
    - Al acertar el 10%: suena `ctm:npc.cucardas.corazon_extra`, ganas `+0.5 ♥` (`ctm:cucardas_extra_hp`, acumulable hasta `+3 ♥` y **compatible con Tungsteno hasta techo `30 HP`**) y aparece el estado **"Deslechado"** en HUD + partículas sobre tu cabeza.
    - Al morir (`/kill @s`), los corazones de Las Cucardas se reinician a `0/3 ♥` sin afectar los corazones del set de Tungsteno.

---

## 11. Jefes Mayores, Mini-Jefes y Modelos 3D (BetterModel)

- [ ] **11.1 Spawnear los 3 Jefes Mayores (Modelos 3D, Banner HUD, Glowing, Audio y Cooldown)**

  - **Comandos (prueba uno por uno en campo abierto):**
    ```text
    /ctm spawnboss el_muki
    /ctm spawnboss el_tunche
    /ctm spawnboss amaru
    ```
  - **Resultado esperado:**
    - Aparece el modelo 3D animado de BetterModel (`el_muki`, `el_tunche`, `amaru_boss`).
    - Se escucha `ctm:event.boss_warning` + sonido `.spawn` del jefe.
    - Aparece el **Banner Superior** de BetterHud (`ctm_boss_banner`) durante 6 segundos y un anuncio global con coordenadas exactas.
    - El jefe brilla con **Glowing** de su color (Cian / Azul oscuro / Dorado) visible a través de paredes.
    - En `/boss` aparece como **¡ACTIVO!** con coordenadas y luego su cooldown de **3 horas**.
    - modelo mal prosesado de el muky
    - ![](/home/elfr8d/.config/marktext/images/df79d756d7ce2b3627eb324b25b248d01179febb.png)
    - dela misma manera los demas y ademas de eso aun continuan con algunos sonidos de los mobs vanillas, de echo todos los mobs o jejes persobnalizados presenta este problema
      ![](/home/elfr8d/.config/marktext/images/4d8c24ae8f03b86383a97ad7163769b7ee018013.png)![](/home/elfr8d/.config/marktext/images/93eb7bac63e2b3bd39db2f8ca86f77026956f1d0.png)

- [ ] **11.2 Spawnear los 3 Mini-Jefes**

  - **Comandos:**
    ```text
    /ctm spawnboss chullachaqui
    /ctm spawnboss supay_azufre
    /ctm spawnboss centinela_vacio
    ```
  - **Resultado esperado:** Cada uno aparece con su modelo 3D (`chullachaqui`, `supay_nether`, `void_sentinel`), Glowing temático, anuncio local (120m) y ataques telegrafiados con audio.
  - spawnean pero sus textura igual estan mal

- [ ] **11.3 Loot instanciado hacia `/recompensas`**

  - **Acción:** Derrota a uno de los Jefes Mayores haciendo al menos `5%` del daño (puedes usar `ctm:inti_relic_sword`) y luego abre `/recompensas`.
  - **Resultado esperado:** El jefe reproduce su audio `.death` y tu botín instanciado (ej. `ctm:muki_osmium_heart`, `ctm:smithing_template_andino`, lingotes) aparece en **`/recompensas`** listo para reclamar sin que nadie te lo robe.
  - mate me dio el llot en mi inbetario !![](/home/elfr8d/.config/marktext/images/f2ea47fa12dd6697600f88af1d21ecf75de3d1f1.png)[](/home/elfr8d/.config/marktext/images/a158cab4eac33d00e7ba29513a5753ccbf0b8c69.png)
  - ![](/home/elfr8d/.config/marktext/images/3ec5a89d7c92061be79309f3bf200d6aeea32796.png)

- [ ] **11.4 Mobs exclusivos de La Rinconada (3 modelos 3D)**

  - **Acción:** Explora fuera de la Cúpula Blanca en `ctm:la_rinconada` (o espera spawns nocturnos/subterráneos).
  - **Resultado esperado:** Los mobs hostiles naturales en La Rinconada aparecen con sus rigs 3D de BetterModel (`minero_congelado`, `golem_escarcha`, `espectro_altura`) y audios custom.
  - tienen el mismo problema de texturas

---

## 12. Verificación Rápida de Audio y Cierre Limpio

- [x] **12.1 Prueba directa de eventos de sonido clave**

  - **Comandos:**
    ```text
    /playsound ctm:event.boss_warning master @s
    /playsound ctm:event.rank_up master @s
    /playsound ctm:boss.tunche.whistle master @s
    /playsound ctm:entity.charged_creeper.explode master @s
    ```
  - **Resultado esperado:** Los 4 sonidos se escuchan nítidos y sin errores en consola.
  - 

- [x] **12.2 Orden de recarga en caliente (si editas configs)**

  - **Comandos (en consola, estrictamente en este orden):**
    ```text
    bettermodel reload
    betterhud reload
    ce reload all
    ```
  - **Resultado esperado:** Las 3 recargas finalizan sin `ERROR` ni advertencias de texturas/fuentes faltantes.

- [x] **12.3 Apagado limpio obligatorio (NUNCA `kill -9`)**

  - **Comando (en consola del servidor):**
    ```text
    stop
    ```
  - **Resultado esperado:** `ChichaTuMinecraftCore deshabilitado limpiamente.` y el proceso de Java termina guardando mundos y SQLite `ctm.db` sin corrupción.

---

## 13. Cuadros de Imágenes y GIFs (`CustomFrames` · `/cuadro`)

- [ ] **13.1 Crear cuadro estático y GIF animado con cobro Vault**
  - **Acción:** Coloca una pared de `2×2` Item Frames (o Glow Item Frames), mírala directamente y ejecuta:
    ```text
    /cuadro crear foto1 <URL_PNG_O_JPG> 2 2
    /cuadro lista
    ```
  - **Resultado esperado:** Descuenta `2,000 S/` (`500 S/ × 4` bloques), renderiza la imagen sin congelar los TPS y `/cuadro lista` muestra `1/2 cupos`.

- [ ] **13.2 Verificar límite estricto (2/2), anti-SSRF, eliminación y persistencia**
  - **Comandos:**
    ```text
    /cuadro crear hack http://127.0.0.1:8163/test.png 1 1
    /cuadro crear gif1 <URL_GIF_ANIMADO> 2 2
    /cuadro crear tercero <URL_PNG> 1 1
    /cuadro eliminar foto1
    /cuadro reload
    ```
  - **Resultado esperado:** `127.0.0.1` es bloqueado por Anti-SSRF; el 3er cuadro es bloqueado (salvo con permiso `customframes.bypass.limit`); al eliminar o romper cualquier marco se limpia el mural, se libera 1 cupo (`1/2`) y se aplica reembolso configurable; al reiniciar el servidor los cuadros activos reaparecen desde caché binaria `.cfbin.gz` sin volver a descargar la URL.

---

## 14. Celular In-Game (`ctm:celular` · 5 Fondos `/fondo` · Apps y Paper 26.3 Dialogs)

- [ ] **14.1 Ítem 3D inicial y cambio de los 5 fondos de pantalla**
  - **Comandos / Acción:** Al entrar por primera vez (o ejecutando `/cel` o hablando con Pedro Castillo) recibes el ítem 3D **Celular Chicha** (`ctm:celular`). Haz clic derecho en la mano y prueba cambiar fondos:
    ```text
    /fondo jenny
    /fondo andino
    /fondo chicha
    /fondo nether
    /fondo oscuro
    ```
  - **Resultado esperado:** El celular se ve en 3D en la mano, abre por defecto en el tema **oscuro pixel-art** (`gui_cel_home_oscuro`), y `/fondo <tema>` (o la app **Ajustes**) cambia y guarda el fondo en SQLite.

- [ ] **14.2 Apps nuevas con formularios nativos Paper 26.3 (`Dialog API`) y unificación de menús**
  - **Acción:** Desde la pantalla del Celular (`/cel` o `/menu`) prueba:
    1. **Whasacarft:** selecciona un jugador conectado y envía un DM desde el formulario nativo.
    2. **Crepy Bank (Yape):** transfiere `S/` a un amigo desde el formulario y verifica el historial en SQLite.
    3. **Habla Pe:** publica un anuncio con `#Comercio` y coordenadas adjuntas.
    4. **Ubicatepe:** crea un checkpoint y activa el rastreador GPS en ActionBar.
    5. **Cofre de Ender:** verifica cobro de `250 S/` con rango `< N4` y acceso **GRATIS** desde `N4`.
    6. **Ender Drive:** pide TP al Spawn (`15 S/`), verifica los `5s` quieto (cancelación sin cobro al moverse o recibir daño, bloqueo en PvP y bloqueo en La Rinconada fuera de la Cúpula Blanca).
    7. **Cuadros y GIFs:** abre el formulario Dialog para crear/eliminar un cuadro sin recordar comandos.
    8. **Apps CTM unificadas:** abre Tienda, Jobs, Rangos, Parcelas, Jefes, Botín/Mercado y Wiki/Glosario y confirma que el botón **Volver** regresa al inicio del Celular.
