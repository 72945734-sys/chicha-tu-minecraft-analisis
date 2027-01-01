package com.elfr8d.chichatuminecraft.sorcery.runtime;

import com.elfr8d.chichatuminecraft.ChichaTuMinecraftCore;
import com.elfr8d.chichatuminecraft.economy.JobManager;
import com.elfr8d.chichatuminecraft.sorcery.core.RuneInstruction;
import com.elfr8d.chichatuminecraft.sorcery.core.RuneType;
import com.elfr8d.chichatuminecraft.sorcery.core.SorceryElement;
import com.elfr8d.chichatuminecraft.sorcery.core.SorceryMath;
import com.elfr8d.chichatuminecraft.sorcery.core.SorceryRecipeCatalog;
import com.elfr8d.chichatuminecraft.sorcery.core.SpellMode;
import com.elfr8d.chichatuminecraft.sorcery.core.SpellProgram;
import com.elfr8d.chichatuminecraft.sorcery.db.SorceryRepository;
import com.elfr8d.chichatuminecraft.util.ItemUtil;
import com.elfr8d.chichatuminecraft.util.TextUtil;
import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * Orquestador principal de Hechicería y Lenguaje Rúnico (Fase 1 de SPEC_SORCERY).
 */
public final class SorceryService implements CommandExecutor, TabCompleter {

    private final ChichaTuMinecraftCore plugin;
    private final SorceryRepository repository;
    private final MagicCircleRenderer circleRenderer;
    private final SpellVmExecutor vmExecutor;
    private final SorceryGuiManager guiManager;
    private final SorceryAltarManager altarManager;
    private final SorceryCombatListener combatListener;

    public SorceryService(ChichaTuMinecraftCore plugin) {
        this.plugin = plugin;
        this.repository = new SorceryRepository(plugin.db(), plugin.getLogger());
        this.circleRenderer = new MagicCircleRenderer(plugin);
        this.vmExecutor = new SpellVmExecutor(plugin, circleRenderer, repository);
        this.guiManager = new SorceryGuiManager(plugin, repository);
        this.altarManager = new SorceryAltarManager(plugin, circleRenderer);
        this.combatListener = new SorceryCombatListener(plugin, vmExecutor, guiManager, altarManager);
    }

    public void start() {
        var pm = Bukkit.getPluginManager();
        pm.registerEvents(guiManager, plugin);
        pm.registerEvents(altarManager, plugin);
        pm.registerEvents(combatListener, plugin);
        circleRenderer.start();
        vmExecutor.start();
        altarManager.start();
        combatListener.start();
        plugin.getLogger().info("[Sorcery] Hechicería, Altar Arcano e Imbuición (Fase 2) iniciados.");
    }

    public void stop() {
        combatListener.stop();
        altarManager.stop();
        vmExecutor.stop();
        circleRenderer.stop();
    }

    public SorceryRepository repository() {
        return repository;
    }

    public boolean isLoopActive(UUID uuid) {
        return vmExecutor.isLoopActive(uuid);
    }

    public void openLoom(Player p) {
        guiManager.openLoom(p);
    }

    public void openTransmutation(Player p) {
        guiManager.openTransmutation(p);
    }

    public void openCommissions(Player p) {
        guiManager.openCommissions(p);
    }

    public void toggleDebug(Player p) {
        if (p == null) return;
        boolean next = !repository.isDebugEnabled(p.getUniqueId());
        repository.setDebugEnabled(p.getUniqueId(), next);
        p.sendMessage(TextUtil.msg(next
            ? "<#4ADE80>✔ Debug rúnico ACTIVADO (verás cursor pos/dir, SI y costos en chat)."
            : "<#94A3B8>Debug rúnico desactivado."));
    }

    public void syncPlayerStats(Player p) {
        combatListener.syncStats(p);
    }

