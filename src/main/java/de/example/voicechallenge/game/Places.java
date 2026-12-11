package de.example.voicechallenge.game;

import de.example.voicechallenge.ChallengeLink;
import org.bukkit.HeightMap;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.WorldBorder;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

/** Sichere Stellen finden und Spieler teleportieren (Chunks werden asynchron geladen). */
public final class Places {

    private final ChallengeLink link;
    private final Builds builds;
    private final Random random;

    public Places(ChallengeLink link, Builds builds, Random random) {
        this.link = link;
        this.builds = builds;
        this.random = random;
    }

    // ------------------------------------------------------------ Grundlagen

    /** Kann man hier durchlaufen (Luft, Gras, Wasser ...) - aber nicht in Lava/Feuer/Pulverschnee. */
    public static boolean passable(Block b) {
        Material m = b.getType();
        if (m == Material.LAVA || m == Material.FIRE || m == Material.SOUL_FIRE
                || m == Material.POWDER_SNOW || m == Material.SWEET_BERRY_BUSH || m == Material.WITHER_ROSE
                || m == Material.END_PORTAL || m == Material.NETHER_PORTAL || m == Material.END_GATEWAY) {
            return false;
        }
        return b.isPassable();
    }

    /** Fester Boden, auf dem man gefahrlos stehen kann. */
    public static boolean solidGround(Block b) {
        Material m = b.getType();
        if (m == Material.MAGMA_BLOCK || m == Material.CACTUS || m == Material.CAMPFIRE
                || m == Material.SOUL_CAMPFIRE || m == Material.POINTED_DRIPSTONE) {
            return false;
        }
        return m.isSolid();
    }

    /** Fuesse auf diesem Block: Boden darunter fest, Fuesse und Kopf frei. */
    public static boolean canStand(Block feet) {
        World w = feet.getWorld();
        if (feet.getY() <= w.getMinHeight() || feet.getY() + 1 >= w.getMaxHeight()) {
            return false;
        }
        return solidGround(feet.getRelative(0, -1, 0)) && passable(feet) && passable(feet.getRelative(0, 1, 0));
    }

    public static Location center(World w, int x, int y, int z) {
        return new Location(w, x + 0.5, y, z + 0.5);
    }

    /** Hoechste Y-Koordinate, die fuer Teleports/Suchen genutzt wird (Nether: unter dem Bedrock-Dach). */
    private static int topY(World w) {
        if (w.getEnvironment() == World.Environment.NETHER) {
            return Math.min(w.getLogicalHeight(), w.getMaxHeight()) - 4;
        }
        return w.getMaxHeight() - 2;
    }

    /** Stehplatz in dieser Spalte, zuerst nah an startY. */
    public static Location standNear(World w, int x, int z, int startY, int range) {
        int min = w.getMinHeight() + 1;
        int max = topY(w);
        int y0 = Math.max(min, Math.min(max, startY));
        for (int d = 0; d <= range; d++) {
            int up = y0 + d;
            if (up <= max && canStand(w.getBlockAt(x, up, z))) {
                return center(w, x, up, z);
            }
            int down = y0 - d;
            if (d > 0 && down >= min && canStand(w.getBlockAt(x, down, z))) {
                return center(w, x, down, z);
            }
        }
        return null;
    }

    /** Oberflaeche (Overworld/End) bzw. freier Platz im Nether. null = nichts Sicheres (Lava, Void). */
    public static Location surface(World w, int x, int z) {
        if (w.getEnvironment() == World.Environment.NETHER) {
            return standNear(w, x, z, 64, 64);
        }
        int y = w.getHighestBlockYAt(x, z, HeightMap.MOTION_BLOCKING_NO_LEAVES);
        if (y <= w.getMinHeight()) {
            return null; // Void (End)
        }
        Block top = w.getBlockAt(x, y, z);
        if (top.getType() == Material.LAVA) {
            return null;
        }
        Location l = standNear(w, x, z, y + 1, 4);
        if (l == null && top.isLiquid() && passable(top.getRelative(0, 1, 0)) && passable(top.getRelative(0, 2, 0))) {
            l = center(w, x, y + 1, z); // auf dem Wasser schwimmen
        }
        return l;
    }

    /** Hoechster Block an der Stelle (Overworld/End/Nether-Dach). */
    public static int highestY(World w, int x, int z) {
        return w.getHighestBlockYAt(x, z, HeightMap.MOTION_BLOCKING_NO_LEAVES);
    }

    // ------------------------------------------------------------ Richtungen

    /** Waagerechte Blickrichtung (Laenge 1). */
    public static Vector forward(Player p) {
        double yaw = Math.toRadians(p.getLocation().getYaw());
        return new Vector(-Math.sin(yaw), 0, Math.cos(yaw));
    }

    /** Rechts von der Blickrichtung (Laenge 1). */
    public static Vector right(Player p) {
        Vector f = forward(p);
        return new Vector(-f.getZ(), 0, f.getX());
    }

