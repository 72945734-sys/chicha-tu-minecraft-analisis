package com.elfr8d.chichatuminecraft.economy;

import com.elfr8d.chichatuminecraft.ChichaTuMinecraftCore;
import com.elfr8d.chichatuminecraft.db.DatabaseManager;
import com.elfr8d.chichatuminecraft.util.TextUtil;
import net.luckperms.api.LuckPerms;
import net.luckperms.api.LuckPermsProvider;
import net.luckperms.api.node.Node;
import net.luckperms.api.node.types.InheritanceNode;
import org.bukkit.Bukkit;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.entity.Player;

import java.util.List;

/**
 * Dual-branch cultural rank hierarchy (Andina <-> Virreinal, N1-N5) synced to LuckPerms + SQLite (GDD §4).
 */
public final class RankManager {

    public record RankTier(
        int level,
        String andinaName,
        String virreinalName,
        double costSoles,
        int homes,
        int marketOrders,
        int maxClaims,
        String requirementText,
        String benefitText
    ) {
        public String nameForBranch(String branch) {
            return "VIRREINAL".equalsIgnoreCase(branch) ? virreinalName : andinaName;
        }
    }

    public static final int CRAFTING_TABLE_MIN_RANK = RankAccessRules.CRAFTING_TABLE_MIN_RANK;

    public static final List<RankTier> TIERS = List.of(
        new RankTier(1, "Chasqui", "Hidalgo", 5000.0, 2, 3, 2,
            "Ninguno", "2 homes · 3 órdenes /mercado · 2 parcelas · 2 cuadros · /hat"),
        new RankTier(2, "Sinchi", "Conde", 15000.0, 3, 4, 3,
            "Minar 16 de Cobalto o Titanio", "3 homes · 4 órdenes /mercado · 3 parcelas · 3 cuadros · -10% Pase Minero · Mesa en Celular"),
        new RankTier(3, "Curaca", "Conquistador", 40000.0, 5, 5, 4,
            "Derrotar 1 Jefe (Mayor o Mini-Jefe)", "5 homes · 5 órdenes /mercado · 4 parcelas · 4 cuadros · Monturas · /workbench"),
        new RankTier(4, "Apu", "Duque", 100000.0, 7, 6, 5,
            "Derrotar a El Muki y El Tunche", "7 homes · 6 órdenes /mercado · 5 parcelas · 5 cuadros · /enderchest · +10 Maná"),
        new RankTier(5, "Inca", "Virrey", 250000.0, 10, 7, 6,
            "Derrotar a los 3 Jefes Mayores (incl. Amaru)", "10 homes · 7 órdenes /mercado · 6 parcelas · 6 cuadros · /tumba tp · Pase Minero gratis")
    );

    private final ChichaTuMinecraftCore plugin;

    public RankManager(ChichaTuMinecraftCore plugin) {
        this.plugin = plugin;
    }

    public List<RankTier> getTiers() {
        var eco = plugin.economyConfig();
        return TIERS.stream().map(t -> new RankTier(
            t.level(), t.andinaName(), t.virreinalName(),
            eco.rankCost(t.level()), t.homes(),
            MarketManager.maxOrdersForRank(t.level(), eco.marketBaseMaxOrders(), eco.marketExtraOrdersPerRank()),
            t.maxClaims(),
            t.requirementText(), t.benefitText()
        )).toList();
    }

    public RankTier getTier(int level) {
        int idx = Math.max(0, Math.min(TIERS.size() - 1, level - 1));
        return getTiers().get(idx);
    }

    public static boolean meetsRankLevel(int rankLevel, int requiredLevel) {
        return RankAccessRules.meetsRankLevel(rankLevel, requiredLevel);
    }

    public static boolean hasAtLeastRankLevel(int dbRankLevel, boolean hasRankPermission, int requiredLevel) {
        return RankAccessRules.hasAtLeastRankLevel(dbRankLevel, hasRankPermission, requiredLevel);
    }

    public static boolean hasCraftingTableUnlock(int rankLevel, boolean hasRankPermission) {
        return RankAccessRules.hasCraftingTableUnlock(rankLevel, hasRankPermission);
    }

