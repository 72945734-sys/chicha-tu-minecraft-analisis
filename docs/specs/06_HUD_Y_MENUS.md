# Especificación 06 — HUD en Pantalla (`BetterHud`) y Suite de Interfaces Custom (`CraftEngine` + `UI_UX_RULES.md`)

> **Versión:** v2.1 (Auditada) · **Guía obligatoria aplicada:** Todas las pantallas, tooltips, colores, estados y flujos de clics cumplen estrictamente [UI_UX_RULES.md](../UI_UX_RULES.md) adaptados a Minecraft Vanilla 26.3.

---

## 1. Traducción de `UI_UX_RULES.md` a Interfaces de Minecraft

| Principio de `UI_UX_RULES.md` | Aplicación concreta en **Chicha tu Minecraft** |
| :--- | :--- |
| **Regla de los 3 pasos** | Toda tarea principal (subir rango, entrar a La Rinconada, comprar bloque de protección en `/parcelas`, reclamar loot, consultar el Glosario, subir un Job) se completa en **≤ 3 clics** desde `/menu` (siempre accesible por comando). |
| **Ley de Hick (5–7 ítems máx.)** | El Menú Central (`/menu`) tiene exactamente **7 secciones principales** bien espaciadas en 1 fila central limpia (dentro del límite exacto de 5–7 ítems, cero saturación). |
| **Jerarquía de acciones (1 CTA primario)** | Solo **1 botón primario** destacado (dorado/verde) por vista o modal (abajo a la derecha); `Volver` / secundarios discretos abajo a la izquierda; acciones destructivas/compras caras (`≥15,000 S/`) en rojo y con **modal de confirmación explícita**. |
| **Regla 60-30-10 & Espacio en blanco** | Texturas GUI custom (`176×167` y `176×221`, medidas exactas de `ContainerScreen` 26.3): **60%** fondo pizarra oscura (`#18141E`), **30%** contenedores/ranuras (`#2A2338`), **10%** acento oro inca / cobalto (`#EAB308` / `#38BDF8`). Sin "paneles de vidrio" basura tapando espacios limpios. Máx. **3–4 datos clave** por tooltip. |
| **Estados obligatorios** | Toda GUI implementa: **Loading** (ítem reloj mientras consulta async), **Empty State** (ícono + mensaje + CTA útil, ej. *"Sin recompensas → Ver radar de Jefes en /boss"*), **Error / Disabled** (ícono gris/rojo con causa exacta + acción sugerida: *"Te faltan 3,200 S/ — Usa /jobs"*), **Feedback** (sonidos Vanilla limpios para éxito/clic/error sin audio custom de clic UI + `ctm:event.rank_up` al ascender de rango + mensaje ActionBar). |
| **Tablas / Listas > 10 ítems** | Paginación fija en la última fila: `Slot 45: ← Anterior` · `Slot 48: Volver` · `Slot 49: Página X/Y` · `Slot 53: Siguiente →`. Moneda siempre alineada visualmente (`12,500 S/`). |
| **Contraste WCAG AA (≥4.5:1)** | Prohibido texto azul oscuro o gris oscuro sobre fondo oscuro. Paleta aprobada de texto: `#F8FAFC` (títulos), `#CBD5E1` (cuerpo), `#FACC15` (oro/moneda), `#38BDF8` (maná/info), `#4ADE80` (éxito/activo), `#F87171` (error/bloqueado). |
| **Cero escritura innecesaria** | Prohibido pedir escribir un nick si el servidor ya puede listarlo: 1) grilla clicable / `DialogInput.singleOption`; 2) botón *"Buscar con Tab"* (`suggestCommand` + `TabCompleter`); 3) texto manual solo como último recurso (ej. nombres nuevos, lemas, URLs, montos o fallback offline opcional). |

---

## 2. HUD Permanente en Pantalla (`BetterHud 2.2.0`)

Se **desactiva** el `test_hud` por defecto de BetterHud (vida/hambre vanilla se dejan limpias en pantalla) y se habilita el HUD oficial **`ctm_main_hud`** compuesto por 4 módulos limpios y sin saturar el campo visual:

