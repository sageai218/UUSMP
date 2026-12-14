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

/** Creates the Underworld (with its Forge) and the Farlands, and handles /underworld and /farlands. */
public class WorldManager implements CommandExecutor {
    // new names so worlds from the first plugin version (uu_underworld / uu_farlands) never clash
    public static final String UNDERWORLD = "underworld_uu";
    public static final String FARLANDS = "farlands_uu";

    private final UUSMP plugin;
    private final Map<String, Location> back = new HashMap<>();

    public WorldManager(UUSMP plugin) {
        this.plugin = plugin;
        Bukkit.getScheduler().runTask(plugin, this::loadWorlds);
    }

    private double farlandsStart() { return plugin.getConfig().getDouble("farlands.start-distance", 12550000); }

    private void loadWorlds() {
        if (Bukkit.getWorld(UNDERWORLD) == null) {
            World w = Bukkit.createWorld(new WorldCreator(UNDERWORLD)
                    .environment(World.Environment.NETHER).generator(new UnderworldGenerator()));
            if (w != null) {
                w.setSpawnLocation(0, UnderworldGenerator.FLOOR + 1, 9);
                if (w.getBlockAt(0, UnderworldGenerator.FLOOR + 1, 6).getType() != Material.ANVIL) buildForge(w);
            }
        }
        if (Bukkit.getWorld(FARLANDS) == null) {
            World w = Bukkit.createWorld(new WorldCreator(FARLANDS)
                    .environment(World.Environment.NORMAL).generator(new FarlandsGenerator(farlandsStart())));
            if (w != null) w.setSpawnLocation(0, w.getHighestBlockYAt(0, 0) + 1, 0);
        }
        plugin.getLogger().info("Underworld and Farlands worlds ready.");
    }

    /** The Forge: a lava-lit blackstone hall at the centre of the Underworld. Right-click the anvil to forge. */
    private void buildForge(World w) {
        final int g = UnderworldGenerator.FLOOR;
        Builder b = new Builder(plugin, w);
        Material PB = Material.POLISHED_BLACKSTONE_BRICKS;
        b.fill(-15, g + 1, -15, 15, g + 18, 15, Material.AIR);
        b.fill(-12, g, -12, 12, g, 12, PB);
        for (int x = -12; x <= 12; x++)
            for (int z = -12; z <= 12; z++)
                if (((x + z) & 1) == 0) b.set(x, g, z, Material.POLISHED_BLACKSTONE);
        b.fill(-3, g - 1, -3, 3, g, 3, Material.LAVA);                    // central lava forge pit
        b.fill(-4, g, -4, 4, g, -4, PB); b.fill(-4, g, 4, 4, g, 4, PB);
        b.fill(-4, g, -4, -4, g, 4, PB); b.fill(4, g, -4, 4, g, 4, PB);
        b.fill(-4, g + 1, -4, 4, g + 1, -4, Material.IRON_BARS); b.fill(-4, g + 1, 4, 4, g + 1, 4, Material.IRON_BARS);
        b.fill(-4, g + 1, -4, -4, g + 1, 4, Material.IRON_BARS); b.fill(4, g + 1, -4, 4, g + 1, 4, Material.IRON_BARS);
        int[][] pil = {{-11, -11}, {10, -11}, {-11, 10}, {10, 10}};
        for (int[] c : pil) {
            b.fill(c[0], g + 1, c[1], c[0] + 1, g + 12, c[1] + 1, PB);
            b.set(c[0], g + 13, c[1], Material.SOUL_LANTERN);
        }
        b.fill(-12, g + 1, -12, 12, g + 9, -12, Material.BLACKSTONE);      // back wall of furnaces
        for (int x = -9; x <= 9; x += 3) {
            b.set(x, g + 1, -11, Material.BLAST_FURNACE);
            b.set(x, g + 4, -11, Material.SHROOMLIGHT);
        }
        b.set(0, g + 1, 6, Material.ANVIL);                                // THE forge anvil
        b.set(-2, g + 1, 6, Material.SMITHING_TABLE);
        b.set(2, g + 1, 6, Material.SMITHING_TABLE);
        b.set(-4, g + 1, 6, Material.GRINDSTONE);
        b.set(4, g + 1, 6, Material.GRINDSTONE);
        b.set(-6, g + 1, 6, Material.BLAST_FURNACE);
        b.set(6, g + 1, 6, Material.BLAST_FURNACE);
        b.set(-8, g + 1, 6, Material.LAVA_CAULDRON);
        b.set(8, g + 1, 6, Material.LAVA_CAULDRON);
        for (int[] p : new int[][]{{-8, 0}, {8, 0}, {0, 10}, {-8, 10}, {8, 10}, {-8, -8}, {8, -8}})
            b.set(p[0], g, p[1], Material.SHROOMLIGHT);
        b.run(() -> plugin.getLogger().info("Underworld forge built."));
    }

    @Override
    public boolean onCommand(CommandSender s, Command cmd, String label, String[] args) {
        if (!(s instanceof Player p)) { s.sendMessage("Players only."); return true; }
        if (!p.hasPermission("uusmp.use")) { p.sendMessage(ChatColor.RED + "No permission."); return true; }
        boolean under = cmd.getName().equalsIgnoreCase("underworld");
        World w = Bukkit.getWorld(under ? UNDERWORLD : FARLANDS);
        if (w == null) { p.sendMessage(ChatColor.RED + "That world isn't loaded yet."); return true; }
        String key = p.getUniqueId() + (under ? ":u" : ":f");

        if (p.getWorld().equals(w)) {
            Location b = back.remove(key);
            if (b == null) b = Bukkit.getWorlds().get(0).getSpawnLocation();
            p.teleport(b);
            p.sendMessage(ChatColor.GRAY + "You return to the surface.");
            return true;
        }
        back.put(key, p.getLocation());
        if (under) {
            Location spawn = new Location(w, 0.5, UnderworldGenerator.FLOOR + 1, 9.5, 180f, 0f);
            w.loadChunk(0, 0, true);
            p.teleport(spawn);
            p.addPotionEffect(new PotionEffect(PotionEffectType.DARKNESS, 100, 0));
            p.sendMessage(ChatColor.DARK_RED + "You descend into the Underworld. The Forge's anvil is just ahead.");
        } else {
            int x = (int) farlandsStart() - 30;
            w.loadChunk(x >> 4, 0, true);
            p.teleport(new Location(w, x + 0.5, w.getHighestBlockYAt(x, 0) + 1, 0.5, -90f, 0f));
            p.sendMessage(ChatColor.LIGHT_PURPLE + "You stand 30 blocks before the Farlands (X " + (int) farlandsStart()
                    + "). Walk east (+X) to enter them.");
        }
        return true;
    }
}
