package com.elfr8d.chichatuminecraft.combat;

import com.elfr8d.chichatuminecraft.ChichaTuMinecraftCore;
import com.elfr8d.chichatuminecraft.botany.BotanyCombatMath;
import com.elfr8d.chichatuminecraft.sorcery.core.SorceryMath;
import com.elfr8d.chichatuminecraft.sorcery.runtime.SorceryMetadata;
import com.elfr8d.chichatuminecraft.forging.ForgeEffectListener;
import com.elfr8d.chichatuminecraft.forging.ForgeEffectMath;
import com.elfr8d.chichatuminecraft.util.AuthBridge;
import com.elfr8d.chichatuminecraft.util.ItemUtil;
import com.elfr8d.chichatuminecraft.util.TextUtil;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.SoundCategory;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import java.util.Collection;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Implements weapon passives, Shift+Right-Click active skills for all 7 weapons + Muki Pickaxe,
 * all 32 weapon/tool .ogg sounds, 65% PvP scaling, WorldGuard plot safety, and BetterTeams friendly-fire protection.
 */
public final class WeaponAbilityListener implements Listener {

    public static final double PVP_DAMAGE_SCALE = 0.65;

    private record SkillSpend(double manaSpent, long cooldownMs, long startedAtMs) {}

    private final ChichaTuMinecraftCore plugin;
    private final ManaManager mana;
    private final ArmorSetManager armorSets;
    private final ConsumableListener consumables;
    private final MukiOreScannerManager mukiScanner;

    private final Map<String, Long> cooldowns = new ConcurrentHashMap<>();

    public WeaponAbilityListener(ChichaTuMinecraftCore plugin, ManaManager mana,
                                 ArmorSetManager armorSets, ConsumableListener consumables,
                                 MukiOreScannerManager mukiScanner) {
        this.plugin = plugin;
        this.mana = mana;
        this.armorSets = armorSets;
        this.consumables = consumables;
        this.mukiScanner = mukiScanner;
    }

    /**
     * Pure damage calculator for unit tests & runtime PvP scaling (65% in PvP, +10% Ceviche vs bosses).
     */
    public static double computeAbilityDamage(double pveDamage, boolean targetIsPlayer, boolean attackerHasCeviche, boolean targetIsBoss) {
        if (targetIsPlayer) {
            return Math.round(pveDamage * PVP_DAMAGE_SCALE * 100.0) / 100.0;
        }
        double dmg = pveDamage;
        if (attackerHasCeviche && targetIsBoss) {
            dmg *= 1.10;
        }
        return Math.round(dmg * 100.0) / 100.0;
    }

    public static long computeCooldownMs(long baseCooldownMs, double reductionRatio) {
        double clamped = Math.max(0.0, Math.min(0.5, reductionRatio));
        return Math.round(baseCooldownMs * (1.0 - clamped));
    }

    private String soundPrefixFor(String itemId) {
        return switch (itemId) {
            case "ctm:solar_blade" -> "ctm:weapon.solar_blade";
            case "ctm:frost_blade" -> "ctm:weapon.frost_blade";
            case "ctm:inti_relic_sword" -> "ctm:weapon.inti_sword";
            case "ctm:titanium_scythe" -> "ctm:weapon.titanium_scythe";
            case "ctm:tunche_scythe" -> "ctm:weapon.tunche_scythe";
            case "ctm:cobalt_staff" -> "ctm:weapon.cobalt_staff";
            case "ctm:amaru_staff" -> "ctm:weapon.amaru_staff";
            case "ctm:muki_pickaxe" -> "ctm:tool.muki_pickaxe";
            default -> null;
        };
    }

