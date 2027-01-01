package com.elfr8d.chichatuminecraft.ui;

import com.elfr8d.chichatuminecraft.ChichaTuMinecraftCore;
import com.elfr8d.chichatuminecraft.combat.ConsumableListener;
import com.elfr8d.chichatuminecraft.util.TextUtil;
import kr.toxicity.hud.api.BetterHud;
import kr.toxicity.hud.api.BetterHudAPI;
import kr.toxicity.hud.api.listener.HudListener;
import kr.toxicity.hud.api.placeholder.HudPlaceholder;
import kr.toxicity.hud.api.player.HudPlayer;
import kr.toxicity.hud.api.popup.Popup;
import kr.toxicity.hud.api.update.UpdateEvent;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Locale;

/**
 * Integrates ChichaTuMinecraftCore with BetterHud 2.2.0 and PlaceholderAPI (Spec 06 §2):
 *   - Listeners: ctm_mana (0.0-1.0), ctm_soroche (0.0-1.0)
 *   - Placeholders: ctm_soles, ctm_rank, ctm_buffs_line, ctm_boss_banner_title/sub,
 *     ctm_in_rinconada, ctm_hud_card, ctm_coca_active, ctm_inca_active, ctm_ceviche_active, ctm_causa_active
 *   - Popup: ctm_boss_banner (6s top-center on Major Boss spawn)
 */
public class HudBridge {

    private static final DecimalFormat NUM_FMT = new DecimalFormat("#,##0", DecimalFormatSymbols.getInstance(Locale.US));

    protected final ChichaTuMinecraftCore plugin;
    private volatile String lastBossTitle = "";
    private volatile String lastBossSub = "";

    public HudBridge(ChichaTuMinecraftCore plugin) {
        this.plugin = plugin;
    }

    public void register() {
        // 1. Register PlaceholderAPI expansion (%ctm_soles%, %ctm_rank%, etc.)
        if (Bukkit.getPluginManager().isPluginEnabled("PlaceholderAPI")) {
            try {
                new CtmPlaceholderExpansion(plugin).register();
                plugin.getLogger().info("[HUD] PlaceholderAPI expansion 'ctm' registrada.");
            } catch (Throwable t) {
                plugin.getLogger().warning("No se pudo registrar PlaceholderAPI expansion: " + t.getMessage());
            }
        }

        // 2. Register BetterHud 2.2.0 native listeners & placeholders
        if (!Bukkit.getPluginManager().isPluginEnabled("BetterHud")) {
            plugin.getLogger().warning("[HUD] BetterHud no está activo; omitiendo registro de listeners.");
            return;
        }
        try {
            BetterHud api = BetterHudAPI.inst();
            if (api == null) return;

            var lm = api.getListenerManager();
            lm.addListener("ctm_mana", yaml -> ev -> (HudListener) hp -> plugin.mana().getManaRatio(hp.uuid()));
            lm.addListener("ctm_soroche", yaml -> ev -> (HudListener) hp -> plugin.soroche().getSorocheRatio(hp.uuid()));

            var pm = api.getPlaceholderManager();
            var strings = pm.getStringContainer();
            var bools = pm.getBooleanContainer();

            strings.addPlaceholder("ctm_soles", HudPlaceholder.of(
                HudPlaceholder.PlaceholderFunction.of(hp -> {
                    Player p = Bukkit.getPlayer(hp.uuid());
                    double bal = p != null ? plugin.eco().getBalance(p) : 0.0;
                    return "S/ " + NUM_FMT.format(Math.round(bal));
                })
            ));
            strings.addPlaceholder("ctm_rank", HudPlaceholder.of(
                HudPlaceholder.PlaceholderFunction.of(hp ->
                    plugin.ranks().getDisplayRank(plugin.db().getPlayerProfile(hp.uuid())))
            ));
            strings.addPlaceholder("ctm_buffs_line", HudPlaceholder.of(
                HudPlaceholder.PlaceholderFunction.of(this::formatActiveBuffsLine)
            ));
            strings.addPlaceholder("ctm_coca_time", HudPlaceholder.of(
                HudPlaceholder.PlaceholderFunction.of(hp -> formatShortBuff(hp.uuid(), ConsumableListener.BuffType.MATE_DE_COCA))
            ));
            strings.addPlaceholder("ctm_inca_time", HudPlaceholder.of(
                HudPlaceholder.PlaceholderFunction.of(hp -> formatShortBuff(hp.uuid(), ConsumableListener.BuffType.INCA_KOLA))
            ));
            strings.addPlaceholder("ctm_ceviche_time", HudPlaceholder.of(
                HudPlaceholder.PlaceholderFunction.of(hp -> formatShortBuff(hp.uuid(), ConsumableListener.BuffType.CEVICHE))
            ));
            strings.addPlaceholder("ctm_causa_time", HudPlaceholder.of(
                HudPlaceholder.PlaceholderFunction.of(hp -> formatShortBuff(hp.uuid(), ConsumableListener.BuffType.CAUSA_LIMENA))
            ));
            strings.addPlaceholder("ctm_boss_banner_title", HudPlaceholder.of(
                HudPlaceholder.PlaceholderFunction.of(hp -> lastBossTitle)
            ));
            strings.addPlaceholder("ctm_boss_banner_sub", HudPlaceholder.of(
                HudPlaceholder.PlaceholderFunction.of(hp -> lastBossSub)
            ));
            strings.addPlaceholder("ctm_mana_text", HudPlaceholder.of(
                HudPlaceholder.PlaceholderFunction.of(hp -> plugin.mana().formatCurrentAndMax(hp.uuid()))
            ));
            strings.addPlaceholder("ctm_active_spell", HudPlaceholder.of(
                HudPlaceholder.PlaceholderFunction.of(hp -> plugin.sorcery() != null ? plugin.sorcery().getHudActiveSpellName(hp.uuid()) : "")
            ));
            strings.addPlaceholder("ctm_spell_cost", HudPlaceholder.of(
                HudPlaceholder.PlaceholderFunction.of(hp -> plugin.sorcery() != null ? plugin.sorcery().getHudActiveSpellCost(hp.uuid()) : "")
            ));

            bools.addPlaceholder("ctm_in_rinconada", HudPlaceholder.of(
                HudPlaceholder.PlaceholderFunction.of(hp -> {
                    Player p = Bukkit.getPlayer(hp.uuid());
                    return p != null && plugin.isRinconada(p.getWorld());
                })
            ));
            bools.addPlaceholder("ctm_hud_card", HudPlaceholder.of(
                HudPlaceholder.PlaceholderFunction.of(hp ->
                    plugin.db().getPlayerProfile(hp.uuid()).hudCardEnabled())
            ));
            bools.addPlaceholder("ctm_coca_active", HudPlaceholder.of(
                HudPlaceholder.PlaceholderFunction.of(hp ->
                    plugin.consumables().hasActiveBuff(hp.uuid(), ConsumableListener.BuffType.MATE_DE_COCA))
            ));
            bools.addPlaceholder("ctm_inca_active", HudPlaceholder.of(
                HudPlaceholder.PlaceholderFunction.of(hp ->
                    plugin.consumables().hasActiveBuff(hp.uuid(), ConsumableListener.BuffType.INCA_KOLA))
            ));
            bools.addPlaceholder("ctm_ceviche_active", HudPlaceholder.of(
                HudPlaceholder.PlaceholderFunction.of(hp ->
                    plugin.consumables().hasActiveBuff(hp.uuid(), ConsumableListener.BuffType.CEVICHE))
            ));
            bools.addPlaceholder("ctm_causa_active", HudPlaceholder.of(
                HudPlaceholder.PlaceholderFunction.of(hp ->
                    plugin.consumables().hasActiveBuff(hp.uuid(), ConsumableListener.BuffType.CAUSA_LIMENA))
            ));
            bools.addPlaceholder("ctm_spell_loop_active", HudPlaceholder.of(
                HudPlaceholder.PlaceholderFunction.of(hp ->
                    plugin.sorcery() != null && plugin.sorcery().isLoopActive(hp.uuid()))
            ));

            plugin.getLogger().info("[HUD] BetterHud listeners (ctm_mana, ctm_soroche) y placeholders registrados.");
        } catch (Throwable t) {
            plugin.getLogger().warning("[HUD] Error registrando hooks en BetterHud: " + t.getMessage());
        }
    }

