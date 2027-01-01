# Roles de Staff y Administración (LuckPerms) — Chicha tu Minecraft

Guía operativa lista para copiar y pegar en la **consola de Paper** (sin `/` al inicio si usas consola).  
Los roles respetan el sistema propio de placas nobiliarias (`Viajero` → `Inca`/`Virrey`) de `RankManager` y las etiquetas visuales de `ChatAndTabManager`.

---

## 1. Jerarquía de Roles

| Grupo LuckPerms | Peso | Etiqueta Chat/Tab | Hereda | Resumen de permisos |
|---|---:|---|---|---|
| `default` | `0` | *(solo placa nobiliaria)* | — | Jugador base (`ctm.player`, Essentials básico, SkinsRestorer, `customframes.use`). |
| `soporte` | `20` | `[Soporte]` | `default` | Whitelist `add`/`remove`/`list` (`ctm.whitelist`), AuthMe `changepassword`/`unregister`/`accounts`, `/whois`, `/helpop`, `/guiastaff`. |
| `builder` | `30` | `[Builder]` | `default` | Creativo/Espectador/Fly, WorldEdit, CoreProtect `inspect`, `customframes.bypass.limit`, `/guiastaff`. **Independiente** (se combina con `parent add`). |
| `mod` | `50` | `[Mod]` | `soporte` | Sanciones (`kick`, `mute`, `tempban`, `ban`, `unban`), vigilancia (`vanish`, `tp`, `tphere`, `invsee`), CoreProtect `lookup`/`rollback`/`restore`, `customframes.admin`. |
| `admin` | `80` | *(placa `badge_admin`)* | `mod`, `builder` | `ctm.admin`, `ctm.whitelist.toggle`, `/eco`, `WorldGuard`, `BetterTeams admin`, `FancyNpcs`, `Spark`. |
| `owner` | `100` | *(placa `badge_admin`)* | `admin` | Control total (`*`, `luckperms.*`, consola/OP). |

> **Importante — usa `parent add` / `parent remove` (NUNCA `parent set`):**  
> `parent set` borra los rangos nobiliarios N1–N5 asignados automáticamente por `RankManager`. Usa siempre `parent add <rol>` y `parent remove <rol>` para que cualquier miembro del staff pueda jugar Survival y subir de rango normalmente.

---

## 2. Etiquetas en Chat y TabList

`ChatAndTabManager` sobrescribe el formato de Chat y TabList con placas pixel-art (`<image:ctm:badge_*>`) y **no lee `meta setprefix` de LuckPerms**.  
Las etiquetas de staff se activan automáticamente mediante los nodos `ctm.role.*`:

- `ctm.role.soporte` → `[Soporte]` (conserva su placa nobiliaria)
- `ctm.role.builder` → `[Builder]` (conserva su placa nobiliaria)
- `ctm.role.mod` → `[Mod]` (conserva su placa nobiliaria)
- `ctm.admin` / `ctm.role.admin` / `ctm.role.owner` → placa `ctm:badge_admin`

Si un usuario tiene varios roles (ej. `mod` heredando `soporte`, o `soporte` + `builder`), solo se muestra la etiqueta de mayor prioridad para evitar duplicados.

---

## 3. Comandos de Configuración Inicial (Consola de Paper)

### 3.1. Grupo `soporte` (agregar jugadores + reiniciar contraseñas)
```text
lp creategroup soporte
lp group soporte setweight 20
lp group soporte parent add default
lp group soporte permission set ctm.role.soporte true
lp group soporte permission set ctm.staff true
lp group soporte permission set ctm.whitelist true
lp group soporte permission set authme.admin.changepassword true
lp group soporte permission set authme.admin.unregister true
lp group soporte permission set authme.admin.accounts true
lp group soporte permission set essentials.whois true
lp group soporte permission set essentials.helpop.receive true
```

> **NO otorgar a `soporte` ni a `mod`:**
> - `authme.admin.forcelogin` (permite entrar como otro jugador sin contraseña)
> - `ctm.whitelist.toggle` (permite apagar la whitelist con `/ctm wl off` o recargarla)
> - `ctm.admin` (otorga `/ctm give`, spawn de jefes, bypass de parcelas/tumbas)

