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
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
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
    public record CosmeticAuraSpec(String id, String displayName, String desc, int requiredRank, boolean requiresBossKill) {}

    public static final List<CosmeticHatSpec> HATS = List.of(
        new CosmeticHatSpec("chullo",        "ctm:hat_chullo",        "<#F87171>Chullo Andino 3D",         "Tejido multicolor con orejeras y pompón", 0),
        new CosmeticHatSpec("pedro",         "ctm:hat_pedro",         "<#F8FAFC>Sombrero Cajamarquino 3D", "Ala ancha blanca con cinta oscura",       0),
        new CosmeticHatSpec("lentes_chicha", "ctm:hat_lentes_chicha", "<#F472B6>Lentes Neón Chicha 3D",    "Marco neón fucsia y cian estilo Lima",    1),
        new CosmeticHatSpec("mascara_muki",  "ctm:hat_mascara_muki",  "<#4ADE80>Máscara de El Muki 3D",    "Trofeo dorado con ojos esmeralda",        2),
        new CosmeticHatSpec("corona_inti",   "ctm:hat_corona_inti",   "<#FACC15>Corona Imperial Inti 3D",  "Corona real dorada con rubí y turquesas", 4)
    );

    public static final List<CosmeticAuraSpec> AURAS = List.of(
        new CosmeticAuraSpec("aura_chicha",    "<#F472B6>Estela Neón Chicha",   "Partículas fucsia y cian al caminar",     0, false),
        new CosmeticAuraSpec("aura_rinconada", "<#38BDF8>Velo de La Rinconada", "Copos de nieve y flama fría andina",      1, false),
        new CosmeticAuraSpec("aura_supay",     "<#FB923C>Brasas del Supay",     "Llamas doradas de cazador de jefes",      0, true),
        new CosmeticAuraSpec("aura_sol",       "<#FACC15>Aura Solar del Inti",  "Anillo giratorio de luz dorada imperial", 4, false)
    );

    private final ChichaTuMinecraftCore plugin;
    private final Map<UUID, String> cachedHats = new ConcurrentHashMap<>();
    private final Map<UUID, String> cachedAuras = new ConcurrentHashMap<>();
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
        }
        this.auraTask = Bukkit.getScheduler().runTaskTimer(plugin, this::tickAurasAndPedestals, 20L, 5L);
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

    public boolean canUseHat(Player p, CosmeticHatSpec spec) {
        if (p.isOp() || p.hasPermission("ctm.admin")) return true;
        var prof = plugin.db().getPlayerProfile(p.getUniqueId());
        return prof.rankLevel() >= spec.requiredRank();
    }

    public boolean canUseAura(Player p, CosmeticAuraSpec spec) {
        if (p.isOp() || p.hasPermission("ctm.admin")) return true;
        var prof = plugin.db().getPlayerProfile(p.getUniqueId());
        if (prof.rankLevel() < spec.requiredRank()) return false;
        if (spec.requiresBossKill()) {
            int kills = prof.mukiKills() + prof.tuncheKills() + prof.amaruKills() + prof.miniBossKills();
            return kills > 0;
        }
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
        String clean = auraId == null ? "" : auraId.trim().toLowerCase();
        if (!clean.isEmpty()) {
            var specOpt = AURAS.stream().filter(a -> a.id().equals(clean)).findFirst();
            if (specOpt.isEmpty()) return;
            if (!canUseAura(p, specOpt.get())) {
                String req = specOpt.get().requiresBossKill() ? "derrotar al menos 1 Jefe" : "Rango N" + specOpt.get().requiredRank();
                p.sendMessage(TextUtil.msg("<#F87171>Requiere " + req + " para activar esta aura."));
                return;
            }
            p.sendMessage(TextUtil.msg("<#4ADE80>✔ Aura activada: " + specOpt.get().displayName()));
        } else {
            p.sendMessage(TextUtil.msg("<#94A3B8>Aura cosmética desactivada."));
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

    private void tickAurasAndPedestals() {
        tickCounter++;
        double angle = (tickCounter * 0.45) % (Math.PI * 2.0);

        for (Player p : Bukkit.getOnlinePlayers()) {
            if (p.isDead() || p.isInvisible()) continue;
            String aura = getEquippedAura(p.getUniqueId());
            if (aura == null || aura.isEmpty()) continue;

            Location base = p.getLocation();
            World w = base.getWorld();
            if (w == null) continue;

            double rx = Math.cos(angle) * 0.72;
            double rz = Math.sin(angle) * 0.72;
            switch (aura) {
                case "aura_chicha" -> {
                    Particle.DustOptions col = (tickCounter % 2 == 0)
                        ? new Particle.DustOptions(Color.fromRGB(244, 114, 182), 1.0f)
                        : new Particle.DustOptions(Color.fromRGB(56, 189, 248), 1.0f);
                    w.spawnParticle(Particle.DUST, base.clone().add(rx, 0.25, rz), 2, 0.05, 0.05, 0.05, col);
                    w.spawnParticle(Particle.DUST, base.clone().add(-rx, 0.25, -rz), 2, 0.05, 0.05, 0.05, col);
                }
                case "aura_rinconada" -> {
                    w.spawnParticle(Particle.SNOWFLAKE, base.clone().add(rx, 0.35 + (tickCounter % 4) * 0.2, rz), 1, 0.04, 0.04, 0.04, 0.01);
                    w.spawnParticle(Particle.SOUL_FIRE_FLAME, base.clone().add(-rx, 0.2, -rz), 1, 0.02, 0.02, 0.02, 0.01);
                }
                case "aura_supay" -> {
                    w.spawnParticle(Particle.FLAME, base.clone().add(rx, 0.15, rz), 1, 0.02, 0.02, 0.02, 0.01);
                    w.spawnParticle(Particle.FLAME, base.clone().add(-rx, 0.15, -rz), 1, 0.02, 0.02, 0.02, 0.01);
                }
                case "aura_sol" -> {
                    Particle.DustOptions gold = new Particle.DustOptions(Color.fromRGB(250, 204, 21), 1.15f);
                    w.spawnParticle(Particle.DUST, base.clone().add(rx, 0.18, rz), 2, 0.03, 0.03, 0.03, gold);
                    w.spawnParticle(Particle.DUST, base.clone().add(-rx, 0.18, -rz), 2, 0.03, 0.03, 0.03, gold);
                    if (tickCounter % 3 == 0) {
                        w.spawnParticle(Particle.END_ROD, base.clone().add(0, 2.15, 0), 1, 0.25, 0.08, 0.25, 0.01);
                    }
                }
            }
        }

        if (tickCounter % 2 == 0) {
            Location spawn = plugin.rinconadaReset().getOverworldSpawn();
            if (spawn != null && spawn.getWorld() != null && !spawn.getWorld().getPlayers().isEmpty()) {
                double sx = Math.cos(angle) * 1.15;
                double sz = Math.sin(angle) * 1.15;
                Particle.DustOptions gold = new Particle.DustOptions(Color.fromRGB(250, 204, 21), 0.9f);
                spawn.getWorld().spawnParticle(Particle.DUST, spawn.clone().add(sx, 0.12, sz), 1, 0, 0, 0, gold);
                spawn.getWorld().spawnParticle(Particle.DUST, spawn.clone().add(-sx, 0.12, -sz), 1, 0, 0, 0, gold);
            }
        }
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player p = event.getPlayer();
        entityIdToPlayer.put(p.getEntityId(), p.getUniqueId());
        getEquippedHat(p.getUniqueId());
        getEquippedAura(p.getUniqueId());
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
        selfHidden.remove(p.getUniqueId());
    }

    @EventHandler
    public void onRespawn(PlayerRespawnEvent event) {
        Player p = event.getPlayer();
        Bukkit.getScheduler().runTaskLater(plugin, () -> refreshPlayerVisualHat(p), 5L);
    }

    @EventHandler
    public void onWorldChange(PlayerChangedWorldEvent event) {
        Player p = event.getPlayer();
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
