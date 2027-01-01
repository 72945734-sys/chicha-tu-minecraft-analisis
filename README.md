# Chicha tu Minecraft (Paper 26.3 Vanilla+ RPG)

Monorepo oficial de **Chicha tu Minecraft**, un servidor Survival Semi-Vanilla RPG de temática peruana diseñado para **clientes 100% Vanilla (Minecraft Java 26.3)** sin mods, integrando Resource Pack automatizado (`CraftEngine` + `BetterModel` + `BetterHud`), plugins propios en Java 25, economía viva y sistemas RPG completos.

---

## Stack Técnico

| Componente | Versión / Tecnología |
| :--- | :--- |
| **Motor** | Paper `26.3` (`data_major: 121`, `resource_major: 97.1`, `Spark` nativo) |
| **Lenguaje y Build** | Java `25` (Temurin LTS) · Gradle `9.1.0` (Wrapper incluido) |
| **Base de datos** | SQLite embebido (`ctm.db`, `customframes.db`) |
| **Resource Pack & 3D** | CraftEngine CE `26.11` · BetterModel `3.8.0` · BetterHud `2.2.0` · PacketEvents `2.14.0` |
| **Seguridad No-Premium** | Whitelist nativa por nick (`/ctm wl`) · AuthMeReloaded `6.0.1` · SkinsRestorer · CoreProtect |
| **Economía y Permisos** | Moneda Soles (`S/`) vía VaultUnlocked + EssentialsX · LuckPerms · WorldGuard · BetterTeams |

---

## Estructura del Repositorio

```text
chicha-tu-minecraft/
├── custom-frames/       # Plugin propio: CustomFrames (murales PNG/JPG/GIF con límite escalable por rango)
├── plugin-core/         # Plugin principal: ChichaTuMinecraftCore (economía viva, rangos, jobs, jefes, celular, monturas)
├── assets-source/       # Fuente maestra autocontenida (texturas 16×16, modelos 3D .bbmodel/.json, audios .ogg y skins)
├── datapack-world/      # Datapack de generación de mundo y dimensión ctm:la_rinconada
├── server-local/        # Configuraciones del servidor y scripts de arranque (Linux .sh / Windows .bat)
├── tools/               # Empaquetado VPS (package_prod.sh, backup_vps.sh) y generadores Python 3D/2D
├── docs/                # Documentación oficial, contexto maestro, economía, operación VPS y planes activos
├── CONTRIBUTING.md      # Guía de colaboración Linux ↔ Windows
└── README.md            # Este documento
```

---

## Instalación y Compilación (Linux y Windows)

### 1. Requisitos previos
- **JDK 25** instalado y disponible en `PATH` (`java -version`).
- **Git** instalado.

### 2. Clonar el repositorio
```bash
git clone https://github.com/72945734-sys/chicha-tu-minecraft.git
cd chicha-tu-minecraft
```

### 3. Copiar los `.jar` externos en `server-local/` (solo la primera vez)
Por política de repositorio, Git no almacena binarios de terceros ni mundos (`*.jar`, `world*/`, `*.db`, `dist/` están en `.gitignore`). Coloca `paper-26.3.jar` en `server-local/` y los plugins de terceros en `server-local/plugins/` (ver lista exacta de versiones en **[docs/BITACORA_DESPLIEGUE_VPS.md](docs/BITACORA_DESPLIEGUE_VPS.md)**).

### 4. Compilar y desplegar ambos plugins propios *(respetar orden estricto)*
> **Importante:** `custom-frames` debe compilarse **antes** que `plugin-core`, ya que el Celular (`PhoneManager`) enlaza contra `CustomFrames.jar`.

**Linux / macOS:**
```bash
cd custom-frames && ./gradlew test deployPlugin --no-daemon
cd ../plugin-core && ./gradlew test deployPlugin --no-daemon
```

**Windows (PowerShell):**
```powershell
cd custom-frames; .\gradlew.bat test deployPlugin --no-daemon
cd ..\plugin-core; .\gradlew.bat test deployPlugin --no-daemon
```
Para generar el paquete limpio de producción (`dist/ctm-prod.tar.gz`) o sincronizar al VPS sin sobrescribir datos vivos:
```bash
./tools/package_prod.sh
```

