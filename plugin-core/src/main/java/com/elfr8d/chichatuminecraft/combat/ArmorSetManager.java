package com.elfr8d.chichatuminecraft.combat;

import com.elfr8d.chichatuminecraft.ChichaTuMinecraftCore;
import com.elfr8d.chichatuminecraft.combat.ElytraTrailMath.ElytraTrailSpec;
import com.elfr8d.chichatuminecraft.combat.ElytraTrailMath.Vec3;
import com.elfr8d.chichatuminecraft.combat.ElytraTrailMath.WingTipPair;
import com.elfr8d.chichatuminecraft.forging.ArmorTrimEvolutionMath;
import com.elfr8d.chichatuminecraft.forging.ArmorTrimService;
import com.elfr8d.chichatuminecraft.forging.ForgeEffectMath;
import com.elfr8d.chichatuminecraft.util.ItemUtil;
import com.elfr8d.chichatuminecraft.util.TextUtil;
import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.Equippable;
import net.kyori.adventure.key.Key;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.PrepareSmithingEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.inventory.EquipmentSlotGroup;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Manages armor class set bonuses (Light/Heavy/Magic T2 + Relic T3) and strict additive
 * AttributeModifiers for Max Health:
 *   - ctm:tungsten_set_hp (+4.0 HP)
 *   - ctm:cucardas_extra_hp (+0.0..+6.0 HP)
 * NEVER calls AttributeInstance.setBaseValue(). Combined ceiling = 30.0 HP (15 hearts).
 */
public final class ArmorSetManager implements Listener {

    public static final double BASE_MAX_HP = 20.0;
    public static final double TUNGSTEN_BONUS_HP = 4.0;
    public static final double MAX_CUCARDAS_HP = 6.0;
    public static final double MAX_COMBINED_HP = 30.0;

    public static final NamespacedKey KEY_TUNGSTEN_HP = new NamespacedKey("ctm", "tungsten_set_hp");
    public static final NamespacedKey KEY_CUCARDAS_HP = new NamespacedKey("ctm", "cucardas_extra_hp");
    public static final NamespacedKey KEY_FORGE_VIGOR_HP = new NamespacedKey("ctm", "forge_vigor_hp");
    public static final NamespacedKey KEY_RELIC_SPEED = new NamespacedKey("ctm", "relic_class_speed");
    public static final NamespacedKey KEY_ARMOR_CLASS_PDC = new NamespacedKey("ctm", "armor_class");

    private static final Map<UUID, Double> RAW_VIGOR_HP = new ConcurrentHashMap<>();
    private static final Map<Long, Particle.DustOptions> DUST_CACHE = new ConcurrentHashMap<>();

    public record SetState(int light, int heavy, int magic, int relic) {
        public boolean hasLight2() { return light >= 2; }
        public boolean hasLight4() { return light >= 4; }
        public boolean hasHeavy2() { return heavy >= 2; }
        public boolean hasHeavy4() { return heavy >= 4; }
        public boolean hasMagic2() { return magic >= 2; }
        public boolean hasMagic4() { return magic >= 4; }
        public boolean hasRelic4() { return relic >= 4; }
    }

    public record TrimVisualState(int evolvedPieces, int primaryRgb) {}

    private final ChichaTuMinecraftCore plugin;
    private final ManaManager manaManager;
    private final Map<UUID, SetState> stateCache = new ConcurrentHashMap<>();
    private final Map<UUID, Double> trimMagicResistCache = new ConcurrentHashMap<>();
    private final Map<UUID, TrimVisualState> trimVisualCache = new ConcurrentHashMap<>();
    private final Map<UUID, ElytraTrailSpec> elytraTrailCache = new ConcurrentHashMap<>();
    private final Map<UUID, Long> tuncheEvadeCd = new ConcurrentHashMap<>();
    private final Map<UUID, Long> baluarteCd = new ConcurrentHashMap<>();
    private final Map<UUID, Long> manaProcCd = new ConcurrentHashMap<>();
    private BukkitTask refreshTask;
    private BukkitTask elytraTrailTask;
    private long elytraTrailCycle = 0L;

