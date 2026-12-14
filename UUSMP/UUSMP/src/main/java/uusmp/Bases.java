package uusmp;

import org.bukkit.*;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * /uubase build <null|clown|law> [here]   - builds the base (Null: The End, Clown: Overworld, Law: Nether)
 * /uubase tp <army>                        - teleport to a built base
 * /uubase bots <army>                      - respawn the named bots living in the base
 */
public class Bases implements CommandExecutor, TabCompleter {
    private static final List<String> IDS = List.of("null", "clown", "law");

    private final UUSMP plugin;
    private final ArmyManager am;
    private final File file;
    private final YamlConfiguration data;
    private boolean busy = false;

    public Bases(UUSMP plugin, ArmyManager am) {
        this.plugin = plugin;
        this.am = am;
        this.file = new File(plugin.getDataFolder(), "bases.yml");
        this.data = YamlConfiguration.loadConfiguration(file);
    }

    @Override
    public boolean onCommand(CommandSender s, Command cmd, String label, String[] args) {
        if (!(s instanceof Player p)) { s.sendMessage("Players only."); return true; }
        if (args.length < 2 || !IDS.contains(args[1].toLowerCase())) {
            p.sendMessage(ChatColor.GOLD + "/uubase build <null|clown|law> [here]  |  /uubase tp <army>  |  /uubase bots <army>");
            return true;
        }
        String id = args[1].toLowerCase();
        switch (args[0].toLowerCase()) {
            case "build" -> {
                if (!p.hasPermission("uusmp.admin")) { p.sendMessage(ChatColor.RED + "No permission."); return true; }
                build(p, id, args.length > 2 && args[2].equalsIgnoreCase("here"));
            }
            case "tp" -> {
                if (!p.hasPermission("uusmp.use")) { p.sendMessage(ChatColor.RED + "No permission."); return true; }
                World w = data.getString(id + ".world") == null ? null : Bukkit.getWorld(data.getString(id + ".world"));
                if (w == null) { p.sendMessage(ChatColor.RED + "That base hasn't been built yet. /uubase build " + id); return true; }
                p.teleport(new Location(w, data.getInt(id + ".x") + 0.5, data.getInt(id + ".y") + 1, data.getInt(id + ".z") + 0.5));
                p.sendMessage(ChatColor.GRAY + "Welcome to the " + id + " base.");
            }
            case "bots" -> {
                if (!p.hasPermission("uusmp.admin")) { p.sendMessage(ChatColor.RED + "No permission."); return true; }
                World w = data.getString(id + ".world") == null ? null : Bukkit.getWorld(data.getString(id + ".world"));
                if (w == null) { p.sendMessage(ChatColor.RED + "Build the base first."); return true; }
                spawnBots(id, w, data.getInt(id + ".x"), data.getInt(id + ".y"), data.getInt(id + ".z"));
                p.sendMessage(ChatColor.GREEN + "Base bots spawned.");
            }
            default -> p.sendMessage(ChatColor.RED + "Unknown subcommand.");
        }
        return true;
    }

    private World homeWorld(String id) {
        String dim = plugin.getConfig().getString("bases." + id + ".dimension", "NORMAL");
        World.Environment env;
        try { env = World.Environment.valueOf(dim.toUpperCase()); } catch (IllegalArgumentException e) { env = World.Environment.NORMAL; }
        for (World w : Bukkit.getWorlds()) {
            if (w.getEnvironment() != env) continue;
            if (w.getName().equals(WorldManager.UNDERWORLD) || w.getName().equals(WorldManager.FARLANDS)) continue;
            return w;
        }
        return null;
    }

    private void build(Player p, String id, boolean here) {
        if (busy) { p.sendMessage(ChatColor.RED + "A base is already being built. Wait for it to finish."); return; }
        World w;
        int cx, cz, y0;
        if (here) {
            w = p.getWorld();
            cx = p.getLocation().getBlockX();
            cz = p.getLocation().getBlockZ();
            y0 = p.getLocation().getBlockY();
        } else {
            w = homeWorld(id);
            if (w == null) { p.sendMessage(ChatColor.RED + "The home dimension for this base isn't enabled on the server."); return; }
            cx = plugin.getConfig().getInt("bases." + id + ".x");
            cz = plugin.getConfig().getInt("bases." + id + ".z");
            y0 = plugin.getConfig().getInt("bases." + id + ".y", -1);
            if (y0 < 0) y0 = w.getHighestBlockYAt(cx, cz) + 1;
        }
        final World fw = w;
        final int fx = cx, fy = y0, fz = cz;
        busy = true;
        Builder b = new Builder(plugin, w);
        switch (id) {
            case "null" -> buildNull(b, cx, y0, cz);
            case "clown" -> buildClown(b, cx, y0, cz);
            default -> buildLaw(b, cx, y0, cz);
        }
        p.sendMessage(ChatColor.GOLD + "Building the " + id + " base in " + w.getName() + " at " + cx + ", " + y0 + ", " + cz + "...");
        b.run(() -> {
            busy = false;
            data.set(id + ".world", fw.getName());
            data.set(id + ".x", fx); data.set(id + ".y", fy); data.set(id + ".z", fz);
            try { data.save(file); } catch (IOException ignored) {}
            spawnBots(id, fw, fx, fy, fz);
            p.sendMessage(ChatColor.GREEN + "The " + id + " base is finished. /uubase tp " + id);
        });
    }

