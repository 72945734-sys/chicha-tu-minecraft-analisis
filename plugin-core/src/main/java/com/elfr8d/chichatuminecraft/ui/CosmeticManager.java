package com.elfr8d.chichatuminecraft.ui;

import com.elfr8d.chichatuminecraft.ChichaTuMinecraftCore;
import com.elfr8d.chichatuminecraft.util.ItemUtil;
import com.elfr8d.chichatuminecraft.util.TextUtil;
import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.event.PacketListenerAbstract;
import com.github.retrooper.packetevents.event.PacketListenerCommon;
import com.github.retrooper.packetevents.event.PacketListenerPriority;
import com.github.retrooper.packetevents.event.PacketSendEvent;
import com.github.retrooper.packetevents.protocol.packettype.PacketType;
import com.github.retrooper.packetevents.protocol.player.Equipment;
import com.github.retrooper.packetevents.protocol.player.EquipmentSlot;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityEquipment;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerSetSlot;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerWindowItems;
import io.github.retrooper.packetevents.util.SpigotConversionUtil;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCreativeEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;

/**
 * Zero-Lag Native Head-Bone Cosmetic System (HMCCosmetics-style PacketEvents architecture):
 * - ZERO ItemDisplay entities! Cosmetic hats render directly inside Minecraft's CustomHeadLayer
 *   (HumanoidModel.head bone) at 0.000 ms latency and 0% 1st-person vision blocking!
 * - Real server-side helmets stay 100% untouched (full armor, toughness, durability, enchants & set bonuses).
 * - Our 4 RPG helmets (titanium/tungsten/cobalt/iridium) render their full 3D models natively via CraftEngine
 *   equippable(head) + select(display_context: head) with zero packets needed.
 * - Also drives the 4 particle auras & Spawn ambient pedestal ring.
 */
public final class CosmeticManager implements Listener {

    public record CosmeticHatSpec(String id, String itemId, String displayName, String desc, int requiredRank) {}
    public record CosmeticAuraSpec(
        String id,
        String displayName,
        String desc,
        int requiredRank,
        boolean requiresBossKill,
        double priceSoles,
        CosmeticParticleGeometry.ParticleCosmeticKind kind
    ) {
        static CosmeticAuraSpec fromPure(CosmeticParticleGeometry.ParticleCosmeticSpec s) {
            return new CosmeticAuraSpec(s.id(), s.displayName(), s.desc(), s.requiredRank(), s.requiresBossKill(), s.priceSoles(), s.kind());
        }
    }

    private record LastSamplePos(String worldName, double x, double z, long timeMs) {}

    public static final List<CosmeticHatSpec> HATS = List.of(
        new CosmeticHatSpec("chullo",        "ctm:hat_chullo",        "<#F87171>Chullo Andino 3D",         "Tejido multicolor con orejeras y pompón", 0),
        new CosmeticHatSpec("pedro",         "ctm:hat_pedro",         "<#F8FAFC>Sombrero Cajamarquino 3D", "Ala ancha blanca con cinta oscura",       0),
        new CosmeticHatSpec("lentes_chicha", "ctm:hat_lentes_chicha", "<#F472B6>Lentes Neón Chicha 3D",    "Marco neón fucsia y cian estilo Lima",    1),
        new CosmeticHatSpec("mascara_muki",  "ctm:hat_mascara_muki",  "<#4ADE80>Máscara de El Muki 3D",    "Trofeo dorado con ojos esmeralda",        2),
        new CosmeticHatSpec("corona_inti",   "ctm:hat_corona_inti",   "<#FACC15>Corona Imperial Inti 3D",  "Corona real dorada con rubí y turquesas", 4)
    );

    public static final List<CosmeticAuraSpec> AURAS = CosmeticParticleGeometry.PARTICLE_CATALOG.stream()
        .map(CosmeticAuraSpec::fromPure)
        .toList();

    private static final Particle.DustOptions DUST_CHICHA_PINK = new Particle.DustOptions(Color.fromRGB(244, 114, 182), 1.0f);
    private static final Particle.DustOptions DUST_CHICHA_CYAN = new Particle.DustOptions(Color.fromRGB(56, 189, 248), 1.0f);
    private static final Particle.DustOptions DUST_GOLD = new Particle.DustOptions(Color.fromRGB(250, 204, 21), 1.05f);
    private static final Particle.DustOptions DUST_ORANGE = new Particle.DustOptions(Color.fromRGB(255, 115, 20), 1.0f);
    private static final Particle.DustOptions DUST_BLACK = new Particle.DustOptions(Color.fromRGB(20, 14, 22), 1.05f);
    private static final Particle.DustOptions DUST_CRIMSON = new Particle.DustOptions(Color.fromRGB(200, 22, 48), 1.05f);
    private static final Particle.DustOptions DUST_WHITE = new Particle.DustOptions(Color.fromRGB(250, 250, 245), 0.95f);
    private static final Particle.DustOptions DUST_ARCANE_PURPLE = new Particle.DustOptions(Color.fromRGB(168, 85, 247), 1.0f);
    private static final Particle.DustOptions DUST_ARCANE_CYAN = new Particle.DustOptions(Color.fromRGB(56, 189, 248), 0.95f);
    private static final Particle.DustOptions DUST_ANDINO_TEAL = new Particle.DustOptions(Color.fromRGB(45, 212, 191), 1.0f);
    private static final Particle.DustOptions DUST_RUNIC_CYAN = new Particle.DustOptions(Color.fromRGB(34, 211, 238), 1.05f);
    private static final Particle.DustOptions DUST_RUNIC_CYAN_SOFT = new Particle.DustOptions(Color.fromRGB(14, 165, 233), 0.9f);
    private static final Particle.DustOptions DUST_RUNIC_GOLD_BRIGHT = new Particle.DustOptions(Color.fromRGB(254, 240, 138), 1.05f);
    private static final Particle.DustOptions DUST_RUNIC_CRIMSON_DARK = new Particle.DustOptions(Color.fromRGB(136, 19, 55), 0.95f);

