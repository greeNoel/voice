package de.example.voicechallenge.game;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Blaze;
import org.bukkit.entity.Bogged;
import org.bukkit.entity.CaveSpider;
import org.bukkit.entity.Creeper;
import org.bukkit.entity.Drowned;
import org.bukkit.entity.EnderDragon;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Ghast;
import org.bukkit.entity.Husk;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Pillager;
import org.bukkit.entity.Player;
import org.bukkit.entity.Skeleton;
import org.bukkit.entity.Spider;
import org.bukkit.entity.Stray;
import org.bukkit.entity.TraderLlama;
import org.bukkit.entity.Vindicator;
import org.bukkit.entity.WanderingTrader;
import org.bukkit.entity.Witch;
import org.bukkit.entity.WitherSkeleton;
import org.bukkit.entity.Zombie;
import org.bukkit.entity.ZombieVillager;
import org.bukkit.plugin.Plugin;

import java.util.List;
import java.util.Random;
import java.util.function.Consumer;

/** Mobs an freien Stellen um den Spieler spawnen. */
public final class Mobs {

    /** Markiert Drachen, die dieses Plugin gespawnt hat (sterben nie "echt", siehe Plugin-Listener). */
    public static final String SUMMONED_TAG = "voicechallenge_summoned";

    private static final List<Class<? extends Mob>> MONSTERS = List.of(
            Zombie.class, Skeleton.class, Spider.class, Creeper.class, Witch.class, Husk.class,
            Stray.class, CaveSpider.class, ZombieVillager.class, Drowned.class, Pillager.class,
            Vindicator.class, Blaze.class, WitherSkeleton.class, Bogged.class);

    private final Plugin plugin;
    private final Random random;

    public Mobs(Plugin plugin, Random random) {
        this.plugin = plugin;
        this.random = random;
    }

    /** Ziel-Setter fuer "wuetende" Mobs. */
    public static <T extends Entity> Consumer<T> angryAt(Player p) {
        return e -> {
            if (e instanceof Mob m) {
                m.setTarget(p);
            }
        };
    }

    /** count Mobs am Boden um den Spieler (2-5 Bloecke entfernt). */
    public <T extends Entity> void spawn(Player p, Class<T> type, int count, int height, Consumer<? super T> setup) {
        for (int i = 0; i < count; i++) {
            Location at = groundSpot(p, 2, 5, height);
            T e = p.getWorld().spawn(at, type);
            if (setup != null) {
                setup.accept(e);
            }
        }
    }

    public <T extends Entity> void spawn(Player p, Class<T> type, int count, Consumer<? super T> setup) {
        spawn(p, type, count, 2, setup);
    }

    /** count fliegende Mobs in der Luft um den Spieler. */
    public <T extends Entity> void spawnAir(Player p, Class<T> type, int count, Consumer<? super T> setup) {
        for (int i = 0; i < count; i++) {
            Location at = airSpot(p, 2, 6, 3, 6, 2);
            T e = p.getWorld().spawn(at, type);
            if (setup != null) {
                setup.accept(e);
            }
        }
    }

    /** "Achtung": Creeper direkt hinter dir. */
    public void creeperBehind(Player p) {
        Location l = p.getLocation().add(Places.forward(p).multiply(-2));
        Location at = nearestStand(p.getWorld(), l.getBlockX(), l.getBlockY(), l.getBlockZ(), 2);
        Creeper c = p.getWorld().spawn(at != null ? at : p.getLocation(), Creeper.class);
        c.setTarget(p);
    }

