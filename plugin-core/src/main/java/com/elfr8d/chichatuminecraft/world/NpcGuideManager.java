package com.elfr8d.chichatuminecraft.world;

import com.elfr8d.chichatuminecraft.ChichaTuMinecraftCore;
import com.elfr8d.chichatuminecraft.util.ItemUtil;
import com.elfr8d.chichatuminecraft.util.TextUtil;
import de.oliver.fancynpcs.api.FancyNpcsPlugin;
import de.oliver.fancynpcs.api.Npc;
import de.oliver.fancynpcs.api.NpcData;
import de.oliver.fancynpcs.api.events.NpcInteractEvent;
import de.oliver.fancynpcs.api.skins.SkinData;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.SoundCategory;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Manages FancyNpcs guide NPCs (Spec 04 §4):
 *   - Pedro Castillo (Overworld Spawn): informative guide -> opens /glosario + gives free Libro Guía + npc_pedro_saludo.ogg.
 *   - La Paisana Jacinta (La Rinconada Cúpula Blanca): exclusively La Rinconada info & supplies -> opens gui_jacinta + npc_jacinta_saludo.ogg.
 *   - Routes clicks on ctm_cucarda_* NPCs to gui_cucardas.
 */
public final class NpcGuideManager implements Listener {

    public static final String NPC_PEDRO = "ctm_pedro_castillo";
    public static final String NPC_JACINTA = "ctm_paisana_jacinta";

    private static final List<String> PEDRO_TIPS = List.of(
        "No más pobres en un servidor rico: sube tus Jobs en /jobs y tu tope diario crece hasta 12,000 S/.",
        "Antes de entrar a La Rinconada compra tu Mate de Coca con La Paisana Jacinta o te dará Soroche.",
        "Si muere tu amigo en PvP, su lápida es privada 15 minutos y luego pública 5 minutos. ¡Ojo a las 6:00 AM en la mina!",
        "Los Jefes Mayores (El Muki, El Tunche, Amaru) spawnean naturalmente y brillan a través de las paredes.",
        "Visita la Mega-Aldea Las Cucardas para ganar hasta +3 corazones extra (mira sus coords en /menu)."
    );