    @EventHandler
    public void onEquip(PlayerItemHeldEvent event) {
        Player p = event.getPlayer();
        ItemStack next = p.getInventory().getItem(event.getNewSlot());
        String id = ItemUtil.getCustomId(next);
        if (id == null) return;
        String prefix = soundPrefixFor(id);
        if (prefix != null) {
            p.getWorld().playSound(p.getLocation(), prefix + ".equip", SoundCategory.PLAYERS, 0.7f, 1.0f);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onMeleeHit(EntityDamageByEntityEvent event) {
        if (ForgeEffectMath.isReflectingThorns()) return;
        if (!(event.getDamager() instanceof Player attacker)) return;
        if (!(event.getEntity() instanceof LivingEntity target)) return;

        // Ceviche +10% PvE damage to Bosses
        boolean targetIsBoss = target.getScoreboardTags().contains("ctm_major_boss")
            || target.getScoreboardTags().contains("ctm_mini_boss");
        if (targetIsBoss && consumables.hasActiveBuff(attacker.getUniqueId(), ConsumableListener.BuffType.CEVICHE)) {
            event.setDamage(event.getDamage() * 1.10);
        }

        ItemStack main = attacker.getInventory().getItemInMainHand();
        String id = ItemUtil.getCustomId(main);
        if (id == null) return;

        // Si el Bastón de Cobalto o Báculo de Amaru ya tiene hechizos rúnicos programados,
        // cede el control completo a SorceryCombatListener para evitar doble disparo.
        if (("ctm:cobalt_staff".equals(id) || "ctm:amaru_staff".equals(id))
            && SorceryMetadata.hasAnyStaffSpell(main, SorceryMath.getStaffSpec(id))) {
            return;
        }
        String prefix = soundPrefixFor(id);
        if (prefix == null) return;

        if (!canAffectTarget(attacker, target)) {
            event.setCancelled(true);
            return;
        }

        boolean isCrit = attacker.getFallDistance() > 0.0f && !attacker.isOnGround() && !attacker.isClimbing();
        attacker.getWorld().playSound(target.getLocation(), prefix + (isCrit ? ".crit" : ".hit"), SoundCategory.PLAYERS, 0.85f, 1.0f);

        long now = System.currentTimeMillis();
        switch (id) {
            case "ctm:solar_blade" -> {
                if (checkReady(attacker.getUniqueId(), "passive_solar", now) && ThreadLocalRandom.current().nextDouble() < 0.25) {
                    setCd(attacker.getUniqueId(), "passive_solar", now + 4_000L);
                    target.setFireTicks(Math.max(target.getFireTicks(), 60));
                    if (target.getScoreboardTags().contains("ctm_rinconada_mob") || plugin.isRinconada(target.getWorld())) {
                        event.setDamage(event.getDamage() + 2.0);
                    }
                    target.getWorld().spawnParticle(Particle.FLAME, target.getLocation().add(0, 1, 0), 12, 0.3, 0.4, 0.3, 0.03);
                    attacker.getWorld().playSound(target.getLocation(), prefix + ".crit", SoundCategory.PLAYERS, 0.9f, 1.05f);
                }
            }
            case "ctm:frost_blade" -> {
                if (checkReady(attacker.getUniqueId(), "passive_frost", now) && ThreadLocalRandom.current().nextDouble() < 0.25) {
                    setCd(attacker.getUniqueId(), "passive_frost", now + 5_000L);
                    target.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 50, 1));
                    target.setFreezeTicks(Math.min(target.getMaxFreezeTicks(), target.getFreezeTicks() + 60));
                    target.getWorld().spawnParticle(Particle.SNOWFLAKE, target.getLocation().add(0, 1, 0), 14, 0.3, 0.4, 0.3, 0.03);
                    attacker.getWorld().playSound(target.getLocation(), prefix + ".crit", SoundCategory.PLAYERS, 0.9f, 1.0f);
                }
            }
            case "ctm:inti_relic_sword" -> {
                if (checkReady(attacker.getUniqueId(), "passive_inti", now) && ThreadLocalRandom.current().nextDouble() < 0.30) {
                    setCd(attacker.getUniqueId(), "passive_inti", now + 5_000L);
                    double bonus = (target instanceof Player) ? 1.5 : 3.0;
                    event.setDamage(event.getDamage() + bonus);
                    target.getWorld().spawnParticle(Particle.WAX_ON, target.getLocation().add(0, 1, 0), 15, 0.35, 0.4, 0.35, 0.04);
                    attacker.getWorld().playSound(target.getLocation(), prefix + ".crit", SoundCategory.PLAYERS, 0.95f, 1.0f);
                }
            }
            case "ctm:titanium_scythe" -> {
                if (checkReady(attacker.getUniqueId(), "passive_tscythe", now) && ThreadLocalRandom.current().nextDouble() < 0.20) {
                    setCd(attacker.getUniqueId(), "passive_tscythe", now + 6_000L);
                    applyBleed(attacker, target, 1.0, 3);
                    attacker.getWorld().playSound(target.getLocation(), prefix + ".crit", SoundCategory.PLAYERS, 0.9f, 1.0f);
                }
            }
            case "ctm:tunche_scythe" -> {
                boolean behind = isBehindTarget(attacker, target);
                if ((isCrit || behind) && checkReady(attacker.getUniqueId(), "passive_tunche_scythe", now)) {
                    setCd(attacker.getUniqueId(), "passive_tunche_scythe", now + 5_000L);
                    target.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 40, 1));
                    target.getWorld().spawnParticle(Particle.SOUL, target.getLocation().add(0, 1, 0), 10, 0.3, 0.4, 0.3, 0.03);
                    attacker.getWorld().playSound(target.getLocation(), prefix + ".crit", SoundCategory.PLAYERS, 0.85f, 1.0f);
                }
            }
        }
    }

    @EventHandler(priority = EventPriority.NORMAL)
    public void onRightClickSkill(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) return;
        if (event.getAction() != Action.RIGHT_CLICK_AIR && event.getAction() != Action.RIGHT_CLICK_BLOCK) return;

        Player p = event.getPlayer();
        if (!AuthBridge.isAuthenticated(p)) return;
        ItemStack main = p.getInventory().getItemInMainHand();
        String id = ItemUtil.getCustomId(main);
        if (id == null) return;

        // Si el Bastón de Cobalto o Báculo de Amaru ya tiene hechizos rúnicos programados,
        // cede el control completo a SorceryCombatListener para evitar doble disparo.
        if (("ctm:cobalt_staff".equals(id) || "ctm:amaru_staff".equals(id))
            && SorceryMetadata.hasAnyStaffSpell(main, SorceryMath.getStaffSpec(id))) {
            return;
        }

        boolean sneaking = p.isSneaking();

        // Staff basic shots on normal right click (not sneaking)
        if (!sneaking) {
            if ("ctm:cobalt_staff".equals(id)) {
                event.setCancelled(true);
                castStaffBasic(p, "cobalt_basic", 10.0, 1200L, 14.0, 5.5, 3.6, Particle.ELECTRIC_SPARK, "ctm:weapon.cobalt_staff.hit");
            } else if ("ctm:amaru_staff".equals(id)) {
                event.setCancelled(true);
                castStaffBasic(p, "amaru_basic", 12.0, 1100L, 16.0, 6.8, 4.5, Particle.FLAME, "ctm:weapon.amaru_staff.hit");
            }
            return;
        }

        // Sneak + Right Click active abilities
        switch (id) {
            case "ctm:solar_blade" -> { event.setCancelled(true); castArcoSolar(p); }
            case "ctm:frost_blade" -> { event.setCancelled(true); castEstacaHielo(p); }
            case "ctm:inti_relic_sword" -> { event.setCancelled(true); castJuicioInti(p); }
            case "ctm:titanium_scythe" -> { event.setCancelled(true); castCorteCiclonico(p); }
            case "ctm:tunche_scythe" -> { event.setCancelled(true); castPasoEspectral(p); }
            case "ctm:cobalt_staff" -> { event.setCancelled(true); castPulsoMagnetico(p); }
            case "ctm:amaru_staff" -> { event.setCancelled(true); castColeraDosMundos(p); }
            case "ctm:muki_pickaxe" -> { event.setCancelled(true); castOjoDelSocavon(p); }
        }
    }

    private boolean trySpendSkill(Player p, String cdKey, double baseMana, long baseCdMs) {
        return trySpendSkillDetailed(p, cdKey, baseMana, baseCdMs) != null;
    }

    private SkillSpend trySpendSkillDetailed(Player p, String cdKey, double baseMana, long baseCdMs) {
        var botany = plugin.botanyConsume();
        if (botany != null && botany.isManaBlackoutActive(p.getUniqueId())) {
            p.sendActionBar(TextUtil.mm("<#F87171>⚡ Apagón Mágico: tus habilidades están bloqueadas durante el Bajón."));
            return null;
        }
        long now = System.currentTimeMillis();
        long until = cooldowns.getOrDefault(p.getUniqueId() + ":" + cdKey, 0L);
        if (until > now) {
            double rem = (until - now) / 1000.0;
            p.sendActionBar(TextUtil.mm(String.format("<#F87171>⏳ Habilidad en enfriamiento: <#FACC15>%.1fs", rem)));
            return null;
        }
        double cost = ManaManager.applyCostReduction(baseMana, armorSets.getManaCostReduction(p.getUniqueId()));
        if (!mana.consumeMana(p.getUniqueId(), cost)) {
            p.sendActionBar(TextUtil.mm("<#38BDF8>💧 Maná insuficiente (requiere <#FACC15>" + Math.round(cost) + " Maná<#38BDF8>)"));
            return null;
        }
        double totalCdr = ForgeEffectMath.combineAbilityCooldownReduction(
            armorSets.getAbilityCooldownReduction(p.getUniqueId()),
            ForgeEffectListener.getPulsoArcanoCooldownReduction(p.getInventory().getItemInMainHand())
        );
        long cd = computeCooldownMs(baseCdMs, totalCdr);
        if (botany != null) {
            int overflowLevel = botany.getManaOverflowLevel(p.getUniqueId());
            if (overflowLevel > 0) {
                cd = BotanyCombatMath.applyManaOverflowCooldown(cd, overflowLevel);
            }
        }
        cooldowns.put(p.getUniqueId() + ":" + cdKey, now + cd);
        return new SkillSpend(cost, cd, now);
    }

    private void refundEmptyScan(Player p, String cdKey, SkillSpend spend) {
        double refundMana = MukiOreScannerMath.computeRefundedMana(spend.manaSpent());
        mana.addMana(p.getUniqueId(), refundMana);
        long reducedCd = MukiOreScannerMath.computeRefundedCooldownMs(spend.cooldownMs());
        cooldowns.put(p.getUniqueId() + ":" + cdKey, spend.startedAtMs() + reducedCd);
    }

    private void castArcoSolar(Player p) {
        if (!trySpendSkill(p, "solar_skill", 25.0, 7_000L)) return;
        p.getWorld().playSound(p.getLocation(), "ctm:weapon.solar_blade.skill", SoundCategory.PLAYERS, 1.0f, 1.0f);
        Location eye = p.getEyeLocation();
        Vector dir = eye.getDirection().normalize();
        for (double dist = 1.5; dist <= 7.0; dist += 0.9) {
            for (double angle = -0.45; angle <= 0.45; angle += 0.22) {
                Vector v = rotateY(dir, angle);
                Location pt = eye.clone().add(v.multiply(dist));
                p.getWorld().spawnParticle(Particle.FLAME, pt, 2, 0.1, 0.1, 0.1, 0.01);
            }
        }
        boolean hitAny = false;
        for (LivingEntity target : getConeTargets(p, 7.0, 0.55)) {
            dealSkillDamage(p, target, 6.0);
            target.setFireTicks(Math.max(target.getFireTicks(), 60));
            hitAny = true;
        }
        if (hitAny) armorSets.tryManaRefundOnAbilityHit(p);
    }

    private void castEstacaHielo(Player p) {
        if (!trySpendSkill(p, "frost_skill", 25.0, 8_000L)) return;
        p.getWorld().playSound(p.getLocation(), "ctm:weapon.frost_blade.skill", SoundCategory.PLAYERS, 1.0f, 1.0f);
        LivingEntity hit = rayBeam(p, 10.0, Particle.SNOWFLAKE, 0.75);
        if (hit != null) {
            dealSkillDamage(p, hit, 6.5);
            hit.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 40, 2));
            hit.setFreezeTicks(Math.min(hit.getMaxFreezeTicks(), hit.getFreezeTicks() + 80));
            armorSets.tryManaRefundOnAbilityHit(p);
        }
    }

    private void castJuicioInti(Player p) {
        if (!trySpendSkill(p, "inti_skill", 35.0, 9_000L)) return;
        p.getWorld().playSound(p.getLocation(), "ctm:weapon.inti_sword.skill", SoundCategory.PLAYERS, 1.0f, 1.0f);
        Location eye = p.getEyeLocation();
        Vector dir = eye.getDirection().normalize();
        boolean hitAny = false;
        for (double d = 1.5; d <= 12.0; d += 0.75) {
            Location pt = eye.clone().add(dir.clone().multiply(d));
            p.getWorld().spawnParticle(Particle.WAX_ON, pt, 2, 0.12, 0.12, 0.12, 0.01);
            p.getWorld().spawnParticle(Particle.ELECTRIC_SPARK, pt, 1, 0.1, 0.1, 0.1, 0.01);
            for (Entity e : pt.getWorld().getNearbyEntities(pt, 1.0, 1.2, 1.0)) {
                if (e instanceof LivingEntity le && !e.equals(p) && canAffectTarget(p, le)) {
                    double dmg = (le instanceof Player) ? 6.0 : 9.5;
                    dealDirectSkillDamage(p, le, dmg);
                    le.getWorld().strikeLightningEffect(le.getLocation());
                    hitAny = true;
                    break;
                }
            }
            if (hitAny) break;
        }
        if (hitAny) armorSets.tryManaRefundOnAbilityHit(p);
    }

    private void castCorteCiclonico(Player p) {
        if (!trySpendSkill(p, "tscythe_skill", 25.0, 8_000L)) return;
        p.getWorld().playSound(p.getLocation(), "ctm:weapon.titanium_scythe.skill", SoundCategory.PLAYERS, 1.0f, 1.0f);
        Location center = p.getLocation().add(0, 1.0, 0);
        for (int i = 0; i < 20; i++) {
            double rad = (Math.PI * 2 * i) / 20.0;
            Location pt = center.clone().add(Math.cos(rad) * 3.5, 0, Math.sin(rad) * 3.5);
            p.getWorld().spawnParticle(Particle.SWEEP_ATTACK, pt, 1, 0, 0, 0, 0);
        }
        boolean hitAny = false;
        for (Entity e : p.getNearbyEntities(3.5, 2.0, 3.5)) {
            if (e instanceof LivingEntity le && canAffectTarget(p, le)) {
                dealSkillDamage(p, le, 6.0);
                Vector push = le.getLocation().toVector().subtract(p.getLocation().toVector()).normalize().multiply(0.55).setY(0.2);
                le.setVelocity(push);
                hitAny = true;
            }
        }
        if (hitAny) armorSets.tryManaRefundOnAbilityHit(p);
    }

    private void castPasoEspectral(Player p) {
        if (!trySpendSkill(p, "tunche_scythe_skill", 35.0, 10_000L)) return;
        p.getWorld().playSound(p.getLocation(), "ctm:weapon.tunche_scythe.skill", SoundCategory.PLAYERS, 1.0f, 1.0f);
        Vector dir = p.getLocation().getDirection().setY(0).normalize();
        Location start = p.getLocation();
        p.setVelocity(dir.clone().multiply(1.45).setY(0.18));
        boolean hitAny = false;
        for (double d = 1.0; d <= 6.0; d += 0.8) {
            Location pt = start.clone().add(dir.clone().multiply(d)).add(0, 1.0, 0);
            p.getWorld().spawnParticle(Particle.SOUL, pt, 3, 0.25, 0.35, 0.25, 0.02);
            for (Entity e : pt.getWorld().getNearbyEntities(pt, 1.2, 1.5, 1.2)) {
                if (e instanceof LivingEntity le && !e.equals(p) && canAffectTarget(p, le)) {
                    double dmg = (le instanceof Player) ? 5.0 : 8.0;
                    dealDirectSkillDamage(p, le, dmg);
                    le.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 40, 1));
                    hitAny = true;
                }
            }
        }
        if (hitAny) armorSets.tryManaRefundOnAbilityHit(p);
    }

    private void castStaffBasic(Player p, String cdKey, double baseMana, long cdMs, double range,
                                double pveDmg, double pvpDmg, Particle particle, String sound) {
        if (!trySpendSkill(p, cdKey, baseMana, cdMs)) return;
        p.getWorld().playSound(p.getLocation(), sound, SoundCategory.PLAYERS, 0.8f, 1.1f);
        LivingEntity hit = rayBeam(p, range, particle, 0.85);
        if (hit != null) {
            double dmg = (hit instanceof Player) ? pvpDmg : pveDmg;
            dealDirectSkillDamage(p, hit, dmg);
            armorSets.tryManaRefundOnAbilityHit(p);
        }
    }

    private void castPulsoMagnetico(Player p) {
        if (!trySpendSkill(p, "cobalt_skill", 30.0, 8_000L)) return;
        p.getWorld().playSound(p.getLocation(), "ctm:weapon.cobalt_staff.skill", SoundCategory.PLAYERS, 1.0f, 1.0f);
        Location eye = p.getEyeLocation();
        Vector dir = eye.getDirection().normalize();
        for (double dist = 1.5; dist <= 8.0; dist += 0.9) {
            for (double angle = -0.4; angle <= 0.4; angle += 0.2) {
                p.getWorld().spawnParticle(Particle.ELECTRIC_SPARK, eye.clone().add(rotateY(dir, angle).multiply(dist)), 2, 0.1, 0.1, 0.1, 0.02);
            }
        }
        boolean hitAny = false;
        for (LivingEntity target : getConeTargets(p, 8.0, 0.5)) {
            dealSkillDamage(p, target, 7.0);
            if (!(target instanceof Player)) {
                target.addPotionEffect(new PotionEffect(PotionEffectType.WEAKNESS, 60, 0));
            }
            hitAny = true;
        }
        if (hitAny) armorSets.tryManaRefundOnAbilityHit(p);
    }

    private void castColeraDosMundos(Player p) {
        if (!trySpendSkill(p, "amaru_skill", 45.0, 12_000L)) return;
        p.getWorld().playSound(p.getLocation(), "ctm:weapon.amaru_staff.skill", SoundCategory.PLAYERS, 1.0f, 1.0f);
        Block targetBlock = p.getTargetBlockExact(16);
        Location center = targetBlock != null ? targetBlock.getLocation().add(0.5, 1.0, 0.5)
            : p.getEyeLocation().add(p.getEyeLocation().getDirection().multiply(10.0));

        Location[] pillars = new Location[] {
            center.clone(),
            center.clone().add(2.0, 0, 1.2),
            center.clone().add(-2.0, 0, -1.2)
        };
        // Telegraph 0.8s (16 ticks)
        for (Location loc : pillars) {
            loc.getWorld().spawnParticle(Particle.END_ROD, loc.clone().add(0, 0.2, 0), 12, 1.2, 0.1, 1.2, 0.01);
        }
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!p.isOnline()) return;
            boolean hitAny = false;
            for (Location loc : pillars) {
                loc.getWorld().strikeLightningEffect(loc);
                loc.getWorld().spawnParticle(Particle.FLAME, loc.clone().add(0, 1.5, 0), 18, 0.8, 1.2, 0.8, 0.04);
                for (Entity e : loc.getWorld().getNearbyEntities(loc, 3.5, 3.0, 3.5)) {
                    if (e instanceof LivingEntity le && !e.equals(p) && canAffectTarget(p, le)) {
                        double dmg = (le instanceof Player) ? 6.0 : 9.5;
                        dealDirectSkillDamage(p, le, dmg);
                        hitAny = true;
                    }
                }
            }
            if (hitAny) armorSets.tryManaRefundOnAbilityHit(p);
        }, 16L);
    }

    private void castOjoDelSocavon(Player p) {
        SkillSpend spend = trySpendSkillDetailed(
            p,
            "muki_pick_skill",
            MukiOreScannerMath.BASE_MANA_COST,
            MukiOreScannerMath.BASE_COOLDOWN_MS
        );
        if (spend == null) return;
        p.getWorld().playSound(p.getLocation(), "ctm:tool.muki_pickaxe.skill", SoundCategory.PLAYERS, 1.0f, 1.0f);
        mukiScanner.startScan(p, p.getInventory().getItemInMainHand(),
            () -> refundEmptyScan(p, "muki_pick_skill", spend));
    }

    private void dealSkillDamage(Player attacker, LivingEntity target, double pveDamage) {
        boolean isBoss = target.getScoreboardTags().contains("ctm_major_boss")
            || target.getScoreboardTags().contains("ctm_mini_boss");
        boolean ceviche = consumables.hasActiveBuff(attacker.getUniqueId(), ConsumableListener.BuffType.CEVICHE);
        double dmg = computeAbilityDamage(pveDamage, target instanceof Player, ceviche, isBoss);
        target.damage(dmg, attacker);
    }

    private void dealDirectSkillDamage(Player attacker, LivingEntity target, double damage) {
        boolean isBoss = target.getScoreboardTags().contains("ctm_major_boss")
            || target.getScoreboardTags().contains("ctm_mini_boss");
        if (!(target instanceof Player) && isBoss && consumables.hasActiveBuff(attacker.getUniqueId(), ConsumableListener.BuffType.CEVICHE)) {
            damage *= 1.10;
        }
        target.damage(damage, attacker);
    }

    private void applyBleed(Player attacker, LivingEntity target, double perSec, int seconds) {
        for (int s = 1; s <= seconds; s++) {
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (target.isValid() && !target.isDead() && canAffectTarget(attacker, target)) {
                    double d = (target instanceof Player) ? perSec * PVP_DAMAGE_SCALE : perSec;
                    target.damage(d, attacker);
                    target.getWorld().spawnParticle(Particle.DAMAGE_INDICATOR, target.getLocation().add(0, 1, 0), 2, 0.2, 0.2, 0.2, 0.01);
                }
            }, s * 20L);
        }
    }

    private LivingEntity rayBeam(Player p, double range, Particle particle, double radius) {
        Location eye = p.getEyeLocation();
        Vector dir = eye.getDirection().normalize();
        for (double d = 1.0; d <= range; d += 0.6) {
            Location pt = eye.clone().add(dir.clone().multiply(d));
            if (pt.getBlock().getType().isSolid()) break;
            p.getWorld().spawnParticle(particle, pt, 2, 0.08, 0.08, 0.08, 0.01);
            for (Entity e : pt.getWorld().getNearbyEntities(pt, radius, radius, radius)) {
                if (e instanceof LivingEntity le && !e.equals(p) && canAffectTarget(p, le)) {
                    return le;
                }
            }
        }
        return null;
    }

    private Collection<LivingEntity> getConeTargets(Player p, double range, double minDot) {
        Location eye = p.getEyeLocation();
        Vector look = eye.getDirection().normalize();
        java.util.List<LivingEntity> list = new java.util.ArrayList<>();
        for (Entity e : p.getNearbyEntities(range, range, range)) {
            if (e instanceof LivingEntity le && canAffectTarget(p, le)) {
                Vector to = le.getLocation().add(0, 1, 0).toVector().subtract(eye.toVector());
                if (to.lengthSquared() <= range * range && to.normalize().dot(look) >= minDot) {
                    list.add(le);
                }
            }
        }
        return list;
    }

    public boolean canAffectTarget(Player attacker, LivingEntity target) {
        if (attacker.equals(target)) return false;
        if (plugin.bossCombat() != null) {
            UUID personalOwner = plugin.bossCombat().getPersonalBossOwner(target.getUniqueId());
            if (personalOwner != null && !personalOwner.equals(attacker.getUniqueId())) {
                return false;
            }
        }
        if (target instanceof Player victim) {
            boolean inDuel = plugin.duels() != null && plugin.duels().areInActiveDuel(attacker.getUniqueId(), victim.getUniqueId());
            if (!inDuel && plugin.teams().areTeammates(attacker, victim)) return false;
            if (plugin.wg().isPvpDenied(victim.getLocation()) || plugin.wg().isPvpDenied(attacker.getLocation())) {
                return false;
            }
        }
        return true;
    }

    private boolean isBehindTarget(Player attacker, LivingEntity target) {
        Vector targetLook = target.getLocation().getDirection().setY(0).normalize();
        Vector toAttacker = attacker.getLocation().toVector().subtract(target.getLocation().toVector()).setY(0).normalize();
        return targetLook.dot(toAttacker) < -0.35;
    }

    private Vector rotateY(Vector v, double rad) {
        double cos = Math.cos(rad), sin = Math.sin(rad);
        return new Vector(v.getX() * cos - v.getZ() * sin, v.getY(), v.getX() * sin + v.getZ() * cos);
    }

    private boolean checkReady(UUID uuid, String key, long now) {
        return cooldowns.getOrDefault(uuid + ":" + key, 0L) <= now;
    }

    private void setCd(UUID uuid, String key, long until) {
        cooldowns.put(uuid + ":" + key, until);
    }
}
