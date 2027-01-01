package com.elfr8d.chichatuminecraft.world;

import com.elfr8d.chichatuminecraft.ChichaTuMinecraftCore;
import com.elfr8d.chichatuminecraft.util.AuthBridge;
import com.elfr8d.chichatuminecraft.util.TextUtil;
import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import net.momirealms.craftengine.bukkit.api.CraftEngineFurniture;
import net.momirealms.craftengine.bukkit.api.event.FurnitureBreakEvent;
import net.momirealms.craftengine.bukkit.api.event.FurnitureInteractEvent;
import net.momirealms.craftengine.bukkit.api.event.FurniturePlaceEvent;
import net.momirealms.craftengine.bukkit.entity.furniture.BukkitFurniture;
import net.momirealms.craftengine.core.entity.player.InteractionHand;
import net.momirealms.craftengine.core.world.Vec3d;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Hace editable el mueble 3D {@code ctm:neon_sign_chicha} como un cartel real:
 * - Clic derecho con mano vacía/otro ítem: escribir hasta 3 líneas (separadas por {@code |}) vía chat.
 * - Tinte vanilla ({@code *_DYE}): cambia el color neón del texto.
 * - Saco de tinta brillante ({@code GLOW_INK_SAC}): alterna negrita extra luminosa.
 * - Panal ({@code HONEYCOMB}): sella el cartel con cera (hacha para quitar cera con permiso).
 * - Romper el cartel elimina automáticamente su {@link TextDisplay}.
 */
public final class NeonSignManager implements Listener {

    public static final String NEON_SIGN_ID = "ctm:neon_sign_chicha";
    public static final String DEFAULT_COLOR_HEX = "#F472B6";
    public static final int MAX_LINES = 3;
    public static final int MAX_CHARS_PER_LINE = 32;
    private static final long EDIT_TIMEOUT_MS = 30_000L;

    public static final NamespacedKey KEY_SIGN_FURNITURE_UUID = new NamespacedKey("ctm", "neon_sign_furniture_uuid");
    public static final NamespacedKey KEY_SIGN_TEXT = new NamespacedKey("ctm", "neon_sign_text");
    public static final NamespacedKey KEY_SIGN_COLOR_HEX = new NamespacedKey("ctm", "neon_sign_color_hex");
    public static final NamespacedKey KEY_SIGN_GLOW_BOLD = new NamespacedKey("ctm", "neon_sign_glow_bold");
    public static final NamespacedKey KEY_SIGN_WAXED = new NamespacedKey("ctm", "neon_sign_waxed");

    private static final PlainTextComponentSerializer PLAIN = PlainTextComponentSerializer.plainText();
    private static final MiniMessage MM = MiniMessage.miniMessage();

    private static final Map<String, String> DYE_TO_NEON_HEX = Map.ofEntries(
        Map.entry("WHITE_DYE", "#F8FAFC"),
        Map.entry("LIGHT_GRAY_DYE", "#CBD5E1"),
        Map.entry("GRAY_DYE", "#94A3B8"),
        Map.entry("BLACK_DYE", "#1E293B"),
        Map.entry("BROWN_DYE", "#D97706"),
        Map.entry("RED_DYE", "#F87171"),
        Map.entry("ORANGE_DYE", "#FB923C"),
        Map.entry("YELLOW_DYE", "#FACC15"),
        Map.entry("LIME_DYE", "#4ADE80"),
        Map.entry("GREEN_DYE", "#22C55E"),
        Map.entry("CYAN_DYE", "#22D3EE"),
        Map.entry("LIGHT_BLUE_DYE", "#38BDF8"),
        Map.entry("BLUE_DYE", "#60A5FA"),
        Map.entry("PURPLE_DYE", "#C084FC"),
        Map.entry("MAGENTA_DYE", "#E879F9"),
        Map.entry("PINK_DYE", "#F472B6")
    );

    private record PendingEdit(
        UUID furnitureUuid,
        UUID baseEntityUuid,
        String worldName,
        double x,
        double y,
        double z,
        long expiresAtMs
    ) {}

    private final ChichaTuMinecraftCore plugin;
    private final ConcurrentHashMap<UUID, PendingEdit> pendingEdits = new ConcurrentHashMap<>();