    private void spawnBots(String id, World w, int cx, int y0, int cz) {
        ArmyType t = am.types.get(id);
        if (t == null) return;
        List<String> names = plugin.getConfig().getStringList("bases." + id + ".bots");
        for (int i = 0; i < names.size(); i++) {
            double a = 2 * Math.PI * i / Math.max(1, names.size());
            Location loc = new Location(w, cx + 0.5 + Math.cos(a) * 4, y0, cz + 0.5 + Math.sin(a) * 4);
            am.spawnResident(t, loc, names.get(i));
        }
    }

    // ================= NULL: The End =================
    private void buildNull(Builder b, int cx, int y0, int cz) {
        Material OBS = Material.OBSIDIAN, BB = Material.POLISHED_BLACKSTONE_BRICKS, CRY = Material.CRYING_OBSIDIAN;
        b.cyl(cx, y0 - 3, y0 - 1, cz, 23, OBS);                       // floating platform
        b.ring(cx, y0 - 1, y0 - 1, cz, 22, CRY);
        b.ring(cx, y0 - 1, y0 - 1, cz, 12, BB);
        b.ring(cx, y0 - 1, y0 - 1, cz, 6, CRY);
        b.ring(cx, y0, y0 + 5, cz, 20, BB);                           // outer wall
        b.ring(cx, y0 + 6, y0 + 6, cz, 20, OBS);
        b.fill(cx + 19, y0, cz - 2, cx + 21, y0 + 4, cz + 2, Material.AIR); // gate (east)
        for (int deg = 0; deg < 360; deg += 20) {                     // end rods along the wall
            double a = Math.toRadians(deg);
            b.set(cx + (int) Math.round(Math.cos(a) * 20), y0 + 7, cz + (int) Math.round(Math.sin(a) * 20), Material.END_ROD);
        }
        b.fill(cx - 5, y0, cz - 5, cx + 5, y0 + 22, cz + 5, BB);      // central tower
        b.fill(cx - 4, y0 + 1, cz - 4, cx + 4, y0 + 21, cz + 4, Material.AIR);
        b.fill(cx - 4, y0 + 15, cz - 4, cx + 4, y0 + 15, cz + 4, OBS); // upper floor
        b.fill(cx + 3, y0 + 1, cz + 3, cx + 3, y0 + 15, cz + 3, Material.SCAFFOLDING); // climb shaft
        b.fill(cx - 5, y0 + 3, cz - 1, cx - 5, y0 + 5, cz + 1, Material.PURPLE_STAINED_GLASS);
        b.fill(cx, y0 + 3, cz - 5, cx, y0 + 5, cz - 5, Material.PURPLE_STAINED_GLASS);
        b.fill(cx, y0 + 3, cz + 5, cx, y0 + 5, cz + 5, Material.PURPLE_STAINED_GLASS);
        b.fill(cx - 5, y0 + 18, cz - 1, cx - 5, y0 + 19, cz + 1, Material.PURPLE_STAINED_GLASS);
        b.fill(cx + 5, y0 + 1, cz - 1, cx + 5, y0 + 3, cz + 1, Material.AIR); // tower door (east)
        for (int i = 0; i <= 5; i++)                                   // stepped roof
            b.fill(cx - 5 + i, y0 + 23 + i, cz - 5 + i, cx + 5 - i, y0 + 23 + i, cz + 5 - i, i % 2 == 0 ? Material.PURPUR_BLOCK : OBS);
        b.fill(cx - 1, y0 + 1, cz - 1, cx + 1, y0 + 1, cz + 1, CRY);   // altar
        b.set(cx, y0 + 2, cz, Material.END_ROD);
        b.set(cx, y0 + 14, cz, Material.SEA_LANTERN);
        b.set(cx, y0 + 21, cz, Material.SEA_LANTERN);
    }

