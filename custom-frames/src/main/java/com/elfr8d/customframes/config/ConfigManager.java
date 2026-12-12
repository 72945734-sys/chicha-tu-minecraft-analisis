package com.elfr8d.customframes.config;

import com.elfr8d.customframes.CustomFramesPlugin;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Locale;

/**
 * Manages config.yml and messages.yml with Adventure MiniMessage rendering (zero ChatColor).
 */
public final class ConfigManager {

    private static final MiniMessage MM = MiniMessage.miniMessage();
    private static final DecimalFormat MONEY_FMT = new DecimalFormat("#,##0.##", DecimalFormatSymbols.getInstance(Locale.US));

    private final CustomFramesPlugin plugin;
    private FileConfiguration messages;

    public ConfigManager(CustomFramesPlugin plugin) {
        this.plugin = plugin;
        reload();
    }

    public void reload() {
        plugin.saveDefaultConfig();
        plugin.reloadConfig();

        File msgFile = new File(plugin.getDataFolder(), "messages.yml");
        if (!msgFile.exists()) {
            plugin.saveResource("messages.yml", false);
        }
        YamlConfiguration loaded = YamlConfiguration.loadConfiguration(msgFile);
        try (InputStream defStream = plugin.getResource("messages.yml")) {
            if (defStream != null) {
                YamlConfiguration defCfg = YamlConfiguration.loadConfiguration(
                    new InputStreamReader(defStream, StandardCharsets.UTF_8));
                loaded.setDefaults(defCfg);
            }
        } catch (Exception ignored) {
        }
        this.messages = loaded;
    }

    public double pricePerImageBlock() {
        return Math.max(0.0, plugin.getConfig().getDouble("economia.precio_por_bloque_imagen", 500.0));
    }

    public double pricePerGifBlock() {
        return Math.max(0.0, plugin.getConfig().getDouble("economia.precio_por_bloque_gif", 1200.0));
    }

    public double deleteRefundRate() {
        return Math.max(0.0, Math.min(1.0, plugin.getConfig().getDouble("economia.reembolso_al_eliminar_porcentaje", 0.50)));
    }

    public String currencySymbol() {
        return plugin.getConfig().getString("economia.simbolo_moneda", "S/");
    }

    public int maxFramesPerPlayer() {
        return Math.max(1, plugin.getConfig().getInt("limites.max_cuadros_por_jugador", 2));
    }

    public int maxImageWidth() {
        return Math.max(1, plugin.getConfig().getInt("limites.max_imagen_ancho", 6));
    }

    public int maxImageHeight() {
        return Math.max(1, plugin.getConfig().getInt("limites.max_imagen_alto", 4));
    }

    public int maxGifWidth() {
        return Math.max(1, plugin.getConfig().getInt("limites.max_gif_ancho", 4));
    }

    public int maxGifHeight() {
        return Math.max(1, plugin.getConfig().getInt("limites.max_gif_alto", 3));
    }

    public long maxFileBytes() {
        int mb = Math.max(1, plugin.getConfig().getInt("seguridad.peso_maximo_mb", 5));
        return mb * 1024L * 1024L;
    }

    public int maxSourceResolutionPx() {
        return Math.max(256, plugin.getConfig().getInt("seguridad.resolucion_maxima_px", 4096));
    }

    public int maxGifFps() {
        return Math.max(1, Math.min(20, plugin.getConfig().getInt("seguridad.fps_maximo_gif", 15)));
    }

    public int maxGifFrames() {
        return Math.max(2, plugin.getConfig().getInt("seguridad.max_gif_frames", 150));
    }

    public int connectTimeoutSeconds() {
        return Math.max(2, plugin.getConfig().getInt("seguridad.timeout_conexion_segundos", 5));
    }

    public int readTimeoutSeconds() {
        return Math.max(3, plugin.getConfig().getInt("seguridad.timeout_lectura_segundos", 12));
    }

    public boolean blockPrivateIps() {
        return plugin.getConfig().getBoolean("seguridad.bloquear_ips_privadas", true);
    }

    public boolean checkWorldGuard() {
        return plugin.getConfig().getBoolean("seguridad.verificar_worldguard", true);
    }

    public int renderRadiusBlocks() {
        return Math.max(8, plugin.getConfig().getInt("renderizado.radio_render_bloques", 24));
    }

    public boolean useDithering() {
        return plugin.getConfig().getBoolean("renderizado.usar_dithering", true);
    }

    public String formatMoney(double amount) {
        return MONEY_FMT.format(Math.round(amount * 100.0) / 100.0) + " " + currencySymbol();
    }

    public Component msg(String key, TagResolver... resolvers) {
        String prefix = messages.getString("prefijo", "<#EAB308><bold>Cuadros</bold> <#94A3B8>» <#CBD5E1>");
        String body = messages.getString(key, "<#F87171>Mensaje no definido: " + key);
        return MM.deserialize(prefix + body, resolvers)
            .decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE);
    }

    public Component raw(String key, TagResolver... resolvers) {
        String body = messages.getString(key, key);
        return MM.deserialize(body, resolvers)
            .decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE);
    }

    public static Component mm(String miniMessage) {
        return MM.deserialize(miniMessage).decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE);
    }

    public static TagResolver tag(String key, String value) {
        return Placeholder.unparsed(key, value == null ? "" : value);
    }
}