    private final ChichaTuMinecraftCore plugin;
    private final Map<UUID, String> cachedHats = new ConcurrentHashMap<>();
    private final Map<UUID, String> cachedAuras = new ConcurrentHashMap<>();
    private final Map<UUID, Set<String>> ownedAurasCache = new ConcurrentHashMap<>();
    private final Map<UUID, Boolean> thirdPartyHiddenCache = new ConcurrentHashMap<>();
    private final Map<UUID, LastSamplePos> lastSamplePositions = new ConcurrentHashMap<>();
    private final Map<Integer, UUID> entityIdToPlayer = new ConcurrentHashMap<>();
    // Thread-safe cache of PacketEvents cosmetic ItemStacks built on main thread
    private final Map<String, com.github.retrooper.packetevents.protocol.item.ItemStack> peHatCache = new ConcurrentHashMap<>();
    // Players who opted to hide their own cosmetic hat in slot 5 (optional toggle via /cosmeticos ver)
    private final Set<UUID> selfHidden = ConcurrentHashMap.newKeySet();
    private PacketListenerCommon packetListener;
    private boolean packetHooked;
    private BukkitTask auraTask;
    private int tickCounter = 0;

    public CosmeticManager(ChichaTuMinecraftCore plugin) {
        this.plugin = plugin;
    }

    public void start() {
        // Warm PacketEvents hat item cache on main thread once CraftEngine finishes loading
        Bukkit.getScheduler().runTaskLater(plugin, this::warmHatCache, 40L);

        if (Bukkit.getPluginManager().isPluginEnabled("packetevents")) {
            try {
                this.packetListener = PacketEvents.getAPI().getEventManager().registerListener(
                    new PacketListenerAbstract(PacketListenerPriority.NORMAL) {
                        @Override
                        public void onPacketSend(PacketSendEvent event) {
                            handleOutboundPacket(event);
                        }
                    }
                );
                this.packetHooked = true;
                plugin.getLogger().info("CosmeticManager activado con PacketEvents Head-Bone (0ms lag, 0% bloqueo en 1ra persona).");
            } catch (Throwable t) {
                plugin.getLogger().log(Level.WARNING, "No se pudo enlazar CosmeticManager con PacketEvents", t);
            }
        }

        // Index any online players & start 4 Hz particle auras
        for (Player p : Bukkit.getOnlinePlayers()) {
            entityIdToPlayer.put(p.getEntityId(), p.getUniqueId());
            getEquippedHat(p.getUniqueId());
            getEquippedAura(p.getUniqueId());
            getOwnedAuras(p.getUniqueId());
            isThirdPartyParticlesHidden(p.getUniqueId());
        }
        // 3-tick staggered renderer (2-4 tick target, per-viewer radius 32 blocks)
        this.auraTask = Bukkit.getScheduler().runTaskTimer(plugin, this::tickAurasAndPedestals, 20L, 3L);
    }

    public void stop() {
        if (auraTask != null) auraTask.cancel();
        if (packetHooked && packetListener != null) {
            try {
                PacketEvents.getAPI().getEventManager().unregisterListener(packetListener);
            } catch (Throwable ignored) {}
        }
        cachedHats.clear();
        cachedAuras.clear();
        ownedAurasCache.clear();
        thirdPartyHiddenCache.clear();
        lastSamplePositions.clear();
        entityIdToPlayer.clear();
        peHatCache.clear();
        selfHidden.clear();
        packetHooked = false;
    }

    private void warmHatCache() {
        for (CosmeticHatSpec spec : HATS) {
            try {
                ItemStack bukkit = ItemUtil.buildItem(spec.itemId(), 1);
                if (bukkit != null && !bukkit.getType().isAir()) {
                    peHatCache.put(spec.id(), SpigotConversionUtil.fromBukkitItemStack(bukkit));
                }
            } catch (Throwable ignored) {}
        }
    }

    private com.github.retrooper.packetevents.protocol.item.ItemStack getPeHatStack(String hatId) {
        if (hatId == null || hatId.isEmpty()) return null;
        return peHatCache.get(hatId);
    }

    public String getEquippedHat(UUID uid) {
        return cachedHats.computeIfAbsent(uid, k -> plugin.db().getCosmeticHat(k));
    }

    public String getEquippedAura(UUID uid) {
        return cachedAuras.computeIfAbsent(uid, k -> plugin.db().getCosmeticAura(k));
    }

    public boolean isSelfPreviewEnabled(UUID uid) {
        return !selfHidden.contains(uid);
    }