    public boolean hasAtLeastRank(Player player, int requiredLevel) {
        if (player == null) return false;
        int dbLevel = plugin.db().getPlayerProfile(player.getUniqueId()).rankLevel();
        boolean hasPerm = false;
        for (int lvl = requiredLevel; lvl <= RankAccessRules.MAX_RANK_LEVEL; lvl++) {
            if (player.hasPermission(RankAccessRules.rankLevelPermissionNode(lvl))) {
                hasPerm = true;
                break;
            }
        }
        return RankAccessRules.hasAtLeastRankLevel(dbLevel, hasPerm, requiredLevel);
    }

    public boolean hasPortableWorkbenchAccess(Player player) {
        return hasAtLeastRank(player, CRAFTING_TABLE_MIN_RANK);
    }

    public RankAccessRules.CosmeticPurchaseCheck evaluateCosmeticPurchase(
        Player player,
        boolean alreadyOwned,
        int requiredRank,
        boolean requiresBossKill,
        int totalBossKills,
        double balanceSoles,
        double priceSoles
    ) {
        if (player == null) {
            return new RankAccessRules.CosmeticPurchaseCheck(false, RankAccessRules.CosmeticPurchaseDenial.RANK_TOO_LOW, requiredRank, 0.0);
        }
        boolean isAdmin = player.isOp() || player.hasPermission("ctm.admin");
        int dbLevel = plugin.db().getPlayerProfile(player.getUniqueId()).rankLevel();
        boolean hasPerm = false;
        if (requiredRank > 0) {
            for (int lvl = requiredRank; lvl <= RankAccessRules.MAX_RANK_LEVEL; lvl++) {
                if (player.hasPermission(RankAccessRules.rankLevelPermissionNode(lvl))) {
                    hasPerm = true;
                    break;
                }
            }
        }
        return RankAccessRules.evaluateCosmeticPurchase(
            alreadyOwned, dbLevel, hasPerm, requiredRank, requiresBossKill, totalBossKills, balanceSoles, priceSoles, isAdmin
        );
    }

    public String getRankRequirementLabel(int requiredLevel) {
        if (requiredLevel <= 0) return "N0 (Viajero)";
        RankTier tier = getTier(Math.min(requiredLevel, RankAccessRules.MAX_RANK_LEVEL));
        return "N" + tier.level() + " (" + tier.andinaName() + "/" + tier.virreinalName() + ")";
    }

    public String getDisplayRank(DatabaseManager.PlayerProfile profile) {
        if (profile.rankLevel() <= 0) {
            return "Viajero";
        }
        return getTier(Math.min(profile.rankLevel(), 5)).nameForBranch(profile.rankBranch());
    }

    public double getMiningPassPrice(DatabaseManager.PlayerProfile profile) {
        var eco = plugin.economyConfig();
        double base = eco.rinconadaMiningPass();
        if (profile.rankLevel() >= 5) return 0.0;
        if (profile.rankLevel() >= 2) return Math.round(base * (1.0 - eco.miningPassDiscountR2()));
        return base;
    }

    public String checkRequirementError(DatabaseManager.PlayerProfile profile, int targetLevel) {
        return switch (targetLevel) {
            case 1 -> null;
            case 2 -> profile.cobaltTitaniumMined() >= 16 ? null
                : "Falta minar Cobalto/Titanio (" + profile.cobaltTitaniumMined() + "/16)";
            case 3 -> (profile.mukiKills() + profile.tuncheKills() + profile.amaruKills() + profile.miniBossKills()) >= 1 ? null
                : "Debes derrotar al menos 1 Jefe (Mayor o Mini-Jefe)";
            case 4 -> (profile.mukiKills() >= 1 && profile.tuncheKills() >= 1) ? null
                : "Requiere derrotar a El Muki (" + profile.mukiKills() + ") y El Tunche (" + profile.tuncheKills() + ")";
            case 5 -> (profile.mukiKills() >= 1 && profile.tuncheKills() >= 1 && profile.amaruKills() >= 1) ? null
                : "Requiere derrotar a los 3 Jefes Mayores (Muki/Tunche/Amaru)";
            default -> "Rango inválido";
        };
    }