| Módulo HUD | Ubicación en pantalla | Datos mostrados (`ChichaTuMinecraftCore` → BetterHud) | Visibilidad |
| :--- | :--- | :--- | :--- |
| **1. Barra de Maná** | Centro inferior, justo encima de la barra de XP (`gui: 50,100` · `pixel: -29,-52`) | Listener `ctm_mana` (`0.0–1.0`, 25 pasos) + sprite `mana_empty.png` (58×13) y `mana_bar.png` (40×5) con cristal azul cobalto | Siempre visible |
| **2. Indicador de Soroche / Frío** | Arriba a la izquierda de la Barra de Maná o lateral derecho medio | Listener `ctm_soroche` (`0.0–1.0`): icono de copo helado + barra de frío, o **icono verde de hoja de Coca** con temporizador si tiene Mate de Coca activo | **Solo visible dentro de `ctm:la_rinconada`** |
| **3. Tarjeta de Saldo y Rango** | Esquina superior derecha (`gui: 100,0`, margen `8px`) | Placeholder `%ctm_soles%` (ej. `S/ 14,250`) + `%ctm_rank%` (ej. `Curaca` / `Conquistador`) sobre placa semitransparente oscura (`60-30-10`) | Siempre visible (toggleable con `/hud`) |
| **4. Banner de Jefe Mayor** | Parte superior central (popup temporal de 6s en BetterHud) | Aviso inmediato + sonido custom `ctm:event.boss_warning` cuando spawnea un Jefe Mayor natural: *"⚡ ¡El Muki despertó en La Rinconada `[X, Y, Z]`!"* sin tapar el crosshair | Solo al spawnear un Jefe Mayor |
| **5. Buffs de Consumibles Peruanos** | Tira compacta junto al HUD inferior | Sprites `16×16` con contorno `#0D0A12` derivados de `05_CONSUMIBLES_PERUANOS/`: `hud_buff_mate_coca.png`, `hud_buff_inca_kola.png`, `hud_buff_ceviche.png` (`+10%` Jefes) y `hud_buff_causa_limena.png` + temporizador | Solo mientras el buff está activo |

---

## 3. Suite Completa de Interfaces Custom (`CraftEngine` GUI Textures)

Todas usan texturas PNG personalizadas servidas vía CraftEngine (`<shift:-8><image:ctm:gui_...>`) en 2 tamaños estandarizados (verificados en bytecode de `ContainerScreen` 26.3):
- **Compacta (3 filas = 27 slots, `176×167 px`, `ascent: 13`, `height: 167`)**: Menú Central (`/menu`), Parcelas y Clanes (`/parcelas`), Radar de Jefes y La Rinconada (`/boss`), **La Paisana Jacinta — Suministros (`gui_jacinta`)**, Las Cucardas (`gui_cucardas`), Modal de Confirmación (`gui_confirm`).
- **Extendida (6 filas = 54 slots, `176×221 px`, `ascent: 13`, `height: 221`)**: Tienda Oficial 2 Ramas + Vender (`/tienda`), Trabajos (`/jobs`), Rangos (`/rangos`), Glosario/Guía Interactivo (`/glosario`), Recompensas Instanciadas (`/recompensas`).

### 3.1 Menú Centralizado (`/menu`) — 27 Slots · Accesible por Comando · Ley de Hick (7 Secciones)
Textura: `ctm:gui_menu_central` (`176×167 px`). Accesible en cualquier momento escribiendo **`/menu`** (sin depender de ningún NPC).

```
Fila 1 (slots 0–8):   [ ] [ ] [ ] [ ] [Perfil/Saldo] [ ] [ ] [ ] [ ]
Fila 2 (slots 9–17):  [ ] [Rangos] [Jobs] [Tienda] [Parcelas] [Rinconada/Jefes] [Mercado/Loot] [Glosario] [ ]
Fila 3 (slots 18–26): [Libro Guía] [ ] [ ] [ ] [Ubicación: Las Cucardas] [ ] [ ] [ ] [Cerrar]
```

- **Slot 4 (Cabecera de Perfil):** Cabeza del jugador — 4 datos clave: Rango actual (Andino/Virreinal), Saldo `S/`, Clan (`BetterTeams`) y Maná máximo.
- **Slot 10 → Perfil y Rangos (`/rangos`):** Árbol de 5 niveles + botón para alternar Rama Andina / Virreinal.
- **Slot 11 → Trabajos (`/jobs`):** Desbloquear y subir los 6 Jobs (`400 × nivel S/`) + barra de tope diario personal escalable (`X / 6,000–12,000 S/`).
- **Slot 12 → Tienda Oficial (`/tienda`):** Estrictamente las 2 ramas de compra (Decorativos + Construcción estética) y pestaña `/vender`.
- **Slot 13 → Parcelas y Clanes (`/parcelas`):** Compra de bloques de protección nativos (`ctm:claim_10/25/50`), conteo de parcelas usadas y accesos de clan (`BetterTeams`).
- **Slot 14 → La Rinconada y Jefes (`/boss`):** Estado del Pase Minero, cuenta regresiva del reinicio 6:00 AM y radar/cooldown de 3h de los 3 Jefes Mayores (con coordenadas `[X, Y, Z]` en vivo si alguno está activo).
- **Slot 15 → Mercado y Recompensas (`/mercado` y `/recompensas`):** Mercado P2P entre jugadores (`8%/12%` tax) y cofre de loot instanciado pendiente (con badge numérico si hay botín sin reclamar).
- **Slot 16 → Glosario y Guía (`/glosario`):** La misma enciclopedia interactiva que abre **Pedro Castillo** y el **Libro Guía (`ctm:guia_del_servidor`)**.
- **Slot 18 (Footer izq.) → Libro Guía:** Recupera/abre el libro `ctm:guia_del_servidor`.
- **Slot 22 (Footer centro · `info` · `icon_cucardas.png`) → Ubicación Mega-Aldea "Las Cucardas":** Muestra las **coordenadas exactas `[X, Y, Z]`** de la Mega-Aldea en el Overworld, distancia en bloques y dirección cardinal desde el jugador, más tu progreso actual de corazones extra (`0/3` a `3/3 ♥`). Al hacer clic, imprime las coordenadas en el chat para ubicarse rápido (sin violar la Ley de Hick de 7 secciones en la fila principal).
- **Slot 26 (Footer der.) → Cerrar:** Cierra el menú limpiamente.