    // ================= CLOWN: Overworld =================
    private void buildClown(Builder b, int cx, int y0, int cz) {
        b.fill(cx - 21, y0, cz - 21, cx + 21, y0 + 30, cz + 21, Material.AIR);          // clear the site
        b.fill(cx - 21, y0 - 4, cz - 21, cx + 21, y0 - 2, cz + 21, Material.STONE_BRICKS);
        for (int x = -21; x <= 21; x++)                                                   // checker floor
            for (int z = -21; z <= 21; z++)
                b.set(cx + x, y0 - 1, cz + z, ((x + z) & 1) == 0 ? Material.RED_CONCRETE : Material.WHITE_CONCRETE);
        for (int i = -20; i <= 20; i++) {                                                 // striped outer wall
            Material m = (i & 1) == 0 ? Material.RED_CONCRETE : Material.WHITE_CONCRETE;
            b.fill(cx + i, y0, cz - 20, cx + i, y0 + 4, cz - 20, m);
            b.fill(cx + i, y0, cz + 20, cx + i, y0 + 4, cz + 20, m);
            b.fill(cx - 20, y0, cz + i, cx - 20, y0 + 4, cz + i, m);
            b.fill(cx + 20, y0, cz + i, cx + 20, y0 + 4, cz + i, m);
        }
        b.fill(cx - 2, y0, cz + 20, cx + 2, y0 + 4, cz + 20, Material.AIR);               // gate (south)
        b.fill(cx - 3, y0 + 5, cz + 20, cx + 3, y0 + 6, cz + 20, Material.YELLOW_CONCRETE);
        int[][] corners = {{-20, -20}, {20, -20}, {-20, 20}, {20, 20}};
        for (int i = 0; i < 4; i++) {                                                     // corner towers
            int x = cx + corners[i][0], z = cz + corners[i][1];
            Material body = i % 2 == 0 ? Material.PINK_CONCRETE : Material.YELLOW_CONCRETE;
            b.cyl(x, y0, y0 + 14, z, 3, body);
            b.cone(x, y0 + 15, z, 4, Material.MAGENTA_CONCRETE, Material.YELLOW_CONCRETE);
            b.fill(x, y0 + 20, z, x, y0 + 23, z, Material.OAK_FENCE);
            b.fill(x + 1, y0 + 22, z, x + 2, y0 + 23, z, Material.RED_WOOL);
        }
        for (int y = y0; y <= y0 + 5; y++) stripeRing(b, cx, y, cz, 11, Material.RED_WOOL, Material.WHITE_WOOL); // big top walls
        for (int i = 0; i <= 11; i++) stripeRing(b, cx, y0 + 6 + i, cz, 11 - i * 0.95, Material.RED_WOOL, Material.WHITE_WOOL); // roof
        b.fill(cx - 2, y0, cz + 9, cx + 2, y0 + 4, cz + 12, Material.AIR);                // tent door
        b.set(cx, y0 + 17, cz, Material.SEA_LANTERN);
        b.cyl(cx, y0, y0, cz, 4, Material.YELLOW_CONCRETE);                               // ring stage
        b.fill(cx - 1, y0, cz - 8, cx + 1, y0, cz - 8, Material.GOLD_BLOCK);              // throne
        b.fill(cx - 1, y0 + 1, cz - 9, cx + 1, y0 + 3, cz - 9, Material.GOLD_BLOCK);
        b.fill(cx - 1, y0 + 1, cz - 8, cx - 1, y0 + 1, cz - 8, Material.GOLD_BLOCK);
        b.fill(cx + 1, y0 + 1, cz - 8, cx + 1, y0 + 1, cz - 8, Material.GOLD_BLOCK);
    }

    private void stripeRing(Builder b, int cx, int y, int cz, double r, Material a, Material c) {
        int ri = (int) Math.ceil(r) + 1;
        for (int dx = -ri; dx <= ri; dx++)
            for (int dz = -ri; dz <= ri; dz++) {
                double d = Math.sqrt(dx * dx + dz * dz);
                if (Math.abs(d - r) > 0.6) continue;
                int seg = (int) ((Math.toDegrees(Math.atan2(dz, dx)) + 360) / 15) % 2;
                b.set(cx + dx, y, cz + dz, seg == 0 ? a : c);
            }
    }

