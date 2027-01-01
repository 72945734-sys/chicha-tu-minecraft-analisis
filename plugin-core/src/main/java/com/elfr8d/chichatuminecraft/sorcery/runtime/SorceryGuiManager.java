package com.elfr8d.chichatuminecraft.sorcery.runtime;

import com.elfr8d.chichatuminecraft.ChichaTuMinecraftCore;
import com.elfr8d.chichatuminecraft.economy.JobManager;
import com.elfr8d.chichatuminecraft.sorcery.core.MagicCircleSignatureExtractor;
import com.elfr8d.chichatuminecraft.sorcery.core.RuneInstruction;
import com.elfr8d.chichatuminecraft.sorcery.core.RuneType;
import com.elfr8d.chichatuminecraft.sorcery.core.SorceryCommissionGenerator;
import com.elfr8d.chichatuminecraft.sorcery.core.SorceryCompiler;
import com.elfr8d.chichatuminecraft.sorcery.core.SorceryElement;
import com.elfr8d.chichatuminecraft.sorcery.core.SorceryMath;
import com.elfr8d.chichatuminecraft.sorcery.core.SorceryRecipeCatalog;
import com.elfr8d.chichatuminecraft.sorcery.core.SpellMode;
import com.elfr8d.chichatuminecraft.sorcery.core.SpellProgram;
import com.elfr8d.chichatuminecraft.sorcery.db.SorceryRepository;
import com.elfr8d.chichatuminecraft.util.ItemUtil;
import com.elfr8d.chichatuminecraft.util.TextUtil;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * GUIs 54 slots de Hechicería (SPEC_SORCERY §7.2 y §7.3, cumpliendo UI_UX_RULES.md):
 * - Mesa de Tejido Rúnico (cinta de 24 slots, báculos reutilizables, pergaminos abiertos/sellados, compilador en vivo).
 * - Mesa de Transmutación (5 pestañas, recetas visibles, transacción atómica con rollback y overflow a /recompensas).
 */
public final class SorceryGuiManager implements Listener {

    public static final int[] TAPE_SLOTS = {
        0, 1, 2, 3, 4, 5,
        9, 10, 11, 12, 13, 14,
        18, 19, 20, 21, 22, 23,
        27, 28, 29, 30, 31, 32
    };
    private static final int SLOT_TARGET = 6;
    private static final int SLOT_MODE = 7;
    private static final int SLOT_STATUS = 8;
    private static final int SLOT_COPY = 16;
    private static final int SLOT_SEALED = 17;
    private static final int SLOT_CIRCLE_PREVIEW = 25;
    private static final int SLOT_DEBUG_INFO = 26;
    private static final int SLOT_CLEAR = 34;
    private static final int SLOT_HELP = 35;
    private static final int SLOT_EXTRACT = 43;
    private static final int SLOT_CLOSE = 45;
    private static final int[] SLOT_STAFF_SELECT = {46, 47, 48, 49};
    private static final int SLOT_COMPILE_CTA = 53;

    private static final class LoomHolder implements InventoryHolder {
        final UUID playerUuid;
        final ItemStack[] tapeItems = new ItemStack[24];
        final boolean[] fromStaff = new boolean[24];
        ItemStack targetItem;
        int boundStaffInvSlot = -1;
        SpellMode mode = SpellMode.RUN_ONCE;
        int loopTicks = 20;
        SpellMode.ImbueTrigger imbueTrigger = SpellMode.ImbueTrigger.ON_HIT;
        boolean sealed = false;
        int staffSpellSlot = 0;
        boolean confirmClear = false;
        Inventory inv;

        LoomHolder(UUID playerUuid) {
            this.playerUuid = playerUuid;
        }

        @Override
        public Inventory getInventory() {
            return inv;
        }
    }

    private static final class TransmuteHolder implements InventoryHolder {
        final UUID playerUuid;
        SorceryRecipeCatalog.RecipeCategory category = SorceryRecipeCatalog.RecipeCategory.REAGENTS;
        int page = 0;
        String selectedRecipeId;
        Inventory inv;

        TransmuteHolder(UUID playerUuid) {
            this.playerUuid = playerUuid;
        }

        @Override
        public Inventory getInventory() {
            return inv;
        }
    }

    private static final class CommissionHolder implements InventoryHolder {
        final UUID playerUuid;
        final String dayKey;
        Inventory inv;

        CommissionHolder(UUID playerUuid, String dayKey) {
            this.playerUuid = playerUuid;
            this.dayKey = dayKey;
        }

        @Override
        public Inventory getInventory() {
            return inv;
        }
    }

    private final ChichaTuMinecraftCore plugin;
    private final SorceryRepository repository;
    private final Map<UUID, LoomHolder> openLooms = new ConcurrentHashMap<>();

    public SorceryGuiManager(ChichaTuMinecraftCore plugin, SorceryRepository repository) {
        this.plugin = plugin;
        this.repository = repository;
    }

    // ==================== MESA DE TEJIDO RÚNICO ====================

    public void openLoom(Player p) {
        if (p == null) return;
        int sorcLvl = getSorcererLevel(p.getUniqueId());
        if (sorcLvl <= 0) {
            p.sendMessage(TextUtil.msg("<#F87171>✖ Debes desbloquear el oficio <#C084FC>Hechicero <#F87171>en <#38BDF8>/jobs <#F87171>para usar la Mesa de Tejido Rúnico."));
            return;
        }
        LoomHolder holder = new LoomHolder(p.getUniqueId());
        Inventory inv = Bukkit.createInventory(holder, 54, TextUtil.mm("<#C084FC>✦ Mesa de Tejido Rúnico"));
        holder.inv = inv;

        // Si el jugador tiene un báculo en mano, precargamos sus runas activas (runas físicas movibles estilo Noita)
        ItemStack hand = p.getInventory().getItemInMainHand();
        SorceryMath.StaffSpec handSpec = SorceryMath.getStaffSpec(ItemUtil.getCustomId(hand));
        if (handSpec != null) {
            bindStaffToLoom(holder, hand, p.getInventory().getHeldItemSlot(), handSpec, SorceryMetadata.getActiveStaffSlot(hand, handSpec));
        }

        renderLoom(p, holder);
        openLooms.put(p.getUniqueId(), holder);
        p.openInventory(inv);
        p.playSound(p.getLocation(), Sound.BLOCK_ENCHANTMENT_TABLE_USE, SoundCategory.PLAYERS, 0.7f, 1.15f);
    }

    private void bindStaffToLoom(LoomHolder holder, ItemStack staff, int invSlot, SorceryMath.StaffSpec spec, int spellSlot) {
        holder.targetItem = staff.clone();
        holder.boundStaffInvSlot = invSlot;
        holder.staffSpellSlot = Math.max(0, Math.min(spec.savedSpells() - 1, spellSlot));
        Arrays.fill(holder.tapeItems, null);
        Arrays.fill(holder.fromStaff, false);
        SpellProgram cur = SorceryMetadata.readStaffSlots(staff, spec).get(holder.staffSpellSlot);
        if (cur != null) {
            holder.mode = cur.mode() == SpellMode.LOOP ? SpellMode.LOOP : SpellMode.RUN_ONCE;
            if (cur.loopIntervalTicks() > 0) holder.loopTicks = cur.loopIntervalTicks();
            for (int i = 0; i < Math.min(24, cur.instructions().size()); i++) {
                holder.tapeItems[i] = SorceryMetadata.buildRuneItem(cur.instructions().get(i));
                holder.fromStaff[i] = true;
            }
        } else {
            holder.mode = SpellMode.RUN_ONCE;
        }
    }