    public NeonSignManager(ChichaTuMinecraftCore plugin) {
        this.plugin = plugin;
    }

    public void stop() {
        pendingEdits.clear();
    }

    public void onPlayerQuit(UUID uuid) {
        if (uuid != null) {
            pendingEdits.remove(uuid);
        }
    }

    // ==================== HELPERS PUROS (JUNIT 5 TESTEABLES) ====================

    public static List<String> parseSignLines(String rawInput) {
        if (rawInput == null || rawInput.isBlank()) {
            return List.of();
        }
        String[] parts = rawInput.split("\\|");
        List<String> out = new ArrayList<>();
        for (String part : parts) {
            if (out.size() >= MAX_LINES) {
                break;
            }
            String trimmed = part == null ? "" : part.trim();
            if (trimmed.length() > MAX_CHARS_PER_LINE) {
                trimmed = trimmed.substring(0, MAX_CHARS_PER_LINE).trim();
            }
            String safe = MM.escapeTags(trimmed);
            if (!safe.isEmpty()) {
                out.add(safe);
            }
        }
        return List.copyOf(out);
    }

    public static Optional<String> resolveNeonHexForDye(String materialName) {
        if (materialName == null || materialName.isBlank()) {
            return Optional.empty();
        }
        return Optional.ofNullable(DYE_TO_NEON_HEX.get(materialName.trim().toUpperCase(Locale.ROOT)));
    }

    public static float[] computeTextDisplayLocalOffset(String variantName) {
        if (variantName != null && "wall".equalsIgnoreCase(variantName.trim())) {
            return new float[]{0.0f, 0.05f, 0.19f};
        }
        return new float[]{0.0f, 0.55f, -0.31f};
    }

