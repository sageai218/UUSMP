package uusmp;

import org.bukkit.*;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.*;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Vector;

import java.util.*;

public class ArmyManager {
    /** Owner id used for base residents (never a real player). */
    public static final UUID RESIDENT = new UUID(0L, 0L);

    public enum Mode { FOLLOW, STAY, FORMATION, ATTACK }

    public static class Squad {
        public final UUID owner;
        public final ArmyType type;
        public final List<UUID> ids = new ArrayList<>();
        public Mode mode = Mode.FOLLOW;
        public String shape = "line";
        public Location anchor;
        public UUID target;
        public int pending = 0;   // soldiers still coming out of the portal
        public int nameIdx = 0;

        Squad(UUID owner, ArmyType type) { this.owner = owner; this.type = type; }

        public List<Mob> live() {
            List<Mob> out = new ArrayList<>();
            ids.removeIf(id -> {
                Entity e = Bukkit.getEntity(id);
                if (e instanceof Mob m && !m.isDead() && m.isValid()) { out.add(m); return false; }
                return true;
            });
            return out;
        }
    }

    private final UUSMP plugin;
    public final Map<String, ArmyType> types = new LinkedHashMap<>();
    private final Map<String, Squad> squads = new HashMap<>();
    private final Map<String, Long> giftCd = new HashMap<>();
    private final Map<UUID, UUID> mobToVisual = new HashMap<>();
    private final Map<UUID, UUID> visualToMob = new HashMap<>();
    private final NamespacedKey ownerKey, armyKey, visualKey;