    private void renderLoom(Player p, LoomHolder h) {
        Inventory inv = h.inv;
        inv.clear();
        ItemStack glass = pane(Material.GRAY_STAINED_GLASS_PANE, " ");
        ItemStack sep = pane(Material.PURPLE_STAINED_GLASS_PANE, " ");
        for (int i = 0; i < 54; i++) inv.setItem(i, glass);
        for (int r = 0; r < 5; r++) inv.setItem(r * 9 + 6, sep);

        int maxSlots = computeAllowedSlots(p, h);
        for (int i = 0; i < 24; i++) {
            int guiSlot = TAPE_SLOTS[i];
            if (i >= maxSlots) {
                inv.setItem(guiSlot, pane(Material.BLACK_STAINED_GLASS_PANE, "<#64748B>Slot #" + (i + 1) + " bloqueado"));
            } else {
                inv.setItem(guiSlot, h.tapeItems[i]);
            }
        }

        // Destino (pergamino/báculo)
        String targetId = h.targetItem != null ? ItemUtil.getCustomId(h.targetItem) : null;
        boolean targetIsStaff = SorceryMath.isStaffOrWand(targetId);
        if (h.targetItem != null && !h.targetItem.getType().isAir()) {
            inv.setItem(SLOT_TARGET, h.targetItem);
        } else {
            inv.setItem(SLOT_TARGET, icon(Material.PAPER, "<#38BDF8>Destino: Pergamino / Báculo", List.of(
                "<#94A3B8>Coloca aquí un <#F8FAFC>Pergamino Virgen",
                "<#94A3B8>o sostén tu <#C084FC>Varita/Báculo <#94A3B8>al abrir."
            )));
        }

        // Compilación en vivo
        List<RuneInstruction> tape = readTapeInstructions(h);
        SorceryCompiler.CompileLimits lim = buildLimits(p, h);
        SpellMode.ImbueTrigger activeTrigger = h.mode == SpellMode.IMBUE_TRIGGER ? h.imbueTrigger : null;
        SorceryCompiler.CompileResult res = SorceryCompiler.compile(tape, h.mode, h.loopTicks, activeTrigger, lim);

        Material modeMat = h.mode == SpellMode.LOOP ? Material.REPEATER
            : (h.mode == SpellMode.IMBUE_TRIGGER ? Material.AMETHYST_CLUSTER : Material.LEVER);
        String modeLabel = switch (h.mode) {
            case RUN_ONCE -> "<#38BDF8>Modo: ▶ Una vez";
            case LOOP -> "<#E879F9>Modo: ∞ Bucle (" + String.format("%.1fs", h.loopTicks / 20.0) + ")";
            case IMBUE_TRIGGER -> "<#F59E0B>Modo: ✦ Imbuición (" + h.imbueTrigger.label() + ")";
        };
        inv.setItem(SLOT_MODE, icon(
            modeMat,
            modeLabel,
            List.of(
                "<#94A3B8>Clic para alternar modo.",
                "<#64748B>Bucle: Hechicero Nv.8 y báculo compatible.",
                "<#64748B>Imbuición: solo en Pergamino Virgen (/hechizo imbuir)."
            )
        ));

        if (res.ok()) {
            SpellProgram sp = res.program();
            List<String> lore = new ArrayList<>();
            lore.add("<#4ADE80>✔ Compila correctamente");
            lore.add("<#CBD5E1>Maná est.: <#38BDF8>" + String.format("%.1f", sp.estimatedMana())
                + " <#475569>· <#CBD5E1>Ops: <#F8FAFC>" + sp.estimatedOps() + "/" + lim.maxOps());
            lore.add("<#CBD5E1>Daño PvE: <#F97316>" + String.format("%.1f", sp.estimatedPveDamage())
                + " <#475569>· <#CBD5E1>PvP: <#F87171>" + String.format("%.1f", sp.estimatedPvpDamage()));
            lore.add("<#CBD5E1>CD: <#FACC15>" + String.format("%.1fs", sp.estimatedCooldownMs() / 1000.0)
                + " <#475569>· <#CBD5E1>Tier: <#FACC15>T" + sp.maxTier());
            if (sp.estimatedMana() > plugin.mana().getMaxMana(p.getUniqueId())) {
                lore.add("<#FB923C>⚠ Requiere más Maná (se cortará a medias)");
            }
            for (String w : res.warnings()) lore.add("<#FACC15>ℹ " + w);
            lore.add("<#94A3B8>Pseudocódigo:");
            for (int i = 0; i < Math.min(8, sp.pseudocodeLines().size()); i++) {
                lore.add("<#CBD5E1>  " + sp.pseudocodeLines().get(i));
            }
            inv.setItem(SLOT_STATUS, icon(Material.LIME_CONCRETE, "<#4ADE80>Estado: Compila", lore));
            inv.setItem(SLOT_CIRCLE_PREVIEW, buildCirclePreviewItem(sp.circleSignature()));
        } else {
            inv.setItem(SLOT_STATUS, icon(Material.RED_CONCRETE, "<#F87171>Error: " + res.errorCode(), List.of(
                "<#FCA5A5>" + res.errorMessage(),
                "<#94A3B8>Corrige la cinta y vuelve a compilar."
            )));
            inv.setItem(SLOT_CIRCLE_PREVIEW, icon(Material.BARRIER, "<#64748B>Vista previa de círculo", List.of(
                "<#94A3B8>Compila un hechizo válido para ver las capas."
            )));
        }

        inv.setItem(SLOT_COPY, icon(Material.BOOK, "<#38BDF8>Copiar Pergamino", List.of(
            "<#CBD5E1>Duplica el pergamino colocado en destino.",
            "<#94A3B8>Req: <#FACC15>Hechicero Nv.3 <#475569>· <#CBD5E1>1× Pergamino Virgen",
            "<#94A3B8>+ <#38BDF8>1× Tinta Arcana <#94A3B8>+ <#4ADE80>25 S/"
        )));
        inv.setItem(SLOT_SEALED, icon(
            h.sealed ? Material.ENDER_EYE : Material.WRITABLE_BOOK,
            h.sealed ? "<#E879F9>Sello: 🔒 OFUSCADO" : "<#38BDF8>Sello: 📜 ABIERTO",
            List.of(
                h.sealed ? "<#CBD5E1>Oculta el código fuente (ideal para /mercado)." : "<#CBD5E1>Muestra el pseudocódigo en el lore.",
                "<#94A3B8>Ofuscar requiere <#E879F9>1× Tinta del Vacío.",
                "<#64748B>Solo aplica al sellar Pergaminos."
            )
        ));
        boolean dbg = repository != null && repository.isDebugEnabled(p.getUniqueId());
        inv.setItem(SLOT_DEBUG_INFO, icon(
            dbg ? Material.REDSTONE_TORCH : Material.TORCH,
            dbg ? "<#4ADE80>Debug: ACTIVO" : "<#94A3B8>Debug: Inactivo",
            List.of("<#CBD5E1>Clic para alternar <#FACC15>/hechizo debug", "<#94A3B8>Muestra cursor pos/dir y ramas SI.")
        ));
        inv.setItem(SLOT_CLEAR, icon(
            h.confirmClear ? Material.TNT : Material.RED_STAINED_GLASS_PANE,
            h.confirmClear ? "<#EF4444>¿Seguro? Clic de nuevo para limpiar" : "<#F87171>Limpiar Cinta",
            List.of("<#94A3B8>Devuelve las runas sueltas a tu inventario.")
        ));
        inv.setItem(SLOT_HELP, icon(Material.LECTERN, "<#FACC15>Guía Rápida", List.of(
            "<#CBD5E1>• Cinta: Izq = colocar/quitar runa",
            "<#CBD5E1>• Der = ciclar Param 1 · Shift+Der = Param 2",
            "<#CBD5E1>• SI / REPETIR / PARA_CADA / AL_IMPACTAR",
            "<#CBD5E1>  abren bloque y cierran con FIN (o final).",
            "<#94A3B8>• Báculo = runas reutilizables (Noita)",
            "<#94A3B8>• Pergamino = consume las runas al sellar"
        )));
        inv.setItem(SLOT_EXTRACT, icon(Material.GRINDSTONE, "<#FACC15>♻ Extraer Runas", List.of(
            "<#CBD5E1>Recupera las runas de un <#38BDF8>Pergamino Compilado<#CBD5E1>.",
            "<#94A3B8>Req: <#4ADE80>Abierto <#475569>· <#4ADE80>Original (no copia) <#475569>· <#4ADE80>100% cargas",
            "<#F87171>🔒 Los pergaminos SELLADOS no permiten extracción."
        )));

        inv.setItem(SLOT_CLOSE, icon(Material.BARRIER, "<#94A3B8>Cerrar", List.of()));
        if (targetIsStaff) {
            SorceryMath.StaffSpec spec = SorceryMath.getStaffSpec(targetId);
            for (int i = 0; i < SLOT_STAFF_SELECT.length && i < spec.savedSpells(); i++) {
                boolean active = (i == h.staffSpellSlot);
                inv.setItem(SLOT_STAFF_SELECT[i], icon(
                    active ? Material.AMETHYST_CLUSTER : Material.AMETHYST_SHARD,
                    (active ? "<#FACC15>▸ " : "<#94A3B8>") + "Ranura Hechizo #" + (i + 1),
                    List.of("<#CBD5E1>Clic para editar esta ranura del báculo.")
                ));
            }
        }
        inv.setItem(SLOT_COMPILE_CTA, icon(
            res.ok() ? Material.NETHER_STAR : Material.GRAY_DYE,
            res.ok() ? "<#4ADE80>✦ COMPILAR Y GRABAR" : "<#64748B>COMPILAR Y GRABAR",
            List.of(targetIsStaff ? "<#CBD5E1>Graba en tu báculo (no consume runas)." : "<#CBD5E1>Sella en un Pergamino (consume runas).")
        ));
    }

