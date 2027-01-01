package com.elfr8d.chichatuminecraft.ui;

import com.elfr8d.chichatuminecraft.ChichaTuMinecraftCore;
import com.elfr8d.chichatuminecraft.util.TextUtil;
import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import org.bukkit.OfflinePlayer;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * PlaceholderAPI expansion (%ctm_soles%, %ctm_rank%, %ctm_mana%, %ctm_soroche%, %ctm_cucardas_coords%).
 */
public final class CtmPlaceholderExpansion extends PlaceholderExpansion {

    private final ChichaTuMinecraftCore plugin;

    public CtmPlaceholderExpansion(ChichaTuMinecraftCore plugin) {
        this.plugin = plugin;
    }

    @Override
    public @NotNull String getIdentifier() {
        return "ctm";
    }

    @Override
    public @NotNull String getAuthor() {
        return "elfr8d";
    }

    @Override
    public @NotNull String getVersion() {
        return plugin.getPluginMeta().getVersion();
    }

    @Override
    public boolean persist() {
        return true;
    }

    @Override
    public @Nullable String onRequest(OfflinePlayer player, @NotNull String params) {
        if (player == null) return "";
        return switch (params.toLowerCase()) {
            case "soles" -> "S/ " + Math.round(plugin.eco().getBalance(player));
            case "soles_fmt" -> TextUtil.formatSoles(plugin.eco().getBalance(player));
            case "rank" -> plugin.ranks().getDisplayRank(plugin.db().getPlayerProfile(player.getUniqueId()));
            case "mana" -> String.valueOf(Math.round(plugin.mana().getMana(player.getUniqueId())));
            case "max_mana" -> String.valueOf(Math.round(plugin.mana().getMaxMana(player.getUniqueId())));
            case "soroche" -> String.valueOf(Math.round(plugin.soroche().getSorochePercent(player.getUniqueId())));
            case "choro_activo" -> (plugin.clandestine() != null && plugin.clandestine().isChoroActive(player.getUniqueId())) ? "Sí" : "No";
            case "asesino_activo" -> (plugin.clandestine() != null && plugin.clandestine().isAssassinActive(player.getUniqueId())) ? "Sí" : "No";
            case "choros_online" -> String.valueOf(plugin.clandestine() != null ? plugin.clandestine().getActiveChoroCount() : 0);
            case "asesinos_online" -> String.valueOf(plugin.clandestine() != null ? plugin.clandestine().getActiveAssassinCount() : 0);
            case "herrero_nivel", "blacksmith_level" -> String.valueOf(plugin.jobs().getJobLevel(player.getUniqueId(), com.elfr8d.chichatuminecraft.economy.JobManager.BLACKSMITH_JOB_ID));
            case "hechicero_nivel", "sorcerer_level" -> String.valueOf(plugin.jobs().getJobLevel(player.getUniqueId(), com.elfr8d.chichatuminecraft.economy.JobManager.SORCERER_JOB_ID));
            case "mana_text" -> plugin.mana().formatCurrentAndMax(player.getUniqueId());
            case "active_spell" -> plugin.sorcery() != null ? plugin.sorcery().getHudActiveSpellName(player.getUniqueId()) : "";
            case "spell_cost" -> plugin.sorcery() != null ? plugin.sorcery().getHudActiveSpellCost(player.getUniqueId()) : "";
            case "spell_loop" -> (plugin.sorcery() != null && plugin.sorcery().isLoopActive(player.getUniqueId())) ? "Sí" : "No";
            default -> null;
        };
    }
}