    public boolean toggleSelfPreview(Player p) {
        UUID uid = p.getUniqueId();
        boolean nowVisible;
        if (selfHidden.remove(uid)) {
            nowVisible = true;
        } else {
            selfHidden.add(uid);
            nowVisible = false;
        }
        refreshPlayerVisualHat(p);
        p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, 0.7f, nowVisible ? 1.3f : 0.9f);
        p.sendMessage(TextUtil.msg(nowVisible
            ? "<#4ADE80>👁 Sombrero cosmético propio VISIBLE (F5): <#CBD5E1>renderizado en tu cabeza a 0ms de lag sin tapar 1ra persona."
            : "<#8ED5FF>👁 Sombrero cosmético propio OCULTO: <#CBD5E1>verás tu casco real en el slot 5 (los demás aún ven tu cosmético)."));
        return nowVisible;
    }

    public CosmeticAuraSpec getEffectiveAuraSpec(CosmeticAuraSpec base) {
        if (base == null) return null;
        var eco = plugin.economyConfig();
        return new CosmeticAuraSpec(
            base.id(),
            base.displayName(),
            base.desc(),
            eco.cosmeticParticleMinRank(base.id(), base.requiredRank()),
            base.requiresBossKill(),
            eco.cosmeticParticlePrice(base.id(), base.priceSoles()),
            base.kind()
        );
    }

    public Optional<CosmeticAuraSpec> findEffectiveAura(String auraId) {
        if (auraId == null || auraId.isBlank()) return Optional.empty();
        String clean = auraId.trim().toLowerCase(Locale.ROOT);
        return AURAS.stream()
            .filter(a -> a.id().equals(clean))
            .map(this::getEffectiveAuraSpec)
            .findFirst();
    }

    public List<CosmeticAuraSpec> getEffectiveAuras() {
        return AURAS.stream().map(this::getEffectiveAuraSpec).toList();
    }

    public Set<String> getOwnedAuras(UUID uid) {
        return ownedAurasCache.computeIfAbsent(uid, k -> {
            Set<String> set = ConcurrentHashMap.newKeySet();
            plugin.db().getKv("cosmetics_owned_" + k).ifPresent(raw -> {
                if (!raw.isBlank()) {
                    for (String part : raw.split(",")) {
                        String clean = part.trim().toLowerCase(Locale.ROOT);
                        if (!clean.isEmpty()) set.add(clean);
                    }
                }
            });
            // Preserve backward compatibility for players with an already-equipped aura from Fase 5
            String equipped = getEquippedAura(k);
            if (equipped != null && !equipped.isBlank() && set.add(equipped.trim().toLowerCase(Locale.ROOT))) {
                plugin.db().setKv("cosmetics_owned_" + k, String.join(",", set));
            }
            return set;
        });
    }

    public boolean ownsAura(UUID uid, String auraId) {
        if (auraId == null || auraId.isBlank()) return false;
        return getOwnedAuras(uid).contains(auraId.trim().toLowerCase(Locale.ROOT));
    }

    public boolean isThirdPartyParticlesHidden(UUID uid) {
        return thirdPartyHiddenCache.computeIfAbsent(uid,
            k -> "1".equals(plugin.db().getKv("cosmetic_hide_others_" + k).orElse("0")));
    }

    public boolean toggleThirdPartyParticles(Player p) {
        UUID uid = p.getUniqueId();
        boolean nextHidden = !isThirdPartyParticlesHidden(uid);
        thirdPartyHiddenCache.put(uid, nextHidden);
        plugin.db().setKv("cosmetic_hide_others_" + uid, nextHidden ? "1" : "0");
        p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, 0.7f, nextHidden ? 0.9f : 1.3f);
        p.sendMessage(TextUtil.msg(nextHidden
            ? "<#FACC15>👁 Partículas de terceros OCULTAS (Anti-Lag): <#CBD5E1>solo verás tus propias partículas."
            : "<#4ADE80>👁 Partículas de terceros VISIBLES: <#CBD5E1>ahora ves los cosméticos de otros jugadores cercanos."));
        return nextHidden;
    }

    public boolean canUseHat(Player p, CosmeticHatSpec spec) {
        if (p.isOp() || p.hasPermission("ctm.admin")) return true;
        var prof = plugin.db().getPlayerProfile(p.getUniqueId());
        return prof.rankLevel() >= spec.requiredRank();
    }

    public boolean canUseAura(Player p, CosmeticAuraSpec spec) {
        if (p.isOp() || p.hasPermission("ctm.admin")) return true;
        if (!plugin.ranks().hasAtLeastRank(p, spec.requiredRank())) return false;
        if (spec.requiresBossKill()) {
            var prof = plugin.db().getPlayerProfile(p.getUniqueId());
            int kills = prof.mukiKills() + prof.tuncheKills() + prof.amaruKills() + prof.miniBossKills();
            return kills > 0;
        }
        return true;
    }

    public boolean buyAura(Player p, String auraId) {
        Optional<CosmeticAuraSpec> opt = findEffectiveAura(auraId);
        if (opt.isEmpty()) return false;
        CosmeticAuraSpec spec = opt.get();
        String clean = spec.id();

        if (ownsAura(p.getUniqueId(), clean)) {
            equipAura(p, clean);
            return true;
        }

        var prof = plugin.db().getPlayerProfile(p.getUniqueId());
        int totalBossKills = prof.mukiKills() + prof.tuncheKills() + prof.amaruKills() + prof.miniBossKills();
        double balance = plugin.eco().getBalance(p);
        var check = plugin.ranks().evaluateCosmeticPurchase(
            p,
            false,
            spec.requiredRank(),
            spec.requiresBossKill(),
            totalBossKills,
            balance,
            spec.priceSoles()
        );
        if (!check.allowed()) {
            switch (check.denial()) {
                case RANK_TOO_LOW -> p.sendMessage(TextUtil.msg(
                    "<#F87171>🔒 Requiere <#FACC15>Rango " + plugin.ranks().getRankRequirementLabel(spec.requiredRank())
                        + " <#F87171>y <#FACC15>" + TextUtil.formatSoles(spec.priceSoles()) + " <#F87171>para comprar " + spec.displayName() + "."));
                case BOSS_KILL_REQUIRED -> p.sendMessage(TextUtil.msg(
                    "<#F87171>🔒 Requiere derrotar al menos <#FACC15>1 Jefe <#F87171>además del rango y precio ("
                        + TextUtil.formatSoles(spec.priceSoles()) + ")."));
                case INSUFFICIENT_SOLES -> p.sendMessage(TextUtil.msg(
                    "<#F87171>Te faltan <#FACC15>" + TextUtil.formatSoles(check.missingSoles())
                        + " <#F87171>(precio: <#FACC15>" + TextUtil.formatSoles(spec.priceSoles()) + "<#F87171>)."));
                default -> {}
            }
            p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.8f, 1.0f);
            return false;
        }

        boolean isAdmin = p.isOp() || p.hasPermission("ctm.admin");
        if (!isAdmin && spec.priceSoles() > 0.0 && !plugin.eco().withdraw(p, spec.priceSoles())) {
            p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.8f, 1.0f);
            return false;
        }

        Set<String> owned = getOwnedAuras(p.getUniqueId());
        owned.add(clean);
        plugin.db().setKv("cosmetics_owned_" + p.getUniqueId(), String.join(",", owned));

        cachedAuras.put(p.getUniqueId(), clean);
        plugin.db().updatePlayerColumn(p.getUniqueId(), "cosmetic_aura", clean);
        p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.85f, 1.25f);
        p.sendMessage(TextUtil.msg("<#4ADE80>✔ ¡Cosmético desbloqueado y activado! " + spec.displayName()
            + " <#CBD5E1>(" + (isAdmin ? "Admin" : TextUtil.formatSoles(spec.priceSoles())) + ")."));
        return true;
    }

    public void equipHat(Player p, String hatId) {
        String clean = hatId == null ? "" : hatId.trim().toLowerCase();
        if (!clean.isEmpty()) {
            var specOpt = HATS.stream().filter(h -> h.id().equals(clean)).findFirst();
            if (specOpt.isEmpty()) return;
            if (!canUseHat(p, specOpt.get())) {
                p.sendMessage(TextUtil.msg("<#F87171>Requiere Rango N" + specOpt.get().requiredRank() + " para equipar este sombrero."));
                return;
            }
            // Ensure PacketEvents item is cached on main thread
            if (!peHatCache.containsKey(clean)) {
                warmHatCache();
            }
            p.sendMessage(TextUtil.msg("<#4ADE80>✔ Sombrero cosmético equipado: " + specOpt.get().displayName()
                + " <#94A3B8>(0ms lag en F5 · tu casco real conserva su defensa)."));
        } else {
            p.sendMessage(TextUtil.msg("<#94A3B8>Sombrero cosmético retirado (se muestra tu casco real)."));
        }
        cachedHats.put(p.getUniqueId(), clean);
        plugin.db().updatePlayerColumn(p.getUniqueId(), "cosmetic_hat", clean);
        refreshPlayerVisualHat(p);
        p.playSound(p.getLocation(), Sound.ITEM_ARMOR_EQUIP_GOLD, 0.7f, 1.25f);
    }

    public void equipAura(Player p, String auraId) {
        String clean = auraId == null ? "" : auraId.trim().toLowerCase(Locale.ROOT);
        if (!clean.isEmpty()) {
            var specOpt = findEffectiveAura(clean);
            if (specOpt.isEmpty()) return;
            CosmeticAuraSpec spec = specOpt.get();
            boolean isAdmin = p.isOp() || p.hasPermission("ctm.admin");
            if (!isAdmin && !ownsAura(p.getUniqueId(), clean)) {
                buyAura(p, clean);
                return;
            }
            if (!canUseAura(p, spec)) {
                String req = spec.requiresBossKill()
                    ? "Rango " + plugin.ranks().getRankRequirementLabel(spec.requiredRank()) + " y derrotar 1 Jefe"
                    : "Rango " + plugin.ranks().getRankRequirementLabel(spec.requiredRank());
                p.sendMessage(TextUtil.msg("<#F87171>Requiere " + req + " para activar este cosmético."));
                p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.8f, 1.0f);
                return;
            }
            p.sendMessage(TextUtil.msg("<#4ADE80>✔ Cosmético de partículas activo: " + spec.displayName()));
        } else {
            p.sendMessage(TextUtil.msg("<#94A3B8>Cosmético de partículas desactivado."));
        }
        cachedAuras.put(p.getUniqueId(), clean);
        plugin.db().updatePlayerColumn(p.getUniqueId(), "cosmetic_aura", clean);
        p.playSound(p.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, 0.7f, 1.3f);
    }

    /**
     * Immediately pushes updated HEAD equipment packets to the wearer (Slot 5) and nearby viewers.
     */
    public void refreshPlayerVisualHat(Player p) {
        if (!packetHooked || p == null || !p.isOnline()) return;
        entityIdToPlayer.put(p.getEntityId(), p.getUniqueId());

        String hatId = getEquippedHat(p.getUniqueId());
        com.github.retrooper.packetevents.protocol.item.ItemStack peHat = getPeHatStack(hatId);
        ItemStack realHelm = p.getInventory().getHelmet();
        com.github.retrooper.packetevents.protocol.item.ItemStack peReal = (realHelm != null && !realHelm.getType().isAir())
            ? SpigotConversionUtil.fromBukkitItemStack(realHelm)
            : com.github.retrooper.packetevents.protocol.item.ItemStack.EMPTY;

        // 1. Update wearer's own Slot 5 (window 0 -> F5 + Inventory Paperdoll)
        com.github.retrooper.packetevents.protocol.item.ItemStack selfVisual = (peHat != null && isSelfPreviewEnabled(p.getUniqueId()))
            ? peHat : peReal;
        try {
            WrapperPlayServerSetSlot slotPkt = new WrapperPlayServerSetSlot(0, 0, 5, selfVisual);
            PacketEvents.getAPI().getPlayerManager().sendPacket(p, slotPkt);
        } catch (Throwable ignored) {}

        // 2. Broadcast HEAD equipment to all other players in the same world
        com.github.retrooper.packetevents.protocol.item.ItemStack othersVisual = (peHat != null) ? peHat : peReal;
        WrapperPlayServerEntityEquipment eqPkt = new WrapperPlayServerEntityEquipment(
            p.getEntityId(),
            List.of(new Equipment(EquipmentSlot.HELMET, othersVisual))
        );
        for (Player viewer : p.getWorld().getPlayers()) {
            if (viewer.getUniqueId().equals(p.getUniqueId())) continue;
            try {
                PacketEvents.getAPI().getPlayerManager().sendPacket(viewer, eqPkt);
            } catch (Throwable ignored) {}
        }
    }

    private void handleOutboundPacket(PacketSendEvent event) {
        var user = event.getUser();
        if (user == null || user.getUUID() == null) return;
        UUID receiverUid = user.getUUID();

        if (event.getPacketType() == PacketType.Play.Server.ENTITY_EQUIPMENT) {
            WrapperPlayServerEntityEquipment w = new WrapperPlayServerEntityEquipment(event);
            UUID targetUid = entityIdToPlayer.get(w.getEntityId());
            if (targetUid == null) return;
            String hatId = cachedHats.get(targetUid);
            com.github.retrooper.packetevents.protocol.item.ItemStack peHat = getPeHatStack(hatId);
            if (peHat == null) return;

            List<Equipment> list = new ArrayList<>(w.getEquipment());
            boolean replaced = false;
            for (int i = 0; i < list.size(); i++) {
                if (list.get(i).getSlot() == EquipmentSlot.HELMET) {
                    list.set(i, new Equipment(EquipmentSlot.HELMET, peHat));
                    replaced = true;
                    break;
                }
            }
            if (replaced) {
                w.setEquipment(list);
                event.markForReEncode(true);
            }
            return;
        }

        if (event.getPacketType() == PacketType.Play.Server.WINDOW_ITEMS) {
            if (selfHidden.contains(receiverUid)) return;
            String hatId = cachedHats.get(receiverUid);
            com.github.retrooper.packetevents.protocol.item.ItemStack peHat = getPeHatStack(hatId);
            if (peHat == null) return;

            WrapperPlayServerWindowItems w = new WrapperPlayServerWindowItems(event);
            if (w.getWindowId() != 0) return;
            List<com.github.retrooper.packetevents.protocol.item.ItemStack> items = w.getItems();
            if (items != null && items.size() > 5) {
                List<com.github.retrooper.packetevents.protocol.item.ItemStack> copy = new ArrayList<>(items);
                copy.set(5, peHat);
                w.setItems(copy);
                event.markForReEncode(true);
            }
            return;
        }

        if (event.getPacketType() == PacketType.Play.Server.SET_SLOT) {
            if (selfHidden.contains(receiverUid)) return;
            String hatId = cachedHats.get(receiverUid);
            com.github.retrooper.packetevents.protocol.item.ItemStack peHat = getPeHatStack(hatId);
            if (peHat == null) return;

            WrapperPlayServerSetSlot w = new WrapperPlayServerSetSlot(event);
            if (w.getWindowId() == 0 && w.getSlot() == 5) {
                w.setItem(peHat);
                event.markForReEncode(true);
            }
        }
    }

    private boolean isClandestineSuppressed(UUID uid) {
        var clan = plugin.clandestine();
        if (clan == null) return false;
        return clan.isChoroActive(uid) || clan.isAssassinActive(uid) || clan.isAssassinVulnerable(uid);
    }

    private void tickAurasAndPedestals() {
        tickCounter++;
        double phase = (tickCounter * 0.35) % (Math.PI * 2.0);
        long nowMs = System.currentTimeMillis();

        for (Player p : Bukkit.getOnlinePlayers()) {
            UUID uid = p.getUniqueId();
            boolean invisible = p.isInvisible() || p.hasPotionEffect(PotionEffectType.INVISIBILITY);
            boolean spectator = p.getGameMode() == GameMode.SPECTATOR;
            boolean clandestine = isClandestineSuppressed(uid);
            if (CosmeticParticleGeometry.isWearerSuppressed(p.isOnline(), p.isDead(), invisible, spectator, clandestine)) {
                lastSamplePositions.remove(uid);
                continue;
            }

            String aura = getEquippedAura(uid);
            Optional<CosmeticAuraSpec> specOpt = (aura == null || aura.isEmpty()) ? Optional.empty() : findEffectiveAura(aura);
            var trimVisual = plugin.armorSets() != null ? plugin.armorSets().getTrimVisualState(uid) : null;
            boolean hasEvolvedTrimRunes = trimVisual != null && trimVisual.evolvedPieces() >= 2;
            if (specOpt.isEmpty() && !hasEvolvedTrimRunes) continue;

            Location base = p.getLocation();
            World w = base.getWorld();
            if (w == null) continue;

            // Filter viewers within 32 blocks respecting personal anti-lag toggle
            List<Player> viewers = new ArrayList<>();
            for (Player viewer : w.getPlayers()) {
                boolean same = viewer.getUniqueId().equals(uid);
                double distSq = same ? 0.0 : viewer.getLocation().distanceSquared(base);
                if (CosmeticParticleGeometry.shouldRenderToViewer(
                    same, isThirdPartyParticlesHidden(viewer.getUniqueId()), distSq, CosmeticParticleGeometry.MAX_RENDER_RADIUS_SQ)) {
                    viewers.add(viewer);
                }
            }
            if (viewers.isEmpty()) continue;

            int stride = computeAndTrackStride(uid, w.getName(), base.getX(), base.getZ(), nowMs);
            if (specOpt.isPresent()) {
                renderAuraToViewers(specOpt.get().kind(), base, base.getYaw(), phase, stride, viewers);
            }
            if (hasEvolvedTrimRunes && (tickCounter % 2 == 0)) {
                Particle.DustOptions trimDust = new Particle.DustOptions(org.bukkit.Color.fromRGB(trimVisual.primaryRgb() & 0xFFFFFF), 0.95f);
                int runePoints = trimVisual.evolvedPieces() >= 4 ? 3 : 2;
                for (int rIdx = 0; rIdx < runePoints; rIdx++) {
                    double ang = phase + (Math.PI * 2.0 * rIdx / runePoints);
                    double rx = base.getX() + Math.cos(ang) * 0.72;
                    double ry = base.getY() + 1.05 + Math.sin(phase * 1.5 + rIdx) * 0.22;
                    double rz = base.getZ() + Math.sin(ang) * 0.72;
                    for (Player viewer : viewers) {
                        viewer.spawnParticle(Particle.DUST, rx, ry, rz, 1, 0, 0, 0, 0, trimDust);
                        viewer.spawnParticle(Particle.ENCHANT, rx, ry + 0.15, rz, 1, 0.05, 0.05, 0.05, 0.05);
                        if (trimVisual.evolvedPieces() >= 4 && rIdx == 0 && (tickCounter % 4 == 0)) {
                            viewer.spawnParticle(Particle.END_ROD, rx, ry + 0.1, rz, 1, 0.02, 0.02, 0.02, 0.005);
                        }
                    }
                }
            }
        }

        if (tickCounter % 3 == 0) {
            Location spawn = plugin.rinconadaReset().getOverworldSpawn();
            if (spawn != null && spawn.getWorld() != null) {
                World sw = spawn.getWorld();
                List<Player> nearby = new ArrayList<>();
                for (Player viewer : sw.getPlayers()) {
                    if (!isThirdPartyParticlesHidden(viewer.getUniqueId())
                        && viewer.getLocation().distanceSquared(spawn) <= CosmeticParticleGeometry.MAX_RENDER_RADIUS_SQ) {
                        nearby.add(viewer);
                    }
                }
                if (!nearby.isEmpty()) {
                    double sx = Math.cos(phase) * 1.15;
                    double sz = Math.sin(phase) * 1.15;
                    for (Player viewer : nearby) {
                        viewer.spawnParticle(Particle.DUST, spawn.getX() + sx, spawn.getY() + 0.12, spawn.getZ() + sz, 1, 0, 0, 0, 0, DUST_GOLD);
                        viewer.spawnParticle(Particle.DUST, spawn.getX() - sx, spawn.getY() + 0.12, spawn.getZ() - sz, 1, 0, 0, 0, 0, DUST_GOLD);
                    }
                }
            }
        }
    }

    private int computeAndTrackStride(UUID uid, String worldName, double x, double z, long nowMs) {
        LastSamplePos prev = lastSamplePositions.put(uid, new LastSamplePos(worldName, x, z, nowMs));
        if (prev == null || !prev.worldName().equals(worldName)) {
            return 1;
        }
        double deltaSec = (nowMs - prev.timeMs()) / 1000.0;
        if (deltaSec <= 0.0 || deltaSec > 2.0) {
            return 1;
        }
        double speed = CosmeticParticleGeometry.computeHorizontalSpeedPerSec(x - prev.x(), z - prev.z(), deltaSec);
        return CosmeticParticleGeometry.computeAdaptiveStride(speed);
    }

    private void renderAuraToViewers(
        CosmeticParticleGeometry.ParticleCosmeticKind kind,
        Location base,
        float yaw,
        double phase,
        int stride,
        List<Player> viewers
    ) {
        double bx = base.getX();
        double by = base.getY();
        double bz = base.getZ();

        switch (kind) {
            case TRAIL_CHICHA -> {
                double rx = Math.cos(phase) * 0.72;
                double rz = Math.sin(phase) * 0.72;
                Particle.DustOptions col = (tickCounter % 2 == 0) ? DUST_CHICHA_PINK : DUST_CHICHA_CYAN;
                int count = stride > 1 ? 1 : 2;
                spawnToAll(viewers, Particle.DUST, bx + rx, by + 0.25, bz + rz, count, 0.04, col);
                if (stride <= 2) {
                    spawnToAll(viewers, Particle.DUST, bx - rx, by + 0.25, bz - rz, count, 0.04, col);
                }
            }
            case TRAIL_RINCONADA -> {
                double rx = Math.cos(phase) * 0.72;
                double rz = Math.sin(phase) * 0.72;
                spawnToAll(viewers, Particle.SNOWFLAKE, bx + rx, by + 0.35 + (tickCounter % 4) * 0.2, bz + rz, 1, 0.03, null);
                if (stride <= 2) {
                    spawnToAll(viewers, Particle.SOUL_FIRE_FLAME, bx - rx, by + 0.2, bz - rz, 1, 0.02, null);
                }
            }
            case TRAIL_SUPAY -> {
                double rx = Math.cos(phase) * 0.72;
                double rz = Math.sin(phase) * 0.72;
                spawnToAll(viewers, Particle.FLAME, bx + rx, by + 0.15, bz + rz, 1, 0.02, null);
                if (stride <= 2) {
                    spawnToAll(viewers, Particle.FLAME, bx - rx, by + 0.15, bz - rz, 1, 0.02, null);
                }
            }
            case TRAIL_SOL -> {
                double rx = Math.cos(phase) * 0.72;
                double rz = Math.sin(phase) * 0.72;
                int count = stride > 1 ? 1 : 2;
                spawnToAll(viewers, Particle.DUST, bx + rx, by + 0.18, bz + rz, count, 0.03, DUST_GOLD);
                if (stride <= 2) {
                    spawnToAll(viewers, Particle.DUST, bx - rx, by + 0.18, bz - rz, count, 0.03, DUST_GOLD);
                }
                if (tickCounter % 3 == 0) {
                    spawnToAll(viewers, Particle.END_ROD, bx, by + 2.15, bz, 1, 0.15, null);
                }
            }
            case WINGS_FIRE -> {
                for (var pt : CosmeticParticleGeometry.fireWings(yaw, phase, stride)) {
                    switch (pt.channel()) {
                        case 0 -> spawnToAll(viewers, Particle.FLAME, bx + pt.dx(), by + pt.dy(), bz + pt.dz(), 1, 0.0, null);
                        case 1 -> spawnToAll(viewers, Particle.DUST, bx + pt.dx(), by + pt.dy(), bz + pt.dz(), 1, 0.0, DUST_ORANGE);
                        default -> spawnToAll(viewers, Particle.DUST, bx + pt.dx(), by + pt.dy(), bz + pt.dz(), 1, 0.0, DUST_GOLD);
                    }
                }
            }
            case WINGS_VAMPIRE -> {
                for (var pt : CosmeticParticleGeometry.vampireWings(yaw, phase, stride)) {
                    switch (pt.channel()) {
                        case 0 -> spawnToAll(viewers, Particle.DUST, bx + pt.dx(), by + pt.dy(), bz + pt.dz(), 1, 0.0, DUST_BLACK);
                        case 1 -> spawnToAll(viewers, Particle.DUST, bx + pt.dx(), by + pt.dy(), bz + pt.dz(), 1, 0.0, DUST_CRIMSON);
                        default -> spawnToAll(viewers, Particle.SMOKE, bx + pt.dx(), by + pt.dy(), bz + pt.dz(), 1, 0.0, null);
                    }
                }
            }
            case ANGEL_HALO -> {
                for (var pt : CosmeticParticleGeometry.angelHalo(phase, stride)) {
                    switch (pt.channel()) {
                        case 0 -> spawnToAll(viewers, Particle.END_ROD, bx + pt.dx(), by + pt.dy(), bz + pt.dz(), 1, 0.0, null);
                        case 1 -> spawnToAll(viewers, Particle.DUST, bx + pt.dx(), by + pt.dy(), bz + pt.dz(), 1, 0.0, DUST_WHITE);
                        default -> spawnToAll(viewers, Particle.DUST, bx + pt.dx(), by + pt.dy(), bz + pt.dz(), 1, 0.0, DUST_GOLD);
                    }
                }
            }
            case SPIRAL_FIRE -> {
                for (var pt : CosmeticParticleGeometry.spiralAura(phase, stride)) {
                    if (pt.channel() == 0) {
                        spawnToAll(viewers, Particle.FLAME, bx + pt.dx(), by + pt.dy(), bz + pt.dz(), 1, 0.0, null);
                    } else {
                        spawnToAll(viewers, Particle.DUST, bx + pt.dx(), by + pt.dy(), bz + pt.dz(), 1, 0.0,
                            tickCounter % 2 == 0 ? DUST_ORANGE : DUST_GOLD);
                    }
                }
            }
            case SPIRAL_ARCANE -> {
                for (var pt : CosmeticParticleGeometry.spiralAura(phase, stride)) {
                    if (pt.channel() == 0) {
                        spawnToAll(viewers, Particle.DUST, bx + pt.dx(), by + pt.dy(), bz + pt.dz(), 1, 0.0, DUST_ARCANE_PURPLE);
                    } else {
                        spawnToAll(viewers, Particle.DUST, bx + pt.dx(), by + pt.dy(), bz + pt.dz(), 1, 0.0, DUST_ARCANE_CYAN);
                    }
                }
            }
            case SPIRAL_ANDINO -> {
                for (var pt : CosmeticParticleGeometry.spiralAura(phase, stride)) {
                    if (pt.channel() == 0) {
                        spawnToAll(viewers, Particle.DUST, bx + pt.dx(), by + pt.dy(), bz + pt.dz(), 1, 0.0, DUST_ANDINO_TEAL);
                    } else {
                        spawnToAll(viewers, Particle.DUST, bx + pt.dx(), by + pt.dy(), bz + pt.dz(), 1, 0.0, DUST_GOLD);
                    }
                }
            }
            case RUNIC_CYAN -> {
                for (var pt : CosmeticParticleGeometry.runicCircle(phase, stride)) {
                    switch (pt.channel()) {
                        case 0 -> spawnToAll(viewers, Particle.DUST, bx + pt.dx(), by + pt.dy(), bz + pt.dz(), 1, 0.0, DUST_RUNIC_CYAN_SOFT);
                        case 1 -> spawnToAll(viewers, Particle.DUST, bx + pt.dx(), by + pt.dy(), bz + pt.dz(), 1, 0.0, DUST_RUNIC_CYAN);
                        default -> spawnToAll(viewers, Particle.SOUL_FIRE_FLAME, bx + pt.dx(), by + pt.dy(), bz + pt.dz(), 1, 0.0, null);
                    }
                }
            }
            case RUNIC_GOLD -> {
                for (var pt : CosmeticParticleGeometry.runicCircle(phase, stride)) {
                    switch (pt.channel()) {
                        case 0 -> spawnToAll(viewers, Particle.DUST, bx + pt.dx(), by + pt.dy(), bz + pt.dz(), 1, 0.0, DUST_GOLD);
                        case 1 -> spawnToAll(viewers, Particle.DUST, bx + pt.dx(), by + pt.dy(), bz + pt.dz(), 1, 0.0, DUST_RUNIC_GOLD_BRIGHT);
                        default -> spawnToAll(viewers, Particle.END_ROD, bx + pt.dx(), by + pt.dy(), bz + pt.dz(), 1, 0.0, null);
                    }
                }
            }
            case RUNIC_CRIMSON -> {
                for (var pt : CosmeticParticleGeometry.runicCircle(phase, stride)) {
                    switch (pt.channel()) {
                        case 0 -> spawnToAll(viewers, Particle.DUST, bx + pt.dx(), by + pt.dy(), bz + pt.dz(), 1, 0.0, DUST_RUNIC_CRIMSON_DARK);
                        case 1 -> spawnToAll(viewers, Particle.DUST, bx + pt.dx(), by + pt.dy(), bz + pt.dz(), 1, 0.0, DUST_CRIMSON);
                        default -> spawnToAll(viewers, Particle.FLAME, bx + pt.dx(), by + pt.dy(), bz + pt.dz(), 1, 0.0, null);
                    }
                }
            }
        }
    }

    private static void spawnToAll(
        List<Player> viewers,
        Particle particle,
        double x,
        double y,
        double z,
        int count,
        double spread,
        Particle.DustOptions dust
    ) {
        for (Player viewer : viewers) {
            if (dust != null) {
                viewer.spawnParticle(particle, x, y, z, count, spread, spread, spread, 0.0, dust);
            } else {
                viewer.spawnParticle(particle, x, y, z, count, spread, spread, spread, 0.0);
            }
        }
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player p = event.getPlayer();
        entityIdToPlayer.put(p.getEntityId(), p.getUniqueId());
        getEquippedHat(p.getUniqueId());
        getEquippedAura(p.getUniqueId());
        getOwnedAuras(p.getUniqueId());
        isThirdPartyParticlesHidden(p.getUniqueId());
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!p.isOnline()) return;
            if (peHatCache.isEmpty()) warmHatCache();
            refreshPlayerVisualHat(p);
            // Also refresh existing players' hats for the new joiner
            for (Player other : p.getWorld().getPlayers()) {
                if (!other.getUniqueId().equals(p.getUniqueId())) {
                    String otherHat = getEquippedHat(other.getUniqueId());
                    com.github.retrooper.packetevents.protocol.item.ItemStack peHat = getPeHatStack(otherHat);
                    if (peHat != null) {
                        try {
                            PacketEvents.getAPI().getPlayerManager().sendPacket(p,
                                new WrapperPlayServerEntityEquipment(other.getEntityId(),
                                    List.of(new Equipment(EquipmentSlot.HELMET, peHat))));
                        } catch (Throwable ignored) {}
                    }
                }
            }
        }, 12L);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        Player p = event.getPlayer();
        entityIdToPlayer.remove(p.getEntityId());
        cachedHats.remove(p.getUniqueId());
        cachedAuras.remove(p.getUniqueId());
        ownedAurasCache.remove(p.getUniqueId());
        thirdPartyHiddenCache.remove(p.getUniqueId());
        lastSamplePositions.remove(p.getUniqueId());
        selfHidden.remove(p.getUniqueId());
    }

    @EventHandler
    public void onRespawn(PlayerRespawnEvent event) {
        Player p = event.getPlayer();
        lastSamplePositions.remove(p.getUniqueId());
        Bukkit.getScheduler().runTaskLater(plugin, () -> refreshPlayerVisualHat(p), 5L);
    }

    @EventHandler
    public void onWorldChange(PlayerChangedWorldEvent event) {
        Player p = event.getPlayer();
        lastSamplePositions.remove(p.getUniqueId());
        Bukkit.getScheduler().runTaskLater(plugin, () -> refreshPlayerVisualHat(p), 5L);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onHelmetSlotClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player p)) return;
        if (event.getSlotType() == InventoryType.SlotType.ARMOR && event.getSlot() == 39) {
            String hatId = getEquippedHat(p.getUniqueId());
            if (hatId != null && !hatId.isEmpty()) {
                Bukkit.getScheduler().runTaskLater(plugin, () -> refreshPlayerVisualHat(p), 1L);
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onCreativeHelmetGuard(InventoryCreativeEvent event) {
        if (!(event.getWhoClicked() instanceof Player p)) return;
        if (event.getSlot() == 39) {
            String cursorId = ItemUtil.getCustomId(event.getCursor());
            if (cursorId != null && cursorId.startsWith("ctm:hat_")) {
                // Prevent creative-mode client from overwriting real armor helmet with visual cosmetic proxy
                event.setCancelled(true);
                Bukkit.getScheduler().runTaskLater(plugin, () -> refreshPlayerVisualHat(p), 1L);
            }
        }
    }
}
