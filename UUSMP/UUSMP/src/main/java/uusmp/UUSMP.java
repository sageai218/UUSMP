package uusmp;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.PluginCommand;
import org.bukkit.command.TabCompleter;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.logging.Level;

public class UUSMP extends JavaPlugin {
    private ArmyManager armies;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        UUWeapon.init(this);

        // /uusmp works even if something else below fails, so you can always check the plugin is alive
        reg("uusmp", (sender, cmd, label, args) -> {
            sender.sendMessage(ChatColor.GREEN + "UUSMP is running. Armies loaded: "
                    + (armies == null ? "ERROR (check console)" : String.join(", ", armies.types.keySet()))
                    + ChatColor.GRAY + " | server " + Bukkit.getMinecraftVersion());
            return true;
        });

        try {
            armies = new ArmyManager(this);
            for (String id : new String[]{"null", "clown", "law"}) reg(id, new ArmyCommand(this, armies, id));
            reg("army", new ArmyCommand(this, armies, null));
            Bukkit.getPluginManager().registerEvents(new ArmyListener(armies), this);
        } catch (Throwable t) {
            getLogger().log(Level.SEVERE, "Army module failed to start", t);
        }

        OrbitalManager orbitals = null;
        try {
            orbitals = new OrbitalManager(this, armies);
            reg("orbital", orbitals);
            Bukkit.getPluginManager().registerEvents(new WeaponListener(orbitals), this);
        } catch (Throwable t) {
            getLogger().log(Level.SEVERE, "Orbital/weapon module failed to start", t);
        }

        try {
            reg("uuweapon", new WeaponCommand());
            ForgeGUI forge = new ForgeGUI();
            reg("forge", forge);
            Bukkit.getPluginManager().registerEvents(forge, this);
        } catch (Throwable t) {
            getLogger().log(Level.SEVERE, "Weapon/forge module failed to start", t);
        }

        try {
            WorldManager worlds = new WorldManager(this);
            reg("underworld", worlds);
            reg("farlands", worlds);
        } catch (Throwable t) {
            getLogger().log(Level.SEVERE, "World module failed to start", t);
        }
        getLogger().info("UUSMP enabled.");
    }

    @Override
    public void onDisable() {
        if (armies != null) armies.dismissEverything();
    }

    private void reg(String name, CommandExecutor ex) {
        PluginCommand pc = getCommand(name);
        if (pc == null) { getLogger().warning("Command missing in plugin.yml: " + name); return; }
        pc.setExecutor(ex);
        if (ex instanceof TabCompleter tc) pc.setTabCompleter(tc);
    }
}