    private ItemStack buildCirclePreviewItem(MagicCircleSignatureExtractor.CircleSignature sig) {
        List<String> lore = new ArrayList<>();
        lore.add("<#CBD5E1>Escala Tier: <#FACC15>" + String.format("%.2fx", sig.tierScale()));
        for (int i = 0; i < sig.layers().size(); i++) {
            var l = sig.layers().get(i);
            String label = i == 0 ? "Interna" : (i == 1 ? "Media" : "Exterior");
            lore.add("<#CBD5E1>" + label + ": <#38BDF8>" + l.pattern().name()
                + " <#475569>· <#" + String.format("%06X", l.rgb()) + ">■ #" + String.format("%06X", l.rgb()));
        }
        return icon(Material.ENDER_PEARL, "<#C084FC>Círculo Mágico (" + sig.layers().size() + " capas)", lore);
    }

    private void handleLoomClick(InventoryClickEvent e, Player p, LoomHolder h) {
        e.setCancelled(true);
        int raw = e.getRawSlot();
        if (raw >= 54) {
            // Clic en inventario del jugador: colocar báculo, pergamino o runa física
            ItemStack clicked = e.getCurrentItem();
            if (clicked == null || clicked.getType().isAir()) return;
            String cid = ItemUtil.getCustomId(clicked);
            SorceryMath.StaffSpec clickedStaff = SorceryMath.getStaffSpec(cid);
            if (clickedStaff != null) {
                refundUnsavedItems(p, h);
                bindStaffToLoom(h, clicked, e.getSlot(), clickedStaff, SorceryMetadata.getActiveStaffSlot(clicked, clickedStaff));
                h.confirmClear = false;
                p.playSound(p.getLocation(), Sound.BLOCK_ENCHANTMENT_TABLE_USE, SoundCategory.PLAYERS, 0.6f, 1.25f);
                renderLoom(p, h);
                return;
            }
            if (SorceryRecipeCatalog.BLANK_SCROLL.equals(cid)
                || (SorceryRecipeCatalog.SPELL_SCROLL.equals(cid) && SorceryMetadata.isCompiledScroll(clicked))) {
                refundUnsavedItems(p, h);
                Arrays.fill(h.tapeItems, null);
                Arrays.fill(h.fromStaff, false);
                h.boundStaffInvSlot = -1;
                // Nota de seguridad: nunca se cargan runas de un pergamino (ni sellado ni abierto) a la cinta al colocarlo para copia.
                h.targetItem = clicked.asOne();
                clicked.setAmount(clicked.getAmount() - 1);
                p.playSound(p.getLocation(), Sound.ITEM_BOOK_PAGE_TURN, SoundCategory.PLAYERS, 0.7f, 1.2f);
                renderLoom(p, h);
                return;
            }
            RuneInstruction rune = SorceryMetadata.readRune(clicked);
            if (rune != null) {
                int maxSlots = computeAllowedSlots(p, h);
                for (int i = 0; i < maxSlots; i++) {
                    if (h.tapeItems[i] == null || h.tapeItems[i].getType().isAir()) {
                        h.tapeItems[i] = clicked.asOne();
                        h.fromStaff[i] = false;
                        // Siempre mueve 1 runa física real del inventario a la cinta (cero duplicación incluso en báculo)
                        clicked.setAmount(clicked.getAmount() - 1);
                        p.playSound(p.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, SoundCategory.PLAYERS, 0.6f, 1.3f);
                        h.confirmClear = false;
                        renderLoom(p, h);
                        return;
                    }
                }
                p.sendActionBar(TextUtil.mm("<#F87171>✖ No quedan slots libres en la cinta."));
            }
            return;
        }

        // Clic en slots de cinta
        for (int i = 0; i < TAPE_SLOTS.length; i++) {
            if (TAPE_SLOTS[i] == raw) {
                if (i >= computeAllowedSlots(p, h)) return;
                ItemStack existing = h.tapeItems[i];
                if (existing == null || existing.getType().isAir()) return;
                if (e.getClick() == ClickType.RIGHT || e.getClick() == ClickType.SHIFT_RIGHT) {
                    RuneInstruction cur = SorceryMetadata.readRune(existing);
                    if (cur != null) {
                        RuneInstruction next = (e.getClick() == ClickType.SHIFT_RIGHT) ? cur.cycleParam2() : cur.cycleParam1();
                        h.tapeItems[i] = SorceryMetadata.buildRuneItem(next);
                        p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, SoundCategory.PLAYERS, 0.6f, 1.4f);
                        renderLoom(p, h);
                    }
                } else {
                    boolean wasFromStaff = h.fromStaff[i];
                    h.tapeItems[i] = null;
                    h.fromStaff[i] = false;
                    deliverOrMailbox(p, existing, "sorcery_rune_remove");
                    if (wasFromStaff) {
                        persistOnlyRemainingStaffRunes(p, h);
                    }
                    h.confirmClear = false;
                    renderLoom(p, h);
                }
                return;
            }
        }