    public String getHudActiveSpellName(UUID uuid) {
        Player p = Bukkit.getPlayer(uuid);
        if (p == null) return "";
        ItemStack hand = p.getInventory().getItemInMainHand();
        SorceryMath.StaffSpec spec = SorceryMath.getStaffSpec(ItemUtil.getCustomId(hand));
        if (spec == null) return "";
        int slot = SorceryMetadata.getActiveStaffSlot(hand, spec);
        SpellProgram sp = SorceryMetadata.readStaffSlots(hand, spec).get(slot);
        return sp == null ? ("Ranura #" + (slot + 1) + " vacía") : ("Hechizo #" + (slot + 1) + " T" + sp.maxTier());
    }

    public String getHudActiveSpellCost(UUID uuid) {
        Player p = Bukkit.getPlayer(uuid);
        if (p == null) return "";
        ItemStack hand = p.getInventory().getItemInMainHand();
        SorceryMath.StaffSpec spec = SorceryMath.getStaffSpec(ItemUtil.getCustomId(hand));
        if (spec == null) return "";
        int slot = SorceryMetadata.getActiveStaffSlot(hand, spec);
        SpellProgram sp = SorceryMetadata.readStaffSlots(hand, spec).get(slot);
        return sp == null ? "" : (Math.round(sp.estimatedMana()) + " M");
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player p)) {
            sender.sendMessage("Solo jugadores pueden usar /hechizo.");
            return true;
        }
        String sub = args.length == 0 ? "info" : args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "mesa", "tejer", "loom" -> guiManager.openLoom(p);
            case "transmutar", "alquimia" -> guiManager.openTransmutation(p);
            case "encargos", "diarios", "misiones" -> guiManager.openCommissions(p);
            case "imbuir", "imbue" -> handleImbue(p);
            case "extraer", "recuperar", "extract" -> handleExtract(p);
            case "desimbuir", "disimbue" -> handleDisimbue(p);
            case "debug", "traza" -> toggleDebug(p);
            case "info" -> {
                int lvl = plugin.jobs() != null ? plugin.jobs().getJobLevel(p.getUniqueId(), JobManager.SORCERER_JOB_ID) : 0;
                p.sendMessage(TextUtil.msg("<#C084FC>✦ Hechicería · Nivel <#FACC15>" + lvl
                    + " <#475569>· <#38BDF8>Maná: " + plugin.mana().formatCurrentAndMax(p.getUniqueId())));
                p.sendMessage(TextUtil.msg("<#94A3B8>Comandos: <#F8FAFC>/hechizo mesa <#475569>· <#F8FAFC>transmutar <#475569>· <#F8FAFC>encargos <#475569>· <#F8FAFC>imbuir <#475569>· <#F8FAFC>extraer <#475569>· <#F8FAFC>desimbuir <#475569>· <#F8FAFC>debug"));
            }
            case "dar" -> {
                if (!p.hasPermission("ctm.admin")) {
                    p.sendMessage(TextUtil.msg("<#F87171>✖ Sin permiso."));
                    return true;
                }
                if (args.length < 2) {
                    p.sendMessage(TextUtil.msg("<#FACC15>Uso: /hechizo dar <id_ctm_o_runa> [cantidad] [tier]"));
                    return true;
                }
                String rawId = args[1];
                int amt = args.length >= 3 ? parseInt(args[2], 1, 1, 64) : 1;
                int tier = args.length >= 4 ? parseInt(args[3], 1, 1, 5) : 1;
                RuneType rt = RuneType.fromCraftEngineId(rawId);
                if (rt == null) rt = RuneType.fromName(rawId);
                SorceryElement el = SorceryElement.fromEssenceId(rawId);
                if (rt != null) {
                    for (int i = 0; i < amt; i++) {
                        ItemUtil.giveOrDrop(p, SorceryMetadata.buildRuneItem(RuneInstruction.defaultFor(rt, tier)));
                    }
                    p.sendMessage(TextUtil.msg("<#4ADE80>✔ Entregada " + amt + "× Runa " + rt.displayName() + " T" + tier));
                } else if (el != null) {
                    for (int i = 0; i < amt; i++) {
                        ItemUtil.giveOrDrop(p, SorceryMetadata.buildEssenceItem(el, tier));
                    }
                    p.sendMessage(TextUtil.msg("<#4ADE80>✔ Entregada " + amt + "× Esencia de " + el.displayName() + " T" + tier));
                } else if (SorceryRecipeCatalog.MANA_SEAL.equalsIgnoreCase(rawId)) {
                    for (int i = 0; i < amt; i++) {
                        ItemUtil.giveOrDrop(p, SorceryMetadata.buildManaSealItem(tier));
                    }
                    p.sendMessage(TextUtil.msg("<#4ADE80>✔ Entregado " + amt + "× Sello de Maná T" + tier));
                } else {
                    ItemUtil.giveOrDrop(p, ItemUtil.buildItem(rawId, amt));
                    p.sendMessage(TextUtil.msg("<#4ADE80>✔ Entregado " + amt + "× " + rawId));
                }
            }
            default -> p.sendMessage(TextUtil.msg("<#FACC15>Uso: /hechizo [mesa|transmutar|encargos|imbuir|extraer|desimbuir|debug|info]"));
        }
        return true;
    }

    private void handleImbue(Player p) {
        int lvl = plugin.jobs() != null ? plugin.jobs().getJobLevel(p.getUniqueId(), JobManager.SORCERER_JOB_ID) : 0;
        if (lvl < 1) {
            p.sendMessage(TextUtil.msg("<#F87171>✖ Debes desbloquear el oficio <#C084FC>Hechicero <#F87171>en <#38BDF8>/jobs <#F87171>para imbuir equipo."));
            return;
        }
        ItemStack main = p.getInventory().getItemInMainHand();
        ItemStack off = p.getInventory().getItemInOffHand();
        if (main.getType().isAir() || off.getType().isAir()) {
            p.sendMessage(TextUtil.msg("<#FACC15>✦ Sostén tu <#F8FAFC>Báculo/Arma/Armadura/Herramienta <#FACC15>en mano principal y una <#C084FC>Esencia / Sello de Maná / Pergamino de Imbuición <#FACC15>en mano secundaria."));
            return;
        }
        if (main.getAmount() != 1) {
            p.sendMessage(TextUtil.msg("<#F87171>✖ Sostén solo 1 unidad del objeto objetivo en tu mano principal."));
            return;
        }
        String mainCid = ItemUtil.getCustomId(main);
        String offCid = ItemUtil.getCustomId(off);
        SorceryMath.StaffSpec staffSpec = SorceryMath.getStaffSpec(mainCid);
        SorceryElement offEssence = SorceryElement.fromEssenceId(offCid);

        // 1. Engarce de Esencia en Varita/Báculo
        if (staffSpec != null) {
            if (offEssence == null) {
                p.sendMessage(TextUtil.msg("<#F87171>✖ Los báculos solo pueden engarzar <#C084FC>Esencias Elementales <#F87171>en mano secundaria."));
                return;
            }
            int tier = SorceryMetadata.readEssenceTier(off);
            if (staffSpec.essenceSlots() <= 0) {
                p.sendMessage(TextUtil.msg("<#F87171>✖ " + staffSpec.displayName() + " no tiene ranuras de esencia."));
                return;
            }
            if (!SorceryMetadata.socketStaffEssence(main, offEssence, tier, staffSpec)) {
                p.sendMessage(TextUtil.msg("<#F87171>✖ Ranuras de esencia llenas (" + staffSpec.essenceSlots() + "/" + staffSpec.essenceSlots() + "). Puedes mejorar un elemento ya engarzado."));
                return;
            }
            consumeOneOffhand(p, off);
            p.playSound(p.getLocation(), Sound.BLOCK_ENCHANTMENT_TABLE_USE, SoundCategory.PLAYERS, 0.9f, 1.35f);
            p.sendMessage(TextUtil.msg("<#4ADE80>✦ Engarzaste <#FACC15>Esencia de " + offEssence.displayName() + " T" + tier
                + " <#4ADE80>en <#C084FC>" + staffSpec.displayName() + "<#4ADE80>!"));
            if (plugin.jobs() != null) plugin.jobs().grantSorceryProgress(p, 15.0 * tier, 10.0 * tier, false);
            return;
        }

        // Validar tipo de equipo en mano principal (arma, armadura o herramienta)
        String matName = main.getType().name();
        boolean isArmor = matName.endsWith("_HELMET") || matName.endsWith("_CHESTPLATE")
            || matName.endsWith("_LEGGINGS") || matName.endsWith("_BOOTS") || "TURTLE_HELMET".equals(matName);
        boolean isWeapon = matName.endsWith("_SWORD") || matName.endsWith("_AXE") || "TRIDENT".equals(matName)
            || "MACE".equals(matName) || "BOW".equals(matName) || "CROSSBOW".equals(matName);
        boolean isTool = matName.endsWith("_PICKAXE") || matName.endsWith("_SHOVEL") || matName.endsWith("_HOE") || matName.endsWith("_AXE");

        // 2. Esencia Elemental sobre Arma o Armadura
        if (offEssence != null) {
            if (!isWeapon && !isArmor) {
                p.sendMessage(TextUtil.msg("<#F87171>✖ Las Esencias Elementales solo se imbuyen en <#F8FAFC>Báculos, Armas o Armaduras<#F87171>."));
                return;
            }
            int tier = SorceryMetadata.readEssenceTier(off);
            SorceryMetadata.applyElementImbue(main, offEssence, tier);
            consumeOneOffhand(p, off);
            p.playSound(p.getLocation(), Sound.BLOCK_AMETHYST_CLUSTER_BREAK, SoundCategory.PLAYERS, 0.9f, 1.25f);
            p.sendMessage(TextUtil.msg("<#4ADE80>✦ Imbuiste <#FACC15>" + offEssence.displayName() + " T" + tier
                + " <#4ADE80>en tu " + (isArmor ? "armadura (resistencia arcana)" : "arma (daño elemental)") + "!"));
            if (plugin.jobs() != null) plugin.jobs().grantSorceryProgress(p, 12.0 * tier, 8.0 * tier, false);
            return;
        }

        // 3. Sello de Maná sobre Armadura
        if (SorceryRecipeCatalog.MANA_SEAL.equals(offCid)) {
            if (!isArmor) {
                p.sendMessage(TextUtil.msg("<#F87171>✖ El <#38BDF8>Sello de Maná <#F87171>solo puede imbuirse en piezas de <#F8FAFC>Armadura<#F87171>."));
                return;
            }
            int tier = SorceryMetadata.readManaSealItemTier(off);
            SorceryMetadata.applyManaSealImbue(main, tier);
            consumeOneOffhand(p, off);
            syncPlayerStats(p);
            p.playSound(p.getLocation(), Sound.BLOCK_BEACON_POWER_SELECT, SoundCategory.PLAYERS, 0.8f, 1.4f);
            p.sendMessage(TextUtil.msg("<#4ADE80>✦ Sello de Maná <#38BDF8>T" + tier + " <#4ADE80>grabado en tu armadura (+"
                + Math.round(SorceryElement.manaSealMaxBonus(tier)) + " Maná máx)."));
            if (plugin.jobs() != null) plugin.jobs().grantSorceryProgress(p, 15.0 * tier, 10.0 * tier, false);
            return;
        }

        // 4. Pergamino de Imbuición (SpellMode.IMBUE_TRIGGER) sobre Arma / Armadura / Herramienta
        SpellProgram triggerProg = SorceryMetadata.readScrollProgram(off);
        if (triggerProg != null && triggerProg.mode() == SpellMode.IMBUE_TRIGGER && triggerProg.imbueTrigger() != null) {
            SpellMode.ImbueTrigger tr = triggerProg.imbueTrigger();
            boolean validTarget = switch (tr) {
                case ON_HIT, ON_KILL -> isWeapon || isTool;
                case ON_DAMAGED -> isArmor;
                case ON_MINE -> isTool;
                case ON_RIGHT_CLICK -> isWeapon;
            };
            if (!validTarget) {
                p.sendMessage(TextUtil.msg("<#F87171>✖ El disparador <#F59E0B>" + tr.label() + " <#F87171>no es compatible con el equipo en mano principal."));
                return;
            }
            boolean sealed = SorceryMetadata.isSealedScroll(off);
            boolean isCopy = SorceryMetadata.isCopiedScroll(off);
            SorceryMetadata.applyTriggerScrollImbue(main, triggerProg, sealed, isCopy);
            consumeOneOffhand(p, off);
            p.playSound(p.getLocation(), Sound.BLOCK_ENCHANTMENT_TABLE_USE, SoundCategory.PLAYERS, 0.9f, 1.15f);
            p.sendMessage(TextUtil.msg("<#4ADE80>✦ Pergamino de imbuición (<#F59E0B>" + tr.label() + "<#4ADE80>) vinculado al equipo"
                + (sealed ? " <#E879F9>(sellado · no extraíble)." : ".")));
            if (plugin.jobs() != null) plugin.jobs().grantSorceryProgress(p, 20.0, 14.0, false);
            return;
        }

        p.sendMessage(TextUtil.msg("<#F87171>✖ La mano secundaria debe contener una <#C084FC>Esencia Elemental<#F87171>, un <#38BDF8>Sello de Maná <#F87171>o un <#F59E0B>Pergamino de Imbuición<#F87171>."));
    }

    private void handleExtract(Player p) {
        ItemStack held = p.getInventory().getItemInMainHand();
        if (held.getType().isAir()) {
            p.sendMessage(TextUtil.msg("<#F87171>✖ Sostén un <#38BDF8>Pergamino Compilado<#F87171>, un <#C084FC>Báculo <#F87171>o un <#F8FAFC>equipo imbuido <#F87171>en mano principal."));
            return;
        }
        if (held.getAmount() != 1) {
            p.sendMessage(TextUtil.msg("<#F87171>✖ Sostén solo 1 unidad del objeto para extraer sus runas."));
            return;
        }
        // 1. Pergamino compilado -> runas físicas (solo abierto, original y 100% cargas)
        if (SorceryMetadata.isCompiledScroll(held)) {
            boolean sealed = SorceryMetadata.isSealedScroll(held);
            boolean isCopy = SorceryMetadata.isCopiedScroll(held);
            int charges = SorceryMetadata.getScrollCharges(held);
            int maxCharges = SorceryMetadata.getScrollMaxCharges(held);
            var check = SorceryMath.validateScrollExtraction(sealed, isCopy, charges, maxCharges);
            switch (check) {
                case DENIED_SEALED -> {
                    p.sendMessage(TextUtil.msg("<#F87171>✖ Las runas de un pergamino <#E879F9>SELLADO <#F87171>no pueden recuperarse."));
                    return;
                }
                case DENIED_COPY -> {
                    p.sendMessage(TextUtil.msg("<#F87171>✖ Las copias de pergamino no contienen piedras rúnicas físicas."));
                    return;
                }
                case DENIED_PARTIAL_CHARGES, DENIED_EMPTY -> {
                    p.sendMessage(TextUtil.msg("<#F87171>✖ Solo puedes extraer runas de un pergamino intacto (100% de cargas: " + charges + "/" + maxCharges + ")."));
                    return;
                }
                case OK -> {
                    SpellProgram prog = SorceryMetadata.readScrollProgram(held);
                    if (prog == null || prog.instructions().isEmpty()) {
                        p.sendMessage(TextUtil.msg("<#F87171>✖ No se pudo leer el pergamino."));
                        return;
                    }
                    p.getInventory().setItemInMainHand(null);
                    for (RuneInstruction ri : prog.instructions()) {
                        ItemUtil.giveOrDrop(p, SorceryMetadata.buildRuneItem(ri));
                    }
                    p.playSound(p.getLocation(), Sound.BLOCK_GRINDSTONE_USE, SoundCategory.PLAYERS, 0.9f, 1.25f);
                    p.sendMessage(TextUtil.msg("<#4ADE80>♻ Recuperaste <#FACC15>" + prog.instructions().size() + " runa(s) <#4ADE80>del pergamino."));
                    return;
                }
            }
        }
        // 2. Báculo/Varita -> extrae las runas de la ranura activa
        SorceryMath.StaffSpec spec = SorceryMath.getStaffSpec(ItemUtil.getCustomId(held));
        if (spec != null) {
            int active = SorceryMetadata.getActiveStaffSlot(held, spec);
            SpellProgram prog = SorceryMetadata.readStaffSlots(held, spec).get(active);
            if (prog == null || prog.instructions().isEmpty()) {
                p.sendMessage(TextUtil.msg("<#94A3B8>La ranura #" + (active + 1) + " de tu báculo está vacía."));
                return;
            }
            SorceryMetadata.writeStaffSlot(held, active, null, spec);
            for (RuneInstruction ri : prog.instructions()) {
                ItemUtil.giveOrDrop(p, SorceryMetadata.buildRuneItem(ri));
            }
            p.playSound(p.getLocation(), Sound.BLOCK_GRINDSTONE_USE, SoundCategory.PLAYERS, 0.8f, 1.3f);
            p.sendMessage(TextUtil.msg("<#4ADE80>♻ Extrajiste <#FACC15>" + prog.instructions().size() + " runa(s) <#4ADE80>de la ranura #" + (active + 1) + " de tu báculo."));
            return;
        }
        // 3. Equipo imbuido -> delega a /hechizo desimbuir
        handleDisimbue(p);
    }

    private void handleDisimbue(Player p) {
        ItemStack held = p.getInventory().getItemInMainHand();
        if (held.getType().isAir() || held.getAmount() != 1) {
            p.sendMessage(TextUtil.msg("<#F87171>✖ Sostén 1 báculo o equipo imbuido en mano principal."));
            return;
        }
        SorceryMath.StaffSpec spec = SorceryMath.getStaffSpec(ItemUtil.getCustomId(held));
        if (spec != null) {
            var essences = SorceryMetadata.readStaffEssences(held);
            if (essences.isEmpty()) {
                p.sendMessage(TextUtil.msg("<#94A3B8>Tu báculo no tiene esencias engarzadas."));
                return;
            }
            SorceryMetadata.clearStaffEssences(held);
            for (var ess : essences) {
                ItemUtil.giveOrDrop(p, SorceryMetadata.buildEssenceItem(ess.element(), ess.tier()));
            }
            p.playSound(p.getLocation(), Sound.BLOCK_GRINDSTONE_USE, SoundCategory.PLAYERS, 0.85f, 1.2f);
            p.sendMessage(TextUtil.msg("<#4ADE80>♻ Recuperaste <#FACC15>" + essences.size() + " esencia(s) <#4ADE80>del báculo."));
            return;
        }

        boolean extractedAny = false;
        boolean blockedSealedTrigger = false;

        SorceryElement elem = SorceryMetadata.readImbueElement(held);
        int elemTier = SorceryMetadata.readImbueElementTier(held);
        if (elem != null && elemTier > 0) {
            SorceryMetadata.clearElementImbue(held);
            ItemUtil.giveOrDrop(p, SorceryMetadata.buildEssenceItem(elem, elemTier));
            extractedAny = true;
        }

        int sealTier = SorceryMetadata.readImbueManaSealTier(held);
        if (sealTier > 0) {
            SorceryMetadata.clearManaSealImbue(held);
            ItemUtil.giveOrDrop(p, SorceryMetadata.buildManaSealItem(sealTier));
            extractedAny = true;
        }

        SpellProgram trigProg = SorceryMetadata.readImbueTriggerProgram(held);
        if (trigProg != null) {
            boolean sealed = SorceryMetadata.isImbueTriggerSealed(held);
            boolean isCopy = SorceryMetadata.isImbueTriggerCopied(held);
            if (sealed) {
                blockedSealedTrigger = true;
            } else {
                SorceryMetadata.clearTriggerScrollImbue(held);
                int charges = Math.max(5, 16 - trigProg.maxTier() * 2);
                ItemStack scroll = SorceryMetadata.buildCompiledScroll(trigProg, false, p.getName(), null, charges, isCopy);
                ItemUtil.giveOrDrop(p, scroll);
                extractedAny = true;
                if (!isCopy) {
                    p.sendMessage(TextUtil.msg("<#38BDF8>ℹ Pergamino recuperado; usa <#FACC15>/hechizo extraer <#38BDF8>con él si deseas las runas físicas."));
                }
            }
        }

        if (extractedAny) {
            syncPlayerStats(p);
            p.playSound(p.getLocation(), Sound.BLOCK_GRINDSTONE_USE, SoundCategory.PLAYERS, 0.85f, 1.25f);
            p.sendMessage(TextUtil.msg("<#4ADE80>♻ Imbuiciones recuperadas del equipo."));
        }
        if (blockedSealedTrigger) {
            p.sendMessage(TextUtil.msg("<#F87171>✖ La imbuición de pergamino <#E879F9>SELLADO <#F87171>no puede recuperarse."));
        } else if (!extractedAny) {
            p.sendMessage(TextUtil.msg("<#94A3B8>Este objeto no tiene imbuiciones arcanas que recuperar."));
        }
    }

    private static void consumeOneOffhand(Player p, ItemStack off) {
        if (off.getAmount() <= 1) {
            p.getInventory().setItemInOffHand(null);
        } else {
            off.setAmount(off.getAmount() - 1);
            p.getInventory().setItemInOffHand(off);
        }
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1) {
            List<String> subs = sender.hasPermission("ctm.admin")
                ? List.of("mesa", "transmutar", "encargos", "imbuir", "extraer", "desimbuir", "debug", "info", "dar")
                : List.of("mesa", "transmutar", "encargos", "imbuir", "extraer", "desimbuir", "debug", "info");
            String pref = args[0].toLowerCase(Locale.ROOT);
            return subs.stream().filter(s -> s.startsWith(pref)).toList();
        }
        if (args.length == 2 && "dar".equalsIgnoreCase(args[0]) && sender.hasPermission("ctm.admin")) {
            String pref = args[1].toLowerCase(Locale.ROOT);
            List<String> items = new java.util.ArrayList<>();
            items.add("ctm:algarrobo_wand");
            items.add("ctm:copper_amethyst_wand");
            items.add("ctm:cobalt_staff");
            items.add("ctm:sulfur_staff");
            items.add("ctm:tunche_staff");
            items.add("ctm:muki_scepter");
            items.add("ctm:amaru_staff");
            items.add("ctm:grimoire_apprentice");
            items.add("ctm:grimoire_cobalt");
            items.add("ctm:grimoire_titanium");
            items.add("ctm:grimoire_osmium");
            items.add("ctm:grimoire_eclipse_iridium");
            items.add("ctm:runic_loom");
            items.add("ctm:transmutation_table");
            items.add("ctm:arcane_altar");
            items.add("ctm:blank_scroll");
            items.add("ctm:blank_rune_stone");
            items.add("ctm:charged_amethyst");
            items.add("ctm:arcane_ink");
            items.add("ctm:void_ink");
            items.add("ctm:mana_potion_minor");
            items.add("ctm:mana_elixir_refined");
            items.add("ctm:arcane_overload_nectar");
            items.add("ctm:meditation_incense");
            items.add("ctm:mana_crystal_core");
            items.add("ctm:resonant_echo_core");
            items.add("ctm:osmium_rune_plate");
            items.add("ctm:iridium_rune_plate");
            items.add("ctm:chullachaqui_ancestral_root");
            items.add("ctm:void_sentinel_shard");
            items.add("ctm:mana_seal");
            items.add("ctm:frame_cobalt_staff");
            items.add("ctm:frame_sulfur_staff");
            items.add("ctm:frame_tunche_staff");
            items.add("ctm:frame_muki_scepter");
            items.add("ctm:frame_amaru_staff");
            items.add("ctm:grimoire_clasp_titanium");
            items.add("ctm:grimoire_clasp_osmium");
            items.add("ctm:grimoire_clasp_iridium");
            for (SorceryElement el : SorceryElement.values()) {
                items.add(el.essenceItemId());
            }
            for (RuneType rt : RuneType.values()) {
                items.add(rt.craftEngineId());
            }
            return items.stream().filter(s -> s.toLowerCase(Locale.ROOT).startsWith(pref)).toList();
        }
        return List.of();
    }

    private static int parseInt(String raw, int fb, int min, int max) {
        try {
            return Math.max(min, Math.min(max, Integer.parseInt(raw)));
        } catch (Exception ignored) {
            return fb;
        }
    }
}
