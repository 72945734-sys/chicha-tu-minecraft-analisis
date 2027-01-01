package com.elfr8d.chichatuminecraft.boss;

import com.elfr8d.chichatuminecraft.ChichaTuMinecraftCore;
import com.elfr8d.chichatuminecraft.sorcery.core.RuneInstruction;
import com.elfr8d.chichatuminecraft.sorcery.core.RuneType;
import com.elfr8d.chichatuminecraft.sorcery.core.SorceryElement;
import com.elfr8d.chichatuminecraft.sorcery.core.SorceryRecipeCatalog;
import com.elfr8d.chichatuminecraft.sorcery.runtime.SorceryMetadata;
import com.elfr8d.chichatuminecraft.util.ItemUtil;
import com.elfr8d.chichatuminecraft.util.TextUtil;
import net.kyori.adventure.bossbar.BossBar;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Stray;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityShootBowEvent;
import org.bukkit.event.entity.EntityTargetLivingEntityEvent;
import org.bukkit.event.vehicle.VehicleEnterEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Boss combat AI, telegraphed skills (0.65s-1.3s), dynamic BossBar, 20-minute inactivity despawn,
 * and instanced loot (>=5% damage threshold) routed to inventory or /recompensas SQLite table (Spec 03).
 */
public final class BossCombatManager implements Listener {

    private final ChichaTuMinecraftCore plugin;
    private final BossSpawnManager spawnManager;
    private final Map<UUID, BossState> states = new ConcurrentHashMap<>();
    private BukkitTask aiTask;

    private static final class BossState {
        final UUID entityUuid;
        final BossSpawnManager.BossSpec spec;
        final BossBar bossBar;
        final UUID privateOwnerUuid;
        final Set<UUID> attackers = ConcurrentHashMap.newKeySet();
        final Map<UUID, Double> damageByPlayer = new ConcurrentHashMap<>();
        final Map<String, Long> skillCooldowns = new ConcurrentHashMap<>();
        long lastCombatMs;
        boolean phase2Triggered = false;
        boolean phase3Triggered = false;
        boolean summonTriggered = false;

        BossState(UUID entityUuid, BossSpawnManager.BossSpec spec, UUID privateOwnerUuid) {
            this.entityUuid = entityUuid;
            this.spec = spec;
            this.privateOwnerUuid = privateOwnerUuid;
            this.lastCombatMs = System.currentTimeMillis();
            BossBar.Color color = privateOwnerUuid != null ? BossBar.Color.PURPLE
                : (spec.major() ? BossBar.Color.YELLOW : BossBar.Color.BLUE);
            String titlePrefix = privateOwnerUuid != null ? "<#F59E0B>⚔ [Duelo] " : "<#FACC15><bold>";
            this.bossBar = BossBar.bossBar(TextUtil.mm(titlePrefix + spec.displayName()), 1.0f, color, BossBar.Overlay.NOTCHED_10);
        }
    }

    public BossCombatManager(ChichaTuMinecraftCore plugin, BossSpawnManager spawnManager) {
        this.plugin = plugin;
        this.spawnManager = spawnManager;
    }

    public void start() {
        aiTask = Bukkit.getScheduler().runTaskTimer(plugin, this::tickBosses, 20L, 20L);
    }

    public void stop() {
        if (aiTask != null) {
            aiTask.cancel();
            aiTask = null;
        }
        for (BossState st : states.values()) {
            for (Player p : Bukkit.getOnlinePlayers()) {
                p.hideBossBar(st.bossBar);
            }
        }
        states.clear();
    }

    public void registerActiveBoss(LivingEntity entity, BossSpawnManager.BossSpec spec) {
        entity.setGlowing(true);
        states.put(entity.getUniqueId(), new BossState(entity.getUniqueId(), spec, null));
    }

    public void registerPersonalBoss(LivingEntity entity, BossSpawnManager.BossSpec spec, UUID ownerUuid) {
        entity.setGlowing(true);
        states.put(entity.getUniqueId(), new BossState(entity.getUniqueId(), spec, ownerUuid));
    }

    public UUID getPersonalBossOwner(UUID entityUuid) {
        if (entityUuid == null) return null;
        BossState st = states.get(entityUuid);
        return st != null ? st.privateOwnerUuid : null;
    }

    public void forceDespawnPersonalBoss(UUID entityUuid) {
        if (entityUuid == null) return;
        BossState st = states.remove(entityUuid);
        if (st != null) {
            for (Player p : Bukkit.getOnlinePlayers()) {
                p.hideBossBar(st.bossBar);
            }
            spawnManager.unregisterBoss(entityUuid, st.spec.id());
        }
        Entity raw = Bukkit.getEntity(entityUuid);
        if (raw != null && raw.isValid()) {
            raw.remove();
        }
    }

    public static boolean canSkillAffectPlayer(boolean hasLineOfSight, boolean hasDamagedBoss) {
        return hasLineOfSight || hasDamagedBoss;
    }

