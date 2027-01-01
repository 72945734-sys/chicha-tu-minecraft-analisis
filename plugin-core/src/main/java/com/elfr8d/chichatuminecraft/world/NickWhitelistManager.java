package com.elfr8d.chichatuminecraft.world;

import com.elfr8d.chichatuminecraft.ChichaTuMinecraftCore;
import com.elfr8d.chichatuminecraft.util.TextUtil;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerPreLoginEvent;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Native case-insensitive nick whitelist for offline/No-Premium Paper servers (online-mode=false),
 * avoiding the vanilla UUID mismatch bug. Backed by plugins/ChichaTuMinecraftCore/whitelist.yml.
 */
public final class NickWhitelistManager implements Listener {

    private static final String DEFAULT_KICK_MESSAGE =
        "<#FACC15><bold>Chicha tu Minecraft</bold>\n"
        + "<#CBD5E1>Este servidor es privado con lista blanca.\n"
        + "<#94A3B8>Pide al administrador que agregue tu nick con <#38BDF8>/ctm wl add <nick>";

    private final ChichaTuMinecraftCore plugin;
    private final File file;
    private final Logger logger;
    private final Set<String> allowed = ConcurrentHashMap.newKeySet();
    private volatile boolean enabled = true;
    private volatile String kickMessage = DEFAULT_KICK_MESSAGE;

    public NickWhitelistManager(ChichaTuMinecraftCore plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "whitelist.yml");
        this.logger = plugin.getLogger();
        if (!file.exists()) {
            plugin.saveResource("whitelist.yml", false);
        }
        reload();
    }

    /**
     * Standalone constructor for JUnit tests without a running Bukkit server.
     */
    public NickWhitelistManager(File file, Logger logger) {
        this.plugin = null;
        this.file = file;
        this.logger = logger != null ? logger : Logger.getLogger("NickWhitelistManager");
        reload();
    }

    public synchronized void reload() {
        if (plugin != null && !file.exists()) {
            plugin.saveResource("whitelist.yml", false);
        }
        YamlConfiguration yaml = new YamlConfiguration();
        if (file.exists()) {
            try {
                yaml.load(file);
            } catch (Exception e) {
                logger.log(Level.WARNING, "[NickWhitelist] Error leyendo " + file.getName() + ": " + e.getMessage());
                return;
            }
        }
        this.enabled = yaml.getBoolean("enabled", true);
        String msg = yaml.getString("kick_message", DEFAULT_KICK_MESSAGE);
        this.kickMessage = (msg == null || msg.isBlank()) ? DEFAULT_KICK_MESSAGE : msg;

        allowed.clear();
        for (String entry : yaml.getStringList("allowed_players")) {
            String norm = normalize(entry);
            if (!norm.isEmpty()) {
                allowed.add(norm);
            }
        }
    }

    public synchronized void save() {
        File parent = file.getParentFile();
        if (parent != null && !parent.exists()) {
            parent.mkdirs();
        }
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.set("enabled", enabled);
        yaml.set("kick_message", kickMessage);
        yaml.set("allowed_players", list());
        try {
            yaml.save(file);
        } catch (IOException e) {
            logger.log(Level.SEVERE, "[NickWhitelist] No se pudo guardar " + file.getName(), e);
        }
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
        save();
    }

    public boolean isAllowed(String nick) {
        String norm = normalize(nick);
        return !norm.isEmpty() && allowed.contains(norm);
    }

    public boolean add(String nick) {
        String norm = normalize(nick);
        if (norm.isEmpty()) return false;
        boolean added = allowed.add(norm);
        if (added) {
            save();
        }
        return added;
    }

    public boolean remove(String nick) {
        String norm = normalize(nick);
        if (norm.isEmpty()) return false;
        boolean removed = allowed.remove(norm);
        if (removed) {
            save();
        }
        return removed;
    }

    public List<String> list() {
        List<String> sorted = new ArrayList<>(allowed);
        Collections.sort(sorted);
        return Collections.unmodifiableList(sorted);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onAsyncPreLogin(AsyncPlayerPreLoginEvent event) {
        if (!enabled) return;
        String nick = event.getName();
        if (!isAllowed(nick)) {
            event.disallow(AsyncPlayerPreLoginEvent.Result.KICK_WHITELIST, TextUtil.mm(kickMessage));
        }
    }

    private static String normalize(String nick) {
        return nick == null ? "" : nick.trim().toLowerCase(Locale.ROOT);
    }
}
