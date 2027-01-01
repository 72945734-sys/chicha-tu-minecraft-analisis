package com.elfr8d.chichatuminecraft.botany;

import com.elfr8d.chichatuminecraft.ChichaTuMinecraftCore;
import com.elfr8d.chichatuminecraft.botany.BotanyAddictionMath.AddictionState;
import com.elfr8d.chichatuminecraft.botany.BotanyAddictionMath.DeathCureResult;
import com.elfr8d.chichatuminecraft.botany.BotanyAddictionMath.SmokeAddictionResult;
import com.elfr8d.chichatuminecraft.botany.BotanyAddictionMath.WithdrawalTickResult;
import com.elfr8d.chichatuminecraft.botany.BotanyCombatMath.ConsumptionResult;
import com.elfr8d.chichatuminecraft.botany.BotanyCombatMath.DurationLookup;
import com.elfr8d.chichatuminecraft.botany.BotanyCombatMath.PlayerBotanyState;
import com.elfr8d.chichatuminecraft.botany.BotanyCombatMath.TickTransitionResult;
import com.elfr8d.chichatuminecraft.botany.BotanyCombatMath.TimedEffect;
import com.elfr8d.chichatuminecraft.boss.RinconadaMobManager;
import com.elfr8d.chichatuminecraft.combat.ConsumableListener;
import com.elfr8d.chichatuminecraft.db.BotanyRepository;
import com.elfr8d.chichatuminecraft.db.BotanyRepository.BotanyAddictionRecord;
import com.elfr8d.chichatuminecraft.db.BotanyRepository.BotanyPlayerStateRecord;
import com.elfr8d.chichatuminecraft.forging.ForgeEffectMath;
import com.elfr8d.chichatuminecraft.util.AuthBridge;
import com.elfr8d.chichatuminecraft.util.ItemUtil;
import com.elfr8d.chichatuminecraft.util.TextUtil;
import net.momirealms.craftengine.bukkit.api.CraftEngineBlocks;
import net.momirealms.craftengine.bukkit.api.event.CustomBlockBreakEvent;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.block.Block;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.AreaEffectCloud;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ExperienceOrb;
import org.bukkit.entity.FishHook;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.TNTPrimed;
import org.bukkit.entity.ThrownExpBottle;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.entity.EntityDamageEvent.DamageCause;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntitySpawnEvent;
import org.bukkit.event.entity.ExpBottleEvent;
import org.bukkit.event.entity.ProjectileLaunchEvent;
import org.bukkit.event.player.PlayerExpChangeEvent;
import org.bukkit.event.player.PlayerFishEvent;
import org.bukkit.event.player.PlayerItemConsumeEvent;
import org.bukkit.event.player.PlayerToggleSprintEvent;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Bloque B3 — Consumo de cogollos ({@code ctm:weed_bud}), máquina de estados Viaje → Bajón,
 * 10 efectos positivos, 8 bajones recíprocos, bloqueo de leche, tolerancia/sobredosis
 * y persistencia en SQLite ante reconexión.
 */
public final class BotanyConsumeManager implements Listener {

    private static final String TAG_PLAYER_XP_BOTTLE = "ctm_player_xp_bottle";
    private static final NamespacedKey KEY_PLAYER_XP_BOTTLE = new NamespacedKey("ctm", "botany_player_xp_bottle");
    private static final int TICK_POTION_DURATION = 45;

    private record XpBottleImpact(String world, double x, double y, double z, long expiresAtMs) {}

    private final ChichaTuMinecraftCore plugin;
    private final BotanyRepository botanyRepo;
    private final ConcurrentHashMap<UUID, PlayerBotanyState> states = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<UUID, AddictionState> addictions = new ConcurrentHashMap<>();
    private final Set<UUID> pendingFatalOverdose = ConcurrentHashMap.newKeySet();
    private final Set<UUID> pendingDeathCureMsg = ConcurrentHashMap.newKeySet();
    private final ConcurrentHashMap<UUID, Long> lastParanoiaPulseMs = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<UUID, Long> lastSorocheDrainMs = new ConcurrentHashMap<>();
    private final List<XpBottleImpact> recentXpBottleImpacts = new CopyOnWriteArrayList<>();
    private final ThreadLocal<Boolean> internalSorocheDrain = ThreadLocal.withInitial(() -> false);

    private BukkitTask tickTask;

    public BotanyConsumeManager(ChichaTuMinecraftCore plugin, BotanyRepository botanyRepo) {
        this.plugin = plugin;
        this.botanyRepo = botanyRepo;
    }

