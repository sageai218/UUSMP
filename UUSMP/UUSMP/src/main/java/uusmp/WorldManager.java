package uusmp;

import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Creates the Underworld + Farlands worlds and handles /underworld and /farlands (run again to go back). */
public class WorldManager implements CommandExecutor {
    public static final String UNDERWORLD = "uu_underworld";
    public static final String FARLANDS = "uu_farlands";

    private final UUSMP plugin;
    private final Map<String, Location> back = new HashMap<>();

    public WorldManager(UUSMP plugin) {
        this.plugin = plugin;
        Bukkit.getScheduler().runTask(plugin, this::loadWorlds); // after the server finishes loading
    }

    private void loadWorlds() {
        if (Bukkit.getWorld(UNDERWORLD) == null)
            Bukkit.createWorld(new WorldCreator(UNDERWORLD).environment(World.Environment.NETHER));
        if (Bukkit.getWorld(FARLANDS) == null) {
            World w = Bukkit.createWorld(new WorldCreator(FARLANDS)
                    .environment(World.Environment.NORMAL).generator(new FarlandsGenerator()));
            if (w != null) w.setSpawnLocation(0, w.getHighestBlockYAt(0, 0) + 1, 0);
        }
        plugin.getLogger().info("Underworld and Farlands worlds ready.");
    }

    @Override
    public boolean onCommand(CommandSender s, Command cmd, String label, String[] args) {
        if (!(s instanceof Player p)) { s.sendMessage("Players only."); return true; }
        if (!p.hasPermission("uusmp.use")) { p.sendMessage(ChatColor.RED + "No permission."); return true; }
        boolean under = cmd.getName().equalsIgnoreCase("underworld");
        World w = Bukkit.getWorld(under ? UNDERWORLD : FARLANDS);
        if (w == null) { p.sendMessage(ChatColor.RED + "That world isn't loaded yet."); return true; }
        String key = p.getUniqueId() + (under ? ":u" : ":f");

        if (p.getWorld().equals(w)) { // already there -> go back
            Location b = back.remove(key);
            if (b == null) b = Bukkit.getWorlds().get(0).getSpawnLocation();
            p.teleport(b);
            p.sendMessage(ChatColor.GRAY + "You return to the surface.");
            return true;
        }
        back.put(key, p.getLocation());
        p.teleport(safe(w, 0, 0));
        if (under) {
            p.sendMessage(ChatColor.DARK_RED + "You descend into the Underworld...");
            p.addPotionEffect(new PotionEffect(PotionEffectType.DARKNESS, 100, 0));
            p.playSound(p.getLocation(), Sound.AMBIENT_SOUL_SAND_VALLEY_MOOD, 1f, 0.6f);
        } else {
            p.sendMessage(ChatColor.LIGHT_PURPLE + "Welcome to the Farlands. The further you walk from 0,0, the more broken it gets.");
        }
        return true;
    }

    private Location safe(World w, int x, int z) {
        w.loadChunk(x >> 4, z >> 4, true);
        if (w.getEnvironment() != World.Environment.NETHER)
            return new Location(w, x + 0.5, w.getHighestBlockYAt(x, z) + 1, z + 0.5);
        for (int y = 120; y > 32; y--) {
            Block b = w.getBlockAt(x, y, z), up1 = w.getBlockAt(x, y + 1, z), up2 = w.getBlockAt(x, y + 2, z);
            if (b.getType().isSolid() && up1.isPassable() && up2.isPassable() && !up1.isLiquid() && !up2.isLiquid())
                return new Location(w, x + 0.5, y + 1, z + 0.5);
        }
        // nothing safe: build a small obsidian platform
        for (int dx = -1; dx <= 1; dx++)
            for (int dz = -1; dz <= 1; dz++) {
                w.getBlockAt(x + dx, 70, z + dz).setType(Material.OBSIDIAN);
                for (int dy = 1; dy <= 3; dy++) w.getBlockAt(x + dx, 70 + dy, z + dz).setType(Material.AIR);
            }
        return new Location(w, x + 0.5, 71, z + 0.5);
    }
}
