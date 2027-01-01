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
import java.util.Locale;
import java.util.Set;

/**
 * Interfaz y ejecución atómica del Trueque Diario y Encargos de Minerales del Minero ({@code /minero}).
 */
public final class MinerTradeManager implements CommandExecutor, Listener {

    private static final int[] TRADE_SLOTS = {10, 12, 14, 29, 33};
    private static final int SLOT_BACK = 49;
    private static final int SLOT_CLOSE = 53;

    private static final class Holder implements InventoryHolder {
        final String dayKey;
        final List<MinerTradeGenerator.MinerTrade> trades;
        Inventory inv;

        Holder(String dayKey, List<MinerTradeGenerator.MinerTrade> trades) {
            this.dayKey = dayKey;
            this.trades = trades;
        }

        @Override public Inventory getInventory() { return inv; }
    }

    private final ChichaTuMinecraftCore plugin;

    public MinerTradeManager(ChichaTuMinecraftCore plugin) {
        this.plugin = plugin;
    }

    public void openGui(Player p) {
        if (p == null) return;
        int lvl = plugin.jobs() != null ? plugin.jobs().getJobLevel(p.getUniqueId(), JobManager.MINER_JOB_ID) : 0;
        if (lvl <= 0) {
            p.sendMessage(TextUtil.msg("<#F87171>✖ Debes desbloquear el oficio <#38BDF8>Minero <#F87171>en <#38BDF8>/jobs <#F87171>para acceder al Trueque Diario."));
            return;
        }
        String dayKey = plugin.currentDayKey();
        List<MinerTradeGenerator.MinerTrade> trades = MinerTradeGenerator.generateForDay(dayKey);
        Set<String> claimed = plugin.db().getClaimedMinerTrades(dayKey, p.getUniqueId());

        Holder holder = new Holder(dayKey, trades);
        Inventory inv = Bukkit.createInventory(holder, 54, TextUtil.mm("<#38BDF8>⛏ Trueque Diario · Minero"));
        holder.inv = inv;

        ItemStack filler = pane(Material.GRAY_STAINED_GLASS_PANE, " ");
        for (int i = 0; i < 54; i++) inv.setItem(i, filler);

        inv.setItem(4, icon(Material.DIAMOND_PICKAXE, "<#38BDF8><bold>Mercado de Trueque Minero</bold>", List.of(
            "<#CBD5E1>Tu nivel: <#FACC15>Nv." + lvl + "/" + JobManager.MINER_MAX_LEVEL
                + (lvl >= JobManager.MINER_MAX_LEVEL ? " <#E879F9>(Maestro Prospectador)" : ""),
            "<#CBD5E1>Completados hoy: <#38BDF8>" + claimed.size() + "/" + trades.size(),
            "<#94A3B8>1 uso diario por oferta · Reinicio 00:00 PET"
        )));

        for (int i = 0; i < trades.size() && i < TRADE_SLOTS.length; i++) {
            var t = trades.get(i);
            boolean done = claimed.contains(t.id());
            boolean locked = lvl < t.minLevel();
            boolean hasAll = hasAllInputs(p, t.inputs());

            List<String> lore = new ArrayList<>();
            lore.add("<#94A3B8>Entrega:");
            for (var in : t.inputs()) {
                int have = countItem(p, in.itemId());
                lore.add("  " + (have >= in.amount() ? "<#4ADE80>" : "<#F87171>") + have + "/" + in.amount() + " <#CBD5E1>" + in.label());
            }
            lore.add("<#94A3B8>Recibes:");
            if (t.outputItem() != null) {
                lore.add("  <#FACC15>" + t.outputItem().amount() + "× " + t.outputItem().label());
            }
            if (t.solesReward() > 0.0) {
                lore.add("  <#4ADE80>" + TextUtil.formatSoles(t.solesReward()));
            }
            lore.add("  <#38BDF8>+" + (int) t.xpReward() + " XP Minero");
            if (t.vip()) {
                lore.add("<#E879F9>★ Trueque VIP de Iridio · Minero Nv.11");
            } else if (t.minLevel() > 1) {
                lore.add("<#94A3B8>Req: Minero Nv." + t.minLevel());
            }
            lore.add("");
            if (done) {
                lore.add("<#4ADE80>✔ Intercambiado hoy");
            } else if (locked) {
                lore.add("<#F87171>🔒 Requiere Minero Nv." + t.minLevel());
            } else if (hasAll) {
                lore.add("<#4ADE80>▸ Clic para intercambiar");
            } else {
                lore.add("<#FACC15>Faltan minerales requeridos");
            }

            String customIcon = t.outputItem() != null && t.outputItem().itemId().startsWith("ctm:") ? t.outputItem().itemId() : null;
            Material fallbackMat = t.vip() ? Material.AMETHYST_SHARD : (t.outputItem() != null ? Material.RAW_IRON : Material.GOLD_INGOT);
            String titlePrefix = done ? "<#4ADE80>✔ " : (t.vip() ? "<#E879F9>★ " : "<#38BDF8>");
            inv.setItem(TRADE_SLOTS[i], ItemUtil.buildGuiIcon(customIcon, fallbackMat, titlePrefix + t.title(), lore));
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
        for (int i = 0; i < TRADE_SLOTS.length && i < h.trades.size(); i++) {
            if (raw == TRADE_SLOTS[i]) {
                executeTrade(p, h.dayKey, h.trades.get(i));
                openGui(p);
                return;
            }
        }
    }

    private void executeTrade(Player p, String dayKey, MinerTradeGenerator.MinerTrade t) {
        int lvl = plugin.jobs() != null ? plugin.jobs().getJobLevel(p.getUniqueId(), JobManager.MINER_JOB_ID) : 0;
        if (lvl < t.minLevel()) {
            p.sendMessage(TextUtil.msg("<#F87171>✖ Requiere <#38BDF8>Minero Nv." + t.minLevel() + "<#F87171>."));
            p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, SoundCategory.PLAYERS, 0.8f, 0.9f);
            return;
        }
        if (plugin.db().getClaimedMinerTrades(dayKey, p.getUniqueId()).contains(t.id())) {
            p.sendMessage(TextUtil.msg("<#94A3B8>Ya realizaste este trueque/encargo hoy."));
            return;
        }
        if (!hasAllInputs(p, t.inputs())) {
            p.sendMessage(TextUtil.msg("<#F87171>✖ Te faltan minerales para completar este intercambio."));
            p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, SoundCategory.PLAYERS, 0.8f, 0.9f);
            return;
        }

