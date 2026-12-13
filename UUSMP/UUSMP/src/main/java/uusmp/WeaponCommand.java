package uusmp;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;

public class WeaponCommand implements CommandExecutor, TabCompleter {
    @Override
    public boolean onCommand(CommandSender s, Command c, String label, String[] args) {
        if (!s.hasPermission("uusmp.use")) { s.sendMessage(ChatColor.RED + "No permission."); return true; }
        if (args.length == 0) {
            StringBuilder sb = new StringBuilder();
            for (UUWeapon w : UUWeapon.values()) sb.append(w.name().toLowerCase()).append(", ");
            s.sendMessage(ChatColor.GOLD + "/uuweapon <weapon> [player]  -  " + ChatColor.WHITE + sb);
            return true;
        }
        UUWeapon w;
        try { w = UUWeapon.valueOf(args[0].toUpperCase()); }
        catch (IllegalArgumentException e) { s.sendMessage(ChatColor.RED + "Unknown weapon."); return true; }
        Player target = args.length > 1 ? Bukkit.getPlayer(args[1]) : (s instanceof Player p ? p : null);
        if (target == null) { s.sendMessage(ChatColor.RED + "Player not found."); return true; }
        for (ItemStack left : target.getInventory().addItem(w.create()).values())
            target.getWorld().dropItemNaturally(target.getLocation(), left);
        s.sendMessage(ChatColor.GREEN + "Gave " + w.display + ChatColor.GREEN + " to " + target.getName() + ".");
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command c, String label, String[] args) {
        List<String> out = new ArrayList<>();
        if (args.length == 1) for (UUWeapon w : UUWeapon.values()) out.add(w.name().toLowerCase());
        else if (args.length == 2) Bukkit.getOnlinePlayers().forEach(p -> out.add(p.getName()));
        String pre = args[args.length - 1].toLowerCase();
        return out.stream().filter(x -> x.toLowerCase().startsWith(pre)).toList();
    }
}