    public void toggleBranch(Player p) {
        var profile = plugin.db().getPlayerProfile(p.getUniqueId());
        String next = "VIRREINAL".equalsIgnoreCase(profile.rankBranch()) ? "ANDINA" : "VIRREINAL";
        plugin.db().updatePlayerColumn(p.getUniqueId(), "rank_branch", next);
        syncLuckPerms(p, profile.rankLevel(), next);
        p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, 0.8f, 1.15f);
        p.sendMessage(TextUtil.msg("Rama cultural cambiada a <#FACC15>" + next + " <#CBD5E1>("
            + getDisplayRank(plugin.db().getPlayerProfile(p.getUniqueId())) + ")."));
    }

    public boolean promoteNextRank(Player p) {
        var profile = plugin.db().getPlayerProfile(p.getUniqueId());
        int nextLvl = profile.rankLevel() + 1;
        if (nextLvl > 5) {
            p.sendMessage(TextUtil.msg("<#FACC15>Ya posees el rango máximo del servidor."));
            return false;
        }
        RankTier tier = getTier(nextLvl);
        String reqErr = checkRequirementError(profile, nextLvl);
        if (reqErr != null) {
            p.sendMessage(TextUtil.msg("<#F87171>Requisito pendiente: " + reqErr));
            p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.8f, 1.0f);
            return false;
        }
        if (!plugin.eco().has(p, tier.costSoles())) {
            double missing = tier.costSoles() - plugin.eco().getBalance(p);
            p.sendMessage(TextUtil.msg("<#F87171>Te faltan <#FACC15>" + TextUtil.formatSoles(missing) + " <#F87171>— Usa <#FACC15>/jobs<#F87171>."));
            p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.8f, 1.0f);
            return false;
        }
        if (!plugin.eco().withdraw(p, tier.costSoles())) {
            return false;
        }

        plugin.db().updatePlayerColumn(p.getUniqueId(), "rank_level", nextLvl);
        plugin.mana().setRankLevel(p.getUniqueId(), nextLvl);
        syncLuckPerms(p, nextLvl, profile.rankBranch());

        String title = tier.nameForBranch(profile.rankBranch());
        p.playSound(p.getLocation(), "ctm:event.rank_up", SoundCategory.PLAYERS, 1.0f, 1.0f);
        p.getWorld().spawnParticle(Particle.TOTEM_OF_UNDYING, p.getLocation().add(0, 1.2, 0), 30, 0.6, 0.8, 0.6, 0.15);
        Bukkit.broadcast(TextUtil.msg("<#FACC15>👑 " + p.getName() + " <#CBD5E1>ha ascendido al rango <#4ADE80><bold>" + title + "</bold> <#94A3B8>(N" + nextLvl + ")!"));
        return true;
    }

    private void syncLuckPerms(Player p, int rankLevel, String branch) {
        if (!Bukkit.getPluginManager().isPluginEnabled("LuckPerms")) return;
        try {
            RankTier tier = rankLevel <= 0 ? null : getTier(Math.min(rankLevel, 5));
            LuckPermsHook.sync(p.getUniqueId(), rankLevel, branch, tier);
        } catch (Throwable ignored) {
        }
    }

    /** Isolated nested class so RankManager can load safely when LuckPerms (softdepend) is absent. */
    private static final class LuckPermsHook {
        static void sync(java.util.UUID uuid, int rankLevel, String branch, RankTier tier) {
            LuckPerms lp = LuckPermsProvider.get();
            lp.getUserManager().modifyUser(uuid, user -> {
                user.data().clear(n -> n.getKey().startsWith("ctm.rank.")
                    || n.getKey().startsWith("essentials.sethome.multiple.")
                    || n.getKey().startsWith("customframes.limit.")
                    || n.getKey().equals("ctm.grave.tp"));

                if (rankLevel <= 0 || tier == null) return;
                String group = tier.nameForBranch(branch).toLowerCase();

                user.data().add(Node.builder("ctm.rank.level." + rankLevel).value(true).build());
                user.data().add(Node.builder("ctm.rank.branch." + branch.toLowerCase()).value(true).build());
                user.data().add(Node.builder("essentials.sethome.multiple").value(true).build());
                user.data().add(Node.builder("essentials.sethome.multiple.n" + rankLevel).value(true).build());
                user.data().add(Node.builder("customframes.limit." + (rankLevel + 1)).value(true).build());
                if (rankLevel >= 1) user.data().add(Node.builder("essentials.hat").value(true).build());
                if (rankLevel >= 3) user.data().add(Node.builder("essentials.workbench").value(true).build());
                if (rankLevel >= 4) user.data().add(Node.builder("essentials.enderchest").value(true).build());
                if (rankLevel >= 5) user.data().add(Node.builder("ctm.grave.tp").value(true).build());

                if (lp.getGroupManager().getGroup(group) != null) {
                    user.data().add(InheritanceNode.builder(group).build());
                }
            });
        }
    }
}