    /** "Drache": Ender-Drache neben dir, kreist um deine Position. Verschwindet nach 90 Sekunden. */
    public void dragon(Player p) {
        Location l = p.getLocation();
        Location at = airSpot(p, 8, 12, 4, 8, 5);
        EnderDragon dragon = p.getWorld().spawn(at, EnderDragon.class, d -> d.addScoreboardTag(SUMMONED_TAG));
        dragon.setPodium(l);
        dragon.setPhase(EnderDragon.Phase.CIRCLING);
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (dragon.isValid()) {
                dragon.remove();
            }
        }, 90 * 20L);
    }

    /** "Gespenst": Ghast mit genug Platz in der Luft. */
    public void ghast(Player p) {
        Location at = airSpot(p, 5, 10, 5, 10, 5);
        p.getWorld().spawn(at, Ghast.class, g -> g.setTarget(p));
    }

    /** "Händler": fahrender Haendler mit zwei angeleinten Lamas. */
    public void trader(Player p) {
        Location at = groundSpot(p, 2, 4, 2);
        World w = p.getWorld();
        WanderingTrader trader = w.spawn(at, WanderingTrader.class);
        for (int i = 0; i < 2; i++) {
            TraderLlama llama = w.spawn(groundSpot(p, 2, 5, 2), TraderLlama.class);
            llama.setLeashHolder(trader);
        }
    }

    /** "Monster": zufaellige Monster, alle mit dir als Ziel. */
    public void randomMonsters(Player p, int count) {
        for (int i = 0; i < count; i++) {
            Class<? extends Mob> type = MONSTERS.get(random.nextInt(MONSTERS.size()));
            spawn(p, type, 1, angryAt(p));
        }
    }

    // ------------------------------------------------------------ freie Stellen

    /** Platz am Boden: fester Boden, height Bloecke frei. Notfalls die Position des Spielers. */
    public Location groundSpot(Player p, int minR, int maxR, int height) {
        Location c = p.getLocation();
        World w = c.getWorld();
        for (int attempt = 0; attempt < 20; attempt++) {
            double angle = random.nextDouble() * Math.PI * 2;
            double r = minR + random.nextDouble() * (maxR - minR);
            int x = (int) Math.floor(c.getX() + Math.cos(angle) * r);
            int z = (int) Math.floor(c.getZ() + Math.sin(angle) * r);
            Location l = nearestStand(w, x, c.getBlockY(), z, 3, height);
            if (l != null) {
                return l;
            }
        }
        return c.clone();
    }

    private static Location nearestStand(World w, int x, int y, int z, int range) {
        return nearestStand(w, x, y, z, range, 2);
    }

    private static Location nearestStand(World w, int x, int y, int z, int range, int height) {
        for (int d = 0; d <= range; d++) {
            for (int dy : d == 0 ? new int[]{0} : new int[]{d, -d}) {
                Block feet = w.getBlockAt(x, y + dy, z);
                if (fits(feet, height) && Places.solidGround(feet.getRelative(0, -1, 0))) {
                    return Places.center(w, x, y + dy, z);
                }
            }
        }
        return null;
    }

    /** size x size x size freier Platz in der Luft (minUp..maxUp ueber dem Spieler). */
    private Location airSpot(Player p, int minR, int maxR, int minUp, int maxUp, int size) {
        Location c = p.getLocation();
        World w = c.getWorld();
        for (int attempt = 0; attempt < 20; attempt++) {
            double angle = random.nextDouble() * Math.PI * 2;
            double r = minR + random.nextDouble() * (maxR - minR);
            int x = (int) Math.floor(c.getX() + Math.cos(angle) * r);
            int z = (int) Math.floor(c.getZ() + Math.sin(angle) * r);
            int y = c.getBlockY() + minUp + random.nextInt(Math.max(1, maxUp - minUp + 1));
            if (y + size >= w.getMaxHeight()) {
                continue;
            }
            if (freeCube(w, x, y, z, size)) {
                return new Location(w, x + 0.5, y, z + 0.5);
            }
        }
        // kein Platz (Hoehle): ueber dem Spieler, so hoch es geht
        return new Location(w, c.getX(), Builds.freeAbove(p, maxUp) - 1, c.getZ());
    }

    private static boolean fits(Block feet, int height) {
        for (int i = 0; i < height; i++) {
            if (!Places.passable(feet.getRelative(0, i, 0))) {
                return false;
            }
        }
        return true;
    }

    private static boolean freeCube(World w, int x, int y, int z, int size) {
        int half = size / 2;
        for (int dx = -half; dx <= half; dx++) {
            for (int dz = -half; dz <= half; dz++) {
                for (int dy = 0; dy < size; dy++) {
                    if (!Places.passable(w.getBlockAt(x + dx, y + dy, z + dz))) {
                        return false;
                    }
                }
            }
        }
        return true;
    }
}