        switch (raw) {
            case SLOT_CLOSE -> p.closeInventory();
            case SLOT_TARGET -> {
                refundUnsavedItems(p, h);
                Arrays.fill(h.tapeItems, null);
                Arrays.fill(h.fromStaff, false);
                h.targetItem = null;
                h.boundStaffInvSlot = -1;
                h.confirmClear = false;
                p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, SoundCategory.PLAYERS, 0.6f, 0.95f);
                renderLoom(p, h);
            }
            case SLOT_COPY -> copyScroll(p, h);
            case SLOT_EXTRACT -> extractScrollRunes(p, h);
            case SLOT_MODE -> {
                boolean isStaffTarget = h.targetItem != null && SorceryMath.isStaffOrWand(ItemUtil.getCustomId(h.targetItem));
                if (h.mode == SpellMode.RUN_ONCE) {
                    h.mode = SpellMode.LOOP;
                    h.loopTicks = 10;
                } else if (h.mode == SpellMode.LOOP) {
                    if (h.loopTicks == 10) h.loopTicks = 20;
                    else if (h.loopTicks == 20) h.loopTicks = 30;
                    else if (h.loopTicks == 30) h.loopTicks = 40;
                    else if (!isStaffTarget) {
                        h.mode = SpellMode.IMBUE_TRIGGER;
                        h.imbueTrigger = SpellMode.ImbueTrigger.ON_HIT;
                        h.loopTicks = 20;
                    } else {
                        h.mode = SpellMode.RUN_ONCE;
                        h.loopTicks = 20;
                    }
                } else {
                    SpellMode.ImbueTrigger[] triggers = SpellMode.ImbueTrigger.values();
                    int nextIdx = h.imbueTrigger.ordinal() + 1;
                    if (nextIdx < triggers.length) {
                        h.imbueTrigger = triggers[nextIdx];
                    } else {
                        h.mode = SpellMode.RUN_ONCE;
                        h.imbueTrigger = SpellMode.ImbueTrigger.ON_HIT;
                        h.loopTicks = 20;
                    }
                }
                renderLoom(p, h);
            }
            case SLOT_SEALED -> {
                h.sealed = !h.sealed;
                renderLoom(p, h);
            }
            case SLOT_DEBUG_INFO -> {
                if (repository != null) {
                    boolean next = !repository.isDebugEnabled(p.getUniqueId());
                    repository.setDebugEnabled(p.getUniqueId(), next);
                    p.sendMessage(TextUtil.msg(next ? "<#4ADE80>✔ Debug rúnico activado." : "<#94A3B8>Debug rúnico desactivado."));
                }
                renderLoom(p, h);
            }
            case SLOT_CLEAR -> {
                if (!h.confirmClear) {
                    h.confirmClear = true;
                    renderLoom(p, h);
                } else {
                    boolean hadStaffRunes = false;
                    for (int i = 0; i < 24; i++) {
                        if (h.tapeItems[i] != null && !h.tapeItems[i].getType().isAir()) {
                            deliverOrMailbox(p, h.tapeItems[i], "sorcery_clear");
                            if (h.fromStaff[i]) hadStaffRunes = true;
                        }
                        h.tapeItems[i] = null;
                        h.fromStaff[i] = false;
                    }
                    if (hadStaffRunes) {
                        persistOnlyRemainingStaffRunes(p, h);
                    }
                    h.confirmClear = false;
                    renderLoom(p, h);
                }
            }
            case SLOT_COMPILE_CTA -> compileAndWrite(p, h);
            default -> {
                for (int i = 0; i < SLOT_STAFF_SELECT.length; i++) {
                    if (raw == SLOT_STAFF_SELECT[i]) {
                        ItemStack liveStaff = resolveBoundStaff(p, h);
                        SorceryMath.StaffSpec spec = SorceryMath.getStaffSpec(ItemUtil.getCustomId(liveStaff));
                        if (spec != null && i < spec.savedSpells()) {
                            refundUnsavedNewRunesOnly(p, h);
                            bindStaffToLoom(h, liveStaff, h.boundStaffInvSlot, spec, i);
                            renderLoom(p, h);
                        }
                        return;
                    }
                }
            }
        }
    }

    private void copyScroll(Player p, LoomHolder h) {
        if (h.targetItem == null || !SorceryMetadata.isCompiledScroll(h.targetItem)) {
            p.sendMessage(TextUtil.msg("<#F87171>✖ Coloca un <#38BDF8>Pergamino Compilado <#F87171>en el slot de destino para copiarlo."));
            p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, SoundCategory.PLAYERS, 0.8f, 0.9f);
            return;
        }
        if (getSorcererLevel(p.getUniqueId()) < 3) {
            p.sendMessage(TextUtil.msg("<#F87171>✖ Copiar pergaminos requiere <#C084FC>Hechicero Nv.3<#F87171>."));
            return;
        }
        double cost = 25.0;
        if (plugin.eco().getBalance(p) < cost) {
            p.sendMessage(TextUtil.msg("<#F87171>✖ Necesitas <#FACC15>" + TextUtil.formatSoles(cost) + " <#F87171>para copiar el pergamino."));
            return;
        }
        if (ItemUtil.countCustomItem(p, SorceryRecipeCatalog.BLANK_SCROLL) < 1
            || ItemUtil.countCustomItem(p, SorceryRecipeCatalog.ARCANE_INK) < 1) {
            p.sendMessage(TextUtil.msg("<#F87171>✖ Necesitas <#FDE68A>1× Pergamino Virgen <#F87171>y <#38BDF8>1× Tinta Arcana<#F87171>."));
            return;
        }

        ItemStack[] backup = Arrays.stream(p.getInventory().getContents())
            .map(it -> it == null ? null : it.clone())
            .toArray(ItemStack[]::new);
        boolean withdrew = false;
        try {
            if (!plugin.eco().withdraw(p, cost)) {
                p.sendMessage(TextUtil.msg("<#F87171>✖ Saldo insuficiente."));
                return;
            }
            withdrew = true;
            if (!ItemUtil.consumeCustomItem(p, SorceryRecipeCatalog.BLANK_SCROLL, 1)
                || !ItemUtil.consumeCustomItem(p, SorceryRecipeCatalog.ARCANE_INK, 1)) {
                throw new IllegalStateException("Insumos de copia faltantes");
            }
            ItemStack copy = h.targetItem.asOne();
            SorceryMetadata.markScrollAsCopy(copy);
            deliverOrMailbox(p, copy, "sorcery_scroll_copy");
            p.playSound(p.getLocation(), Sound.ITEM_BOOK_PAGE_TURN, SoundCategory.PLAYERS, 0.9f, 1.35f);
            p.sendMessage(TextUtil.msg("<#4ADE80>✔ Copia creada de <#38BDF8>" + SorceryMetadata.readScrollTitle(h.targetItem) + "<#4ADE80> (runas no extraíbles)."));
        } catch (Throwable t) {
            p.getInventory().setContents(backup);
            if (withdrew) plugin.eco().deposit(p, cost);
            p.sendMessage(TextUtil.msg("<#F87171>✖ Error copiando el pergamino (rollback aplicado)."));
        }
        renderLoom(p, h);
    }

    private void extractScrollRunes(Player p, LoomHolder h) {
        if (h.targetItem == null || !SorceryMetadata.isCompiledScroll(h.targetItem)) {
            p.sendMessage(TextUtil.msg("<#F87171>✖ Coloca un <#38BDF8>Pergamino Compilado <#F87171>en el slot de destino para extraer sus runas."));
            p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, SoundCategory.PLAYERS, 0.8f, 0.9f);
            return;
        }
        boolean sealed = SorceryMetadata.isSealedScroll(h.targetItem);
        boolean isCopy = SorceryMetadata.isCopiedScroll(h.targetItem);
        int charges = SorceryMetadata.getScrollCharges(h.targetItem);
        int maxCharges = SorceryMetadata.getScrollMaxCharges(h.targetItem);
        SorceryMath.ScrollExtractResult check = SorceryMath.validateScrollExtraction(sealed, isCopy, charges, maxCharges);
        switch (check) {
            case DENIED_SEALED -> {
                p.sendMessage(TextUtil.msg("<#F87171>✖ Las runas de un pergamino <#E879F9>SELLADO <#F87171>no pueden recuperarse."));
                p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, SoundCategory.PLAYERS, 0.8f, 0.9f);
                return;
            }
            case DENIED_COPY -> {
                p.sendMessage(TextUtil.msg("<#F87171>✖ Las copias de pergamino no contienen piedras rúnicas físicas."));
                p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, SoundCategory.PLAYERS, 0.8f, 0.9f);
                return;
            }
            case DENIED_PARTIAL_CHARGES, DENIED_EMPTY -> {
                p.sendMessage(TextUtil.msg("<#F87171>✖ Solo puedes recuperar runas de un pergamino intacto (100% de cargas sin usar: " + charges + "/" + maxCharges + ")."));
                p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, SoundCategory.PLAYERS, 0.8f, 0.9f);
                return;
            }
            case OK -> {
                SpellProgram prog = SorceryMetadata.readScrollProgram(h.targetItem);
                if (prog == null || prog.instructions().isEmpty()) {
                    p.sendMessage(TextUtil.msg("<#F87171>✖ No se pudo leer el programa rúnico del pergamino."));
                    return;
                }
                h.targetItem = null;
                for (RuneInstruction ri : prog.instructions()) {
                    deliverOrMailbox(p, SorceryMetadata.buildRuneItem(ri), "sorcery_extract");
                }
                p.playSound(p.getLocation(), Sound.BLOCK_GRINDSTONE_USE, SoundCategory.PLAYERS, 0.9f, 1.25f);
                p.sendMessage(TextUtil.msg("<#4ADE80>♻ Recuperaste <#FACC15>" + prog.instructions().size() + " runa(s) <#4ADE80>del pergamino."));
                renderLoom(p, h);
            }
        }
    }

    private void compileAndWrite(Player p, LoomHolder h) {
        List<RuneInstruction> tape = readTapeInstructions(h);
        SorceryCompiler.CompileLimits lim = buildLimits(p, h);
        SpellMode.ImbueTrigger activeTrigger = h.mode == SpellMode.IMBUE_TRIGGER ? h.imbueTrigger : null;
        SorceryCompiler.CompileResult res = SorceryCompiler.compile(tape, h.mode, h.loopTicks, activeTrigger, lim);
        if (!res.ok()) {
            p.sendMessage(TextUtil.msg("<#F87171>✖ " + res.errorMessage()));
            p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, SoundCategory.PLAYERS, 0.8f, 0.9f);
            return;
        }
        SpellProgram sp = res.program();
        String targetId = h.targetItem != null ? ItemUtil.getCustomId(h.targetItem) : null;
        SorceryMath.StaffSpec spec = SorceryMath.getStaffSpec(targetId);

        if (spec != null) {
            ItemStack liveStaff = resolveBoundStaff(p, h);
            if (liveStaff == null || !spec.id().equals(ItemUtil.getCustomId(liveStaff))) {
                p.sendMessage(TextUtil.msg("<#F87171>✖ No se encontró tu báculo en su slot del inventario. Vuelve a seleccionarlo."));
                return;
            }
            SorceryMetadata.writeStaffSlot(liveStaff, h.staffSpellSlot, sp, spec);
            SorceryMetadata.setActiveStaffSlot(liveStaff, h.staffSpellSlot, spec);
            h.targetItem = liveStaff.clone();
            for (int i = 0; i < 24; i++) {
                h.fromStaff[i] = (h.tapeItems[i] != null && !h.tapeItems[i].getType().isAir());
            }
            p.playSound(p.getLocation(), Sound.BLOCK_ENCHANTMENT_TABLE_USE, SoundCategory.PLAYERS, 0.9f, 1.35f);
            p.sendMessage(TextUtil.msg("<#4ADE80>✔ Hechizo grabado en ranura #" + (h.staffSpellSlot + 1)
                + " de <#C084FC>" + spec.displayName() + " <#94A3B8>(" + String.format("%.1fM", sp.estimatedMana()) + ")."));
            renderLoom(p, h);
            return;
        }

        if (!SorceryRecipeCatalog.BLANK_SCROLL.equals(targetId)) {
            p.sendMessage(TextUtil.msg("<#F87171>✖ Coloca un <#38BDF8>Pergamino Virgen <#F87171>o sostén tu báculo al abrir la mesa."));
            return;
        }
        if (h.sealed) {
            if (getSorcererLevel(p.getUniqueId()) < 3) {
                p.sendMessage(TextUtil.msg("<#F87171>✖ Sellar pergaminos ofuscados requiere Hechicero Nv.3."));
                return;
            }
            if (!ItemUtil.consumeCustomItem(p, SorceryRecipeCatalog.VOID_INK, 1)) {
                p.sendMessage(TextUtil.msg("<#F87171>✖ Necesitas <#E879F9>1× Tinta del Vacío <#F87171>para sellar (ofuscar)."));
                return;
            }
        }

        int charges = Math.max(5, 16 - sp.maxTier() * 2);
        ItemStack scroll = SorceryMetadata.buildCompiledScroll(sp, h.sealed, p.getName(), null, charges);
        deliverOrMailbox(p, scroll, "sorcery_scroll");
        if (repository != null && plugin.jobs() != null
            && repository.canGrantProgramXpAndMark(p.getUniqueId(), sp.programHash(), 10_000L)) {
            plugin.jobs().grantSorceryProgress(p, h.sealed ? 60.0 : 25.0, h.sealed ? 12.0 : 6.0, false);
        }

        Arrays.fill(h.tapeItems, null);
        Arrays.fill(h.fromStaff, false);
        h.targetItem = null;
        h.boundStaffInvSlot = -1;
        p.playSound(p.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, SoundCategory.PLAYERS, 0.7f, 1.3f);
        p.sendMessage(TextUtil.msg("<#4ADE80>✔ Pergamino " + (h.sealed ? "Sellado" : "Abierto")
            + " compilado (" + charges + " cargas · " + String.format("%.1fM", sp.estimatedMana()) + ")."));
        renderLoom(p, h);
    }

    // ==================== MESA DE TRANSMUTACIÓN ====================

    public void openTransmutation(Player p) {
        if (p == null) return;
        TransmuteHolder holder = new TransmuteHolder(p.getUniqueId());
        Inventory inv = Bukkit.createInventory(holder, 54, TextUtil.mm("<#38BDF8>⚗ Mesa de Transmutación"));
        holder.inv = inv;
        renderTransmutation(p, holder);
        p.openInventory(inv);
        p.playSound(p.getLocation(), Sound.BLOCK_BREWING_STAND_BREW, SoundCategory.PLAYERS, 0.6f, 1.2f);
    }

    private void renderTransmutation(Player p, TransmuteHolder h) {
        Inventory inv = h.inv;
        inv.clear();
        ItemStack glass = pane(Material.GRAY_STAINED_GLASS_PANE, " ");
        for (int i = 0; i < 54; i++) inv.setItem(i, glass);

        var cats = SorceryRecipeCatalog.RecipeCategory.values();
        for (int i = 0; i < cats.length && i < 7; i++) {
            boolean active = cats[i] == h.category;
            inv.setItem(i, icon(
                active ? Material.AMETHYST_CLUSTER : Material.AMETHYST_SHARD,
                (active ? "<#FACC15>▸ " : "<#CBD5E1>") + cats[i].label(),
                List.of("<#94A3B8>Clic para ver recetas.")
            ));
        }

        int lvl = getSorcererLevel(p.getUniqueId());
        double bal = plugin.eco().getBalance(p);
        inv.setItem(8, icon(Material.GOLD_INGOT, "<#FACC15>Hechicero Nv." + lvl, List.of(
            "<#CBD5E1>Saldo: <#4ADE80>" + TextUtil.formatSoles(bal)
        )));

        List<SorceryRecipeCatalog.TransmuteRecipe> recipes = SorceryRecipeCatalog.byCategory(h.category);
        int perPage = 36;
        int start = h.page * perPage;
        for (int i = 0; i < perPage && (start + i) < recipes.size(); i++) {
            SorceryRecipeCatalog.TransmuteRecipe r = recipes.get(start + i);
            boolean can = canAffordRecipe(p, r, lvl, bal);
            boolean sel = r.id().equals(h.selectedRecipeId);
            List<String> lore = new ArrayList<>();
            lore.add(can ? "<#4ADE80>✔ Lista para transmutar" : "<#F87171>✖ Faltan insumos / nivel / S/");
            lore.add("<#CBD5E1>Nivel req.: <#FACC15>" + r.minSorcererLevel()
                + " <#475569>· <#CBD5E1>Costo: <#FACC15>" + TextUtil.formatSoles(r.solesCost()));
            for (var ing : r.ingredients()) {
                int have = countIngredient(p, ing);
                String color = have >= ing.amount() ? "<#4ADE80>" : "<#F87171>";
                lore.add(color + "• " + have + "/" + ing.amount() + " " + prettyItemName(ing.itemId(), ing.requiredRuneTier()));
            }
            if (sel) lore.add("<#38BDF8>▸ Seleccionada — pulsa TRANSMUTAR");
            ItemStack disp = buildRecipeResultItem(r);
            ItemMeta meta = disp.getItemMeta();
            if (meta != null) {
                meta.displayName(TextUtil.mm("<!i>" + (sel ? "<#FACC15>▸ " : (can ? "<#4ADE80>" : "<#CBD5E1>")) + r.displayName()));
                meta.lore(lore.stream().map(s -> TextUtil.mm("<!i>" + s)).toList());
                if (sel) meta.setEnchantmentGlintOverride(true);
                disp.setItemMeta(meta);
            }
            inv.setItem(9 + i, disp);
        }

        inv.setItem(45, icon(Material.BARRIER, "<#94A3B8>Cerrar", List.of()));
        if (h.page > 0) inv.setItem(46, icon(Material.ARROW, "<#38BDF8>← Anterior", List.of()));
        if (start + perPage < recipes.size()) inv.setItem(47, icon(Material.ARROW, "<#38BDF8>Siguiente →", List.of()));

        SorceryRecipeCatalog.TransmuteRecipe selRecipe = SorceryRecipeCatalog.byId(h.selectedRecipeId);
        boolean ready = selRecipe != null && canAffordRecipe(p, selRecipe, lvl, bal);
        inv.setItem(53, icon(
            ready ? Material.EMERALD_BLOCK : Material.GRAY_DYE,
            ready ? "<#4ADE80>⚗ TRANSMUTAR" : "<#64748B>Selecciona una receta",
            ready ? List.of("<#CBD5E1>" + selRecipe.displayName()) : List.of()
        ));
    }

    private void handleTransmuteClick(InventoryClickEvent e, Player p, TransmuteHolder h) {
        e.setCancelled(true);
        int raw = e.getRawSlot();
        if (raw >= 54) return;
        if (raw == 45) { p.closeInventory(); return; }
        if (raw == 46 && h.page > 0) { h.page--; renderTransmutation(p, h); return; }
        if (raw == 47) { h.page++; renderTransmutation(p, h); return; }
        var cats = SorceryRecipeCatalog.RecipeCategory.values();
        if (raw >= 0 && raw < cats.length && raw < 7) {
            h.category = cats[raw];
            h.page = 0;
            h.selectedRecipeId = null;
            renderTransmutation(p, h);
            return;
        }
        if (raw >= 9 && raw < 45) {
            List<SorceryRecipeCatalog.TransmuteRecipe> recipes = SorceryRecipeCatalog.byCategory(h.category);
            int idx = h.page * 36 + (raw - 9);
            if (idx < recipes.size()) {
                h.selectedRecipeId = recipes.get(idx).id();
                p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, SoundCategory.PLAYERS, 0.6f, 1.3f);
                renderTransmutation(p, h);
            }
            return;
        }
        if (raw == 53 && h.selectedRecipeId != null) {
            executeTransmutation(p, h, SorceryRecipeCatalog.byId(h.selectedRecipeId));
        }
    }

    private void executeTransmutation(Player p, TransmuteHolder h, SorceryRecipeCatalog.TransmuteRecipe r) {
        if (r == null) return;
        int lvl = getSorcererLevel(p.getUniqueId());
        double bal = plugin.eco().getBalance(p);
        if (!canAffordRecipe(p, r, lvl, bal)) {
            p.sendMessage(TextUtil.msg("<#F87171>✖ Faltan insumos, nivel de Hechicero o S/ para transmutar."));
            p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, SoundCategory.PLAYERS, 0.8f, 0.9f);
            return;
        }

        // Snapshot de hechizos y esencias si la receta mejora un báculo/varita existente
        SorceryMath.StaffSpec newStaffSpec = SorceryMath.getStaffSpec(r.resultId());
        List<SpellProgram> migratedSlots = List.of();
        int migratedActiveSlot = 0;
        List<SorceryMetadata.SocketedEssence> migratedEssences = List.of();
        boolean hadOldStaffData = false;
        if (newStaffSpec != null) {
            for (var ing : r.ingredients()) {
                SorceryMath.StaffSpec oldSpec = SorceryMath.getStaffSpec(ing.itemId());
                if (oldSpec == null) continue;
                for (ItemStack it : p.getInventory().getContents()) {
                    if (matchesIngredient(it, ing)) {
                        migratedSlots = SorceryMetadata.readStaffSlots(it, oldSpec);
                        migratedActiveSlot = SorceryMetadata.getActiveStaffSlot(it, oldSpec);
                        migratedEssences = SorceryMetadata.readStaffEssences(it);
                        hadOldStaffData = migratedSlots.stream().anyMatch(java.util.Objects::nonNull) || !migratedEssences.isEmpty();
                        break;
                    }
                }
                break;
            }
        }

        // Consumo atómico con snapshot de rollback
        ItemStack[] backup = Arrays.stream(p.getInventory().getContents())
            .map(it -> it == null ? null : it.clone())
            .toArray(ItemStack[]::new);
        boolean withdrew = false;
        try {
            if (r.solesCost() > 0.0 && !plugin.eco().withdraw(p, r.solesCost())) {
                p.sendMessage(TextUtil.msg("<#F87171>✖ Saldo insuficiente."));
                return;
            }
            withdrew = r.solesCost() > 0.0;
            for (var ing : r.ingredients()) {
                if (!consumeIngredient(p, ing)) {
                    throw new IllegalStateException("Insumo faltante: " + ing.itemId());
                }
            }
            ItemStack out = buildRecipeResultItem(r);
            int overflowRunes = 0;
            int overflowEssences = 0;
            if (newStaffSpec != null && hadOldStaffData) {
                for (int i = 0; i < migratedSlots.size(); i++) {
                    SpellProgram sp = migratedSlots.get(i);
                    if (sp == null) continue;
                    if (i < newStaffSpec.savedSpells()) {
                        SorceryMetadata.writeStaffSlot(out, i, sp, newStaffSpec);
                    } else {
                        for (RuneInstruction ri : sp.instructions()) {
                            deliverOrMailbox(p, SorceryMetadata.buildRuneItem(ri), "sorcery_staff_upgrade_refund");
                            overflowRunes++;
                        }
                    }
                }
                SorceryMetadata.setActiveStaffSlot(out, Math.min(migratedActiveSlot, Math.max(0, newStaffSpec.savedSpells() - 1)), newStaffSpec);
                for (var ess : migratedEssences) {
                    if (!SorceryMetadata.socketStaffEssence(out, ess.element(), ess.tier(), newStaffSpec)) {
                        deliverOrMailbox(p, SorceryMetadata.buildEssenceItem(ess.element(), ess.tier()), "sorcery_staff_upgrade_refund");
                        overflowEssences++;
                    }
                }
            }
            deliverOrMailbox(p, out, "sorcery_transmute");
            if (plugin.jobs() != null) {
                plugin.jobs().grantSorceryProgress(p, r.solesReward(), r.xpReward(), false);
            }
            p.playSound(p.getLocation(), Sound.BLOCK_AMETHYST_CLUSTER_BREAK, SoundCategory.PLAYERS, 0.8f, 1.3f);
            p.sendMessage(TextUtil.msg("<#4ADE80>⚗ ¡Transmutaste <#FACC15>" + r.displayName() + "<#4ADE80>!"));
            if (hadOldStaffData) {
                p.sendMessage(TextUtil.msg("<#38BDF8>✦ Tus hechizos y esencias fueron transferidos al nuevo báculo"
                    + ((overflowRunes > 0 || overflowEssences > 0) ? " (excedente devuelto al inventario/correo)." : ".")));
            }
        } catch (Throwable t) {
            p.getInventory().setContents(backup);
            if (withdrew) plugin.eco().deposit(p, r.solesCost());
            p.sendMessage(TextUtil.msg("<#F87171>✖ Error en transmutación (rollback seguro aplicado)."));
        }
        renderTransmutation(p, h);
    }

    // ==================== ENCARGOS DIARIOS ARCANOS ====================

    private static final int[] COMMISSION_SLOTS = {10, 12, 14, 16};

    public void openCommissions(Player p) {
        if (p == null) return;
        int lvl = getSorcererLevel(p.getUniqueId());
        if (lvl < 1) {
            p.sendMessage(TextUtil.msg("<#F87171>✖ Debes desbloquear el oficio <#C084FC>Hechicero <#F87171>en <#38BDF8>/jobs <#F87171>para ver Encargos Arcanos."));
            return;
        }
        String dayKey = SorceryCommissionGenerator.todayDayKey();
        CommissionHolder holder = new CommissionHolder(p.getUniqueId(), dayKey);
        Inventory inv = Bukkit.createInventory(holder, 27, TextUtil.mm("<#C084FC>✦ Encargos Diarios Arcanos (" + dayKey + ")"));
        holder.inv = inv;
        renderCommissions(p, holder);
        p.openInventory(inv);
        p.playSound(p.getLocation(), Sound.ITEM_BOOK_PAGE_TURN, SoundCategory.PLAYERS, 0.7f, 1.15f);
    }

    private void renderCommissions(Player p, CommissionHolder h) {
        Inventory inv = h.inv;
        inv.clear();
        ItemStack glass = pane(Material.PURPLE_STAINED_GLASS_PANE, " ");
        for (int i = 0; i < 27; i++) inv.setItem(i, glass);

        int lvl = getSorcererLevel(p.getUniqueId());
        var commissions = SorceryCommissionGenerator.generateForDay(h.dayKey);
        var claimed = repository != null ? repository.getClaimedCommissionIds(h.dayKey, p.getUniqueId()) : java.util.Set.<String>of();

        inv.setItem(4, icon(Material.AMETHYST_CLUSTER, "<#C084FC>Encargos del Gremio Arcano", List.of(
            "<#CBD5E1>Fecha (PET): <#FACC15>" + h.dayKey,
            "<#CBD5E1>Completados hoy: <#4ADE80>" + claimed.size() + "/" + commissions.size(),
            "<#94A3B8>Se renuevan cada medianoche (America/Lima)."
        )));

        for (int i = 0; i < commissions.size() && i < COMMISSION_SLOTS.length; i++) {
            var c = commissions.get(i);
            boolean done = claimed.contains(c.id());
            boolean meetsLvl = lvl >= c.minSorcererLevel();
            boolean hasItems = !done && meetsLvl && canSatisfyCommission(p, c);

            List<String> lore = new ArrayList<>();
            lore.add("<#CBD5E1>" + c.description());
            lore.add("<#CBD5E1>Recompensa: <#4ADE80>" + TextUtil.formatSoles(c.rewardSoles())
                + " <#475569>· <#C084FC>+" + Math.round(c.rewardXp()) + " XP Hechicero");
            lore.add("<#CBD5E1>Nivel req.: <#FACC15>Hechicero Nv." + c.minSorcererLevel());
            if (done) {
                lore.add("<#4ADE80>✔ ENTREGADO HOY");
            } else if (!meetsLvl) {
                lore.add("<#F87171>🔒 Requiere Hechicero Nv." + c.minSorcererLevel());
            } else if (hasItems) {
                lore.add("<#4ADE80>▸ Clic para entregar y cobrar");
            } else {
                lore.add("<#FACC15>✖ Te faltan los ítems en inventario");
            }

            Material mat = done ? Material.LIME_CONCRETE
                : (hasItems ? Material.ENCHANTED_BOOK : Material.BOOK);
            inv.setItem(COMMISSION_SLOTS[i], icon(mat, (done ? "<#4ADE80>✔ " : "<#FACC15>✦ ") + c.title(), lore));
        }

        inv.setItem(22, icon(Material.BARRIER, "<#F87171>Cerrar", List.of()));
    }

    private void handleCommissionClick(InventoryClickEvent e, Player p, CommissionHolder h) {
        e.setCancelled(true);
        int raw = e.getRawSlot();
        if (raw >= 27) return;
        if (raw == 22) { p.closeInventory(); return; }
        var commissions = SorceryCommissionGenerator.generateForDay(h.dayKey);
        for (int i = 0; i < COMMISSION_SLOTS.length && i < commissions.size(); i++) {
            if (raw == COMMISSION_SLOTS[i]) {
                deliverCommission(p, h, commissions.get(i));
                return;
            }
        }
    }

    private void deliverCommission(Player p, CommissionHolder h, SorceryCommissionGenerator.SorceryCommission c) {
        int lvl = getSorcererLevel(p.getUniqueId());
        if (lvl < c.minSorcererLevel()) {
            p.sendMessage(TextUtil.msg("<#F87171>✖ Necesitas Hechicero Nv." + c.minSorcererLevel() + " para este encargo."));
            p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, SoundCategory.PLAYERS, 0.8f, 0.9f);
            return;
        }
        if (repository != null && repository.getClaimedCommissionIds(h.dayKey, p.getUniqueId()).contains(c.id())) {
            p.sendMessage(TextUtil.msg("<#94A3B8>Ya entregaste este encargo hoy."));
            return;
        }
        if (!canSatisfyCommission(p, c)) {
            p.sendMessage(TextUtil.msg("<#F87171>✖ No tienes los ítems requeridos en tu inventario."));
            p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, SoundCategory.PLAYERS, 0.8f, 0.9f);
            return;
        }

        ItemStack[] backup = Arrays.stream(p.getInventory().getContents())
            .map(it -> it == null ? null : it.clone())
            .toArray(ItemStack[]::new);
        try {
            if (!consumeCommissionItems(p, c)) {
                throw new IllegalStateException("No se pudieron consumir los ítems del encargo");
            }
            boolean recorded = repository == null || repository.tryRecordCommissionClaim(
                h.dayKey, p.getUniqueId(), c.id(), c.rewardSoles(), c.rewardXp());
            if (!recorded) {
                p.getInventory().setContents(backup);
                p.sendMessage(TextUtil.msg("<#94A3B8>Este encargo ya estaba reclamado."));
                renderCommissions(p, h);
                return;
            }
            if (plugin.jobs() != null) {
                plugin.jobs().grantSorceryProgress(p, c.rewardSoles(), c.rewardXp(), true);
            } else {
                plugin.eco().deposit(p, c.rewardSoles());
            }
            p.playSound(p.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, SoundCategory.PLAYERS, 0.8f, 1.25f);
            p.sendMessage(TextUtil.msg("<#4ADE80>✦ ¡Encargo Arcano completado! <#FACC15>+"
                + TextUtil.formatSoles(c.rewardSoles()) + " <#C084FC>+" + Math.round(c.rewardXp()) + " XP Hechicero."));
        } catch (Throwable t) {
            p.getInventory().setContents(backup);
            p.sendMessage(TextUtil.msg("<#F87171>✖ Error entregando encargo (rollback aplicado)."));
        }
        renderCommissions(p, h);
    }

    private boolean canSatisfyCommission(Player p, SorceryCommissionGenerator.SorceryCommission c) {
        if (c.kind() == SorceryCommissionGenerator.CommissionKind.COMPILED_SCROLL) {
            for (ItemStack it : p.getInventory().getContents()) {
                if (it == null || it.getType().isAir()) continue;
                SpellProgram sp = SorceryMetadata.readScrollProgram(it);
                if (SorceryCommissionGenerator.matchesCompiledScroll(c, sp)) return true;
            }
            return false;
        }
        SorceryRecipeCatalog.Ingredient ing = new SorceryRecipeCatalog.Ingredient(c.targetId(), c.requiredAmount(), c.requiredTier());
        return countIngredient(p, ing) >= c.requiredAmount();
    }

    private boolean consumeCommissionItems(Player p, SorceryCommissionGenerator.SorceryCommission c) {
        if (c.kind() == SorceryCommissionGenerator.CommissionKind.COMPILED_SCROLL) {
            ItemStack[] contents = p.getInventory().getContents();
            for (int i = 0; i < contents.length; i++) {
                ItemStack it = contents[i];
                if (it == null || it.getType().isAir()) continue;
                SpellProgram sp = SorceryMetadata.readScrollProgram(it);
                if (SorceryCommissionGenerator.matchesCompiledScroll(c, sp)) {
                    if (it.getAmount() <= 1) contents[i] = null;
                    else it.setAmount(it.getAmount() - 1);
                    p.getInventory().setContents(contents);
                    return true;
                }
            }
            return false;
        }
        SorceryRecipeCatalog.Ingredient ing = new SorceryRecipeCatalog.Ingredient(c.targetId(), c.requiredAmount(), c.requiredTier());
        return consumeIngredient(p, ing);
    }

    // ==================== EVENTOS ====================

    @EventHandler
    public void onClick(InventoryClickEvent e) {
        if (!(e.getWhoClicked() instanceof Player p)) return;
        InventoryHolder holder = e.getInventory().getHolder();
        if (holder instanceof LoomHolder lh) {
            handleLoomClick(e, p, lh);
        } else if (holder instanceof TransmuteHolder th) {
            handleTransmuteClick(e, p, th);
        } else if (holder instanceof CommissionHolder ch) {
            handleCommissionClick(e, p, ch);
        }
    }

    @EventHandler
    public void onClose(InventoryCloseEvent e) {
        if (!(e.getPlayer() instanceof Player p)) return;
        if (e.getInventory().getHolder() instanceof LoomHolder lh) {
            openLooms.remove(p.getUniqueId());
            refundUnsavedItems(p, lh);
        }
    }

    private ItemStack resolveBoundStaff(Player p, LoomHolder h) {
        if (h.boundStaffInvSlot < 0 || h.boundStaffInvSlot >= p.getInventory().getSize()) {
            return null;
        }
        return p.getInventory().getItem(h.boundStaffInvSlot);
    }

    private void persistOnlyRemainingStaffRunes(Player p, LoomHolder h) {
        ItemStack liveStaff = resolveBoundStaff(p, h);
        SorceryMath.StaffSpec spec = SorceryMath.getStaffSpec(ItemUtil.getCustomId(liveStaff));
        if (liveStaff == null || spec == null) return;
        List<RuneInstruction> remaining = new ArrayList<>();
        for (int i = 0; i < 24; i++) {
            if (h.fromStaff[i] && h.tapeItems[i] != null && !h.tapeItems[i].getType().isAir()) {
                RuneInstruction r = SorceryMetadata.readRune(h.tapeItems[i]);
                if (r != null) remaining.add(r);
            }
        }
        if (remaining.isEmpty()) {
            SorceryMetadata.writeStaffSlot(liveStaff, h.staffSpellSlot, null, spec);
        } else {
            SpellMode.ImbueTrigger activeTrigger = h.mode == SpellMode.IMBUE_TRIGGER ? h.imbueTrigger : null;
            var res = SorceryCompiler.compile(remaining, h.mode, h.loopTicks, activeTrigger, buildLimits(p, h));
            if (res.ok()) {
                SorceryMetadata.writeStaffSlot(liveStaff, h.staffSpellSlot, res.program(), spec);
            } else {
                // El programa restante ya no compila: desligamos las runas restantes del báculo para devolverlas al cerrar si no se recompila
                SorceryMetadata.writeStaffSlot(liveStaff, h.staffSpellSlot, null, spec);
                Arrays.fill(h.fromStaff, false);
            }
        }
        h.targetItem = liveStaff.clone();
    }

    private void refundUnsavedNewRunesOnly(Player p, LoomHolder h) {
        for (int i = 0; i < 24; i++) {
            if (!h.fromStaff[i] && h.tapeItems[i] != null && !h.tapeItems[i].getType().isAir()) {
                deliverOrMailbox(p, h.tapeItems[i], "sorcery_refund");
                h.tapeItems[i] = null;
            }
        }
    }

    private void refundUnsavedItems(Player p, LoomHolder h) {
        if (h.targetItem != null && !h.targetItem.getType().isAir()
            && !SorceryMath.isStaffOrWand(ItemUtil.getCustomId(h.targetItem))) {
            deliverOrMailbox(p, h.targetItem, "sorcery_refund");
            h.targetItem = null;
        }
        refundUnsavedNewRunesOnly(p, h);
    }

    // ==================== HELPERS ====================

    private int getSorcererLevel(UUID uuid) {
        return plugin.jobs() != null ? plugin.jobs().getJobLevel(uuid, JobManager.SORCERER_JOB_ID) : 0;
    }

    private int computeAllowedSlots(Player p, LoomHolder h) {
        int byJob = JobManager.sorcererMaxSlots(Math.max(1, getSorcererLevel(p.getUniqueId())));
        SorceryMath.StaffSpec spec = SorceryMath.getStaffSpec(ItemUtil.getCustomId(h.targetItem));
        return spec != null ? Math.min(byJob, spec.maxSlots()) : byJob;
    }

    private SorceryCompiler.CompileLimits buildLimits(Player p, LoomHolder h) {
        int lvl = Math.max(1, getSorcererLevel(p.getUniqueId()));
        SorceryMath.StaffSpec spec = SorceryMath.getStaffSpec(ItemUtil.getCustomId(h.targetItem));
        int maxSlots = spec != null ? Math.min(JobManager.sorcererMaxSlots(lvl), spec.maxSlots()) : JobManager.sorcererMaxSlots(lvl);
        int maxOps = spec != null ? spec.opsLimit() : SorceryMath.ABSOLUTE_OPS_LIMIT;
        int maxRegs = spec != null ? Math.min(JobManager.sorcererMaxRegisterCount(lvl), spec.maxRegisters()) : JobManager.sorcererMaxRegisterCount(lvl);
        boolean allowLoop = JobManager.sorcererAllowsLoop(lvl) && (spec == null || spec.allowsLoop());
        return new SorceryCompiler.CompileLimits(
            maxSlots, maxOps, maxRegs, allowLoop, spec == null,
            spec != null ? spec.powerBonus() : 0.0,
            spec != null ? spec.costReduction() : 0.0
        );
    }

    private List<RuneInstruction> readTapeInstructions(LoomHolder h) {
        List<RuneInstruction> out = new ArrayList<>();
        for (ItemStack it : h.tapeItems) {
            if (it == null || it.getType().isAir()) continue;
            RuneInstruction r = SorceryMetadata.readRune(it);
            if (r != null) out.add(r);
        }
        return out;
    }

    private boolean canAffordRecipe(Player p, SorceryRecipeCatalog.TransmuteRecipe r, int sorcLvl, double bal) {
        if (r == null) return false;
        if (sorcLvl < r.minSorcererLevel()) return false;
        if (bal < r.solesCost()) return false;
        for (var ing : r.ingredients()) {
            if (countIngredient(p, ing) < ing.amount()) return false;
        }
        return true;
    }

    private int countIngredient(Player p, SorceryRecipeCatalog.Ingredient ing) {
        int total = 0;
        for (ItemStack it : p.getInventory().getContents()) {
            if (matchesIngredient(it, ing)) total += it.getAmount();
        }
        return total;
    }

    private boolean consumeIngredient(Player p, SorceryRecipeCatalog.Ingredient ing) {
        int rem = ing.amount();
        ItemStack[] contents = p.getInventory().getContents();
        for (int i = 0; i < contents.length && rem > 0; i++) {
            ItemStack it = contents[i];
            if (matchesIngredient(it, ing)) {
                int take = Math.min(rem, it.getAmount());
                it.setAmount(it.getAmount() - take);
                if (it.getAmount() <= 0) contents[i] = null;
                rem -= take;
            }
        }
        p.getInventory().setContents(contents);
        return rem == 0;
    }

    private static ItemStack buildRecipeResultItem(SorceryRecipeCatalog.TransmuteRecipe r) {
        if (r.resultRuneTier() > 0) {
            RuneType rt = RuneType.fromCraftEngineId(r.resultId());
            if (rt != null) {
                return SorceryMetadata.buildRuneItem(RuneInstruction.defaultFor(rt, r.resultRuneTier()));
            }
            SorceryElement el = SorceryElement.fromEssenceId(r.resultId());
            if (el != null) {
                return SorceryMetadata.buildEssenceItem(el, r.resultRuneTier());
            }
            if (SorceryRecipeCatalog.MANA_SEAL.equals(r.resultId())) {
                return SorceryMetadata.buildManaSealItem(r.resultRuneTier());
            }
        }
        return ItemUtil.buildItem(r.resultId(), r.resultAmount());
    }

    private boolean matchesIngredient(ItemStack it, SorceryRecipeCatalog.Ingredient ing) {
        if (it == null || it.getType().isAir()) return false;
        if (ing.requiredRuneTier() > 0) {
            RuneInstruction r = SorceryMetadata.readRune(it);
            if (r != null) {
                return r.tier() == ing.requiredRuneTier() && ing.itemId().equals(r.type().craftEngineId());
            }
            String cid = ItemUtil.getCustomId(it);
            if (!ing.itemId().equals(cid)) return false;
            if (SorceryElement.fromEssenceId(ing.itemId()) != null) {
                return SorceryMetadata.readEssenceTier(it) == ing.requiredRuneTier();
            }
            if (SorceryRecipeCatalog.MANA_SEAL.equals(ing.itemId())) {
                return SorceryMetadata.readManaSealItemTier(it) == ing.requiredRuneTier();
            }
            return false;
        }
        String cid = ItemUtil.getCustomId(it);
        if (cid != null) return ing.itemId().equals(cid);
        String vanilla = "minecraft:" + it.getType().name().toLowerCase(java.util.Locale.ROOT);
        return ing.itemId().equals(vanilla);
    }

    private void deliverOrMailbox(Player p, ItemStack stack, String source) {
        var leftover = p.getInventory().addItem(stack);
        for (ItemStack rem : leftover.values()) {
            String b64 = ItemUtil.serializeBase64(rem);
            plugin.db().addPendingReward(p.getUniqueId(), source, ItemUtil.getCustomId(rem) != null ? ItemUtil.getCustomId(rem) : rem.getType().name(), rem.getAmount(), b64);
            p.sendMessage(TextUtil.msg("<#FACC15>ℹ Inventario lleno: enviado a <#38BDF8>/recompensas<#FACC15>."));
        }
    }

    private static String prettyItemName(String id, int runeTier) {
        String s = id.contains(":") ? id.substring(id.indexOf(':') + 1) : id;
        s = s.replace('_', ' ');
        return runeTier > 0 ? s + " T" + runeTier : s;
    }

    private static ItemStack pane(Material m, String nameMm) {
        ItemStack s = new ItemStack(m);
        ItemMeta meta = s.getItemMeta();
        if (meta != null) {
            meta.displayName(TextUtil.mm("<!i>" + nameMm));
            s.setItemMeta(meta);
        }
        return s;
    }

    private static ItemStack icon(Material m, String nameMm, List<String> loreMm) {
        ItemStack s = new ItemStack(m);
        ItemMeta meta = s.getItemMeta();
        if (meta != null) {
            meta.displayName(TextUtil.mm("<!i>" + nameMm));
            if (loreMm != null && !loreMm.isEmpty()) {
                meta.lore(loreMm.stream().map(line -> TextUtil.mm("<!i>" + line)).toList());
            }
            s.setItemMeta(meta);
        }
        return s;
    }
}
