package com.elfr8d.chichatuminecraft.botany;

import com.elfr8d.chichatuminecraft.ChichaTuMinecraftCore;
import com.elfr8d.chichatuminecraft.botany.BotanyCropRules.BonemealAction;
import com.elfr8d.chichatuminecraft.botany.BotanyCropRules.BonemealMode;
import com.elfr8d.chichatuminecraft.botany.BotanyCropRules.CropBlockType;
import com.elfr8d.chichatuminecraft.botany.BotanyCropRules.HarvestOutcome;
import com.elfr8d.chichatuminecraft.botany.BotanyCropRules.PlantDecision;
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
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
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
    private static final long TICK_INTERVAL_TICKS = 40L;
    private static final double PARTICLE_RANGE_SQ = 16.0 * 16.0;
    private static final long BREAK_DEDUPE_WINDOW_MS = 1000L;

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
        return buildBotanyItem(BotanyCropRules.WEED_SEED_ID, genome, false);
    }

    public static ItemStack buildBudItem(BotanyGenome genome) {
        return buildBotanyItem(BotanyCropRules.WEED_BUD_ID, genome, true);
    }

    private static ItemStack buildBotanyItem(String customId, BotanyGenome genome, boolean isBud) {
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
        BotanyMetadata.applyMetadata(item, genome, isBud);
        return item;
    }

    public static boolean isSeedItem(ItemStack item) {
        if (item == null || item.getType().isAir()) {
            return false;
        }
        String customId = ItemUtil.getCustomId(item);
        if (BotanyCropRules.WEED_BUD_ID.equals(customId)) {
            return false;
        }
        if (BotanyCropRules.WEED_SEED_ID.equals(customId)) {
            return true;
        }
        if (customId == null && BotanyMetadata.readGenome(item).isPresent()) {
            ItemMeta meta = item.getItemMeta();
            if (meta != null && meta.hasDisplayName()) {
                String plain = PLAIN.serialize(meta.displayName());
                if (plain.contains("Cogollo")) {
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
            if (!hasPlayerNear(world, crop.x() + 0.5, crop.y() + 0.5, crop.z() + 0.5)) {
                continue;
            }
            BotanyGenome genome = BotanyGenome.tryDeserialize(crop.genomeJson()).orElse(null);
            int rgb = (crop.corrupted() || genome == null)
                ? BotanyColorPalette.WITHERED_RGB
                : genome.tintRgb();
            BotanyVisualTier visualTier = (crop.corrupted() || genome == null)
                ? BotanyVisualTier.WITHERED
                : BotanyGeneticsMath.computeVisualTier(genome);

            Location particleLoc = new Location(world, crop.x() + 0.5, crop.y() + 0.45, crop.z() + 0.5);
            int count = ThreadLocalRandom.current().nextInt(1, 3);
            Particle.DustOptions dust = new Particle.DustOptions(Color.fromRGB(rgb & 0xFFFFFF), 1.0f);
            world.spawnParticle(Particle.DUST, particleLoc, count, 0.22, 0.22, 0.22, 0.0, dust);

            if (!crop.corrupted() && visualTier == BotanyVisualTier.PURE_RELIC) {
                world.spawnParticle(Particle.END_ROD, particleLoc, 1, 0.20, 0.25, 0.20, 0.01);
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
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK || event.getClickedBlock() == null) {
            return;
        }
        Player p = event.getPlayer();
        if (!AuthBridge.isAuthenticated(p)) {
            return;
        }

        Block clicked = event.getClickedBlock();
        ItemStack item = event.getItem();
        if (item == null || item.getType().isAir()) {
            return;
        }

        if (item.getType() == Material.BONE_MEAL && isKnownCrop(clicked)) {
            handleBonemealInteract(event, p, clicked);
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
        if (isKnownCrop(target)) {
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
            p.sendMessage(TextUtil.msg("<#F87171>El polvo de hueso no tiene efecto sobre plantas de Genética Botánica."));
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBlockFertilize(BlockFertilizeEvent event) {
        BonemealMode mode = BonemealMode.fromString(plugin.economyConfig().botanyBonemealMode());
        Block base = event.getBlock();
        if (isKnownCrop(base)) {
            applyFertilizeGuard(event, base, mode);
            return;
        }
        for (var bs : event.getBlocks()) {
            if (isKnownCrop(bs.getBlock())) {
                applyFertilizeGuard(event, bs.getBlock(), mode);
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
        if (isKnownCrop(event.getHarvestedBlock())) {
            event.setCancelled(true);
        }
    }

    // ==================== ANTI-EXPLOITS DESTRUCTIVOS ====================

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBlockFromTo(BlockFromToEvent event) {
        Block to = event.getToBlock();
        if (isKnownCrop(to)) {
            handleDestructiveBreak(to);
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
            if (isKnownCrop(b)) {
                handleDestructiveBreak(b);
            }
            Block target = b.getRelative(dir);
            if (isKnownCrop(target)) {
                handleDestructiveBreak(target);
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBlockPhysics(BlockPhysicsEvent event) {
        Block b = event.getBlock();
        if (!isKnownCrop(b)) {
            return;
        }
        Block below = b.getRelative(BlockFace.DOWN);
        if (!BotanyCropRules.isValidSoilName(below.getType().name())) {
            handleDestructiveBreak(b);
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
            if (isKnownCrop(b)) {
                blockList.remove(b);
                handleDestructiveBreak(b);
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
        String key = coordKey(b);
        if (!isKnownCrop(b)) {
            if (isRecentlyBroken(key)) {
                event.setDropItems(false);
            }
            return;
        }
        if (!claimBreakDedupe(key)) {
            event.setDropItems(false);
            return;
        }
        event.setDropItems(false);
        Player p = Bukkit.getPlayer(event.player().uuid());
        handleManualHarvest(b, p);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onVanillaBlockBreak(BlockBreakEvent event) {
        Block b = event.getBlock();
        String key = coordKey(b);
        if (isRecentlyBroken(key)) {
            event.setDropItems(false);
            return;
        }
        if (isKnownCrop(b)) {
            if (!claimBreakDedupe(key)) {
                event.setDropItems(false);
                return;
            }
            event.setDropItems(false);
            if (isCustomBlockSafe(b)) {
                removeWorldBlockSilently(b);
            }
            handleManualHarvest(b, event.getPlayer());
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

        HarvestOutcome outcome = BotanyCropRules.evaluateManualHarvest(
            genome,
            rec.corrupted(),
            rec.stage(),
            harvesterUuid,
            farmerLevel,
            ThreadLocalRandom.current().nextDouble()
        );

        Location dropLoc = cropBlock.getLocation().add(0.5, 0.3, 0.5);
        World world = cropBlock.getWorld();
        if (outcome.dropBud() && outcome.budGenome() != null) {
            world.dropItemNaturally(dropLoc, buildBudItem(outcome.budGenome()));
        }
        if (outcome.seedCount() >= 1 && outcome.primarySeedGenome() != null) {
            world.dropItemNaturally(dropLoc, buildSeedItem(outcome.primarySeedGenome()));
        }
        if (outcome.seedCount() >= 2 && outcome.bonusSeedGenome() != null) {
            world.dropItemNaturally(dropLoc, buildSeedItem(outcome.bonusSeedGenome()));
        }

        if (harvester != null) {
            if (rec.stage() < BotanyCropRules.MATURE_STAGE) {
                if (outcome.corruptedOutcome()) {
                    harvester.sendMessage(TextUtil.msg("<#FACC15>⚠ Cultivo cosechado antes de madurar: recuperaste 1 semilla Marchita."));
                } else {
                    harvester.sendMessage(TextUtil.msg("<#FACC15>🌱 Cultivo cosechado antes de madurar: recuperaste tu semilla."));
                }
            } else if (outcome.corruptedOutcome() && outcome.seedCount() == 0) {
                harvester.sendMessage(TextUtil.msg("<#F87171>⚠ Esta planta estaba marchita o pertenecía a otro cultivador: obtuviste 1 cogollo Marchito (sin efectos positivos) y 0 semillas."));
            } else if (outcome.seedCount() >= 2) {
                harvester.sendMessage(TextUtil.msg("<#4ADE80>✦ ¡Cosecha madura! Obtuviste 1 Cogollo y <#FACC15>2 Semillas <#4ADE80>(bonus de Agricultor Nv." + farmerLevel + ")."));
            } else {
                harvester.sendMessage(TextUtil.msg("<#4ADE80>✔ Cosecha madura: obtuviste 1 Cogollo y 1 Semilla."));
            }
        }
    }

    // ==================== COLOCACIÓN DE BLOQUES (CraftEngine + Fallback seguro) ====================

    public static void placeCropBlock(Location loc, CropBlockType blockType, int stage) {
        if (loc == null || loc.getWorld() == null) {
            return;
        }
        int clampedStage = Math.max(0, Math.min(BotanyCropRules.MATURE_STAGE, stage));
        try {
            Key key = Key.of(blockType.blockId());
            BlockDefinition def = CraftEngineBlocks.byId(key);
            if (def != null) {
                ImmutableBlockState state = resolveStageState(def, clampedStage);
                if (state != null) {
                    CraftEngineBlocks.place(loc, state, false);
                    return;
                }
                CraftEngineBlocks.place(loc, key, false);
                return;
            }
        } catch (Throwable ignored) {
        }

        // Fallback seguro mientras los assets de CraftEngine se crean en B5
        Block block = loc.getBlock();
        Material fallback = switch (blockType) {
            case WITHERED -> Material.DEAD_BUSH;
            case PREMIUM -> clampedStage >= BotanyCropRules.MATURE_STAGE ? Material.FLOWERING_AZALEA
                : (clampedStage >= 1 ? Material.FERN : Material.SHORT_GRASS);
            case COMMON -> clampedStage >= BotanyCropRules.MATURE_STAGE ? Material.AZALEA
                : (clampedStage >= 1 ? Material.FERN : Material.SHORT_GRASS);
        };
        block.setBlockData(Bukkit.createBlockData(fallback), false);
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
