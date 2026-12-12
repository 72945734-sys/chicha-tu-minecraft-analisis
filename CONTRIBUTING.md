# Guía de Colaboración — Chicha tu Minecraft (Linux ↔ Windows)

Esta guía define el flujo de trabajo para desarrollar en equipo entre **Linux** y **Windows** sin conflictos de saltos de línea, sin pisar bases de datos locales y manteniendo el repositorio limpio.

---

## 1. Configuración Inicial (una sola vez)

1. Verifica que tengas **JDK 25** instalado:
   ```bash
   java -version
   ```
2. Configura tu identidad Git (si aún no la tienes):
   ```bash
   git config --global user.name "Tu Nombre"
   git config --global user.email "tu-correo@ejemplo.com"
   ```
3. **Saltos de línea:** El archivo `.gitattributes` del repositorio fuerza automáticamente `LF` en código/YAML/scripts `.sh` y `CRLF` en `.bat`. No necesitas cambiar configuraciones manuales de fin de línea.

---

## 2. Flujo Diario Recomendado

1. **Antes de empezar a trabajar, siempre actualiza tu copia:**
   ```bash
   git pull origin main
   ```
2. **Divide tareas por módulo** cuando trabajen al mismo tiempo para evitar conflictos:
   - Ejemplo: una persona trabaja en `plugin-core/` y la otra en `custom-frames/`, `assets-source/` o `server-local/plugins/CraftEngine/resources/`.
3. **Compila y prueba respetando el orden de dependencias (`custom-frames` primero, luego `plugin-core`):**
   - Linux: `cd custom-frames && ./gradlew test deployPlugin --no-daemon && cd ../plugin-core && ./gradlew test deployPlugin --no-daemon`
   - Windows: `cd custom-frames; .\gradlew.bat test deployPlugin --no-daemon; cd ..\plugin-core; .\gradlew.bat test deployPlugin --no-daemon`
4. **Sube cambios agrupados por objetivo** (no un commit por cada prueba suelta):
   ```bash
   git status
   git add <archivos>
   git commit -m "feat(economy): ajusta precios de monturas y tienda"
   git push origin main
   ```

---

## 3. Reglas Obligatorias del Proyecto

- **Nunca subas archivos de estado en vivo:** `.gitignore` ya bloquea `world*/`, `*.db`, `*.jar` (salvo `gradle-wrapper.jar`), `logs/` y `backups/`. Nunca uses `git add -f` sobre esos archivos.
- **No uses rutas absolutas de tu PC** en scripts de `tools/` ni en Java. Usa siempre `Path(__file__).resolve().parent.parent` en Python o rutas relativas al proyecto.
- **Balanceo de economía:** consulta **[docs/GUIA_ECONOMIA.md](docs/GUIA_ECONOMIA.md)** para ubicar cada precio, tope o fórmula y cómo aplicarlo.
- **Estética Vanilla+:** texturas `16×16` con alpha binario `{0, 255}`, **prohibido `#000000` puro**, audio `.ogg` MONO `44.1 kHz`.
- **Recarga segura en Paper 26.3:**
  1. Detén el servidor siempre con `stop` (nunca `kill -9`).
  2. Al recargar assets/modelos usa el orden exacto:
     `bettermodel reload` → `betterhud reload` → `ce reload all`
