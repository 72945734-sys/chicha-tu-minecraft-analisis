package com.elfr8d.chichatuminecraft.sorcery.runtime;

import com.elfr8d.chichatuminecraft.ChichaTuMinecraftCore;
import com.elfr8d.chichatuminecraft.combat.ArmorSetManager;
import com.elfr8d.chichatuminecraft.sorcery.core.MagicCircleSignatureExtractor;
import com.elfr8d.chichatuminecraft.sorcery.core.RuneCondition;
import com.elfr8d.chichatuminecraft.sorcery.core.RuneInstruction;
import com.elfr8d.chichatuminecraft.sorcery.core.RuneType;
import com.elfr8d.chichatuminecraft.sorcery.core.SorceryCompiler;
import com.elfr8d.chichatuminecraft.sorcery.core.SorceryElement;
import com.elfr8d.chichatuminecraft.sorcery.core.SorceryMath;
import com.elfr8d.chichatuminecraft.sorcery.core.SorcerySynergyMath;
import com.elfr8d.chichatuminecraft.sorcery.core.SpellAstNode;
import com.elfr8d.chichatuminecraft.sorcery.core.SpellMode;
import com.elfr8d.chichatuminecraft.sorcery.core.SpellProgram;
import com.elfr8d.chichatuminecraft.sorcery.db.SorceryRepository;
import com.elfr8d.chichatuminecraft.util.TextUtil;
import net.momirealms.craftengine.bukkit.api.CraftEngineBlocks;
import net.momirealms.craftengine.core.block.ImmutableBlockState;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.BlockData;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.EquipmentSlotGroup;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.Damageable;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Máquina Virtual tick-safe del Lenguaje Rúnico (SPEC_SORCERY §3 y §4).
 * Ejecuta las 30 runas base, cobro paso a paso con corte parcial por maná,
 * proyectiles con AL_IMPACTAR, bloques temporales reversibles, Modo Bucle y /hechizo debug.
 */
public final class SpellVmExecutor {

    private record BlockKey(String world, int x, int y, int z) {}

    private record TempBlockRestore(BlockKey key, BlockData previousData, long expiresAtMs) {}

    private static final class MemorySlot {
        Location pos;
        Vector dir;
        UUID entityId;
    }

    private record WandSwitchState(String wandUid, long lastCastMs, int switchStacks) {}

    private record ElementalMark(SorcerySynergyMath.ElementTag tag, long expiresAtMs) {}

    private static final class ActiveCastState {
        final UUID casterUuid;
        final SpellProgram program;
        final SorceryMath.StaffSpec staffSpec;
        final double staffPowerBonus;
        final double staffCostReduction;
        final double manaSwitchMult;
        final List<SorceryMetadata.SocketedEssence> staffEssences;
        final boolean debugMode;
        final long startMs = System.currentTimeMillis();
        final int opsLimit;
        int opsUsed = 0;
        int projectilesSpawned = 0;
        double totalManaSpent = 0.0;
        boolean aborted = false;
        boolean debugReported = false;
        final Map<UUID, Integer> hitCounts = new HashMap<>();
        final Map<UUID, Double> pveDealt = new HashMap<>();
        final Map<UUID, Double> pvpDealt = new HashMap<>();
        final List<String> trace = new ArrayList<>();

        ActiveCastState(UUID casterUuid, SpellProgram program, SorceryMath.StaffSpec staffSpec,
                        List<SorceryMetadata.SocketedEssence> staffEssences, int opsLimit,
                        boolean debugMode, double manaSwitchMult) {
            this.casterUuid = casterUuid;
            this.program = program;
            this.staffSpec = staffSpec;
            this.staffPowerBonus = staffSpec != null ? staffSpec.powerBonus() : 0.0;
            this.staffCostReduction = staffSpec != null ? staffSpec.costReduction() : 0.0;
            this.manaSwitchMult = Math.max(1.0, manaSwitchMult);
            this.staffEssences = staffEssences != null ? staffEssences : List.of();
            this.opsLimit = Math.max(1, Math.min(SorceryMath.ABSOLUTE_OPS_LIMIT, opsLimit));
            this.debugMode = debugMode;
        }

        double essenceDamageBonusFor(RuneType rt) {
            double bonus = 0.0;
            for (var se : staffEssences) {
                if (se.element().matchesRune(rt)) {
                    bonus += SorceryElement.staffDamageBonus(se.tier());
                }
            }
            return bonus;
        }

        double essenceCostReductionFor(RuneType rt) {
            double red = 0.0;
            for (var se : staffEssences) {
                if (se.element().matchesRune(rt)) {
                    red += SorceryElement.staffCostReduction(se.tier());
                }
            }
            return red;
        }
    }

    private static final class ThreadCtx {
        Location pos;
        Vector dir;
        LivingEntity target;
        List<LivingEntity> targets = new ArrayList<>();
        MemorySlot memA;
        MemorySlot memB;
        MemorySlot memC;
        int depth = 0;
        double effBonus = 0.0;
        int effRemaining = 0;
        int nextMulticast = 1;

        ThreadCtx copyForSubBlock(Location newPos, Vector newDir, LivingEntity newTarget, int nextDepth) {
            ThreadCtx c = new ThreadCtx();
            c.pos = newPos.clone();
            c.dir = newDir.clone().normalize();
            c.target = newTarget;
            c.targets = new ArrayList<>(this.targets);
            c.memA = this.memA;
            c.memB = this.memB;
            c.memC = this.memC;
            c.depth = nextDepth;
            return c;
        }
    }

    private static final class ActiveProjectile {
        final ActiveCastState cast;
        final ThreadCtx ctx;
        final Location loc;
        final Vector vel;
        final double speed;
        final boolean gravity;
        final boolean homing;
        final int tier;
        final SpellAstNode.OnHitNode onHit;
        int lifeTicks;

        ActiveProjectile(
            ActiveCastState cast,
            ThreadCtx ctx,
            Location loc,
            Vector vel,
            double speed,
            boolean gravity,
            boolean homing,
            int tier,
            SpellAstNode.OnHitNode onHit,
            int lifeTicks
        ) {
            this.cast = cast;
            this.ctx = ctx;
            this.loc = loc;
            this.vel = vel;
            this.speed = speed;
            this.gravity = gravity;
            this.homing = homing;
            this.tier = tier;
            this.onHit = onHit;
            this.lifeTicks = lifeTicks;
        }
    }

    private static final class LoopHandle {
        final BukkitTask task;
        final long expiresAtMs;
        final String staffCustomId;
        final boolean harmful;

        LoopHandle(BukkitTask task, long expiresAtMs, String staffCustomId, boolean harmful) {
            this.task = task;
            this.expiresAtMs = expiresAtMs;
            this.staffCustomId = staffCustomId;
            this.harmful = harmful;
        }
    }

    private final ChichaTuMinecraftCore plugin;
    private final MagicCircleRenderer renderer;
    private final SorceryRepository repository;

    private final Map<String, Long> cooldownUntilMs = new ConcurrentHashMap<>();
    private final Map<UUID, Long> offensiveGcdUntilMs = new ConcurrentHashMap<>();
    private final Map<UUID, WandSwitchState> lastWandCast = new ConcurrentHashMap<>();
    private final Map<UUID, Long> overloadUntilMs = new ConcurrentHashMap<>();
    private final Map<String, Long> pvpCcImmunityMs = new ConcurrentHashMap<>();
    private final Map<UUID, ElementalMark> elementalMarks = new ConcurrentHashMap<>();
    private final Map<UUID, Long> reactionIcdUntilMs = new ConcurrentHashMap<>();
    private final Map<UUID, Long> arcaneCorrosionUntilMs = new ConcurrentHashMap<>();
    private final Set<BlockKey> mining3x3Guard = ConcurrentHashMap.newKeySet();
    private final Map<BlockKey, TempBlockRestore> tempBlocks = new ConcurrentHashMap<>();
    private final Map<UUID, LoopHandle> activeLoops = new ConcurrentHashMap<>();
    private final List<ActiveProjectile> projectiles = new ArrayList<>();
    private BukkitTask vmTickTask;

    public SpellVmExecutor(ChichaTuMinecraftCore plugin, MagicCircleRenderer renderer, SorceryRepository repository) {
        this.plugin = plugin;
        this.renderer = renderer;
        this.repository = repository;
    }

    public void start() {
        if (vmTickTask != null) vmTickTask.cancel();
        vmTickTask = Bukkit.getScheduler().runTaskTimer(plugin, this::tickVm, 1L, 1L);
    }

    public void stop() {
        if (vmTickTask != null) {
            vmTickTask.cancel();
            vmTickTask = null;
        }
        for (UUID uuid : new ArrayList<>(activeLoops.keySet())) {
            stopLoop(uuid, false);
        }
        projectiles.clear();
        restoreAllTempBlocks();
    }

    public void clearPlayer(UUID uuid) {
        if (uuid == null) return;
        stopLoop(uuid, false);
        String prefix = uuid + ":";
        cooldownUntilMs.keySet().removeIf(k -> k.startsWith(prefix));
        offensiveGcdUntilMs.remove(uuid);
        lastWandCast.remove(uuid);
        overloadUntilMs.remove(uuid);
        elementalMarks.remove(uuid);
        reactionIcdUntilMs.remove(uuid);
        arcaneCorrosionUntilMs.remove(uuid);
        renderer.clearCaster(uuid);
    }

    public boolean isInside3x3Mine(Location loc) {
        if (loc == null || loc.getWorld() == null) return false;
        return mining3x3Guard.contains(new BlockKey(loc.getWorld().getName(), loc.getBlockX(), loc.getBlockY(), loc.getBlockZ()));
    }

    public boolean isLoopActive(UUID uuid) {
        return uuid != null && activeLoops.containsKey(uuid);
    }

    public void stopLoop(UUID uuid, boolean notify) {
        if (uuid == null) return;
        LoopHandle h = activeLoops.remove(uuid);
        if (h != null) {
            h.task.cancel();
            if (notify) {
                Player p = Bukkit.getPlayer(uuid);
                if (p != null && p.isOnline()) {
                    p.sendActionBar(TextUtil.mm("<#94A3B8>∞ Modo Bucle desactivado."));
                }
            }
        }
    }