    private final ChichaTuMinecraftCore plugin;
    private final AtomicInteger tipCursor = new AtomicInteger(0);
    private final HttpClient httpClient = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).build();

    public NpcGuideManager(ChichaTuMinecraftCore plugin) {
        this.plugin = plugin;
    }

    public boolean isFancyNpcsReady() {
        return Bukkit.getPluginManager().isPluginEnabled("FancyNpcs");
    }

    public void setupCoreNpcs() {
        spawnOrUpdatePedro();
        spawnOrUpdateJacinta();
    }

    public void spawnOrUpdatePedro() {
        if (!isFancyNpcsReady()) return;
        Location spawn = plugin.rinconadaReset().getOverworldSpawn().clone().add(3.0, 0.0, 3.0);
        createOrMoveNpc(NPC_PEDRO, "<#FACC15><bold>Pedro Castillo</bold>", spawn, "skin_pedro_castillo.png");
    }

    public void movePedroTo(Location loc) {
        if (!isFancyNpcsReady() || loc == null) return;
        createOrMoveNpc(NPC_PEDRO, "<#FACC15><bold>Pedro Castillo</bold>", loc, "skin_pedro_castillo.png");
    }

    public void spawnOrUpdateJacinta() {
        if (!isFancyNpcsReady()) return;
        Location center = plugin.rinconadaReset().getRinconadaCampCenter();
        if (center == null) return;
        // Center-north inside the White Dome facing the arriving player at (0.5, y, -2.5)
        Location loc = center.clone().add(0.0, 0.0, 2.0);
        loc.setYaw(180f);
        loc.setPitch(0f);
        createOrMoveNpc(NPC_JACINTA, "<#38BDF8><bold>La Paisana Jacinta</bold>", loc, "skin_paisana_jacinta.png");
    }

    public void moveJacintaTo(Location loc) {
        if (!isFancyNpcsReady() || loc == null) return;
        createOrMoveNpc(NPC_JACINTA, "<#38BDF8><bold>La Paisana Jacinta</bold>", loc, "skin_paisana_jacinta.png");
    }

    public Npc createOrMoveNpc(String id, String displayName, Location loc, String skinFileName) {
        if (!isFancyNpcsReady() || loc == null || loc.getWorld() == null) return null;
        try {
            var fn = FancyNpcsPlugin.get();
            var nm = fn.getNpcManager();
            Npc existing = nm.getNpc(id);
            if (existing != null) {
                existing.removeForAll();
                nm.removeNpc(existing);
            }
            NpcData data = new NpcData(id, UUID.randomUUID(), loc);
            data.setType(EntityType.PLAYER);
            data.setDisplayName(displayName);
            data.setTurnToPlayer(true);
            data.setTurnToPlayerDistance(8);
            data.setShowInTab(false);
            data.setCollidable(false);
            data.setInteractionCooldown(0.5f);

            try {
                SkinData skin = fn.getSkinManager().getByFile(skinFileName, SkinData.SkinVariant.AUTO);
                if (skin != null) {
                    data.setSkinData(skin);
                }
            } catch (Throwable ignored) {
                data.setSkin(skinFileName);
            }

            Npc npc = fn.getNpcAdapter().apply(data);
            npc.setSaveToFile(true);
            nm.registerNpc(npc);
            npc.create();
            npc.spawnForAll();
            return npc;
        } catch (Throwable t) {
            plugin.getLogger().warning("No se pudo crear NPC FancyNpcs '" + id + "': " + t.getMessage());
            return null;
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onNpcInteract(NpcInteractEvent event) {
        String npcName = event.getNpc().getData().getName();
        Player p = event.getPlayer();

        if (NPC_PEDRO.equalsIgnoreCase(npcName)) {
            event.setCancelled(true);
            p.playSound(p.getLocation(), "ctm:npc.pedro.saludo", SoundCategory.PLAYERS, 1.0f, 1.0f);
            if (p.isSneaking()) {
                handlePedroShiftTip(p);
                return;
            }
            if (ItemUtil.countCustomItem(p, "ctm:celular") == 0) {
                ItemUtil.giveOrDrop(p, ItemUtil.buildItem("ctm:celular", 1));
                p.sendMessage(TextUtil.msg("<#FACC15>Pedro Castillo: <#CBD5E1>¡Toma tu <#8ED5FF>Celular Chicha <#CBD5E1>gratis! Ahí tienes el glosario, tiendas, Yape y todo el servidor."));
            } else {
                p.sendMessage(TextUtil.msg("<#FACC15>Pedro Castillo: <#CBD5E1>¡Bienvenido compatriota! Aquí tienes todo el glosario del servidor."));
            }
            if (plugin.gui() != null) {
                plugin.gui().openGlosario(p, 1);
            }
        } else if (NPC_JACINTA.equalsIgnoreCase(npcName)) {
            event.setCancelled(true);
            p.playSound(p.getLocation(), "ctm:npc.jacinta.saludo", SoundCategory.PLAYERS, 1.0f, 1.0f);
            p.sendMessage(TextUtil.msg("<#38BDF8>La Paisana Jacinta: <#CBD5E1>¡Ñañañaña! Compra tu <#4ADE80>Mate de Coca <#CBD5E1>antes de salir de la Cúpula Blanca, y cuidado a las <#F87171>6:00 AM<#CBD5E1>."));
            if (plugin.gui() != null) {
                plugin.gui().openJacinta(p);
            }
        } else if (npcName != null && npcName.toLowerCase().startsWith("ctm_cucarda_")) {
            event.setCancelled(true);
            if (plugin.gui() != null) {
                plugin.gui().openCucardas(p, event.getNpc().getData().getDisplayName());
            }
        }
    }

    private void handlePedroShiftTip(Player p) {
        String apiKey = plugin.getConfig().getString("ai_guide.api_key", "");
        String provider = plugin.getConfig().getString("ai_guide.provider", "none");
        if (apiKey == null || apiKey.isBlank() || "none".equalsIgnoreCase(provider)) {
            String tip = PEDRO_TIPS.get(Math.abs(tipCursor.getAndIncrement()) % PEDRO_TIPS.size());
            p.sendMessage(TextUtil.msg("<#FACC15>Pedro Castillo (Consejo): <#CBD5E1>" + tip));
            return;
        }
        // Optional async AI hint when admin configures ai_guide.api_key
        var prof = plugin.db().getPlayerProfile(p.getUniqueId());
        String prompt = "Eres Pedro Castillo, guía humorístico de un servidor Minecraft peruano llamado Chicha tu Minecraft. "
            + "Da un consejo corto de 1 oración en español al jugador " + p.getName()
            + " (rango N" + prof.rankLevel() + ", kills Muki=" + prof.mukiKills() + ").";
        String model = plugin.getConfig().getString("ai_guide.model", "gemini-2.5-flash");
        String body = "{\"contents\":[{\"parts\":[{\"text\":\"" + prompt.replace("\"", "'") + "\"}]}]}";
        HttpRequest req = HttpRequest.newBuilder()
            .uri(URI.create("https://generativelanguage.googleapis.com/v1beta/models/" + model + ":generateContent?key=" + apiKey))
            .header("Content-Type", "application/json")
            .timeout(Duration.ofSeconds(10))
            .POST(HttpRequest.BodyPublishers.ofString(body))
            .build();
        httpClient.sendAsync(req, HttpResponse.BodyHandlers.ofString())
            .thenAccept(res -> Bukkit.getScheduler().runTask(plugin, () -> {
                if (!p.isOnline()) return;
                String fallback = PEDRO_TIPS.get(Math.abs(tipCursor.getAndIncrement()) % PEDRO_TIPS.size());
                if (res.statusCode() == 200 && res.body().contains("\"text\"")) {
                    int idx = res.body().indexOf("\"text\"");
                    int q1 = res.body().indexOf('"', idx + 6);
                    int q2 = res.body().indexOf('"', q1 + 1);
                    String text = (q1 > 0 && q2 > q1) ? res.body().substring(q1 + 1, q2).replace("\\n", " ") : fallback;
                    p.sendMessage(TextUtil.msg("<#FACC15>Pedro Castillo: <#CBD5E1>" + text));
                } else {
                    p.sendMessage(TextUtil.msg("<#FACC15>Pedro Castillo: <#CBD5E1>" + fallback));
                }
            }));
    }
}