    public static String formatNeonDisplayMm(List<String> lines, String hexColor, boolean glowBold) {
        if (lines == null || lines.isEmpty()) {
            return "";
        }
        String color = (hexColor != null && hexColor.matches("^#[0-9A-Fa-f]{6}$"))
            ? hexColor
            : DEFAULT_COLOR_HEX;
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < lines.size(); i++) {
            if (i > 0) sb.append('\n');
            sb.append('<').append(color).append('>');
            if (glowBold) sb.append("<bold>");
            sb.append(lines.get(i));
            if (glowBold) sb.append("</bold>");
        }
        return sb.toString();
    }

    // ==================== EVENTOS CRAFTENGINE + CHAT ====================

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onFurniturePlace(FurniturePlaceEvent event) {
        BukkitFurniture furniture = event.furniture();
        if (furniture == null || !NEON_SIGN_ID.equals(furniture.id().asString())) {
            return;
        }
        event.player().sendActionBar(TextUtil.mm(
            "<#F472B6>✨ Cartel Neón colocado · <#38BDF8>Clic der. para escribir <#94A3B8>· Tinte para color · Panal para sellar."
        ));
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onFurnitureInteract(FurnitureInteractEvent event) {
        if (event.hand() != InteractionHand.MAIN_HAND) {
            return;
        }
        BukkitFurniture furniture = event.furniture();
        if (furniture == null || !NEON_SIGN_ID.equals(furniture.id().asString())) {
            return;
        }
        Player p = event.player();
        if (!AuthBridge.isAuthenticated(p)) {
            event.setCancelled(true);
            return;
        }
        if (!plugin.wg().canBuild(p, furniture.location())) {
            event.setCancelled(true);
            p.sendActionBar(TextUtil.mm("<#F87171>No tienes permiso para editar este Cartel Neón."));
            return;
        }

        Entity baseEntity = furniture.baseEntity();
        if (baseEntity == null) {
            return;
        }
        PersistentDataContainer pdc = baseEntity.getPersistentDataContainer();
        boolean waxed = pdc.getOrDefault(KEY_SIGN_WAXED, PersistentDataType.BYTE, (byte) 0) == (byte) 1;
        ItemStack hand = p.getInventory().getItemInMainHand();
        Material handType = hand != null ? hand.getType() : Material.AIR;

        event.setCancelled(true);

        if (waxed) {
            if (isAxe(handType)) {
                pdc.set(KEY_SIGN_WAXED, PersistentDataType.BYTE, (byte) 0);
                baseEntity.getWorld().spawnParticle(Particle.WAX_OFF, furniture.location().add(0, 0.5, 0), 10, 0.35, 0.2, 0.35, 0.02);
                baseEntity.getWorld().playSound(furniture.location(), Sound.ITEM_AXE_WAX_OFF, SoundCategory.BLOCKS, 0.9f, 1.0f);
                p.sendActionBar(TextUtil.mm("<#FACC15>🍯 Cera retirada del Cartel Neón."));
                return;
            }
            p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.65f, 1.0f);
            p.sendActionBar(TextUtil.mm("<#FACC15>🍯 Este Cartel Neón está sellado con cera. <#94A3B8>(Usa un hacha para destrabarlo.)"));
            return;
        }

        // 1. Panal -> sellar con cera
        if (handType == Material.HONEYCOMB) {
            pdc.set(KEY_SIGN_WAXED, PersistentDataType.BYTE, (byte) 1);
            consumeOneIfSurvival(p, hand);
            baseEntity.getWorld().spawnParticle(Particle.WAX_ON, furniture.location().add(0, 0.5, 0), 12, 0.35, 0.2, 0.35, 0.02);
            baseEntity.getWorld().playSound(furniture.location(), Sound.ITEM_HONEYCOMB_WAX_ON, SoundCategory.BLOCKS, 0.9f, 1.0f);
            p.sendActionBar(TextUtil.mm("<#FACC15>🍯 Cartel Neón sellado con cera."));
            return;
        }

        // 2. Tinte vanilla -> cambiar color neón
        Optional<String> dyeHex = resolveNeonHexForDye(handType.name());
        if (dyeHex.isPresent()) {
            String hex = dyeHex.get();
            pdc.set(KEY_SIGN_COLOR_HEX, PersistentDataType.STRING, hex);
            consumeOneIfSurvival(p, hand);
            baseEntity.getWorld().playSound(furniture.location(), Sound.ITEM_DYE_USE, SoundCategory.BLOCKS, 0.9f, 1.1f);
            refreshExistingDisplay(furniture, baseEntity);
            p.sendActionBar(TextUtil.mm("<" + hex + ">🎨 Color del Cartel Neón actualizado (" + hex + ")."));
            return;
        }

        // 3. Saco de tinta brillante -> alternar negrita luminosa
        if (handType == Material.GLOW_INK_SAC) {
            boolean nextBold = pdc.getOrDefault(KEY_SIGN_GLOW_BOLD, PersistentDataType.BYTE, (byte) 0) != (byte) 1;
            pdc.set(KEY_SIGN_GLOW_BOLD, PersistentDataType.BYTE, nextBold ? (byte) 1 : (byte) 0);
            consumeOneIfSurvival(p, hand);
            baseEntity.getWorld().playSound(furniture.location(), Sound.ITEM_GLOW_INK_SAC_USE, SoundCategory.BLOCKS, 0.9f, 1.1f);
            refreshExistingDisplay(furniture, baseEntity);
            p.sendActionBar(TextUtil.mm(nextBold
                ? "<#38BDF8>✨ Brillo intenso <bold>ACTIVADO</bold> en el Cartel Neón."
                : "<#94A3B8>Brillo normal restaurado en el Cartel Neón."));
            return;
        }

        // 4. Abrir sesión de edición por chat
        Location loc = furniture.location();
        pendingEdits.put(p.getUniqueId(), new PendingEdit(
            furniture.uuid(),
            baseEntity.getUniqueId(),
            loc.getWorld().getName(),
            loc.getX(),
            loc.getY(),
            loc.getZ(),
            System.currentTimeMillis() + EDIT_TIMEOUT_MS
        ));
        p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, 0.6f, 1.25f);
        p.sendMessage(TextUtil.msg(
            "<#F472B6>✨ Escribe el texto para tu Cartel Neón en el chat "
                + "<#94A3B8>(usa <#FACC15>| <#94A3B8>para hasta 3 líneas · <#F87171>borrar <#94A3B8>para limpiar · <#CBD5E1>cancelar <#94A3B8>para salir)."
        ));
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onAsyncChat(AsyncChatEvent event) {
        Player p = event.getPlayer();
        PendingEdit edit = pendingEdits.get(p.getUniqueId());
        if (edit == null) {
            return;
        }
        if (System.currentTimeMillis() > edit.expiresAtMs()) {
            pendingEdits.remove(p.getUniqueId());
            return;
        }
        event.setCancelled(true);
        pendingEdits.remove(p.getUniqueId());
        String raw = PLAIN.serialize(event.message()).trim();

        Bukkit.getScheduler().runTask(plugin, () -> applyChatEdit(p, edit, raw));
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onFurnitureBreak(FurnitureBreakEvent event) {
        BukkitFurniture furniture = event.furniture();
        if (furniture == null || !NEON_SIGN_ID.equals(furniture.id().asString())) {
            return;
        }
        removeDisplaysForFurniture(furniture.location(), furniture.uuid().toString());
    }

    // ==================== APLICACIÓN EN HILO PRINCIPAL ====================

    private void applyChatEdit(Player p, PendingEdit edit, String raw) {
        if (!p.isOnline()) {
            return;
        }
        if (raw.equalsIgnoreCase("cancelar") || raw.equalsIgnoreCase("cancel")) {
            p.sendActionBar(TextUtil.mm("<#94A3B8>Edición de Cartel Neón cancelada."));
            return;
        }
        World world = Bukkit.getWorld(edit.worldName());
        if (world == null) {
            return;
        }
        Entity baseEntity = Bukkit.getEntity(edit.baseEntityUuid());
        if (baseEntity == null) {
            p.sendMessage(TextUtil.msg("<#F87171>El Cartel Neón ya no existe."));
            return;
        }
        BukkitFurniture furniture = CraftEngineFurniture.getLoadedFurnitureByMetaEntity(baseEntity);
        if (furniture == null || !NEON_SIGN_ID.equals(furniture.id().asString())) {
            p.sendMessage(TextUtil.msg("<#F87171>No se pudo localizar el Cartel Neón."));
            return;
        }

        PersistentDataContainer pdc = baseEntity.getPersistentDataContainer();
        if (raw.equalsIgnoreCase("borrar") || raw.equalsIgnoreCase("limpiar") || raw.isBlank()) {
            pdc.remove(KEY_SIGN_TEXT);
            removeDisplaysForFurniture(furniture.location(), furniture.uuid().toString());
            p.sendActionBar(TextUtil.mm("<#94A3B8>Texto del Cartel Neón eliminado."));
            return;
        }

        List<String> lines = parseSignLines(raw);
        if (lines.isEmpty()) {
            p.sendActionBar(TextUtil.mm("<#F87171>Texto vacío: edición cancelada."));
            return;
        }

        String joined = String.join("|", lines);
        pdc.set(KEY_SIGN_TEXT, PersistentDataType.STRING, joined);
        upsertDisplay(furniture, baseEntity, lines);
        world.playSound(furniture.location(), Sound.BLOCK_NOTE_BLOCK_CHIME, SoundCategory.BLOCKS, 0.7f, 1.35f);
        p.sendActionBar(TextUtil.mm("<#4ADE80>✔ Texto del Cartel Neón actualizado."));
    }

    private void refreshExistingDisplay(BukkitFurniture furniture, Entity baseEntity) {
        String raw = baseEntity.getPersistentDataContainer().get(KEY_SIGN_TEXT, PersistentDataType.STRING);
        if (raw == null || raw.isBlank()) {
            return;
        }
        List<String> lines = parseSignLines(raw);
        if (!lines.isEmpty()) {
            upsertDisplay(furniture, baseEntity, lines);
        }
    }

    private void upsertDisplay(BukkitFurniture furniture, Entity baseEntity, List<String> lines) {
        PersistentDataContainer pdc = baseEntity.getPersistentDataContainer();
        String hex = pdc.getOrDefault(KEY_SIGN_COLOR_HEX, PersistentDataType.STRING, DEFAULT_COLOR_HEX);
        boolean glowBold = pdc.getOrDefault(KEY_SIGN_GLOW_BOLD, PersistentDataType.BYTE, (byte) 1) == (byte) 1;
        String formattedMm = formatNeonDisplayMm(lines, hex, glowBold);
        String furnitureUuidStr = furniture.uuid().toString();

        String variantName = furniture.currentVariant() != null ? furniture.currentVariant().name() : "ground";
        float[] off = computeTextDisplayLocalOffset(variantName);
        Vec3d rel = furniture.getRelativePosition(off[0], off[1], off[2]);
        Location displayLoc = new Location(
            baseEntity.getWorld(),
            rel.x(),
            rel.y(),
            rel.z(),
            furniture.location().getYaw(),
            0.0f
        );

        TextDisplay existing = findDisplayForFurniture(furniture.location(), furnitureUuidStr);
        if (existing != null && existing.isValid()) {
            existing.teleport(displayLoc);
            configureTextDisplay(existing, formattedMm, furnitureUuidStr, hex, glowBold, String.join("|", lines));
            return;
        }

        baseEntity.getWorld().spawn(displayLoc, TextDisplay.class, td ->
            configureTextDisplay(td, formattedMm, furnitureUuidStr, hex, glowBold, String.join("|", lines))
        );
    }

    private static void configureTextDisplay(
        TextDisplay td,
        String formattedMm,
        String furnitureUuidStr,
        String hex,
        boolean glowBold,
        String rawJoined
    ) {
        td.text(TextUtil.mm(formattedMm));
        td.setBillboard(Display.Billboard.FIXED);
        td.setBrightness(new Display.Brightness(15, 15));
        td.setShadowed(true);
        td.setLineWidth(140);
        td.setAlignment(TextDisplay.TextAlignment.CENTER);
        td.setBackgroundColor(Color.fromARGB(195, 18, 10, 32));
        td.setSeeThrough(false);
        td.setPersistent(true);
        td.setTransformation(new Transformation(
            new Vector3f(0f, 0f, 0f),
            new AxisAngle4f(),
            new Vector3f(0.62f, 0.62f, 0.62f),
            new AxisAngle4f()
        ));
        PersistentDataContainer tdPdc = td.getPersistentDataContainer();
        tdPdc.set(KEY_SIGN_FURNITURE_UUID, PersistentDataType.STRING, furnitureUuidStr);
        tdPdc.set(KEY_SIGN_TEXT, PersistentDataType.STRING, rawJoined);
        tdPdc.set(KEY_SIGN_COLOR_HEX, PersistentDataType.STRING, hex);
        tdPdc.set(KEY_SIGN_GLOW_BOLD, PersistentDataType.BYTE, glowBold ? (byte) 1 : (byte) 0);
    }

    private static TextDisplay findDisplayForFurniture(Location loc, String furnitureUuidStr) {
        if (loc == null || loc.getWorld() == null) {
            return null;
        }
        for (Entity e : loc.getWorld().getNearbyEntities(loc, 2.5, 2.5, 2.5)) {
            if (e instanceof TextDisplay td) {
                String tagged = td.getPersistentDataContainer().get(KEY_SIGN_FURNITURE_UUID, PersistentDataType.STRING);
                if (furnitureUuidStr.equals(tagged)) {
                    return td;
                }
            }
        }
        return null;
    }

    private static void removeDisplaysForFurniture(Location loc, String furnitureUuidStr) {
        if (loc == null || loc.getWorld() == null) {
            return;
        }
        for (Entity e : loc.getWorld().getNearbyEntities(loc, 2.5, 2.5, 2.5)) {
            if (e instanceof TextDisplay td) {
                String tagged = td.getPersistentDataContainer().get(KEY_SIGN_FURNITURE_UUID, PersistentDataType.STRING);
                if (furnitureUuidStr.equals(tagged)) {
                    td.remove();
                }
            }
        }
    }

    private static boolean isAxe(Material mat) {
        return mat != null && mat.name().endsWith("_AXE");
    }

    private static void consumeOneIfSurvival(Player p, ItemStack item) {
        if (p.getGameMode() == GameMode.CREATIVE || item == null) {
            return;
        }
        if (item.getAmount() <= 1) {
            p.getInventory().setItemInMainHand(null);
        } else {
            item.setAmount(item.getAmount() - 1);
        }
    }
}
