package com.elfr8d.chichatuminecraft.economy;

import com.elfr8d.chichatuminecraft.ChichaTuMinecraftCore;
import com.elfr8d.chichatuminecraft.util.ItemUtil;
import com.elfr8d.chichatuminecraft.util.TextUtil;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;

/**
 * Interfaz y ejecución atómica de los 5 Encargos Diarios de Leñador ({@code /lenador}).
 * Los pagos en S/ no consumen el tope diario regular de tala; Nv.11 otorga +25% bonus.
 */
public final class WoodcutterCommissionManager implements CommandExecutor, Listener {

    private static final int[] ORDER_SLOTS = {10, 12, 14, 16, 31};
    private static final int SLOT_BACK = 49;
    private static final int SLOT_CLOSE = 53;

    private static final class Holder implements InventoryHolder {
        final String dayKey;
        final List<WoodcutterCommissionGenerator.WoodcutterCommission> orders;
        Inventory inv;

        Holder(String dayKey, List<WoodcutterCommissionGenerator.WoodcutterCommission> orders) {
            this.dayKey = dayKey;
            this.orders = orders;
        }

        @Override public Inventory getInventory() { return inv; }
    }

    private final ChichaTuMinecraftCore plugin;

    public WoodcutterCommissionManager(ChichaTuMinecraftCore plugin) {
        this.plugin = plugin;
    }

    public void openGui(Player p) {
        if (p == null) return;
        int lvl = plugin.jobs() != null ? plugin.jobs().getJobLevel(p.getUniqueId(), JobManager.WOODCUTTER_JOB_ID) : 0;
        if (lvl <= 0) {
            p.sendMessage(TextUtil.msg("<#F87171>✖ Debes desbloquear el oficio <#4ADE80>Leñador <#F87171>en <#38BDF8>/jobs <#F87171>para entregar encargos."));
            return;
        }
        String dayKey = plugin.currentDayKey();
        List<WoodcutterCommissionGenerator.WoodcutterCommission> orders = WoodcutterCommissionGenerator.generateForDay(dayKey);
        Set<String> claimed = plugin.db().getClaimedWoodcutterCommissions(dayKey, p.getUniqueId());

        Holder holder = new Holder(dayKey, orders);
        Inventory inv = Bukkit.createInventory(holder, 54, TextUtil.mm("<#4ADE80>🪓 Encargos Diarios · Leñador"));
        holder.inv = inv;

        ItemStack filler = pane(Material.GRAY_STAINED_GLASS_PANE, " ");
        for (int i = 0; i < 54; i++) inv.setItem(i, filler);

        inv.setItem(4, icon(Material.OAK_LOG, "<#4ADE80><bold>Carpintería y Suministros</bold>", List.of(
            "<#CBD5E1>Tu nivel: <#FACC15>Nv." + lvl + "/" + JobManager.WOODCUTTER_MAX_LEVEL
                + (lvl >= JobManager.WOODCUTTER_MAX_LEVEL ? " <#4ADE80>(+25% Maestro Carpintero)" : ""),
            "<#CBD5E1>Completados hoy: <#38BDF8>" + claimed.size() + "/" + orders.size(),
            "<#94A3B8>Los encargos pagan S/ directos (sin tope diario)."
        )));

        for (int i = 0; i < orders.size() && i < ORDER_SLOTS.length; i++) {
            var c = orders.get(i);
            Material mat = Material.matchMaterial(c.materialName());
            if (mat == null) mat = Material.OAK_PLANKS;
            boolean done = claimed.contains(c.id());
            boolean locked = lvl < c.minLevel();
            int have = countVanilla(p, mat);
            double payout = WoodcutterCommissionGenerator.computePayoutSoles(c.baseSoles(), lvl);

            List<String> lore = new ArrayList<>();
            lore.add("<#CBD5E1>Entrega: <#F8FAFC>" + c.amount() + "× " + c.itemLabel());
            lore.add("<#CBD5E1>Tienes: " + (have >= c.amount() ? "<#4ADE80>" : "<#F87171>") + have + "/" + c.amount());
            lore.add("<#CBD5E1>Recompensa: <#4ADE80>" + TextUtil.formatSoles(payout)
                + " <#475569>· <#38BDF8>+" + (int) c.xpReward() + " XP");
            if (c.vip()) {
                lore.add("<#FACC15>★ Encargo VIP · Requiere Leñador Nv.11");
            } else if (c.minLevel() > 1) {
                lore.add("<#94A3B8>Req: Leñador Nv." + c.minLevel());
            }
            lore.add("");
            if (done) {
                lore.add("<#4ADE80>✔ Entregado hoy");
            } else if (locked) {
                lore.add("<#F87171>🔒 Requiere Leñador Nv." + c.minLevel());
            } else if (have >= c.amount()) {
                lore.add("<#4ADE80>▸ Clic para entregar y cobrar");
            } else {
                lore.add("<#FACC15>Faltan " + (c.amount() - have) + " unidad(es)");
            }
            String namePrefix = done ? "<#4ADE80>✔ " : (c.vip() ? "<#FACC15>★ " : "<#38BDF8>");
            inv.setItem(ORDER_SLOTS[i], icon(mat, namePrefix + c.title(), lore));
        }

        inv.setItem(SLOT_BACK, icon(Material.ARROW, "<#CBD5E1>← Volver a /jobs", List.of()));
        inv.setItem(SLOT_CLOSE, icon(Material.BARRIER, "<#F87171>Cerrar", List.of()));
        p.openInventory(inv);
    }

