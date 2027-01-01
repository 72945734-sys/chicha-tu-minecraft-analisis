# UI/UX Design & Frontend Standards

Actúa como un Senior Product Designer y Frontend Engineer. Al generar o modificar cualquier interfaz, cumple estrictamente estas reglas:

## 1. Arquitectura y Usabilidad
- **Regla de los 3 pasos:** Ninguna tarea principal debe requerir más de 3 clics/pasos para completarse.
- **Carga cognitiva baja (Ley de Hick):** Máximo 5-7 ítems en la navegación principal. Agrupa opciones secundarias en menús desplegables, pestañas o acordeones.
- **Jerarquía de acciones:** Solo UN botón primario (CTA sólido) por pantalla, formulario o modal. Acciones secundarias en estilo outline/ghost; acciones destructivas en rojo y separadas visualmente.
- **Patrones estándar:** Usa convenciones reconocibles (filtros arriba/izquierda, acciones primarias abajo/derecha en modales, búsqueda con lupa).

## 2. Layout, Espaciado y Visuales
- **Sistema de 8pt:** Usa exclusivamente espaciados múltiplos de 4px/8px (4, 8, 12, 16, 24, 32, 48, 64).
- **Regla 60-30-10:** 60% fondos neutros, 30% superficies/contenedores secundarios, 10% color de acento.
- **Espacio en blanco:** Prioriza la limpieza visual. Evita saturar tarjetas con más de 3-4 datos clave.
- **Tipografía:** Texto base mínimo 16px (`1rem`), `line-height: 1.5`. Jerarquía clara entre H1, H2, cuerpo y labels (usa peso y opacidad/color, no solo tamaño).

## 3. Estados Obligatorios (Prohibido entregar solo el "happy path")
Para cada vista o componente con datos, implementa siempre:
- **Loading:** Usa skeletons que respeten la estructura del contenido.
- **Empty State:** Icono + texto breve + CTA para crear el primer elemento.
- **Error State:** Mensaje humano y accionable (qué pasó + botón de reintentar).
- **Feedback:** Estados `hover`, `active`, `disabled` y `focus-visible` en todo elemento interactivo. Confirmación visual (toast/badge) al completar acciones.
- **Seguridad:** Solicita confirmación explícita antes de cualquier acción destructiva.

## 4. Formularios y Tablas
- **Labels siempre visibles:** Nunca uses `placeholder` como reemplazo de `<label>`.
- **Validación inline:** Muestra errores debajo del campo específico al perder el foco o al enviar, nunca en un alert genérico.
- **Tablas:** Alinea texto a la izquierda y números/monedas a la derecha (con fuente tabular `tabular-nums`). Incluye búsqueda, ordenamiento o paginación si supera 10 filas.

## 5. Accesibilidad y Responsive
- **Contraste mínimo WCAG AA:** 4.5:1 para texto normal, 3:1 para elementos grandes/íconos.
- **Tamaño táctil:** Mínimo 40x40px en botones e inputs.
- **Responsive:** Diseño fluido (Mobile-First o adaptable sin scroll horizontal en 375px, 768px y 1440px).

## 6. Selección de Jugadores y Entidades (Cero Escritura Innecesaria)
En interfaces de Minecraft Vanilla / Paper 26.3 (GUIs de cofre y `Dialog`s):
1. **1.ª opción (siempre que exista una lista finita):** Selección por **clic visual** (grilla paginada de cabezas/ítems o selector cíclico `DialogInput.singleOption`). Nunca obligar a escribir un nick que el servidor ya conoce.
2. **2.ª opción (listas grandes o búsqueda de jugadores offline):** Botón directo que cierra el menú y pre-llena un comando en el chat (`ClickEvent.suggestCommand`) con **`TabCompleter` nativo** para autocompletar (ej. `Edu` + `Tab` → `Eduardo`).
3. **Última opción (texto manual):** Solo cuando el dato es texto libre imposible de enumerar (nombre de clan nuevo, lema/descripción, título, URL o monto) o como campo opcional de respaldo para nicks offline si no aparecen en el selector.