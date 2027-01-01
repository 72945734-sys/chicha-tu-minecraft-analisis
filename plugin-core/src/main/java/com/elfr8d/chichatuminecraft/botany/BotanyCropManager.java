package com.elfr8d.chichatuminecraft.botany;

import com.elfr8d.chichatuminecraft.ChichaTuMinecraftCore;
import com.elfr8d.chichatuminecraft.botany.BotanyCropRules.AmethystBonemealResult;
import com.elfr8d.chichatuminecraft.botany.BotanyCropRules.BonemealAction;
import com.elfr8d.chichatuminecraft.botany.BotanyCropRules.BonemealMode;
import com.elfr8d.chichatuminecraft.botany.BotanyCropRules.CropBlockType;
import com.elfr8d.chichatuminecraft.botany.BotanyCropRules.HarvestOutcome;
import com.elfr8d.chichatuminecraft.botany.BotanyCropRules.PlantDecision;
import com.elfr8d.chichatuminecraft.botany.BotanyCropRules.WateringCanResult;
import com.elfr8d.chichatuminecraft.botany.BotanyMetadata.BotanyItemKind;
import com.elfr8d.chichatuminecraft.db.BotanyRepository;
import com.elfr8d.chichatuminecraft.db.BotanyRepository.BotanyCropRecord;
import com.elfr8d.chichatuminecraft.economy.EconomyConfig;
import com.elfr8d.chichatuminecraft.util.AuthBridge;
import com.elfr8d.chichatuminecraft.util.ItemUtil;
import com.elfr8d.chichatuminecraft.util.TextUtil;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import net.momirealms.craftengine.bukkit.api.CraftEngineBlocks;
import net.momirealms.craftengine.bukkit.api.event.CustomBlockBreakEvent;
import net.momirealms.craftengine.core.block.BlockDefinition;
import net.momirealms.craftengine.core.block.ImmutableBlockState;
import net.momirealms.craftengine.core.block.property.Property;
import net.momirealms.craftengine.core.util.Key;
import net.momirealms.craftengine.libraries.nbt.CompoundTag;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.FluidCollisionMode;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.Bisected;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockFertilizeEvent;
import org.bukkit.event.block.BlockFromToEvent;
import org.bukkit.event.block.BlockPhysicsEvent;
import org.bukkit.event.block.BlockPistonExtendEvent;
import org.bukkit.event.block.BlockPistonRetractEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.player.PlayerHarvestBlockEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Gestor de cultivos de Genética Botánica en el mundo:
 * plantado con firma de cultivador y cupo {@code farmer}, crecimiento por etapas cada 40 ticks,
 * partículas RGB en madurez, guardias anti-exploit y cosecha manual con deduplicación.
 */
public final class BotanyCropManager implements Listener {

    private static final NamespacedKey PDC_CUSTOM_ID = new NamespacedKey("ctm", "custom_id");
    private static final PlainTextComponentSerializer PLAIN = PlainTextComponentSerializer.plainText();
    private static final long TICK_INTERVAL_TICKS = 20L;
    private static final double PARTICLE_RANGE_SQ = 16.0 * 16.0;
    private static final long BREAK_DEDUPE_WINDOW_MS = 1000L;
    private static final long BLOCKED_MATURE_RETRY_MS = 30_000L;

    private final ChichaTuMinecraftCore plugin;
    private final BotanyRepository botanyRepo;
    private final Set<String> knownCropCoords = ConcurrentHashMap.newKeySet();
    private final ConcurrentHashMap<String, Long> recentBreakDedupe = new ConcurrentHashMap<>();
    private BukkitTask task;

    public BotanyCropManager(ChichaTuMinecraftCore plugin, BotanyRepository botanyRepo) {
        this.plugin = plugin;
        this.botanyRepo = botanyRepo;
        reloadKnownCropCoords();
    }

