package uusmp;

import org.bukkit.*;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.*;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;

import java.util.*;

/** Orbitals: Wither, Stab, Nuke, Stasis. Also handles /orbital. */
public class OrbitalManager implements CommandExecutor, TabCompleter {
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
    private final Map<UUID, List<Orbital>> active = new HashMap<>();
    private final Map<String, Long> cds = new HashMap<>();
    private final Set<UUID> frozen = new HashSet<>();
    private int tick = 0;

    public OrbitalManager(UUSMP plugin, ArmyManager armies) {
        this.plugin = plugin;
        this.armies = armies;
        // orbiting visuals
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

    // ---------------- command ----------------
    @Override
    public boolean onCommand(CommandSender s, Command cmd, String label, String[] args) {
        if (!(s instanceof Player p)) { s.sendMessage("Players only."); return true; }
        if (!p.hasPermission("uusmp.use")) { p.sendMessage(ChatColor.RED + "No permission."); return true; }
        if (args.length == 0) {
            p.sendMessage(ChatColor.GOLD + "/orbital summon <wither|stab|nuke|stasis> | fire [type|all] | clear | list");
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
                    fire(p, o);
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
        }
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
            Bukkit.getScheduler().runTaskLater(plugin, () -> { if (p.isOnline()) fire(p, o); }, i * 6L);
        }
    }

    public boolean fire(Player p, Orbital o) {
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
            case NUKE -> nuke(p, t);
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

    /** Everything alive near c except the caster and the caster's soldiers. */
    public List<LivingEntity> enemies(Player p, Location c, double r) {
        List<LivingEntity> out = new ArrayList<>();
        for (Entity e : c.getWorld().getNearbyEntities(c, r, r, r)) {
            if (e instanceof LivingEntity le && !(e instanceof ArmorStand) && !e.equals(p)
                    && !p.getUniqueId().equals(armies.ownerOf(e))) out.add(le);
        }
        return out;
    }

    // ---- WITHER: huge black cloud that withers + blinds everything in it ----
    private void wither(Player p, Location t) {
        final double r = cfg().getDouble("orbitals.wither.radius", 7);
        final World w = t.getWorld();
        w.playSound(t, Sound.ENTITY_WITHER_SPAWN, 1f, 0.6f);
        for (LivingEntity le : enemies(p, t, r)) {
            le.addPotionEffect(new PotionEffect(PotionEffectType.WITHER, 200, 3));
            le.addPotionEffect(new PotionEffect(PotionEffectType.BLINDNESS, 100, 0));
        }
        new BukkitRunnable() {
            int i = 0;
            public void run() {
                for (int k = 0; k < 40; k++) {
                    double th = Math.random() * Math.PI * 2, ph = Math.acos(2 * Math.random() - 1), rr = r * Math.random();
                    Location l = t.clone().add(rr * Math.sin(ph) * Math.cos(th), rr * Math.cos(ph) + 1, rr * Math.sin(ph) * Math.sin(th));
                    w.spawnParticle(Particle.DUST, l, 1, 0, 0, 0, 0, new Particle.DustOptions(Color.BLACK, 2f));
                }
                w.spawnParticle(Particle.SQUID_INK, t, 10, r / 2, 1, r / 2, 0.02);
                if (++i >= 20) cancel();
            }
        }.runTaskTimer(plugin, 0L, 2L);
    }

    // ---- STAB: a rolling line of fangs from you to the target ----
    private void stab(Player p, Location t) {
        final World w = t.getWorld();
        final Location from = p.getLocation();
        Vector d = t.toVector().subtract(from.toVector());
        d.setY(0);
        double len = d.length();
        if (len < 1) { d = p.getLocation().getDirection().setY(0); len = 10; }
        final Vector dir = d.normalize();
        final double dist = Math.min(len, 40);
        w.playSound(from, Sound.ENTITY_EVOKER_PREPARE_ATTACK, 1f, 0.8f);
        new BukkitRunnable() {
            int i = 1;
            public void run() {
                for (int k = 0; k < 2; k++, i++) {
                    double dd = i * 1.3;
                    if (dd > dist + 3) { cancel(); return; }
                    Location l = from.clone().add(dir.clone().multiply(dd));
                    l.setY(from.getY() + (t.getY() - from.getY()) * Math.min(1, dd / Math.max(dist, 1)));
                    EvokerFangs f = w.spawn(l, EvokerFangs.class);
                    f.setOwner(p);
                }
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    // ---- NUKE: telegraphed countdown, then a huge explosion ----
    private void nuke(Player p, Location t) {
        final double power = cfg().getDouble("orbitals.nuke.power", 12);
        final boolean blocks = cfg().getBoolean("orbitals.nuke.break-blocks", false);
        final int delay = cfg().getInt("orbitals.nuke.delay-seconds", 3);
        final World w = t.getWorld();
        for (Player n : w.getPlayers())
            if (n.getLocation().distanceSquared(t) < 10000)
                n.sendTitle(ChatColor.RED + "\u2622 NUKE INCOMING \u2622", ChatColor.GRAY + "Detonation in " + delay + "s", 5, 40, 10);
        new BukkitRunnable() {
            int ticks = 0;
            public void run() {
                ticks += 2;
                double prog = Math.min(1, ticks / (delay * 20.0));
                double rad = 6 * (1 - prog) + 0.5;
                for (int k = 0; k < 24; k++) {
                    double a = k * Math.PI / 12;
                    w.spawnParticle(Particle.FLAME, t.clone().add(Math.cos(a) * rad, 0.3, Math.sin(a) * rad), 1, 0, 0, 0, 0);
                }
                for (int y = 0; y < 30; y += 3) w.spawnParticle(Particle.END_ROD, t.clone().add(0, y, 0), 1, 0, 0, 0, 0);
                if (ticks % 20 == 0) w.playSound(t, Sound.ENTITY_TNT_PRIMED, 2f, 0.7f);
                if (ticks >= delay * 20) {
                    cancel();
                    p.addPotionEffect(new PotionEffect(PotionEffectType.RESISTANCE, 100, 4)); // caster is safe
                    w.createExplosion(t, (float) power, false, blocks, p);
                    w.spawnParticle(Particle.EXPLOSION_EMITTER, t, 5, 3, 2, 3, 0);
                }
            }
        }.runTaskTimer(plugin, 0L, 2L);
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
            le.addPotionEffect(new PotionEffect(PotionEffectType.JUMP_BOOST, ticks, 128, false, false)); // 128 = can't jump
            le.addPotionEffect(new PotionEffect(PotionEffectType.GLOWING, ticks, 0, false, false));
            le.setFreezeTicks(le.getMaxFreezeTicks());
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                frozen.remove(le.getUniqueId());
                if (mob != null && hadAI && mob.isValid()) mob.setAI(true);
            }, ticks);
        }
        new BukkitRunnable() {
            int i = 0;
            public void run() {
                for (int k = 0; k < 30; k++) {
                    double a = Math.random() * Math.PI * 2, rr = r * Math.sqrt(Math.random());
                    w.spawnParticle(Particle.SNOWFLAKE, t.clone().add(Math.cos(a) * rr, Math.random() * 3, Math.sin(a) * rr), 1, 0, 0, 0, 0);
                }
                if (++i >= Math.min(ticks / 4, 60)) cancel();
            }
        }.runTaskTimer(plugin, 0L, 4L);
    }
}
