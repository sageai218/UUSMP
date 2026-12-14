package uusmp;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.block.Block;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** /forge - click a weapon to craft it from materials in your inventory. */
public class ForgeGUI implements CommandExecutor, Listener {
    private static class Holder implements InventoryHolder {
        @Override public Inventory getInventory() { return null; }
    }

    private static final int FIRST_SLOT = 10;

    @Override
    public boolean onCommand(CommandSender s, Command c, String label, String[] args) {
        if (!(s instanceof Player p)) { s.sendMessage("Players only."); return true; }
        if (!p.hasPermission("uusmp.use")) { p.sendMessage(ChatColor.RED + "No permission."); return true; }
        open(p);
        return true;
    }

    public void open(Player p) {
        Inventory inv = Bukkit.createInventory(new Holder(), 27, ChatColor.GOLD + "" + ChatColor.BOLD + "UU Forge");
        ItemStack pane = new ItemStack(Material.GRAY_STAINED_GLASS_PANE);
        ItemMeta pm = pane.getItemMeta();
        pm.setDisplayName(" ");
        pane.setItemMeta(pm);
        for (int i = 0; i < 27; i++) inv.setItem(i, pane);

        UUWeapon[] all = UUWeapon.values();
        for (int i = 0; i < all.length; i++) {
            UUWeapon w = all[i];
            ItemStack icon = w.create();
            ItemMeta m = icon.getItemMeta();
            List<String> lore = new ArrayList<>(m.getLore());
            lore.add("");
            lore.add(ChatColor.YELLOW + "Cost:");
            for (Map.Entry<Material, Integer> en : w.cost.entrySet()) {
                boolean has = p.getInventory().containsAtLeast(new ItemStack(en.getKey()), en.getValue());
                lore.add((has ? ChatColor.GREEN : ChatColor.RED) + " - " + en.getValue() + "x " + nice(en.getKey()));
            }
            lore.add("");
            lore.add(ChatColor.GOLD + "Click to forge");
            m.setLore(lore);
            icon.setItemMeta(m);
            inv.setItem(FIRST_SLOT + i, icon);
        }
        p.openInventory(inv);
    }

    private String nice(Material m) { return m.name().toLowerCase().replace('_', ' '); }

    @EventHandler
    public void onClick(InventoryClickEvent e) {
        if (!(e.getView().getTopInventory().getHolder() instanceof Holder)) return;
        e.setCancelled(true);
        if (!(e.getWhoClicked() instanceof Player p)) return;
        if (e.getClickedInventory() != e.getView().getTopInventory()) return;
        int idx = e.getSlot() - FIRST_SLOT;
        UUWeapon[] all = UUWeapon.values();
        if (idx < 0 || idx >= all.length) return;
        UUWeapon w = all[idx];

        for (Map.Entry<Material, Integer> en : w.cost.entrySet()) {
            if (!p.getInventory().containsAtLeast(new ItemStack(en.getKey()), en.getValue())) {
                p.sendMessage(ChatColor.RED + "Missing " + en.getValue() + "x " + nice(en.getKey()) + ".");
                p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 1f, 1f);
                return;
            }
        }
        for (Map.Entry<Material, Integer> en : w.cost.entrySet())
            p.getInventory().removeItem(new ItemStack(en.getKey(), en.getValue()));
        for (ItemStack left : p.getInventory().addItem(w.create()).values())
            p.getWorld().dropItemNaturally(p.getLocation(), left);
        p.playSound(p.getLocation(), Sound.BLOCK_ANVIL_USE, 1f, 1f);
        p.sendMessage(ChatColor.GREEN + "Forged " + w.display + ChatColor.GREEN + "!");
        open(p); // refresh cost colours
    }

    @EventHandler
    public void onDrag(InventoryDragEvent e) {
        if (e.getView().getTopInventory().getHolder() instanceof Holder) e.setCancelled(true);
    }

    /** Right-click any anvil inside the Underworld to use the Forge. */
    @EventHandler
    public void onInteract(PlayerInteractEvent e) {
        if (e.getAction() != Action.RIGHT_CLICK_BLOCK || e.getHand() != EquipmentSlot.HAND) return;
        Block b = e.getClickedBlock();
        if (b == null || !b.getWorld().getName().equals(WorldManager.UNDERWORLD)) return;
        Material m = b.getType();
        if (m != Material.ANVIL && m != Material.CHIPPED_ANVIL && m != Material.DAMAGED_ANVIL) return;
        e.setCancelled(true);
        if (e.getPlayer().hasPermission("uusmp.use")) open(e.getPlayer());
    }
}