    public static boolean canSkillAffectPlayer(UUID playerId, boolean hasLineOfSight, Set<UUID> attackers) {
        if (hasLineOfSight) return true;
        return playerId != null && attackers != null && attackers.contains(playerId);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBossEnterVehicle(VehicleEnterEvent event) {
        if (states.containsKey(event.getEntered().getUniqueId())) {
            event.setCancelled(true); // Anti-cheese: bosses cannot be trapped in boats/minecarts
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBossDamaged(EntityDamageEvent event) {
        BossState st = states.get(event.getEntity().getUniqueId());
        if (st == null) return;

        // Unified anti-cheese environmental immunities for all bosses
        EntityDamageEvent.DamageCause cause = event.getCause();
        if (cause == EntityDamageEvent.DamageCause.FALL
                || cause == EntityDamageEvent.DamageCause.SUFFOCATION
                || cause == EntityDamageEvent.DamageCause.DROWNING
                || cause == EntityDamageEvent.DamageCause.CRAMMING
                || cause == EntityDamageEvent.DamageCause.FREEZE
                || cause == EntityDamageEvent.DamageCause.LAVA
                || cause == EntityDamageEvent.DamageCause.FIRE
                || cause == EntityDamageEvent.DamageCause.FIRE_TICK
                || cause == EntityDamageEvent.DamageCause.HOT_FLOOR
                || cause == EntityDamageEvent.DamageCause.BLOCK_EXPLOSION) {
            event.setCancelled(true);
            return;
        }
        if (st.spec.id().equals("amaru") && cause == EntityDamageEvent.DamageCause.LIGHTNING) {
            event.setCancelled(true);
            return;
        }

        if (event instanceof EntityDamageByEntityEvent edbe) {
            Player attacker = resolveAttacker(edbe.getDamager());
            if (st.privateOwnerUuid != null && (attacker == null || !attacker.getUniqueId().equals(st.privateOwnerUuid))) {
                event.setCancelled(true);
                if (attacker != null) {
                    attacker.sendActionBar(TextUtil.mm("<#F87171>⚔ Este jefe es una invocación privada de otro Cazador."));
                }
                return;
            }
            if (attacker != null) {
                st.lastCombatMs = System.currentTimeMillis();
                st.attackers.add(attacker.getUniqueId());
                st.damageByPlayer.merge(attacker.getUniqueId(), event.getFinalDamage(), Double::sum);
            }
        }
        if (event.getEntity() instanceof LivingEntity le && !le.isGlowing()) {
            le.setGlowing(true);
            spawnManager.syncBetterModelGlow(le, st.spec);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBossTarget(EntityTargetLivingEntityEvent event) {
        if (!(event.getTarget() instanceof Player target)) return;
        BossState st = states.get(event.getEntity().getUniqueId());
        if (st == null || !(event.getEntity() instanceof LivingEntity boss)) return;
        if (st.privateOwnerUuid != null && !target.getUniqueId().equals(st.privateOwnerUuid)) {
            event.setCancelled(true);
            return;
        }
        if (!canSkillAffectPlayer(target.getUniqueId(), boss.hasLineOfSight(target), st.attackers)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBossBowShoot(EntityShootBowEvent event) {
        LivingEntity shooter = event.getEntity();
        if (states.containsKey(shooter.getUniqueId())
                || shooter.getScoreboardTags().contains("ctm_major_boss")
                || shooter.getScoreboardTags().contains("ctm_mini_boss")
                || shooter.getScoreboardTags().contains("ctm_boss_minion")
                || shooter.getScoreboardTags().contains("ctm_tunche_clone")) {
            event.setCancelled(true);
            BossSpawnManager.stripRangedBehavior(shooter);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onTuncheCloneHit(EntityDamageByEntityEvent event) {
        if (event.getEntity().getScoreboardTags().contains("ctm_tunche_clone")) {
            Player hitter = resolveAttacker(event.getDamager());
            Location loc = event.getEntity().getLocation();
            LivingEntity clone = event.getEntity() instanceof LivingEntity le ? le : null;
            loc.getWorld().spawnParticle(Particle.SNOWFLAKE, loc.clone().add(0, 1, 0), 25, 0.8, 0.8, 0.8, 0.08);
            for (Entity e : loc.getWorld().getNearbyEntities(loc, 3.0, 2.5, 3.0)) {
                if (e instanceof Player p && (p.equals(hitter) || (clone != null && clone.hasLineOfSight(p)))) {
                    p.damage(4.0);
                }
            }
            event.getEntity().remove();
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onBossDeath(EntityDeathEvent event) {
        LivingEntity entity = event.getEntity();
        BossState st = states.remove(entity.getUniqueId());
        if (st == null) return;

        event.getDrops().clear(); // Pure instanced loot — zero floor stealing!
        spawnManager.unregisterBoss(entity.getUniqueId(), st.spec.id());
        spawnManager.playModelAnimation(entity, "death");
        entity.getWorld().playSound(entity.getLocation(), st.spec.soundPrefix() + ".death", SoundCategory.HOSTILE, 2.0f, 1.0f);

        for (Player p : Bukkit.getOnlinePlayers()) {
            p.hideBossBar(st.bossBar);
        }

        double totalDmg = st.damageByPlayer.values().stream().mapToDouble(Double::doubleValue).sum();
        double threshold = Math.max(0.08, plugin.getConfig().getDouble("bosses.loot_damage_threshold", 0.08));

        List<Map.Entry<UUID, Double>> ranked = st.damageByPlayer.entrySet().stream()
            .filter(e -> totalDmg > 0 && (e.getValue() / totalDmg) >= threshold)
            .sorted((a, b) -> Double.compare(b.getValue(), a.getValue()))
            .toList();

        List<String> winners = new ArrayList<>();
        for (int idx = 0; idx < ranked.size(); idx++) {
            var entry = ranked.get(idx);
            double share = entry.getValue() / totalDmg;
            UUID pid = entry.getKey();
            Player p = Bukkit.getPlayer(pid);
            winners.add(p != null ? p.getName() : pid.toString().substring(0, 8));

            boolean getsMajorCore = (idx < 2 && share >= 0.10);
            recordKillStat(pid, st.spec);
            grantInstancedLoot(pid, p, st.spec, share, getsMajorCore);
        }

        if (st.privateOwnerUuid != null) {
            if (plugin.hunterSummons() != null) {
                plugin.hunterSummons().onPersonalBossDefeated(entity.getUniqueId(), st.privateOwnerUuid, st.spec);
            }
            Player owner = Bukkit.getPlayer(st.privateOwnerUuid);
            if (owner != null && owner.isOnline()) {
                owner.sendMessage(TextUtil.msg("<#4ADE80>🏆 ¡Derrotaste tu invocación privada de <#FACC15>" + st.spec.displayName() + "<#4ADE80>! Revisa <#38BDF8>/recompensas<#4ADE80>."));
            }
        } else if (st.spec.major()) {
            Bukkit.broadcast(TextUtil.msg("<#4ADE80>🏆 ¡<#FACC15>" + st.spec.displayName()
                + " <#4ADE80>ha sido derrotado! <#CBD5E1>Botín instanciado entregado a: <#F8FAFC>"
                + (winners.isEmpty() ? "Nadie" : String.join(", ", winners))));
        }
    }

    private void recordKillStat(UUID pid, BossSpawnManager.BossSpec spec) {
        switch (spec.id()) {
            case "el_muki" -> plugin.db().incrementPlayerInt(pid, "muki_kills", 1);
            case "el_tunche" -> plugin.db().incrementPlayerInt(pid, "tunche_kills", 1);
            case "amaru" -> plugin.db().incrementPlayerInt(pid, "amaru_kills", 1);
            default -> plugin.db().incrementPlayerInt(pid, "mini_boss_kills", 1);
        }
    }

    private void grantInstancedLoot(UUID pid, Player onlinePlayer, BossSpawnManager.BossSpec spec,
                                    double share, boolean getsMajorCore) {
        ThreadLocalRandom rng = ThreadLocalRandom.current();
        double basePool;
        List<Map.Entry<String, Integer>> items = new ArrayList<>();
        List<org.bukkit.inventory.ItemStack> specialStacks = new ArrayList<>();

        switch (spec.id()) {
            case "el_muki" -> {
                basePool = rng.nextInt(2000, 3001);
                items.add(Map.entry("ctm:osmium_ingot", rng.nextInt(1, 3)));
                if (getsMajorCore) items.add(Map.entry("ctm:muki_osmium_heart", 1));
                if (rng.nextDouble() < 0.35) items.add(Map.entry("ctm:iridium_ingot", 1));
                if (getsMajorCore && rng.nextDouble() < 0.15) items.add(Map.entry("ctm:smithing_template_andino", 1));
                if (rng.nextDouble() < 0.50) {
                    RuneType[] pool = {RuneType.IMPULSAR, RuneType.ALTERAR_BLOQUE, RuneType.REPETIR};
                    specialStacks.add(SorceryMetadata.buildRuneItem(RuneInstruction.defaultFor(pool[rng.nextInt(pool.length)], rng.nextBoolean() ? 3 : 4)));
                }
                if (rng.nextDouble() < 0.30) items.add(Map.entry(SorceryRecipeCatalog.OSMIUM_RUNE_PLATE, rng.nextInt(1, 3)));
            }
            case "el_tunche" -> {
                basePool = rng.nextInt(2800, 4001);
                if (getsMajorCore) items.add(Map.entry("ctm:tunche_whistling_soul", 1));
                if (rng.nextDouble() < 0.80) items.add(Map.entry("ctm:titanium_ingot", rng.nextInt(2, 4)));
                if (rng.nextDouble() < 0.45) items.add(Map.entry("ctm:iridium_ingot", 1));
                if (getsMajorCore && rng.nextDouble() < 0.20) items.add(Map.entry("ctm:smithing_template_andino", 1));
                if (rng.nextDouble() < 0.50) {
                    RuneType[] pool = {RuneType.DANO_HIELO, RuneType.ESTADO, RuneType.SI};
                    specialStacks.add(SorceryMetadata.buildRuneItem(RuneInstruction.defaultFor(pool[rng.nextInt(pool.length)], rng.nextBoolean() ? 3 : 4)));
                }
                if (rng.nextDouble() < 0.25) specialStacks.add(SorceryMetadata.buildEssenceItem(SorceryElement.UMBRA, 3));
            }
            case "amaru" -> {
                basePool = rng.nextInt(4000, 5501);
                if (getsMajorCore) items.add(Map.entry("ctm:amaru_scale", rng.nextInt(1, 3)));
                if (rng.nextDouble() < 0.65) items.add(Map.entry("ctm:iridium_ingot", rng.nextInt(1, 2)));
                if (getsMajorCore && rng.nextDouble() < 0.35) items.add(Map.entry("ctm:smithing_template_andino", 1));
                if (rng.nextDouble() < 0.50) items.add(Map.entry("ctm:inca_kola", 2));
                if (rng.nextDouble() < 0.60) {
                    RuneType[] pool = {RuneType.AL_IMPACTAR, RuneType.EXPLOSION, RuneType.DANO_RAYO};
                    specialStacks.add(SorceryMetadata.buildRuneItem(RuneInstruction.defaultFor(pool[rng.nextInt(pool.length)], rng.nextBoolean() ? 4 : 5)));
                }
                if (rng.nextDouble() < 0.25) items.add(Map.entry(SorceryRecipeCatalog.IRIDIUM_RUNE_PLATE, 1));
            }
            case "chullachaqui" -> {
                basePool = rng.nextInt(400, 701);
                items.add(Map.entry(SorceryRecipeCatalog.CHULLACHAQUI_ROOT, 1));
                if (rng.nextDouble() < 0.85) items.add(Map.entry("ctm:cobalt_ingot", rng.nextInt(2, 4)));
                if (rng.nextDouble() < 0.40) items.add(Map.entry("ctm:mate_de_coca", 1));
                if (rng.nextDouble() < 0.35) {
                    RuneType rt = rng.nextBoolean() ? RuneType.APOYO : RuneType.BLOQUE_TEMPORAL;
                    specialStacks.add(SorceryMetadata.buildRuneItem(RuneInstruction.defaultFor(rt, 2)));
                }
            }
            case "supay_azufre" -> {
                basePool = rng.nextInt(700, 1101);
                if (rng.nextDouble() < 0.70) items.add(Map.entry("ctm:sulfur_catalyst", 1));
                if (rng.nextDouble() < 0.50) items.add(Map.entry("ctm:tungsten_ingot", rng.nextInt(1, 3)));
                if (rng.nextDouble() < 0.40) {
                    RuneType[] pool = {RuneType.DANO_FUEGO, RuneType.EXPLOSION, RuneType.SI};
                    specialStacks.add(SorceryMetadata.buildRuneItem(RuneInstruction.defaultFor(pool[rng.nextInt(pool.length)], rng.nextBoolean() ? 2 : 3)));
                }
            }
            default -> { // centinela_vacio
                basePool = rng.nextInt(1000, 1501);
                items.add(Map.entry(SorceryRecipeCatalog.VOID_SENTINEL_SHARD, 1));
                if (rng.nextDouble() < 0.75) items.add(Map.entry("ctm:osmium_ingot", rng.nextInt(1, 3)));
                if (rng.nextDouble() < 0.20) items.add(Map.entry("ctm:iridium_ingot", 1));
                if (rng.nextDouble() < 0.40) {
                    RuneType rt = rng.nextBoolean() ? RuneType.TELETRANSPORTAR : RuneType.GUARDAR_MEM;
                    specialStacks.add(SorceryMetadata.buildRuneItem(RuneInstruction.defaultFor(rt, rng.nextBoolean() ? 2 : 3)));
                }
            }
        }

        // Scale Soles proportionally to damage contribution (floor 20% for qualified participants)
        double soles = Math.round(basePool * Math.max(0.20, Math.min(1.0, share)));

        plugin.eco().deposit(Bukkit.getOfflinePlayer(pid), soles);
        // 100% of boss drops go directly to /recompensas SQLite vault (safe, instanced, zero floor theft!)
        for (var drop : items) {
            plugin.db().addPendingReward(pid, spec.displayName(), drop.getKey(), drop.getValue());
        }
        for (var stack : specialStacks) {
            String cid = ItemUtil.getCustomId(stack);
            plugin.db().addPendingReward(pid, spec.displayName(), cid != null ? cid : stack.getType().name(), stack.getAmount(), ItemUtil.serializeBase64(stack));
        }

        int totalDrops = items.size() + specialStacks.size();
        if (onlinePlayer != null && onlinePlayer.isOnline()) {
            onlinePlayer.sendMessage(TextUtil.msg("<#4ADE80>🎁 Botín de <#FACC15>" + spec.displayName()
                + "<#4ADE80>: +" + TextUtil.formatSoles(soles)
                + " <#38BDF8>y " + totalDrops + " recompensa(s) guardadas en <#FACC15>/recompensas<#38BDF8>."));
        }
    }

    private void tickBosses() {
        long now = System.currentTimeMillis();
        long despawnMs = plugin.getConfig().getLong("bosses.inactivity_despawn_ms", 1_200_000L);

        for (BossState st : new ArrayList<>(states.values())) {
            Entity raw = Bukkit.getEntity(st.entityUuid);
            if (!(raw instanceof LivingEntity boss) || !boss.isValid() || boss.isDead()) {
                states.remove(st.entityUuid);
                spawnManager.unregisterBoss(st.entityUuid, st.spec.id());
                for (Player p : Bukkit.getOnlinePlayers()) p.hideBossBar(st.bossBar);
                continue;
            }

            // 20-minute inactivity despawn
            if (now - st.lastCombatMs >= despawnMs) {
                boss.remove();
                states.remove(st.entityUuid);
                spawnManager.unregisterBoss(st.entityUuid, st.spec.id());
                for (Player p : Bukkit.getOnlinePlayers()) p.hideBossBar(st.bossBar);
                if (st.spec.major()) {
                    Bukkit.broadcast(TextUtil.msg("<#94A3B8>⏳ " + st.spec.displayName() + " se retiró tras 20 minutos de inactividad."));
                }
                continue;
            }

            // Ensure Glowing remains active throughout combat
            if (!boss.isGlowing()) {
                boss.setGlowing(true);
                spawnManager.syncBetterModelGlow(boss, st.spec);
            }

            // Update BossBar progress & viewers within 64 blocks
            var hpAttr = boss.getAttribute(Attribute.MAX_HEALTH);
            double maxHp = hpAttr != null ? hpAttr.getValue() : st.spec.baseHp();
            float ratio = (float) Math.max(0.0, Math.min(1.0, boss.getHealth() / maxHp));
            st.bossBar.progress(ratio);

            List<Player> nearby = new ArrayList<>();
            for (Player p : Bukkit.getOnlinePlayers()) {
                if (st.privateOwnerUuid != null && !p.getUniqueId().equals(st.privateOwnerUuid)) {
                    p.hideBossBar(st.bossBar);
                    continue;
                }
                if (p.getWorld().equals(boss.getWorld()) && p.getLocation().distanceSquared(boss.getLocation()) <= 64.0 * 64.0) {
                    p.showBossBar(st.bossBar);
                    if (!p.isDead() && p.getGameMode() == org.bukkit.GameMode.SURVIVAL
                            && (st.privateOwnerUuid != null || canSkillAffectPlayer(p.getUniqueId(), boss.hasLineOfSight(p), st.attackers))) {
                        nearby.add(p);
                    }
                } else {
                    p.hideBossBar(st.bossBar);
                }
            }
            if (nearby.isEmpty()) continue;

            runBossAi(boss, st, ratio, nearby, now);
        }
    }

    private void runBossAi(LivingEntity boss, BossState st, float hpRatio, List<Player> targets, long now) {
        World w = boss.getWorld();
        Location origin = boss.getLocation();
        Player primary = targets.get(ThreadLocalRandom.current().nextInt(targets.size()));

        switch (st.spec.id()) {
            case "el_muki" -> {
                if (hpRatio <= 0.50f && !st.summonTriggered) {
                    st.summonTriggered = true;
                    w.playSound(origin, "ctm:boss.muki.phase_change", SoundCategory.HOSTILE, 1.5f, 1.0f);
                    w.playSound(origin, "ctm:boss.muki.summon", SoundCategory.HOSTILE, 1.5f, 1.0f);
                    spawnManager.playModelAnimation(boss, "summon");
                    for (int i = 0; i < 3; i++) {
                        Location mLoc = origin.clone().add(ThreadLocalRandom.current().nextDouble(-3, 3), 0, ThreadLocalRandom.current().nextDouble(-3, 3));
                        Stray minion = (Stray) w.spawnEntity(mLoc, EntityType.STRAY);
                        minion.setSilent(true);
                        minion.addScoreboardTag("ctm_boss_minion");
                        BossSpawnManager.stripRangedBehavior(minion);
                        minion.customName(TextUtil.mm("<#22D3EE>Minero Corrupto"));
                        minion.setCustomNameVisible(true);
                        var mh = minion.getAttribute(Attribute.MAX_HEALTH);
                        if (mh != null) { mh.setBaseValue(24.0); minion.setHealth(24.0); }
                    }
                } else if (hpRatio <= 0.50f && skillReady(st, "stalactites", now)) {
                    st.skillCooldowns.put("stalactites", now + 12_000L);
                    w.playSound(origin, "ctm:boss.muki.telegraph", SoundCategory.HOSTILE, 1.4f, 0.9f);
                    List<Location> spots = new ArrayList<>();
                    for (int i = 0; i < 5; i++) {
                        Player tp = targets.get(i % targets.size());
                        Location s = tp.getLocation().clone().add(ThreadLocalRandom.current().nextDouble(-2.5, 2.5), 0, ThreadLocalRandom.current().nextDouble(-2.5, 2.5));
                        spots.add(s);
                        drawRing(s, 2.2, Particle.FLAME);
                    }
                    Bukkit.getScheduler().runTaskLater(plugin, () -> {
                        if (!boss.isValid() || boss.isDead()) return;
                        w.playSound(origin, "ctm:boss.muki.attack", SoundCategory.HOSTILE, 1.4f, 0.85f);
                        for (Location s : spots) {
                            w.spawnParticle(Particle.EXPLOSION, s.clone().add(0, 1, 0), 2, 0.3, 0.3, 0.3, 0.01);
                            damagePlayersInRadius(boss, st, s, 2.2, 10.0, true);
                        }
                    }, 22L); // 1.1s telegraph
                } else if (skillReady(st, "slam", now)) {
                    st.skillCooldowns.put("slam", now + 7_000L);
                    spawnManager.playModelAnimation(boss, "slam");
                    w.playSound(origin, "ctm:boss.muki.telegraph", SoundCategory.HOSTILE, 1.4f, 1.0f);
                    drawRing(origin, 6.5, Particle.SOUL_FIRE_FLAME);
                    Bukkit.getScheduler().runTaskLater(plugin, () -> {
                        if (!boss.isValid() || boss.isDead()) return;
                        w.playSound(boss.getLocation(), "ctm:boss.muki.slam", SoundCategory.HOSTILE, 1.6f, 1.0f);
                        drawRing(boss.getLocation(), 6.5, Particle.EXPLOSION);
                        damagePlayersInRadius(boss, st, boss.getLocation(), 6.5, 9.0, true);
                    }, 16L); // 0.8s telegraph
                } else if (skillReady(st, "flash", now)) {
                    st.skillCooldowns.put("flash", now + 14_000L);
                    spawnManager.playModelAnimation(boss, "lantern_flash");
                    w.playSound(origin, "ctm:boss.muki.telegraph", SoundCategory.HOSTILE, 1.3f, 1.2f);
                    w.spawnParticle(Particle.FLASH, origin.clone().add(0, 1.6, 0), 2, org.bukkit.Color.fromRGB(0x54, 0xEC, 0xFF));
                    Bukkit.getScheduler().runTaskLater(plugin, () -> {
                        if (!boss.isValid() || boss.isDead()) return;
                        for (Player p : targets) {
                            if (p.isOnline() && p.getWorld().equals(w)
                                    && p.getLocation().distanceSquared(boss.getLocation()) <= 64.0
                                    && canSkillAffectPlayer(p.getUniqueId(), boss.hasLineOfSight(p), st.attackers)) {
                                p.addPotionEffect(new PotionEffect(PotionEffectType.BLINDNESS, 50, 0));
                                p.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 60, 0));
                            }
                        }
                    }, 14L); // 0.7s telegraph
                }
            }
            case "el_tunche" -> {
                if (hpRatio <= 0.50f && !st.phase2Triggered) {
                    st.phase2Triggered = true;
                    w.playSound(origin, "ctm:boss.tunche.phase_change", SoundCategory.HOSTILE, 1.6f, 1.0f);
                }
                if (hpRatio <= 0.50f && skillReady(st, "mirage", now)) {
                    st.skillCooldowns.put("mirage", now + 20_000L);
                    w.playSound(origin, "ctm:boss.tunche.whistle", SoundCategory.HOSTILE, 1.8f, 1.1f);
                    w.spawnParticle(Particle.LARGE_SMOKE, origin.clone().add(0, 1, 0), 20, 0.8, 1.0, 0.8, 0.03);
                    for (int i = 0; i < 2; i++) {
                        Stray clone = (Stray) w.spawnEntity(origin.clone().add(i == 0 ? 3 : -3, 0, 2), EntityType.STRAY);
                        clone.setSilent(true);
                        clone.customName(TextUtil.mm("<#38BDF8>Espejismo del Tunche"));
                        clone.addScoreboardTag("ctm_tunche_clone");
                        BossSpawnManager.stripRangedBehavior(clone);
                        var ch = clone.getAttribute(Attribute.MAX_HEALTH);
                        if (ch != null) { ch.setBaseValue(1.0); clone.setHealth(1.0); }
                    }
                } else if (skillReady(st, "dash", now)) {
                    st.skillCooldowns.put("dash", now + 9_000L);
                    spawnManager.playModelAnimation(boss, "whistle");
                    w.playSound(origin, "ctm:boss.tunche.whistle", SoundCategory.HOSTILE, 2.0f, 1.0f);
                    Location targetLoc = primary.getLocation().clone();
                    Vector dir = targetLoc.toVector().subtract(origin.toVector()).setY(0).normalize();
                    for (double d = 1; d <= 10; d += 1.0) {
                        w.spawnParticle(Particle.SOUL, origin.clone().add(dir.clone().multiply(d)).add(0, 1, 0), 3, 0.15, 0.15, 0.15, 0.01);
                    }
                    Bukkit.getScheduler().runTaskLater(plugin, () -> {
                        if (!boss.isValid() || boss.isDead()) return;
                        spawnManager.playModelAnimation(boss, "dash");
                        boss.setVelocity(dir.clone().multiply(1.7).setY(0.15));
                        w.playSound(boss.getLocation(), "ctm:boss.tunche.attack", SoundCategory.HOSTILE, 1.5f, 1.0f);
                        for (Player p : targets) {
                            if (p.isOnline() && p.getWorld().equals(w)
                                    && p.getLocation().distanceSquared(targetLoc) <= 9.0
                                    && canSkillAffectPlayer(p.getUniqueId(), boss.hasLineOfSight(p), st.attackers)) {
                                p.damage(11.0, boss);
                                p.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 60, 1));
                            }
                        }
                    }, 18L); // 0.9s telegraph
                } else if (skillReady(st, "frost_mist", now)) {
                    st.skillCooldowns.put("frost_mist", now + 13_000L);
                    spawnManager.playModelAnimation(boss, "scythe_arc");
                    Location mistCenter = primary.getLocation().clone();
                    drawRing(mistCenter, 5.0, Particle.SNOWFLAKE);
                    for (int sec = 1; sec <= 5; sec++) {
                        Bukkit.getScheduler().runTaskLater(plugin, () -> {
                            if (!boss.isValid() || boss.isDead()) return;
                            drawRing(mistCenter, 5.0, Particle.SNOWFLAKE);
                            for (Player p : targets) {
                                if (p.isOnline() && p.getWorld().equals(w)
                                        && p.getLocation().distanceSquared(mistCenter) <= 25.0
                                        && canSkillAffectPlayer(p.getUniqueId(), boss.hasLineOfSight(p), st.attackers)) {
                                    p.damage(2.0, boss);
                                    p.setFreezeTicks(Math.min(p.getMaxFreezeTicks(), p.getFreezeTicks() + 40));
                                }
                            }
                        }, 14L + sec * 20L);
                    }
                }
            }
            case "amaru" -> {
                if (hpRatio <= 0.60f && !st.phase2Triggered) {
                    st.phase2Triggered = true;
                    st.bossBar.color(BossBar.Color.PURPLE);
                    w.playSound(origin, "ctm:boss.amaru.phase_change", SoundCategory.HOSTILE, 1.8f, 1.0f);
                }
                if (hpRatio <= 0.25f && !st.phase3Triggered) {
                    st.phase3Triggered = true;
                    st.bossBar.color(BossBar.Color.RED);
                    w.playSound(origin, "ctm:boss.amaru.phase_change", SoundCategory.HOSTILE, 2.0f, 0.9f);
                }

                if (hpRatio <= 0.25f && skillReady(st, "dual_pulse", now)) {
                    st.skillCooldowns.put("dual_pulse", now + 14_000L);
                    w.playSound(origin, "ctm:boss.amaru.storm_call", SoundCategory.HOSTILE, 2.0f, 1.0f);
                    drawRing(origin, 4.5, Particle.FLAME);
                    drawRing(origin, 9.0, Particle.SNOWFLAKE);
                    Bukkit.getScheduler().runTaskLater(plugin, () -> {
                        if (!boss.isValid() || boss.isDead()) return;
                        w.playSound(boss.getLocation(), "ctm:boss.amaru.attack", SoundCategory.HOSTILE, 1.8f, 1.0f);
                        damagePlayersInRadius(boss, st, boss.getLocation(), 9.0, 13.0, false);
                    }, 26L); // 1.3s telegraph
                } else if (hpRatio <= 0.60f && skillReady(st, "storm_call", now)) {
                    st.skillCooldowns.put("storm_call", now + 11_000L);
                    spawnManager.playModelAnimation(boss, "storm_call");
                    w.playSound(origin, "ctm:boss.amaru.storm_call", SoundCategory.HOSTILE, 1.8f, 1.0f);
                    List<Location> zones = new ArrayList<>();
                    for (int i = 0; i < 6; i++) {
                        Player tp = targets.get(i % targets.size());
                        Location z = tp.getLocation().clone().add(ThreadLocalRandom.current().nextDouble(-3, 3), 0, ThreadLocalRandom.current().nextDouble(-3, 3));
                        zones.add(z);
                        drawRing(z, 2.5, Particle.ELECTRIC_SPARK);
                    }
                    Bukkit.getScheduler().runTaskLater(plugin, () -> {
                        if (!boss.isValid() || boss.isDead()) return;
                        for (Location z : zones) {
                            w.strikeLightningEffect(z);
                            damagePlayersInRadius(boss, st, z, 2.5, 12.0, false);
                        }
                    }, 24L); // 1.2s telegraph
                } else if (skillReady(st, "solar_roar", now)) {
                    st.skillCooldowns.put("solar_roar", now + 8_000L);
                    spawnManager.playModelAnimation(boss, "solar_roar");
                    w.playSound(origin, "ctm:boss.amaru.telegraph", SoundCategory.HOSTILE, 1.6f, 1.0f);
                    drawRing(origin, 7.0, Particle.FLAME);
                    Bukkit.getScheduler().runTaskLater(plugin, () -> {
                        if (!boss.isValid() || boss.isDead()) return;
                        w.playSound(boss.getLocation(), "ctm:boss.amaru.attack", SoundCategory.HOSTILE, 1.6f, 1.0f);
                        for (Player p : targets) {
                            if (p.isOnline() && p.getWorld().equals(w)
                                    && p.getLocation().distanceSquared(boss.getLocation()) <= 100.0
                                    && canSkillAffectPlayer(p.getUniqueId(), boss.hasLineOfSight(p), st.attackers)) {
                                p.damage(11.0, boss);
                                p.setFireTicks(Math.max(p.getFireTicks(), 80));
                            }
                        }
                    }, 20L); // 1.0s telegraph
                } else if (skillReady(st, "tail_sweep", now)) {
                    st.skillCooldowns.put("tail_sweep", now + 10_000L);
                    spawnManager.playModelAnimation(boss, "tail_sweep");
                    drawRing(origin, 5.0, Particle.WAX_ON);
                    Bukkit.getScheduler().runTaskLater(plugin, () -> {
                        if (!boss.isValid() || boss.isDead()) return;
                        damagePlayersInRadius(boss, st, boss.getLocation(), 5.0, 10.0, false);
                    }, 13L); // 0.65s telegraph
                }
            }
            case "chullachaqui" -> {
                if (skillReady(st, "mini_skill", now)) {
                    st.skillCooldowns.put("mini_skill", now + 10_000L);
                    spawnManager.playModelAnimation(boss, "attack");
                    w.playSound(origin, "ctm:boss.chullachaqui.telegraph", SoundCategory.HOSTILE, 1.3f, 1.0f);
                    w.spawnParticle(Particle.HAPPY_VILLAGER, origin.clone().add(0, 1, 0), 20, 1.0, 1.0, 1.0, 0.05);
                    Location behind = primary.getLocation().clone().add(primary.getLocation().getDirection().multiply(-2.5));
                    behind.setY(w.getHighestBlockYAt(behind) + 1);
                    boss.teleport(behind);
                    primary.addPotionEffect(new PotionEffect(PotionEffectType.NAUSEA, 60, 0));
                    w.playSound(behind, "ctm:boss.chullachaqui.attack", SoundCategory.HOSTILE, 1.2f, 1.0f);
                }
            }
            case "supay_azufre" -> {
                if (skillReady(st, "mini_skill", now)) {
                    st.skillCooldowns.put("mini_skill", now + 9_000L);
                    spawnManager.playModelAnimation(boss, "attack");
                    w.playSound(origin, "ctm:boss.supay.telegraph", SoundCategory.HOSTILE, 1.4f, 1.0f);
                    Location tLoc = primary.getLocation().clone();
                    drawRing(tLoc, 3.0, Particle.FLAME);
                    Bukkit.getScheduler().runTaskLater(plugin, () -> {
                        if (!boss.isValid() || boss.isDead()) return;
                        w.playSound(tLoc, "ctm:boss.supay.attack", SoundCategory.HOSTILE, 1.5f, 1.0f);
                        w.spawnParticle(Particle.EXPLOSION, tLoc.clone().add(0, 1, 0), 3, 0.6, 0.6, 0.6, 0.02);
                        damagePlayersInRadius(boss, st, tLoc, 3.0, 8.5, false);
                    }, 18L);
                }
            }
            case "centinela_vacio" -> {
                if (skillReady(st, "mini_skill", now)) {
                    st.skillCooldowns.put("mini_skill", now + 9_000L);
                    spawnManager.playModelAnimation(boss, "attack");
                    w.playSound(origin, "ctm:boss.centinela.telegraph", SoundCategory.HOSTILE, 1.4f, 1.0f);
                    Location tLoc = primary.getLocation().clone();
                    drawRing(tLoc, 2.5, Particle.PORTAL);
                    Bukkit.getScheduler().runTaskLater(plugin, () -> {
                        if (!boss.isValid() || boss.isDead()) return;
                        w.playSound(tLoc, "ctm:boss.centinela.attack", SoundCategory.HOSTILE, 1.4f, 1.0f);
                        damagePlayersInRadius(boss, st, tLoc, 2.5, 9.5, false);
                    }, 20L);
                }
            }
        }
    }

    private void damagePlayersInRadius(LivingEntity boss, BossState st, Location center, double radius, double damage, boolean isSlam) {
        double r2 = radius * radius;
        for (Player p : center.getWorld().getPlayers()) {
            if (p.isDead() || p.getGameMode() != org.bukkit.GameMode.SURVIVAL) continue;
            if (st.privateOwnerUuid != null && !p.getUniqueId().equals(st.privateOwnerUuid)) continue;
            if (st.privateOwnerUuid == null && !canSkillAffectPlayer(p.getUniqueId(), boss.hasLineOfSight(p), st.attackers)) continue;
            if (p.getLocation().distanceSquared(center) <= r2) {
                double finalDmg = damage;
                if (isSlam && plugin.armorSets().getState(p.getUniqueId()).hasHeavy4()) {
                    finalDmg *= 0.80; // Baluarte Andino: -20% slam damage
                }
                p.damage(finalDmg, boss);
            }
        }
    }

    private void drawRing(Location center, double radius, Particle particle) {
        World w = center.getWorld();
        if (w == null) return;
        for (int i = 0; i < 18; i++) {
            double ang = (Math.PI * 2 * i) / 18.0;
            w.spawnParticle(particle, center.getX() + Math.cos(ang) * radius, center.getY() + 0.3,
                center.getZ() + Math.sin(ang) * radius, 1, 0, 0, 0, 0);
        }
    }

    private boolean skillReady(BossState st, String key, long now) {
        return st.skillCooldowns.getOrDefault(key, 0L) <= now;
    }

    private Player resolveAttacker(Entity damager) {
        if (damager instanceof Player p) return p;
        if (damager instanceof org.bukkit.entity.Projectile proj && proj.getShooter() instanceof Player p) return p;
        return null;
    }
}