### 3.2. Grupo `builder` (construcción)
```text
lp creategroup builder
lp group builder setweight 30
lp group builder parent add default
lp group builder permission set ctm.role.builder true
lp group builder permission set ctm.staff true
lp group builder permission set essentials.gamemode true
lp group builder permission set essentials.gamemode.creative true
lp group builder permission set essentials.gamemode.survival true
lp group builder permission set essentials.gamemode.spectator true
lp group builder permission set essentials.fly true
lp group builder permission set worldedit.* true
lp group builder permission set coreprotect.inspect true
lp group builder permission set customframes.bypass.limit true
```

> [!WARNING]
> **Seguridad económica para `builder` en Survival:** antes de asignar creativo a un jugador activo en el mundo Survival principal, ten en cuenta que podría interactuar con `/mercado` o `/vender`. Recomendación operativa: usar una **cuenta dedicada de construcción** (sin economía ni clan) o aislar inventarios/restringir el uso de creativo a zonas/mundos de construcción con WorldGuard (`/rg addmember`).

### 3.3. Grupo `mod` (moderación y anti-grief)
```text
lp creategroup mod
lp group mod setweight 50
lp group mod parent add soporte
lp group mod permission set ctm.role.mod true
lp group mod permission set essentials.kick true
lp group mod permission set essentials.mute true
lp group mod permission set essentials.tempban true
lp group mod permission set essentials.ban true
lp group mod permission set essentials.unban true
lp group mod permission set essentials.vanish true
lp group mod permission set essentials.tp true
lp group mod permission set essentials.tphere true
lp group mod permission set essentials.invsee true
lp group mod permission set essentials.gamemode.spectator true
lp group mod permission set coreprotect.inspect true
lp group mod permission set coreprotect.lookup true
lp group mod permission set coreprotect.rollback true
lp group mod permission set coreprotect.restore true
lp group mod permission set customframes.admin true
```

### 3.4. Grupo `admin`
```text
lp creategroup admin
lp group admin setweight 80
lp group admin parent add mod
lp group admin parent add builder
lp group admin permission set ctm.role.admin true
lp group admin permission set ctm.admin true
lp group admin permission set ctm.whitelist.toggle true
lp group admin permission set essentials.eco true
lp group admin permission set worldguard.* true
lp group admin permission set betterTeams.admin true
lp group admin permission set fancynpcs.admin true
lp group admin permission set spark true
```

### 3.5. Grupo `owner`
```text
lp creategroup owner
lp group owner setweight 100
lp group owner parent add admin
lp group owner permission set ctm.role.owner true
lp group owner permission set luckperms.* true
lp group owner permission set * true
```

### 3.6. Track opcional `staff`
```text
lp createtrack staff
lp track staff append soporte
lp track staff append mod
lp track staff append admin
lp track staff append owner
```
*(No incluir `builder` en el track lineal para poder combinarlo libremente con cualquier rol.)*

---

## 4. Asignar, Combinar y Quitar Roles

```text
# Asignar Soporte
lp user <nick> parent add soporte

# Combinar Soporte + Builder en la misma persona
lp user <nick> parent add soporte
lp user <nick> parent add builder

# Promover o quitar un rol sin tocar su rango nobiliario N1-N5
lp user <nick> parent add mod
lp user <nick> parent remove soporte

# Inspeccionar permisos actuales
lp user <nick> info
```

---

## 5. Protección Anti-Escalación de AuthMe (`StaffSecurityListener`)

En `ChichaTuMinecraftCore`, el listener `StaffSecurityListener` intercepta comandos administrativos de AuthMe que modifican cuentas (`changepassword`, `cp`, `password`, `unregister`, `unreg`, `register`, `reg`, `forcelogin`, `setemail`, incluyendo alias `am` y namespaces como `authmereloaded:authme`):

- **Bloquea** automáticamente que `soporte`, `builder` o `mod` cambien o borren la contraseña de:
  - cualquier OP (online u offline),
  - cualquier usuario con `ctm.admin`, `ctm.staff`, `*` o grupo de staff en LuckPerms,
  - cualquier nick listado opcionalmente en `staff.protected_nicks` dentro de `plugins/ChichaTuMinecraftCore/config.yml`,
  - su propia cuenta (deben usar `/changepassword` normal).
- **Audita en consola** cada operación permitida (`[StaffSecurity] AUDIT: <actor> ejecutó /authme <subcomando> sobre <target>`) **sin registrar contraseñas**.
- `NickWhitelistManager` también audita en consola los comandos `/ctm wl add|remove|on|off|reload`.

Ejemplo opcional en `plugins/ChichaTuMinecraftCore/config.yml`:
```yaml
staff:
  protected_nicks:
    - elfr8d
```