    public void start() {
        stop();
        this.tickTask = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 20L, 20L);
    }

    public void stop() {
        if (this.tickTask != null) {
            this.tickTask.cancel();
            this.tickTask = null;
        }
        long now = System.currentTimeMillis();
        for (Map.Entry<UUID, PlayerBotanyState> entry : states.entrySet()) {
            if (entry.getValue().hasAnyPending(now)) {
                persistState(entry.getKey(), entry.getValue());
            }
        }
        for (Map.Entry<UUID, AddictionState> entry : addictions.entrySet()) {
            if (!entry.getValue().isEmpty()) {
                persistAddiction(entry.getKey(), entry.getValue());
            }
        }
        states.clear();
        addictions.clear();
        pendingFatalOverdose.clear();
        pendingDeathCureMsg.clear();
        lastParanoiaPulseMs.clear();
        lastSorocheDrainMs.clear();
        recentXpBottleImpacts.clear();
    }

    // ==================== GETTERS THREAD-SAFE ====================

    public boolean isFloatyActive(UUID uuid) {
        return getActiveEffectLevel(uuid, BotanyEffect.FLOATY) > 0;
    }

    public int getManaOverflowLevel(UUID uuid) {
        return getActiveEffectLevel(uuid, BotanyEffect.MANA_OVERFLOW);
    }

    public boolean isManaBlackoutActive(UUID uuid) {
        return getCrashEffectLevel(uuid, BotanyEffect.MANA_BLACKOUT) > 0;
    }

    public boolean hasActiveCrash(UUID uuid) {
        if (uuid == null) return false;
        PlayerBotanyState st = states.get(uuid);
        return st != null && st.isCrashActive(System.currentTimeMillis());
    }

    public boolean hasActiveTrip(UUID uuid) {
        if (uuid == null) return false;
        PlayerBotanyState st = states.get(uuid);
        return st != null && st.isTripActive(System.currentTimeMillis());
    }

    public int getActiveEffectLevel(UUID uuid, BotanyEffect effect) {
        if (uuid == null || effect == null) return 0;
        PlayerBotanyState st = states.get(uuid);
        return st != null ? st.activeLevel(effect, System.currentTimeMillis()) : 0;
    }

    public int getCrashEffectLevel(UUID uuid, BotanyEffect effect) {
        if (uuid == null || effect == null) return 0;
        PlayerBotanyState st = states.get(uuid);
        return st != null ? st.crashLevel(effect, System.currentTimeMillis()) : 0;
    }

    // ==================== PERSISTENCIA ANTE RECONEXIÓN ====================

    public void onPlayerJoin(Player player) {
        if (player == null) return;
        UUID uuid = player.getUniqueId();
        Optional<BotanyAddictionRecord> addOpt = botanyRepo.findAddiction(uuid);
        if (addOpt.isPresent()) {
            BotanyAddictionRecord ar = addOpt.get();
            AddictionState addSt = new AddictionState(ar.puffUnits(), ar.addicted(), ar.lastSmokeAt(), ar.nextWithdrawalAt());
            if (!addSt.isEmpty()) {
                addictions.put(uuid, addSt);
            }
        }
        Optional<BotanyPlayerStateRecord> recOpt = botanyRepo.findPlayerState(uuid);
        if (recOpt.isEmpty()) {
            return;
        }
        BotanyPlayerStateRecord rec = recOpt.get();
        long now = System.currentTimeMillis();
        var eco = plugin.economyConfig();
        double crashPenalty = eco != null ? eco.botanyConsecutiveCrashPenaltyPerStack() : BotanyCombatMath.DEFAULT_CONSECUTIVE_CRASH_PENALTY;
        TickTransitionResult tr = BotanyCombatMath.rehydrateState(
            rec.activeUntil(),
            rec.crashUntil(),
            rec.toleranceUntil(),
            rec.activePayload(),
            rec.crashPayload(),
            now,
            durationLookup(),
            crashPenalty
        );

        if (tr.fullyExpired()) {
            states.remove(uuid);
            botanyRepo.deletePlayerState(uuid);
            return;
        }

        PlayerBotanyState state = tr.nextState();
        states.put(uuid, state);
        if (tr.stateChanged()) {
            persistState(uuid, state);
        }

        if (tr.enteredCrash()) {
            applyCrashStartEffects(player, state);
            applyCrashTickEffects(player, state, now);
        } else if (state.isCrashActive(now)) {
            applyCrashTickEffects(player, state, now);
        } else if (state.isTripActive(now)) {
            applyTripPotionEffects(player, state, now);
        }
    }

    public void onPlayerQuit(UUID uuid) {
        if (uuid == null) return;
        lastParanoiaPulseMs.remove(uuid);
        lastSorocheDrainMs.remove(uuid);
        AddictionState addSt = addictions.get(uuid);
        if (addSt != null) {
            if (addSt.isEmpty()) {
                addictions.remove(uuid);
                botanyRepo.deleteAddiction(uuid);
            } else {
                persistAddiction(uuid, addSt);
            }
        }
        PlayerBotanyState state = states.get(uuid);
        if (state == null) {
            return;
        }
        long now = System.currentTimeMillis();
        if (!state.hasAnyPending(now)) {
            states.remove(uuid);
            botanyRepo.deletePlayerState(uuid);
            return;
        }
        // Nunca borrar fila SQLite mientras haya viaje, bajón o tolerancia vigentes
        persistState(uuid, state);
    }

    // ==================== CONSUMO Y ANTI-LECHE ====================

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onConsume(PlayerItemConsumeEvent event) {
        Player p = event.getPlayer();
        ItemStack item = event.getItem();

        if (item.getType() == Material.MILK_BUCKET) {
            handleMilkConsume(p);
            return;
        }

        boolean isFreshBud = ItemUtil.isCustomId(item, BotanyCropRules.WEED_BUD_ID);
        boolean isDriedBud = !isFreshBud && ItemUtil.isCustomId(item, BotanyCropRules.WEED_BUD_DRIED_ID);
        boolean isBud = isFreshBud || isDriedBud;
        boolean isJoint = !isBud && ItemUtil.isCustomId(item, BotanyCropRules.WEED_JOINT_ID);
        if (!isBud && !isJoint) {
            return;
        }
        if (!AuthBridge.isAuthenticated(p)) {
            event.setCancelled(true);
            return;
        }

        var eco = plugin.economyConfig();
        if (eco == null || !eco.botanyEnabled()) {
            event.setCancelled(true);
            p.sendMessage(TextUtil.msg("<#F87171>El sistema de Genética Botánica está deshabilitado temporalmente."));
            return;
        }

        Optional<BotanyGenome> genomeOpt = BotanyMetadata.readGenome(item);
        if (genomeOpt.isEmpty()) {
            event.setCancelled(true);
            p.sendMessage(TextUtil.msg("<#F87171>Esta cepa no tiene genética válida."));
            return;
        }

        long now = System.currentTimeMillis();
        UUID uuid = p.getUniqueId();
        ConsumptionResult res = BotanyCombatMath.evaluateConsumption(
            states.get(uuid),
            genomeOpt.get(),
            now,
            eco.botanyToleranceSeconds(),
            durationLookup(),
            eco.botanyConsecutiveCrashPenaltyPerStack()
        );

        if (!res.allowed()) {
            event.setCancelled(true);
            p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.75f, 1.0f);
            switch (res.denyReason()) {
                case ALREADY_IN_TRIP -> p.sendActionBar(TextUtil.mm(
                    "<#F87171>🌿 Ya estás en pleno Viaje. Espera a que termine antes de consumir otra dosis."
                ));
                case ALREADY_IN_CRASH -> p.sendActionBar(TextUtil.mm(
                    "<#F87171>💀 Estás en pleno Bajón. No puedes consumir otra dosis hasta recuperarte."
                ));
                default -> p.sendActionBar(TextUtil.mm("<#F87171>Esta cepa está completamente seca."));
            }
            return;
        }

        PlayerBotanyState next = res.nextState();
        states.put(uuid, next);
        persistState(uuid, next);

        int jointRemainingAfter = 0;
        int jointMaxPuffs = eco.botanyJointMaxPuffs();
        if (isJoint) {
            jointMaxPuffs = BotanyMetadata.getJointMaxPuffs(item, jointMaxPuffs);
            int currentPuffs = BotanyMetadata.getJointPuffs(item, jointMaxPuffs);
            jointRemainingAfter = BotanyMetadata.nextJointPuffsAfterConsume(currentPuffs);
            if (jointRemainingAfter > 0) {
                ItemStack updated = item.clone();
                updated.setAmount(1);
                BotanyMetadata.applyJointMetadata(updated, genomeOpt.get(), jointRemainingAfter, jointMaxPuffs);
                event.setReplacement(updated);
            }
            if (plugin.botanyJoints() != null) {
                plugin.botanyJoints().playSmokeExhale(p, jointRemainingAfter == 0);
            } else {
                p.getWorld().spawnParticle(Particle.CAMPFIRE_COSY_SMOKE, p.getEyeLocation(), 10, 0.3, 0.25, 0.3, 0.02);
                p.getWorld().playSound(p.getLocation(), Sound.ENTITY_PLAYER_BREATH, SoundCategory.PLAYERS, 0.7f, 0.85f);
            }
        } else {
            p.getWorld().spawnParticle(Particle.CAMPFIRE_COSY_SMOKE, p.getEyeLocation(), 5, 0.2, 0.2, 0.2, 0.01);
            p.getWorld().playSound(p.getLocation(), Sound.ENTITY_GENERIC_EAT, SoundCategory.PLAYERS, 0.75f, 1.0f);
        }

        if (next.crashStacks() > 0) {
            long pct = Math.round(next.crashStacks() * eco.botanyConsecutiveCrashPenaltyPerStack() * 100.0);
            p.sendMessage(TextUtil.msg(
                "<#FACC15>⚠ Consumo seguido (x" + next.crashStacks() + "): "
                    + "<#4ADE80>tu Viaje mantiene el 100% de duración<#94A3B8>, pero tu "
                    + "<#F87171>Bajón se acumula +" + pct + "%<#94A3B8>."
            ));
        }

        String jointSuffix = isJoint
            ? (jointRemainingAfter > 0
                ? " <#94A3B8>(Quedan <#FACC15>" + jointRemainingAfter + "/" + jointMaxPuffs + " <#94A3B8>caladas)"
                : " <#94A3B8>(Última calada · porro consumido)")
            : "";

        // ---- Enfermedad: ADICCIÓN ----
        AddictionState prevAddiction = addictions.getOrDefault(uuid, AddictionState.EMPTY);
        SmokeAddictionResult addRes = BotanyAddictionMath.onSmoke(
            prevAddiction,
            isJoint,
            now,
            eco.botanyAddictionPuffsPerJoint(),
            eco.botanyAddictionJointsThreshold(),
            eco.botanyAddictionInstakillJointsThreshold(),
            eco.botanyAddictionInstakillChance(),
            eco.botanyAddictionCureSeconds(),
            ThreadLocalRandom.current().nextDouble()
        );
        addictions.put(uuid, addRes.nextState());
        persistAddiction(uuid, addRes.nextState());

        if (addRes.fatalOverdose()) {
            pendingFatalOverdose.add(uuid);
            states.remove(uuid);
            botanyRepo.deletePlayerState(uuid);
            p.sendMessage(TextUtil.msg("<#EF4444><bold>💀 ¡SOBREDOSIS FATAL!</bold> <#F87171>Tu cuerpo colapsó tras "
                + addRes.jointsCompleted() + " porros seguidos."));
            p.playSound(p.getLocation(), Sound.ENTITY_WITHER_SPAWN, 0.7f, 0.6f);
            p.setHealth(0.0);
            return;
        }

        if (addRes.newlyAddicted()) {
            p.playSound(p.getLocation(), Sound.ENTITY_WITHER_AMBIENT, 0.5f, 0.75f);
            p.sendMessage(TextUtil.msg("<#F472B6>💊 <bold>¡ADICCIÓN!</bold> <#CBD5E1>Fumaste "
                + addRes.jointsCompleted() + " porros seguidos. Tu cuerpo te pedirá fumar; aguanta <#4ADE80>"
                + (eco.botanyAddictionCureSeconds() / 60) + " min sin fumar <#CBD5E1>para limpiarte."));
        } else if (addRes.jointsCompleted() >= eco.botanyAddictionInstakillJointsThreshold() - 1) {
            int pct = (int) Math.round(eco.botanyAddictionInstakillChance() * 100.0);
            p.sendMessage(TextUtil.msg("<#FB923C>⚠ Peligro extremo: llevas <#FACC15>"
                + addRes.jointsCompleted() + " porros seguidos <#FB923C>(a partir del "
                + eco.botanyAddictionInstakillJointsThreshold() + ".º hay " + pct + "% de muerte instantánea)."));
        }

        if (res.enteredCrashImmediately()) {
            p.sendMessage(TextUtil.msg("<#94A3B8>🍂 Cepa marchita: sin efectos positivos, entras directo al <#F87171>Bajón<#94A3B8>." + jointSuffix));
            applyCrashStartEffects(p, next);
            applyCrashTickEffects(p, next, now);
            sendCrashActionBar(p, next, now);
        } else {
            applyTripPotionEffects(p, next, now);
            sendTripActionBar(p, next, now);
            String verb = isJoint ? "Fumaste una calada del porro" : "Comiste el cogollo";
            p.sendMessage(TextUtil.msg("<#4ADE80>🌿 ¡" + verb + "! Disfruta el Viaje: <#FACC15>"
                + formatEffectSummary(next.activeEffects(), now) + jointSuffix));
        }
    }

    private void handleMilkConsume(Player p) {
        boolean crash = hasActiveCrash(p.getUniqueId());
        AddictionState addSt = addictions.get(p.getUniqueId());
        boolean addicted = addSt != null && addSt.addicted();
        if (!crash && !addicted) {
            return;
        }
        if (crash) {
            p.sendMessage(TextUtil.msg("<#F87171>🥛 La leche no cura el Bajón" + (addicted ? " ni la Adicción" : "") + ". <#CBD5E1>Espera a que pase el efecto."));
            p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.7f, 0.9f);
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (p.isOnline()) {
                    reapplyCrashPotionEffects(p);
                }
            }, 1L);
        } else {
            p.sendMessage(TextUtil.msg("<#F87171>🥛 La leche no cura la Adicción. <#CBD5E1>Aguanta sin fumar para limpiarte."));
            p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.7f, 0.9f);
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onPlayerDeath(PlayerDeathEvent event) {
        Player p = event.getEntity();
        UUID uuid = p.getUniqueId();
        boolean wasFatal = pendingFatalOverdose.remove(uuid);
        if (wasFatal) {
            event.deathMessage(TextUtil.mm("<#EF4444>💀 " + p.getName() + " fumó demasiado seguido y sufrió una sobredosis fatal."));
        }
        AddictionState current = addictions.get(uuid);
        if (current == null || !current.addicted()) {
            return;
        }
        var eco = plugin.economyConfig();
        double chance = eco != null ? eco.botanyAddictionDeathCureChance() : BotanyAddictionMath.DEFAULT_DEATH_CURE_CHANCE;
        DeathCureResult res = BotanyAddictionMath.onPlayerDeath(current, wasFatal, ThreadLocalRandom.current().nextDouble(), chance);
        if (res.cured()) {
            addictions.remove(uuid);
            botanyRepo.deleteAddiction(uuid);
            pendingDeathCureMsg.add(uuid);
        } else {
            addictions.put(uuid, res.nextState());
            persistAddiction(uuid, res.nextState());
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPlayerRespawn(PlayerRespawnEvent event) {
        Player p = event.getPlayer();
        if (pendingDeathCureMsg.remove(p.getUniqueId())) {
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (p.isOnline()) {
                    p.sendMessage(TextUtil.msg("<#4ADE80>✨ Al reaparecer, tu cuerpo se liberó de la Adicción."));
                    p.playSound(p.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.6f, 1.15f);
                }
            }, 5L);
        }
    }

    private void reapplyCrashPotionEffects(Player p) {
        PlayerBotanyState st = states.get(p.getUniqueId());
        long now = System.currentTimeMillis();
        if (st == null || !st.isCrashActive(now)) {
            return;
        }
        for (TimedEffect te : st.crashEffects().values()) {
            long remMs = te.untilMs() - now;
            if (remMs <= 0L) continue;
            int ticks = (int) Math.min(Integer.MAX_VALUE - 1L, (remMs / 50L) + 1L);
            applySingleCrashPotion(p, te.effect(), te.level(), ticks, false);
        }
    }

    // ==================== TICK SCHEDULER (20 TICKS = 1s) ====================

    private void tick() {
        long now = System.currentTimeMillis();
        DurationLookup lookup = durationLookup();
        var eco = plugin.economyConfig();

        for (Player p : Bukkit.getOnlinePlayers()) {
            UUID uuid = p.getUniqueId();
            PlayerBotanyState current = states.get(uuid);
            boolean inTripOrCrash = false;

            if (current != null) {
                double crashPenalty = eco != null ? eco.botanyConsecutiveCrashPenaltyPerStack() : BotanyCombatMath.DEFAULT_CONSECUTIVE_CRASH_PENALTY;
                TickTransitionResult tr = BotanyCombatMath.advanceState(current, now, lookup, crashPenalty);
                if (tr.fullyExpired()) {
                    states.remove(uuid);
                    lastParanoiaPulseMs.remove(uuid);
                    lastSorocheDrainMs.remove(uuid);
                    botanyRepo.deletePlayerState(uuid);
                    if (tr.crashExpired()) {
                        p.sendActionBar(TextUtil.mm("<#4ADE80>🌿 Te recuperaste del Bajón."));
                    } else if (tr.tripExpired()) {
                        p.sendActionBar(TextUtil.mm("<#4ADE80>✨ El Viaje terminó limpio (Cepa Pura)."));
                    }
                } else {
                    PlayerBotanyState next = tr.nextState();
                    states.put(uuid, next);
                    if (tr.stateChanged()) {
                        persistState(uuid, next);
                    }

                    if (tr.enteredCrash()) {
                        applyCrashStartEffects(p, next);
                    } else if (tr.crashExpired()) {
                        lastParanoiaPulseMs.remove(uuid);
                        lastSorocheDrainMs.remove(uuid);
                        p.sendActionBar(TextUtil.mm("<#4ADE80>🌿 Te recuperaste del Bajón."));
                    } else if (tr.tripExpired()) {
                        p.sendActionBar(TextUtil.mm("<#4ADE80>✨ El Viaje terminó limpio (Cepa Pura)."));
                    }

                    if (next.isTripActive(now)) {
                        inTripOrCrash = true;
                        applyTripPotionEffects(p, next, now);
                        sendTripActionBar(p, next, now);
                    } else if (next.isCrashActive(now)) {
                        inTripOrCrash = true;
                        applyCrashTickEffects(p, next, now);
                        sendCrashActionBar(p, next, now);
                    }
                }
            }

            // ---- Tick de Adicción y Abstinencia ----
            AddictionState addSt = addictions.get(uuid);
            if (addSt != null && !addSt.isEmpty()) {
                int cureSec = eco != null ? eco.botanyAddictionCureSeconds() : BotanyAddictionMath.DEFAULT_CURE_SECONDS;
                int graceSec = eco != null ? eco.botanyAddictionWithdrawalGraceSeconds() : BotanyAddictionMath.DEFAULT_WITHDRAWAL_GRACE_SECONDS;
                int intervalSec = eco != null ? eco.botanyAddictionWithdrawalIntervalSeconds() : BotanyAddictionMath.DEFAULT_WITHDRAWAL_INTERVAL_SECONDS;
                double dmg = eco != null ? eco.botanyAddictionWithdrawalDamage() : BotanyAddictionMath.DEFAULT_WITHDRAWAL_DAMAGE;

                WithdrawalTickResult wRes = BotanyAddictionMath.tickWithdrawal(
                    addSt, inTripOrCrash, now, p.getHealth(), cureSec, graceSec, intervalSec, dmg
                );
                if (wRes.curedByAbstinence()) {
                    addictions.remove(uuid);
                    botanyRepo.deleteAddiction(uuid);
                    p.playSound(p.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.7f, 1.2f);
                    p.sendMessage(TextUtil.msg("<#4ADE80>✨ ¡Superaste la Adicción! Aguantaste " + (cureSec / 60) + " min limpio."));
                } else if (wRes.streakReset()) {
                    addictions.remove(uuid);
                    botanyRepo.deleteAddiction(uuid);
                } else {
                    if (wRes.stateChanged()) {
                        addictions.put(uuid, wRes.nextState());
                        persistAddiction(uuid, wRes.nextState());
                    }
                    if (wRes.shouldDamage() && p.getGameMode() != GameMode.CREATIVE && p.getGameMode() != GameMode.SPECTATOR && !p.isDead()) {
                        p.setHealth(wRes.nextHealth());
                        p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_HURT, SoundCategory.PLAYERS, 0.45f, 0.9f);
                        p.sendActionBar(TextUtil.mm("<#F472B6>💊 Abstinencia: tu cuerpo pide fumar... <#CBD5E1>(Limpio en <#4ADE80>"
                            + BotanyAddictionMath.formatMinutesSeconds(wRes.remainingCureSeconds()) + "<#CBD5E1>)"));
                    }
                }
            }
        }
    }

    private void persistAddiction(UUID uuid, AddictionState state) {
        if (uuid == null || state == null) {
            return;
        }
        if (state.isEmpty()) {
            botanyRepo.deleteAddiction(uuid);
        } else {
            botanyRepo.upsertAddiction(new BotanyAddictionRecord(
                uuid, state.puffUnits(), state.addicted(), state.lastSmokeAtMs(), state.nextWithdrawalAtMs()
            ));
        }
    }

    private void applyTripPotionEffects(Player p, PlayerBotanyState state, long now) {
        int fisherLvl = state.activeLevel(BotanyEffect.FISHER_LUCK, now);
        if (fisherLvl > 0) {
            applyPotionIfStronger(p, PotionEffectType.LUCK, TICK_POTION_DURATION, fisherLvl);
        }

        int floatyLvl = state.activeLevel(BotanyEffect.FLOATY, now);
        if (floatyLvl > 0) {
            int jumpAmp = floatyLvl >= 2 ? 2 : 1; // JUMP_BOOST II-III
            applyPotionIfStronger(p, PotionEffectType.JUMP_BOOST, TICK_POTION_DURATION, jumpAmp);
            applyPotionIfStronger(p, PotionEffectType.SLOW_FALLING, TICK_POTION_DURATION, 0);
            applyPotionIfStronger(p, PotionEffectType.SPEED, TICK_POTION_DURATION, 1); // SPEED II
        }

        int hotHandsLvl = state.activeLevel(BotanyEffect.HOT_HANDS, now);
        if (hotHandsLvl > 0) {
            int hasteAmp = switch (hotHandsLvl) {
                case 1 -> 2; // HASTE III
                case 2 -> 3; // HASTE IV
                default -> 4; // HASTE IV+
            };
            applyPotionIfStronger(p, PotionEffectType.HASTE, TICK_POTION_DURATION, hasteAmp);
        }
    }

    private void applyCrashStartEffects(Player p, PlayerBotanyState state) {
        long now = System.currentTimeMillis();
        p.sendMessage(TextUtil.msg("<#F87171>💀 ¡Llegó el Bajón! <#CBD5E1>" + formatEffectSummary(state.crashEffects(), now)));
        p.playSound(p.getLocation(), Sound.ENTITY_ELDER_GUARDIAN_CURSE, SoundCategory.PLAYERS, 0.5f, 0.8f);

        int emptyLvl = state.crashLevel(BotanyEffect.EMPTY_STOMACH, now);
        if (emptyLvl > 0) {
            p.setSaturation(0.0f);
            int targetFood = BotanyCombatMath.emptyStomachTargetFoodLevel(emptyLvl);
            p.setFoodLevel(Math.min(p.getFoodLevel(), targetFood));
            p.addPotionEffect(new PotionEffect(PotionEffectType.HUNGER, TICK_POTION_DURATION, 1, true, false, true));
        }

        if (state.crashLevel(BotanyEffect.MANA_BLACKOUT, now) > 0 && plugin.mana() != null) {
            plugin.mana().setMana(p.getUniqueId(), 0.0);
        }
    }

    private void applyCrashTickEffects(Player p, PlayerBotanyState state, long now) {
        for (TimedEffect te : state.crashEffects().values()) {
            if (te.untilMs() <= now) continue;
            applySingleCrashPotion(p, te.effect(), te.level(), TICK_POTION_DURATION, true);
        }

        if (state.crashLevel(BotanyEffect.LEAD_BODY, now) > 0 && p.isSprinting()) {
            p.setSprinting(false);
        }

        if (state.crashLevel(BotanyEffect.MANA_BLACKOUT, now) > 0 && plugin.mana() != null) {
            plugin.mana().setMana(p.getUniqueId(), 0.0);
        }

        int poisonLvl = state.crashLevel(BotanyEffect.FAST_POISON, now);
        if (poisonLvl > 0) {
            boolean lethalWither = plugin.economyConfig() != null && plugin.economyConfig().botanyFastPoisonLethalWither();
            if (!lethalWither && !p.isDead() && p.getHealth() > BotanyCombatMath.FAST_POISON_FLOOR_HP) {
                double nextHp = BotanyCombatMath.computeFastPoisonNextHealth(p.getHealth(), poisonLvl, false);
                if (nextHp < p.getHealth()) {
                    p.setHealth(nextHp);
                    p.playHurtAnimation(0.0f);
                    p.getWorld().spawnParticle(Particle.ITEM_SLIME, p.getLocation().add(0, 1.0, 0), 4, 0.25, 0.3, 0.25, 0.02);
                }
            }
        }

        int sorocheLvl = state.crashLevel(BotanyEffect.ACUTE_SOROCHE, now);
        if (sorocheLvl > 0 && !isAcuteSorocheBlockedByCoca(p)) {
            p.setFreezeTicks(Math.min(p.getMaxFreezeTicks(), Math.max(p.getFreezeTicks(), 120)));
            long lastDrain = lastSorocheDrainMs.getOrDefault(p.getUniqueId(), 0L);
            if (now - lastDrain >= 2000L && !p.isDead() && p.getHealth() > 0.0) {
                lastSorocheDrainMs.put(p.getUniqueId(), now);
                double drain = BotanyCombatMath.acuteSorocheDrainPerSecond(sorocheLvl);
                if (drain > 0.0) {
                    internalSorocheDrain.set(true);
                    try {
                        p.damage(drain);
                    } finally {
                        internalSorocheDrain.set(false);
                    }
                }
            }
        }
    }

    private void applySingleCrashPotion(Player p, BotanyEffect effect, int level, int durationTicks, boolean allowPeriodicSideEffects) {
        switch (effect) {
            case CLASSIC_MUNCHIES -> {
                int hungerAmp = level >= 2 ? 2 : 1; // HUNGER II-III
                p.addPotionEffect(new PotionEffect(PotionEffectType.HUNGER, durationTicks, hungerAmp, true, false, true));
                p.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, durationTicks, 0, true, false, true));
            }
            case PARANOIA -> {
                if (allowPeriodicSideEffects) {
                    long now = System.currentTimeMillis();
                    long lastPulse = lastParanoiaPulseMs.getOrDefault(p.getUniqueId(), 0L);
                    long intervalMs = Math.max(2500L, 5000L - (level - 1) * 1000L);
                    if (now - lastPulse >= intervalMs) {
                        lastParanoiaPulseMs.put(p.getUniqueId(), now);
                        p.addPotionEffect(new PotionEffect(PotionEffectType.DARKNESS, 60, 0, true, false, true));
                        playParanoiaSound(p);
                    }
                } else {
                    p.addPotionEffect(new PotionEffect(PotionEffectType.DARKNESS, Math.min(80, durationTicks), 0, true, false, true));
                }
            }
            case EMPTY_STOMACH ->
                p.addPotionEffect(new PotionEffect(PotionEffectType.HUNGER, durationTicks, 1, true, false, true));
            case LEAD_BODY -> {
                p.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, durationTicks, 2, true, false, true));
                p.addPotionEffect(new PotionEffect(PotionEffectType.MINING_FATIGUE, durationTicks, 2, true, false, true));
            }
            case FAST_POISON -> {
                boolean lethalWither = plugin.economyConfig() != null && plugin.economyConfig().botanyFastPoisonLethalWither();
                if (lethalWither) {
                    p.addPotionEffect(new PotionEffect(PotionEffectType.WITHER, durationTicks, Math.min(3, level), true, false, true));
                } else {
                    p.addPotionEffect(new PotionEffect(PotionEffectType.POISON, durationTicks, 0, true, false, true));
                }
            }
            case ACUTE_SOROCHE -> {
                if (!isAcuteSorocheBlockedByCoca(p)) {
                    p.addPotionEffect(new PotionEffect(PotionEffectType.WEAKNESS, durationTicks, 2, true, false, true));
                    p.addPotionEffect(new PotionEffect(PotionEffectType.NAUSEA, Math.max(durationTicks, 65), 0, true, false, true));
                }
            }
            default -> {
                // MANA_BLACKOUT y GLASS_BONES no usan PotionEffect base
            }
        }
    }

    private void playParanoiaSound(Player p) {
        ThreadLocalRandom rng = ThreadLocalRandom.current();
        double angle = rng.nextDouble() * Math.PI * 2.0;
        double dist = 2.0 + rng.nextDouble() * 3.0;
        Location fakeLoc = p.getLocation().clone().add(Math.cos(angle) * dist, 0.2, Math.sin(angle) * dist);
        int pick = rng.nextInt(4);
        switch (pick) {
            case 0 -> p.playSound(fakeLoc, Sound.ENTITY_CREEPER_PRIMED, SoundCategory.HOSTILE, 0.85f, 1.0f);
            case 1 -> p.playSound(fakeLoc, Sound.ENTITY_ENDERMAN_STARE, SoundCategory.HOSTILE, 0.75f, 0.9f);
            case 2 -> p.playSound(fakeLoc, Sound.ENTITY_WARDEN_HEARTBEAT, SoundCategory.HOSTILE, 0.9f, 1.0f);
            default -> p.playSound(fakeLoc, "ctm:boss.el_tunche.ambient", SoundCategory.HOSTILE, 0.7f, 1.0f);
        }
    }

    private boolean isAcuteSorocheBlockedByCoca(Player p) {
        var eco = plugin.economyConfig();
        if (eco == null || eco.botanyAcuteSorocheIgnoresCoca()) {
            return false;
        }
        boolean hasCoca = plugin.consumables() != null
            && plugin.consumables().hasActiveBuff(p.getUniqueId(), ConsumableListener.BuffType.MATE_DE_COCA);
        boolean hasRelic = plugin.armorSets() != null && plugin.armorSets().hasRelicSorocheImmunity(p);
        return hasCoca || hasRelic;
    }

    // ==================== EVENTOS POSITIVOS: PESCA (FISHER_LUCK) ====================

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onFishSpeedup(PlayerFishEvent event) {
        if (event.getState() != PlayerFishEvent.State.FISHING) {
            return;
        }
        int level = getActiveEffectLevel(event.getPlayer().getUniqueId(), BotanyEffect.FISHER_LUCK);
        if (level <= 0) {
            return;
        }
        FishHook hook = event.getHook();
        int minWait = BotanyCombatMath.applyFisherBiteSpeedup(hook.getMinWaitTime(), level);
        int maxWait = Math.max(minWait, BotanyCombatMath.applyFisherBiteSpeedup(hook.getMaxWaitTime(), level));
        hook.setWaitTime(minWait, maxWait);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onFishCaught(PlayerFishEvent event) {
        if (event.getState() != PlayerFishEvent.State.CAUGHT_FISH) {
            return;
        }
        Player p = event.getPlayer();
        int level = getActiveEffectLevel(p.getUniqueId(), BotanyEffect.FISHER_LUCK);
        if (level <= 0) {
            return;
        }
        if (plugin.jobs() != null && plugin.jobs().isFisherAntiAfkBlocked(p.getUniqueId())) {
            return;
        }
        double chance = BotanyCombatMath.fisherLuckTreasureChance(level);
        if (ThreadLocalRandom.current().nextDouble() < chance) {
            ItemStack bonus = rollFisherTreasure(ThreadLocalRandom.current());
            p.getWorld().dropItemNaturally(p.getLocation().add(0, 0.3, 0), bonus);
            p.playSound(p.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.7f, 1.35f);
            p.sendActionBar(TextUtil.mm("<#38BDF8>🎣 ¡Suerte de Pescador! Tesoro extra obtenido."));
        }
    }

    private static ItemStack rollFisherTreasure(ThreadLocalRandom rng) {
        return switch (rng.nextInt(7)) {
            case 0 -> new ItemStack(Material.NAUTILUS_SHELL, 1);
            case 1 -> new ItemStack(Material.NAME_TAG, 1);
            case 2 -> new ItemStack(Material.SADDLE, 1);
            case 3 -> new ItemStack(Material.EMERALD, rng.nextInt(1, 3));
            case 4 -> new ItemStack(Material.GOLD_INGOT, rng.nextInt(1, 3));
            case 5 -> new ItemStack(Material.PRISMARINE_CRYSTALS, rng.nextInt(2, 5));
            default -> new ItemStack(Material.TROPICAL_FISH, 1);
        };
    }

    // ==================== EVENTOS POSITIVOS: XP_SURGE + ANTI-BOTELLA ====================

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onProjectileLaunch(ProjectileLaunchEvent event) {
        if (event.getEntity() instanceof ThrownExpBottle bottle && bottle.getShooter() instanceof Player) {
            bottle.addScoreboardTag(TAG_PLAYER_XP_BOTTLE);
            bottle.getPersistentDataContainer().set(KEY_PLAYER_XP_BOTTLE, PersistentDataType.BYTE, (byte) 1);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onExpBottleImpact(ExpBottleEvent event) {
        ThrownExpBottle bottle = event.getEntity();
        boolean fromPlayer = bottle.getShooter() instanceof Player
            || bottle.getScoreboardTags().contains(TAG_PLAYER_XP_BOTTLE)
            || bottle.getPersistentDataContainer().has(KEY_PLAYER_XP_BOTTLE, PersistentDataType.BYTE);
        if (!fromPlayer) {
            return;
        }
        Location loc = bottle.getLocation();
        if (loc.getWorld() != null) {
            long now = System.currentTimeMillis();
            pruneExpiredBottleImpacts(now);
            recentXpBottleImpacts.add(new XpBottleImpact(
                loc.getWorld().getName(), loc.getX(), loc.getY(), loc.getZ(), now + 250L
            ));
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onExperienceOrbSpawn(EntitySpawnEvent event) {
        if (!(event.getEntity() instanceof ExperienceOrb orb)) {
            return;
        }
        if (orb.isFromBottle()
            || orb.getSpawnReason() == ExperienceOrb.SpawnReason.EXP_BOTTLE
            || matchesRecentBottleImpact(orb.getLocation(), System.currentTimeMillis())) {
            orb.addScoreboardTag(TAG_PLAYER_XP_BOTTLE);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPlayerExpChange(PlayerExpChangeEvent event) {
        int raw = event.getAmount();
        if (raw <= 0) {
            return;
        }
        int level = getActiveEffectLevel(event.getPlayer().getUniqueId(), BotanyEffect.XP_SURGE);
        if (level <= 0) {
            return;
        }
        boolean fromPlayerBottle = false;
        if (event.getSource() instanceof ExperienceOrb orb) {
            fromPlayerBottle = orb.getScoreboardTags().contains(TAG_PLAYER_XP_BOTTLE)
                || orb.isFromBottle()
                || orb.getSpawnReason() == ExperienceOrb.SpawnReason.EXP_BOTTLE;
        }
        int adjusted = BotanyCombatMath.computeXpSurgeAmount(raw, level, fromPlayerBottle);
        event.setAmount(adjusted);
    }

    private void pruneExpiredBottleImpacts(long now) {
        recentXpBottleImpacts.removeIf(imp -> imp.expiresAtMs() < now);
    }

    private boolean matchesRecentBottleImpact(Location loc, long now) {
        if (loc == null || loc.getWorld() == null || recentXpBottleImpacts.isEmpty()) {
            return false;
        }
        String world = loc.getWorld().getName();
        Iterator<XpBottleImpact> it = recentXpBottleImpacts.iterator();
        while (it.hasNext()) {
            XpBottleImpact imp = it.next();
            if (imp.expiresAtMs() < now) {
                continue;
            }
            if (!imp.world().equals(world)) {
                continue;
            }
            double dx = imp.x() - loc.getX();
            double dy = imp.y() - loc.getY();
            double dz = imp.z() - loc.getZ();
            if ((dx * dx + dy * dy + dz * dz) <= 9.0) {
                return true;
            }
        }
        return false;
    }

    // ==================== EVENTOS POSITIVOS: MEGA_FORTUNE (EventPriority.HIGH) ====================

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onVanillaBlockBreak(BlockBreakEvent event) {
        if (!event.isDropItems()) {
            return;
        }
        Player p = event.getPlayer();
        if (p.getGameMode() == GameMode.CREATIVE) {
            return;
        }
        int level = getActiveEffectLevel(p.getUniqueId(), BotanyEffect.MEGA_FORTUNE);
        if (level <= 0) {
            return;
        }
        Block block = event.getBlock();
        if (isCustomBlockSafe(block)) {
            return; // Maneja CustomBlockBreakEvent
        }
        if (!BotanyCombatMath.isMegaFortuneTargetBlock(block.getType().name(), null)) {
            return;
        }
        ItemStack tool = p.getInventory().getItemInMainHand();
        boolean hasSilkTouch = tool.getEnchantmentLevel(Enchantment.SILK_TOUCH) > 0;
        boolean isContainer = block.getState() instanceof InventoryHolder;
        boolean isPlayerPlaced = plugin.jobs() != null && plugin.jobs().isPlayerPlacedReadOnly(block);
        if (!BotanyCombatMath.isMegaFortuneEligible(hasSilkTouch, isContainer, isPlayerPlaced, null)) {
            return;
        }

        int extraCount = BotanyCombatMath.megaFortuneExtraDrops(level);
        Collection<ItemStack> drops = block.getDrops(tool, p);
        for (ItemStack drop : drops) {
            if (drop == null || drop.getType().isAir() || drop.getType() == block.getType()) {
                continue;
            }
            ItemStack extra = drop.clone();
            extra.setAmount(extraCount);
            block.getWorld().dropItemNaturally(block.getLocation().add(0.5, 0.3, 0.5), extra);
            block.getWorld().spawnParticle(Particle.HAPPY_VILLAGER, block.getLocation().add(0.5, 0.5, 0.5), 4, 0.25, 0.25, 0.25, 0.01);
            break;
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onCustomBlockBreak(CustomBlockBreakEvent event) {
        Player p = Bukkit.getPlayer(event.player().uuid());
        if (p == null || p.getGameMode() == GameMode.CREATIVE) {
            return;
        }
        int level = getActiveEffectLevel(p.getUniqueId(), BotanyEffect.MEGA_FORTUNE);
        if (level <= 0) {
            return;
        }
        String customBlockId = event.customBlock().id().asString();
        if (!BotanyCombatMath.isMegaFortuneTargetBlock(null, customBlockId)) {
            return;
        }
        Block block = event.bukkitBlock();
        ItemStack tool = p.getInventory().getItemInMainHand();
        boolean hasSilkTouch = tool.getEnchantmentLevel(Enchantment.SILK_TOUCH) > 0;
        boolean isContainer = block.getState() instanceof InventoryHolder;
        boolean isPlayerPlaced = plugin.jobs() != null && plugin.jobs().isPlayerPlacedReadOnly(block);
        if (!BotanyCombatMath.isMegaFortuneEligible(hasSilkTouch, isContainer, isPlayerPlaced, customBlockId)) {
            return;
        }

        String dropId = ForgeEffectMath.customOreDropId(customBlockId);
        if (dropId == null) {
            return;
        }
        int extraCount = BotanyCombatMath.megaFortuneExtraDrops(level);
        ItemStack extra = ItemUtil.buildItem(dropId, extraCount);
        if (!extra.getType().isAir()) {
            block.getWorld().dropItemNaturally(block.getLocation().add(0.5, 0.3, 0.5), extra);
            block.getWorld().spawnParticle(Particle.HAPPY_VILLAGER, block.getLocation().add(0.5, 0.5, 0.5), 4, 0.25, 0.25, 0.25, 0.01);
        }
    }

    // ==================== EVENTOS POSITIVOS: MEGA_LOOTING ====================

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onMobDeath(EntityDeathEvent event) {
        LivingEntity victim = event.getEntity();
        Player killer = victim.getKiller();
        if (killer == null) {
            return;
        }
        int level = getActiveEffectLevel(killer.getUniqueId(), BotanyEffect.MEGA_LOOTING);
        if (level <= 0) {
            return;
        }
        var tags = victim.getScoreboardTags();
        boolean isBossOrMinion = tags.contains("ctm_major_boss")
            || tags.contains("ctm_mini_boss")
            || tags.contains("ctm_boss_minion")
            || tags.contains("ctm_tunche_clone");
        boolean eligible = BotanyCombatMath.isMegaLootingEligibleEntity(
            victim instanceof Player,
            isBossOrMinion,
            RinconadaMobManager.isReinforcement(victim),
            RinconadaMobManager.isGrandReward(victim)
        );
        if (!eligible || event.getDrops().isEmpty()) {
            return;
        }

        List<ItemStack> snapshot = new ArrayList<>(event.getDrops().size());
        for (ItemStack item : event.getDrops()) {
            if (item != null && !item.getType().isAir()) {
                snapshot.add(item.clone());
            }
        }
        int extraRolls = BotanyCombatMath.megaLootingExtraRolls(level);
        for (int r = 0; r < extraRolls; r++) {
            for (ItemStack drop : snapshot) {
                event.getDrops().add(drop.clone());
            }
        }
    }

    // ==================== COMBATE: UNTOUCHABLE, GLASS_BONES, CRIT_FURY, BLOOD_THIRST ====================

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPlayerDamage(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player victim)) {
            return;
        }
        UUID uuid = victim.getUniqueId();
        var eco = plugin.economyConfig();

        // Protección piso 2.0 HP para FAST_POISON cuando !lethalWither
        if (event.getCause() == DamageCause.POISON
            && getCrashEffectLevel(uuid, BotanyEffect.FAST_POISON) > 0
            && (eco == null || !eco.botanyFastPoisonLethalWither())) {
            double postHp = victim.getHealth() - event.getFinalDamage();
            if (victim.getHealth() <= BotanyCombatMath.FAST_POISON_FLOOR_HP) {
                event.setCancelled(true);
                return;
            }
            if (postHp < BotanyCombatMath.FAST_POISON_FLOOR_HP) {
                event.setDamage(Math.max(0.0, victim.getHealth() - BotanyCombatMath.FAST_POISON_FLOOR_HP));
            }
        }

        int untouchableLvl = getActiveEffectLevel(uuid, BotanyEffect.UNTOUCHABLE);
        if (untouchableLvl > 0
            && event.getCause() != DamageCause.KILL
            && event.getCause() != DamageCause.SUICIDE) {
            boolean attackerIsPlayer = false;
            if (event instanceof EntityDamageByEntityEvent byEntity) {
                attackerIsPlayer = resolvePlayerAttacker(byEntity.getDamager()) != null;
            }
            boolean allowedInPvp = eco != null && eco.botanyUntouchableAllowedInPvp();
            if (BotanyCombatMath.shouldUntouchableCancelDamage(untouchableLvl, attackerIsPlayer, allowedInPvp)) {
                event.setCancelled(true);
                victim.getWorld().spawnParticle(Particle.END_ROD, victim.getLocation().add(0, 1.0, 0), 4, 0.3, 0.4, 0.3, 0.01);
                return;
            }
        }

        if (Boolean.TRUE.equals(internalSorocheDrain.get())) {
            return;
        }
        int glassBonesLvl = getCrashEffectLevel(uuid, BotanyEffect.GLASS_BONES);
        if (glassBonesLvl > 0) {
            event.setDamage(BotanyCombatMath.computeGlassBonesDamage(event.getDamage(), glassBonesLvl));
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onCritFuryHit(EntityDamageByEntityEvent event) {
        if (ForgeEffectMath.isReflectingThorns()) {
            return;
        }
        if (!(event.getDamager() instanceof Player attacker) || !(event.getEntity() instanceof LivingEntity target)) {
            return;
        }
        int critLvl = getActiveEffectLevel(attacker.getUniqueId(), BotanyEffect.CRIT_FURY);
        if (critLvl <= 0) {
            return;
        }
        if (plugin.weapons() != null && !plugin.weapons().canAffectTarget(attacker, target)) {
            return;
        }
        var eco = plugin.economyConfig();
        double pvpMult = eco != null ? eco.botanyPvpCritFuryMultiplier() : BotanyCombatMath.DEFAULT_PVP_CRIT_FURY_MULTIPLIER;
        double nextDmg = BotanyCombatMath.computeCritFuryDamage(
            event.getDamage(), critLvl, target instanceof Player, pvpMult
        );
        event.setDamage(nextDmg);
        target.getWorld().spawnParticle(Particle.CRIT, target.getLocation().add(0, 1.0, 0), 10, 0.3, 0.35, 0.3, 0.1);
        attacker.getWorld().playSound(target.getLocation(), Sound.ENTITY_PLAYER_ATTACK_CRIT, SoundCategory.PLAYERS, 0.8f, 1.1f);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBloodThirstPostDamage(EntityDamageByEntityEvent event) {
        if (ForgeEffectMath.isReflectingThorns() || event.getFinalDamage() <= 0.0) {
            return;
        }
        if (!(event.getDamager() instanceof Player attacker) || !(event.getEntity() instanceof LivingEntity target)) {
            return;
        }
        int bloodLvl = getActiveEffectLevel(attacker.getUniqueId(), BotanyEffect.BLOOD_THIRST);
        if (bloodLvl <= 0 || attacker.isDead()) {
            return;
        }
        if (plugin.weapons() != null && !plugin.weapons().canAffectTarget(attacker, target)) {
            return;
        }
        AttributeInstance maxAttr = attacker.getAttribute(Attribute.MAX_HEALTH);
        double maxHp = maxAttr != null ? maxAttr.getValue() : 20.0;
        double nextHp = BotanyCombatMath.computeBloodThirstTargetHealth(
            event.getFinalDamage(), bloodLvl, attacker.getHealth(), maxHp
        );
        if (nextHp > attacker.getHealth()) {
            attacker.setHealth(nextHp);
            attacker.getWorld().spawnParticle(Particle.HEART, attacker.getLocation().add(0, 1.1, 0), 2, 0.25, 0.25, 0.25, 0.01);
        }
    }

    // ==================== BAJÓN: BLOQUEO DE SPRINT (LEAD_BODY) ====================

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onToggleSprint(PlayerToggleSprintEvent event) {
        if (!event.isSprinting()) {
            return;
        }
        Player p = event.getPlayer();
        if (getCrashEffectLevel(p.getUniqueId(), BotanyEffect.LEAD_BODY) > 0) {
            event.setCancelled(true);
            p.setSprinting(false);
        }
    }

    // ==================== UTILIDADES INTERNAS ====================

    private DurationLookup durationLookup() {
        var eco = plugin.economyConfig();
        return eco != null
            ? eco::botanyEffectDurationSeconds
            : (effect, level) -> 15;
    }

    private void persistState(UUID uuid, PlayerBotanyState state) {
        if (uuid == null || state == null) return;
        botanyRepo.upsertPlayerState(new BotanyPlayerStateRecord(
            uuid,
            state.activeUntil(),
            state.crashUntil(),
            state.toleranceUntil(),
            BotanyCombatMath.encodeActivePayload(state),
            BotanyCombatMath.encodeCrashPayload(state)
        ));
    }

    private void sendTripActionBar(Player p, PlayerBotanyState state, long now) {
        long remSec = Math.max(1L, (state.activeUntil() - now + 999L) / 1000L);
        String prefix = state.overdose()
            ? "<#FACC15>☣ SOBREDOSIS <#94A3B8>(" + remSec + "s): "
            : "<#4ADE80>🌿 Viaje <#94A3B8>(" + remSec + "s): ";
        p.sendActionBar(TextUtil.mm(prefix + "<#86EFAC>" + formatEffectSummary(state.activeEffects(), now)));
    }

    private void sendCrashActionBar(Player p, PlayerBotanyState state, long now) {
        long remSec = Math.max(1L, (state.crashUntil() - now + 999L) / 1000L);
        String prefix = state.overdose()
            ? "<#EF4444>💀 BAJÓN ×2 <#94A3B8>(" + remSec + "s): "
            : "<#F87171>💀 Bajón <#94A3B8>(" + remSec + "s): ";
        p.sendActionBar(TextUtil.mm(prefix + "<#FCA5A5>" + formatEffectSummary(state.crashEffects(), now)));
    }

    private static String formatEffectSummary(Map<BotanyEffect, TimedEffect> effects, long now) {
        if (effects == null || effects.isEmpty()) {
            return "Ninguno";
        }
        StringBuilder sb = new StringBuilder();
        for (TimedEffect te : effects.values()) {
            if (te.untilMs() <= now) continue;
            if (!sb.isEmpty()) sb.append(" · ");
            sb.append(te.effect().displayName()).append(' ').append(BotanyEffect.romanLevel(te.level()));
        }
        return sb.isEmpty() ? "Ninguno" : sb.toString();
    }

    private static void applyPotionIfStronger(Player p, PotionEffectType type, int durationTicks, int amplifier) {
        PotionEffect existing = p.getPotionEffect(type);
        if (existing != null && existing.getAmplifier() > amplifier) {
            return;
        }
        p.addPotionEffect(new PotionEffect(type, durationTicks, amplifier, true, false, true));
    }

    private static Player resolvePlayerAttacker(Entity damager) {
        if (damager instanceof Player p) {
            return p;
        }
        if (damager instanceof Projectile proj && proj.getShooter() instanceof Player p) {
            return p;
        }
        if (damager instanceof AreaEffectCloud cloud && cloud.getSource() instanceof Player p) {
            return p;
        }
        if (damager instanceof TNTPrimed tnt && tnt.getSource() instanceof Player p) {
            return p;
        }
        return null;
    }

    private static boolean isCustomBlockSafe(Block b) {
        try {
            return CraftEngineBlocks.isCustomBlock(b);
        } catch (Throwable ignored) {
            return false;
        }
    }
}