### 3.2 Glosario y Guía Interactiva (`/glosario`, Pedro Castillo y Libro `ctm:guia_del_servidor`) — 54 Slots
Textura: `ctm:gui_glosario` (`176×221 px`).  
Se abre de 3 formas idénticas: haciendo **clic derecho en el Libro Guía (`ctm:guia_del_servidor`)**, hablando con **Pedro Castillo** en el Spawn, o desde `/menu` / `/glosario`. Diseñado para que **ningún amigo necesite salir de Minecraft a leer documentos externos**; cada entrada tiene máx. 4 líneas claras ordenadas en **8 capítulos**:
1. **Minerales y Alturas:** Dónde encontrar Cobalto, Titanio, Tungsteno, Osmio e Iridio (`raw_*`), qué pico requiere cada uno y cuáles aceptan Fortune.
2. **Armaduras y Clases:** Resumen visual de Ligera (Titanio), Pesada (Tungsteno), Mágica (Cobalto) y Reliquia (Iridio), recetas T2/T3 en Mesa de Herrería y regla del techo de `30 HP`.
3. **Armas Elementales y Maná:** Cómo usar `Shift + Clic Derecho`, costos de Maná, escalado PvP `65%` y tabla de crafteo.
4. **La Rinconada, Soroche y Reinicio 6:00 AM:** Cómo comprar el Pase Minero con La Paisana Jacinta, efecto del frío, Mate de Coca, aviso de las 05:30 AM y **pérdida permanente de lápidas al reiniciar**.
5. **Jefes Mayores, Cooldown 3h y Loot Instanciado:** Spawn natural raro en su hábitat, cooldown individual de `3 horas`, `Glowing` visible a través de paredes, aviso global de coordenadas `[X, Y, Z]`, umbral `≥5%` daño y cobro en `/recompensas`.
6. **Economía, Jobs y Rangos:** Jobs (`400 × nivel S/` + tope diario personal `6,000 → 12,000 S/`), `/tienda` en 2 ramas, `/vender` (`5,000 S/`), `/mercado` (`8%/12%`) y beneficios de `Chasqui→Inca` / `Hidalgo→Virrey`.
7. **Parcelas, Clanes y Lápidas PvP:** Bloques nativos `10×10 / 25×25 / 50×50` en `/parcelas`, fuego amigo OFF en clan y regla exacta de lápida (`15m privado → 5m público → 20m desaparece`).
8. **Consumibles y Las Cucardas:** Efectos de Mate de Coca, Inca Kola, Ceviche, Causa, **ubicación exacta `[X, Y, Z]` de la Mega-Aldea Las Cucardas** en el Overworld, el bono de hasta `+3` corazones (`+6 HP`) hasta morir y el estado cosmético `"Deslechado"`.