    public ArmyManager(UUSMP plugin) {
        this.plugin = plugin;
        this.ownerKey = new NamespacedKey(plugin, "army_owner");
        this.armyKey = new NamespacedKey(plugin, "army_type");
        this.visualKey = new NamespacedKey(plugin, "army_visual");
        reload();
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 20L, 10L);
        Bukkit.getScheduler().runTaskTimer(plugin, this::syncVisuals, 1L, 1L);
        Bukkit.getScheduler().runTask(plugin, this::purgeOrphans);
    }

    public void reload() {
        types.clear();
        ConfigurationSection s = plugin.getConfig().getConfigurationSection("armies");
        if (s != null) types.putAll(ArmyType.loadAll(s));
    }

    private Squad squad(UUID owner, ArmyType t) {
        return squads.computeIfAbsent(owner + ":" + t.id, k -> new Squad(owner, t));
    }

    public List<Mob> soldiers(Player p, ArmyType t) { return squad(p.getUniqueId(), t).live(); }

    public int totalSoldiers(UUID owner) {
        int n = 0;
        for (Squad s : squads.values()) if (s.owner.equals(owner)) n += s.live().size() + s.pending;
        return n;
    }

    // ---------- identification ----------
    public UUID ownerOf(Entity e) {
        if (e == null) return null;
        String s = e.getPersistentDataContainer().get(ownerKey, PersistentDataType.STRING);
        if (s == null) return null;
        try { return UUID.fromString(s); } catch (IllegalArgumentException ex) { return null; }
    }

    /** True for the visible "body" entity of a bot. */
    public boolean isVisual(Entity e) {
        return e != null && e.getPersistentDataContainer().has(visualKey, PersistentDataType.STRING);
    }

    /** The real mob behind a visual body (or null). */
    public Entity linkedMob(Entity visual) {
        UUID id = visualToMob.get(visual.getUniqueId());
        return id == null ? null : Bukkit.getEntity(id);
    }

    /** The visual body of a real mob (or null). */
    public Entity visualOf(Entity mob) {
        UUID id = mobToVisual.get(mob.getUniqueId());
        return id == null ? null : Bukkit.getEntity(id);
    }

    public boolean isOrphan(Entity e) {
        var pdc = e.getPersistentDataContainer();
        if (!pdc.has(armyKey, PersistentDataType.STRING) && !pdc.has(visualKey, PersistentDataType.STRING)) return false;
        UUID id = e.getUniqueId();
        return !mobToVisual.containsKey(id) && !visualToMob.containsKey(id);
    }

    private void purgeOrphans() {
        for (World w : Bukkit.getWorlds())
            for (Entity e : w.getEntities()) if (isOrphan(e)) e.remove();
    }

    public void removeVisual(UUID mobId) {
        UUID v = mobToVisual.remove(mobId);
        if (v == null) return;
        visualToMob.remove(v);
        Entity e = Bukkit.getEntity(v);
        if (e != null) e.remove();
    }

    private void kill(Mob m) {
        removeVisual(m.getUniqueId());
        m.remove();
    }

    /** Every tick: the visible body follows the invisible mob. */
    private void syncVisuals() {
        for (Iterator<Map.Entry<UUID, UUID>> it = mobToVisual.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<UUID, UUID> en = it.next();
            Entity mob = Bukkit.getEntity(en.getKey());
            Entity vis = Bukkit.getEntity(en.getValue());
            if (mob == null || mob.isDead() || !mob.isValid()) {
                if (vis != null) vis.remove();
                visualToMob.remove(en.getValue());
                it.remove();
                continue;
            }
            if (vis == null) continue;
            vis.teleport(mob.getLocation());
        }
    }

    // ---------- summoning ----------
    public int summon(Player p, ArmyType t, int amount) {
        int room = plugin.getConfig().getInt("max-soldiers-per-player", 30) - totalSoldiers(p.getUniqueId());
        amount = Math.min(amount, room);
        if (amount <= 0) return 0;
        final Squad s = squad(p.getUniqueId(), t);
        Location from = p.getLocation();
        Vector dir = from.getDirection().setY(0);
        if (dir.lengthSquared() < 1e-4) dir = new Vector(0, 0, 1);
        dir.normalize();
        final double dx = dir.getX(), dz = dir.getZ();
        final Location spot = from.clone().add(dx * 4, 0, dz * 4);
        final boolean portal = t.summon.endsWith("portal");
        s.pending += amount;
        if (portal) portalEffect(spot, dir, t, 30 + amount * 6 + 20);
        for (int i = 0; i < amount; i++) {
            long delay = portal ? 30 + i * 6L : 8L + i;
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                s.pending = Math.max(0, s.pending - 1);
                if (!p.isOnline()) return;
                Location at = spot.clone().add(Math.random() - 0.5, 0, Math.random() - 0.5);
                Mob m = spawnMob(at, t, p.getUniqueId(), pickName(s, t));
                s.ids.add(m.getUniqueId());
                m.setVelocity(new Vector(-dx * 0.35, 0.2, -dz * 0.35)); // step out toward the summoner
                spawnFx(at, t);
            }, delay);
        }
        return amount;
    }

    /** Named bot for a base. Not tied to any player; stays put. */
    public Mob spawnResident(ArmyType t, Location loc, String name) {
        Squad s = squads.computeIfAbsent(RESIDENT + ":" + t.id, k -> new Squad(RESIDENT, t));
        s.mode = Mode.STAY;
        Mob m = spawnMob(loc, t, RESIDENT, name);
        s.ids.add(m.getUniqueId());
        spawnFx(loc, t);
        return m;
    }

    private String pickName(Squad s, ArmyType t) {
        int i = s.nameIdx++;
        if (t.names.isEmpty()) return t.display + " Soldier";
        String n = t.names.get(i % t.names.size());
        return i >= t.names.size() ? n + " " + (i / t.names.size() + 1) : n;
    }

    private Mob spawnMob(Location loc, ArmyType t, UUID owner, String name) {
        World w = loc.getWorld();
        Mob m = (Mob) w.spawnEntity(loc, t.mob);
        m.setCustomName(t.color + name);
        m.setCustomNameVisible(true);
        m.setPersistent(true);
        m.setRemoveWhenFarAway(false);
        m.setCanPickupItems(false);
        m.setSilent(true);
        m.setInvisible(true);                    // the Mannequin / stand is the visible body
        if (m instanceof Ageable a) a.setAdult();
        EntityEquipment eq = m.getEquipment();
        if (eq != null) eq.clear();
        attr(m, Attribute.MAX_HEALTH, t.health);
        m.setHealth(t.health);
        attr(m, Attribute.ATTACK_DAMAGE, t.damage);
        attr(m, Attribute.MOVEMENT_SPEED, t.speed);
        attr(m, Attribute.FOLLOW_RANGE, 40);
        m.addPotionEffect(new PotionEffect(PotionEffectType.FIRE_RESISTANCE, PotionEffect.INFINITE_DURATION, 0, false, false));
        m.getPersistentDataContainer().set(ownerKey, PersistentDataType.STRING, owner.toString());
        m.getPersistentDataContainer().set(armyKey, PersistentDataType.STRING, t.id);

        Entity vis = NpcVisual.spawn(loc, t);
        vis.getPersistentDataContainer().set(visualKey, PersistentDataType.STRING, m.getUniqueId().toString());
        mobToVisual.put(m.getUniqueId(), vis.getUniqueId());
        visualToMob.put(vis.getUniqueId(), m.getUniqueId());
        return m;
    }

    private void attr(Mob m, Attribute a, double v) {
        AttributeInstance i = m.getAttribute(a);
        if (i != null) i.setBaseValue(v);
    }

    // ---------- summon visuals ----------
    private void spawnFx(Location at, ArmyType t) {
        World w = at.getWorld();
        Location c = at.clone().add(0, 1, 0);
        switch (t.summon) {
            case "end_portal" -> {
                w.spawnParticle(Particle.PORTAL, c, 40, 0.4, 0.8, 0.4, 0.6);
                w.playSound(at, Sound.ENTITY_ENDERMAN_TELEPORT, 1f, 0.7f);
            }
            case "clown_portal" -> {
                w.spawnParticle(Particle.FIREWORK, c, 25, 0.4, 0.8, 0.4, 0.05);
                w.playSound(at, Sound.ENTITY_FIREWORK_ROCKET_BLAST, 1f, 1.3f);
            }
            default -> { // law: just appear
                w.spawnParticle(Particle.CLOUD, c, 25, 0.3, 0.8, 0.3, 0.03);
                w.spawnParticle(Particle.SMOKE, c, 10, 0.3, 0.8, 0.3, 0.02);
                w.playSound(at, Sound.ENTITY_EVOKER_CAST_SPELL, 1f, 1.2f);
            }
        }
    }

    private void portalEffect(Location c, Vector dir, ArmyType t, int totalTicks) {
        final World w = c.getWorld();
        final Vector right = new Vector(-dir.getZ(), 0, dir.getX());
        final boolean end = t.summon.equals("end_portal");
        if (end) w.playSound(c, Sound.BLOCK_END_PORTAL_SPAWN, 0.6f, 1.4f);
        else w.playSound(c, Sound.ENTITY_FIREWORK_ROCKET_LAUNCH, 1f, 0.8f);
        new BukkitRunnable() {
            int tick = 0;
            @Override public void run() {
                tick += 2;
                for (int k = 0; k < 28; k++) { // glowing ring
                    double a = k * 2 * Math.PI / 28 + tick * 0.15;
                    Location pt = c.clone().add(right.clone().multiply(Math.cos(a) * 1.4)).add(0, 1.6 + Math.sin(a) * 1.9, 0);
                    Color col = end ? Color.fromRGB(110, 20, 190)
                            : Color.fromRGB((int) (Math.random() * 256), (int) (Math.random() * 256), (int) (Math.random() * 256));
                    w.spawnParticle(Particle.DUST, pt, 1, 0, 0, 0, 0, new Particle.DustOptions(col, 1.6f));
                }
                for (int k = 0; k < 12; k++) { // fill the disc
                    double rr = Math.sqrt(Math.random()), th = Math.random() * Math.PI * 2;
                    Location pt = c.clone().add(right.clone().multiply(Math.cos(th) * rr * 1.3)).add(0, 1.6 + Math.sin(th) * rr * 1.8, 0);
                    if (end) w.spawnParticle(Particle.PORTAL, pt, 2, 0.05, 0.05, 0.05, 0.1);
                    else w.spawnParticle(Particle.FIREWORK, pt, 1, 0.05, 0.05, 0.05, 0.02);
                }
                if (tick >= totalTicks) cancel();
            }
        }.runTaskTimer(plugin, 0L, 2L);
    }

    // ---------- commands ----------
    public int dismiss(Player p, ArmyType t) {
        Squad s = squad(p.getUniqueId(), t);
        List<Mob> l = s.live();
        for (Mob m : l) {
            m.getWorld().spawnParticle(Particle.SMOKE, m.getLocation().add(0, 1, 0), 20, 0.3, 0.6, 0.3, 0.02);
            kill(m);
        }
        s.ids.clear();
        return l.size();
    }

    public void dismissAll(UUID owner) {
        for (Iterator<Squad> it = squads.values().iterator(); it.hasNext(); ) {
            Squad s = it.next();
            if (!s.owner.equals(owner)) continue;
            for (Mob m : s.live()) kill(m);
            it.remove();
        }
    }

    public void dismissEverything() {
        for (Squad s : squads.values()) for (Mob m : s.live()) kill(m);
        squads.clear();
        for (UUID v : new ArrayList<>(visualToMob.keySet())) {
            Entity e = Bukkit.getEntity(v);
            if (e != null) e.remove();
        }
        visualToMob.clear();
        mobToVisual.clear();
    }

    public void follow(Player p, ArmyType t) {
        Squad s = squad(p.getUniqueId(), t);
        s.mode = Mode.FOLLOW; s.target = null;
        for (Mob m : s.live()) m.setTarget(null);
    }

    public void stay(Player p, ArmyType t) {
        Squad s = squad(p.getUniqueId(), t);
        s.mode = Mode.STAY; s.target = null;
        for (Mob m : s.live()) { m.setTarget(null); m.getPathfinder().stopPathfinding(); }
    }

    public void formation(Player p, ArmyType t, String shape) {
        Squad s = squad(p.getUniqueId(), t);
        s.mode = Mode.FORMATION; s.shape = shape; s.target = null;
        s.anchor = p.getLocation().clone();
    }

    public void attack(Player p, ArmyType t, LivingEntity target) {
        Squad s = squad(p.getUniqueId(), t);
        s.mode = Mode.ATTACK; s.target = target.getUniqueId();
        for (Mob m : s.live()) m.setTarget(target);
    }

    public LivingEntity lookTarget(Player p) {
        Entity e = p.getTargetEntity(60);
        if (e != null && isVisual(e)) e = linkedMob(e);
        if (e instanceof LivingEntity le && !p.getUniqueId().equals(ownerOf(le))) return le;
        LivingEntity best = null;
        double bd = 625;
        for (Entity n : p.getNearbyEntities(25, 25, 25)) {
            if (n instanceof LivingEntity le && !(n instanceof ArmorStand) && !isVisual(n) && !p.getUniqueId().equals(ownerOf(n))) {
                double d = le.getLocation().distanceSquared(p.getLocation());
                if (d < bd) { bd = d; best = le; }
            }
        }
        return best;
    }

    /** Soldiers jump into fights the owner is part of. */
    public void assist(Player owner, LivingEntity target) {
        if (!plugin.getConfig().getBoolean("assist-owner", true)) return;
        if (isVisual(target)) return;
        if (target.getUniqueId().equals(owner.getUniqueId()) || owner.getUniqueId().equals(ownerOf(target))) return;
        for (Squad s : squads.values()) {
            if (!s.owner.equals(owner.getUniqueId()) || s.mode == Mode.STAY) continue;
            for (Mob m : s.live()) {
                if (m.getWorld() != target.getWorld() || m.getLocation().distanceSquared(target.getLocation()) > 1600) continue;
                if (m.getTarget() == null || !m.getTarget().isValid()) m.setTarget(target);
            }
        }
    }

    public void potUp(Player p, ArmyType t) {
        int ticks = plugin.getConfig().getInt("potup.seconds", 120) * 20;
        int amp = plugin.getConfig().getInt("potup.amplifier", 1);
        List<LivingEntity> all = new ArrayList<>(squad(p.getUniqueId(), t).live());
        all.add(p);
        for (LivingEntity le : all) {
            le.addPotionEffect(new PotionEffect(PotionEffectType.STRENGTH, ticks, amp));
            le.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, ticks, amp));
            le.addPotionEffect(new PotionEffect(PotionEffectType.RESISTANCE, ticks, amp));
            le.addPotionEffect(new PotionEffect(PotionEffectType.REGENERATION, ticks, amp));
            le.addPotionEffect(new PotionEffect(PotionEffectType.FIRE_RESISTANCE, ticks, 0));
            le.getWorld().spawnParticle(Particle.HAPPY_VILLAGER, le.getLocation().add(0, 1, 0), 12, 0.3, 0.5, 0.3, 0);
        }
    }

    public boolean gift(Player p, ArmyType t) {
        String k = p.getUniqueId() + ":" + t.id;
        long now = System.currentTimeMillis();
        Long until = giftCd.get(k);
        if (until != null && until > now) return false;
        giftCd.put(k, now + plugin.getConfig().getInt("gift-cooldown-seconds", 30) * 1000L);
        for (String g : t.gifts) {
            String[] part = g.split(":");
            Material m = Material.matchMaterial(part[0].trim());
            if (m == null) continue;
            int n = 1;
            if (part.length > 1) { try { n = Integer.parseInt(part[1].trim()); } catch (NumberFormatException ignored) {} }
            Map<Integer, ItemStack> left = p.getInventory().addItem(new ItemStack(m, n));
            for (ItemStack i : left.values()) p.getWorld().dropItemNaturally(p.getLocation(), i);
        }
        p.getWorld().playSound(p.getLocation(), Sound.ENTITY_ITEM_PICKUP, 1f, 1f);
        return true;
    }

    // ---------- behaviour loop ----------
    private void tick() {
        for (Squad s : squads.values()) {
            Player owner = Bukkit.getPlayer(s.owner);
            if (owner == null || !owner.isOnline()) continue;
            List<Mob> mobs = s.live();
            if (mobs.isEmpty()) continue;
            switch (s.mode) {
                case FOLLOW -> { for (Mob m : mobs) moveToward(m, owner.getLocation(), 5, 1.2); }
                case FORMATION -> {
                    List<Location> slots = Formations.slots(s.shape, mobs.size(), s.anchor);
                    for (int i = 0; i < mobs.size(); i++) {
                        Mob m = mobs.get(i);
                        Location slot = slots.get(i);
                        if (m.getTarget() != null && m.getTarget().isValid()) continue;
                        if (m.getWorld() != slot.getWorld() || m.getLocation().distanceSquared(slot) > 900) { m.teleport(slot); continue; }
                        if (m.getLocation().distanceSquared(slot) > 2.25) m.getPathfinder().moveTo(slot, 1.3);
                        else m.setRotation(slot.getYaw(), 0);
                    }
                }
                case ATTACK -> attackTick(s, owner, mobs);
                default -> {}
            }
        }
    }

    private void moveToward(Mob m, Location dest, double stop, double speed) {
        if (m.getTarget() != null && m.getTarget().isValid()) return;
        if (m.getWorld() != dest.getWorld() || m.getLocation().distanceSquared(dest) > 1600) { m.teleport(dest); return; }
        if (m.getLocation().distanceSquared(dest) > stop * stop) m.getPathfinder().moveTo(dest, speed);
    }

    private void attackTick(Squad s, Player owner, List<Mob> mobs) {
        Entity e = s.target == null ? null : Bukkit.getEntity(s.target);
        if (!(e instanceof LivingEntity t) || !t.isValid() || t.isDead()) {
            s.mode = Mode.FOLLOW;
            s.target = null;
            for (Mob m : mobs) m.setTarget(null);
            owner.sendMessage(s.type.color + "[" + s.type.display + "] " + ChatColor.GRAY + "Target eliminated. Following you.");
            return;
        }
        for (Mob m : mobs) if (m.getTarget() != t) m.setTarget(t);
    }
}
