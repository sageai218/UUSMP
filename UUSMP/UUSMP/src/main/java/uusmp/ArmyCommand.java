package uusmp;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** /null /clown /law (fixed army) and /army <id> (any army). */
public class ArmyCommand implements CommandExecutor, TabCompleter {
    private static final List<String> SUBS =
            List.of("summon", "dismiss", "attack", "follow", "stay", "formation", "potup", "give", "count", "help");

    private final UUSMP plugin;
    private final ArmyManager am;
    private final String fixed;

    public ArmyCommand(UUSMP plugin, ArmyManager am, String fixed) {
        this.plugin = plugin; this.am = am; this.fixed = fixed;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        if (!(sender instanceof Player p)) { sender.sendMessage("Players only."); return true; }
        if (!p.hasPermission("uusmp.use")) { p.sendMessage(ChatColor.RED + "No permission."); return true; }

        ArmyType type;
        String[] a;
        if (fixed != null) {
            type = am.types.get(fixed);
            a = args;
        } else {
            if (args.length == 0) {
                p.sendMessage(ChatColor.GOLD + "Armies: " + ChatColor.WHITE + String.join(", ", am.types.keySet())
                        + ChatColor.GRAY + "  |  /army <army> <summon|dismiss|attack|follow|stay|formation|potup|give|count>");
                return true;
            }
            if (args[0].equalsIgnoreCase("reload")) {
                plugin.reloadConfig(); am.reload();
                p.sendMessage(ChatColor.GREEN + "UUSMP config reloaded.");
                return true;
            }
            type = am.types.get(args[0].toLowerCase());
            a = Arrays.copyOfRange(args, 1, args.length);
        }
        if (type == null) { p.sendMessage(ChatColor.RED + "Unknown army."); return true; }
        String pre = type.color + "[" + type.display + "] " + ChatColor.GRAY;

        if (a.length == 0 || a[0].equalsIgnoreCase("help")) {
            p.sendMessage(pre + "summon [n] | dismiss | attack [player] | follow | stay | formation <shape> | potup | give | count");
            p.sendMessage(pre + "Shapes: " + String.join(", ", Formations.SHAPES));
            return true;
        }

        switch (a[0].toLowerCase()) {
            case "summon" -> {
                int n = plugin.getConfig().getInt("default-summon-amount", 10);
                if (a.length > 1) {
                    try { n = Integer.parseInt(a[1]); }
                    catch (NumberFormatException ex) { p.sendMessage(pre + "Amount must be a number."); return true; }
                }
                n = Math.max(1, Math.min(n, 100));
                int made = am.summon(p, type, n);
                p.sendMessage(pre + (made == 0 ? "Soldier limit reached." : "Summoned " + made + " soldiers."));
            }
            case "dismiss" -> p.sendMessage(pre + "Dismissed " + am.dismiss(p, type) + " soldiers.");
            case "follow" -> { am.follow(p, type); p.sendMessage(pre + "Following you."); }
            case "stay" -> { am.stay(p, type); p.sendMessage(pre + "Holding position."); }
            case "count" -> p.sendMessage(pre + am.soldiers(p, type).size() + " soldiers alive.");
            case "formation" -> {
                if (a.length < 2 || !Formations.SHAPES.contains(a[1].toLowerCase())) {
                    p.sendMessage(pre + "Shapes: " + String.join(", ", Formations.SHAPES));
                    return true;
                }
                if (am.soldiers(p, type).isEmpty()) { p.sendMessage(pre + "You have no soldiers."); return true; }
                am.formation(p, type, a[1].toLowerCase());
                p.sendMessage(pre + "Forming " + a[1].toLowerCase() + ".");
            }
            case "attack" -> {
                if (am.soldiers(p, type).isEmpty()) { p.sendMessage(pre + "You have no soldiers."); return true; }
                LivingEntity target;
                if (a.length > 1) {
                    target = Bukkit.getPlayer(a[1]);
                    if (target == null) { p.sendMessage(pre + "Player not found."); return true; }
                } else {
                    target = am.lookTarget(p);
                }
                if (target == null) { p.sendMessage(pre + "No target found. Look at something or name a player."); return true; }
                if (target.getUniqueId().equals(p.getUniqueId())) { p.sendMessage(pre + "Not you."); return true; }
                am.attack(p, type, target);
                p.sendMessage(pre + "Attacking " + (target.getCustomName() != null ? target.getCustomName() : target.getName()) + "!");
            }
            case "potup", "pot" -> {
                am.potUp(p, type);
                p.sendMessage(pre + "Potted up you and your soldiers.");
            }
            case "give" -> {
                if (am.soldiers(p, type).isEmpty()) { p.sendMessage(pre + "You have no soldiers to bring you anything."); return true; }
                p.sendMessage(pre + (am.gift(p, type) ? "Your soldiers hand you supplies." : "They're still gathering more. Wait a bit."));
            }
            default -> p.sendMessage(pre + "Unknown subcommand. Try /" + label + " help");
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command cmd, String label, String[] args) {
        List<String> out = new ArrayList<>();
        String[] a = args;
        if (fixed == null) {
            if (args.length == 1) { out.addAll(am.types.keySet()); out.add("reload"); return filter(out, args[0]); }
            a = Arrays.copyOfRange(args, 1, args.length);
        }
        if (a.length == 1) out.addAll(SUBS);
        else if (a.length == 2) {
            switch (a[0].toLowerCase()) {
                case "formation" -> out.addAll(Formations.SHAPES);
                case "attack" -> Bukkit.getOnlinePlayers().forEach(pl -> out.add(pl.getName()));
                case "summon" -> out.addAll(List.of("5", "10", "20"));
                default -> {}
            }
        }
        return filter(out, a[a.length - 1]);
    }

    private List<String> filter(List<String> l, String pre) {
        String p = pre.toLowerCase();
        return l.stream().filter(s -> s.toLowerCase().startsWith(p)).toList();
    }
}