### 5. Arrancar y operar el servidor
- **Linux:** `./server-local/run_server.sh`
- **Windows:** `server-local\run_server.bat`

> **Operación segura:** detén siempre Paper con `stop` (nunca `kill -9`). Al recargar recursos/modelos usa siempre el orden estricto:
> `bettermodel reload` → `betterhud reload` → `ce reload all`

---

## Comandos Principales del Servidor

| Comando | Descripción |
| :--- | :--- |
| `/cel` (`/menu`) | Abre el Celular Chicha (12 apps + Ajustes, vista angosta/ancha `/cel modo`, **Wiki interactiva 8 capítulos**, Whasacraft `/whasachat`, Ubícate P con GPS + TP Ender Drive, Crepy Bank + **La Tinka**, Mesa portátil N2+, Cuadros, Monturas y Cosméticos) |
| `/tienda` · `/vender` | Tienda oficial (Decorativos 3D y rama Construcción solo compra, sin ítems de granjas) y venta dinámica diaria con recuperación del `25%` cada `24h` |
| `/mercado` | Mercado P2P entre jugadores: ventas directas por lote fijo, **ofertas privadas**, editar precio, retirar seguro y encargos con *escrow* (`vender <precio_total> [jugador]`, `buscar`, `misventas`, `encargos`, `misencargos`, `encargar`; impuesto `8%/12%`) |
| `/jobs` · `/choro` · `/asesino` · `/bounty` | 5 oficios base + **Herrero** (2 jobs base Nv.3) + 2 clandestinos (3 jobs base Nv.3, ventana vulnerable `20m`) |
| `/forja` · `/recetas` | Forja RPG (Shift+Clic Der. en Yunque): escalera Early/Mid/Late, **Reforja 40%** preservando encantamientos (`+1`), 4 rarezas y 14 efectos; visor público `/recetas` |
| `/tinka` · `/ruleta` | **La Tinka Chicha** (pozo semanal Sábados 21:00 PET + boletos extra) y **Ruleta** diaria (`12:00–21:30` apuestas, `22:00` sorteo, mín. `2` jugadores y `S/ 500`, `5%` comisión, **Libros +1**) |
| `/rangos` · `/parcelas` | Árbol nobiliario Andino/Virreinal (N1–N5) y bloques nativos de protección (`10×10`, `25×25`, `50×50`) |
| `/boss` · `/recompensas` | Radar de Jefes Mayores, protección inicial `4h`, **Amuleto Anti-Boss**, mobs **Gran Recompensa** y buzón `/recompensas` |
| `/particulas` · `/hud` · `/fondo` | Control anti-lag de partículas de terceros (respetan sigilo), toggle de HUD y tema visual del Celular |
| `/glosario` · `/tumba tp` · `/cuadro` | Enciclopedia `/glosario` (Pedro Castillo/Libro Guía), TP a lápida (N5+) y murales PNG/JPG/GIF |
| `/ctm reload` · `/ctm wl` | Recarga en caliente `economy.yml` + `whitelist.yml` y administra la whitelist por nick (`ctm.admin`) |

---

## Documentación Oficial

Consulta el índice completo en **[docs/README.md](docs/README.md)**, destacando:
- **[Contexto Maestro del Proyecto](docs/CONTEXT.md)** y **[Documento de Diseño (GDD)](docs/SERVER_GDD.md)**.
- **[Guía Maestra de Economía](docs/GUIA_ECONOMIA.md)** y **[Despliegue / Operación VPS](docs/DEPLOY_VPS.md)**.
- **[Auditoría Anti-Exploit y Plan de Blindaje](docs/PLAN_AUDITORIA_ANTI_EXPLOIT.md)** y **[Plan App `/mercado` P2P](docs/PLAN_MERCADO_P2P.md)**.
- **[Guía de Colaboración (Linux ↔ Windows)](CONTRIBUTING.md)**.