    private String formatShortBuff(java.util.UUID id, ConsumableListener.BuffType type) {
        long sec = plugin.consumables().getRemainingBuffSeconds(id, type);
        if (sec <= 0) return "";
        if (sec >= 60) {
            return (sec / 60) + "m";
        }
        return sec + "s";
    }

    private String formatActiveBuffsLine(HudPlayer hp) {
        StringBuilder sb = new StringBuilder();
        var id = hp.uuid();
        long mate = plugin.consumables().getRemainingBuffSeconds(id, ConsumableListener.BuffType.MATE_DE_COCA);
        long inca = plugin.consumables().getRemainingBuffSeconds(id, ConsumableListener.BuffType.INCA_KOLA);
        long cev = plugin.consumables().getRemainingBuffSeconds(id, ConsumableListener.BuffType.CEVICHE);
        long cau = plugin.consumables().getRemainingBuffSeconds(id, ConsumableListener.BuffType.CAUSA_LIMENA);
        if (mate > 0) sb.append("Coca ").append(TextUtil.formatDuration(mate)).append(" ");
        if (inca > 0) sb.append("Inca ").append(inca).append("s ");
        if (cev > 0) sb.append("Cev ").append(cev).append("s ");
        if (cau > 0) sb.append("Cau ").append(cau).append("s ");
        if (plugin.cucardas().isDeslechado(id)) {
            sb.append("♥Deslechado ");
        }
        return sb.toString().trim();
    }

    public void triggerBossBanner(String bossName, String locationLabel) {
        this.lastBossTitle = "⚡ " + bossName;
        this.lastBossSub = locationLabel;
        if (!Bukkit.getPluginManager().isPluginEnabled("BetterHud")) return;
        try {
            BetterHud api = BetterHudAPI.inst();
            if (api == null) return;
            Popup popup = api.getPopupManager().getPopup("ctm_boss_banner");
            if (popup == null) return;
            for (HudPlayer hp : api.getPlayerManager().getAllHudPlayer()) {
                popup.show(UpdateEvent.EMPTY, hp);
            }
        } catch (Throwable ignored) {
        }
    }
}