    // ================= LAW: Nether =================
    private void buildLaw(Builder b, int cx, int y0, int cz) {
        Material SB = Material.STONE_BRICKS, PB = Material.POLISHED_BLACKSTONE_BRICKS;
        b.fill(cx - 22, y0, cz - 22, cx + 22, y0 + 28, cz + 22, Material.AIR);           // clear the site
        b.fill(cx - 22, y0 - 4, cz - 22, cx + 22, y0 - 2, cz + 22, PB);
        for (int x = -22; x <= 22; x++)                                                    // floor
            for (int z = -22; z <= 22; z++)
                b.set(cx + x, y0 - 1, cz + z, ((x + z) & 1) == 0 ? PB : Material.POLISHED_BLACKSTONE);
        b.fill(cx - 20, y0, cz - 20, cx + 20, y0 + 6, cz - 20, SB);                        // outer wall
        b.fill(cx - 20, y0, cz + 20, cx + 20, y0 + 6, cz + 20, SB);
        b.fill(cx - 20, y0, cz - 20, cx - 20, y0 + 6, cz + 20, SB);
        b.fill(cx + 20, y0, cz - 20, cx + 20, y0 + 6, cz + 20, SB);
        for (int i = -20; i <= 20; i += 4) {                                               // barred windows
            b.fill(cx + i, y0 + 3, cz - 20, cx + i, y0 + 4, cz - 20, Material.IRON_BARS);
            b.fill(cx + i, y0 + 3, cz + 20, cx + i, y0 + 4, cz + 20, Material.IRON_BARS);
            b.fill(cx - 20, y0 + 3, cz + i, cx - 20, y0 + 4, cz + i, Material.IRON_BARS);
            b.fill(cx + 20, y0 + 3, cz + i, cx + 20, y0 + 4, cz + i, Material.IRON_BARS);
        }
        b.fill(cx - 2, y0, cz + 20, cx + 2, y0 + 4, cz + 20, Material.IRON_BARS);          // portcullis gate (south)
        b.fill(cx, y0, cz + 20, cx, y0 + 2, cz + 20, Material.AIR);
        int[][] corners = {{-20, -20}, {20, -20}, {-20, 20}, {20, 20}};
        for (int[] c : corners) {                                                          // watch towers
            int x = cx + c[0], z = cz + c[1];
            b.fill(x - 2, y0, z - 2, x + 2, y0 + 12, z + 2, SB);
            b.fill(x - 2, y0 + 13, z - 2, x + 2, y0 + 13, z + 2, Material.POLISHED_BLACKSTONE);
            b.set(x, y0 + 14, z, Material.SOUL_LANTERN);
        }
        // courthouse
        b.box(cx - 9, y0, cz - 7, cx + 9, y0 + 10, cz + 7, SB);
        b.fill(cx - 1, y0 + 1, cz + 7, cx + 1, y0 + 4, cz + 7, Material.AIR);              // doorway
        for (int x = -8; x <= 8; x += 4) b.fill(cx + x, y0, cz + 9, cx + x, y0 + 8, cz + 9, Material.QUARTZ_PILLAR);
        b.fill(cx - 9, y0 + 9, cz + 8, cx + 9, y0 + 9, cz + 9, Material.QUARTZ_BLOCK);     // entablature
        b.fill(cx - 9, y0, cz + 8, cx + 9, y0, cz + 9, Material.QUARTZ_BLOCK);             // steps
        b.fill(cx - 3, y0 + 1, cz - 5, cx + 3, y0 + 2, cz - 5, Material.DARK_OAK_PLANKS);  // judge's bench
        b.fill(cx - 1, y0 + 1, cz - 6, cx + 1, y0 + 3, cz - 6, Material.DARK_OAK_PLANKS);
        b.set(cx, y0 + 9, cz, Material.SEA_LANTERN);
        b.set(cx - 5, y0 + 9, cz, Material.SEA_LANTERN);
        b.set(cx + 5, y0 + 9, cz, Material.SEA_LANTERN);
        // jail block
        b.box(cx - 18, y0, cz - 17, cx - 11, y0 + 5, cz - 9, SB);
        b.fill(cx - 14, y0 + 1, cz - 16, cx - 14, y0 + 4, cz - 10, Material.IRON_BARS);
        b.fill(cx - 18, y0 + 2, cz - 13, cx - 18, y0 + 3, cz - 13, Material.IRON_BARS);
        b.set(cx - 15, y0 + 4, cz - 13, Material.SEA_LANTERN);
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command c, String label, String[] args) {
        List<String> out = new ArrayList<>();
        if (args.length == 1) out.addAll(List.of("build", "tp", "bots"));
        else if (args.length == 2) out.addAll(IDS);
        else if (args.length == 3 && args[0].equalsIgnoreCase("build")) out.add("here");
        String pre = args[args.length - 1].toLowerCase();
        return out.stream().filter(x -> x.startsWith(pre)).toList();
    }
}