        ItemStack[] backup = Arrays.stream(p.getInventory().getContents())
            .map(it -> it == null ? null : it.clone())
            .toArray(ItemStack[]::new);
        for (var in : t.inputs()) {
            if (!consumeItem(p, in.itemId(), in.amount())) {
                p.getInventory().setContents(backup);
                p.sendMessage(TextUtil.msg("<#F87171>✖ Error consumiendo minerales (rollback aplicado)."));
                return;
            }
        }
        if (!plugin.db().tryRecordMinerTrade(dayKey, p.getUniqueId(), t.id())) {
            p.getInventory().setContents(backup);
            p.sendMessage(TextUtil.msg("<#94A3B8>Este trueque ya fue utilizado hoy."));
            return;
        }

        if (t.outputItem() != null) {
            ItemStack reward = ItemUtil.buildItem(t.outputItem().itemId(), t.outputItem().amount());
            var leftover = p.getInventory().addItem(reward);
            for (ItemStack rem : leftover.values()) {
                plugin.db().addPendingReward(p.getUniqueId(), "miner_trade", t.outputItem().itemId(), rem.getAmount(), ItemUtil.serializeBase64(rem));
                p.sendMessage(TextUtil.msg("<#FACC15>ℹ Inventario lleno: enviado a <#38BDF8>/recompensas<#FACC15>."));
            }
        }
        if (t.solesReward() > 0.0) {
            plugin.eco().deposit(p, t.solesReward());
        }
        if (plugin.jobs() != null) {
            plugin.jobs().grantDirectJobXpAndActions(p, JobManager.MINER_JOB_ID, t.xpReward(), t.actionPoints());
        }
        p.playSound(p.getLocation(), Sound.BLOCK_ANVIL_USE, SoundCategory.PLAYERS, 0.8f, 1.3f);
        p.sendMessage(TextUtil.msg("<#4ADE80>⛏ ¡Intercambio completado: <#FACC15>" + t.title() + "<#4ADE80>!"));
    }

    private static boolean hasAllInputs(Player p, List<MinerTradeGenerator.TradeItem> inputs) {
        for (var in : inputs) {
            if (countItem(p, in.itemId()) < in.amount()) return false;
        }
        return true;
    }

    private static int countItem(Player p, String itemId) {
        int total = 0;
        boolean custom = itemId.startsWith("ctm:");
        for (ItemStack it : p.getInventory().getContents()) {
            if (matches(it, itemId, custom)) total += it.getAmount();
        }
        return total;
    }

    private static boolean consumeItem(Player p, String itemId, int amount) {
        int rem = amount;
        boolean custom = itemId.startsWith("ctm:");
        ItemStack[] contents = p.getInventory().getContents();
        for (int i = 0; i < contents.length && rem > 0; i++) {
            ItemStack it = contents[i];
            if (matches(it, itemId, custom)) {
                int take = Math.min(rem, it.getAmount());
                it.setAmount(it.getAmount() - take);
                if (it.getAmount() <= 0) contents[i] = null;
                rem -= take;
            }
        }
        p.getInventory().setContents(contents);
        return rem == 0;
    }

    private static boolean matches(ItemStack it, String itemId, boolean custom) {
        if (it == null || it.getType().isAir()) return false;
        String cid = ItemUtil.getCustomId(it);
        if (custom) {
            return itemId.equals(cid);
        }
        if (cid != null) return false;
        return itemId.equals("minecraft:" + it.getType().name().toLowerCase(Locale.ROOT));
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player p)) {
            sender.sendMessage("Solo jugadores pueden usar /minero.");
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
