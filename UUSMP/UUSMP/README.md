# UUSMP - Unstable-SMP style plugin (Paper 1.21.4+, Java 21)

Build:  mvn package      ->  target/UUSMP-1.0.0.jar  -> drop in /plugins
Perms:  everything is behind `uusmp.use` (default: OP). Give it to players with LuckPerms etc.

Armies   /null /clown /law  (or /army <id> ...)   summon [n] | dismiss | attack [player] | follow | stay
         formation <line|row|circle|square|triangle|wedge|grid|star> | potup | give | count
         add more armies in config.yml, then /army reload
Orbitals /orbital summon <wither|stab|nuke|stasis> | fire [type|all] | clear | list
Weapons  /uuweapon <name> [player]    null_blade clown_hammer law_gavel void_scythe orbital_remote
Forge    /forge   (craft weapons from materials)
Worlds   /underworld  /farlands   (run again to return)
