# Documentación Oficial — Chicha tu Minecraft

Índice centralizado y actualizado de arquitectura, diseño, economía, operación en producción VPS y hojas de ruta activas del proyecto.

---

## 1. Arquitectura, Diseño y Economía Viva

| Documento | Descripción |
| :--- | :--- |
| **[CONTEXT.md](CONTEXT.md)** | Contexto maestro v3.0: stack en producción, plugins activos, catálogo 3D/audio y reglas inviolables |
| **[SERVER_GDD.md](SERVER_GDD.md)** | Documento Maestro de Diseño (identidad peruana Vanilla+, progresión T0–T3 y pilares de juego) |
| **[GUIA_ECONOMIA.md](GUIA_ECONOMIA.md)** | Referencia completa de `economy.yml` (`/ctm reload`), precios, topes, jobs, rangos y tarifas |
| **[UI_UX_RULES.md](UI_UX_RULES.md)** | Reglas obligatorias de interfaz (60-30-10, Ley de Hick, grilla `18×18`, confirmación `≥ 15,000 S/`) |
| **[GUIA_PRUEBAS_QA.md](GUIA_PRUEBAS_QA.md)** | Checklist integral de validación funcional y pruebas QA en servidor |

---

## 2. Producción VPS y Planes Técnicos Activos

| Documento | Descripción |
| :--- | :--- |
| **[DEPLOY_VPS.md](DEPLOY_VPS.md)** | Guía operativa de aprovisionamiento, seguridad No-Premium, recargas y mantenimiento en VPS Linux |
| **[BITACORA_DESPLIEGUE_VPS.md](BITACORA_DESPLIEGUE_VPS.md)** | Registro auditado de versiones exactas instaladas y ajustes realizados en `/opt/chicha-mc` |
| **[PLAN_AUDITORIA_ANTI_EXPLOIT.md](PLAN_AUDITORIA_ANTI_EXPLOIT.md)** | **Ejecutado (`2026-12-10`):** auditoría de 15 vectores anti-exploit y blindaje completado en 3 fases |
| **[PLAN_MERCADO_P2P.md](PLAN_MERCADO_P2P.md)** | **Próxima feature:** diseño técnico de la app unificada `/mercado` (Ventas + Encargos) en el Celular |
| **[SPEC_SORCERY.md](SPEC_SORCERY.md)** | **Especificación v1.0:** profesión `sorcerer`, lenguaje rúnico (VM/compilador), T1–T5, círculos multicapa y sinergia Herrero |
| **[PLAN_PVP_REQUISITORIADO_Y_LEY.md](PLAN_PVP_REQUISITORIADO_Y_LEY.md)** | **Especificación v1.0 (lista para implementar):** daño mágico PvP (`100%` duelo / `45%` libre sin cap), Requisitoriado con deuda negativa, rework de `Choro`/`Asesino` y nuevo oficio `Rondero`/`Policía` |

---

## 3. Especificaciones Base por Subsistema (`docs/specs/`)

1. **[01_MINERALES_Y_CONSUMIBLES.md](specs/01_MINERALES_Y_CONSUMIBLES.md)** — 5 metales custom, bloques de protección (`10×10`, `25×25`, `50×50`), construcción peruana, muebles 3D y consumibles.
2. **[02_ARMAS_Y_ARMADURAS.md](specs/02_ARMAS_Y_ARMADURAS.md)** — 4 sets de armadura (T2 + Reliquia T3), 8 armas/herramientas elementales, maná y techo de `30 HP`.
3. **[03_JEFES_Y_ENEMIGOS.md](specs/03_JEFES_Y_ENEMIGOS.md)** — 3 Jefes Mayores, 3 Mini-Jefes, mobs de La Rinconada y botín instanciado (`/recompensas`).
4. **[04_ECONOMIA_TIENDAS_Y_NPCS.md](specs/04_ECONOMIA_TIENDAS_Y_NPCS.md)** — Jobs, oficios clandestinos (Choro/Asesino), `/tienda`, `/vender`, lápidas, Las Cucardas, Cuyes, Esqueletos Chamos y Monturas.
5. **[05_COMPATIBILIDAD_26_3_Y_RINCONADA.md](specs/05_COMPATIBILIDAD_26_3_Y_RINCONADA.md)** — Matriz Paper 26.3, dimensión `ctm:la_rinconada`, Soroche y reinicio diario 6:00 AM PET.
6. **[06_HUD_Y_MENUS.md](specs/06_HUD_Y_MENUS.md)** — BetterHud, menús GUI CraftEngine, Celular Chicha y Tab/Scoreboard.