    // ------------------------------------------------------------ Teleport

    /** Teleport mit gleicher Blickrichtung; Fallhoehe beginnt am Ziel neu. */
    public static void teleport(Player p, Location to) {
        if (to == null || !p.isOnline()) {
            return;
        }
        Location target = to.clone();
        target.setYaw(p.getLocation().getYaw());
        target.setPitch(p.getLocation().getPitch());
        if (p.isInsideVehicle()) {
            p.leaveVehicle();
        }
        p.setFallDistance(0);
        p.teleportAsync(target);
    }

    /** Laedt die Chunks um (x,z) asynchron und fuehrt danach (Main-Thread) aus. */
    private static void whenLoaded(World w, int x, int z, Runnable then) {
        List<CompletableFuture<?>> futures = new ArrayList<>();
        int cx = x >> 4;
        int cz = z >> 4;
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                futures.add(w.getChunkAtAsync(new Location(w, (cx + dx) * 16, 0, (cz + dz) * 16)));
            }
        }
        CompletableFuture.allOf(futures.toArray(new CompletableFuture<?>[0])).thenRun(then);
    }

    /** Ziel suchen, sobald die Chunks geladen sind, dann teleportieren. */
    private void findThenTeleport(Player p, World w, int x, int z, Supplier<Location> finder) {
        whenLoaded(w, x, z, () -> {
            if (!p.isOnline() || !link.isPlayWorld(w)) {
                return;
            }
            teleport(p, finder.get());
        });
    }

    private static int clampToBorder(WorldBorder border, double value, double center) {
        double half = border.getSize() / 2 - 3;
        return (int) Math.floor(Math.max(center - half, Math.min(center + half, value)));
    }

    // ------------------------------------------------------------ Effekte

    /** links/rechts/vorne/zurueck: gleiche Hoehe, sonst naechster sichere Platz. */
    public void shift(Player p, Vector direction, double distance) {
        Location from = p.getLocation();
        World w = from.getWorld();
        Location to = from.clone().add(direction.clone().multiply(distance));
        WorldBorder border = w.getWorldBorder();
        int x = clampToBorder(border, to.getX(), border.getCenter().getX());
        int z = clampToBorder(border, to.getZ(), border.getCenter().getZ());
        int y = from.getBlockY();
        findThenTeleport(p, w, x, z, () -> {
            Location l = standNear(w, x, z, y, 24);
            if (l == null) {
                l = surface(w, x, z);
            }
            if (l == null) {
                l = builds.chamber(w, x, Math.max(w.getMinHeight() + 6, Math.min(topY(w) - 4, y)), z);
            }
            return l;
        });
    }

    /** Zufaelliger Teleport im Umkreis (mind. ein Viertel des Radius weit weg). */
    public void randomTeleport(Player p, int radius) {
        randomTry(p, p.getWorld(), p.getLocation(), radius, 8);
    }

    private void randomTry(Player p, World w, Location c, int radius, int triesLeft) {
        if (triesLeft <= 0) {
            return;
        }
        double angle = random.nextDouble() * Math.PI * 2;
        double dist = radius * (0.25 + 0.75 * Math.sqrt(random.nextDouble()));
        int x = (int) Math.floor(c.getX() + Math.cos(angle) * dist);
        int z = (int) Math.floor(c.getZ() + Math.sin(angle) * dist);
        if (!w.getWorldBorder().isInside(new Location(w, x + 0.5, c.getY(), z + 0.5))) {
            randomTry(p, w, c, radius, triesLeft - 1);
            return;
        }
        whenLoaded(w, x, z, () -> {
            if (!p.isOnline() || !link.isPlayWorld(w)) {
                return;
            }
            Location l = surface(w, x, z);
            if (l == null) {
                randomTry(p, w, c, radius, triesLeft - 1);
            } else {
                teleport(p, l);
            }
        });
    }

    /** "Schluss": zum Weltspawn der Spielwelt. */
    public void toWorldSpawn(Player p) {
        World ow = link.overworld();
        if (ow == null) {
            return;
        }
        Location s = ow.getSpawnLocation();
        findThenTeleport(p, ow, s.getBlockX(), s.getBlockZ(), () -> {
            Location l = standNear(ow, s.getBlockX(), s.getBlockZ(), s.getBlockY(), 16);
            if (l == null) {
                l = surface(ow, s.getBlockX(), s.getBlockZ());
            }
            return l != null ? l : s;
        });
    }

    /** "Bett": zum eigenen Bett/Spawnpunkt, sonst Weltspawn. */
    public void toBed(Player p) {
        Location bed = p.getRespawnLocation();
        if (bed == null || !link.isPlayWorld(bed.getWorld())) {
            toWorldSpawn(p);
            return;
        }
        teleport(p, bed);
    }

    /**
     * "fliegen", "fallen", "Vorsicht": hoch ueber den hoechsten Block an der Stelle.
     * Im Nether waere das ueber dem Bedrock-Dach - dort zaehlt die eigene Hoehe.
     */
    public void up(Player p, int height) {
        Location l = p.getLocation();
        World w = l.getWorld();
        if (w.getEnvironment() == World.Environment.NETHER) {
            netherUp(p, l.getBlockY() + height);
            return;
        }
        toHeight(p, highestY(w, l.getBlockX(), l.getBlockZ()) + height);
    }

    /** Auf eine feste Hoehe (nie ueber das Weltlimit, im Nether nie ueber das Dach). */
    public void toHeight(Player p, int y) {
        Location l = p.getLocation();
        World w = l.getWorld();
        if (w.getEnvironment() == World.Environment.NETHER) {
            netherUp(p, y);
            return;
        }
        int target = Math.min(y, w.getMaxHeight() - 2);
        target = Math.max(target, l.getBlockY());
        Location to = l.clone();
        to.setY(target);
        teleport(p, to);
    }

    /** Nether: hoechste freie Stelle in der Spalte zwischen Spieler und Wunschhoehe (unter dem Dach). */
    private void netherUp(Player p, int wantedY) {
        Location l = p.getLocation();
        World w = l.getWorld();
        int limit = Math.min(wantedY, topY(w) - 1);
        for (int y = limit; y > l.getBlockY(); y--) {
            Block b = w.getBlockAt(l.getBlockX(), y, l.getBlockZ());
            if (passable(b) && passable(b.getRelative(0, 1, 0))) {
                Location to = l.clone();
                to.setY(y);
                teleport(p, to);
                return;
            }
        }
    }

    /** "runter": 10 Bloecke tiefer in eine freigeraeumte Kammer. */
    public void down(Player p, int depth) {
        Location l = p.getLocation();
        World w = l.getWorld();
        int y = Math.max(w.getMinHeight() + 6, l.getBlockY() - depth);
        teleport(p, builds.chamber(w, l.getBlockX(), y, l.getBlockZ()));
    }

    /** "Höhle": feste Hoehe (Y = -40) in eine freigeraeumte Kammer. */
    public void cave(Player p, int y) {
        Location l = p.getLocation();
        World w = l.getWorld();
        int target = Math.max(w.getMinHeight() + 6, Math.min(topY(w) - 4, y));
        teleport(p, builds.chamber(w, l.getBlockX(), target, l.getBlockZ()));
    }

    /** "Hölle": in den Nether (Koordinaten / 8), im Nether zufaellig 200 Bloecke. */
    public void toNether(Player p) {
        World nether = link.nether();
        if (nether == null) {
            return;
        }
        if (p.getWorld().equals(nether)) {
            randomTeleport(p, 200);
            return;
        }
        Location l = p.getLocation();
        WorldBorder border = nether.getWorldBorder();
        int x = clampToBorder(border, l.getX() / 8, border.getCenter().getX());
        int z = clampToBorder(border, l.getZ() / 8, border.getCenter().getZ());
        findThenTeleport(p, nether, x, z, () -> {
            for (int r = 0; r <= 12; r += 4) {
                for (int dx = -r; dx <= r; dx += 4) {
                    for (int dz = -r; dz <= r; dz += 4) {
                        if (Math.max(Math.abs(dx), Math.abs(dz)) != r) {
                            continue; // nur der Ring
                        }
                        Location s = standNear(nether, x + dx, z + dz, 64, 60);
                        if (s != null) {
                            return s;
                        }
                    }
                }
            }
            return builds.chamber(nether, x, 64, z); // notfalls eine Kammer freiraeumen
        });
    }

    /**
     * "Wasser": in die Overworld der Spielwelt (aus dem Nether Koordinaten x 8),
     * 100 Bloecke ueber dem Boden, mit zufaelligem MLG-Item in der Hand.
     */
    public void mlg(Player p, Items items) {
        World ow = link.overworld();
        if (ow == null) {
            return;
        }
        Location l = p.getLocation();
        double factor = l.getWorld().getEnvironment() == World.Environment.NETHER ? 8 : 1;
        WorldBorder border = ow.getWorldBorder();
        int x = clampToBorder(border, l.getX() * factor, border.getCenter().getX());
        int z = clampToBorder(border, l.getZ() * factor, border.getCenter().getZ());
        items.mlgItemInHand(p);
        findThenTeleport(p, ow, x, z, () -> {
            int y = Math.min(highestY(ow, x, z) + 100, ow.getMaxHeight() - 2);
            return center(ow, x, y, z);
        });
    }

    /** "Insel": kleine Erdinsel auf Y = 200 (im Nether knapp unter dem Dach). */
    public void island(Player p, int y) {
        Location l = p.getLocation();
        World w = l.getWorld();
        int top = Math.min(y, topY(w) - 4);
        teleport(p, builds.island(w, l.getBlockX(), top, l.getBlockZ()));
    }
}