    public void start() {
        stop();
        reloadKnownCropCoords();
        this.task = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, TICK_INTERVAL_TICKS, TICK_INTERVAL_TICKS);
    }

    public void stop() {
        if (this.task != null) {
            this.task.cancel();
            this.task = null;
        }
    }

    private void reloadKnownCropCoords() {
        knownCropCoords.clear();
        for (BotanyCropRecord rec : botanyRepo.listDueCrops(Long.MAX_VALUE)) {
            knownCropCoords.add(coordKey(rec.world(), rec.x(), rec.y(), rec.z()));
        }
        for (BotanyCropRecord rec : botanyRepo.listMatureCrops()) {
            knownCropCoords.add(coordKey(rec.world(), rec.x(), rec.y(), rec.z()));
        }
    }

    // ==================== CONSTRUCCIÓN E IDENTIFICACIÓN DE ÍTEMS ====================

    public static ItemStack buildSeedItem(BotanyGenome genome) {
        return buildBotanyItem(BotanyCropRules.WEED_SEED_ID, genome, BotanyItemKind.SEED);
    }

    public static ItemStack buildBudItem(BotanyGenome genome) {
        return buildBotanyItem(BotanyCropRules.WEED_BUD_ID, genome, BotanyItemKind.FRESH_BUD);
    }

    public static ItemStack buildDriedBudItem(BotanyGenome genome) {
        return buildBotanyItem(BotanyCropRules.WEED_BUD_DRIED_ID, genome, BotanyItemKind.DRIED_BUD);
    }

    private static ItemStack buildBotanyItem(String customId, BotanyGenome genome, BotanyItemKind kind) {
        boolean isBud = kind.isAnyBud();
        ItemStack item = ItemUtil.buildItem(customId, 1);
        if (item == null || item.getType().isAir()) {
            item = new ItemStack(isBud ? Material.GREEN_DYE : Material.WHEAT_SEEDS, 1);
        }
        if (ItemUtil.getCustomId(item) == null) {
            ItemMeta meta = item.getItemMeta();
            if (meta != null) {
                meta.getPersistentDataContainer().set(PDC_CUSTOM_ID, PersistentDataType.STRING, customId);
                item.setItemMeta(meta);
            }
        }
        BotanyMetadata.applyMetadata(item, genome, kind);
        return item;
    }

    public static boolean isSeedItem(ItemStack item) {
        if (item == null || item.getType().isAir()) {
            return false;
        }
        String customId = ItemUtil.getCustomId(item);
        if (BotanyCropRules.WEED_BUD_ID.equals(customId)
            || BotanyCropRules.WEED_BUD_DRIED_ID.equals(customId)
            || BotanyCropRules.WEED_JOINT_ID.equals(customId)
            || BotanyCropRules.AMETHYST_BONEMEAL_ID.equals(customId)
            || BotanyCropRules.WATERING_CAN_ID.equals(customId)) {
            return false;
        }
        if (BotanyCropRules.WEED_SEED_ID.equals(customId)) {
            return true;
        }
        if (customId == null && BotanyMetadata.readGenome(item).isPresent()) {
            ItemMeta meta = item.getItemMeta();
            if (meta != null && meta.hasDisplayName()) {
                String plain = PLAIN.serialize(meta.displayName());
                if (plain.contains("Cogollo") || plain.contains("Porro")) {
                    return false;
                }
            }
            return true;
        }
        return false;
    }

    // ==================== SCHEDULER: CRECIMIENTO Y PARTÍCULAS ====================

    private void tick() {
        EconomyConfig eco = plugin.economyConfig();
        if (eco == null || !eco.botanyEnabled()) {
            return;
        }
        long now = System.currentTimeMillis();
        advanceDueCrops(eco, now);
        emitMatureParticles();
    }

    private void advanceDueCrops(EconomyConfig eco, long now) {
        List<BotanyCropRecord> due = botanyRepo.listDueCrops(now);
        for (BotanyCropRecord crop : due) {
            World world = Bukkit.getWorld(crop.world());
            if (world == null || !world.isChunkLoaded(crop.x() >> 4, crop.z() >> 4)) {
                continue;
            }
            int nextStage = Math.min(BotanyCropRules.MATURE_STAGE, crop.stage() + 1);
            if (nextStage >= BotanyCropRules.MATURE_STAGE && !canOccupyUpperHalf(world.getBlockAt(crop.x(), crop.y() + 1, crop.z()))) {
                botanyRepo.updateCropStage(crop.world(), crop.x(), crop.y(), crop.z(), crop.stage(), now + BLOCKED_MATURE_RETRY_MS);
                continue;
            }
            BotanyGenome genome = BotanyGenome.tryDeserialize(crop.genomeJson()).orElse(null);

            long nextStageAt = 0L;
            if (nextStage < BotanyCropRules.MATURE_STAGE) {
                int planterFarmerLevel = resolveFarmerLevel(crop.planterUuid());
                long stageMillis = BotanyCropRules.computeStageDurationMillis(
                    genome,
                    planterFarmerLevel,
                    eco.botanyGrowthMinutesTier1(),
                    eco.botanyGrowthMinutesTier2(),
                    eco.botanyGrowthMinutesTier3()
                );
                nextStageAt = now + stageMillis;
            }

            CropBlockType blockType = BotanyCropRules.resolveCropBlockType(genome, crop.corrupted());
            placeCropBlock(new Location(world, crop.x(), crop.y(), crop.z()), blockType, nextStage);
            botanyRepo.updateCropStage(crop.world(), crop.x(), crop.y(), crop.z(), nextStage, nextStageAt);
        }
    }

    private void emitMatureParticles() {
        List<BotanyCropRecord> mature = botanyRepo.listMatureCrops();
        for (BotanyCropRecord crop : mature) {
            World world = Bukkit.getWorld(crop.world());
            if (world == null || !world.isChunkLoaded(crop.x() >> 4, crop.z() >> 4)) {
                continue;
            }
            double cx = crop.x() + 0.5;
            double cy = crop.y() + 1.05;
            double cz = crop.z() + 0.5;
            if (!hasPlayerNear(world, cx, cy, cz)) {
                continue;
            }
            BotanyGenome genome = BotanyGenome.tryDeserialize(crop.genomeJson()).orElse(null);
            int rgb = (crop.corrupted() || genome == null)
                ? BotanyColorPalette.WITHERED_RGB
                : genome.tintRgb();
            BotanyVisualTier visualTier = (crop.corrupted() || genome == null)
                ? BotanyVisualTier.WITHERED
                : BotanyGeneticsMath.computeVisualTier(genome);

            Location columnLoc = new Location(world, cx, cy, cz);
            Location canopyLoc = new Location(world, cx, crop.y() + 1.40, cz);
            int dustCount = ThreadLocalRandom.current().nextInt(6, 11);
            Particle.DustOptions dust = new Particle.DustOptions(Color.fromRGB(rgb & 0xFFFFFF), 1.15f);
            spawnCropParticle(world, columnLoc, Particle.DUST, dustCount, 0.34, 0.65, 0.34, 0.0, dust);

            if (crop.corrupted() || visualTier == BotanyVisualTier.WITHERED) {
                spawnCropParticle(world, columnLoc, Particle.SMOKE, 3, 0.28, 0.45, 0.28, 0.01, null);
            } else {
                switch (visualTier) {
                    case SELECTA -> spawnCropParticle(world, canopyLoc, Particle.HAPPY_VILLAGER, 2, 0.30, 0.35, 0.30, 0.0, null);
                    case PREMIUM -> {
                        spawnCropParticle(world, canopyLoc, Particle.END_ROD, 3, 0.32, 0.40, 0.32, 0.012, null);
                        spawnCropParticle(world, canopyLoc, Particle.WAX_ON, 2, 0.30, 0.35, 0.30, 0.0, null);
                    }
                    case PURE_RELIC -> {
                        spawnCropParticle(world, canopyLoc, Particle.END_ROD, 4, 0.34, 0.45, 0.34, 0.015, null);
                        spawnCropParticle(world, canopyLoc, Particle.ENCHANT, 3, 0.38, 0.40, 0.38, 0.2, null);
                    }
                    default -> {}
                }
            }
        }
    }

    private void spawnCropParticle(
        World world,
        Location loc,
        Particle particle,
        int count,
        double ox,
        double oy,
        double oz,
        double extra,
        Object data
    ) {
        double cx = loc.getX();
        double cy = loc.getY();
        double cz = loc.getZ();
        for (Player viewer : world.getPlayers()) {
            Location vLoc = viewer.getLocation();
            double dx = vLoc.getX() - cx;
            double dy = vLoc.getY() - cy;
            double dz = vLoc.getZ() - cz;
            if (dx * dx + dy * dy + dz * dz > PARTICLE_RANGE_SQ) {
                continue;
            }
            if (plugin.cosmetics() != null && plugin.cosmetics().isThirdPartyParticlesHidden(viewer.getUniqueId())) {
                continue;
            }
            if (data != null) {
                viewer.spawnParticle(particle, loc, count, ox, oy, oz, extra, data);
            } else {
                viewer.spawnParticle(particle, loc, count, ox, oy, oz, extra);
            }
        }
    }

    private static boolean hasPlayerNear(World world, double cx, double cy, double cz) {
        for (Player player : world.getPlayers()) {
            Location loc = player.getLocation();
            double dx = loc.getX() - cx;
            double dy = loc.getY() - cy;
            double dz = loc.getZ() - cz;
            if (dx * dx + dy * dy + dz * dz <= PARTICLE_RANGE_SQ) {
                return true;
            }
        }
        return false;
    }

    // ==================== PLANTADO Y BONE MEAL (PlayerInteractEvent) ====================

    /**
     * Omite {@code ignoreCancelled = true} por regla de Paper 26.3 y valida mediante {@link AuthBridge#isAuthenticated(Player)}.
     */
    @EventHandler(priority = EventPriority.HIGH)
    public void onPlayerInteract(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) {
            return;
        }
        Action action = event.getAction();
        if (action != Action.RIGHT_CLICK_BLOCK && action != Action.RIGHT_CLICK_AIR) {
            return;
        }
        Player p = event.getPlayer();
        if (!AuthBridge.isAuthenticated(p)) {
            return;
        }

        ItemStack item = event.getItem();
        if (item == null || item.getType().isAir()) {
            return;
        }

        Block clicked = event.getClickedBlock();
        if (ItemUtil.isCustomId(item, BotanyCropRules.WATERING_CAN_ID)) {
            handleWateringCanInteract(event, p, clicked, item);
            return;
        }

        if (action != Action.RIGHT_CLICK_BLOCK || clicked == null) {
            return;
        }

        Block baseClicked = resolveBaseCropBlock(clicked);
        if (ItemUtil.isCustomId(item, BotanyCropRules.AMETHYST_BONEMEAL_ID) && baseClicked != null) {
            handleAmethystBonemealInteract(event, p, baseClicked, item);
            return;
        }

        if (item.getType() == Material.BONE_MEAL && baseClicked != null) {
            handleBonemealInteract(event, p, baseClicked);
            return;
        }

        if (!isSeedItem(item)) {
            return;
        }

        if (event.getBlockFace() != BlockFace.UP) {
            return;
        }

        EconomyConfig eco = plugin.economyConfig();
        Block target = clicked.getRelative(BlockFace.UP);
        if (resolveBaseCropBlock(target) != null) {
            event.setCancelled(true);
            return;
        }

        event.setCancelled(true);

        boolean validSoil = BotanyCropRules.isValidSoilName(clicked.getType().name());
        boolean airAbove = target.getType().isAir();
        boolean canBuild = plugin.wg().canBuild(p, target.getLocation());

        BotanyGenome seedGenome = BotanyMetadata.readGenome(item)
            .orElseGet(() -> BotanyGeneticsMath.rollWildSeed(ThreadLocalRandom.current()));
        int farmerLevel = plugin.jobs().getJobLevel(p.getUniqueId(), "farmer");
        int activeGeneticCrops = seedGenome.isSigned()
            ? botanyRepo.countActiveGeneticCrops(p.getUniqueId())
            : 0;

        PlantDecision decision = BotanyCropRules.evaluatePlanting(
            eco != null && eco.botanyEnabled(),
            seedGenome,
            p.getUniqueId(),
            farmerLevel,
            activeGeneticCrops,
            eco != null ? eco.botanySlotsBase() : BotanyGeneticsMath.DEFAULT_SLOTS_BASE,
            eco != null ? eco.botanySlotsPerLevel() : BotanyGeneticsMath.DEFAULT_SLOTS_PER_LEVEL,
            eco != null ? eco.botanyLevel10BonusSlots() : BotanyGeneticsMath.DEFAULT_LEVEL_10_BONUS_SLOTS,
            eco != null ? eco.botanyMaxActiveCropsCap() : BotanyGeneticsMath.DEFAULT_MAX_ACTIVE_CROPS_CAP,
            validSoil,
            airAbove,
            canBuild
        );

        if (!decision.allowed()) {
            sendPlantDeniedMessage(p, decision);
            p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.8f, 1.0f);
            return;
        }

        long now = System.currentTimeMillis();
        long stageMillis = BotanyCropRules.computeStageDurationMillis(
            decision.plantedGenome(),
            farmerLevel,
            eco.botanyGrowthMinutesTier1(),
            eco.botanyGrowthMinutesTier2(),
            eco.botanyGrowthMinutesTier3()
        );

        String breederUuidStr = decision.plantedGenome().breederUuid() != null
            ? decision.plantedGenome().breederUuid()
            : "";

        BotanyCropRecord record = new BotanyCropRecord(
            target.getWorld().getName(),
            target.getX(),
            target.getY(),
            target.getZ(),
            breederUuidStr,
            p.getUniqueId().toString(),
            decision.corrupted(),
            decision.plantedGenome().toJson(),
            0,
            now,
            now + stageMillis
        );

        if (!botanyRepo.upsertCrop(record)) {
            p.sendMessage(TextUtil.msg("<#F87171>No se pudo registrar el cultivo en la base de datos."));
            return;
        }

        knownCropCoords.add(coordKey(target));
        placeCropBlock(target.getLocation(), decision.blockType(), 0);

        if (p.getGameMode() != GameMode.CREATIVE) {
            item.setAmount(item.getAmount() - 1);
        }

        if (decision.corrupted()) {
            p.playSound(target.getLocation(), Sound.BLOCK_NETHER_WART_BREAK, 0.9f, 0.75f);
            p.sendMessage(TextUtil.msg("<#F87171>⚠ Esta semilla pertenece a otro cultivador: la cepa ajena se marchitó al tocar la tierra."));
        } else {
            p.playSound(target.getLocation(), Sound.ITEM_CROP_PLANT, 0.9f, 1.1f);
            BotanyVisualTier vTier = BotanyGeneticsMath.computeVisualTier(decision.plantedGenome());
            if (decision.plantedGenome().isSigned()) {
                p.sendMessage(TextUtil.msg("<#4ADE80>🌱 Semilla plantada (" + vTier.colorTag() + vTier.displayName()
                    + "<#4ADE80>) · Cupos genéticos: <#FACC15>" + (decision.activeGeneticCrops() + 1)
                    + "/" + decision.maxSlots() + "<#4ADE80>."));
            } else {
                p.sendMessage(TextUtil.msg("<#4ADE80>🌱 Semilla Silvestre plantada (" + vTier.colorTag() + vTier.displayName() + "<#4ADE80>)."));
            }
        }
    }

    private void sendPlantDeniedMessage(Player p, PlantDecision decision) {
        switch (decision.denyReason()) {
            case DISABLED -> p.sendMessage(TextUtil.msg("<#F87171>La Genética Botánica está deshabilitada."));
            case INVALID_SOIL -> p.sendMessage(TextUtil.msg("<#F87171>Solo puedes plantar sobre tierra de cultivo, tierra, césped, podzol o bloque de musgo."));
            case BLOCKED_ABOVE -> p.sendMessage(TextUtil.msg("<#F87171>Necesitas un bloque de aire libre encima para plantar."));
            case NO_BUILD_PERMISSION -> p.sendMessage(TextUtil.msg("<#F87171>No tienes permiso para plantar en esta zona protegida."));
            case FARMER_REQUIRED -> p.sendMessage(TextUtil.msg("<#F87171>Necesitas el oficio <#FACC15>Agricultor Nv. 1+ <#F87171>para plantar semillas genéticas firmadas."));
            case CROP_LIMIT_REACHED -> p.sendMessage(TextUtil.msg("<#F87171>Alcanzaste tu cupo de cultivos genéticos activos (<#FACC15>"
                + decision.activeGeneticCrops() + "/" + decision.maxSlots() + "<#F87171>). Sube de nivel en Agricultor."));
            case NONE -> {}
        }
    }

    private void handleWateringCanInteract(PlayerInteractEvent event, Player p, Block clicked, ItemStack item) {
        EconomyConfig eco = plugin.economyConfig();
        if (eco == null || !eco.botanyEnabled()) {
            event.setCancelled(true);
            p.sendMessage(TextUtil.msg("<#F87171>La Genética Botánica está deshabilitada."));
            return;
        }
        int maxCharges = BotanyMetadata.getWateringCanMaxCharges(item, eco.botanyWateringCanMaxCharges());
        int charges = Math.min(maxCharges, BotanyMetadata.getWateringCanCharges(item));

        // 1. Si hizo clic derecho sobre una planta registrada, regarla para florecer al instante (etapa 2 -> 3)
        Block baseCrop = clicked != null ? resolveBaseCropBlock(clicked) : null;
        if (baseCrop != null) {
            Optional<BotanyCropRecord> recOpt = findCrop(baseCrop);
            if (recOpt.isEmpty()) {
                return;
            }
            event.setCancelled(true);
            if (!plugin.wg().canBuild(p, baseCrop.getLocation())) {
                p.sendMessage(TextUtil.msg("<#F87171>No tienes permiso para regar en esta zona protegida."));
                p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.7f, 1.0f);
                return;
            }
            BotanyCropRecord rec = recOpt.get();
            boolean canOccupyUpper = canOccupyUpperHalf(baseCrop.getRelative(BlockFace.UP));
            WateringCanResult res = BotanyCropRules.evaluateWateringCan(true, rec.stage(), charges, canOccupyUpper);
            switch (res) {
                case APPLY_MATURE -> {
                    BotanyGenome genome = BotanyGenome.tryDeserialize(rec.genomeJson()).orElse(null);
                    CropBlockType blockType = BotanyCropRules.resolveCropBlockType(genome, rec.corrupted());
                    placeCropBlock(baseCrop.getLocation(), blockType, BotanyCropRules.MATURE_STAGE);
                    botanyRepo.updateCropStage(rec.world(), rec.x(), rec.y(), rec.z(), BotanyCropRules.MATURE_STAGE, 0L);

                    int nextCharges = p.getGameMode() == GameMode.CREATIVE ? charges : Math.max(0, charges - 1);
                    if (p.getGameMode() != GameMode.CREATIVE) {
                        BotanyMetadata.applyWateringCanMetadata(item, nextCharges, maxCharges);
                    }

                    Location fxLoc = baseCrop.getLocation().add(0.5, 1.0, 0.5);
                    World w = baseCrop.getWorld();
                    w.spawnParticle(Particle.SPLASH, fxLoc, 18, 0.35, 0.45, 0.35, 0.08);
                    w.spawnParticle(Particle.FALLING_WATER, fxLoc.clone().add(0, 0.5, 0), 10, 0.25, 0.25, 0.25, 0.0);
                    w.spawnParticle(Particle.HAPPY_VILLAGER, fxLoc, 10, 0.35, 0.55, 0.35, 0.0);
                    w.playSound(fxLoc, Sound.ITEM_BUCKET_EMPTY, 0.85f, 1.15f);
                    w.playSound(fxLoc, Sound.ENTITY_PLAYER_LEVELUP, 0.5f, 1.5f);
                    p.sendActionBar(TextUtil.mm("<#38BDF8>💧 ¡Planta regada! <#4ADE80>Floreció a etapa 3/3 <#CBD5E1>(" + nextCharges + "/" + maxCharges + " agua)."));
                }
                case EMPTY_CAN -> {
                    p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.7f, 1.0f);
                    p.sendActionBar(TextUtil.mm("<#F87171>💧 Tu regadera está vacía. <#38BDF8>Clic der. en agua o caldero para llenarla."));
                }
                case TOO_YOUNG -> {
                    p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.7f, 1.1f);
                    p.sendActionBar(TextUtil.mm("<#FACC15>🌱 Aún muy joven (" + rec.stage() + "/3). <#CBD5E1>Llévala a etapa 2 primero (o usa Polvo de Amatista)."));
                }
                case ALREADY_MATURE -> {
                    p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.7f, 1.1f);
                    p.sendActionBar(TextUtil.mm("<#4ADE80>🌿 Esta planta ya está completamente madura."));
                }
                case BLOCKED_ABOVE -> {
                    p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.7f, 0.9f);
                    p.sendActionBar(TextUtil.mm("<#F87171>⚠ Libera 1 bloque de aire encima para que florezca (mide 2 bloques)."));
                }
                case NOT_REGISTERED -> {}
            }
            return;
        }

        // 2. Si NO apuntó a una planta, revisar si apunta a agua o caldero con agua para llenar la regadera
        Block waterBlock = null;
        if (clicked != null && (clicked.getType() == Material.WATER || clicked.getType() == Material.WATER_CAULDRON)) {
            waterBlock = clicked;
        } else {
            Block targetFluid = p.getTargetBlockExact(5, FluidCollisionMode.SOURCE_ONLY);
            if (targetFluid != null && (targetFluid.getType() == Material.WATER || targetFluid.getType() == Material.WATER_CAULDRON)) {
                waterBlock = targetFluid;
            }
        }
        event.setCancelled(true);
        if (waterBlock != null) {
            BotanyMetadata.applyWateringCanMetadata(item, maxCharges, maxCharges);
            Location fxLoc = waterBlock.getLocation().add(0.5, 0.85, 0.5);
            waterBlock.getWorld().spawnParticle(Particle.SPLASH, fxLoc, 14, 0.25, 0.15, 0.25, 0.05);
            waterBlock.getWorld().playSound(fxLoc, Sound.ITEM_BUCKET_FILL, 0.85f, 1.15f);
            p.sendActionBar(TextUtil.mm("<#38BDF8>💧 Regadera llena (" + maxCharges + "/" + maxCharges + ")."));
        } else if (charges <= 0) {
            p.sendActionBar(TextUtil.mm("<#94A3B8>💧 Apunta a agua o un caldero con agua para llenar la regadera."));
        }
    }

    private void handleAmethystBonemealInteract(PlayerInteractEvent event, Player p, Block cropBlock, ItemStack item) {
        Optional<BotanyCropRecord> recOpt = findCrop(cropBlock);
        if (recOpt.isEmpty()) {
            return;
        }
        event.setCancelled(true);
        if (!plugin.wg().canBuild(p, cropBlock.getLocation())) {
            p.sendMessage(TextUtil.msg("<#F87171>No tienes permiso para fertilizar en esta zona protegida."));
            p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.7f, 1.0f);
            return;
        }
        EconomyConfig eco = plugin.economyConfig();
        if (eco == null || !eco.botanyEnabled()) {
            p.sendMessage(TextUtil.msg("<#F87171>La Genética Botánica está deshabilitada."));
            return;
        }

        BotanyCropRecord rec = recOpt.get();
        AmethystBonemealResult res = BotanyCropRules.evaluateAmethystBonemeal(true, rec.stage());
        switch (res) {
            case ALREADY_MATURE -> {
                p.playSound(cropBlock.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.7f, 1.1f);
                p.sendMessage(TextUtil.msg("<#4ADE80>🌿 Esta planta ya está completamente madura."));
            }
            case STAGE_LIMIT_REACHED -> {
                p.playSound(cropBlock.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.75f, 1.2f);
                p.sendMessage(TextUtil.msg("<#C084FC>✨ Esta planta ya alcanzó la etapa 2: <#CBD5E1>la etapa 3 (floración) debe crecer sola."));
            }
            case APPLY_ADVANCE -> {
                int nextStage = Math.min(BotanyCropRules.AMETHYST_BONEMEAL_MAX_TARGET_STAGE, rec.stage() + 1);
                BotanyGenome genome = BotanyGenome.tryDeserialize(rec.genomeJson()).orElse(null);
                int planterFarmerLevel = resolveFarmerLevel(rec.planterUuid());
                long stageMillis = BotanyCropRules.computeStageDurationMillis(
                    genome,
                    planterFarmerLevel,
                    eco.botanyGrowthMinutesTier1(),
                    eco.botanyGrowthMinutesTier2(),
                    eco.botanyGrowthMinutesTier3()
                );
                long now = System.currentTimeMillis();
                CropBlockType blockType = BotanyCropRules.resolveCropBlockType(genome, rec.corrupted());
                placeCropBlock(cropBlock.getLocation(), blockType, nextStage);
                botanyRepo.updateCropStage(rec.world(), rec.x(), rec.y(), rec.z(), nextStage, now + stageMillis);

                if (p.getGameMode() != GameMode.CREATIVE) {
                    item.setAmount(item.getAmount() - 1);
                }

                Location fxLoc = cropBlock.getLocation().add(0.5, 0.6, 0.5);
                cropBlock.getWorld().spawnParticle(Particle.HAPPY_VILLAGER, fxLoc, 8, 0.3, 0.3, 0.3, 0.0);
                Particle.DustOptions amethystDust = new Particle.DustOptions(Color.fromRGB(0xC084FC), 1.15f);
                cropBlock.getWorld().spawnParticle(Particle.DUST, fxLoc, 10, 0.32, 0.32, 0.32, 0.0, amethystDust);
                cropBlock.getWorld().playSound(fxLoc, Sound.BLOCK_AMETHYST_BLOCK_CHIME, 0.9f, 1.15f);

                if (nextStage >= BotanyCropRules.AMETHYST_BONEMEAL_MAX_TARGET_STAGE) {
                    p.sendMessage(TextUtil.msg("<#C084FC>✨ ¡Polvo de Amatista aplicado! Etapa <#FACC15>2/3<#C084FC>. <#CBD5E1>La etapa 3 florecerá sola."));
                } else {
                    p.sendMessage(TextUtil.msg("<#C084FC>✨ ¡Polvo de Amatista aplicado! Etapa <#FACC15>" + nextStage + "/3<#C084FC>."));
                }
            }
            case NOT_REGISTERED -> {}
        }
    }

    private void handleBonemealInteract(PlayerInteractEvent event, Player p, Block cropBlock) {
        Optional<BotanyCropRecord> recOpt = findCrop(cropBlock);
        if (recOpt.isEmpty()) {
            return;
        }
        event.setCancelled(true);
        BonemealMode mode = BonemealMode.fromString(plugin.economyConfig().botanyBonemealMode());
        BotanyCropRecord rec = recOpt.get();
        BonemealAction action = BotanyCropRules.evaluateBonemeal(mode, true, rec.corrupted());
        if (action == BonemealAction.CORRUPT_TO_WITHERED) {
            corruptCropFromBonemeal(rec, cropBlock);
            p.playSound(cropBlock.getLocation(), Sound.BLOCK_NETHER_WART_BREAK, 0.9f, 0.7f);
            p.sendMessage(TextUtil.msg("<#F87171>⚠ El polvo de hueso quemó la cepa: la planta se marchitó y perdió sus efectos positivos."));
        } else {
            p.playSound(cropBlock.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.7f, 1.1f);
            p.sendMessage(TextUtil.msg("<#F87171>El polvo de hueso común no funciona aquí. <#C084FC>Usa Polvo de Hueso de Amatista <#94A3B8>(Polvo de Hueso + Amatista) para acelerar hasta la etapa 2."));
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBlockFertilize(BlockFertilizeEvent event) {
        BonemealMode mode = BonemealMode.fromString(plugin.economyConfig().botanyBonemealMode());
        Block base = resolveBaseCropBlock(event.getBlock());
        if (base != null) {
            applyFertilizeGuard(event, base, mode);
            return;
        }
        for (var bs : event.getBlocks()) {
            Block cand = resolveBaseCropBlock(bs.getBlock());
            if (cand != null) {
                applyFertilizeGuard(event, cand, mode);
                return;
            }
        }
    }

    private void applyFertilizeGuard(BlockFertilizeEvent event, Block cropBlock, BonemealMode mode) {
        Optional<BotanyCropRecord> recOpt = findCrop(cropBlock);
        if (recOpt.isEmpty()) {
            return;
        }
        event.setCancelled(true);
        BotanyCropRecord rec = recOpt.get();
        if (BotanyCropRules.evaluateBonemeal(mode, true, rec.corrupted()) == BonemealAction.CORRUPT_TO_WITHERED) {
            corruptCropFromBonemeal(rec, cropBlock);
        }
    }

    private void corruptCropFromBonemeal(BotanyCropRecord rec, Block cropBlock) {
        BotanyGenome genome = BotanyGenome.tryDeserialize(rec.genomeJson())
            .orElseGet(() -> BotanyGeneticsMath.rollWildSeed(ThreadLocalRandom.current()));
        BotanyGenome withered = genome.withWitheredCorruption();
        BotanyCropRecord updated = new BotanyCropRecord(
            rec.world(),
            rec.x(),
            rec.y(),
            rec.z(),
            rec.breederUuid(),
            rec.planterUuid(),
            true,
            withered.toJson(),
            rec.stage(),
            rec.plantedAt(),
            rec.nextStageAt()
        );
        botanyRepo.upsertCrop(updated);
        placeCropBlock(cropBlock.getLocation(), CropBlockType.WITHERED, rec.stage());
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPlayerHarvestBlock(PlayerHarvestBlockEvent event) {
        if (resolveBaseCropBlock(event.getHarvestedBlock()) != null) {
            event.setCancelled(true);
        }
    }

    // ==================== ANTI-EXPLOITS DESTRUCTIVOS ====================

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBlockFromTo(BlockFromToEvent event) {
        Block base = resolveBaseCropBlock(event.getToBlock());
        if (base != null) {
            handleDestructiveBreak(base);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPistonExtend(BlockPistonExtendEvent event) {
        handlePistonBlocks(event.getBlocks(), event.getDirection());
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPistonRetract(BlockPistonRetractEvent event) {
        handlePistonBlocks(event.getBlocks(), event.getDirection());
    }

    private void handlePistonBlocks(List<Block> blocks, BlockFace dir) {
        for (Block b : blocks) {
            Block base = resolveBaseCropBlock(b);
            if (base != null) {
                handleDestructiveBreak(base);
            }
            Block targetBase = resolveBaseCropBlock(b.getRelative(dir));
            if (targetBase != null) {
                handleDestructiveBreak(targetBase);
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBlockPhysics(BlockPhysicsEvent event) {
        Block b = event.getBlock();
        Block base = resolveBaseCropBlock(b);
        if (base == null) {
            return;
        }
        if (base.equals(b)) {
            Block below = b.getRelative(BlockFace.DOWN);
            if (!BotanyCropRules.isValidSoilName(below.getType().name())) {
                handleDestructiveBreak(base);
            } else {
                event.setCancelled(true);
            }
        } else {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBlockExplode(BlockExplodeEvent event) {
        handleExplosionBlocks(event.blockList());
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onEntityExplode(EntityExplodeEvent event) {
        handleExplosionBlocks(event.blockList());
    }

    private void handleExplosionBlocks(List<Block> blockList) {
        for (Block b : new ArrayList<>(blockList)) {
            Block base = resolveBaseCropBlock(b);
            if (base != null) {
                blockList.remove(b);
                blockList.remove(base);
                blockList.remove(base.getRelative(BlockFace.UP));
                handleDestructiveBreak(base);
                continue;
            }
            Block above = b.getRelative(BlockFace.UP);
            if (isKnownCrop(above)) {
                handleDestructiveBreak(above);
            }
        }
    }

    private void handleDestructiveBreak(Block cropBlock) {
        Optional<BotanyCropRecord> recOpt = findCrop(cropBlock);
        removeCropTracking(cropBlock);
        removeUpperCropIfPresent(cropBlock);
        removeWorldBlockSilently(cropBlock);
        if (recOpt.isEmpty()) {
            return;
        }
        BotanyGenome genome = BotanyGenome.tryDeserialize(recOpt.get().genomeJson())
            .orElseGet(() -> BotanyGeneticsMath.rollWildSeed(ThreadLocalRandom.current()));
        HarvestOutcome outcome = BotanyCropRules.evaluateDestructiveBreak(genome);
        if (outcome.seedCount() >= 1 && outcome.primarySeedGenome() != null) {
            cropBlock.getWorld().dropItemNaturally(
                cropBlock.getLocation().add(0.5, 0.3, 0.5),
                buildSeedItem(outcome.primarySeedGenome())
            );
        }
    }

    // ==================== COSECHA MANUAL CON DEDUPLICACIÓN ====================

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onCustomBlockBreak(CustomBlockBreakEvent event) {
        Block b = event.bukkitBlock();
        Block base = resolveBaseCropBlock(b);
        if (base == null) {
            if (isRecentlyBroken(coordKey(b))) {
                event.setDropItems(false);
            }
            return;
        }
        String baseKey = coordKey(base);
        if (!claimBreakDedupe(baseKey)) {
            event.setDropItems(false);
            return;
        }
        claimBreakDedupe(coordKey(base.getRelative(BlockFace.UP)));
        event.setDropItems(false);
        removeUpperCropIfPresent(base);
        if (!base.equals(b)) {
            removeWorldBlockSilently(base);
        }
        Player p = Bukkit.getPlayer(event.player().uuid());
        handleManualHarvest(base, p);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onVanillaBlockBreak(BlockBreakEvent event) {
        Block b = event.getBlock();
        String key = coordKey(b);
        if (isRecentlyBroken(key)) {
            event.setDropItems(false);
            return;
        }
        Block base = resolveBaseCropBlock(b);
        if (base != null) {
            String baseKey = coordKey(base);
            if (!claimBreakDedupe(baseKey)) {
                event.setDropItems(false);
                return;
            }
            claimBreakDedupe(coordKey(base.getRelative(BlockFace.UP)));
            event.setDropItems(false);
            removeUpperCropIfPresent(base);
            if (isCustomBlockSafe(base)) {
                removeWorldBlockSilently(base);
            } else if (!base.equals(b)) {
                removeWorldBlockSilently(base);
            }
            handleManualHarvest(base, event.getPlayer());
            return;
        }
        Block above = b.getRelative(BlockFace.UP);
        if (isKnownCrop(above)) {
            handleDestructiveBreak(above);
        }
    }

    private void handleManualHarvest(Block cropBlock, Player harvester) {
        Optional<BotanyCropRecord> recOpt = findCrop(cropBlock);
        removeCropTracking(cropBlock);
        if (recOpt.isEmpty()) {
            return;
        }

        BotanyCropRecord rec = recOpt.get();
        BotanyGenome genome = BotanyGenome.tryDeserialize(rec.genomeJson())
            .orElseGet(() -> BotanyGeneticsMath.rollWildSeed(ThreadLocalRandom.current()));
        UUID harvesterUuid = harvester != null ? harvester.getUniqueId() : null;
        int farmerLevel = harvester != null ? plugin.jobs().getJobLevel(harvester.getUniqueId(), "farmer") : 0;
        int fortuneLevel = 0;
        if (harvester != null) {
            ItemStack hand = harvester.getInventory().getItemInMainHand();
            if (hand != null && !hand.getType().isAir()) {
                fortuneLevel = Math.max(0, hand.getEnchantmentLevel(Enchantment.FORTUNE));
            }
        }

        ThreadLocalRandom rng = ThreadLocalRandom.current();
        HarvestOutcome outcome = BotanyCropRules.evaluateManualHarvest(
            genome,
            rec.corrupted(),
            rec.stage(),
            harvesterUuid,
            farmerLevel,
            fortuneLevel,
            rng.nextDouble(),
            rng.nextDouble()
        );

        Location dropLoc = cropBlock.getLocation().add(0.5, 0.3, 0.5);
        World world = cropBlock.getWorld();
        if (outcome.dropBud() && outcome.budGenome() != null) {
            world.dropItemNaturally(dropLoc, buildBudItem(outcome.budGenome()));
        }
        if (outcome.primarySeedGenome() != null) {
            for (int i = 0; i < outcome.seedCount(); i++) {
                world.dropItemNaturally(dropLoc, buildSeedItem(outcome.primarySeedGenome()));
            }
        }

        if (harvester != null) {
            if (rec.stage() < BotanyCropRules.MATURE_STAGE) {
                if (outcome.corruptedOutcome()) {
                    harvester.sendMessage(TextUtil.msg("<#FACC15>⚠ Cultivo cosechado antes de madurar: recuperaste 1 semilla Marchita."));
                } else {
                    harvester.sendMessage(TextUtil.msg("<#FACC15>🌱 Cultivo cosechado antes de madurar: recuperaste tu semilla."));
                }
            } else if (outcome.corruptedOutcome() && outcome.seedCount() == 0) {
                harvester.sendMessage(TextUtil.msg("<#F87171>⚠ Esta planta estaba corrompida o pertenecía a otro cultivador: obtuviste 1 cogollo Marchito (sin efectos positivos) y 0 semillas."));
            } else if (outcome.budGenome() != null && outcome.budGenome().isWithered() && outcome.seedCount() >= 1) {
                String seedWord = outcome.seedCount() == 1 ? "Semilla" : "Semillas";
                harvester.sendMessage(TextUtil.msg("<#94A3B8>🍂 Cosecha Solo Bajón: obtuviste 1 Cogollo Marchito y <#FACC15>"
                    + outcome.seedCount() + " " + seedWord + "<#94A3B8>."));
            } else if (outcome.seedCount() >= 2) {
                String bonusTag = fortuneLevel > 0
                    ? " (Fortuna " + BotanyEffect.romanLevel(Math.min(3, fortuneLevel)) + (farmerLevel >= 5 ? " + Agricultor" : "") + ")"
                    : (farmerLevel >= 5 ? " (Suerte + Agricultor Nv." + farmerLevel + ")" : " (Cosecha abundante)");
                harvester.sendMessage(TextUtil.msg("<#4ADE80>✦ ¡Cosecha madura! Obtuviste 1 Cogollo Fresco y <#FACC15>"
                    + outcome.seedCount() + " Semillas<#4ADE80>" + bonusTag + "."));
            } else {
                harvester.sendMessage(TextUtil.msg("<#4ADE80>✔ Cosecha madura: obtuviste 1 Cogollo Fresco y 1 Semilla."));
            }
        }
    }

    // ==================== COLOCACIÓN DE BLOQUES (CraftEngine + 2-tall en etapa 3) ====================

    public static void placeCropBlock(Location loc, CropBlockType blockType, int stage) {
        if (loc == null || loc.getWorld() == null) {
            return;
        }
        int clampedStage = Math.max(0, Math.min(BotanyCropRules.MATURE_STAGE, stage));
        try {
            Key key = Key.of(blockType.blockId());
            BlockDefinition def = CraftEngineBlocks.byId(key);
            if (def != null) {
                ImmutableBlockState lowerState = resolveStageState(def, clampedStage);
                if (lowerState != null) {
                    CraftEngineBlocks.place(loc, lowerState, false);
                } else {
                    CraftEngineBlocks.place(loc, key, false);
                }
                if (clampedStage >= BotanyCropRules.MATURE_STAGE) {
                    Block upper = loc.getBlock().getRelative(BlockFace.UP);
                    if (canOccupyUpperHalf(upper)) {
                        ImmutableBlockState upperState = resolveStageState(def, BotanyCropRules.UPPER_MATURE_STAGE);
                        if (upperState != null) {
                            CraftEngineBlocks.place(upper.getLocation(), upperState, false);
                        }
                    }
                }
                return;
            }
        } catch (Throwable ignored) {
        }

        // Fallback seguro mientras los assets de CraftEngine se cargan
        Block block = loc.getBlock();
        if (clampedStage >= BotanyCropRules.MATURE_STAGE && blockType != CropBlockType.WITHERED) {
            Material tallMat = blockType == CropBlockType.PREMIUM ? Material.LARGE_FERN : Material.TALL_GRASS;
            Block upper = block.getRelative(BlockFace.UP);
            if (canOccupyUpperHalf(upper)) {
                Bisected lowerData = (Bisected) Bukkit.createBlockData(tallMat);
                lowerData.setHalf(Bisected.Half.BOTTOM);
                block.setBlockData(lowerData, false);
                Bisected upperData = (Bisected) Bukkit.createBlockData(tallMat);
                upperData.setHalf(Bisected.Half.TOP);
                upper.setBlockData(upperData, false);
                return;
            }
        }
        Material fallback = switch (blockType) {
            case WITHERED -> Material.DEAD_BUSH;
            case PREMIUM -> clampedStage >= BotanyCropRules.MATURE_STAGE ? Material.FLOWERING_AZALEA
                : (clampedStage >= 1 ? Material.FERN : Material.SHORT_GRASS);
            case COMMON -> clampedStage >= BotanyCropRules.MATURE_STAGE ? Material.AZALEA
                : (clampedStage >= 1 ? Material.FERN : Material.SHORT_GRASS);
        };
        block.setBlockData(Bukkit.createBlockData(fallback), false);
    }

    private Block resolveBaseCropBlock(Block b) {
        if (b == null) {
            return null;
        }
        if (isKnownCrop(b)) {
            return b;
        }
        Block down = b.getRelative(BlockFace.DOWN);
        if (isKnownCrop(down)) {
            Optional<BotanyCropRecord> recOpt = findCrop(down);
            if (recOpt.isPresent() && recOpt.get().stage() >= BotanyCropRules.MATURE_STAGE) {
                return down;
            }
        }
        return null;
    }

    private static boolean canOccupyUpperHalf(Block upper) {
        if (upper == null) {
            return false;
        }
        if (upper.getType().isAir()) {
            return true;
        }
        if (isCustomBlockSafe(upper)) {
            try {
                ImmutableBlockState state = CraftEngineBlocks.getCustomBlockState(upper);
                if (state != null) {
                    String id = state.owner().value().id().asString();
                    return BotanyCropRules.CROP_BLOCK_COMMON.equals(id)
                        || BotanyCropRules.CROP_BLOCK_PREMIUM.equals(id)
                        || BotanyCropRules.CROP_BLOCK_WITHERED.equals(id);
                }
            } catch (Throwable ignored) {
            }
        }
        Material type = upper.getType();
        return type == Material.TALL_GRASS || type == Material.LARGE_FERN;
    }

    private static void removeUpperCropIfPresent(Block baseBlock) {
        if (baseBlock == null) {
            return;
        }
        Block upper = baseBlock.getRelative(BlockFace.UP);
        if (canOccupyUpperHalf(upper) && !upper.getType().isAir()) {
            removeWorldBlockSilently(upper);
        }
    }

    private static ImmutableBlockState resolveStageState(BlockDefinition def, int stage) {
        Property<?> prop = def.hasProperty("age") ? def.getProperty("age")
            : (def.hasProperty("stage") ? def.getProperty("stage") : null);
        if (prop != null) {
            CompoundTag nbt = new CompoundTag();
            prop.createOptionalTag(String.valueOf(stage)).ifPresent(tag -> nbt.put(prop.name(), tag));
            ImmutableBlockState state = def.getBlockState(nbt);
            if (state != null) {
                return state;
            }
        }
        return def.defaultState();
    }

    private static boolean isCustomBlockSafe(Block b) {
        try {
            return CraftEngineBlocks.isCustomBlock(b);
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static void removeWorldBlockSilently(Block b) {
        try {
            if (CraftEngineBlocks.isCustomBlock(b)) {
                CraftEngineBlocks.remove(b, false);
                return;
            }
        } catch (Throwable ignored) {
        }
        b.setType(Material.AIR, false);
    }

    // ==================== HELPERS DE COORDENADAS Y DEDUPE ====================

    private boolean isKnownCrop(Block b) {
        return b != null && knownCropCoords.contains(coordKey(b));
    }

    private Optional<BotanyCropRecord> findCrop(Block b) {
        if (b == null) {
            return Optional.empty();
        }
        return botanyRepo.findCrop(b.getWorld().getName(), b.getX(), b.getY(), b.getZ());
    }

    private void removeCropTracking(Block b) {
        if (b == null) {
            return;
        }
        knownCropCoords.remove(coordKey(b));
        botanyRepo.deleteCrop(b.getWorld().getName(), b.getX(), b.getY(), b.getZ());
    }

    private int resolveFarmerLevel(String planterUuidRaw) {
        if (planterUuidRaw == null || planterUuidRaw.isBlank()) {
            return 0;
        }
        try {
            UUID uuid = UUID.fromString(planterUuidRaw.trim());
            return plugin.jobs().getJobLevel(uuid, "farmer");
        } catch (IllegalArgumentException ignored) {
            return 0;
        }
    }

    private boolean isRecentlyBroken(String key) {
        Long prev = recentBreakDedupe.get(key);
        return prev != null && (System.currentTimeMillis() - prev) < BREAK_DEDUPE_WINDOW_MS;
    }

    private boolean claimBreakDedupe(String key) {
        long now = System.currentTimeMillis();
        Long prev = recentBreakDedupe.get(key);
        if (prev != null && (now - prev) < BREAK_DEDUPE_WINDOW_MS) {
            return false;
        }
        recentBreakDedupe.put(key, now);
        if (recentBreakDedupe.size() > 256) {
            recentBreakDedupe.entrySet().removeIf(e -> (now - e.getValue()) >= BREAK_DEDUPE_WINDOW_MS);
        }
        return true;
    }

    private static String coordKey(Block b) {
        return coordKey(b.getWorld().getName(), b.getX(), b.getY(), b.getZ());
    }

    private static String coordKey(String world, int x, int y, int z) {
        return world + ":" + x + ":" + y + ":" + z;
    }
}