### 3.3 Resto de Interfaces Custom de la Suite (11 Vistas en Total)
| Interfaz / Comando | Textura CraftEngine | Contenido y Controles (`UI_UX_RULES.md`) |
| :--- | :--- | :--- |
| **La Paisana Jacinta (NPC)** | `ctm:gui_jacinta` (`176×167`) | Suministros de Altura en La Rinconada: `Row 0` con `Pase Minero`, info de altura/Soroche y cuenta regresiva `6:00 AM`; `Row 1` con los **4 consumibles peruanos** (`Mate de Coca`, `Inca Kola`, `Ceviche`, `Causa Limeña`) en cols `1, 3, 5, 7`; `Row 2` con Guía, 1 CTA primario **"Volver al Spawn Seguro"** (`Slot 22`) y Cerrar. |
| **Rangos (`/rangos`)** | `ctm:gui_rangos` (`176×221`) | 5 niveles en línea horizontal (bloqueado / actual / disponible), 1 CTA primario **"Ascender a Nivel X"** abajo a la derecha (reproduce sonido custom `ctm:event.rank_up`), botón secundario **"Cambiar Rama (Andina ↔ Virreinal)"** abajo a la izquierda. |
| **Trabajos (`/jobs`)** | `ctm:gui_jobs` (`176×221`) | Los 6 trabajos como tarjetas limpias (Nivel, Multiplicador actual, XP y costo `400 × nivel S/`), barra de tope diario personal (`X / 6,000–12,000 S/`) y CTA de desbloqueo/mejora. |
| **Tienda Oficial (`/tienda`)** | `ctm:gui_tienda` (`176×221`) | Pestañas arriba estrictamente: **`Decorativos`** · **`Construcción`** · **`Vender`**, paginación abajo, clic izq. compra ×1 / Shift+clic ×16, **modal de confirmación** para compras `≥ 15,000 S/`. |
| **Parcelas y Clanes (`/parcelas`)** | `ctm:gui_parcelas` (`176×167`) | Compra de los 3 bloques nativos (`Hito 10×10`, `Apacheta 25×25`, `Monolito 50×50`), parcelas activas vs límite de rango, estado de clan (`BetterTeams`) y confirmación para `≥ 15,000 S/`. |
| **La Rinconada y Jefes (`/boss`)** | `ctm:gui_bosses` (`176×167`) | 3 tarjetas de Jefes Mayores (`El Muki`, `El Tunche`, `Amaru`) mostrando estado (**Disponible para spawn natural**, **En cooldown 3h** con tiempo restante, o **¡ACTIVO en `[X, Y, Z]`!**) + tarjeta de La Rinconada (Pase Minero + cuenta regresiva 6:00 AM + CTA **"Viajar al Campamento"**). |
| **Recompensas (`/recompensas`)** | `ctm:gui_recompensas` (`176×221`) | Muestra el loot instanciado de jefes. **Empty State obligatorio** si está vacío con botón directo a `/boss`. CTA único **"Reclamar Todo"**. |
| **Las Cucardas (NPC)** | `ctm:gui_cucardas` (`176×167`) | Estilo tradeo temático (compartido por los 12–18 NPCs de la Mega-Aldea): cabecera `Slot 4` (`icon_cucardas.png`) con corazones extra actuales (`0/3` a `3/3`), estado `"Deslechado"`, probabilidad `10%` de `+0.5 ♥`, costo `1,000 S/`, `Slot 18` con reglas + coordenadas `[X, Y, Z]` de la plaza y 1 CTA **"Solicitar Servicio"**. |
| **Modal Confirmación** | `ctm:gui_confirm` (`176×167`) | Reutilizable para compras grandes (`≥15,000 S/`), ascenso de rango o acciones irreversibles: ítem resumen al centro, **Confirmar** (verde) derecha, **Cancelar** (rojo) izquierda. |

---

## 4. Celular Modular y Wiki Interactiva (Bloques 7A–7B)

- **Layout Angosto de 5 Columnas (`cols 2..6`):** Todas las pantallas del Celular (`/cel`) y sus sub-apps se renderizan exclusivamente dentro de las columnas visibles `2..6` (`filas 0..4`) con el **Dock persistente en fila 5** (`47: ◀ Atrás`, `49: ⌂ Inicio`, `51: ✖ Cerrar`) respaldado por `NavHistory`.
- **Wiki Interactiva Completa en el Celular:** La app **Wiki** abre un índice navegable de **10 capítulos** dentro del propio teléfono (`Primeros Pasos y Celular`, `Economía/Crepy Bank/Tienda`, `Mercado P2P`, `Jobs y Clandestinos`, `Forja RPG/Rarezas/14 Efectos`, `Ruleta/Pozo/Libros +1`, `La Rinconada/Gran Recompensa/Bosses`, `Social/Viajes/Cosméticos`, `Genética Botánica` y `Clanes y Parcelas`), permitiendo volver al índice con `◀ Atrás`.
- **App de Clanes (Slot 13, fila Social):** Gestión 100% visual sobre `BetterTeams` (`/clan`) sin escribir nicks: crear/explorar clanes, aceptar invitaciones, miembros (promover/degradar/título/expulsar/banear), invitar desde cabezas online o botón *"Buscar con Tab"*, baneados, home/anchor, alianzas, selector visual de color, ajustes, sync en vivo de parcelas y nametags visibles sobre la cabeza aun con `/hud` activo.
- **Apps Sociales, Viajes y Cosméticos:** Incluye *Whasacraft* (`/whasachat` / `salir`), *Ubícate P* (iconos por checkpoint), *Ender Drive* (TP y TP inverso), *Mesa de Crafteo* portátil (Rango N2+) y *Cosméticos* híbridos (`S/` + Rango N1–N5, sigilo y `/particulas`).
