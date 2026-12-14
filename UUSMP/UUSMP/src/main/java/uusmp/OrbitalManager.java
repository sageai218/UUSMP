package uusmp;

import org.bukkit.*;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.*;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;

import java.util.*;

/** Orbitals: Wither, Stab, Nuke, Stasis. Also handles /orbital. */
public class OrbitalManager implements CommandExecutor, TabCompleter, Listener {
    public enum Orbital {
        WITHER(Color.fromRGB(25, 25, 25), "Wither", 5),
        STAB(Color.fromRGB(220, 20, 20), "Stab", 3),
        NUKE(Color.fromRGB(255, 140, 0), "Nuke", 60),
        STASIS(Color.fromRGB(80, 220, 255), "Stasis", 20);

        final Color color; final String display; final int defCd;
        Orbital(Color c, String d, int cd) { color = c; display = d; defCd = cd; }
    }

    private final UUSMP plugin;
    private final ArmyManager armies;
    private final NamespacedKey orbKey;
    private final Map<UUID, List<Orbital>> active = new HashMap<>();
    private final Map<String, Long> cds = new HashMap<>();
    private final Set<UUID> frozen = new HashSet<>();
    private int tick = 0;

    public OrbitalManager(UUSMP plugin, ArmyManager armies) {
        this.plugin = plugin;
        this.armies = armies;
        this.orbKey = new NamespacedKey(plugin, "uu_orbital");
        Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            tick++;
            for (Map.Entry<UUID, List<Orbital>> en : active.entrySet()) {
                Player p = Bukkit.getPlayer(en.getKey());
                if (p == null) continue;
                List<Orbital> l = en.getValue();
                for (int i = 0; i < l.size(); i++) {
                    double ang = tick * 0.18 + i * (2 * Math.PI / l.size());
                    Location loc = p.getLocation().add(Math.cos(ang) * 1.9, 2.3 + Math.sin(tick * 0.1 + i) * 0.3, Math.sin(ang) * 1.9);
                    p.getWorld().spawnParticle(Particle.DUST, loc, 4, 0.06, 0.06, 0.06, 0, new Particle.DustOptions(l.get(i).color, 1.7f));
                }
            }
        }, 2L, 2L);
    }

    private FileConfiguration cfg() { return plugin.getConfig(); }
    private static int clamp(int v, int lo, int hi) { return Math.max(lo, Math.min(hi, v)); }

    /** TNT and skulls from orbitals only hurt entities unless orbitals.break-blocks is true. */
    @EventHandler
    public void onExplode(EntityExplodeEvent e) {
        if (e.getEntity().getPersistentDataContainer().has(orbKey, PersistentDataType.BYTE)
                && !cfg().getBoolean("orbitals.break-blocks", false)) e.blockList().clear();
    }

    // ---------------- command ----------------
    @Override
    public boolean onCommand(CommandSender s, Command cmd, String label, String[] args) {
        if (!(s instanceof Player p)) { s.sendMessage("Players only."); return true; }
        if (!p.hasPermission("uusmp.use")) { p.sendMessage(ChatColor.RED + "No permission."); return true; }
        if (args.length == 0) {
            p.sendMessage(ChatColor.GOLD + "/orbital summon <wither|stab|nuke|stasis> | fire [type|all] [rings] | clear | list");
            p.sendMessage(ChatColor.GRAY + "Nuke rings: /orbital fire nuke 5  (ring 1 = 30 TNT, +5 per ring)");
            return true;
        }
        switch (args[0].toLowerCase()) {
            case "summon" -> {
                Orbital o = parse(args.length > 1 ? args[1] : "");
                if (o == null) { p.sendMessage(ChatColor.RED + "Types: wither, stab, nuke, stasis"); return true; }
                List<Orbital> l = active.computeIfAbsent(p.getUniqueId(), k -> new ArrayList<>());
                if (l.size() >= 8) { p.sendMessage(ChatColor.RED + "Max 8 orbitals."); return true; }
                l.add(o);
                p.getWorld().playSound(p.getLocation(), Sound.BLOCK_BEACON_ACTIVATE, 1f, 1.4f);
                p.sendMessage(ChatColor.GREEN + o.display + " orbital online.");
            }
            case "fire" -> {
                List<Orbital> l = active.getOrDefault(p.getUniqueId(), List.of());
                if (l.isEmpty()) { p.sendMessage(ChatColor.RED + "No orbitals. /orbital summon <type>"); return true; }
                if (args.length > 1 && !args[1].equalsIgnoreCase("all")) {
                    Orbital o = parse(args[1]);
                    if (o == null || !l.contains(o)) { p.sendMessage(ChatColor.RED + "You don't have that orbital active."); return true; }
                    Integer rings = null;
                    if (args.length > 2) {
                        try { rings = Integer.parseInt(args[2]); }
                        catch (NumberFormatException ex) { p.sendMessage(ChatColor.RED + "Rings must be a number."); return true; }
                    }
                    fire(p, o, rings);
                } else fireAll(p);
            }
            case "clear" -> { active.remove(p.getUniqueId()); p.sendMessage(ChatColor.GRAY + "Orbitals cleared."); }
            case "list" -> {
                List<Orbital> l = active.getOrDefault(p.getUniqueId(), List.of());
                p.sendMessage(ChatColor.GOLD + "Active orbitals: " + ChatColor.WHITE + (l.isEmpty() ? "none" : l.toString()));
            }
            default -> p.sendMessage(ChatColor.RED + "Unknown subcommand.");
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command c, String label, String[] args) {
        List<String> out = new ArrayList<>();
        if (args.length == 1) out.addAll(List.of("summon", "fire", "clear", "list"));
        else if (args.length == 2) {
            if (args[0].equalsIgnoreCase("fire")) out.add("all");
            if (args[0].equalsIgnoreCase("summon") || args[0].equalsIgnoreCase("fire"))
                for (Orbital o : Orbital.values()) out.add(o.name().toLowerCase());
        } else if (args.length == 3 && args[1].equalsIgnoreCase("nuke")) out.addAll(List.of("1", "2", "3", "5", "8", "12"));
        String pre = args[args.length - 1].toLowerCase();
        return out.stream().filter(x -> x.startsWith(pre)).toList();
    }

    private Orbital parse(String s) {
        try { return Orbital.valueOf(s.toUpperCase()); } catch (IllegalArgumentException e) { return null; }
    }

    // ---------------- firing ----------------
    public void fireAll(Player p) {
        List<Orbital> l = new ArrayList<>(new LinkedHashSet<>(active.getOrDefault(p.getUniqueId(), List.of())));
        for (int i = 0; i < l.size(); i++) {
            final Orbital o = l.get(i);
            Bukkit.getScheduler().runTaskLater(plugin, () -> { if (p.isOnline()) fire(p, o, null); }, i * 6L);
        }
    }

    public boolean fire(Player p, Orbital o, Integer rings) {
        String key = p.getUniqueId() + o.name();
        long now = System.currentTimeMillis();
        Long until = cds.get(key);
        if (until != null && until > now) {
            p.sendMessage(ChatColor.RED + o.display + " orbital recharging: " + ((until - now) / 1000 + 1) + "s");
            return false;
        }
        cds.put(key, now + cfg().getInt("orbitals." + o.name().toLowerCase() + ".cooldown", o.defCd) * 1000L);
        Location t = aim(p);
        switch (o) {
            case WITHER -> wither(p, t);
            case STAB -> stab(p, t);
            case NUKE -> nuke(p, t, rings);
            case STASIS -> stasis(p, t);
        }
        return true;
    }

    private Location aim(Player p) {
        Entity e = p.getTargetEntity(80);
        if (e != null) return e.getLocation();
        RayTraceResult r = p.getWorld().rayTraceBlocks(p.getEyeLocation(), p.getEyeLocation().getDirection(), 80);
        if (r != null) return r.getHitPosition().toLocation(p.getWorld());
        return p.getEyeLocation().add(p.getEyeLocation().getDirection().multiply(40));
    }

    /** Everything alive near c except the caster, the caster's bots and bot bodies. */
    public List<LivingEntity> enemies(Player p, Location c, double r) {
        List<LivingEntity> out = new ArrayList<>();
        for (Entity e : c.getWorld().getNearbyEntities(c, r, r, r)) {
            if (e instanceof LivingEntity le && !(e instanceof ArmorStand) && !e.equals(p)
                    && !armies.isVisual(e) && !p.getUniqueId().equals(armies.ownerOf(e))) out.add(le);
        }
        return out;
    }

    private TNTPrimed tnt(Player p, Location l, int fuse) {
        TNTPrimed t = l.getWorld().spawn(l, TNTPrimed.class);
        t.setFuseTicks(fuse);
        t.setSource(p);
        t.setGravity(false);
        t.setVelocity(new Vector(0, 0, 0));
        t.getPersistentDataContainer().set(orbKey, PersistentDataType.BYTE, (byte) 1);
        return t;
    }

    private void protectCaster(Player p, int fuse) {
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (p.isOnline()) p.addPotionEffect(new PotionEffect(PotionEffectType.RESISTANCE, 100, 4));
        }, Math.max(1, fuse - 2));
    }

    // ---- WITHER: a cloud of blue (charged) skulls in one spot + one normal skull dead centre ----
    private void wither(Player p, Location t) {
        final World w = t.getWorld();
        final int blue = clamp(cfg().getInt("orbitals.wither.blue-skulls", 40), 1, 200);
        final double height = cfg().getDouble("orbitals.wither.height", 14);
        final Location top = t.clone().add(0, height, 0);
        w.playSound(t, Sound.ENTITY_WITHER_SPAWN, 1f, 0.6f);
        for (int i = 0; i < blue; i++)
            Bukkit.getScheduler().runTaskLater(plugin, () -> skull(p, top, 1.5, true), (i / 5) * 2L);
        skull(p, top, 0, false); // the single normal skull in the middle
    }

    private void skull(Player p, Location top, double spread, boolean blue) {
        double a = Math.random() * Math.PI * 2, r = spread * Math.sqrt(Math.random());
        Location l = top.clone().add(Math.cos(a) * r, spread == 0 ? 0 : Math.random() * 1.5, Math.sin(a) * r);
        WitherSkull s = top.getWorld().spawn(l, WitherSkull.class);
        s.setShooter(p);
        s.setCharged(blue);
        s.setDirection(new Vector(0, -1, 0));
        s.setVelocity(new Vector(0, -1.2, 0));
        s.getPersistentDataContainer().set(orbKey, PersistentDataType.BYTE, (byte) 1);
    }

    // ---- STAB: a tall pole of TNT in one spot, all detonating at once ----
    private void stab(Player p, Location t) {
        final int count = clamp(cfg().getInt("orbitals.stab.tnt", 40), 1, 300);
        final int fuse = cfg().getInt("orbitals.fuse-ticks", 60);
        Location base = new Location(t.getWorld(), t.getBlockX() + 0.5, t.getY(), t.getBlockZ() + 0.5);
        for (int i = 0; i < count; i++) tnt(p, base.clone().add(0, i * 1.0, 0), fuse);
        base.getWorld().playSound(base, Sound.ENTITY_TNT_PRIMED, 2f, 0.8f);
        protectCaster(p, fuse);
    }

    // ---- NUKE: concentric rings of TNT. Ring 1 = 30, ring 2 = 35, +5 each ring. All detonate together ----
    private void nuke(Player p, Location t, Integer ringsArg) {
        final int rings = clamp(ringsArg != null ? ringsArg : cfg().getInt("orbitals.nuke.rings", 3), 1, 12);
        final double spacing = cfg().getDouble("orbitals.nuke.spacing", 2.0);
        final int fuse = cfg().getInt("orbitals.nuke.delay-seconds", 3) * 20;
        final World w = t.getWorld();
        final Location c = new Location(w, t.getX(), t.getY() + 0.5, t.getZ());
        final double[] radii = new double[rings];
        int total = 0;
        for (int k = 0; k < rings; k++) {
            int n = 30 + 5 * k;
            double r = n * spacing / (2 * Math.PI);
            radii[k] = r;
            total += n;
            for (int i = 0; i < n; i++) {
                double a = 2 * Math.PI * i / n;
                tnt(p, c.clone().add(Math.cos(a) * r, 0, Math.sin(a) * r), fuse);
            }
        }
        for (Player n : w.getPlayers())
            if (n.getLocation().distanceSquared(t) < 10000)
                n.sendTitle(ChatColor.RED + "\u2622 NUKE INCOMING \u2622", ChatColor.GRAY + "" + rings + " rings, " + total + " TNT", 5, 40, 10);
        p.sendMessage(ChatColor.GOLD + "Nuke: " + rings + " rings, " + total + " TNT.");
        protectCaster(p, fuse);
        new BukkitRunnable() {
            int ticks = 0;
            @Override public void run() {
                ticks += 4;
                for (double r : radii)
                    for (int k = 0; k < 24; k++) {
                        double a = k * Math.PI / 12;
                        w.spawnParticle(Particle.FLAME, c.clone().add(Math.cos(a) * r, 0.2, Math.sin(a) * r), 1, 0, 0, 0, 0);
                    }
                if (ticks >= fuse) cancel();
            }
        }.runTaskTimer(plugin, 0L, 4L);
    }

    // ---- STASIS: freeze everything in an area ----
    private void stasis(Player p, Location t) {
        final double r = cfg().getDouble("orbitals.stasis.radius", 8);
        final int ticks = cfg().getInt("orbitals.stasis.seconds", 8) * 20;
        final World w = t.getWorld();
        w.playSound(t, Sound.ENTITY_PLAYER_HURT_FREEZE, 2f, 0.5f);
        for (LivingEntity le : enemies(p, t, r)) {
            if (!frozen.add(le.getUniqueId())) continue;
            final Mob mob = le instanceof Mob m ? m : null;
            final boolean hadAI = mob != null && mob.hasAI();
            if (mob != null) mob.setAI(false);
            le.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, ticks, 255, false, true));
            le.addPotionEffect(new PotionEffect(PotionEffectType.JUMP_BOOST, ticks, 128, false, false));
            le.addPotionEffect(new PotionEffect(PotionEffectType.GLOWING, ticks, 0, false, false));
            le.setFreezeTicks(le.getMaxFreezeTicks());
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                frozen.remove(le.getUniqueId());
                if (mob != null && hadAI && mob.isValid()) mob.setAI(true);
            }, ticks);
        }
        new BukkitRunnable() {
            int i = 0;
            @Override public void run() {
                for (int k = 0; k < 30; k++) {
                    double a = Math.random() * Math.PI * 2, rr = r * Math.sqrt(Math.random());
                    w.spawnParticle(Particle.SNOWFLAKE, t.clone().add(Math.cos(a) * rr, Math.random() * 3, Math.sin(a) * rr), 1, 0, 0, 0, 0);
                }
                if (++i >= Math.min(ticks / 4, 60)) cancel();
            }
        }.runTaskTimer(plugin, 0L, 4L);
    }
}