    public boolean toggleLoop(Player p, SpellProgram program, SorceryMath.StaffSpec staffSpec) {
        if (p == null || program == null || staffSpec == null) return false;
        UUID uuid = p.getUniqueId();
        if (activeLoops.containsKey(uuid)) {
            stopLoop(uuid, true);
            return false;
        }
        int sorcLvl = plugin.jobs() != null ? plugin.jobs().getJobLevel(uuid, "sorcerer") : 0;
        if (!staffSpec.allowsLoop() || !com.elfr8d.chichatuminecraft.economy.JobManager.sorcererAllowsLoop(sorcLvl)) {
            p.sendMessage(TextUtil.msg("<#F87171>✖ El Modo Bucle requiere Hechicero Nv.8 y un báculo compatible (Muki/Amaru)."));
            return false;
        }
        int intervalTicks = Math.max(10, program.loopIntervalTicks() > 0 ? program.loopIntervalTicks() : 20);
        long expiresAt = System.currentTimeMillis() + (SorceryMath.MAX_LOOP_DURATION_TICKS * 50L);
        boolean harmful = program.hasHarmfulAction();
        String staffId = staffSpec.id();

        BukkitTask task = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            if (!p.isOnline() || p.isDead() || System.currentTimeMillis() >= expiresAt) {
                stopLoop(uuid, true);
                return;
            }
            if (harmful && plugin.wg() != null && plugin.wg().isPvpDenied(p.getLocation())) {
                stopLoop(uuid, true);
                return;
            }
            String heldId = com.elfr8d.chichatuminecraft.util.ItemUtil.getCustomId(p.getInventory().getItemInMainHand());
            if (!staffId.equals(heldId)) {
                stopLoop(uuid, true);
                return;
            }
            boolean ok = castInternal(p, program, staffSpec, SorceryMetadata.readStaffEssences(p.getInventory().getItemInMainHand()), true, null, null, staffId);
            if (!ok) {
                stopLoop(uuid, false);
            }
        }, 0L, intervalTicks);

        activeLoops.put(uuid, new LoopHandle(task, expiresAt, staffId, harmful));
        p.sendActionBar(TextUtil.mm("<#E879F9>∞ Modo Bucle ACTIVO <#94A3B8>(máx. 15s · Shift+Izq para detener)"));
        p.playSound(p.getLocation(), Sound.BLOCK_BEACON_ACTIVATE, SoundCategory.PLAYERS, 0.7f, 1.5f);
        return true;
    }

    public boolean cast(Player p, SpellProgram program, SorceryMath.StaffSpec staffSpec) {
        return castInternal(p, program, staffSpec, List.of(), false, null, null, staffSpec != null ? staffSpec.id() : "scroll");
    }

    public boolean cast(Player p, SpellProgram program, SorceryMath.StaffSpec staffSpec,
                        List<SorceryMetadata.SocketedEssence> staffEssences) {
        return castInternal(p, program, staffSpec, staffEssences, false, null, null, staffSpec != null ? staffSpec.id() : "scroll");
    }

    public boolean cast(Player p, SpellProgram program, SorceryMath.StaffSpec staffSpec,
                        List<SorceryMetadata.SocketedEssence> staffEssences, String wandUid) {
        return castInternal(p, program, staffSpec, staffEssences, false, null, null,
            (wandUid == null || wandUid.isBlank()) ? (staffSpec != null ? staffSpec.id() : "scroll") : wandUid);
    }

    public boolean castImbued(Player p, SpellProgram program, LivingEntity presetTarget, Location presetLoc) {
        if (p == null || program == null || program.mode() != SpellMode.IMBUE_TRIGGER || program.imbueTrigger() == null) {
            return false;
        }
        String cdKey = p.getUniqueId() + ":imbue:" + program.imbueTrigger().name();
        long now = System.currentTimeMillis();
        if (pvpCcImmunityMs.getOrDefault(cdKey, 0L) > now) {
            return false;
        }
        long cdMs = Math.min(30_000L, program.imbueTrigger().baseCooldownMs() + Math.max(0, program.maxTier() - 1) * 4_000L);
        pvpCcImmunityMs.put(cdKey, now + cdMs);
        return castInternal(p, program, null, List.of(), true, presetTarget, presetLoc, "imbue");
    }

    private boolean castInternal(Player p, SpellProgram program, SorceryMath.StaffSpec staffSpec,
                                 List<SorceryMetadata.SocketedEssence> staffEssences,
                                 boolean fromLoopOrImbue, LivingEntity presetTarget, Location presetLoc,
                                 String wandUid) {
        if (p == null || program == null || !p.isOnline() || p.isDead()) return false;
        UUID uuid = p.getUniqueId();
        long now = System.currentTimeMillis();
        String sourceKey = staffSpec != null ? ("wand:" + wandUid) : (wandUid != null ? wandUid : "scroll");
        String cdKey = uuid + ":" + sourceKey;
        SorceryMath.SpellCooldownCategory cdCat = program.cooldownCategory();
        boolean isOffensiveOrControl = cdCat != SorceryMath.SpellCooldownCategory.UTILITY;

        Long overUntil = overloadUntilMs.get(uuid);
        if (overUntil != null && now < overUntil) {
            if (!fromLoopOrImbue) p.sendActionBar(TextUtil.mm("<#F87171>⚡ Sobrecarga arcana... espera un instante."));
            return false;
        }
        if (!fromLoopOrImbue) {
            if (isOffensiveOrControl) {
                Long gcdUntil = offensiveGcdUntilMs.get(uuid);
                if (gcdUntil != null && now < gcdUntil) {
                    return false;
                }
            }
            Long cdUntil = cooldownUntilMs.get(cdKey);
            if (cdUntil != null && now < cdUntil) {
                double rem = (cdUntil - now) / 1000.0;
                p.sendActionBar(TextUtil.mm("<#FACC15>⏳ Varita en enfriamiento: " + String.format("%.1fs", rem)));
                return false;
            }
        }

        if (program.hasHarmfulAction() && plugin.wg() != null && plugin.wg().isPvpDenied(p.getLocation())) {
            if (!fromLoopOrImbue) p.sendActionBar(TextUtil.mm("<#F87171>🛡 Magia ofensiva bloqueada en zona segura."));
            return false;
        }

        int switchStacks = 0;
        if (!fromLoopOrImbue && staffSpec != null && isOffensiveOrControl) {
            WandSwitchState prev = lastWandCast.get(uuid);
            if (prev != null && (now - prev.lastCastMs()) <= SorceryMath.WAND_SWITCH_WINDOW_MS) {
                if (!prev.wandUid().equals(sourceKey)) {
                    switchStacks = Math.min(SorceryMath.MAX_WAND_SWITCH_STACKS, prev.switchStacks() + 1);
                } else {
                    switchStacks = prev.switchStacks();
                }
            }
            lastWandCast.put(uuid, new WandSwitchState(sourceKey, now, switchStacks));
        }
        double manaSwitchMult = SorceryMath.computeWandSwitchManaMultiplier(switchStacks);
        if (switchStacks > 0 && !fromLoopOrImbue) {
            int pct = (int) Math.round((manaSwitchMult - 1.0) * 100.0);
            p.sendActionBar(TextUtil.mm("<#F59E0B>⚡ Cambio rápido de varita: +" + pct + "% maná"));
        }

        int opsLimit = program.mode() == SpellMode.IMBUE_TRIGGER
            ? 24
            : (staffSpec != null ? staffSpec.opsLimit() : Math.min(SorceryMath.ABSOLUTE_OPS_LIMIT, Math.max(16, program.estimatedOps())));
        int regs = staffSpec != null ? staffSpec.maxRegisters() : 3;
        SorceryCompiler.CompileLimits lim = new SorceryCompiler.CompileLimits(
            24,
            opsLimit,
            regs,
            staffSpec == null || staffSpec.allowsLoop(),
            true,
            staffSpec != null ? staffSpec.powerBonus() : 0.0,
            staffSpec != null ? staffSpec.costReduction() : 0.0
        );
        SorceryCompiler.CompileResult compiled = SorceryCompiler.compile(
            program.instructions(), program.mode(), program.loopIntervalTicks(), program.imbueTrigger(), lim
        );
        if (!compiled.ok()) {
            if (!fromLoopOrImbue) p.sendMessage(TextUtil.msg("<#F87171>✖ Error de compilación: " + compiled.errorMessage()));
            return false;
        }

        boolean debug = repository != null && repository.isDebugEnabled(uuid);
        ActiveCastState cast = new ActiveCastState(uuid, program, staffSpec, staffEssences, opsLimit, debug, manaSwitchMult);
        ThreadCtx ctx = new ThreadCtx();
        ctx.pos = presetLoc != null ? presetLoc.clone() : p.getEyeLocation().clone();
        ctx.dir = p.getEyeLocation().getDirection().normalize();
        ctx.target = presetTarget != null ? presetTarget : p;

        // Círculo mágico signature bajo el jugador o frontal
        boolean frontal = program.circleSignature().frontalDefault();
        int circleDuration = fromLoopOrImbue ? Math.max(16, program.loopIntervalTicks() + 6) : Math.max(24, program.maxTier() * 14);
        Location circleOrigin = presetLoc != null ? presetLoc : (frontal ? p.getEyeLocation() : p.getLocation());
        renderer.spawnCircle(p, circleOrigin, ctx.dir, program.circleSignature(), frontal, 0.0, circleDuration);
        p.getWorld().playSound(p.getLocation(), Sound.ENTITY_ILLUSIONER_CAST_SPELL, SoundCategory.PLAYERS, 0.65f, 1.0f + program.maxTier() * 0.08f);

        int overflowLvl = plugin.botanyConsume() != null ? plugin.botanyConsume().getManaOverflowLevel(uuid) : 0;
        long cdMs = fromLoopOrImbue ? 0L
            : SorceryMath.computeCategoryCooldownMs(program.estimatedOps(), program.maxTier(), 0, overflowLvl, cdCat, program.hasTeleportAction());
        if (!fromLoopOrImbue) {
            cooldownUntilMs.put(cdKey, now + cdMs);
            if (isOffensiveOrControl) {
                offensiveGcdUntilMs.put(uuid, now + SorceryMath.OFFENSIVE_GCD_MS);
            }
        }

        // Telegraph automático para hechizos muy pesados sin ESPERAR explícito
        if (!fromLoopOrImbue && SorceryMath.requiresTelegraph(program.estimatedPveDamage()) && !program.hasExplicitLongWait()) {
            int delay = SorceryMath.telegraphTicks(program.maxTier());
            p.sendActionBar(TextUtil.mm("<#F97316>✦ Canalizando hechizo pesado (" + String.format("%.1fs", delay / 20.0) + ")..."));
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (p.isOnline() && !p.isDead()) {
                    executeBlock(p, cast, ctx, compiled.ast(), 0, () -> finishDebugIfNeeded(p, cast));
                }
            }, delay);
        } else {
            executeBlock(p, cast, ctx, compiled.ast(), 0, () -> finishDebugIfNeeded(p, cast));
        }

        if (repository != null && !fromLoopOrImbue) {
            repository.recordCast(uuid);
        }
        return true;
    }

    private void executeBlock(
        Player caster,
        ActiveCastState cast,
        ThreadCtx ctx,
        List<SpellAstNode> nodes,
        int startIdx,
        Runnable onDone
    ) {
        for (int i = startIdx; i < nodes.size(); i++) {
            if (cast.aborted || !caster.isOnline() || caster.isDead()) {
                if (onDone != null) onDone.run();
                return;
            }
            if (cast.opsUsed >= cast.opsLimit) {
                cast.aborted = true;
                if (cast.debugMode) {
                    cast.trace.add("STOP(opsLimit=" + cast.opsLimit + ")");
                    spawnDebugMarker(caster, ctx.pos, 0xEF4444);
                }
                caster.sendActionBar(TextUtil.mm("<#FACC15>⚠ Límite de operaciones alcanzado (" + cast.opsLimit + ")."));
                if (onDone != null) onDone.run();
                return;
            }

            SpellAstNode node = nodes.get(i);
            RuneInstruction r = node.instruction();

            // Cobro paso a paso en tiempo de ejecución (ejecución parcial por maná)
            double reduction = cast.staffCostReduction + cast.essenceCostReductionFor(r.type()) + (ctx.effRemaining > 0 ? ctx.effBonus : 0.0);
            double stepMana = Math.round(SorceryMath.computeStepManaCost(r.type().baseMana(), r.tier(), reduction) * cast.manaSwitchMult * 10.0) / 10.0;
            if (stepMana > 0.0 && !plugin.mana().consumeMana(caster.getUniqueId(), stepMana)) {
                handleManaDepletion(caster, cast, ctx, node, stepMana);
                if (onDone != null) onDone.run();
                return;
            }
            cast.totalManaSpent += stepMana;
            cast.opsUsed += r.type().ops();
            if (ctx.effRemaining > 0 && r.type() != RuneType.EFICIENCIA) {
                ctx.effRemaining--;
            }

            // Pausa asíncrona (ESPERAR)
            if (r.type() == RuneType.ESPERAR) {
                double sec = SorceryCompiler.parseDoubleSafe(r.param1(), 0.4, 0.1, 3.0);
                int waitTicks = Math.max(2, (int) Math.round(sec * 20.0));
                if (cast.debugMode) {
                    cast.trace.add("#" + (node.slotIndex() + 1) + " esperar(" + sec + "s)");
                }
                int nextIdx = i + 1;
                Bukkit.getScheduler().runTaskLater(plugin, () ->
                    executeBlock(caster, cast, ctx, nodes, nextIdx, onDone), waitTicks);
                return;
            }

            // Nodos compuestos
            switch (node) {
                case SpellAstNode.IfNode iff -> {
                    boolean cond = evaluateCondition(caster, ctx, iff.condition());
                    if (cast.debugMode) {
                        cast.trace.add("#" + (iff.slotIndex() + 1) + " SI(" + iff.condition().name().toLowerCase(Locale.ROOT) + ")=" + cond);
                        spawnDebugMarker(caster, ctx.pos, 0xFACC15);
                    }
                    List<SpellAstNode> branch = cond ? iff.thenBranch() : iff.elseBranch();
                    if (!branch.isEmpty()) {
                        int nextIdx = i + 1;
                        executeBlock(caster, cast, ctx, branch, 0, () ->
                            executeBlock(caster, cast, ctx, nodes, nextIdx, onDone));
                        return;
                    }
                }
                case SpellAstNode.RepeatNode rep -> {
                    int count = Math.max(1, Math.min(8, rep.count()));
                    if (!rep.body().isEmpty()) {
                        int nextIdx = i + 1;
                        runRepeat(caster, cast, ctx, rep.body(), count, 0, () ->
                            executeBlock(caster, cast, ctx, nodes, nextIdx, onDone));
                        return;
                    }
                }
                case SpellAstNode.ForEachNode fe -> {
                    int limit = Math.min(fe.maxEntities(), ctx.targets.size());
                    if (limit > 0 && !fe.body().isEmpty()) {
                        List<LivingEntity> snapshot = new ArrayList<>(ctx.targets.subList(0, limit));
                        int nextIdx = i + 1;
                        runForEach(caster, cast, ctx, fe.body(), snapshot, 0, () ->
                            executeBlock(caster, cast, ctx, nodes, nextIdx, onDone));
                        return;
                    }
                }
                case SpellAstNode.OnHitNode ignored -> {
                    // Ya fue consumido por el PROYECTIL anterior
                }
                case SpellAstNode.SimpleNode s -> {
                    SpellAstNode.OnHitNode attachedOnHit = null;
                    if (s.instruction().type() == RuneType.PROYECTIL && i + 1 < nodes.size()
                        && nodes.get(i + 1) instanceof SpellAstNode.OnHitNode oh) {
                        attachedOnHit = oh;
                        i++; // saltar nodo AL_IMPACTAR asociado
                    }
                    executeSimple(caster, cast, ctx, s, attachedOnHit);
                }
            }
        }
        if (onDone != null) onDone.run();
    }

    private void runRepeat(
        Player caster,
        ActiveCastState cast,
        ThreadCtx ctx,
        List<SpellAstNode> body,
        int total,
        int idx,
        Runnable afterAll
    ) {
        if (idx >= total || cast.aborted || !caster.isOnline() || caster.isDead()) {
            afterAll.run();
            return;
        }
        executeBlock(caster, cast, ctx, body, 0, () ->
            runRepeat(caster, cast, ctx, body, total, idx + 1, afterAll));
    }

    private void runForEach(
        Player caster,
        ActiveCastState cast,
        ThreadCtx ctx,
        List<SpellAstNode> body,
        List<LivingEntity> snapshot,
        int idx,
        Runnable afterAll
    ) {
        if (idx >= snapshot.size() || cast.aborted || !caster.isOnline() || caster.isDead()) {
            afterAll.run();
            return;
        }
        LivingEntity le = snapshot.get(idx);
        if (le != null && le.isValid() && !le.isDead()) {
            ctx.target = le;
            ctx.pos = le.getLocation().add(0, le.getHeight() * 0.5, 0);
            executeBlock(caster, cast, ctx, body, 0, () ->
                runForEach(caster, cast, ctx, body, snapshot, idx + 1, afterAll));
        } else {
            runForEach(caster, cast, ctx, body, snapshot, idx + 1, afterAll);
        }
    }

    private void executeSimple(
        Player caster,
        ActiveCastState cast,
        ThreadCtx ctx,
        SpellAstNode.SimpleNode node,
        SpellAstNode.OnHitNode onHit
    ) {
        RuneInstruction r = node.instruction();
        RuneType t = r.type();
        int stepNum = node.slotIndex() + 1;

        switch (t) {
            case YO -> {
                ctx.pos = caster.getEyeLocation().clone();
                ctx.dir = caster.getEyeLocation().getDirection().normalize();
                ctx.target = caster;
                if (cast.debugMode) tracePos(caster, cast, ctx, "#" + stepNum + " yo");
            }
            case MIRAR -> {
                double range = SorceryCompiler.parseDoubleSafe(r.param1(), 14.0, 4.0, 30.0);
                int copies = Math.max(1, ctx.nextMulticast);
                ctx.nextMulticast = 1;
                Vector baseDir = ctx.dir.clone();
                for (int c = 0; c < copies; c++) {
                    Vector rayDir = copies == 1 ? baseDir : rotateYaw(baseDir, (c - (copies - 1) / 2.0) * 10.0);
                    performRaycast(caster, ctx, rayDir, range);
                }
                if (cast.debugMode) tracePos(caster, cast, ctx, "#" + stepNum + " mirar→" + fmtLoc(ctx.pos));
            }
            case MOVER_POS -> {
                double dist = SorceryCompiler.parseDoubleSafe(r.param2(), 4.0, 1.0, 20.0);
                Vector offset = switch (r.param1().toLowerCase(Locale.ROOT)) {
                    case "arriba" -> new Vector(0, dist, 0);
                    case "abajo" -> new Vector(0, -dist, 0);
                    case "atras" -> ctx.dir.clone().multiply(-dist);
                    case "izq" -> new Vector(ctx.dir.getZ(), 0, -ctx.dir.getX()).normalize().multiply(dist);
                    case "der" -> new Vector(-ctx.dir.getZ(), 0, ctx.dir.getX()).normalize().multiply(dist);
                    default -> ctx.dir.clone().multiply(dist);
                };
                ctx.pos.add(offset);
                if (cast.debugMode) tracePos(caster, cast, ctx, "#" + stepNum + " mover→" + fmtLoc(ctx.pos));
            }
            case ROTAR_DIR -> {
                double angle = SorceryCompiler.parseDoubleSafe(r.param2().replace("+", ""), 45.0, -180.0, 180.0);
                if ("pitch".equalsIgnoreCase(r.param1())) {
                    Location tmp = ctx.pos.clone();
                    tmp.setDirection(ctx.dir);
                    tmp.setPitch((float) Math.max(-89, Math.min(89, tmp.getPitch() + angle)));
                    ctx.dir = tmp.getDirection().normalize();
                } else {
                    ctx.dir = rotateYaw(ctx.dir, angle);
                }
            }
            case APUNTAR_A -> {
                Location goal = "YO".equalsIgnoreCase(r.param1())
                    ? caster.getEyeLocation()
                    : resolveMemPos(getMem(ctx, r.param1()));
                if (goal != null && goal.getWorld() != null && goal.getWorld().equals(ctx.pos.getWorld())) {
                    Vector delta = goal.toVector().subtract(ctx.pos.toVector());
                    if (delta.lengthSquared() > 1e-4) {
                        ctx.dir = delta.normalize();
                    }
                }
            }
            case BUSCAR_ENTIDADES -> {
                double rad = SorceryMath.computeScaledRadius(SorceryCompiler.parseDoubleSafe(r.param1(), 5.0, 1.5, 7.5), r.tier());
                String filter = r.param2().toLowerCase(Locale.ROOT);
                ctx.targets.clear();
                if (ctx.pos.getWorld() != null) {
                    for (Entity e : ctx.pos.getWorld().getNearbyEntities(ctx.pos, rad, rad, rad)) {
                        if (!(e instanceof LivingEntity le) || le.isDead()) continue;
                        if (ctx.targets.size() >= SorceryMath.ABSOLUTE_MAX_TARGETS) break;
                        boolean match = switch (filter) {
                            case "aliados" -> le.equals(caster) || (le instanceof Player pl && isAlly(caster, pl));
                            case "jugadores" -> le instanceof Player && !le.equals(caster);
                            case "todos" -> !le.equals(caster);
                            default -> !le.equals(caster) && !(le instanceof Player pl && isAlly(caster, pl));
                        };
                        if (match) ctx.targets.add(le);
                    }
                }
                if (cast.debugMode) {
                    cast.trace.add("#" + stepNum + " buscar(" + ctx.targets.size() + ")");
                }
            }
            case GUARDAR_MEM -> {
                MemorySlot ms = new MemorySlot();
                ms.pos = ctx.pos.clone();
                ms.dir = ctx.dir.clone();
                ms.entityId = ctx.target != null ? ctx.target.getUniqueId() : null;
                setMem(ctx, r.param1(), ms);
            }
            case CARGAR_MEM -> {
                MemorySlot ms = getMem(ctx, r.param1());
                if (ms != null) {
                    if (ms.pos != null) ctx.pos = ms.pos.clone();
                    if (ms.dir != null) ctx.dir = ms.dir.clone();
                    if (ms.entityId != null) {
                        Entity found = Bukkit.getEntity(ms.entityId);
                        if (found instanceof LivingEntity le) ctx.target = le;
                    }
                    if (cast.debugMode) spawnDebugMarker(caster, ctx.pos, 0xFACC15);
                }
            }
            case PROYECTIL -> {
                int copies = Math.max(1, ctx.nextMulticast);
                ctx.nextMulticast = 1;
                double speed = switch (r.param1().toLowerCase(Locale.ROOT)) {
                    case "rapido" -> 1.65;
                    case "pesado" -> 0.80;
                    default -> 1.20;
                };
                boolean gravity = "gravedad".equalsIgnoreCase(r.param2());
                boolean homing = "homing".equalsIgnoreCase(r.param2());
                for (int c = 0; c < copies; c++) {
                    if (cast.projectilesSpawned >= SorceryMath.ABSOLUTE_MAX_PROJECTILES) break;
                    Vector pDir = copies == 1 ? ctx.dir.clone() : rotateYaw(ctx.dir, (c - (copies - 1) / 2.0) * 14.0);
                    Location spawnLoc = ctx.pos.clone();
                    ThreadCtx pCtx = ctx.copyForSubBlock(spawnLoc, pDir, null, ctx.depth + 1);
                    projectiles.add(new ActiveProjectile(cast, pCtx, spawnLoc, pDir.multiply(speed), speed, gravity, homing, r.tier(), onHit, 60));
                    cast.projectilesSpawned++;
                }
                caster.getWorld().playSound(ctx.pos, Sound.ENTITY_BLAZE_SHOOT, SoundCategory.PLAYERS, 0.7f, 1.3f);
            }
            case SELLO_VISUAL -> {
                double rad = SorceryCompiler.parseDoubleSafe(r.param1(), 3.0, 1.0, 5.5);
                String[] p2 = r.param2().split(":");
                int durTicks = (int) Math.round(SorceryCompiler.parseDoubleSafe(p2[0], 2.0, 0.5, 6.0) * 20.0);
                boolean frontal = p2.length > 1 && "frontal".equalsIgnoreCase(p2[1]);
                renderer.spawnCircle(caster, ctx.pos, ctx.dir, cast.program.circleSignature(), frontal, rad, durTicks);
            }
            case DANO_FUEGO, DANO_HIELO, DANO_AGUA, DANO_RAYO, DANO_ARCANO -> {
                LivingEntity victim = resolveOffensiveTarget(caster, ctx);
                if (victim != null) {
                    applyRuneDamage(caster, cast, victim, t, r.tier(), r.type().basePveDamage(), true);
                    if (cast.debugMode) {
                        cast.trace.add("#" + stepNum + " " + t.name().toLowerCase(Locale.ROOT) + "→" + victim.getName());
                    }
                }
            }
            case TAJO_ARCANO -> launchSpellswordSlash(caster, cast, ctx, r.param1(),
                SorceryCompiler.parseDoubleSafe(r.param2(), 7.0, 4.0, 10.0), r.tier());
            case EXPLOSION -> {
                double rad = SorceryMath.computeScaledRadius(SorceryCompiler.parseDoubleSafe(r.param1(), 3.5, 1.5, 7.5), r.tier());
                triggerExplosion(caster, cast, ctx.pos, rad, r.param2(), r.tier());
            }
            case IMPULSAR -> {
                LivingEntity target = ctx.target != null ? ctx.target : caster;
                if (!target.equals(caster) && !canAffectEntity(caster, target)) return;
                double force = SorceryMath.computeScaledImpulse(SorceryCompiler.parseDoubleSafe(r.param2(), 0.9, 0.1, 1.8), r.tier());
                Vector push = switch (r.param1().toLowerCase(Locale.ROOT)) {
                    case "arriba" -> new Vector(0, force * 0.72, 0);
                    case "abajo" -> new Vector(0, -force * 0.85, 0);
                    case "hacia_pos" -> ctx.pos.toVector().subtract(target.getLocation().toVector()).normalize().multiply(force);
                    case "desde_pos" -> target.getLocation().toVector().subtract(ctx.pos.toVector()).normalize().multiply(force).setY(0.35);
                    default -> ctx.dir.clone().multiply(force);
                };
                if (!Double.isFinite(push.getX()) || !Double.isFinite(push.getY()) || !Double.isFinite(push.getZ())) return;
                target.setVelocity(push);
            }
            case ESTADO -> {
                LivingEntity target = resolveOffensiveTarget(caster, ctx);
                if (target != null) {
                    applyStatus(caster, target, r.param1(), SorceryCompiler.parseDoubleSafe(r.param2(), 2.0, 0.5, 4.0), r.tier());
                }
            }
            case APOYO -> applySupport(caster, ctx.target != null ? ctx.target : caster, r.param1(), r.tier());
            case TELETRANSPORTAR -> {
                LivingEntity subject = "target".equalsIgnoreCase(r.param1()) && ctx.target != null ? ctx.target : caster;
                safeTeleport(caster, subject, ctx.pos);
            }
            case BLOQUE_TEMPORAL -> placeTempBlock(caster, ctx.pos, r.param1(), SorceryCompiler.parseDoubleSafe(r.param2(), 6.0, 2.0, 12.0));
            case ALTERAR_BLOQUE -> alterBlock(caster, ctx.pos, r.param1(), r.tier(), cast.program.imbueTrigger() == SpellMode.ImbueTrigger.ON_MINE);
            case MULTICAST -> ctx.nextMulticast = SorceryCompiler.parseIntSafe(r.param1(), 2, 2, 3);
            case EFICIENCIA -> {
                ctx.effBonus = SorceryCompiler.parseDoubleSafe(r.param1(), 0.10, 0.05, 0.25);
                ctx.effRemaining = 2;
            }
            default -> {}
        }
    }

    private void tickVm() {
        long now = System.currentTimeMillis();

        // Restauración de bloques temporales expirados
        var bIt = tempBlocks.entrySet().iterator();
        while (bIt.hasNext()) {
            TempBlockRestore tb = bIt.next().getValue();
            if (now >= tb.expiresAtMs) {
                World w = Bukkit.getWorld(tb.key.world);
                if (w != null) {
                    w.getBlockAt(tb.key.x, tb.key.y, tb.key.z).setBlockData(tb.previousData, false);
                }
                bIt.remove();
            }
        }

        // Proyectiles activos
        var pIt = projectiles.iterator();
        while (pIt.hasNext()) {
            ActiveProjectile pr = pIt.next();
            Player caster = Bukkit.getPlayer(pr.cast.casterUuid);
            if (caster == null || !caster.isOnline() || pr.cast.aborted || pr.lifeTicks <= 0 || pr.loc.getWorld() == null) {
                pIt.remove();
                continue;
            }
            if (pr.gravity) {
                pr.vel.setY(pr.vel.getY() - 0.045);
            }
            if (pr.homing) {
                LivingEntity nearest = findNearestEnemy(caster, pr.loc, 7.0);
                if (nearest != null) {
                    Vector desired = nearest.getEyeLocation().toVector().subtract(pr.loc.toVector()).normalize().multiply(pr.speed);
                    pr.vel.multiply(0.75).add(desired.multiply(0.25)).normalize().multiply(pr.speed);
                }
            }
            Location prev = pr.loc.clone();
            pr.loc.add(pr.vel);
            pr.lifeTicks--;

            int colorRgb = pr.cast.program.circleSignature().layers().isEmpty()
                ? 0x60A5FA
                : pr.cast.program.circleSignature().layers().get(0).rgb();
            Particle.DustOptions dust = new Particle.DustOptions(Color.fromRGB(colorRgb & 0xFFFFFF), 1.15f);
            pr.loc.getWorld().spawnParticle(Particle.DUST, pr.loc, 2, 0.08, 0.08, 0.08, 0.0, dust);

            // Colisión con bloque sólido
            if (pr.loc.getBlock().getType().isSolid()) {
                fireOnHit(caster, pr, prev, null);
                pIt.remove();
                continue;
            }

            // Colisión con entidad
            LivingEntity hit = null;
            for (Entity e : pr.loc.getWorld().getNearbyEntities(pr.loc, 0.9, 0.9, 0.9)) {
                if (e instanceof LivingEntity le && !le.equals(caster) && !le.isDead() && canAffectEntity(caster, le)) {
                    hit = le;
                    break;
                }
            }
            if (hit != null) {
                fireOnHit(caster, pr, pr.loc, hit);
                pIt.remove();
            }
        }
    }

    private void fireOnHit(Player caster, ActiveProjectile pr, Location hitLoc, LivingEntity hitEntity) {
        if (pr.onHit == null) {
            if (hitEntity != null) {
                applyRuneDamage(caster, pr.cast, hitEntity, RuneType.DANO_ARCANO, pr.tier, 6.0);
            }
            return;
        }
        if (pr.ctx.depth > SorceryMath.ABSOLUTE_MAX_DEPTH) {
            return;
        }
        renderer.spawnCircle(caster, hitLoc, pr.vel.clone().normalize(), pr.cast.program.circleSignature(), false, 0.0, 22);
        ThreadCtx sub = pr.ctx.copyForSubBlock(hitLoc, pr.vel.clone().normalize(), hitEntity, pr.ctx.depth + 1);
        executeBlock(caster, pr.cast, sub, pr.onHit.body(), 0, () -> finishDebugIfNeeded(caster, pr.cast));
    }

    private void handleManaDepletion(Player caster, ActiveCastState cast, ThreadCtx ctx, SpellAstNode node, double needed) {
        double cur = plugin.mana().getMana(caster.getUniqueId());
        double deficit = Math.max(0.0, needed - cur);
        plugin.mana().drainToZero(caster.getUniqueId());
        cast.aborted = true;

        Location loc = ctx.pos.getWorld() != null ? ctx.pos : caster.getLocation().add(0, 1.0, 0);
        loc.getWorld().spawnParticle(Particle.LARGE_SMOKE, loc, 10, 0.35, 0.35, 0.35, 0.03);
        loc.getWorld().spawnParticle(Particle.ELECTRIC_SPARK, loc, 8, 0.3, 0.3, 0.3, 0.08);
        loc.getWorld().playSound(loc, Sound.ENTITY_FIREWORK_ROCKET_BLAST, SoundCategory.PLAYERS, 0.8f, 0.55f);

        String msg = "⚡ Maná agotado en paso #" + (node.slotIndex() + 1) + " (" + node.instruction().type().displayName()
            + "): necesitabas " + String.format("%.1f", needed) + ", tenías " + String.format("%.1f", cur) + ".";
        caster.sendMessage(TextUtil.msg("<#F97316>" + msg));
        if (cast.debugMode) {
            cast.trace.add("ABORT_MANA(#" + (node.slotIndex() + 1) + ")");
            spawnDebugMarker(caster, loc, 0xEF4444);
        }
        if (SorceryMath.triggersOverload(deficit)) {
            caster.addPotionEffect(new PotionEffect(PotionEffectType.NAUSEA, 40, 0, false, false, true));
            overloadUntilMs.put(caster.getUniqueId(), System.currentTimeMillis() + 1_500L);
            caster.sendActionBar(TextUtil.mm("<#EF4444>⚡ ¡Sobrecarga Arcana!"));
        }
    }

    private void applyRuneDamage(Player caster, ActiveCastState cast, LivingEntity victim, RuneType type, int tier, double baseDmg) {
        applyRuneDamage(caster, cast, victim, type, tier, baseDmg, true);
    }

    private void applyRuneDamage(Player caster, ActiveCastState cast, LivingEntity victim, RuneType type, int tier,
                                 double baseDmg, boolean allowSynergy) {
        if (!canAffectEntity(caster, victim)) return;
        UUID vId = victim.getUniqueId();
        long now = System.currentTimeMillis();
        int hitIdx = cast.hitCounts.getOrDefault(vId, 0);
        double alreadyPve = cast.pveDealt.getOrDefault(vId, 0.0);
        double pveDmg = SorceryMath.computePveDamage(baseDmg, tier, cast.staffPowerBonus, cast.essenceDamageBonusFor(type), 0.0, hitIdx, alreadyPve);
        if (pveDmg <= 0.0) return;

        if (allowSynergy) {
            SorcerySynergyMath.ElementTag tag = SorcerySynergyMath.tagForRune(type, "", "");
            if (tag != null) {
                double synMult = evaluateSynergy(caster, cast, victim, tag, pveDmg, tier);
                if (synMult > 1.0) {
                    pveDmg = Math.min(SorceryMath.MAX_PVE_DAMAGE_PER_CAST_PER_TARGET - alreadyPve,
                        Math.round(pveDmg * synMult * 100.0) / 100.0);
                }
            }
        }
        if (pveDmg <= 0.0) return;

        double dmgToApply = pveDmg;
        if (victim instanceof Player victimPlayer) {
            if (plugin.duels() != null && !plugin.duels().canEngageInCombat(caster, victimPlayer)) {
                return;
            }
            int attackerRank = plugin.db().getPlayerProfile(caster.getUniqueId()).rankLevel();
            int victimRank = plugin.db().getPlayerProfile(victimPlayer.getUniqueId()).rankLevel();
            boolean unrestricted = plugin.duels() != null && plugin.duels().isUnrestrictedPvp(caster, victimPlayer);
            double trimRes = plugin.armorSets() != null ? plugin.armorSets().getTrimMagicResistance(vId) : 0.0;
            double elemRes = 0.0;
            SorceryElement armEl = SorcerySynergyMath.armorElementForRune(type);
            if (armEl != null) {
                for (ItemStack armor : victimPlayer.getInventory().getArmorContents()) {
                    if (SorceryMetadata.readImbueElement(armor) == armEl) {
                        elemRes += SorceryElement.armorResistanceRatio(SorceryMetadata.readImbueElementTier(armor));
                    }
                }
                elemRes = Math.min(SorceryElement.MAX_ARMOR_ELEMENT_RESISTANCE, elemRes);
            }
            double corrosion = arcaneCorrosionUntilMs.getOrDefault(vId, 0L) > now
                ? SorcerySynergyMath.CORROSION_RESIST_PENALTY : 0.0;

            dmgToApply = SorceryMath.computeBalancedPvpDamage(
                pveDmg, 0.0, attackerRank, victimRank, unrestricted, trimRes, elemRes, corrosion
            );
            if (dmgToApply > 0.0) {
                if (plugin.pvpAbuse() != null) {
                    plugin.pvpAbuse().recordPvpAttack(caster.getUniqueId(), vId);
                }
                if (plugin.clandestine() != null) {
                    plugin.clandestine().recordAlertDamage(vId, caster.getUniqueId(), dmgToApply);
                }
            }
        }
        if (dmgToApply <= 0.0) return;

        cast.hitCounts.put(vId, hitIdx + 1);
        cast.pveDealt.put(vId, alreadyPve + pveDmg);

        double beforeHp = victim.getHealth();
        victim.damage(dmgToApply, caster);

        Location vLoc = victim.getLocation().add(0, victim.getHeight() * 0.6, 0);
        switch (type) {
            case DANO_FUEGO -> {
                victim.setFireTicks(Math.max(victim.getFireTicks(), 40));
                vLoc.getWorld().spawnParticle(Particle.FLAME, vLoc, 10, 0.25, 0.35, 0.25, 0.03);
            }
            case DANO_HIELO -> {
                victim.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 30, 1));
                vLoc.getWorld().spawnParticle(Particle.SNOWFLAKE, vLoc, 10, 0.3, 0.3, 0.3, 0.02);
            }
            case DANO_AGUA -> {
                victim.setFireTicks(0);
                vLoc.getWorld().spawnParticle(Particle.SPLASH, vLoc, 14, 0.35, 0.35, 0.35, 0.08);
                vLoc.getWorld().spawnParticle(Particle.BUBBLE_POP, vLoc, 6, 0.25, 0.25, 0.25, 0.03);
                vLoc.getWorld().playSound(vLoc, Sound.ENTITY_PLAYER_SPLASH, SoundCategory.PLAYERS, 0.55f, 1.2f);
            }
            case DANO_RAYO -> {
                vLoc.getWorld().strikeLightningEffect(victim.getLocation());
                vLoc.getWorld().spawnParticle(Particle.ELECTRIC_SPARK, vLoc, 12, 0.3, 0.3, 0.3, 0.05);
            }
            case TAJO_ARCANO -> {
                vLoc.getWorld().spawnParticle(Particle.SWEEP_ATTACK, vLoc, 1, 0.1, 0.1, 0.1, 0.0);
                vLoc.getWorld().spawnParticle(Particle.CRIT, vLoc, 8, 0.3, 0.3, 0.3, 0.05);
            }
            default -> vLoc.getWorld().spawnParticle(Particle.WITCH, vLoc, 10, 0.3, 0.3, 0.3, 0.02);
        }

        // Progreso XP/Soles al matar con daño de la VM Rúnica
        if (beforeHp > 0.0 && (victim.isDead() || victim.getHealth() <= 0.0) && !(victim instanceof Player) && plugin.jobs() != null) {
            boolean fromSpawner = victim.getScoreboardTags().contains("ctm_spawner_mob");
            plugin.jobs().grantSorceryProgress(caster, 35.0, 4.0, fromSpawner);
        }
    }

    private double evaluateSynergy(Player caster, ActiveCastState cast, LivingEntity victim,
                                   SorcerySynergyMath.ElementTag incomingTag, double incomingDamage, int tier) {
        UUID vId = victim.getUniqueId();
        long now = System.currentTimeMillis();
        ElementalMark existing = elementalMarks.get(vId);
        SorcerySynergyMath.ElementTag prevTag = null;
        if (existing != null && existing.expiresAtMs() > now) {
            prevTag = existing.tag();
        } else if (existing != null) {
            elementalMarks.remove(vId);
        }
        if (prevTag == null && victim.isInWaterOrRain()) {
            prevTag = SorcerySynergyMath.ElementTag.WATER;
        }
        SorcerySynergyMath.ReactionType reaction = SorcerySynergyMath.resolveReaction(prevTag, incomingTag);
        if (reaction != null && now >= reactionIcdUntilMs.getOrDefault(vId, 0L)) {
            reactionIcdUntilMs.put(vId, now + SorcerySynergyMath.REACTION_ICD_MS);
            elementalMarks.remove(vId);
            Location loc = victim.getLocation().add(0, victim.getHeight() * 0.6, 0);
            World w = loc.getWorld();
            caster.sendActionBar(TextUtil.mm("<" + reaction.hexColor() + ">✦ ¡" + reaction.displayName() + "!"));
            switch (reaction) {
                case OVERLOAD -> {
                    if (w != null) {
                        w.spawnParticle(Particle.EXPLOSION, loc, 1, 0.2, 0.2, 0.2, 0.0);
                        w.playSound(loc, Sound.ENTITY_GENERIC_EXPLODE, SoundCategory.PLAYERS, 0.7f, 1.35f);
                        for (Entity e : w.getNearbyEntities(loc, reaction.aoeRadius(), reaction.aoeRadius(), reaction.aoeRadius())) {
                            if (e instanceof LivingEntity le && !le.equals(caster) && !le.equals(victim) && canAffectEntity(caster, le)) {
                                Vector push = le.getLocation().toVector().subtract(loc.toVector());
                                if (push.lengthSquared() < 0.01) push = new Vector(0, 0.4, 0.2);
                                le.setVelocity(push.normalize().multiply(0.55).setY(0.32));
                                applyRuneDamage(caster, cast, le, RuneType.DANO_FUEGO, tier, incomingDamage * 0.35, false);
                            }
                        }
                    }
                }
                case ELECTROCUTION -> {
                    if (w != null) {
                        w.spawnParticle(Particle.ELECTRIC_SPARK, loc, 18, 0.5, 0.4, 0.5, 0.08);
                        w.playSound(loc, Sound.ENTITY_LIGHTNING_BOLT_IMPACT, SoundCategory.PLAYERS, 0.45f, 1.5f);
                        int chained = 0;
                        for (Entity e : w.getNearbyEntities(loc, reaction.aoeRadius(), reaction.aoeRadius(), reaction.aoeRadius())) {
                            if (chained >= 2) break;
                            if (e instanceof LivingEntity le && !le.equals(caster) && !le.equals(victim) && canAffectEntity(caster, le)) {
                                w.spawnParticle(Particle.ELECTRIC_SPARK, le.getLocation().add(0, 1, 0), 10, 0.25, 0.35, 0.25, 0.04);
                                applyRuneDamage(caster, cast, le, RuneType.DANO_RAYO, tier, incomingDamage * 0.50, false);
                                chained++;
                            }
                        }
                    }
                }
                case VAPORIZE -> {
                    victim.setFireTicks(0);
                    if (!(victim instanceof Player)) {
                        victim.addPotionEffect(new PotionEffect(PotionEffectType.BLINDNESS, 40, 0));
                    }
                    if (w != null) {
                        w.spawnParticle(Particle.CLOUD, loc, 18, 0.5, 0.4, 0.5, 0.05);
                        w.playSound(loc, Sound.BLOCK_FIRE_EXTINGUISH, SoundCategory.PLAYERS, 0.8f, 1.2f);
                    }
                }
                case THERMAL_SHOCK -> {
                    victim.setFreezeTicks(0);
                    if (w != null) {
                        w.spawnParticle(Particle.SNOWFLAKE, loc, 14, 0.4, 0.4, 0.4, 0.06);
                        w.spawnParticle(Particle.FLAME, loc, 14, 0.4, 0.4, 0.4, 0.06);
                        w.playSound(loc, Sound.BLOCK_GLASS_BREAK, SoundCategory.PLAYERS, 0.8f, 1.15f);
                    }
                }
                case DEEP_FREEZE -> {
                    boolean pvp = victim instanceof Player;
                    double sec = Math.min(pvp ? SorceryMath.MAX_CC_SECONDS_PVP : SorceryMath.MAX_CC_SECONDS_PVE, 3.0 * 1.5);
                    int ticks = Math.max(20, (int) Math.round(sec * 20.0));
                    victim.setFreezeTicks(Math.max(victim.getFreezeTicks(), ticks + 40));
                    victim.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, ticks, 2));
                    if (w != null) {
                        w.spawnParticle(Particle.SNOWFLAKE, loc, 20, 0.45, 0.5, 0.45, 0.03);
                    }
                }
                case TOXIC_COMBUSTION -> {
                    victim.removePotionEffect(PotionEffectType.POISON);
                    if (w != null) {
                        w.spawnParticle(Particle.SNEEZE, loc, 16, 0.5, 0.4, 0.5, 0.06);
                        w.spawnParticle(Particle.FLAME, loc, 12, 0.4, 0.4, 0.4, 0.04);
                        w.playSound(loc, Sound.ENTITY_DRAGON_FIREBALL_EXPLODE, SoundCategory.PLAYERS, 0.5f, 1.3f);
                        for (Entity e : w.getNearbyEntities(loc, reaction.aoeRadius(), reaction.aoeRadius(), reaction.aoeRadius())) {
                            if (e instanceof LivingEntity le && !le.equals(caster) && !le.equals(victim) && canAffectEntity(caster, le)) {
                                applyRuneDamage(caster, cast, le, RuneType.DANO_FUEGO, tier, incomingDamage * 0.30, false);
                            }
                        }
                    }
                }
                case ARCANE_CORROSION -> {
                    arcaneCorrosionUntilMs.put(vId, now + SorcerySynergyMath.CORROSION_DURATION_MS);
                    if (w != null) {
                        w.spawnParticle(Particle.WITCH, loc, 18, 0.4, 0.45, 0.4, 0.04);
                        w.playSound(loc, Sound.BLOCK_ENCHANTMENT_TABLE_USE, SoundCategory.PLAYERS, 0.7f, 0.75f);
                    }
                }
            }
            return reaction.damageMultiplier();
        }
        elementalMarks.put(vId, new ElementalMark(incomingTag, now + SorcerySynergyMath.MARK_TTL_MS));
        return 1.0;
    }

    private void launchSpellswordSlash(Player caster, ActiveCastState cast, ThreadCtx ctx,
                                       String rawShape, double range, int tier) {
        if (caster == null || !caster.isOnline() || ctx.pos == null || ctx.pos.getWorld() == null) return;
        String shape = rawShape == null ? "horizontal" : rawShape.trim().toLowerCase(Locale.ROOT);
        double weaponDmg = readHeldWeaponAttackDamage(caster);
        double baseDmg = SorceryMath.computeSpellswordBaseDamage(weaponDmg);

        World world = ctx.pos.getWorld();
        Location origin = caster.getEyeLocation().clone().add(0, -0.25, 0);
        Vector forward = caster.getEyeLocation().getDirection().normalize();
        Vector rightRaw = forward.clone().crossProduct(new Vector(0, 1, 0));
        if (rightRaw.lengthSquared() < 1e-4) rightRaw = new Vector(1, 0, 0);
        final Vector right = rightRaw.normalize();
        final Vector up = right.clone().crossProduct(forward).normalize();

        world.playSound(origin, Sound.ENTITY_PLAYER_ATTACK_SWEEP, SoundCategory.PLAYERS, 0.9f, 0.95f + tier * 0.08f);
        world.playSound(origin, Sound.ENTITY_PHANTOM_FLAP, SoundCategory.PLAYERS, 0.65f, 1.45f);

        int totalSteps = 6;
        double stepDist = range / totalSteps;
        Set<UUID> hitEntities = new HashSet<>();
        Particle.DustOptions cyanDust = new Particle.DustOptions(Color.fromRGB(0x38BDF8), 1.35f);
        Particle.DustOptions goldDust = new Particle.DustOptions(Color.fromRGB(0xFDE047), 1.05f);

        int[] step = {0};
        BukkitTask[] taskHolder = new BukkitTask[1];
        taskHolder[0] = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            step[0]++;
            if (step[0] > totalSteps || !caster.isOnline() || caster.isDead()) {
                if (taskHolder[0] != null) taskHolder[0].cancel();
                return;
            }
            double dist = step[0] * stepDist;
            double width = 1.4 + (step[0] * 0.28);
            Location center = origin.clone().add(forward.clone().multiply(dist));

            int arcs = "cruz".equals(shape) ? 2 : 1;
            for (int a = 0; a < arcs; a++) {
                Vector axis;
                if ("diagonal".equals(shape)) {
                    axis = right.clone().multiply(0.707).add(up.clone().multiply(0.707)).normalize();
                } else if ("cruz".equals(shape)) {
                    axis = (a == 0)
                        ? right.clone().multiply(0.707).add(up.clone().multiply(0.707)).normalize()
                        : right.clone().multiply(0.707).subtract(up.clone().multiply(0.707)).normalize();
                } else {
                    axis = right;
                }
                for (int i = -4; i <= 4; i++) {
                    double frac = i / 4.0;
                    double curveBack = (frac * frac) * 0.75;
                    Location pt = center.clone()
                        .add(axis.clone().multiply(frac * width))
                        .subtract(forward.clone().multiply(curveBack));
                    world.spawnParticle(Particle.DUST, pt, 1, 0.04, 0.04, 0.04, 0.0, i % 2 == 0 ? cyanDust : goldDust);
                    if (Math.abs(i) == 0 || Math.abs(i) == 2) {
                        world.spawnParticle(Particle.CLOUD, pt, 1, 0.05, 0.05, 0.05, 0.01);
                    }
                }
            }
            world.spawnParticle(Particle.SWEEP_ATTACK, center, 1, 0.1, 0.1, 0.1, 0.0);

            for (Entity e : world.getNearbyEntities(center, width, 1.8, width)) {
                if (!(e instanceof LivingEntity le) || le.equals(caster) || le.isDead()) continue;
                if (!hitEntities.add(le.getUniqueId())) continue;
                if (!canAffectEntity(caster, le)) continue;
                applyRuneDamage(caster, cast, le, RuneType.TAJO_ARCANO, tier, baseDmg, false);
            }
        }, 0L, 1L);
    }

    private static double readHeldWeaponAttackDamage(Player p) {
        double dmg = 4.0;
        AttributeInstance attr = p.getAttribute(Attribute.ATTACK_DAMAGE);
        if (attr != null) {
            dmg = Math.max(dmg, attr.getValue());
        }
        ItemStack hand = p.getInventory().getItemInMainHand();
        if (hand != null && !hand.getType().isAir() && hand.hasItemMeta()) {
            ItemMeta meta = hand.getItemMeta();
            if (meta != null) {
                int sharp = meta.getEnchantLevel(Enchantment.SHARPNESS);
                if (sharp > 0) {
                    dmg += (0.5 * sharp) + 0.5;
                }
                Collection<AttributeModifier> mods = meta.getAttributeModifiers(Attribute.ATTACK_DAMAGE);
                if (mods != null && !mods.isEmpty()) {
                    double itemBase = 1.0;
                    for (AttributeModifier m : mods) {
                        if (m.getSlotGroup() == EquipmentSlotGroup.MAINHAND || m.getSlotGroup() == EquipmentSlotGroup.ANY) {
                            if (m.getOperation() == AttributeModifier.Operation.ADD_NUMBER) {
                                itemBase += m.getAmount();
                            }
                        }
                    }
                    dmg = Math.max(dmg, itemBase + (sharp > 0 ? (0.5 * sharp) + 0.5 : 0.0));
                }
            }
        }
        return dmg;
    }

    private void triggerExplosion(Player caster, ActiveCastState cast, Location center, double rad, String elem, int tier) {
        if (center == null || center.getWorld() == null) return;
        center.getWorld().spawnParticle(Particle.EXPLOSION_EMITTER, center, 1, 0, 0, 0, 0);
        center.getWorld().playSound(center, Sound.ENTITY_GENERIC_EXPLODE, SoundCategory.PLAYERS, 0.8f, 1.1f);
        RuneType dmgType = switch (elem.toLowerCase(Locale.ROOT)) {
            case "hielo" -> RuneType.DANO_HIELO;
            case "agua" -> RuneType.DANO_AGUA;
            case "rayo" -> RuneType.DANO_RAYO;
            case "arcano", "umbra" -> RuneType.DANO_ARCANO;
            default -> RuneType.DANO_FUEGO;
        };
        for (Entity e : center.getWorld().getNearbyEntities(center, rad, rad, rad)) {
            if (e instanceof LivingEntity le && !le.equals(caster) && !le.isDead()) {
                applyRuneDamage(caster, cast, le, dmgType, tier, RuneType.EXPLOSION.basePveDamage());
            }
        }
    }

    private void applyStatus(Player caster, LivingEntity target, String kind, double baseSec, int tier) {
        if (!canAffectEntity(caster, target)) return;
        boolean pvp = target instanceof Player;
        double sec = SorceryMath.computeScaledCcSeconds(baseSec, tier, pvp);
        int ticks = Math.max(10, (int) Math.round(sec * 20.0));
        String norm = kind.toLowerCase(Locale.ROOT);

        if (pvp && (norm.equals("congelar") || norm.equals("levitar") || norm.equals("cegar") || norm.equals("silenciar"))) {
            String key = target.getUniqueId() + ":" + norm;
            long now = System.currentTimeMillis();
            if (pvpCcImmunityMs.getOrDefault(key, 0L) > now) {
                return;
            }
            pvpCcImmunityMs.put(key, now + SorceryMath.PVP_CC_IMMUNITY_MS);
        }

        switch (norm) {
            case "quemar" -> target.setFireTicks(Math.max(target.getFireTicks(), ticks));
            case "congelar" -> {
                target.setFreezeTicks(Math.max(target.getFreezeTicks(), ticks + 40));
                target.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, ticks, 2));
            }
            case "levitar" -> target.addPotionEffect(new PotionEffect(PotionEffectType.LEVITATION, ticks, 1));
            case "cegar" -> target.addPotionEffect(new PotionEffect(PotionEffectType.BLINDNESS, ticks, 0));
            case "silenciar" -> {
                if (target instanceof Player pl) {
                    plugin.mana().drainToZero(pl.getUniqueId());
                } else {
                    target.addPotionEffect(new PotionEffect(PotionEffectType.WEAKNESS, ticks, 1));
                }
            }
            case "veneno" -> {
                target.addPotionEffect(new PotionEffect(PotionEffectType.POISON, ticks, 0));
                elementalMarks.put(target.getUniqueId(), new ElementalMark(SorcerySynergyMath.ElementTag.POISON, System.currentTimeMillis() + SorcerySynergyMath.MARK_TTL_MS));
            }
            case "wither" -> {
                target.addPotionEffect(new PotionEffect(PotionEffectType.WITHER, ticks, 0));
                elementalMarks.put(target.getUniqueId(), new ElementalMark(SorcerySynergyMath.ElementTag.POISON, System.currentTimeMillis() + SorcerySynergyMath.MARK_TTL_MS));
            }
            case "mojar" -> {
                target.setFireTicks(0);
                elementalMarks.put(target.getUniqueId(), new ElementalMark(SorcerySynergyMath.ElementTag.WATER, System.currentTimeMillis() + SorcerySynergyMath.MARK_TTL_MS));
                target.getWorld().spawnParticle(Particle.SPLASH, target.getLocation().add(0, target.getHeight() * 0.6, 0), 16, 0.35, 0.4, 0.35, 0.08);
                target.getWorld().playSound(target.getLocation(), Sound.ENTITY_PLAYER_SPLASH, SoundCategory.PLAYERS, 0.6f, 1.25f);
            }
        }
    }

    private void applySupport(Player caster, LivingEntity target, String kind, int tier) {
        if (target == null || target.isDead()) return;
        double mult = SorceryMath.tierDamageMultiplier(tier);
        switch (kind.toLowerCase(Locale.ROOT)) {
            case "escudo" -> target.addPotionEffect(new PotionEffect(PotionEffectType.ABSORPTION, (int) (100 * mult), Math.min(2, tier - 1)));
            case "limpiar" -> {
                target.removePotionEffect(PotionEffectType.POISON);
                target.removePotionEffect(PotionEffectType.WITHER);
                target.removePotionEffect(PotionEffectType.SLOWNESS);
                target.removePotionEffect(PotionEffectType.BLINDNESS);
                target.setFireTicks(0);
            }
            case "saturar" -> {
                if (target instanceof Player pl) {
                    pl.setFoodLevel(Math.min(20, pl.getFoodLevel() + 2 + tier * 2));
                    pl.setSaturation(Math.min(20.0f, pl.getSaturation() + (float) (3.0 + tier * 2.5)));
                    pl.getWorld().spawnParticle(Particle.HAPPY_VILLAGER, pl.getLocation().add(0, 1.2, 0), 10, 0.35, 0.35, 0.35, 0.02);
                    pl.playSound(pl.getLocation(), Sound.ENTITY_PLAYER_BURP, SoundCategory.PLAYERS, 0.65f, 1.15f);
                }
            }
            default -> {
                AttributeInstance maxAttr = target.getAttribute(Attribute.MAX_HEALTH);
                double maxHp = maxAttr != null ? maxAttr.getValue() : 20.0;
                if (target instanceof Player) {
                    maxHp = Math.min(maxHp, ArmorSetManager.MAX_COMBINED_HP);
                }
                double heal = Math.min(maxHp, target.getHealth() + (3.5 * mult));
                target.setHealth(heal);
                target.getWorld().spawnParticle(Particle.HEART, target.getLocation().add(0, 1.4, 0), 4, 0.3, 0.2, 0.3, 0.01);
            }
        }
    }

    private void safeTeleport(Player caster, LivingEntity subject, Location dest) {
        if (dest == null || dest.getWorld() == null) return;
        if (dest.getY() < dest.getWorld().getMinHeight() + 2) return;
        if (plugin.wg() != null && plugin.wg().isInAnyProtectedRegion(dest)
            && !plugin.wg().canBuild(caster, dest)) {
            return;
        }
        Location targetLoc = dest.clone();
        targetLoc.setYaw(subject.getLocation().getYaw());
        targetLoc.setPitch(subject.getLocation().getPitch());
        if (targetLoc.getBlock().getType().isSolid() || targetLoc.clone().add(0, 1, 0).getBlock().getType().isSolid()) {
            return;
        }
        subject.teleport(targetLoc);
        targetLoc.getWorld().spawnParticle(Particle.PORTAL, targetLoc.clone().add(0, 1, 0), 16, 0.3, 0.5, 0.3, 0.1);
        targetLoc.getWorld().playSound(targetLoc, Sound.ENTITY_ENDERMAN_TELEPORT, SoundCategory.PLAYERS, 0.7f, 1.15f);
    }

    private void placeTempBlock(Player caster, Location loc, String kind, double durationSec) {
        if (loc == null || loc.getWorld() == null) return;
        if (plugin.wg() != null && !plugin.wg().canBuild(caster, loc)) return;
        Block b = loc.getBlock();
        if (b.getType().isSolid() && !tempBlocks.containsKey(new BlockKey(b.getWorld().getName(), b.getX(), b.getY(), b.getZ()))) {
            return;
        }
        Material mat = switch (kind.toLowerCase(Locale.ROOT)) {
            case "hielo" -> Material.PACKED_ICE;
            case "luz" -> Material.GLOWSTONE;
            default -> Material.AMETHYST_BLOCK;
        };
        BlockKey key = new BlockKey(b.getWorld().getName(), b.getX(), b.getY(), b.getZ());
        if (!tempBlocks.containsKey(key)) {
            tempBlocks.put(key, new TempBlockRestore(key, b.getBlockData().clone(), System.currentTimeMillis() + (long) (durationSec * 1000.0)));
        }
        b.setType(mat, false);
    }

    private void alterBlock(Player caster, Location loc, String action, int tier, boolean fromOnMine) {
        if (loc == null || loc.getWorld() == null) return;
        String norm = action == null ? "" : action.toLowerCase(Locale.ROOT);
        if ("eficiencia".equals(norm)) {
            int ticks = (8 + SorceryMath.clampTier(tier) * 4) * 20;
            int amp = Math.min(2, (SorceryMath.clampTier(tier) - 1) / 2);
            caster.addPotionEffect(new PotionEffect(PotionEffectType.HASTE, ticks, amp, true, true));
            caster.getWorld().spawnParticle(Particle.WAX_ON, caster.getLocation().add(0, 1.0, 0), 10, 0.35, 0.35, 0.35, 0.02);
            caster.playSound(caster.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, SoundCategory.PLAYERS, 0.7f, 1.35f);
            return;
        }
        if (plugin.wg() != null && !plugin.wg().canBuild(caster, loc)) return;
        Block b = loc.getBlock();
        switch (norm) {
            case "encender" -> {
                if (b.getType().isAir()) b.setType(Material.FIRE);
            }
            case "congelar_agua" -> {
                if (b.getType() == Material.WATER) b.setType(Material.ICE);
            }
            case "derretir" -> {
                if (b.getType() == Material.ICE || b.getType() == Material.PACKED_ICE) b.setType(Material.WATER);
            }
            case "romper" -> {
                if (b.getType().isSolid() && b.getType().getHardness() >= 0 && b.getType().getHardness() <= 6.0f) {
                    b.breakNaturally();
                }
            }
            case "minar_3x3" -> mine3x3Around(caster, b, fromOnMine);
        }
    }

    private void mine3x3Around(Player caster, Block center, boolean skipCenter) {
        World w = center.getWorld();
        if (w == null) return;
        ItemStack tool = caster.getInventory().getItemInMainHand();
        int nx = 0, ny = 0, nz = 0;
        RayTraceResult ray = caster.rayTraceBlocks(6.0);
        if (ray != null && ray.getHitBlockFace() != null) {
            BlockFace f = ray.getHitBlockFace();
            nx = f.getModX();
            ny = f.getModY();
            nz = f.getModZ();
        } else {
            float pitch = caster.getLocation().getPitch();
            if (pitch > 50f || pitch < -50f) {
                ny = 1;
            } else {
                BlockFace facing = caster.getFacing();
                nx = facing.getModX();
                nz = facing.getModZ();
            }
        }
        List<int[]> offsets = new ArrayList<>();
        if (!skipCenter) {
            offsets.add(new int[]{0, 0, 0});
        }
        offsets.addAll(SorceryMath.compute3x3NeighborOffsets(nx, ny, nz));

        int brokenCount = 0;
        for (int[] off : offsets) {
            Block nb = w.getBlockAt(center.getX() + off[0], center.getY() + off[1], center.getZ() + off[2]);
            if (nb.getType().isAir()) continue;
            if (plugin.wg() != null && !plugin.wg().canBuild(caster, nb.getLocation())) continue;
            if (getCustomBlockId(nb) != null) continue;
            if (!SorceryMath.isSafe3x3MineableBlockName(nb.getType().name(), false)) continue;

            BlockKey key = new BlockKey(w.getName(), nb.getX(), nb.getY(), nb.getZ());
            if (!mining3x3Guard.add(key)) continue;
            try {
                boolean ok = (tool != null && !tool.getType().isAir()) ? nb.breakNaturally(tool) : nb.breakNaturally();
                if (ok) brokenCount++;
            } finally {
                mining3x3Guard.remove(key);
            }
        }
        if (brokenCount > 0 && tool != null && !tool.getType().isAir() && tool.getItemMeta() instanceof Damageable dmg) {
            int maxDur = tool.getType().getMaxDurability();
            if (maxDur > 0) {
                int unb = tool.getEnchantmentLevel(Enchantment.UNBREAKING);
                int applied = 0;
                for (int i = 0; i < brokenCount; i++) {
                    if (unb <= 0 || ThreadLocalRandom.current().nextInt(unb + 1) == 0) {
                        applied++;
                    }
                }
                if (applied > 0) {
                    int nextDmg = Math.min(maxDur - 1, dmg.getDamage() + applied);
                    dmg.setDamage(nextDmg);
                    tool.setItemMeta(dmg);
                }
            }
        }
        if (brokenCount > 0) {
            w.spawnParticle(Particle.CLOUD, center.getLocation().add(0.5, 0.5, 0.5), 8, 0.7, 0.7, 0.7, 0.02);
            w.playSound(center.getLocation(), Sound.BLOCK_STONE_BREAK, SoundCategory.BLOCKS, 0.8f, 0.9f);
        }
    }

    private static String getCustomBlockId(Block block) {
        try {
            ImmutableBlockState state = CraftEngineBlocks.getCustomBlockState(block);
            return state != null ? state.owner().value().id().asString() : null;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private void restoreAllTempBlocks() {
        for (TempBlockRestore tb : tempBlocks.values()) {
            World w = Bukkit.getWorld(tb.key.world);
            if (w != null) {
                w.getBlockAt(tb.key.x, tb.key.y, tb.key.z).setBlockData(tb.previousData, false);
            }
        }
        tempBlocks.clear();
    }

    private boolean evaluateCondition(Player caster, ThreadCtx ctx, RuneCondition cond) {
        return switch (cond) {
            case HAY_ENTIDAD -> ctx.target != null && !ctx.target.equals(caster);
            case ES_ENEMIGO -> ctx.target != null && !ctx.target.equals(caster) && !(ctx.target instanceof Player pl && isAlly(caster, pl));
            case ES_JUGADOR -> ctx.target instanceof Player && !ctx.target.equals(caster);
            case ES_JEFE -> ctx.target != null && plugin.bossSpawns() != null && plugin.bossSpawns().getBossSpec(ctx.target.getUniqueId()) != null;
            case EN_LLAMAS -> ctx.target != null && ctx.target.getFireTicks() > 0;
            case CONGELADO -> ctx.target != null && ctx.target.getFreezeTicks() > 0;
            case EN_EL_AIRE -> ctx.target != null && !ctx.target.isOnGround();
            case EN_AGUA -> ctx.target != null && ctx.target.isInWater();
            case VIDA_BAJA -> {
                AttributeInstance a = caster.getAttribute(Attribute.MAX_HEALTH);
                double max = a != null ? a.getValue() : 20.0;
                yield (caster.getHealth() / Math.max(1.0, max)) < 0.40;
            }
            case MANA_ALTO -> plugin.mana().getManaRatio(caster.getUniqueId()) > 0.50;
            case DE_NOCHE -> {
                long t = caster.getWorld().getTime();
                yield t >= 13000L && t <= 23000L;
            }
            case LLUEVE -> caster.getWorld().hasStorm();
            case AZAR_50 -> ThreadLocalRandom.current().nextBoolean();
        };
    }

    private void performRaycast(Player caster, ThreadCtx ctx, Vector dir, double range) {
        if (ctx.pos.getWorld() == null) return;
        RayTraceResult res = ctx.pos.getWorld().rayTrace(
            ctx.pos, dir, range,
            org.bukkit.FluidCollisionMode.NEVER, true, 0.45,
            e -> e instanceof LivingEntity && !e.equals(caster) && !e.isDead()
        );
        if (res != null) {
            ctx.pos = res.getHitPosition().toLocation(ctx.pos.getWorld());
            if (res.getHitEntity() instanceof LivingEntity le) {
                ctx.target = le;
            }
        } else {
            ctx.pos = ctx.pos.clone().add(dir.clone().multiply(range));
        }
    }

    private LivingEntity resolveOffensiveTarget(Player caster, ThreadCtx ctx) {
        if (ctx.target != null && !ctx.target.equals(caster) && !ctx.target.isDead()) {
            return ctx.target;
        }
        return findNearestEnemy(caster, ctx.pos, 3.0);
    }

    private LivingEntity findNearestEnemy(Player caster, Location loc, double rad) {
        if (loc == null || loc.getWorld() == null) return null;
        LivingEntity best = null;
        double bestSq = Double.MAX_VALUE;
        for (Entity e : loc.getWorld().getNearbyEntities(loc, rad, rad, rad)) {
            if (!(e instanceof LivingEntity le) || le.equals(caster) || le.isDead()) continue;
            if (!canAffectEntity(caster, le)) continue;
            double dSq = le.getLocation().distanceSquared(loc);
            if (dSq < bestSq) {
                bestSq = dSq;
                best = le;
            }
        }
        return best;
    }

    private boolean canAffectEntity(Player caster, LivingEntity target) {
        if (target == null || target.isDead()) return false;
        if (plugin.bossCombat() != null) {
            UUID personalOwner = plugin.bossCombat().getPersonalBossOwner(target.getUniqueId());
            if (personalOwner != null && !personalOwner.equals(caster.getUniqueId())) {
                return false;
            }
        }
        if (target instanceof Player victim) {
            if (victim.equals(caster)) return false;
            boolean inDuel = plugin.duels() != null && plugin.duels().areInActiveDuel(caster.getUniqueId(), victim.getUniqueId());
            if (!inDuel && isAlly(caster, victim)) return false;
            if (plugin.wg() != null
                && (plugin.wg().isPvpDenied(caster.getLocation()) || plugin.wg().isPvpDenied(victim.getLocation()))) {
                return false;
            }
        }
        return true;
    }

    private boolean isAlly(Player a, Player b) {
        return plugin.teams() != null && plugin.teams().areTeammates(a, b);
    }

    private void tracePos(Player caster, ActiveCastState cast, ThreadCtx ctx, String entry) {
        cast.trace.add(entry);
        spawnDebugMarker(caster, ctx.pos, 0x4ADE80);
    }

    private void spawnDebugMarker(Player caster, Location loc, int rgb) {
        if (loc == null || loc.getWorld() == null) return;
        Particle.DustOptions dust = new Particle.DustOptions(Color.fromRGB(rgb & 0xFFFFFF), 1.0f);
        caster.spawnParticle(Particle.DUST, loc, 3, 0.08, 0.08, 0.08, 0.0, dust);
    }

    private void finishDebugIfNeeded(Player caster, ActiveCastState cast) {
        if (!cast.debugMode || cast.debugReported || !caster.isOnline()) return;
        cast.debugReported = true;
        String summary = String.join(" · ", cast.trace.size() > 6 ? cast.trace.subList(0, 6) : cast.trace);
        caster.sendMessage(TextUtil.msg("<#64748B>[Debug] <#F8FAFC>" + cast.opsUsed + "/" + cast.opsLimit
            + " ops <#475569>· <#38BDF8>" + String.format("%.1f", cast.totalManaSpent) + " Maná"
            + (summary.isEmpty() ? "" : " <#475569>· <#CBD5E1>" + summary)));
    }

    private static MemorySlot getMem(ThreadCtx ctx, String reg) {
        return switch (reg == null ? "" : reg.toUpperCase(Locale.ROOT)) {
            case "B" -> ctx.memB;
            case "C" -> ctx.memC;
            default -> ctx.memA;
        };
    }

    private static void setMem(ThreadCtx ctx, String reg, MemorySlot slot) {
        switch (reg == null ? "" : reg.toUpperCase(Locale.ROOT)) {
            case "B" -> ctx.memB = slot;
            case "C" -> ctx.memC = slot;
            default -> ctx.memA = slot;
        }
    }

    private static Location resolveMemPos(MemorySlot ms) {
        if (ms == null) return null;
        if (ms.entityId != null) {
            Entity e = Bukkit.getEntity(ms.entityId);
            if (e instanceof LivingEntity le && le.isValid()) return le.getEyeLocation();
        }
        return ms.pos;
    }

    private static Vector rotateYaw(Vector v, double deg) {
        double rad = Math.toRadians(deg);
        double cos = Math.cos(rad);
        double sin = Math.sin(rad);
        return new Vector(v.getX() * cos - v.getZ() * sin, v.getY(), v.getX() * sin + v.getZ() * cos).normalize();
    }

    private static String fmtLoc(Location l) {
        return "(" + l.getBlockX() + "," + l.getBlockY() + "," + l.getBlockZ() + ")";
    }
}