    @EventHandler
    public void onClick(InventoryClickEvent e) {
        if (!(e.getInventory().getHolder() instanceof Holder h)) return;
        e.setCancelled(true);
        if (!(e.getWhoClicked() instanceof Player p)) return;
        int raw = e.getRawSlot();
        if (raw == SLOT_CLOSE) {
            p.closeInventory();
            return;
        }
        if (raw == SLOT_BACK) {
            if (plugin.gui() != null) plugin.gui().openJobs(p);
            return;
        }
        for (int i = 0; i < ORDER_SLOTS.length && i < h.orders.size(); i++) {
            if (raw == ORDER_SLOTS[i]) {
                deliverOrder(p, h.dayKey, h.orders.get(i));
                openGui(p);
                return;
            }
        }
    }

    private void deliverOrder(Player p, String dayKey, WoodcutterCommissionGenerator.WoodcutterCommission c) {
        int lvl = plugin.jobs() != null ? plugin.jobs().getJobLevel(p.getUniqueId(), JobManager.WOODCUTTER_JOB_ID) : 0;
        if (lvl < c.minLevel()) {
            p.sendMessage(TextUtil.msg("<#F87171>✖ Requiere <#4ADE80>Leñador Nv." + c.minLevel() + "<#F87171>."));
            p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, SoundCategory.PLAYERS, 0.8f, 0.9f);
            return;
        }
        Material mat = Material.matchMaterial(c.materialName());
        if (mat == null) return;
        if (plugin.db().getClaimedWoodcutterCommissions(dayKey, p.getUniqueId()).contains(c.id())) {
            p.sendMessage(TextUtil.msg("<#94A3B8>Ya completaste este encargo hoy."));
            return;
        }
        if (countVanilla(p, mat) < c.amount()) {
            p.sendMessage(TextUtil.msg("<#F87171>✖ Te faltan unidades de <#FACC15>" + c.itemLabel() + "<#F87171> (requiere " + c.amount() + " vanilla)."));
            p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, SoundCategory.PLAYERS, 0.8f, 0.9f);
            return;
        }

        double payout = WoodcutterCommissionGenerator.computePayoutSoles(c.baseSoles(), lvl);
        ItemStack[] backup = Arrays.stream(p.getInventory().getContents())
            .map(it -> it == null ? null : it.clone())
            .toArray(ItemStack[]::new);
        if (!consumeVanilla(p, mat, c.amount())) {
            p.getInventory().setContents(backup);
            return;
        }
        if (!plugin.db().tryRecordWoodcutterCommission(dayKey, p.getUniqueId(), c.id(), payout, c.xpReward())) {
            p.getInventory().setContents(backup);
            p.sendMessage(TextUtil.msg("<#94A3B8>Este encargo ya fue reclamado."));
            return;
        }

        plugin.eco().deposit(p, payout);
        if (plugin.jobs() != null) {
            plugin.jobs().grantDirectJobXpAndActions(p, JobManager.WOODCUTTER_JOB_ID, c.xpReward(), c.actionPoints());
        }
        p.playSound(p.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, SoundCategory.PLAYERS, 0.75f, 1.25f);
        p.sendMessage(TextUtil.msg("<#4ADE80>✔ ¡Encargo entregado: <#FACC15>" + c.title() + "<#4ADE80>! Recibiste <#4ADE80>"
            + TextUtil.formatSoles(payout) + " <#94A3B8>(+" + (int) c.xpReward() + " XP Leñador)."));
    }

    private static int countVanilla(Player p, Material mat) {
        int total = 0;
        for (ItemStack it : p.getInventory().getContents()) {
            if (it != null && it.getType() == mat && ItemUtil.getCustomId(it) == null) {
                total += it.getAmount();
            }
        }
        return total;
    }

    private static boolean consumeVanilla(Player p, Material mat, int amount) {
        int rem = amount;
        ItemStack[] contents = p.getInventory().getContents();
        for (int i = 0; i < contents.length && rem > 0; i++) {
            ItemStack it = contents[i];
            if (it != null && it.getType() == mat && ItemUtil.getCustomId(it) == null) {
                int take = Math.min(rem, it.getAmount());
                it.setAmount(it.getAmount() - take);
                if (it.getAmount() <= 0) contents[i] = null;
                rem -= take;
            }
        }
        p.getInventory().setContents(contents);
        return rem == 0;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player p)) {
            sender.sendMessage("Solo jugadores pueden usar /lenador.");
            return true;
        }
        openGui(p);
        return true;
    }

    private static ItemStack pane(Material m, String nameMm) {
        ItemStack it = new ItemStack(m);
        ItemMeta meta = it.getItemMeta();
        if (meta != null) {
            meta.displayName(TextUtil.mm("<!i>" + nameMm));
            it.setItemMeta(meta);
        }
        return it;
    }

    private static ItemStack icon(Material m, String nameMm, List<String> loreMm) {
        return ItemUtil.buildGuiIcon(null, m, nameMm, loreMm);
    }
}
