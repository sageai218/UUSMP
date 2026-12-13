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

import java.util.*;

public class ArmyManager {
    public enum Mode { FOLLOW, STAY, FORMATION, ATTACK }

    public static class Squad {
        public final UUID owner;
        public final ArmyType type;
        public final List<UUID> ids = new ArrayList<>();
        public Mode mode = Mode.FOLLOW;
        public String shape = "line";
        public Location anchor;
        public UUID target;

        Squad(UUID owner, ArmyType type) { this.owner = owner; this.type = type; }

        /** Living soldiers; forgets dead/missing ones. */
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
    private final NamespacedKey ownerKey, armyKey;

    public ArmyManager(UUSMP plugin) {
        this.plugin = plugin;
        this.ownerKey = new NamespacedKey(plugin, "army_owner");
        this.armyKey = new NamespacedKey(plugin, "army_type");
        reload();
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 20L, 10L);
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
        for (Squad s : squads.values()) if (s.owner.equals(owner)) n += s.live().size();
        return n;
    }

    // ---------- identification ----------
    public UUID ownerOf(Entity e) {
        if (e == null) return null;
        String s = e.getPersistentDataContainer().get(ownerKey, PersistentDataType.STRING);
        if (s == null) return null;
        try { return UUID.fromString(s); } catch (IllegalArgumentException ex) { return null; }
    }

    // ---------- actions ----------
    public int summon(Player p, ArmyType t, int amount) {
        int room = plugin.getConfig().getInt("max-soldiers-per-player", 30) - totalSoldiers(p.getUniqueId());
        amount = Math.min(amount, room);
        if (amount <= 0) return 0;
        Squad s = squad(p.getUniqueId(), t);
        Location base = p.getLocation();
        World w = base.getWorld();
        for (int i = 0; i < amount; i++) {
            double ang = Math.random() * Math.PI * 2, r = 2 + Math.random() * 2;
            Location loc = base.clone().add(Math.cos(ang) * r, 0, Math.sin(ang) * r);
            Mob m = (Mob) w.spawnEntity(loc, t.mob);
            setup(m, p, t);
            s.ids.add(m.getUniqueId());
            w.spawnParticle(Particle.SOUL_FIRE_FLAME, loc.clone().add(0, 1, 0), 15, 0.3, 0.6, 0.3, 0.02);
        }
        w.playSound(base, Sound.ENTITY_ZOMBIE_VILLAGER_CONVERTED, 1f, 0.6f);
        return amount;
    }

    private void setup(Mob m, Player owner, ArmyType t) {
        m.setCustomName(t.color + t.display + " Soldier");
        m.setCustomNameVisible(true);
        m.setPersistent(true);
        m.setRemoveWhenFarAway(false);
        m.setCanPickupItems(false);
        if (m instanceof Ageable a) a.setAdult();
        EntityEquipment eq = m.getEquipment();
        if (eq != null) {
            if (t.helmet != null) eq.setHelmet(new ItemStack(t.helmet));
            if (t.chest != null) eq.setChestplate(new ItemStack(t.chest));
            if (t.legs != null) eq.setLeggings(new ItemStack(t.legs));
            if (t.boots != null) eq.setBoots(new ItemStack(t.boots));
            if (t.weapon != null) eq.setItemInMainHand(new ItemStack(t.weapon));
            eq.setHelmetDropChance(0f); eq.setChestplateDropChance(0f);
            eq.setLeggingsDropChance(0f); eq.setBootsDropChance(0f);
            eq.setItemInMainHandDropChance(0f);
        }
        attr(m, Attribute.MAX_HEALTH, t.health);
        m.setHealth(t.health);
        attr(m, Attribute.ATTACK_DAMAGE, t.damage);
        attr(m, Attribute.MOVEMENT_SPEED, t.speed);
        attr(m, Attribute.FOLLOW_RANGE, 40);
        m.addPotionEffect(new PotionEffect(PotionEffectType.FIRE_RESISTANCE, PotionEffect.INFINITE_DURATION, 0, false, false));
        m.getPersistentDataContainer().set(ownerKey, PersistentDataType.STRING, owner.getUniqueId().toString());
        m.getPersistentDataContainer().set(armyKey, PersistentDataType.STRING, t.id);
    }

    private void attr(Mob m, Attribute a, double v) {
        AttributeInstance i = m.getAttribute(a);
        if (i != null) i.setBaseValue(v);
    }

    public int dismiss(Player p, ArmyType t) {
        Squad s = squad(p.getUniqueId(), t);
        List<Mob> l = s.live();
        for (Mob m : l) {
            m.getWorld().spawnParticle(Particle.SMOKE, m.getLocation().add(0, 1, 0), 20, 0.3, 0.6, 0.3, 0.02);
            m.remove();
        }
        s.ids.clear();
        return l.size();
    }

    public void dismissAll(UUID owner) {
        for (Iterator<Squad> it = squads.values().iterator(); it.hasNext(); ) {
            Squad s = it.next();
            if (!s.owner.equals(owner)) continue;
            for (Mob m : s.live()) m.remove();
            it.remove();
        }
    }

    public void dismissEverything() {
        for (Squad s : squads.values()) for (Mob m : s.live()) m.remove();
        squads.clear();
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
        if (e instanceof LivingEntity le && ownerOf(le) == null) return le;
        LivingEntity best = null;
        double bd = 625;
        for (Entity n : p.getNearbyEntities(25, 25, 25)) {
            if (n instanceof LivingEntity le && !(n instanceof ArmorStand) && ownerOf(n) == null) {
                double d = le.getLocation().distanceSquared(p.getLocation());
                if (d < bd) { bd = d; best = le; }
            }
        }
        return best;
    }

    /** Soldiers jump into fights the owner is part of. */
    public void assist(Player owner, LivingEntity target) {
        if (!plugin.getConfig().getBoolean("assist-owner", true)) return;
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
                        if (m.getTarget() != null && m.getTarget().isValid()) continue; // busy fighting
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
