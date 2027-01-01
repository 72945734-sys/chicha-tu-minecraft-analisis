package com.elfr8d.chichatuminecraft.ui;

import com.elfr8d.chichatuminecraft.ChichaTuMinecraftCore;
import com.elfr8d.chichatuminecraft.boss.BossSpawnManager;
import com.elfr8d.chichatuminecraft.db.DatabaseManager;
import com.elfr8d.chichatuminecraft.economy.ClaimManager;
import com.elfr8d.chichatuminecraft.economy.JobManager;
import com.elfr8d.chichatuminecraft.economy.RankManager;
import com.elfr8d.chichatuminecraft.economy.ShopManager;
import com.elfr8d.chichatuminecraft.fishing.FishCatalog;
import com.elfr8d.chichatuminecraft.fishing.FishItemFactory;
import com.elfr8d.chichatuminecraft.fishing.FishSpecies;
import com.elfr8d.chichatuminecraft.fishing.FishingMath;
import com.elfr8d.chichatuminecraft.util.ItemUtil;
import com.elfr8d.chichatuminecraft.util.TextUtil;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.SkullMeta;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Complete 11-View Custom CraftEngine GUI Suite adhering strictly to UI_UX_RULES.md & Spec 06 §3:
 *   Compact (27 slots, 176x167, ascent 13, shift -8):
 *     1. gui_menu_central (/menu) — 7 main sections (Hick's Law) + Slot 22 Las Cucardas live coords
 *     2. gui_parcelas (/parcelas) — 3 native protection blocks + BetterTeams clan info
 *     3. gui_bosses (/boss) — 3 Major Bosses live radar/3h CD + La Rinconada Mining Pass & 6 AM countdown
 *     4. gui_jacinta (La Paisana Jacinta) — 4 Peruvian consumables + Mining Pass + Return to Spawn CTA
 *     5. gui_cucardas (Las Cucardas) — Service CTA + hearts progress 0/3..3/3 + "Deslechado" + coords
 *     6. gui_confirm (Modal) — Explicit confirmation for >= 15,000 S/ or irreversible actions
 *   Extended (54 slots, 176x221, ascent 13, shift -8):
 *     7. gui_glosario (/glosario, Pedro Castillo, Libro Guía) — 8 interactive chapters
 *     8. gui_rangos (/rangos) — 5 tiers + Andina <-> Virreinal toggle + primary Promote CTA
 *     9. gui_jobs (/jobs) — 6 jobs cards + scalable daily cap 6,000 -> 12,000 S/
 *    10. gui_tienda (/tienda & /vender) — Strictly 2 purchase branches + Vender tab + pagination
 *    11. gui_recompensas (/recompensas) — Instanced boss loot + mandatory Empty State CTA to /boss
 */
public class GuiManager implements Listener {

    protected final ChichaTuMinecraftCore plugin;

    public GuiManager(ChichaTuMinecraftCore plugin) {
        this.plugin = plugin;
    }

    private static final class CtmHolder implements InventoryHolder {
        final String viewId;
        final Map<Integer, Consumer<InventoryClickEvent>> actions = new HashMap<>();
        Inventory inv;

        CtmHolder(String viewId) {
            this.viewId = viewId;
        }

        @Override
        public Inventory getInventory() {
            return inv;
        }

        void set(int slot, ItemStack item) {
            set(slot, item, null);
        }

        void set(int slot, ItemStack item, Consumer<InventoryClickEvent> handler) {
            if (slot < 0 || slot >= inv.getSize()) return;
            inv.setItem(slot, item);
            if (handler != null) {
                actions.put(slot, handler);
            }
        }
    }

    private CtmHolder createGui(String viewId, String ceImageId, int size, String fallbackTitle) {
        CtmHolder holder = new CtmHolder(viewId);
        // 256x256 ornate menus (40px decorative side margins + 12px top arched crest) -> shift:-48, ascent:25
        String titleMm = "<white><shift:-48><image:" + ceImageId + "></white>";
        Inventory inv = Bukkit.createInventory(holder, size, TextUtil.mm(titleMm));
        holder.inv = inv;
        return holder;
    }

    private void clickSound(Player p) {
        p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, 0.7f, 1.1f);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onGuiClick(InventoryClickEvent event) {
        if (!(event.getInventory().getHolder() instanceof CtmHolder holder)) return;
        event.setCancelled(true); // Strict anti-duplication lock!
        if (event.getRawSlot() < 0 || event.getRawSlot() >= event.getInventory().getSize()) return;
        Consumer<InventoryClickEvent> action = holder.actions.get(event.getRawSlot());
        if (action != null) {
            action.accept(event);
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onGuiDrag(InventoryDragEvent event) {
        if (event.getInventory().getHolder() instanceof CtmHolder) {
            event.setCancelled(true);
        }
    }

    // ==================== 1. /menu (Delegado al Celular In-Game) ====================
    public void openMenu(Player p) {
        if (plugin.phoneGui() != null) {
            plugin.phoneGui().openPhoneHome(p);
            return;
        }
        openLegacyMenu(p);
    }

    private void openLegacyMenu(Player p) {
        CtmHolder gui = createGui("menu", "ctm:gui_menu_central", 27, "Menú Central");
        var prof = plugin.db().getPlayerProfile(p.getUniqueId());
        String rank = plugin.ranks().getDisplayRank(prof);
        String soles = TextUtil.formatSoles(plugin.eco().getBalance(p));
        String clan = plugin.teams().getTeamName(p);
        int maxMana = (int) Math.round(plugin.mana().getMaxMana(p.getUniqueId()));
        int pendingRewards = plugin.db().getPendingRewards(p.getUniqueId()).size();

        // Slot 4: Player Head Profile (4 key stats max per UI_UX_RULES.md)
        ItemStack head = new ItemStack(Material.PLAYER_HEAD);
        SkullMeta sm = (SkullMeta) head.getItemMeta();
        if (sm != null) {
            sm.setOwningPlayer(p);
            sm.displayName(TextUtil.mm("<!i><#F8FAFC><bold>" + p.getName() + "</bold>"));
            sm.lore(TextUtil.lore(
                "<#CBD5E1>Rango: <#FACC15>" + rank + " <#94A3B8>(" + prof.rankBranch() + ")",
                "<#CBD5E1>Saldo: <#4ADE80>" + soles,
                "<#CBD5E1>Clan: <#38BDF8>" + clan,
                "<#CBD5E1>Maná Máx.: <#38BDF8>" + maxMana
            ));
            head.setItemMeta(sm);
        }
        gui.set(4, head, null);

        // Row 2: Exactly 7 core sections (Hick's Law — Slots 10..16)
        gui.set(10, ItemUtil.buildGuiIcon("ctm:icon_rangos", Material.GOLDEN_HELMET,
            "<#FACC15><bold>Perfil y Rangos</bold>",
            List.of("<#CBD5E1>Actual: <#FACC15>" + rank, "<#94A3B8>Andina ↔ Virreinal · N1–N5", "<#4ADE80>▸ Clic para abrir /rangos")),
            e -> { clickSound(p); openRangos(p); });

        gui.set(11, ItemUtil.buildGuiIcon("ctm:icon_jobs", Material.IRON_PICKAXE,
            "<#4ADE80><bold>Trabajos (Jobs)</bold>",
            List.of("<#CBD5E1>Tope combinado: <#FACC15>" + TextUtil.formatSoles(plugin.jobs().getPersonalDailyCap(p.getUniqueId())),
                "<#94A3B8>Tope exclusivo por oficio (+200 S//nv.)", "<#4ADE80>▸ Clic para abrir /jobs")),
            e -> { clickSound(p); openJobs(p); });

        gui.set(12, ItemUtil.buildGuiIcon("ctm:icon_tienda", Material.EMERALD,
            "<#FACC15><bold>Tienda Oficial</bold>",
            List.of("<#CBD5E1>2 Ramas: Decorativos y Construcción", "<#94A3B8>Incluye pestaña /vender (5,000 S//día)", "<#4ADE80>▸ Clic para abrir /tienda")),
            e -> { clickSound(p); openTienda(p, 0, 0); });

        gui.set(13, ItemUtil.buildGuiIcon("ctm:icon_parcelas", Material.LODESTONE,
            "<#38BDF8><bold>Parcelas y Clanes</bold>",
            List.of("<#CBD5E1>Bloques nativos: 10×10 / 25×25 / 50×50",
                "<#94A3B8>Activas: " + plugin.claims().getPlayerClaims(p.getUniqueId()).size() + "/" + ClaimManager.maxClaimsForRank(prof.rankLevel()),
                "<#4ADE80>▸ Clic para abrir /parcelas")),
            e -> { clickSound(p); openParcelas(p); });

        gui.set(14, ItemUtil.buildGuiIcon("ctm:icon_boss", Material.NETHER_STAR,
            "<#F87171><bold>La Rinconada y Jefes</bold>",
            List.of("<#CBD5E1>Radar de Jefes Mayores (CD 3h)", "<#38BDF8>Reset diario 6 AM en: " + plugin.rinconadaReset().getCountdownTo6Am(), "<#4ADE80>▸ Clic para abrir /boss")),
            e -> { clickSound(p); openBosses(p); });

        String badge = pendingRewards > 0 ? " <#4ADE80>(" + pendingRewards + " pendientes!)" : "";
        gui.set(15, ItemUtil.buildGuiIcon("ctm:icon_subastas", Material.CHEST,
            "<#FACC15><bold>Mercado y Botín</bold>" + badge,
            List.of("<#CBD5E1>Clic Izq.: Cofre de Botín (/recompensas)", "<#CBD5E1>Clic Der.: Mercado (/mercado)", "<#94A3B8>Pendientes: " + pendingRewards)),
            e -> {
                clickSound(p);
                if (e.isRightClick()) {
                    p.closeInventory();
                    plugin.marketGui().openMarket(p, null, 0, null);
                } else {
                    openRecompensas(p);
                }
            });

        gui.set(16, ItemUtil.buildGuiIcon("ctm:icon_glosario", Material.BOOK,
            "<#38BDF8><bold>Glosario y Guía</bold>",
            List.of("<#CBD5E1>8 capítulos con todas las mecánicas", "<#94A3B8>Igual que Pedro Castillo y el Libro Guía", "<#4ADE80>▸ Clic para abrir /glosario")),
            e -> { clickSound(p); openGlosario(p, 1); });

        // Row 3 Footer: Slot 18 Libro Guía, Slot 22 Las Cucardas live coords, Slot 26 Cerrar
        gui.set(18, ItemUtil.buildGuiIcon("ctm:guia_del_servidor", Material.WRITTEN_BOOK,
            "<#FACC15>Recuperar Libro Guía",
            List.of("<#CBD5E1>Entrega una copia gratis de la guía.", "<#94A3B8>Clic derecho con el libro abre /glosario.")),
            e -> {
                clickSound(p);
                ItemUtil.giveOrDrop(p, ItemUtil.buildItem("ctm:guia_del_servidor", 1));
                p.sendMessage(TextUtil.msg("<#4ADE80>✔ Recibiste la Guía de Chicha tu Minecraft."));
            });

        String cucCoords = plugin.cucardas().formatCoordsAndDirection(p);
        String heartsProg = String.format("%.1f / 3.0 ♥", prof.cucardasExtraHp() / 2.0);
        gui.set(22, ItemUtil.buildGuiIcon("ctm:icon_cucardas", Material.PINK_PETALS,
            "<#F472B6><bold>Mega-Aldea \"Las Cucardas\"</bold>",
            List.of("<#CBD5E1>Ubicación: " + cucCoords,
                "<#CBD5E1>Corazones extra: <#F472B6>" + heartsProg,
                "<#94A3B8>▸ Clic para imprimir coords en el chat")),
            e -> {
                clickSound(p);
                p.closeInventory();
                p.sendMessage(TextUtil.msg("<#F472B6>♥ Mega-Aldea \"Las Cucardas\": " + cucCoords + " <#94A3B8>· Corazones extra: <#F472B6>" + heartsProg));
            });

        gui.set(26, ItemUtil.buildGuiIcon("ctm:icon_close", Material.BARRIER, "<#F87171>Cerrar", List.of()),
            e -> { clickSound(p); p.closeInventory(); });

        p.openInventory(gui.inv);
    }

    // ==================== 2. /glosario (54 slots · gui_glosario · 9 capítulos) ====================
    public void openGlosario(Player p, int chapter) {
        int ch = Math.max(1, Math.min(9, chapter));
        CtmHolder gui = createGui("glosario", "ctm:gui_glosario", 54, "Glosario");

        String[] titles = {
            "1. Minerales y Alturas", "2. Armaduras y Clases", "3. Armas y Maná", "4. La Rinconada y 6 AM",
            "5. Jefes Mayores (3h CD)", "6. Economía, Jobs y Rangos", "7. Parcelas y Lápidas", "8. Consumibles y Cucardas",
            "9. Hechicería y Runas"
        };
        Material[] mats = {
            Material.RAW_IRON, Material.DIAMOND_CHESTPLATE, Material.NETHERITE_SWORD, Material.SNOWBALL,
            Material.WITHER_SKELETON_SKULL, Material.GOLD_INGOT, Material.LODESTONE, Material.PINK_PETALS,
            Material.AMETHYST_CLUSTER
        };

        for (int i = 0; i < 9; i++) {
            int idx = i + 1;
            String color = (idx == ch) ? "<#FACC15><bold>▸ " : "<#CBD5E1>";
            gui.set(i, ItemUtil.buildGuiIcon(null, mats[i], color + titles[i],
                List.of(idx == ch ? "<#4ADE80>Capítulo activo" : "<#94A3B8>Clic para ver este capítulo")),
                e -> { clickSound(p); openGlosario(p, idx); });
        }

        // Chapter content cards (max 4 concise lines per card!)
        switch (ch) {
            case 1 -> {
                gui.set(19, ItemUtil.buildGuiIcon("ctm:cobalt_ore", Material.LAPIS_ORE, "<#38BDF8>Cobalto (Overworld)",
                    List.of("<#CBD5E1>Capa Y: -48 a 8 · Pico Hierro+ (Nv.2)", "<#4ADE80>Fortuna: Sí · Horno o Alto Horno", "<#94A3B8>Uso: Set Mágico, Bastones, Mate de Coca")));
                gui.set(20, ItemUtil.buildGuiIcon("ctm:titanium_ore", Material.IRON_ORE, "<#E2E8F0>Titanio (La Rinconada)",
                    List.of("<#CBD5E1>Capa Y: 10 a 85 · Pico Diamante+ (Nv.3)", "<#4ADE80>Fortuna: Sí · Solo Alto Horno", "<#94A3B8>Uso: Set Ligero y Guadañas")));
                gui.set(21, ItemUtil.buildGuiIcon("ctm:tungsten_ore", Material.DEEPSLATE_IRON_ORE, "<#94A3B8>Tungsteno (La Rinconada)",
                    List.of("<#CBD5E1>Capa Y: -35 a 25 · Pico Diamante+ (Nv.3)", "<#4ADE80>Fortuna: Sí · Solo Alto Horno", "<#94A3B8>Uso: Set Pesado y Pico del Muki")));
                gui.set(22, ItemUtil.buildGuiIcon("ctm:osmium_ore", Material.DIAMOND_ORE, "<#22D3EE>Osmio (La Rinconada)",
                    List.of("<#CBD5E1>Capa Y: -56 a -8 · Pico Netherita/Muki (Nv.4)", "<#4ADE80>Fortuna: Sí · Solo Alto Horno", "<#94A3B8>Uso: Catalizador y Monolito 50×50")));
                gui.set(23, ItemUtil.buildGuiIcon("ctm:iridium_ore", Material.ANCIENT_DEBRIS, "<#FACC15>Iridio / Platino (Ultra Raro)",
                    List.of("<#CBD5E1>Capa Y: -60 a -24 · Pico Nivel 4", "<#F87171>SIN FORTUNA (1 fijo) · Solo Alto Horno", "<#94A3B8>Uso: Equipo Tier 3 Reliquia")));
            }
            case 2 -> {
                gui.set(19, ItemUtil.buildGuiIcon("ctm:titanium_chestplate", Material.DIAMOND_CHESTPLATE, "<#38BDF8>Set Ligero — Titanio (T2)",
                    List.of("<#CBD5E1>Armadura 18 · +12% Vel. · +8% Vel. Ataque", "<#94A3B8>2p: +5% Crítico · 4p: Paso del Tunche", "<#FACC15>Pechera pide Alma Silbante (El Tunche)")));
                gui.set(21, ItemUtil.buildGuiIcon("ctm:tungsten_chestplate", Material.NETHERITE_CHESTPLATE, "<#FACC15>Set Pesado — Tungsteno (T2)",
                    List.of("<#CBD5E1>Armadura 22 · +4 HP (+2 ♥) · -6% Vel.", "<#94A3B8>2p: -15% Fuego · 4p: Baluarte Andino", "<#FACC15>Pechera pide Corazón de Osmio (El Muki)")));
                gui.set(23, ItemUtil.buildGuiIcon("ctm:cobalt_chestplate", Material.IRON_CHESTPLATE, "<#60A5FA>Set Mágico — Cobalto (T2)",
                    List.of("<#CBD5E1>Armadura 18 · +40 Maná · +2 Maná/s", "<#94A3B8>2p: -15% Maná · 4p: -15% CD habilidades", "<#FACC15>Pechera pide 2 Lingotes de Osmio")));
                gui.set(25, ItemUtil.buildGuiIcon("ctm:iridium_chestplate", Material.GOLDEN_CHESTPLATE, "<#FACC15>Set Reliquia — Iridio (T3)",
                    List.of("<#CBD5E1>Mesa de Herrería: Plantilla + T2 + Iridio/Escama", "<#4ADE80>Preserva encantamientos · Inmune Soroche", "<#94A3B8>Techo máx. combinado de vida: 30 HP (15 ♥)")));
            }
            case 3 -> {
                gui.set(19, ItemUtil.buildGuiIcon("ctm:solar_blade", Material.NETHERITE_SWORD, "<#FB923C>Espadas Elementales",
                    List.of("<#CBD5E1>Fuego Andino, Escarcha Glaciar, Hoja de Inti", "<#38BDF8>Activa: Shift + Clic Derecho (usa Maná)", "<#94A3B8>PvP escalado al 65% · Cero daño a bloques")));
                gui.set(21, ItemUtil.buildGuiIcon("ctm:titanium_scythe", Material.DIAMOND_HOE, "<#38BDF8>Guadañas (Titanio / Tunche)",
                    List.of("<#CBD5E1>Mayor alcance (+0.5m) y velocidad (1.8+)", "<#38BDF8>Activas: Corte Ciclónico / Paso Espectral")));
                gui.set(23, ItemUtil.buildGuiIcon("ctm:cobalt_staff", Material.BLAZE_ROD, "<#60A5FA>Bastones (Cobalto / Amaru)",
                    List.of("<#CBD5E1>Clic Der.: disparo mágico · Shift+Clic: área", "<#94A3B8>Respetan parcelas WorldGuard y clanes")));
                gui.set(25, ItemUtil.buildGuiIcon("ctm:muki_pickaxe", Material.NETHERITE_PICKAXE, "<#22D3EE>Pico del Muki (T2.5)",
                    List.of("<#CBD5E1>Break Power 5 (mina Osmio e Iridio)",
                        "<#38BDF8>Shift+Clic: Ojo del Socavón (sonar 12m · brillo 12s)",
                        "<#38BDF8>Shift+F: filtrar mineral objetivo")));
            }
            case 4 -> {
                gui.set(20, ItemUtil.buildGuiIcon("ctm:pase_minero", Material.PAPER, "<#38BDF8>Acceso con Pase Minero",
                    List.of("<#CBD5E1>Cómpralo en /boss o con La Paisana Jacinta",
                        "<#FACC15>" + TextUtil.formatSoles(plugin.economyConfig().rinconadaMiningPass()) + " / día (gratis en Rango N5)",
                        "<#94A3B8>Aterrizas en Cúpula Blanca (radio 20 seguro)")));
                gui.set(22, ItemUtil.buildGuiIcon("ctm:mate_de_coca", Material.KELP, "<#4ADE80>Soroche / Frío Extremo",
                    List.of("<#CBD5E1>Fuera del domo sube +10% cada 15s", "<#F87171>50%: Lentitud · 100%: Daño cada 5s", "<#4ADE80>Cura: Mate de Coca (10m) o Set Reliquia T3")));
                gui.set(24, ItemUtil.buildGuiIcon(null, Material.CLOCK, "<#F87171>Reinicio Diario 6:00 AM PET",
                    List.of("<#CBD5E1>Avisos desde 05:30 AM · Evacuación 05:59:50", "<#F87171>¡Las lápidas en la mina se pierden a las 6 AM!", "<#38BDF8>Próximo reset en: " + plugin.rinconadaReset().getCountdownTo6Am())));
            }
            case 5 -> {
                gui.set(20, ItemUtil.buildGuiIcon("ctm:muki_osmium_heart", Material.NETHER_STAR, "<#22D3EE>El Muki (La Rinconada Y < 30)",
                    List.of("<#CBD5E1>Spawn natural 0.3% · CD 3h · Glow Cian", "<#94A3B8>Drop: Corazón de Osmio, Osmio, Iridio, Plantilla")));
                gui.set(22, ItemUtil.buildGuiIcon("ctm:tunche_whistling_soul", Material.SOUL_LANTERN, "<#38BDF8>El Tunche (Overworld Noche)",
                    List.of("<#CBD5E1>Bosques/Selva/Pantano 0.25% · CD 3h", "<#94A3B8>Drop: Alma Silbante, Titanio, Iridio, Plantilla")));
                gui.set(24, ItemUtil.buildGuiIcon("ctm:amaru_scale", Material.DRAGON_BREATH, "<#FACC15>Amaru (Islas Exteriores End)",
                    List.of("<#CBD5E1>Spawn natural 0.4% · CD 3h · Glow Dorado", "<#4ADE80>Loot instanciado ≥5% daño -> /recompensas")));
            }
            case 6 -> {
                gui.set(20, ItemUtil.buildGuiIcon("ctm:icon_jobs", Material.IRON_PICKAXE, "<#4ADE80>Jobs Escalables (/jobs)",
                    List.of("<#CBD5E1>Subir exige: <#FACC15>400 × nv. S/ <#CBD5E1>+ <#38BDF8>actividad real",
                        "<#CBD5E1>Ej: Minero pide menas/bloques, Leñador troncos...",
                        "<#4ADE80>Tope diario: 6,000 → 12,000 S/ (+100/nv.)")));
                gui.set(22, ItemUtil.buildGuiIcon("ctm:icon_tienda", Material.EMERALD, "<#FACC15>Tiendas y Mercado",
                    List.of("<#CBD5E1>/tienda: Solo Decorativos + Construcción", "<#94A3B8>/vender: 5,000 S/ día + precios dinámicos", "<#94A3B8>/mercado: P2P entre jugadores (8%/12%)")));
                gui.set(24, ItemUtil.buildGuiIcon("ctm:icon_rangos", Material.GOLDEN_HELMET, "<#FACC15>Rangos Culturales (/rangos)",
                    List.of("<#CBD5E1>Andina (Chasqui→Inca) ↔ Virreinal (Hidalgo→Virrey)", "<#94A3B8>Desbloquea homes, parcelas, /mercado y +10 Maná")));
            }
            case 7 -> {
                gui.set(20, ItemUtil.buildGuiIcon("ctm:claim_10", Material.LODESTONE, "<#38BDF8>Bloques de Protección (/parcelas)",
                    List.of("<#CBD5E1>Hito 10×10 · Apacheta 25×25 · Monolito 50×50", "<#4ADE80>PvP OFF · Explosiones OFF · Clan automático", "<#94A3B8>Clic derecho al bloque muestra su borde 3D")));
                gui.set(24, ItemUtil.buildGuiIcon(null, Material.POLISHED_BLACKSTONE_WALL, "<#FACC15>Lápidas PvP (15m + 5m)",
                    List.of("<#CBD5E1>0–15 min: Privada (solo dueño)", "<#F87171>15–20 min: ¡Pública! · 20 min: Desaparece", "<#94A3B8>En PvP: '<x> fue detonado por <y>'")));
            }
            case 8 -> {
                gui.set(19, ItemUtil.buildGuiIcon("ctm:mate_de_coca", Material.KELP, "<#4ADE80><bold>Mate de Coca</bold> <#94A3B8>(CD 30s)",
                    List.of("<#CBD5E1>Efecto: Inmune Soroche 10m + 15 Maná + Vel. I",
                        "<#FACC15>Crafteo (sin forma):",
                        "<#94A3B8>2 Hojas + Botella + Azúcar + 1 Cobalto Bruto")));
                gui.set(20, ItemUtil.buildGuiIcon("ctm:inca_kola", Material.HONEY_BOTTLE, "<#FACC15><bold>Inca Kola</bold> <#94A3B8>(CD 45s)",
                    List.of("<#CBD5E1>Efecto: +45 Maná + Prisa I 45s + Vel. I 20s",
                        "<#FACC15>Crafteo (sin forma):",
                        "<#94A3B8>Botella + Azúcar + Diente León + Pepita Oro + Amatista")));
                gui.set(21, ItemUtil.buildGuiIcon("ctm:ceviche", Material.COOKED_COD, "<#FB923C><bold>Ceviche Peruano</bold> <#94A3B8>(CD 120s)",
                    List.of("<#CBD5E1>Efecto: Fuerza I + 10% daño a Jefes (90s)",
                        "<#FACC15>Crafteo (sin forma):",
                        "<#94A3B8>Pescado + Papa + Trigo + Cuenco + Baya Dulce")));
                gui.set(22, ItemUtil.buildGuiIcon("ctm:causa_limena", Material.BAKED_POTATO, "<#FACC15><bold>Causa Limeña</bold> <#94A3B8>(CD 120s)",
                    List.of("<#CBD5E1>Efecto: Resistencia I 60s + Absorción +2 ♥ (45s)",
                        "<#FACC15>Crafteo (sin forma):",
                        "<#94A3B8>2 Papas Horneadas + Pollo Cocido + Huevo + Cuenco")));
                gui.set(24, ItemUtil.buildGuiIcon("ctm:icon_cucardas", Material.PINK_PETALS, "<#F472B6>Mega-Aldea \"Las Cucardas\"",
                    List.of("<#CBD5E1>Coords: " + plugin.cucardas().formatCoordsAndDirection(p),
                        "<#F472B6>Servicio 1,000 S/: 10% prob. +0.5 ♥ (máx. +3 ♥)",
                        "<#94A3B8>Otorga estado \"Deslechado\" · Se reinicia al morir")));
            }
            case 9 -> {
                gui.set(19, ItemUtil.buildGuiIcon("ctm:algarrobo_wand", Material.STICK, "<#C084FC>Oficio Hechicero (/jobs)",
                    List.of("<#CBD5E1>Desbloqueo: <#FACC15>500 S/ <#CBD5E1>en /jobs (esquina sup. izq.)",
                        "<#94A3B8>Sube Maná máx, regen, slots de cinta y Memoria A/B/C",
                        "<#4ADE80>4 Encargos Diarios Arcanos en /hechizo encargos")));
                gui.set(20, ItemUtil.buildGuiIcon("ctm:runic_loom", Material.ENCHANTING_TABLE, "<#C084FC>Lenguaje Rúnico (/hechizo mesa)",
                    List.of("<#CBD5E1>Combina 30 runas en secuencia libre (tipo código)",
                        "<#94A3B8>Modos: Una Vez, Bucle ∞ (Nv.8+) e Imbuición",
                        "<#38BDF8>Sella pergaminos con Tinta del Vacío y véndelos en /mercado")));
                gui.set(21, ItemUtil.buildGuiIcon("ctm:transmutation_table", Material.BREWING_STAND, "<#38BDF8>Transmutación y Altar T4–T5",
                    List.of("<#CBD5E1>/hechizo transmutar: Reactivos, Runas T1–T3 y Esencias",
                        "<#E879F9>Altar Arcano: ritual físico 3D para Runas T4–T5 y Báculos",
                        "<#94A3B8>Armazones, Broches y Placas los forja el Herrero")));
                gui.set(22, ItemUtil.buildGuiIcon("ctm:essence_fire", Material.AMETHYST_SHARD, "<#F97316>Imbuición (/hechizo imbuir)",
                    List.of("<#CBD5E1>Mano principal: Báculo/Arma/Armadura + Offhand: Esencia/Sello",
                        "<#94A3B8>También imbuye Pergaminos de Disparo (Al Golpear/Minar/etc.)",
                        "<#4ADE80>Coexiste al 100% con la Forja RPG del Herrero")));
                gui.set(24, ItemUtil.buildGuiIcon("ctm:grimoire_eclipse_iridium", Material.BOOK, "<#FACC15>Controles y Círculos Mágicos",
                    List.of("<#CBD5E1>Clic Der.: castear · Shift+Clic Der.: cambiar ranura",
                        "<#94A3B8>Grimorios en mano secundaria dan +Maná y -costo",
                        "<#38BDF8>/hechizo debug muestra cursor, ramas SI y costo real")));
            }
        }

        gui.set(48, ItemUtil.buildGuiIcon("ctm:icon_prev", Material.ARROW, "<#CBD5E1>← Volver a /menu", List.of()),
            e -> { clickSound(p); openMenu(p); });
        gui.set(53, ItemUtil.buildGuiIcon("ctm:icon_close", Material.BARRIER, "<#F87171>Cerrar", List.of()),
            e -> { clickSound(p); p.closeInventory(); });

        p.openInventory(gui.inv);
    }

    // ==================== 3. /tienda & /vender (54 slots · gui_tienda) ====================
    public void openTienda(Player p, int tab, int page) {
        if (plugin.pvpAbuse() != null && plugin.pvpAbuse().denyIfServiceLocked(p)) {
            return;
        }
        CtmHolder gui = createGui("tienda", "ctm:gui_tienda", 54, "Tienda Oficial");
        var decoratives = plugin.shop().getDecoratives();
        var construction = plugin.shop().getConstruction();
        var sellables = plugin.shop().getSellables();
        var fishCatalog = FishCatalog.all();

        // Top tabs aligned to PNG colored frames: 0=Decorativos (Slot 1 gold), 1=Construcción (Slot 3 blue), 2=Vender (Slot 5 green), 3=Pescadería (Slot 7 cyan)
        gui.set(1, ItemUtil.buildGuiIcon("ctm:miner_lantern", Material.LANTERN,
            (tab == 0 ? "<#FACC15><bold>▸ " : "<#CBD5E1>") + "Rama 1: Decorativos 3D",
            List.of("<#94A3B8>Muebles peruanos 3D y artículos especiales (" + decoratives.size() + " ítems)")),
            e -> { clickSound(p); openTienda(p, 0, 0); });

        gui.set(3, ItemUtil.buildGuiIcon("ctm:sacsayhuaman_stone", Material.STONE_BRICKS,
            (tab == 1 ? "<#FACC15><bold>▸ " : "<#CBD5E1>") + "Rama 2: Construcción",
            List.of("<#94A3B8>Solo compra · Bloques arquitectónicos (x16)", "<#94A3B8>Sin redstone ni ítems de granjas")),
            e -> { clickSound(p); openTienda(p, 1, 0); });

        var prof = plugin.db().getPlayerProfile(p.getUniqueId());
        double earned = plugin.currentDayKey().equals(prof.dailyResetDay()) ? prof.dailySellEarned() : 0.0;
        int floorPct = (int) Math.round(plugin.shop().dynamicFloor() * 100.0);
        int recPct = (int) Math.round(plugin.shop().dynamicRecoveryRate() * 100.0);
        gui.set(5, ItemUtil.buildGuiIcon(null, Material.GOLD_INGOT,
            (tab == 2 ? "<#4ADE80><bold>▸ " : "<#CBD5E1>") + "Vender Recursos (/vender)",
            List.of(
                "<#CBD5E1>Hoy: <#FACC15>" + TextUtil.formatSoles(earned) + " / " + TextUtil.formatSoles(plugin.shop().sellDailyCap()),
                "<#94A3B8>Precio dinámico (piso " + floorPct + "% · +" + recPct + "%/24h)"
            )),
            e -> { clickSound(p); openTienda(p, 2, 0); });

        double fishCap = plugin.shop().getFishDailyCap(p.getUniqueId());
        double fishEarned = plugin.shop().getFishDailyEarned(p.getUniqueId());
        int fisherLvl = plugin.jobs().getJobLevel(p.getUniqueId(), JobManager.FISHER_JOB_ID);
        gui.set(7, ItemUtil.buildGuiIcon("ctm:fish_dorado_titicaca", Material.TROPICAL_FISH,
            (tab == 3 ? "<#38BDF8><bold>▸ " : "<#CBD5E1>") + "Pescadería Chicha (" + fishCatalog.size() + " especies)",
            List.of(
                "<#CBD5E1>Hoy: <#4ADE80>" + TextUtil.formatSoles(fishEarned) + " / " + TextUtil.formatSoles(fishCap),
                "<#94A3B8>Tope según Pescador Nv." + fisherLvl + " (máx. 20,000 S/)",
                "<#38BDF8>Sin saturación · Precio × peso (kg)"
            )),
            e -> { clickSound(p); openTienda(p, 3, 0); });

        int perPage = 21; // Slots 10-16, 19-25, 28-34
        int[] gridSlots = {
            10, 11, 12, 13, 14, 15, 16,
            19, 20, 21, 22, 23, 24, 25,
            28, 29, 30, 31, 32, 33, 34
        };

        int totalItems = (tab == 0) ? decoratives.size()
            : (tab == 1) ? construction.size()
            : (tab == 2) ? sellables.size()
            : fishCatalog.size();
        int maxPage = Math.max(1, (int) Math.ceil(totalItems / (double) perPage));
        int curPage = Math.max(0, Math.min(maxPage - 1, page));
        int start = curPage * perPage;

        if (tab == 0 || tab == 1) {
            List<ShopManager.ShopEntry> list = (tab == 0) ? decoratives : construction;
            for (int i = 0; i < perPage && (start + i) < list.size(); i++) {
                ShopManager.ShopEntry entry = list.get(start + i);
                List<String> lore = (tab == 1)
                    ? List.of(
                        "<#CBD5E1>Cantidad base: <#F8FAFC>×" + entry.unitAmount(),
                        "<#CBD5E1>Precio: <#FACC15>" + TextUtil.formatSoles(entry.priceSoles()),
                        "<#94A3B8>Solo compra · Bloque arquitectónico",
                        "<#4ADE80>Clic Izq.: ×1 · Shift+Clic: ×16"
                    )
                    : List.of(
                        "<#CBD5E1>Cantidad base: <#F8FAFC>×" + entry.unitAmount(),
                        "<#CBD5E1>Precio: <#FACC15>" + TextUtil.formatSoles(entry.priceSoles()),
                        "<#4ADE80>Clic Izq.: ×1 · Shift+Clic: ×16"
                    );
                ItemStack icon = ItemUtil.buildGuiIcon(entry.itemId(), Material.PAPER,
                    "<#F8FAFC>" + entry.displayName(), lore);
                gui.set(gridSlots[i], icon, e -> {
                    int mult = e.isShiftClick() ? 16 : 1;
                    double total = entry.priceSoles() * mult;
                    if (total >= plugin.shop().confirmThreshold()) {
                        openConfirm(p, "Comprar ×" + (entry.unitAmount() * mult) + " " + entry.displayName(),
                            TextUtil.formatSoles(total), icon,
                            () -> { plugin.shop().buy(p, entry, mult); openTienda(p, tab, curPage); },
                            () -> openTienda(p, tab, curPage));
                    } else {
                        plugin.shop().buy(p, entry, mult);
                        openTienda(p, tab, curPage);
                    }
                });
            }
        } else if (tab == 2) {
            List<ShopManager.SellEntry> list = sellables;
            for (int i = 0; i < perPage && (start + i) < list.size(); i++) {
                ShopManager.SellEntry entry = list.get(start + i);
                double unit = plugin.shop().getCurrentUnitSellPrice(p.getUniqueId(), entry);
                int pct = (int) Math.round(plugin.shop().getCurrentMultiplier(p.getUniqueId(), entry) * 100.0);
                ItemStack icon = ItemUtil.buildGuiIcon(null, entry.material(),
                    "<#F8FAFC>" + entry.displayName(),
                    List.of(
                        "<#CBD5E1>Tu precio hoy: <#FACC15>" + String.format("%.2f S/", unit) + " <#94A3B8>(" + pct + "%)",
                        "<#94A3B8>Saturación personal (recupera cada 24h)",
                        "<#4ADE80>Clic Izq.: Vender 1 stack · Shift: Todo"
                    ));
                gui.set(gridSlots[i], icon, e -> {
                    plugin.shop().sell(p, entry, e.isShiftClick());
                    openTienda(p, 2, curPage);
                });
            }
        } else {
            Map<String, ShopManager.InventoryFishSummary> invFish = plugin.shop().inspectInventoryFish(p);
            for (int i = 0; i < perPage && (start + i) < fishCatalog.size(); i++) {
                FishSpecies sp = fishCatalog.get(start + i);
                ShopManager.InventoryFishSummary owned = invFish.getOrDefault(sp.id(), new ShopManager.InventoryFishSummary(0, 0.0));
                List<String> lore = List.of(
                    "<#94A3B8>" + sp.dimension().colorTag() + sp.dimension().displayName()
                        + " <#64748B>· " + sp.rarity().colorTag() + sp.rarity().displayName(),
                    "<#CBD5E1>Peso promedio: <#F8FAFC>" + FishItemFactory.formatWeight(sp.avgWeightKg()) + " kg",
                    "<#CBD5E1>Precio base: <#FACC15>" + TextUtil.formatSoles(sp.basePriceSoles()) + " <#94A3B8>(100% fijo)",
                    owned.count() > 0
                        ? "<#4ADE80>En inventario: ×" + owned.count() + " · Valor: " + TextUtil.formatSoles(owned.totalValueSoles())
                        : "<#64748B>En inventario: 0",
                    owned.count() > 0
                        ? "<#FACC15>▸ Clic para vender todos los de esta especie"
                        : "<#94A3B8>Péscalo en " + sp.dimension().displayName()
                );
                ItemStack icon = ItemUtil.buildGuiIcon(sp.id(), Material.COD,
                    sp.rarity().colorTag() + sp.displayName(), lore);
                if (sp.rarity().hasGlint()) {
                    var meta = icon.getItemMeta();
                    if (meta != null) {
                        meta.setEnchantmentGlintOverride(true);
                        icon.setItemMeta(meta);
                    }
                }
                gui.set(gridSlots[i], icon, e -> {
                    plugin.shop().sellFishBySpecies(p, sp.id());
                    openTienda(p, 3, curPage);
                });
            }

            ShopManager.InventoryFishSummary totalInv = plugin.shop().inspectTotalInventoryFish(p);
            gui.set(50, ItemUtil.buildGuiIcon("ctm:fish_dorado_titicaca", Material.EMERALD,
                "<#4ADE80><bold>Vender todos mis peces</bold>",
                List.of(
                    "<#CBD5E1>Peces custom en inventario: <#F8FAFC>" + totalInv.count(),
                    "<#CBD5E1>Pago total estimado: <#FACC15>" + TextUtil.formatSoles(totalInv.totalValueSoles()),
                    "<#94A3B8>Tope hoy: " + TextUtil.formatSoles(fishEarned) + " / " + TextUtil.formatSoles(fishCap),
                    totalInv.count() > 0 ? "<#4ADE80>▸ Clic para vender todo ahora" : "<#64748B>No llevas peces custom"
                )),
                e -> {
                    plugin.shop().sellAllCustomFish(p);
                    openTienda(p, 3, curPage);
                });
        }

        // Fixed bottom pagination row (Spec 06 §1)
        if (curPage > 0) {
            gui.set(45, ItemUtil.buildGuiIcon("ctm:icon_prev", Material.ARROW, "<#FACC15>← Anterior", List.of()),
                e -> { clickSound(p); openTienda(p, tab, curPage - 1); });
        }
        gui.set(48, ItemUtil.buildGuiIcon("ctm:icon_prev", Material.DARK_OAK_DOOR, "<#CBD5E1>Volver a /menu", List.of()),
            e -> { clickSound(p); openMenu(p); });
        gui.set(49, ItemUtil.buildGuiIcon(null, Material.PAPER,
            "<#F8FAFC>Página " + (curPage + 1) + " / " + maxPage,
            List.of("<#CBD5E1>Saldo: <#FACC15>" + TextUtil.formatSoles(plugin.eco().getBalance(p)))), null);
        if (curPage + 1 < maxPage) {
            gui.set(53, ItemUtil.buildGuiIcon("ctm:icon_next", Material.ARROW, "<#FACC15>Siguiente →", List.of()),
                e -> { clickSound(p); openTienda(p, tab, curPage + 1); });
        }

        p.openInventory(gui.inv);
    }

    // ==================== 4. /parcelas (27 slots · gui_parcelas) ====================
    public void openParcelas(Player p) {
        CtmHolder gui = createGui("parcelas", "ctm:gui_parcelas", 27, "Parcelas y Clanes");
        var prof = plugin.db().getPlayerProfile(p.getUniqueId());
        int active = plugin.claims().getPlayerClaims(p.getUniqueId()).size();
        int max = ClaimManager.maxClaimsForRank(prof.rankLevel());

        gui.set(4, ItemUtil.buildGuiIcon("ctm:icon_parcelas", Material.LODESTONE,
            "<#38BDF8><bold>Tus Parcelas y Clan</bold>",
            List.of(
                "<#CBD5E1>Parcelas activas: <#FACC15>" + active + " / " + max,
                "<#CBD5E1>Clan BetterTeams: <#38BDF8>" + plugin.teams().getTeamName(p),
                "<#4ADE80>▸ Clic Izq.: Sincronizar aliados en parcelas",
                "<#38BDF8>▸ Clic Der.: Abrir App de Clanes (/cel)"
            )),
            e -> {
                clickSound(p);
                if (e.isRightClick()) {
                    plugin.phoneGui().openClanes(p);
                } else {
                    plugin.claims().syncClanClaims(p);
                    p.sendMessage(TextUtil.msg("<#4ADE80>✔ Miembros de tu clan sincronizados en todas tus parcelas."));
                }
            });

        int[] slots = {11, 13, 15};
        var claimSpecs = plugin.claims().getSpecs();
        for (int i = 0; i < claimSpecs.size() && i < slots.length; i++) {
            ClaimManager.ClaimSpec spec = claimSpecs.get(i);
            boolean locked = prof.rankLevel() < spec.minRank();
            String extra = spec.osmiumCost() > 0 ? " + " + spec.osmiumCost() + " Osmio" : "";
            ItemStack icon = ItemUtil.buildGuiIcon(locked ? "ctm:icon_lock" : spec.id(), Material.STONE,
                (locked ? "<#F87171>🔒 " : "<#4ADE80>") + spec.displayName(),
                List.of(
                    "<#CBD5E1>Costo: <#FACC15>" + TextUtil.formatSoles(spec.priceSoles()) + extra,
                    "<#CBD5E1>Rango mín.: " + (spec.minRank() == 0 ? "<#4ADE80>Ninguno" : "<#FACC15>N" + spec.minRank()),
                    locked ? "<#F87171>Asciende en /rangos para desbloquear" : "<#4ADE80>▸ Clic para comprar bloque"
                ));
            gui.set(slots[i], icon, e -> {
                if (locked) {
                    p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.8f, 1.0f);
                    return;
                }
                if (spec.priceSoles() >= plugin.shop().confirmThreshold()) {
                    openConfirm(p, "Comprar " + spec.displayName(), TextUtil.formatSoles(spec.priceSoles()) + extra, icon,
                        () -> { plugin.claims().buyClaimBlock(p, spec); openParcelas(p); },
                        () -> openParcelas(p));
                } else {
                    plugin.claims().buyClaimBlock(p, spec);
                    openParcelas(p);
                }
            });
        }

        gui.set(18, ItemUtil.buildGuiIcon("ctm:icon_prev", Material.ARROW, "<#CBD5E1>← Volver a /menu", List.of()),
            e -> { clickSound(p); openMenu(p); });

        gui.set(22, ItemUtil.buildGuiIcon(null, Material.BEACON,
            "<#38BDF8><bold>Ver Radio de mis Parcelas</bold>",
            List.of("<#CBD5E1>Muestra el borde 3D con partículas (15s)",
                "<#94A3B8>También puedes hacer clic derecho en tu bloque")),
            e -> {
                clickSound(p);
                p.closeInventory();
                int shown = plugin.claims().showAllPlayerClaimBorders(p);
                if (shown > 0) {
                    p.sendMessage(TextUtil.msg("<#38BDF8>✦ Mostrando el radio de protección de <#FACC15>" + shown + " <#38BDF8>parcela(s) durante 15s."));
                } else {
                    p.sendMessage(TextUtil.msg("<#94A3B8>No tienes parcelas activas en este mundo todavía."));
                }
            });

        gui.set(26, ItemUtil.buildGuiIcon("ctm:icon_close", Material.BARRIER, "<#F87171>Cerrar", List.of()),
            e -> { clickSound(p); p.closeInventory(); });

        p.openInventory(gui.inv);
    }

    // ==================== 5. /boss (27 slots · gui_bosses) ====================
    public void openBosses(Player p) {
        CtmHolder gui = createGui("bosses", "ctm:gui_bosses", 27, "La Rinconada y Jefes");
        var prof = plugin.db().getPlayerProfile(p.getUniqueId());
        boolean hasPass = plugin.currentDayKey().equals(prof.miningPassDay()) || prof.rankLevel() >= 5;
        double passPrice = plugin.ranks().getMiningPassPrice(prof);

        // 3 Major Boss radar cards aligned to PNG blue frames (Slots 2, 4, 6)
        int[] bSlots = {2, 4, 6};
        String[] bIcons = {"ctm:muki_osmium_heart", "ctm:tunche_whistling_soul", "ctm:amaru_scale"};
        for (int i = 0; i < BossSpawnManager.MAJOR_BOSSES.size() && i < bSlots.length; i++) {
            BossSpawnManager.BossSpec spec = BossSpawnManager.MAJOR_BOSSES.get(i);
            var activeOpt = plugin.bossSpawns().getActiveBoss(spec.id());
            long cdMs = plugin.bossSpawns().getRemainingCooldownMs(spec);

            String statusLine;
            if (activeOpt.isPresent()) {
                var loc = activeOpt.get().getLocation();
                statusLine = "<#4ADE80><bold>⚡ ¡ACTIVO en [" + loc.getBlockX() + ", " + loc.getBlockY() + ", " + loc.getBlockZ() + "]!</bold>";
            } else if (cdMs > 0) {
                statusLine = "<#F87171>⏳ Cooldown 3h: <#FACC15>" + TextUtil.formatDuration((cdMs + 999) / 1000);
            } else {
                statusLine = "<#4ADE80>✔ Disponible para spawn natural";
            }

            gui.set(bSlots[i], ItemUtil.buildGuiIcon(bIcons[i], Material.WITHER_SKELETON_SKULL,
                "<#FACC15><bold>" + spec.displayName() + "</bold>",
                List.of(
                    "<#CBD5E1>Dimensión: <#38BDF8>" + spec.dimensionLabel(),
                    statusLine,
                    "<#94A3B8>Loot instanciado ≥5% daño -> /recompensas"
                )), null);
        }

        // Row 1 info cards (Slots 11, 13) + Gold Frame Mining Pass CTA (Slot 15)
        gui.set(11, ItemUtil.buildGuiIcon(null, Material.CLOCK,
            "<#F87171>Reinicio La Rinconada (6:00 AM)",
            List.of("<#CBD5E1>Próximo reinicio en: <#38BDF8>" + plugin.rinconadaReset().getCountdownTo6Am(),
                "<#94A3B8>Evacuación automática a las 05:59:50 AM")), null);

        int pending = plugin.db().getPendingRewards(p.getUniqueId()).size();
        gui.set(13, ItemUtil.buildGuiIcon("ctm:icon_subastas", Material.ENDER_CHEST,
            "<#FACC15>Cofre de Botín (/recompensas)",
            List.of("<#CBD5E1>Recompensas pendientes: <#4ADE80>" + pending,
                "<#94A3B8>▸ Clic para abrir /recompensas")),
            e -> { clickSound(p); openRecompensas(p); });

        // Slot 15 (Gold frame): La Rinconada & Mining Pass CTA
        gui.set(15, ItemUtil.buildGuiIcon("ctm:pase_minero", Material.COMPASS,
            hasPass ? "<#4ADE80><bold>Viajar a La Rinconada</bold>" : "<#FACC15><bold>Comprar Pase Minero</bold>",
            List.of(
                "<#CBD5E1>Estado: " + (hasPass ? "<#4ADE80>Pase Activo" : "<#F87171>Sin Pase hoy (" + TextUtil.formatSoles(passPrice) + ")"),
                "<#CBD5E1>Reinicio 6:00 AM en: <#38BDF8>" + plugin.rinconadaReset().getCountdownTo6Am(),
                hasPass ? "<#4ADE80>▸ Clic para viajar a Cúpula Blanca" : "<#FACC15>▸ Clic para comprar y activar Pase"
            )),
            e -> {
                clickSound(p);
                if (hasPass) {
                    p.closeInventory();
                    plugin.rinconadaReset().teleportToRinconada(p);
                } else {
                    if (!plugin.eco().has(p, passPrice)) {
                        p.sendMessage(TextUtil.msg("<#F87171>Te faltan <#FACC15>" + TextUtil.formatSoles(passPrice - plugin.eco().getBalance(p)) + " <#F87171>— Usa /jobs."));
                        p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.8f, 1.0f);
                        return;
                    }
                    plugin.eco().withdraw(p, passPrice);
                    if (plugin.tinka() != null) plugin.tinka().recordServiceFee(p, passPrice);
                    plugin.db().updatePlayerColumn(p.getUniqueId(), "mining_pass_day", plugin.currentDayKey());
                    p.playSound(p.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.9f, 1.2f);
                    p.sendMessage(TextUtil.msg("<#4ADE80>✔ ¡Pase Minero activado hasta las 6:00 AM PET!"));
                    openBosses(p);
                }
            });

        gui.set(18, ItemUtil.buildGuiIcon("ctm:icon_prev", Material.ARROW, "<#CBD5E1>← Volver a /menu", List.of()),
            e -> { clickSound(p); openMenu(p); });
        gui.set(26, ItemUtil.buildGuiIcon("ctm:icon_close", Material.BARRIER, "<#F87171>Cerrar", List.of()),
            e -> { clickSound(p); p.closeInventory(); });

        p.openInventory(gui.inv);
    }

    // ==================== 6. /rangos (54 slots · gui_rangos) ====================
    public void openRangos(Player p) {
        CtmHolder gui = createGui("rangos", "ctm:gui_rangos", 54, "Rangos Nobiliarios");
        var prof = plugin.db().getPlayerProfile(p.getUniqueId());
        int curLvl = prof.rankLevel();
        String branch = prof.rankBranch();
        boolean isAndina = !"VIRREINAL".equalsIgnoreCase(branch);

        // Slot 4 (Blue top frame): Current rank summary
        gui.set(4, ItemUtil.buildGuiIcon("ctm:icon_rangos", Material.GOLDEN_HELMET,
            "<#FACC15><bold>Rango Actual: " + plugin.ranks().getDisplayRank(prof) + "</bold>",
            List.of(
                "<#CBD5E1>Rama Cultural: " + (isAndina ? "<#FACC15>Andina (Incaica)" : "<#38BDF8>Virreinal (Colonial)"),
                "<#CBD5E1>Nivel: <#4ADE80>N" + curLvl + " / N5",
                "<#94A3B8>Saldo: <#FACC15>" + TextUtil.formatSoles(plugin.eco().getBalance(p))
            )), null);

        // Row 2 (Slots 18, 20, 22, 24, 26 — aligned with gold arrows in gui_rangos.png) + Row 3 details (27, 29, 31, 33, 35)
        int[] tierSlots = {18, 20, 22, 24, 26};
        int[] detailSlots = {27, 29, 31, 33, 35};
        var rankTiers = plugin.ranks().getTiers();
        for (int i = 0; i < rankTiers.size() && i < tierSlots.length && i < detailSlots.length; i++) {
            RankManager.RankTier tier = rankTiers.get(i);
            String title = tier.nameForBranch(branch);
            boolean owned = curLvl >= tier.level();
            boolean isNext = (curLvl + 1 == tier.level());
            String status = owned ? "<#4ADE80>✔ Desbloqueado"
                : isNext ? "<#FACC15>▸ Disponible para ascenso"
                : "<#94A3B8>🔒 Bloqueado";

            gui.set(tierSlots[i], ItemUtil.buildGuiIcon(owned ? "ctm:icon_confirm" : (isNext ? "ctm:icon_rangos" : "ctm:icon_lock"),
                owned ? Material.EMERALD_BLOCK : Material.GOLD_INGOT,
                (owned ? "<#4ADE80>" : "<#FACC15>") + "N" + tier.level() + " · " + title,
                List.of(
                    status,
                    "<#CBD5E1>Costo: <#FACC15>" + TextUtil.formatSoles(tier.costSoles())
                )), null);

            gui.set(detailSlots[i], ItemUtil.buildGuiIcon(null, owned ? Material.LIME_STAINED_GLASS_PANE : (isNext ? Material.YELLOW_STAINED_GLASS_PANE : Material.GRAY_STAINED_GLASS_PANE),
                "<#38BDF8>Detalles N" + tier.level(),
                List.of(
                    "<#CBD5E1>Requisito: <#FACC15>" + tier.requirementText(),
                    "<#4ADE80>Beneficio: <#CBD5E1>" + tier.benefitText()
                )), null);
        }

        // Slot 45: Dynamic Cultural Branch Toggle (switches block visually between Andina & Virreinal!)
        String branchIconId = isAndina ? "ctm:aguayo_block" : "ctm:retablo_ayacuchano";
        Material branchFallback = isAndina ? Material.RED_BANNER : Material.QUARTZ_PILLAR;
        gui.set(45, ItemUtil.buildGuiIcon(branchIconId, branchFallback,
            (isAndina ? "<#FACC15>" : "<#38BDF8>") + "<bold>Rama: " + (isAndina ? "ANDINA" : "VIRREINAL") + "</bold>",
            List.of(
                isAndina ? "<#CBD5E1>Títulos: <#FACC15>Chasqui → Curaca → Inca" : "<#CBD5E1>Títulos: <#38BDF8>Hidalgo → Marqués → Virrey",
                "<#94A3B8>Mismos beneficios · Cambio visual gratuito",
                "<#4ADE80>▸ Clic para cambiar a " + (isAndina ? "Virreinal" : "Andina")
            )),
            e -> { plugin.ranks().toggleBranch(p); openRangos(p); });

        // Slot 47 (Blue bottom frame): Back to /menu
        gui.set(47, ItemUtil.buildGuiIcon("ctm:icon_prev", Material.ARROW, "<#CBD5E1>← Volver a /menu", List.of()),
            e -> { clickSound(p); openMenu(p); });

        // Primary CTA bottom-right (Slot 53 gold frame): Promote to Next Rank
        if (curLvl < 5) {
            RankManager.RankTier next = rankTiers.get(curLvl);
            String reqErr = plugin.ranks().checkRequirementError(prof, next.level());
            ItemStack cta = ItemUtil.buildGuiIcon(reqErr == null ? "ctm:icon_confirm" : "ctm:icon_lock",
                Material.NETHER_STAR,
                "<#4ADE80><bold>Ascender a " + next.nameForBranch(branch) + " (N" + next.level() + ")</bold>",
                List.of(
                    "<#CBD5E1>Costo: <#FACC15>" + TextUtil.formatSoles(next.costSoles()),
                    reqErr == null ? "<#4ADE80>✔ Requisitos cumplidos" : "<#F87171>✖ " + reqErr
                ));
            gui.set(53, cta, e -> {
                if (reqErr != null) {
                    p.sendMessage(TextUtil.msg("<#F87171>" + reqErr));
                    p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.8f, 1.0f);
                    return;
                }
                if (next.costSoles() >= plugin.shop().confirmThreshold()) {
                    openConfirm(p, "Ascender a " + next.nameForBranch(branch), TextUtil.formatSoles(next.costSoles()), cta,
                        () -> { plugin.ranks().promoteNextRank(p); openRangos(p); },
                        () -> openRangos(p));
                } else {
                    plugin.ranks().promoteNextRank(p);
                    openRangos(p);
                }
            });
        } else {
            gui.set(53, ItemUtil.buildGuiIcon("ctm:icon_confirm", Material.NETHER_STAR,
                "<#FACC15><bold>Rango Máximo Alcanzado</bold>", List.of("<#4ADE80>¡Honor supremo!")), null);
        }

        p.openInventory(gui.inv);
    }

    // ==================== 7. /jobs (54 slots · gui_jobs) ====================
    public void openJobs(Player p) {
        CtmHolder gui = createGui("jobs", "ctm:gui_jobs", 54, "Trabajos");
        var prof = plugin.db().getPlayerProfile(p.getUniqueId());
        var jobsMap = plugin.db().getPlayerJobs(p.getUniqueId());
        double cap = plugin.jobs().getPersonalDailyCap(p.getUniqueId());
        double earned = plugin.jobs().getTotalDailyEarned(p.getUniqueId());

        // Slot 0 (top-left, mirror of Clandestine slot 8): Hechicero (Artes Arcanas)
        int sorcLvl = jobsMap.getOrDefault(JobManager.SORCERER_JOB_ID, new DatabaseManager.JobData(JobManager.SORCERER_JOB_ID, 0, 0.0, 0)).level();
        gui.set(0, ItemUtil.buildGuiIcon(null, Material.AMETHYST_SHARD,
            "<#C084FC><bold>✦ Oficio: Hechicero</bold>",
            List.of(
                sorcLvl > 0
                    ? "<#4ADE80>Desbloqueado · <#FACC15>Nv." + sorcLvl + "/" + JobManager.MAX_JOB_LEVEL
                    : "<#FACC15>Sin desbloquear <#94A3B8>(Artes Arcanas)",
                "<#CBD5E1>Maná bonus: <#38BDF8>+" + (int) JobManager.sorcererMaxManaBonus(sorcLvl)
                    + " <#475569>· <#CBD5E1>Regen: <#38BDF8>+" + String.format("%.1f/s", JobManager.sorcererRegenBonus(sorcLvl)),
                "<#CBD5E1>Slots Mesa de Tejido: <#F8FAFC>" + JobManager.sorcererMaxSlots(Math.max(1, sorcLvl)),
                "<#E879F9>▸ Clic para desbloquear, subir nivel y abrir mesas"
            )),
            e -> { clickSound(p); openSorcererJob(p); });

        // Slot 4 (Blue top frame): Daily Cap summary
        gui.set(4, ItemUtil.buildGuiIcon("ctm:icon_jobs", Material.GOLD_INGOT,
            "<#FACC15><bold>Topes Diarios por Oficio</bold>",
            List.of(
                "<#CBD5E1>Total ganado hoy: <#4ADE80>" + TextUtil.formatSoles(earned) + " / " + TextUtil.formatSoles(cap),
                "<#CBD5E1>Cada oficio tiene su propio tope diario",
                "<#CBD5E1>Subir nivel suma <#FACC15>+200 S/ <#CBD5E1>y <#4ADE80>+10% pago <#CBD5E1>en ese oficio",
                "<#94A3B8>Niveles totales: <#38BDF8>" + plugin.jobs().getTotalLevels(p.getUniqueId()) + " / " + JobManager.totalMaxJobLevels()
            )), null);

        // 3 vertical card columns aligned to gui_jobs.png (6 base jobs only):
        // Top row jobs: 10, 13, 16 (progress cards below: 19, 22, 25)
        // Bottom row jobs: 28, 31, 34 (progress cards below: 37, 40, 43)
        int[] jSlots = {10, 13, 16, 28, 31, 34};
        int[] progSlots = {19, 22, 25, 37, 40, 43};
        List<JobManager.JobDef> base = plugin.jobs().getBaseJobs();
        for (int i = 0; i < base.size() && i < jSlots.length; i++) {
            renderJobCard(gui, p, base.get(i), jobsMap, jSlots[i], progSlots[i], () -> openJobs(p));
        }

        // Slot 8 (top-right): Oficios Clandestinos sub-menu (Choro / Asesino)
        int choroLvl = jobsMap.getOrDefault("choro", new DatabaseManager.JobData("choro", 0, 0.0, 0)).level();
        int asesinoLvl = jobsMap.getOrDefault("asesino", new DatabaseManager.JobData("asesino", 0, 0.0, 0)).level();
        int activeChoros = plugin.clandestine() != null ? plugin.clandestine().getActiveChoroCount() : 0;
        int activeAssassins = plugin.clandestine() != null ? plugin.clandestine().getActiveAssassinCount() : 0;
        gui.set(8, ItemUtil.buildGuiIcon(null, Material.NETHERITE_SWORD,
            "<#F87171><bold>Oficios Clandestinos</bold>",
            List.of(
                "<#CBD5E1>Choro: <#FACC15>Nv." + choroLvl + " <#94A3B8>· Asesino: <#FACC15>Nv." + asesinoLvl,
                "<#94A3B8>Activos en TAB: <#FACC15>💰 " + activeChoros + " <#94A3B8>· <#F87171>🗡 " + activeAssassins,
                "<#94A3B8>Choro req. 3 oficios Nv.3 · Asesino req. Choro Nv.2",
                "<#FACC15>▸ Clic para abrir"
            )),
            e -> { clickSound(p); openClandestineJobs(p); });

        // Quick access buttons for Phase 5 daily job systems (Slots 46, 47, 48)
        gui.set(46, ItemUtil.buildGuiIcon(null, Material.DIAMOND_PICKAXE,
            "<#38BDF8><bold>⛏ Trueque Minero</bold>",
            List.of(
                "<#CBD5E1>Intercambia minerales diarios y encargos",
                "<#94A3B8>Nv.11 (Maestro Prospectador): Trueque de Iridio",
                "<#38BDF8>▸ Clic o usa /minero"
            )),
            e -> { clickSound(p); if (plugin.minerTrades() != null) plugin.minerTrades().openGui(p); });
        gui.set(47, ItemUtil.buildGuiIcon(null, Material.OAK_STAIRS,
            "<#4ADE80><bold>🪓 Encargos Leñador</bold>",
            List.of(
                "<#CBD5E1>Entrega escaleras, carbón y carpintería",
                "<#94A3B8>Nv.11 (Maestro Carpintero): +25% pago y VIP",
                "<#4ADE80>▸ Clic o usa /lenador"
            )),
            e -> { clickSound(p); if (plugin.woodcutterCommissions() != null) plugin.woodcutterCommissions().openGui(p); });
        gui.set(48, ItemUtil.buildGuiIcon(null, Material.WITHER_SKELETON_SKULL,
            "<#F59E0B><bold>⚔ Invocar Jefe (Cazador)</bold>",
            List.of(
                "<#CBD5E1>Duelos privados diarios (Nv.11–16)",
                "<#94A3B8>Overworld · Nether (incl. El Muki) · End",
                "<#F59E0B>▸ Clic o usa /cazador"
            )),
            e -> { clickSound(p); if (plugin.hunterSummons() != null) plugin.hunterSummons().openGui(p); });

        // Slot 50: Nuevo oficio de Ley (Rondero Andino / Policía Virreinal)
        int lawLvl = jobsMap.getOrDefault(JobManager.LAW_JOB_ID, new DatabaseManager.JobData(JobManager.LAW_JOB_ID, 0, 0.0, 0)).level();
        String lawRoleName = JobManager.getJobDisplayNameForBranch(JobManager.LAW_JOB_ID, prof.rankBranch());
        boolean lawDuty = plugin.law() != null && plugin.law().isOnDuty(p.getUniqueId());
        int lawCount = plugin.law() != null ? plugin.law().getActiveOfficerCount() : 0;
        gui.set(50, ItemUtil.buildGuiIcon(
            "VIRREINAL".equalsIgnoreCase(prof.rankBranch()) ? ItemUtil.LAW_MACANA_ID : ItemUtil.LAW_SAN_MARTIN_ID,
            Material.SHIELD,
            "<#38BDF8><bold>🛡 " + lawRoleName + " (/ley)</bold>",
            List.of(
                lawLvl > 0
                    ? "<#4ADE80>Desbloqueado · <#FACC15>Nv." + lawLvl + "/" + JobManager.MAX_JOB_LEVEL + (lawDuty ? " <#38BDF8>(En servicio)" : "")
                    : "<#FACC15>Sin desbloquear <#94A3B8>(Costo: " + TextUtil.formatSoles(plugin.economyConfig().jobUnlockCost(JobManager.LAW_JOB_ID, 1800.0)) + ")",
                "<#CBD5E1>Raids: Soles + XP + Looting extra",
                "<#CBD5E1>Alertas: Despacho 1–3 · TP 15–20m",
                "<#94A3B8>Activos en TAB: <#38BDF8>🛡 " + lawCount,
                lawLvl > 0
                    ? "<#38BDF8>▸ Clic para entrar/salir de servicio"
                    : "<#FACC15>▸ Clic para desbloquear"
            )),
            e -> {
                clickSound(p);
                if (lawLvl <= 0) {
                    plugin.jobs().unlockOrUpgradeJob(p, JobManager.LAW_JOB_ID);
                    openJobs(p);
                } else if (plugin.law() != null) {
                    plugin.law().toggleDuty(p);
                    openJobs(p);
                }
            });

        // Slot 49 (Blue bottom frame): Back to /menu; Slot 53 (Red frame): Close
        gui.set(49, ItemUtil.buildGuiIcon("ctm:icon_prev", Material.ARROW, "<#CBD5E1>← Volver a /menu", List.of()),
            e -> { clickSound(p); openMenu(p); });
        gui.set(53, ItemUtil.buildGuiIcon("ctm:icon_close", Material.BARRIER, "<#F87171>Cerrar", List.of()),
            e -> { clickSound(p); p.closeInventory(); });

        p.openInventory(gui.inv);
    }

    // ==================== 7A-2. Hechicero / Artes Arcanas (54 slots · gui_jobs) ====================
    public void openSorcererJob(Player p) {
        CtmHolder gui = createGui("jobs_hechicero", "ctm:gui_jobs", 54, "Hechicero");
        var jobsMap = plugin.db().getPlayerJobs(p.getUniqueId());
        int lvl = jobsMap.getOrDefault(JobManager.SORCERER_JOB_ID, new DatabaseManager.JobData(JobManager.SORCERER_JOB_ID, 0, 0.0, 0)).level();
        int maxRegs = JobManager.sorcererMaxRegisterCount(lvl);
        String regsLabel = maxRegs == 0 ? "Ninguno (Nv.3+)" : (maxRegs == 1 ? "A" : (maxRegs == 2 ? "A, B" : "A, B, C"));

        gui.set(4, ItemUtil.buildGuiIcon(null, Material.AMETHYST_CLUSTER,
            "<#C084FC><bold>✦ Hechicería y Lenguaje Rúnico</bold>",
            List.of(
                "<#CBD5E1>Maná actual: <#38BDF8>" + plugin.mana().formatCurrentAndMax(p.getUniqueId()),
                "<#CBD5E1>Slots de cinta: <#FACC15>" + JobManager.sorcererMaxSlots(Math.max(1, lvl))
                    + " <#475569>· <#CBD5E1>Memoria: <#FACC15>" + regsLabel,
                "<#CBD5E1>Modo Bucle (∞): " + (JobManager.sorcererAllowsLoop(lvl) ? "<#4ADE80>Desbloqueado" : "<#94A3B8>Nv.8+"),
                "<#94A3B8>Programa varitas y pergaminos con runas combinables"
            )), null);

        JobManager.JobDef sorcDef = plugin.jobs().getJobs().stream()
            .filter(j -> JobManager.SORCERER_JOB_ID.equals(j.id()))
            .findFirst().orElse(null);
        if (sorcDef != null) {
            renderJobCard(gui, p, sorcDef, jobsMap, 13, 22, () -> openSorcererJob(p));
        }

        gui.set(28, ItemUtil.buildGuiIcon("ctm:runic_loom", Material.ENCHANTING_TABLE,
            "<#C084FC><bold>Mesa de Tejido Rúnico</bold>",
            List.of(
                "<#CBD5E1>Programa varitas, báculos y pergaminos",
                lvl > 0 ? "<#4ADE80>▸ Clic para abrir (/hechizo mesa)" : "<#F87171>🔒 Desbloquea Hechicero arriba primero"
            )),
            e -> { clickSound(p); if (plugin.sorcery() != null) plugin.sorcery().openLoom(p); });

        gui.set(30, ItemUtil.buildGuiIcon("ctm:transmutation_table", Material.BREWING_STAND,
            "<#38BDF8><bold>Mesa de Transmutación</bold>",
            List.of(
                "<#CBD5E1>Transmuta reactivos, runas T1–T3, pociones y esencias",
                "<#4ADE80>▸ Clic para abrir (/hechizo transmutar)"
            )),
            e -> { clickSound(p); if (plugin.sorcery() != null) plugin.sorcery().openTransmutation(p); });

        gui.set(32, ItemUtil.buildGuiIcon("ctm:spell_scroll", Material.ENCHANTED_BOOK,
            "<#4ADE80><bold>Encargos Diarios Arcanos</bold>",
            List.of(
                "<#CBD5E1>4 encargos diarios de reactivos, runas y pergaminos",
                lvl > 0 ? "<#4ADE80>▸ Clic para abrir (/hechizo encargos)" : "<#F87171>🔒 Desbloquea Hechicero arriba primero"
            )),
            e -> { clickSound(p); if (plugin.sorcery() != null) plugin.sorcery().openCommissions(p); });

        gui.set(34, ItemUtil.buildGuiIcon(null, Material.REDSTONE_TORCH,
            "<#FACC15><bold>Modo Traza / Debug</bold>",
            List.of(
                "<#CBD5E1>Muestra en partículas pos/dir y en chat cada rama SI",
                "<#4ADE80>▸ Clic para alternar (/hechizo debug)"
            )),
            e -> { clickSound(p); if (plugin.sorcery() != null) plugin.sorcery().toggleDebug(p); openSorcererJob(p); });

        gui.set(49, ItemUtil.buildGuiIcon("ctm:icon_prev", Material.ARROW, "<#CBD5E1>← Volver a Trabajos", List.of()),
            e -> { clickSound(p); openJobs(p); });
        gui.set(53, ItemUtil.buildGuiIcon("ctm:icon_close", Material.BARRIER, "<#F87171>Cerrar", List.of()),
            e -> { clickSound(p); p.closeInventory(); });

        p.openInventory(gui.inv);
    }

    // ==================== 7B. Oficios Clandestinos (54 slots · gui_jobs) ====================
    public void openClandestineJobs(Player p) {
        CtmHolder gui = createGui("jobs_clandestinos", "ctm:gui_jobs", 54, "Oficios Clandestinos");
        var jobsMap = plugin.db().getPlayerJobs(p.getUniqueId());
        var clan = plugin.clandestine();

        gui.set(4, ItemUtil.buildGuiIcon(null, Material.NETHERITE_SWORD,
            "<#F87171><bold>Oficios Clandestinos</bold>",
            List.of("<#CBD5E1>Ambos se activan/desactivan (CD 1h jugable)",
                "<#94A3B8>Visibles en TAB para todos · Bloqueados en zonas seguras")), null);

        List<JobManager.JobDef> list = plugin.jobs().getClandestineJobs();
        int[] jSlots = {10, 16};
        int[] progSlots = {19, 25};
        for (int i = 0; i < list.size() && i < jSlots.length; i++) {
            renderJobCard(gui, p, list.get(i), jobsMap, jSlots[i], progSlots[i], () -> openClandestineJobs(p));
        }

        // Left column (Choro): Slot 28 Toggle + Slot 37 Active Choros list
        boolean choroActive = clan != null && clan.isChoroActive(p.getUniqueId());
        long choroToggleCd = clan != null ? clan.getChoroToggleCooldownRemainingSec(p.getUniqueId()) : 0L;
        long choroRobCd = clan != null ? clan.getChoroCooldownRemainingSec(p.getUniqueId()) : 0L;
        gui.set(28, ItemUtil.buildGuiIcon(null, choroActive ? Material.YELLOW_DYE : Material.GRAY_DYE,
            (choroActive ? "<#FACC15><bold>Choro: ACTIVO [💰]</bold>" : "<#94A3B8><bold>Choro: Inactivo</bold>"),
            List.of(
                choroToggleCd > 0 ? "<#F87171>⏳ Cambio disponible en " + TextUtil.formatDuration(choroToggleCd) + " (jugable)" : "<#4ADE80>✔ Puedes cambiar el estado",
                choroRobCd > 0 ? "<#FACC15>⏳ Próximo robo en " + TextUtil.formatDuration(choroRobCd) : "<#4ADE80>✔ Robo disponible (Shift+Clic espalda)",
                "<#94A3B8>Comando rápido: /choro · Solo dinero (1%–3%, tope 500 S/)",
                "<#FACC15>▸ Clic para " + (choroActive ? "desactivar" : "activar")
            )),
            e -> { clickSound(p); if (clan != null) clan.toggleChoro(p); openClandestineJobs(p); });

        int choroCount = clan != null ? clan.getActiveChoroCount() : 0;
        List<String> choroNames = clan != null ? clan.getActiveChoroNames() : List.of();
        gui.set(37, ItemUtil.buildGuiIcon(null, Material.GOLD_NUGGET,
            "<#FACC15><bold>Choros activos: " + choroCount + "</bold>",
            List.of(
                choroNames.isEmpty() ? "<#94A3B8>Ninguno conectado" : "<#F8FAFC>" + String.join(", ", choroNames),
                "<#94A3B8>También visibles en TAB con <#FACC15>[💰]",
                "<#FACC15>▸ Clic para listar en el chat (/choro lista)"
            )),
            e -> { clickSound(p); p.closeInventory(); if (clan != null) clan.showActiveChoros(p); });

        // Center (Slot 31): Contratos /bounty
        gui.set(31, ItemUtil.buildGuiIcon(null, Material.PAPER,
            "<#38BDF8><bold>Contratos (/bounty)</bold>",
            List.of(
                "<#CBD5E1>Crea o acepta contratos de recompensa",
                "<#94A3B8>Aviso al objetivo: 2h online · Expira: 5h online",
                "<#FACC15>▸ Clic para ver contratos activos"
            )),
            e -> { clickSound(p); p.closeInventory(); if (clan != null) clan.handleBountyCommand(p, new String[]{"lista"}); });

        // Right column (Asesino): Slot 34 Toggle + Slot 43 Active Assassins list
        boolean active = clan != null && clan.isAssassinActive(p.getUniqueId());
        long asCd = clan != null ? clan.getAssassinCooldownRemainingSec(p.getUniqueId()) : 0L;
        gui.set(34, ItemUtil.buildGuiIcon(null, active ? Material.RED_DYE : Material.GRAY_DYE,
            (active ? "<#F87171><bold>Asesino: ACTIVO [🗡]</bold>" : "<#94A3B8><bold>Asesino: Inactivo</bold>"),
            List.of(
                asCd > 0 ? "<#F87171>⏳ Cambio disponible en " + TextUtil.formatDuration(asCd) + " (jugable)" : "<#4ADE80>✔ Puedes cambiar el estado",
                "<#94A3B8>Se desactiva solo tras matar a un jugador",
                "<#94A3B8>Comando rápido: /asesino",
                "<#FACC15>▸ Clic para " + (active ? "desactivar" : "activar")
            )),
            e -> { clickSound(p); if (clan != null) clan.toggleAssassin(p); openClandestineJobs(p); });

        int activeCount = clan != null ? clan.getActiveAssassinCount() : 0;
        List<String> names = clan != null ? clan.getActiveAssassinNames() : List.of();
        gui.set(43, ItemUtil.buildGuiIcon(null, Material.SKELETON_SKULL,
            "<#F87171><bold>Asesinos activos: " + activeCount + "</bold>",
            List.of(
                names.isEmpty() ? "<#94A3B8>Ninguno conectado" : "<#FACC15>" + String.join(", ", names),
                "<#94A3B8>También visibles en TAB con <#F87171>[🗡]",
                "<#FACC15>▸ Clic para listar en el chat (/asesino lista)"
            )),
            e -> { clickSound(p); p.closeInventory(); if (clan != null) clan.showActiveAssassins(p); });

        gui.set(49, ItemUtil.buildGuiIcon("ctm:icon_prev", Material.ARROW, "<#CBD5E1>← Volver a Trabajos", List.of()),
            e -> { clickSound(p); openJobs(p); });
        gui.set(53, ItemUtil.buildGuiIcon("ctm:icon_close", Material.BARRIER, "<#F87171>Cerrar", List.of()),
            e -> { clickSound(p); p.closeInventory(); });

        p.openInventory(gui.inv);
    }

    private void renderJobCard(CtmHolder gui, Player p, JobManager.JobDef def,
                               java.util.Map<String, DatabaseManager.JobData> jobsMap,
                               int jobSlot, int progSlot, Runnable reopen) {
        DatabaseManager.JobData jd = jobsMap.getOrDefault(def.id(), new DatabaseManager.JobData(def.id(), 0, 0.0, 0));
        int lvl = jd.level();
        int nextLvl = lvl + 1;
        int maxLvl = JobManager.maxLevelForJob(def.id());
        boolean isFisher = JobManager.FISHER_JOB_ID.equals(def.id());
        boolean isInfernalNext = isFisher && nextLvl == JobManager.FISHER_MAX_LEVEL;
        boolean firstFree = (lvl == 0) && JobManager.isFirstBaseJobFree(jobsMap, def.id());
        double cost = (lvl == 0) ? (firstFree ? 0.0 : def.unlockCost()) : plugin.jobs().getLevelUpCostForPlayer(p.getUniqueId(), def.id(), nextLvl);
        int reqAct = JobManager.computeRequiredActions(def, nextLvl);
        boolean solesOnly = JobManager.isSolesOnlyUpgradeJob(def.id());
        boolean readyAct = (lvl == 0) || (lvl < maxLvl && (solesOnly || jd.actionsDone() >= reqAct));
        boolean blacksmithLocked = lvl == 0 && JobManager.BLACKSMITH_JOB_ID.equals(def.id())
            && !JobManager.canUnlockBlacksmith(jobsMap);
        long basicAt3 = blacksmithLocked
            ? JobManager.countBasicJobsAtLevel(jobsMap, JobManager.BLACKSMITH_REQUIRED_BASIC_LEVEL)
            : 0L;

        String ctaLine = (lvl == 0)
            ? (blacksmithLocked
                ? "<#F87171>🔒 Req: 2 jobs base Nv.3 (" + basicAt3 + "/2)"
                : (firstFree
                    ? "<#4ADE80>▸ ¡1.er Oficio GRATIS! Clic para Desbloquear"
                    : "<#FACC15>▸ Clic para Desbloquear (" + TextUtil.formatSoles(cost) + ")"))
            : (lvl >= maxLvl)
                ? (isFisher ? "<#F97316><bold>🔥 Pescador Infernal (11/11)</bold>" : "<#4ADE80>✔ Nivel Máximo (" + maxLvl + "/" + maxLvl + ")")
                : (solesOnly
                    ? "<#4ADE80>▸ Clic para subir a Nv." + nextLvl + " (" + TextUtil.formatSoles(cost) + ")"
                    : (readyAct
                        ? "<#4ADE80>▸ ¡Meta lista! Clic para Nv." + nextLvl + " (" + TextUtil.formatSoles(cost) + ")"
                        : "<#F87171>🔒 Faltan " + (reqAct - jd.actionsDone()) + " " + def.actionLabel() + " para Nv." + nextLvl));

        boolean isSpecialDailyJob = lvl > 0 && (
            JobManager.MINER_JOB_ID.equals(def.id())
            || JobManager.WOODCUTTER_JOB_ID.equals(def.id())
            || JobManager.HUNTER_JOB_ID.equals(def.id())
        );
        String specialTitle = JobManager.specialLevelTitle(def.id(), lvl);

        Consumer<InventoryClickEvent> handler = e -> {
            if (e.isRightClick() && isSpecialDailyJob) {
                clickSound(p);
                if (JobManager.MINER_JOB_ID.equals(def.id()) && plugin.minerTrades() != null) {
                    plugin.minerTrades().openGui(p);
                } else if (JobManager.WOODCUTTER_JOB_ID.equals(def.id()) && plugin.woodcutterCommissions() != null) {
                    plugin.woodcutterCommissions().openGui(p);
                } else if (JobManager.HUNTER_JOB_ID.equals(def.id()) && plugin.hunterSummons() != null) {
                    plugin.hunterSummons().openGui(p);
                }
                return;
            }
            plugin.jobs().unlockOrUpgradeJob(p, def.id());
            reopen.run();
        };

        boolean isClandestine = JobManager.CLANDESTINE_IDS.contains(def.id());
        var eco = plugin.economyConfig();
        double jobCap = isClandestine ? 0.0
            : JobManager.computeJobDailyCap(lvl, eco.jobsBaseDailyCap(), eco.jobsCapPerLevel(), eco.jobsMaxDailyCap());
        double jobEarned = isClandestine ? 0.0 : jd.earnedForDay(plugin.currentDayKey());

        List<String> cardLore = new java.util.ArrayList<>();
        if (!isClandestine) {
            if (lvl > 0) {
                cardLore.add("<#CBD5E1>Tope hoy: <#4ADE80>" + TextUtil.formatSoles(jobEarned)
                    + " <#64748B>/ <#FACC15>" + TextUtil.formatSoles(jobCap));
            } else {
                double lv1Cap = JobManager.computeJobDailyCap(1, eco.jobsBaseDailyCap(), eco.jobsCapPerLevel(), eco.jobsMaxDailyCap());
                cardLore.add("<#CBD5E1>Tope diario propio: <#FACC15>" + TextUtil.formatSoles(lv1Cap)
                    + " <#94A3B8>(+200 S//nv.)");
            }
            cardLore.add("<#CBD5E1>Bono pago: <#4ADE80>+" + String.format("%.0f%%", Math.max(0, lvl - 1) * def.moneyPctPerLvl() * 100.0)
                + " <#94A3B8>(+" + String.format("%.0f%%", def.moneyPctPerLvl() * 100.0) + "/nv.)");
        } else {
            cardLore.add("<#CBD5E1>Bono dinero: <#4ADE80>+" + String.format("%.1f%%", Math.max(0, lvl - 1) * def.moneyPctPerLvl() * 100.0));
        }
        cardLore.add("<#CBD5E1>Ventaja: <#38BDF8>" + def.perkDescription());
        if (isInfernalNext) {
            var fs = plugin.db().getFishPlayerState(p.getUniqueId());
            double disc = FishingMath.computeInfernalUpgradeDiscount(
                fs.caughtRare(), fs.caughtEpic(), fs.caughtLegendary(),
                eco.fishingInfernalDiscountRare(), eco.fishingInfernalDiscountEpic(), eco.fishingInfernalDiscountLegendary()
            );
            int rarePct = (int) Math.round(eco.fishingInfernalDiscountRare() * 100);
            int epicPct = (int) Math.round(eco.fishingInfernalDiscountEpic() * 100);
            int legPct = (int) Math.round(eco.fishingInfernalDiscountLegendary() * 100);
            cardLore.add("<#F97316>Ascenso Infernal: <#FACC15>" + TextUtil.formatSoles(eco.fishingInfernalBaseCost())
                + " <#4ADE80>(-" + Math.round(disc * 100) + "%)");
            cardLore.add((fs.caughtRare() ? "<#4ADE80>✔" : "<#F87171>✘") + " Raro -" + rarePct + "% <#64748B>· "
                + (fs.caughtEpic() ? "<#4ADE80>✔" : "<#F87171>✘") + " Épico -" + epicPct + "% <#64748B>· "
                + (fs.caughtLegendary() ? "<#4ADE80>✔" : "<#F87171>✘") + " Legendario -" + legPct + "%");
        }
        cardLore.add(ctaLine);
        if (specialTitle != null) {
            cardLore.add("<#FACC15>★ Título: " + specialTitle);
        }
        if (isSpecialDailyJob) {
            cardLore.add("<#38BDF8>▸ Clic der.: Abrir actividad diaria");
        }

        gui.set(jobSlot, ItemUtil.buildGuiIcon(null, def.icon(),
            (lvl > 0 ? (isFisher && lvl >= maxLvl ? "<#F97316>" : "<#4ADE80>") : "<#94A3B8>") + "<bold>" + def.displayName() + "</bold> <#FACC15>(Nv." + lvl + "/" + maxLvl + ")",
            cardLore), handler);

        Material progMat = (lvl == 0) ? Material.GRAY_STAINED_GLASS_PANE
            : (lvl >= maxLvl || readyAct) ? Material.LIME_STAINED_GLASS_PANE
            : Material.YELLOW_STAINED_GLASS_PANE;
        String progTitle = (lvl == 0) ? "<#94A3B8>Oficio Bloqueado"
            : (lvl >= maxLvl) ? (specialTitle != null
                ? "<#FACC15>★ " + specialTitle + " (" + jd.actionsDone() + " " + def.actionLabel() + ")"
                : "<#FACC15>Maestro (" + jd.actionsDone() + " " + def.actionLabel() + ")")
            : (solesOnly
                ? "<#38BDF8>Ascenso a Nv." + nextLvl + " <#FACC15>(Solo Soles)"
                : "<#38BDF8>Progreso Nv." + nextLvl + ": <#FACC15>" + jd.actionsDone() + "/" + reqAct + " " + def.actionLabel());
        List<String> progLore = (lvl == 0)
            ? (firstFree
                ? List.of("<#4ADE80>Primer oficio base gratis (0 S/)")
                : List.of("<#CBD5E1>Desbloquea por <#FACC15>" + TextUtil.formatSoles(cost)))
            : (lvl >= maxLvl)
                ? List.of("<#4ADE80>██████████ 100%")
                : (solesOnly
                    ? List.of(
                        "<#CBD5E1>Sin requisito de forjas ni armaduras",
                        "<#CBD5E1>Costo ascenso (+30%): <#FACC15>" + TextUtil.formatSoles(cost),
                        "<#4ADE80>✔ Clic para ascender ahora"
                    )
                    : List.of(
                        JobManager.renderProgressBar(jd.actionsDone(), reqAct),
                        "<#CBD5E1>Costo ascenso: <#FACC15>" + TextUtil.formatSoles(cost),
                        readyAct ? "<#4ADE80>✔ Clic para ascender ahora" : "<#94A3B8>Realiza actividad para desbloquear"
                    ));
        gui.set(progSlot, ItemUtil.buildGuiIcon(null, progMat, progTitle, progLore), handler);
    }

    // ==================== 8. /recompensas (54 slots · gui_recompensas · Empty State obligatorio) ====================
    public void openRecompensas(Player p) {
        CtmHolder gui = createGui("recompensas", "ctm:gui_recompensas", 54, "Recompensas");
        List<DatabaseManager.RewardRecord> list = plugin.db().getPendingRewards(p.getUniqueId());

        if (list.isEmpty()) {
            // Mandatory Empty State per UI_UX_RULES.md + Spec 06 §3.3
            gui.set(22, ItemUtil.buildGuiIcon("ctm:icon_boss", Material.ENDER_CHEST,
                "<#CBD5E1><bold>Sin recompensas pendientes</bold>",
                List.of(
                    "<#94A3B8>Participa en la cacería de Jefes (≥5% daño)",
                    "<#94A3B8>y tu botín instanciado aparecerá aquí.",
                    "<#FACC15>▸ Clic para ver el Radar de Jefes (/boss)"
                )),
                e -> { clickSound(p); openBosses(p); });
        } else {
            int[] grid = {10,11,12,13,14,15,16, 19,20,21,22,23,24,25, 28,29,30,31,32,33,34};
            for (int i = 0; i < Math.min(grid.length, list.size()); i++) {
                DatabaseManager.RewardRecord rec = list.get(i);
                ItemStack icon = ItemUtil.buildGuiIcon(rec.itemId(), Material.CHEST,
                    "<#FACC15>×" + rec.amount() + " " + rec.itemId(),
                    List.of("<#CBD5E1>Origen: <#38BDF8>" + rec.source(), "<#4ADE80>▸ Clic para reclamar"));
                gui.set(grid[i], icon, e -> {
                    if (plugin.db().deletePendingReward(rec.id(), p.getUniqueId())) {
                        ItemUtil.giveOrDrop(p, rewardStack(rec));
                        p.playSound(p.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.8f, 1.25f);
                    }
                    openRecompensas(p);
                });
            }

            // Single Primary CTA: "Reclamar Todo"
            gui.set(53, ItemUtil.buildGuiIcon("ctm:icon_confirm", Material.EMERALD,
                "<#4ADE80><bold>Reclamar Todo (" + list.size() + ")</bold>",
                List.of("<#CBD5E1>Transfiere todo tu botín al inventario.")),
                e -> {
                    int claimed = 0;
                    for (DatabaseManager.RewardRecord rec : list) {
                        if (plugin.db().deletePendingReward(rec.id(), p.getUniqueId())) {
                            ItemUtil.giveOrDrop(p, rewardStack(rec));
                            claimed++;
                        }
                    }
                    p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.8f, 1.2f);
                    p.sendMessage(TextUtil.msg("<#4ADE80>✔ Reclamaste " + claimed + " recompensas de Jefes."));
                    openRecompensas(p);
                });
        }

        gui.set(48, ItemUtil.buildGuiIcon("ctm:icon_prev", Material.ARROW, "<#CBD5E1>← Volver a /menu", List.of()),
            e -> { clickSound(p); openMenu(p); });
        p.openInventory(gui.inv);
    }

    /** Reconstruye el ítem exacto si hay {@code item_bytes_b64}; si no, usa buildItem (fallback). */
    private ItemStack rewardStack(DatabaseManager.RewardRecord rec) {
        ItemStack s = ItemUtil.deserializeBase64(rec.itemBytesB64());
        return s != null ? s : ItemUtil.buildItem(rec.itemId(), rec.amount());
    }

    // ==================== 9. La Paisana Jacinta (27 slots · gui_jacinta) ====================
    public void openJacinta(Player p) {
        CtmHolder gui = createGui("jacinta", "ctm:gui_jacinta", 27, "La Paisana Jacinta");
        var prof = plugin.db().getPlayerProfile(p.getUniqueId());
        double passPrice = plugin.ranks().getMiningPassPrice(prof);
        boolean hasPass = plugin.currentDayKey().equals(prof.miningPassDay()) || prof.rankLevel() >= 5;

        // Row 0: Pase Minero (Slot 2), Info Alturas/Soroche (Slot 4), Countdown 6 AM (Slot 6)
        gui.set(2, ItemUtil.buildGuiIcon("ctm:pase_minero", Material.PAPER,
            "<#38BDF8>Pase Minero",
            List.of(hasPass ? "<#4ADE80>✔ Activo hoy" : "<#FACC15>Comprar (" + TextUtil.formatSoles(passPrice) + ")",
                "<#94A3B8>Válido hasta las 6:00 AM PET")),
            e -> {
                if (hasPass) return;
                if (plugin.eco().withdraw(p, passPrice)) {
                    if (plugin.tinka() != null) plugin.tinka().recordServiceFee(p, passPrice);
                    plugin.db().updatePlayerColumn(p.getUniqueId(), "mining_pass_day", plugin.currentDayKey());
                    p.playSound(p.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.9f, 1.2f);
                    openJacinta(p);
                } else {
                    p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.8f, 1.0f);
                }
            });

        gui.set(4, ItemUtil.buildGuiIcon("ctm:osmium_ore", Material.SNOWBALL,
            "<#FACC15>Guía de La Rinconada",
            List.of("<#CBD5E1>Titanio Y10..85 · Tungsteno Y-35..25",
                "<#CBD5E1>Osmio Y-56..-8 · Iridio Y-60..-24 (Sin Fortuna)",
                "<#38BDF8>El Muki spawnea en cuevas Y < 30 (0.3%)")), null);

        gui.set(6, ItemUtil.buildGuiIcon(null, Material.CLOCK,
            "<#F87171>Reinicio 6:00 AM PET",
            List.of("<#CBD5E1>Falta: <#FACC15>" + plugin.rinconadaReset().getCountdownTo6Am(),
                "<#F87171>Lápidas no recogidas se pierden a las 6 AM")), null);

        // Row 1: The 4 Peruvian consumables at exact cols 1, 3, 5, 7 (Slots 10, 12, 14, 16)
        Object[][] supplies = {
            {10, "ctm:mate_de_coca", "Mate de Coca", plugin.economyConfig().mateDeCocaPrice(), "Inmunidad al Soroche 10m + 15 Maná"},
            {12, "ctm:inca_kola", "Inca Kola", 550.0, "+45 Maná instantáneo + Prisa I 45s"},
            {14, "ctm:ceviche", "Ceviche Peruano", 800.0, "Fuerza I + 10% daño a Jefes (90s)"},
            {16, "ctm:causa_limena", "Causa Limeña", 750.0, "Resistencia I 60s + Absorción +2 ♥"}
        };
        for (Object[] row : supplies) {
            int slot = (int) row[0];
            String itemId = (String) row[1];
            String name = (String) row[2];
            double price = (double) row[3];
            String desc = (String) row[4];
            gui.set(slot, ItemUtil.buildGuiIcon(itemId, Material.COOKED_BEEF,
                "<#FACC15>" + name + " <#4ADE80>(" + TextUtil.formatSoles(price) + ")",
                List.of("<#CBD5E1>" + desc, "<#4ADE80>▸ Clic para comprar ×1")),
                e -> {
                    if (!plugin.eco().withdraw(p, price)) {
                        p.sendMessage(TextUtil.msg("<#F87171>No te alcanza para " + name + " (" + TextUtil.formatSoles(price) + ")."));
                        p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.8f, 1.0f);
                        return;
                    }
                    ItemUtil.giveOrDrop(p, ItemUtil.buildItem(itemId, 1));
                    p.playSound(p.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.8f, 1.2f);
                    p.sendActionBar(TextUtil.mm("<#4ADE80>✔ Compraste <#FACC15>" + name));
                });
        }

        // Row 2: Slot 18 Glosario, Slot 22 Primary CTA "Volver al Spawn Seguro", Slot 26 Cerrar
        gui.set(18, ItemUtil.buildGuiIcon("ctm:icon_glosario", Material.BOOK, "<#38BDF8>Glosario", List.of()),
            e -> { clickSound(p); openGlosario(p, 4); });

        gui.set(22, ItemUtil.buildGuiIcon("ctm:icon_confirm", Material.ENDER_PEARL,
            "<#4ADE80><bold>Volver al Spawn Seguro</bold>",
            List.of("<#CBD5E1>Teletransporte inmediato al Overworld.")),
            e -> {
                clickSound(p);
                p.closeInventory();
                if (plugin.phone().isInPvpCombat(p.getUniqueId())) {
                    p.sendMessage(TextUtil.msg("<#F87171>No puedes regresar al Spawn mientras estás en combate PvP."));
                    return;
                }
                p.teleport(plugin.rinconadaReset().getOverworldSpawn());
                p.sendMessage(TextUtil.msg("<#4ADE80>✔ Regresaste sano y salvo al Spawn del Overworld."));
            });

        gui.set(26, ItemUtil.buildGuiIcon("ctm:icon_close", Material.BARRIER, "<#F87171>Cerrar", List.of()),
            e -> { clickSound(p); p.closeInventory(); });

        p.openInventory(gui.inv);
    }

    // ==================== 10. Las Cucardas (27 slots · gui_cucardas) ====================
    public void openCucardas(Player p, String npcName) {
        CtmHolder gui = createGui("cucardas", "ctm:gui_cucardas", 27, "Las Cucardas");
        var prof = plugin.db().getPlayerProfile(p.getUniqueId());
        double cost = plugin.economyConfig().cucardasServiceCost();
        String hearts = String.format("%.1f / 3.0 ♥", prof.cucardasExtraHp() / 2.0);
        boolean deslechado = plugin.cucardas().isDeslechado(p.getUniqueId());

        gui.set(4, ItemUtil.buildGuiIcon("ctm:icon_cucardas", Material.PINK_PETALS,
            "<#F472B6><bold>Las Cucardas</bold>",
            List.of(
                "<#CBD5E1>Corazones extra: <#F472B6>" + hearts,
                "<#CBD5E1>Estado: " + (deslechado ? "<#F472B6>♥ Deslechado (" + plugin.cucardas().getDeslechadoRemainingSeconds(p.getUniqueId()) + "s)" : "<#94A3B8>Normal"),
                "<#94A3B8>Prob. 10% de +0.5 ♥ · Se reinicia al morir"
            )), null);

        // Single Primary CTA (Slot 13): Solicitar Servicio
        gui.set(13, ItemUtil.buildGuiIcon("ctm:icon_confirm", Material.RED_DYE,
            "<#4ADE80><bold>Solicitar Servicio (" + TextUtil.formatSoles(cost) + ")</bold>",
            List.of(
                "<#CBD5E1>10% prob. de ganar <#F472B6>+0.5 ♥ <#CBD5E1>hasta +3 ♥ máx.",
                "<#94A3B8>Cooldown: 5s · Saldo: <#FACC15>" + TextUtil.formatSoles(plugin.eco().getBalance(p))
            )),
            e -> {
                plugin.cucardas().performService(p, npcName);
                openCucardas(p, npcName);
            });

        // Slot 18: Rules + live [X,Y,Z] coords
        gui.set(18, ItemUtil.buildGuiIcon("ctm:icon_glosario", Material.PAPER,
            "<#FACC15>Reglas y Coordenadas",
            List.of(
                "<#CBD5E1>Plaza: " + plugin.cucardas().formatCoordsAndDirection(p),
                "<#94A3B8>Techo máx. combinado con Tungsteno: 30 HP"
            )), null);

        gui.set(26, ItemUtil.buildGuiIcon("ctm:icon_close", Material.BARRIER, "<#F87171>Cerrar", List.of()),
            e -> { clickSound(p); p.closeInventory(); });

        p.openInventory(gui.inv);
    }

    // ==================== 11. Modal Confirmación (27 slots · gui_confirm) ====================
    public void openConfirm(Player p, String actionTitle, String costLabel, ItemStack summaryIcon,
                            Runnable onConfirm, Runnable onCancel) {
        CtmHolder gui = createGui("confirm", "ctm:gui_confirm", 27, "Confirmar");

        // Aligned to gui_confirm.png: Summary=13 (blue), Cancel=20 (red), Confirm=24 (green/right)
        gui.set(13, summaryIcon != null ? summaryIcon.clone() : ItemUtil.buildGuiIcon(null, Material.PAPER, "<#FACC15>" + actionTitle, List.of()), null);

        gui.set(20, ItemUtil.buildGuiIcon("ctm:icon_close", Material.RED_CONCRETE,
            "<#F87171><bold>Cancelar</bold>",
            List.of("<#94A3B8>Volver sin realizar cargos.")),
            e -> {
                clickSound(p);
                if (onCancel != null) onCancel.run(); else p.closeInventory();
            });

        gui.set(24, ItemUtil.buildGuiIcon("ctm:icon_confirm", Material.LIME_CONCRETE,
            "<#4ADE80><bold>Confirmar</bold>",
            List.of("<#CBD5E1>" + actionTitle, "<#FACC15>Cargo: " + costLabel)),
            e -> {
                clickSound(p);
                if (onConfirm != null) onConfirm.run();
            });

        p.openInventory(gui.inv);
    }
}