    public ArmorSetManager(ChichaTuMinecraftCore plugin, ManaManager manaManager) {
        this.plugin = plugin;
        this.manaManager = manaManager;
    }

    public void start() {
        refreshTask = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            for (Player p : Bukkit.getOnlinePlayers()) {
                recalculatePlayer(p);
            }
        }, 20L, 20L);
        elytraTrailTask = Bukkit.getScheduler().runTaskTimer(
            plugin,
            this::tickElytraTrails,
            2L,
            ElytraTrailMath.TRAIL_TICK_INTERVAL
        );
    }

    public void stop() {
        if (refreshTask != null) {
            refreshTask.cancel();
            refreshTask = null;
        }
        if (elytraTrailTask != null) {
            elytraTrailTask.cancel();
            elytraTrailTask = null;
        }
        elytraTrailCache.clear();
    }

    public SetState getState(UUID uuid) {
        return stateCache.getOrDefault(uuid, new SetState(0, 0, 0, 0));
    }

    public double getTrimMagicResistance(UUID uuid) {
        return uuid == null ? 0.0 : trimMagicResistCache.getOrDefault(uuid, 0.0);
    }

    public TrimVisualState getTrimVisualState(UUID uuid) {
        return uuid == null ? new TrimVisualState(0, 0xE879F9) : trimVisualCache.getOrDefault(uuid, new TrimVisualState(0, 0xE879F9));
    }

    public boolean hasRelicSorocheImmunity(Player player) {
        return getState(player.getUniqueId()).hasRelic4();
    }

    public double getManaCostReduction(UUID uuid) {
        SetState s = getState(uuid);
        if (!s.hasMagic2()) return 0.0;
        return s.hasRelic4() ? 0.1875 : 0.15;
    }

    public double getAbilityCooldownReduction(UUID uuid) {
        SetState s = getState(uuid);
        return s.hasMagic4() ? 0.15 : 0.0;
    }

    public boolean tryManaRefundOnAbilityHit(Player player) {
        SetState s = getState(player.getUniqueId());
        if (!s.hasMagic4()) return false;
        long now = System.currentTimeMillis();
        if (manaProcCd.getOrDefault(player.getUniqueId(), 0L) > now) return false;
        if (ThreadLocalRandom.current().nextDouble() < 0.20) {
            manaProcCd.put(player.getUniqueId(), now + 5_000L);
            manaManager.addMana(player.getUniqueId(), 10.0);
            player.sendActionBar(TextUtil.mm("<#38BDF8>✦ Resonancia Arcana: +10 Maná"));
            return true;
        }
        return false;
    }

    /**
     * Pure calculation helper for unit tests: enforces max 30 HP cap without touching base value.
     */
    public static double computeEffectiveMaxHealth(boolean hasHeavy4, double cucardasExtraHp) {
        double tung = hasHeavy4 ? TUNGSTEN_BONUS_HP : 0.0;
        double cuc = Math.max(0.0, Math.min(MAX_CUCARDAS_HP, cucardasExtraHp));
        return Math.min(MAX_COMBINED_HP, BASE_MAX_HP + tung + cuc);
    }

    /**
     * Strictly uses AttributeModifier (never setBaseValue) for ctm:tungsten_set_hp.
     */
    public static void applyTungstenHealthModifier(Player player, boolean active) {
        AttributeInstance attr = player.getAttribute(Attribute.MAX_HEALTH);
        if (attr == null) return;
        attr.removeModifier(KEY_TUNGSTEN_HP);
        if (active) {
            AttributeModifier mod = new AttributeModifier(
                KEY_TUNGSTEN_HP,
                TUNGSTEN_BONUS_HP,
                AttributeModifier.Operation.ADD_NUMBER,
                EquipmentSlotGroup.ANY
            );
            attr.addModifier(mod);
        }
        clampExistingVigorToHeadroom(player, attr);
        if (player.getHealth() > attr.getValue()) {
            player.setHealth(Math.max(1.0, attr.getValue()));
        }
    }

    /**
     * Strictly uses AttributeModifier (never setBaseValue) for ctm:cucardas_extra_hp.
     */
    public static void applyCucardasHealthModifier(Player player, double extraHp) {
        AttributeInstance attr = player.getAttribute(Attribute.MAX_HEALTH);
        if (attr == null) return;
        attr.removeModifier(KEY_CUCARDAS_HP);
        double clamped = Math.max(0.0, Math.min(MAX_CUCARDAS_HP, extraHp));
        if (clamped > 0.0) {
            AttributeModifier mod = new AttributeModifier(
                KEY_CUCARDAS_HP,
                clamped,
                AttributeModifier.Operation.ADD_NUMBER,
                EquipmentSlotGroup.ANY
            );
            attr.addModifier(mod);
        }
        clampExistingVigorToHeadroom(player, attr);
        if (player.getHealth() > attr.getValue()) {
            player.setHealth(Math.max(1.0, attr.getValue()));
        }
    }

    /**
     * Strictly uses AttributeModifier (never setBaseValue) for ctm:forge_vigor_hp,
     * clamping dynamically so total player Max Health never exceeds 30.0 HP.
     */
    public static void applyVigorHealthModifier(Player player, double rawVigorHp) {
        if (player == null) return;
        if (rawVigorHp <= 0.0 || !Double.isFinite(rawVigorHp)) {
            RAW_VIGOR_HP.remove(player.getUniqueId());
        } else {
            RAW_VIGOR_HP.put(player.getUniqueId(), rawVigorHp);
        }
        AttributeInstance attr = player.getAttribute(Attribute.MAX_HEALTH);
        if (attr == null) return;
        attr.removeModifier(KEY_FORGE_VIGOR_HP);
        double capped = ForgeEffectMath.computeCappedVigorBonusHp(attr.getValue(), rawVigorHp);
        if (capped > 0.0001) {
            attr.addModifier(new AttributeModifier(
                KEY_FORGE_VIGOR_HP,
                capped,
                AttributeModifier.Operation.ADD_NUMBER,
                EquipmentSlotGroup.ANY
            ));
        }
        if (player.getHealth() > attr.getValue()) {
            player.setHealth(Math.max(1.0, attr.getValue()));
        }
    }

    private static void clampExistingVigorToHeadroom(Player player, AttributeInstance attr) {
        double raw = RAW_VIGOR_HP.getOrDefault(player.getUniqueId(), 0.0);
        if (raw <= 0.0 && attr.getModifier(KEY_FORGE_VIGOR_HP) == null) {
            return;
        }
        attr.removeModifier(KEY_FORGE_VIGOR_HP);
        double capped = ForgeEffectMath.computeCappedVigorBonusHp(attr.getValue(), raw);
        if (capped > 0.0001) {
            attr.addModifier(new AttributeModifier(
                KEY_FORGE_VIGOR_HP,
                capped,
                AttributeModifier.Operation.ADD_NUMBER,
                EquipmentSlotGroup.ANY
            ));
        }
    }

    public void recalculatePlayer(Player player) {
        int light = 0, heavy = 0, magic = 0, relic = 0;
        int evolvedTrims = 0;
        int primaryTrimRgb = 0xE879F9;
        java.util.List<Double> trimPieceResists = new java.util.ArrayList<>(4);
        ItemStack[] armor = player.getInventory().getArmorContents();
        for (ItemStack piece : armor) {
            if (piece == null || piece.getType().isAir()) continue;
            ArmorTrimService.TrimSnapshot trimSnap = ArmorTrimService.readTrimSnapshot(piece);
            if (trimSnap.hasTrim() && trimSnap.evoLevel() > 0) {
                double pr = ArmorTrimEvolutionMath.computePieceMagicResistance(trimSnap.patternKey(), trimSnap.evoLevel());
                if (pr > 0.0) {
                    trimPieceResists.add(pr);
                    if (evolvedTrims == 0) {
                        primaryTrimRgb = ArmorTrimEvolutionMath.colorRgbForMaterial(trimSnap.materialKey());
                    }
                    evolvedTrims++;
                }
            }
            String id = ItemUtil.getCustomId(piece);
            if (id == null) continue;
            if (id.endsWith("_elytra_chestplate") && !piece.hasData(DataComponentTypes.GLIDER)) {
                try {
                    piece.setData(DataComponentTypes.GLIDER);
                    player.getInventory().setChestplate(piece);
                } catch (Throwable ignored) {
                }
            }
            // Auto-migrate legacy 2D custom helmets already in player inventories to 0ms-lag 3D CustomHeadLayer helmets
            if (id.equals("ctm:titanium_helmet") || id.equals("ctm:tungsten_helmet")
                || id.equals("ctm:cobalt_helmet") || id.equals("ctm:iridium_helmet")
                || id.equals("ctm:iridium_dark_helmet")) {
                Equippable eq = piece.getData(DataComponentTypes.EQUIPPABLE);
                if (eq == null || eq.assetId() != null) {
                    piece.setData(DataComponentTypes.EQUIPPABLE, Equippable.equippable(org.bukkit.inventory.EquipmentSlot.HEAD)
                        .equipSound(Key.key("minecraft", "item.armor.equip_diamond"))
                        .damageOnHurt(true)
                        .swappable(true)
                        .dispensable(true)
                        .build());
                    player.getInventory().setHelmet(piece);
                }
            }
            if (id.startsWith("ctm:titanium_")) {
                light++;
            } else if (id.startsWith("ctm:tungsten_")) {
                heavy++;
            } else if (id.startsWith("ctm:cobalt_")) {
                magic++;
            } else if (id.startsWith("ctm:iridium_")) {
                relic++;
                String cls = readRelicClass(piece);
                switch (cls) {
                    case "light" -> light++;
                    case "heavy" -> heavy++;
                    case "magic" -> magic++;
                    default -> heavy++;
                }
            }
        }

        SetState state = new SetState(light, heavy, magic, relic);
        stateCache.put(player.getUniqueId(), state);
        trimMagicResistCache.put(player.getUniqueId(), ArmorTrimEvolutionMath.computeTotalMagicResistance(trimPieceResists));
        trimVisualCache.put(player.getUniqueId(), new TrimVisualState(evolvedTrims, primaryTrimRgb));

        ItemStack chest = player.getInventory().getChestplate();
        ElytraTrailMath.specForCustomId(ItemUtil.getCustomId(chest)).ifPresentOrElse(
            spec -> elytraTrailCache.put(player.getUniqueId(), spec),
            () -> elytraTrailCache.remove(player.getUniqueId())
        );

        // Apply Heavy 4-piece HP modifier strictly via ctm:tungsten_set_hp
        applyTungstenHealthModifier(player, state.hasHeavy4());

        // Apply Magic Mana stats (+10 max / +0.5 regen per magic piece => +40 / +2/s at 4 pieces)
        manaManager.setArmorManaStats(player.getUniqueId(), magic * 10.0, magic * 0.5);

        // Apply Relic class movement modifier if wearing Iridium Light/Heavy pieces
        AttributeInstance spd = player.getAttribute(Attribute.MOVEMENT_SPEED);
        if (spd != null) {
            spd.removeModifier(KEY_RELIC_SPEED);
            if (relic > 0) {
                double delta = 0.0;
                for (ItemStack piece : armor) {
                    String id = ItemUtil.getCustomId(piece);
                    if (id != null && id.startsWith("ctm:iridium_")) {
                        String cls = readRelicClass(piece);
                        if ("light".equals(cls)) delta += 0.03;
                        else if ("heavy".equals(cls)) delta -= 0.015;
                    }
                }
                if (Math.abs(delta) > 0.0001) {
                    spd.addModifier(new AttributeModifier(
                        KEY_RELIC_SPEED,
                        delta,
                        AttributeModifier.Operation.ADD_SCALAR,
                        EquipmentSlotGroup.ANY
                    ));
                }
            }
        }

        if (plugin.forgeEffects() != null) {
            plugin.forgeEffects().recalculateArmor(player);
        }
    }

    public static String readRelicClass(ItemStack piece) {
        if (piece == null || !piece.hasItemMeta()) return "heavy";
        String val = piece.getItemMeta().getPersistentDataContainer().get(KEY_ARMOR_CLASS_PDC, PersistentDataType.STRING);
        return val != null ? val : "heavy";
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player p = event.getPlayer();
        var profile = plugin.db().getPlayerProfile(p.getUniqueId());
        applyCucardasHealthModifier(p, profile.cucardasExtraHp());
        Bukkit.getScheduler().runTaskLater(plugin, () -> recalculatePlayer(p), 2L);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        UUID uid = event.getPlayer().getUniqueId();
        elytraTrailCache.remove(uid);
        stateCache.remove(uid);
        trimMagicResistCache.remove(uid);
        trimVisualCache.remove(uid);
    }

    private void tickElytraTrails() {
        if (elytraTrailCache.isEmpty()) return;
        long cycle = ++elytraTrailCycle;

        for (Player p : Bukkit.getOnlinePlayers()) {
            if (!p.isGliding()) continue;
            ElytraTrailSpec spec = elytraTrailCache.get(p.getUniqueId());
            if (spec == null) continue;
            if (p.isDead() || p.isInvisible() || p.hasPotionEffect(PotionEffectType.INVISIBILITY)) continue;

            World world = p.getWorld();
            Location loc = p.getLocation();
            Vector vel = p.getVelocity();
            Vector dir = loc.getDirection();
            WingTipPair tips = ElytraTrailMath.computeWingTips(
                loc.getX(), loc.getY(), loc.getZ(),
                vel.getX(), vel.getY(), vel.getZ(),
                dir.getX(), dir.getY(), dir.getZ()
            );

            Vec3 left = tips.leftTip();
            Vec3 right = tips.rightTip();
            Particle.DustOptions leftDust = dustOptions(ElytraTrailMath.rgbForCycle(spec, cycle, false), spec.dustSize());
            Particle.DustOptions rightDust = dustOptions(ElytraTrailMath.rgbForCycle(spec, cycle, true), spec.dustSize());
            world.spawnParticle(Particle.DUST, left.x(), left.y(), left.z(), 1, 0.0, 0.0, 0.0, 0.0, leftDust);
            world.spawnParticle(Particle.DUST, right.x(), right.y(), right.z(), 1, 0.0, 0.0, 0.0, 0.0, rightDust);

            if (ElytraTrailMath.shouldEmitAccent(cycle, spec.accentEveryCycles())) {
                long accentIndex = cycle / spec.accentEveryCycles();
                Vec3 accentTip = (accentIndex & 1L) == 0L ? left : right;
                emitAccentParticle(world, accentTip, spec.accentKind(), accentIndex);
            }
        }
    }

    private static void emitAccentParticle(
        World world,
        Vec3 pos,
        ElytraTrailMath.AccentKind kind,
        long accentIndex
    ) {
        switch (kind) {
            case NETHERITE_EMBER -> {
                if (accentIndex % 3L == 0L) {
                    world.spawnParticle(Particle.FLAME, pos.x(), pos.y(), pos.z(), 1, 0.02, 0.02, 0.02, 0.01);
                } else {
                    world.spawnParticle(Particle.SMOKE, pos.x(), pos.y(), pos.z(), 1, 0.02, 0.02, 0.02, 0.01);
                }
            }
            case COBALT_SPARK -> {
                Particle pt = (accentIndex & 1L) == 0L ? Particle.ELECTRIC_SPARK : Particle.GLOW;
                world.spawnParticle(pt, pos.x(), pos.y(), pos.z(), 1, 0.02, 0.02, 0.02, 0.01);
            }
            case TUNGSTEN_FORGE -> {
                if ((accentIndex & 1L) == 0L) {
                    world.spawnParticle(Particle.LAVA, pos.x(), pos.y(), pos.z(), 1, 0.0, 0.0, 0.0, 0.0);
                } else {
                    world.spawnParticle(Particle.FLAME, pos.x(), pos.y(), pos.z(), 1, 0.02, 0.02, 0.02, 0.008);
                }
            }
            case IRIDIUM_RADIANCE ->
                world.spawnParticle(Particle.END_ROD, pos.x(), pos.y(), pos.z(), 1, 0.01, 0.01, 0.01, 0.005);
            case IRIDIUM_DARK_VOID ->
                world.spawnParticle(Particle.REVERSE_PORTAL, pos.x(), pos.y(), pos.z(), 1, 0.02, 0.02, 0.02, 0.01);
        }
    }

    private static Particle.DustOptions dustOptions(int rgb, float size) {
        int sizeBits = Float.floatToRawIntBits(size);
        long key = (((long) (rgb & 0xFFFFFF)) << 32) | (sizeBits & 0xFFFFFFFFL);
        return DUST_CACHE.computeIfAbsent(key, k -> new Particle.DustOptions(Color.fromRGB(rgb & 0xFFFFFF), size));
    }

    @EventHandler
    public void onRespawn(PlayerRespawnEvent event) {
        Player p = event.getPlayer();
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            applyCucardasHealthModifier(p, 0.0);
            recalculatePlayer(p);
        }, 2L);
    }

    @EventHandler
    public void onInventoryClick(InventoryClickEvent event) {
        if (event.getWhoClicked() instanceof Player p) {
            Bukkit.getScheduler().runTaskLater(plugin, () -> recalculatePlayer(p), 1L);
        }
    }

    @EventHandler
    public void onInteract(PlayerInteractEvent event) {
        Bukkit.getScheduler().runTaskLater(plugin, () -> recalculatePlayer(event.getPlayer()), 1L);
    }

    /**
     * Preserves T2 class identity (light/heavy/magic) into PDC ctm:armor_class
     * when upgrading in the Smithing Table to Tier 3 Relic Iridium armor.
     */
    @EventHandler(priority = EventPriority.HIGH)
    public void onPrepareSmithing(PrepareSmithingEvent event) {
        ItemStack result = event.getResult();
        if (result == null || result.getType().isAir()) return;
        String resId = ItemUtil.getCustomId(result);
        if (resId == null || !resId.startsWith("ctm:iridium_")) return;

        ItemStack base = event.getInventory().getInputEquipment();
        String baseId = ItemUtil.getCustomId(base);
        if (baseId == null || resId.equals(baseId)) return;

        String armorClass;
        String classLabel;
        if (baseId.startsWith("ctm:titanium_")) {
            armorClass = "light";
            classLabel = "<#38BDF8>Ligera (Titanio)";
        } else if (baseId.startsWith("ctm:cobalt_")) {
            armorClass = "magic";
            classLabel = "<#60A5FA>Mágica (Cobalto)";
        } else {
            armorClass = "heavy";
            classLabel = "<#FACC15>Pesada (Tungsteno)";
        }

        ItemStack cloned = result.clone();
        ItemMeta meta = cloned.getItemMeta();
        if (meta != null) {
            meta.getPersistentDataContainer().set(KEY_ARMOR_CLASS_PDC, PersistentDataType.STRING, armorClass);
            var existingLore = meta.lore();
            java.util.List<net.kyori.adventure.text.Component> newLore = existingLore != null
                ? new java.util.ArrayList<>(existingLore)
                : new java.util.ArrayList<>();
            newLore.add(TextUtil.mm("<!i><#94A3B8>Identidad heredada: " + classLabel));
            meta.lore(newLore);
            cloned.setItemMeta(meta);
        }
        event.setResult(cloned);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPlayerDamaged(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player p)) return;
        SetState s = getState(p.getUniqueId());

        // Heavy 2-piece: -15% fire damage (-18.75% Relic)
        if (s.hasHeavy2() && (event.getCause() == EntityDamageEvent.DamageCause.FIRE
                || event.getCause() == EntityDamageEvent.DamageCause.FIRE_TICK
                || event.getCause() == EntityDamageEvent.DamageCause.LAVA
                || event.getCause() == EntityDamageEvent.DamageCause.HOT_FLOOR)) {
            double mult = s.hasRelic4() ? 0.8125 : 0.85;
            event.setDamage(event.getDamage() * mult);
        }

        // Light 4-piece: Paso del Tunche — 12% chance to evade 40% projectile damage (CD 6s)
        if (s.hasLight4() && event instanceof EntityDamageByEntityEvent edbe && edbe.getDamager() instanceof Projectile) {
            long now = System.currentTimeMillis();
            if (tuncheEvadeCd.getOrDefault(p.getUniqueId(), 0L) <= now && ThreadLocalRandom.current().nextDouble() < 0.12) {
                tuncheEvadeCd.put(p.getUniqueId(), now + 6_000L);
                event.setDamage(event.getDamage() * 0.60);
                p.getWorld().spawnParticle(Particle.CLOUD, p.getLocation().add(0, 1, 0), 8, 0.3, 0.4, 0.3, 0.02);
                p.sendActionBar(TextUtil.mm("<#38BDF8>💨 Paso del Tunche: -40% daño de proyectil"));
            }
        }

        // Relic 4-piece: Aura del Sol y la Ceniza (+8% resistance to Major Bosses + subtle combat particles)
        if (s.hasRelic4() && event instanceof EntityDamageByEntityEvent edbe) {
            if (edbe.getDamager().getScoreboardTags().contains("ctm_major_boss")) {
                event.setDamage(event.getDamage() * 0.92);
            }
            p.getWorld().spawnParticle(Particle.WAX_ON, p.getLocation().add(0, 1.0, 0), 4, 0.35, 0.4, 0.35, 0.01);
        }

        // Heavy 4-piece: Baluarte Andino — dropping below 40% HP grants 4 HP Absorption (6s, CD 25s)
        if (s.hasHeavy4()) {
            AttributeInstance maxAttr = p.getAttribute(Attribute.MAX_HEALTH);
            double maxHp = maxAttr != null ? maxAttr.getValue() : 20.0;
            double afterHp = p.getHealth() - event.getFinalDamage();
            long now = System.currentTimeMillis();
            if (afterHp > 0 && afterHp < maxHp * 0.40 && baluarteCd.getOrDefault(p.getUniqueId(), 0L) <= now) {
                baluarteCd.put(p.getUniqueId(), now + 25_000L);
                p.addPotionEffect(new PotionEffect(PotionEffectType.ABSORPTION, 6 * 20, 0, true, true));
                p.getWorld().spawnParticle(Particle.TOTEM_OF_UNDYING, p.getLocation().add(0, 1, 0), 12, 0.4, 0.5, 0.4, 0.05);
                p.sendActionBar(TextUtil.mm("<#FACC15>🛡 Baluarte Andino activado (+4 HP escudo · 6s)"));
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPlayerAttack(EntityDamageByEntityEvent event) {
        if (!(event.getDamager() instanceof Player p)) return;
        SetState s = getState(p.getUniqueId());

        // Light 2-piece: +5% crit chance (+25% damage), Relic 4p upgrades by +25% (6.25%)
        if (s.hasLight2()) {
            double chance = s.hasRelic4() ? 0.0625 : 0.05;
            if (ThreadLocalRandom.current().nextDouble() < chance) {
                event.setDamage(event.getDamage() * 1.25);
                p.getWorld().spawnParticle(Particle.CRIT, event.getEntity().getLocation().add(0, 1, 0), 10, 0.3, 0.3, 0.3, 0.1);
            }
        }
        // Light 4-piece: Paso del Tunche speed burst on hit (CD 6s)
        if (s.hasLight4()) {
            long now = System.currentTimeMillis();
            if (tuncheEvadeCd.getOrDefault(p.getUniqueId(), 0L) <= now) {
                p.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, 40, 0, true, false));
            }
        }
    }
}
