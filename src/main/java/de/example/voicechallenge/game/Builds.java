package de.example.voicechallenge.game;

import de.example.voicechallenge.ChallengeLink;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.TreeType;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.BlockState;
import org.bukkit.block.Jukebox;
import org.bukkit.block.data.Bisected;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.type.Bed;
import org.bukkit.block.data.type.Door;
import org.bukkit.block.data.type.Lantern;
import org.bukkit.block.data.type.Leaves;
import org.bukkit.entity.FallingBlock;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Alles, was Bloecke setzt. Jede Aenderung laeuft ueber {@link #canChange}:
 * nur in den Spielwelten, nie Endportal-Rahmen/Portale und (ausser bei "tot") nie Bedrock.
 */
public final class Builds {

    private static final Material[] FLOWERS = {
            Material.POPPY, Material.DANDELION, Material.CORNFLOWER, Material.OXEYE_DAISY,
            Material.AZURE_BLUET, Material.ALLIUM, Material.BLUE_ORCHID, Material.ORANGE_TULIP,
            Material.PINK_TULIP, Material.RED_TULIP, Material.WHITE_TULIP, Material.LILY_OF_THE_VALLEY};
    private static final Material[] ORES = {
            Material.COAL_ORE, Material.IRON_ORE, Material.COPPER_ORE, Material.GOLD_ORE,
            Material.REDSTONE_ORE, Material.LAPIS_ORE, Material.DIAMOND_ORE, Material.EMERALD_ORE};
    private static final Material[] DEEP_ORES = {
            Material.DEEPSLATE_COAL_ORE, Material.DEEPSLATE_IRON_ORE, Material.DEEPSLATE_COPPER_ORE,
            Material.DEEPSLATE_GOLD_ORE, Material.DEEPSLATE_REDSTONE_ORE, Material.DEEPSLATE_LAPIS_ORE,
            Material.DEEPSLATE_DIAMOND_ORE, Material.DEEPSLATE_EMERALD_ORE};
    private static final Material[] NETHER_ORES = {
            Material.NETHER_QUARTZ_ORE, Material.NETHER_GOLD_ORE, Material.ANCIENT_DEBRIS};

    private final ChallengeLink link;
    private final Random random;
    private List<Material> fallingBlocks;
    private List<Material> discs;

    public Builds(ChallengeLink link, Random random) {
        this.link = link;
        this.random = random;
    }

    // ------------------------------------------------------------ Grundlagen

    /** Darf dieser Block veraendert werden? */
    public boolean canChange(Block b, boolean allowBedrock) {
        World w = b.getWorld();
        if (!link.isPlayWorld(w) || b.getY() < w.getMinHeight() || b.getY() >= w.getMaxHeight()) {
            return false;
        }
        Material t = b.getType();
        if (t == Material.END_PORTAL_FRAME || t == Material.END_PORTAL || t == Material.END_GATEWAY) {
            return false;
        }
        return allowBedrock || t != Material.BEDROCK;
    }

    /** Setzt ein Material. physics = true fuer Fluessigkeiten/Feuer, die sich ausbreiten sollen. */
    public void set(Block b, Material m, boolean physics) {
        if (canChange(b, false)) {
            b.setType(m, physics);
        }
    }

    public void set(Block b, Material m) {
        set(b, m, false);
    }

    private void set(Block b, BlockData data) {
        if (canChange(b, false)) {
            b.setBlockData(data, false);
        }
    }

    /** Fester "Grundstein" passend zur Welt. */
    private static Material baseStone(World w, int y) {
        return switch (w.getEnvironment()) {
            case NETHER -> Material.NETHERRACK;
            case THE_END -> Material.END_STONE;
            default -> y < 0 ? Material.DEEPSLATE : Material.STONE;
        };
    }

    private static Block feet(Player p) {
        return p.getLocation().getBlock();
    }

    private static BlockFace rightOf(BlockFace face) {
        return switch (face) {
            case NORTH -> BlockFace.EAST;
            case EAST -> BlockFace.SOUTH;
            case SOUTH -> BlockFace.WEST;
            default -> BlockFace.NORTH;
        };
    }

    /** Blickrichtung auf N/O/S/W gerundet. */
    private static BlockFace facing(Player p) {
        BlockFace f = p.getFacing();
        return switch (f) {
            case NORTH, EAST, SOUTH, WEST -> f;
            default -> BlockFace.SOUTH;
        };
    }

    private static Block offset(Block origin, BlockFace forward, int f, BlockFace right, int r, int up) {
        return origin.getRelative(forward, f).getRelative(right, r).getRelative(0, up, 0);
    }

    /** Spieler genau in die Blockmitte stellen (gleiche Hoehe). */
    private static void centerPlayer(Player p) {
        Location l = p.getLocation();
        Location c = new Location(l.getWorld(), l.getBlockX() + 0.5, l.getY(), l.getBlockZ() + 0.5, l.getYaw(), l.getPitch());
        p.setVelocity(new org.bukkit.util.Vector(0, 0, 0));
        p.teleport(c);
    }

    /** Bodenblock in einer Spalte nahe y (oberster fester Block mit freiem Platz darueber). */
    private static Block groundAt(World w, int x, int y, int z) {
        for (int yy = y + 1; yy >= y - 4; yy--) {
            Block b = w.getBlockAt(x, yy, z);
            if (b.getType().isSolid() && Places.passable(b.getRelative(0, 1, 0))) {
                return b;
            }
        }
        return null;
    }

    /** Hoechste durchgehend freie Hoehe ueber dem Kopf (max. "max" Bloecke). */
    public static int freeAbove(Player p, int max) {
        Block head = feet(p).getRelative(0, 1, 0);
        int y = head.getY() + 1;
        for (int i = 1; i <= max; i++) {
            Block b = head.getRelative(0, i, 0);
            if (!b.isPassable() || b.getY() >= b.getWorld().getMaxHeight() - 1) {
                break;
            }
            y = b.getY();
        }
        return y;
    }

    // ------------------------------------------------------------ Raeume

    /** Freigeraeumte, rundum geschlossene 3x3x3-Kammer; liefert den Stehplatz in der Mitte. */
    public Location chamber(World w, int x, int y, int z) {
        Material base = baseStone(w, y);
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                for (int dy = -1; dy <= 3; dy++) {
                    Block b = w.getBlockAt(x + dx, y + dy, z + dz);
                    boolean inside = Math.abs(dx) <= 1 && Math.abs(dz) <= 1 && dy >= 0 && dy <= 2;
                    if (inside) {
                        set(b, Material.AIR);
                    } else if (!b.getType().isSolid() || b.isLiquid()) {
                        set(b, base); // Wand/Boden/Decke abdichten (keine Lava, kein Wasser)
                    }
                }
            }
        }
        return Places.center(w, x, y, z);
    }

    /** Kleine Erdinsel, Stehplatz auf Hoehe y. */
    public Location island(World w, int x, int y, int z) {
        for (int dx = -3; dx <= 3; dx++) {
            for (int dz = -3; dz <= 3; dz++) {
                int d = dx * dx + dz * dz;
                if (d <= 10) {
                    set(w.getBlockAt(x + dx, y - 1, z + dz), Material.GRASS_BLOCK);
                }
                if (d <= 5) {
                    set(w.getBlockAt(x + dx, y - 2, z + dz), Material.DIRT);
                }
                if (d <= 2) {
                    set(w.getBlockAt(x + dx, y - 3, z + dz), Material.DIRT);
                }
            }
        }
        set(w.getBlockAt(x, y - 4, z), Material.DIRT);
        set(w.getBlockAt(x, y, z), Material.AIR);
        set(w.getBlockAt(x, y + 1, z), Material.AIR);
        return Places.center(w, x, y, z);
    }

    // ------------------------------------------------------------ Loecher

    /** Oberkante dessen, worauf der Spieler steht (bei Stufe/Schnee unter den Fuessen eins hoeher). */
    private static int supportTop(Block feet) {
        return feet.isPassable() ? feet.getY() : feet.getY() + 1;
    }

    /** "tot": 3x3-Loch bis ganz unten (inkl. Bedrock) - direkt ins Void. */
    public void voidHole(Player p) {
        Block f = feet(p);
        World w = f.getWorld();
        int top = supportTop(f);
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                for (int y = w.getMinHeight(); y < top; y++) {
                    Block b = w.getBlockAt(f.getX() + dx, y, f.getZ() + dz);
                    if (!b.getType().isAir() && canChange(b, true)) {
                        b.setType(Material.AIR, false);
                    }
                }
            }
        }
        centerPlayer(p);
    }

    /** "Loch": 3x3, 10 Bloecke tief (Bedrock bleibt). */
    public void hole(Player p, int depth) {
        Block f = feet(p);
        int top = supportTop(f);
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                for (int d = 1; d <= depth; d++) {
                    set(f.getWorld().getBlockAt(f.getX() + dx, top - d, f.getZ() + dz), Material.AIR);
                }
            }
        }
        centerPlayer(p);
    }

    // ------------------------------------------------------------ Bauwerke

    /** "Wand": Bruchsteinwand 5 breit, 4 hoch, 2 Bloecke vor dir. */
    public void wall(Player p) {
        BlockFace face = facing(p);
        BlockFace right = rightOf(face);
        Block f = feet(p);
        for (int r = -2; r <= 2; r++) {
            for (int up = 0; up <= 3; up++) {
                set(offset(f, face, 2, right, r, up), Material.COBBLESTONE);
            }
        }
    }

    /** "Käfig": Glaskasten 3x3x4 um dich, innen 1x2 frei. */
    public void cage(Player p) {
        Block f = feet(p);
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                for (int dy = -1; dy <= 2; dy++) {
                    boolean inside = dx == 0 && dz == 0 && (dy == 0 || dy == 1);
                    set(f.getRelative(dx, dy, dz), inside ? Material.AIR : Material.GLASS);
                }
            }
        }
        centerPlayer(p);
    }

    /** "Haus": kleine Holzhuette (5x5) um dich, Tuer in Blickrichtung. */
    public void house(Player p) {
        BlockFace face = facing(p);
        Block f = feet(p);
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                boolean edge = Math.abs(dx) == 2 || Math.abs(dz) == 2;
                boolean corner = Math.abs(dx) == 2 && Math.abs(dz) == 2;
                set(f.getRelative(dx, -1, dz), Material.OAK_PLANKS);
                set(f.getRelative(dx, 3, dz), Material.SPRUCE_PLANKS);
                for (int dy = 0; dy <= 2; dy++) {
                    Material m = !edge ? Material.AIR : corner ? Material.OAK_LOG : Material.OAK_PLANKS;
                    set(f.getRelative(dx, dy, dz), m);
                }
            }
        }
        // Fenster in der Mitte jeder Wand (ausser an der Tuer)
        for (BlockFace side : new BlockFace[]{BlockFace.NORTH, BlockFace.EAST, BlockFace.SOUTH, BlockFace.WEST}) {
            if (side != face) {
                set(f.getRelative(side, 2).getRelative(0, 1, 0), Material.GLASS);
            }
        }
        Block lower = f.getRelative(face, 2);
        placeDoor(lower, face);
        // Laterne an der Decke
        Lantern lantern = (Lantern) Material.LANTERN.createBlockData();
        lantern.setHanging(true);
        set(f.getRelative(0, 2, 0), lantern);
        centerPlayer(p);
    }

    private void placeDoor(Block lower, BlockFace face) {
        Door bottom = (Door) Material.OAK_DOOR.createBlockData();
        bottom.setFacing(face);
        bottom.setHalf(Bisected.Half.BOTTOM);
        bottom.setHinge(Door.Hinge.LEFT);
        Door top = (Door) bottom.clone();
        top.setHalf(Bisected.Half.TOP);
        set(lower, bottom);
        set(lower.getRelative(0, 1, 0), top);
    }

    /** "Tür": Holztuer 2 Bloecke vor dir. */
    public void door(Player p) {
        BlockFace face = facing(p);
        Block lower = feet(p).getRelative(face, 2);
        Block below = lower.getRelative(0, -1, 0);
        if (!Places.solidGround(below)) {
            set(below, Material.OAK_PLANKS);
        }
        placeDoor(lower, face);
    }

    /** "Turm": 3x3-Turm, 10 hoch - du stehst oben drauf. */
    public Location tower(Player p, int height) {
        Block f = feet(p);
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                for (int dy = 0; dy < height; dy++) {
                    set(f.getRelative(dx, dy, dz), Material.STONE_BRICKS);
                }
                boolean corner = dx != 0 && dz != 0;
                set(f.getRelative(dx, height, dz), corner ? Material.STONE_BRICKS : Material.AIR);
                set(f.getRelative(dx, height + 1, dz), Material.AIR);
            }
        }
        return Places.center(f.getWorld(), f.getX(), f.getY() + height, f.getZ());
    }

    /** "Berg": 1x1-Erdsaeule, 10 hoch - du stehst oben drauf. */
    public Location pillar(Player p, int height) {
        Block f = feet(p);
        for (int dy = 0; dy < height; dy++) {
            set(f.getRelative(0, dy, 0), dy == height - 1 ? Material.GRASS_BLOCK : Material.DIRT);
        }
        set(f.getRelative(0, height, 0), Material.AIR);
        set(f.getRelative(0, height + 1, 0), Material.AIR);
        return Places.center(f.getWorld(), f.getX(), f.getY() + height, f.getZ());
    }

    /** "Brücke": 20 lang, 3 breit, mit Zaun an den Seiten. */
    public void bridge(Player p, int length) {
        BlockFace face = facing(p);
        BlockFace right = rightOf(face);
        Block f = feet(p);
        for (int i = 1; i <= length; i++) {
            for (int r = -1; r <= 1; r++) {
                set(offset(f, face, i, right, r, -1), Material.OAK_PLANKS);
            }
            for (int r : new int[]{-2, 2}) {
                set(offset(f, face, i, right, r, -1), Material.OAK_PLANKS);
                Block fence = offset(f, face, i, right, r, 0);
                if (Places.passable(fence)) {
                    set(fence, Material.OAK_FENCE);
                }
            }
        }
    }

    /** "Insel" siehe {@link #island}, "Kissen": Bett rechts neben dir. */
    public void bed(Player p) {
        BlockFace face = facing(p);
        BlockFace right = rightOf(face);
        Block foot = feet(p).getRelative(right, 2);
        Block head = foot.getRelative(face, 1);
        for (Block b : new Block[]{foot, head}) {
            Block below = b.getRelative(0, -1, 0);
            if (!Places.solidGround(below)) {
                set(below, Material.OAK_PLANKS);
            }
        }
        Bed footData = (Bed) Material.RED_BED.createBlockData();
        footData.setFacing(face);
        footData.setPart(Bed.Part.FOOT);
        Bed headData = (Bed) footData.clone();
        headData.setPart(Bed.Part.HEAD);
        set(head, headData);
        set(foot, footData);
    }

    /** "Falle": Druckplatte mit TNT darunter, 2 Bloecke vor dir. */
    public void trap(Player p) {
        Block plate = feet(p).getRelative(facing(p), 2);
        set(plate.getRelative(0, -1, 0), Material.TNT);
        set(plate, Material.STONE_PRESSURE_PLATE);
    }

    /** "Musik": Plattenspieler mit laufender Schallplatte neben dir. */
    public void jukebox(Player p) {
        if (discs == null) {
            discs = new ArrayList<>();
            for (Material m : Material.values()) {
                if (!m.isLegacy() && m.isItem() && m.name().startsWith("MUSIC_DISC_")) {
                    discs.add(m);
                }
            }
        }
        Block b = feet(p).getRelative(rightOf(facing(p)), 2);
        if (!canChange(b, false) || discs.isEmpty()) {
            return;
        }
        b.setType(Material.JUKEBOX, false);
        BlockState state = b.getState();
        if (state instanceof Jukebox jukebox) {
            jukebox.setRecord(new ItemStack(discs.get(random.nextInt(discs.size()))));
            jukebox.update(true, false);
        }
        if (b.getState() instanceof Jukebox placed && !placed.isPlaying()) {
            placed.startPlaying();
        }
    }

    /** "Penis": Skulptur aus Bloecken rechts neben dir (Vorderansicht zeigt zu dir). */
    public void sculpture(Player p) {
        String[] rows = {          // von oben nach unten, Spalten = entlang deiner Blickrichtung
                "..HHH..",
                ".HHHHH.",
                "..BBB..",
                "..BBB..",
                "..BBB..",
                "..BBB..",
                "..BBB..",
                "..BBB..",
                "BBBBBBB",
                "BBB.BBB",
                "BBB.BBB"};
        BlockFace face = facing(p);
        BlockFace right = rightOf(face);
        Block f = feet(p);
        for (int row = 0; row < rows.length; row++) {
            int up = rows.length - 1 - row;
            for (int col = 0; col < rows[row].length(); col++) {
                char c = rows[row].charAt(col);
                if (c == '.') {
                    continue;
                }
                Material m = c == 'H' ? Material.RED_TERRACOTTA : Material.PINK_TERRACOTTA;
                for (int depth = 3; depth <= 4; depth++) {
                    set(offset(f, face, col - 3, right, depth, up), m);
                }
            }
        }
    }

    // ------------------------------------------------------------ Boden & Umgebung

    /** Boden in einem Radius ersetzen ("Eis", "Glas"). */
    public void floor(Player p, Material m, int radius) {
        Block f = feet(p);
        World w = f.getWorld();
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                if (dx * dx + dz * dz > radius * radius + 1) {
                    continue;
                }
                Block g = groundAt(w, f.getX() + dx, f.getY() - 1, f.getZ() + dz);
                if (g != null) {
                    set(g, m);
                }
            }
        }
    }

    /** "reich": genau 3x3 Bloecke unter dir. */
    public void floor3x3(Player p, Material m) {
        Block f = feet(p);
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                set(f.getRelative(dx, -1, dz), m);
            }
        }
    }

    /** "Gras": Boden um dich wird zu Gras. */
    public void grass(Player p) {
        floor(p, Material.GRASS_BLOCK, 4);
    }

    /** "Blume": Blumen wachsen um dich (Boden darunter wird Gras). */
    public void flowers(Player p) {
        Block f = feet(p);
        World w = f.getWorld();
        for (int dx = -4; dx <= 4; dx++) {
            for (int dz = -4; dz <= 4; dz++) {
                if (dx * dx + dz * dz > 17 || random.nextInt(100) >= 45) {
                    continue;
                }
                Block g = groundAt(w, f.getX() + dx, f.getY() - 1, f.getZ() + dz);
                if (g == null || !g.getRelative(0, 1, 0).getType().isAir()) {
                    continue;
                }
                set(g, Material.GRASS_BLOCK);
                set(g.getRelative(0, 1, 0), FLOWERS[random.nextInt(FLOWERS.length)]);
            }
        }
    }

    /** "Schnee": Schneeschicht im Umkreis. */
    public void snow(Player p, int radius) {
        Block f = feet(p);
        World w = f.getWorld();
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                if (dx * dx + dz * dz > radius * radius + 1) {
                    continue;
                }
                Block g = groundAt(w, f.getX() + dx, f.getY() - 1, f.getZ() + dz);
                if (g != null && g.getType().isOccluding() && g.getRelative(0, 1, 0).getType().isAir()) {
                    set(g.getRelative(0, 1, 0), Material.SNOW);
                }
            }
        }
    }

    /** "Netz": Spinnweben um dich herum (Fuss- und Kopfhoehe). */
    public void cobwebs(Player p) {
        Block f = feet(p);
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                for (int dy = 0; dy <= 1; dy++) {
                    Block b = f.getRelative(dx, dy, dz);
                    if (Places.passable(b)) {
                        set(b, Material.COBWEB);
                    }
                }
            }
        }
    }

    /** "Licht": Fackeln im Umkreis. */
    public void torches(Player p, int radius) {
        Block f = feet(p);
        World w = f.getWorld();
        for (int dx = -radius; dx <= radius; dx += 3) {
            for (int dz = -radius; dz <= radius; dz += 3) {
                if ((dx == 0 && dz == 0) || dx * dx + dz * dz > radius * radius + 2) {
                    continue;
                }
                Block g = groundAt(w, f.getX() + dx, f.getY() - 1, f.getZ() + dz);
                if (g != null && g.getType().isOccluding() && g.getRelative(0, 1, 0).getType().isAir()) {
                    set(g.getRelative(0, 1, 0), Material.TORCH);
                }
            }
        }
    }

    /** "Meer": 5x5 Wasser um dich. */
    public void sea(Player p) {
        Block f = feet(p);
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                Block b = f.getRelative(dx, 0, dz);
                if (Places.passable(b)) {
                    set(b, Material.WATER, true);
                }
            }
        }
    }

    /** "Lava": eine Lavaquelle direkt neben dir. */
    public void lavaNext(Player p) {
        Block f = feet(p);
        BlockFace[] faces = {BlockFace.NORTH, BlockFace.EAST, BlockFace.SOUTH, BlockFace.WEST};
        int start = random.nextInt(4);
        Block target = f.getRelative(faces[start]);
        for (int i = 0; i < 4; i++) {
            Block b = f.getRelative(faces[(start + i) % 4]);
            if (Places.passable(b)) {
                target = b;
                break;
            }
        }
        set(target, Material.LAVA, true);
    }

    /** "Kreis": Feuerring (Radius 3) um dich. */
    public void fireRing(Player p, int radius) {
        Block f = feet(p);
        World w = f.getWorld();
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                double d = Math.sqrt(dx * dx + dz * dz);
                if (Math.abs(d - radius) > 0.5) {
                    continue;
                }
                igniteAbove(groundAt(w, f.getX() + dx, f.getY() - 1, f.getZ() + dz));
            }
        }
    }

    /** "Feuer": Feuer dicht um dich herum. */
    public void fireAround(Player p) {
        Block f = feet(p);
        World w = f.getWorld();
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                if ((dx == 0 && dz == 0) || random.nextInt(100) >= 65) {
                    continue;
                }
                igniteAbove(groundAt(w, f.getX() + dx, f.getY() - 1, f.getZ() + dz));
            }
        }
    }

    private void igniteAbove(Block ground) {
        if (ground == null) {
            return;
        }
        Block above = ground.getRelative(0, 1, 0);
        if (above.getType().isAir()) {
            set(above, Material.FIRE, true);
        }
    }

    /** "Erz": zufaelliges Erz direkt neben dir. */
    public void oreNext(Player p) {
        Block f = feet(p);
        World w = f.getWorld();
        Material[] pool = w.getEnvironment() == World.Environment.NETHER ? NETHER_ORES : f.getY() < 0 ? DEEP_ORES : ORES;
        BlockFace[] faces = {BlockFace.NORTH, BlockFace.EAST, BlockFace.SOUTH, BlockFace.WEST};
        set(f.getRelative(faces[random.nextInt(4)]), pool[random.nextInt(pool.length)]);
    }

    /** "Baum": ein Baum waechst rechts neben dir. */
    public void tree(Player p) {
        Block f = feet(p);
        World w = f.getWorld();
        Block spot = f.getRelative(rightOf(facing(p)), 3);
        Block ground = groundAt(w, spot.getX(), spot.getY() - 1, spot.getZ());
        if (ground != null) {
            spot = ground.getRelative(0, 1, 0);
        }
        if (!canChange(spot, false)) {
            return;
        }
        set(spot.getRelative(0, -1, 0), Material.GRASS_BLOCK);
        Location at = spot.getLocation();
        if (w.generateTree(at, random, TreeType.TREE) || w.generateTree(at, random, TreeType.BIRCH)) {
            return;
        }
        // kein Platz fuer einen normalen Baum: kleiner Baum von Hand
        Leaves leaves = (Leaves) Material.OAK_LEAVES.createBlockData();
        leaves.setPersistent(true);
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                for (int dy = 3; dy <= 5; dy++) {
                    if (Math.abs(dx) + Math.abs(dz) + (dy == 5 ? 2 : 0) <= 3) {
                        Block b = spot.getRelative(dx, dy, dz);
                        if (Places.passable(b)) {
                            set(b, leaves);
                        }
                    }
                }
            }
        }
        for (int dy = 0; dy <= 4; dy++) {
            set(spot.getRelative(0, dy, 0), Material.OAK_LOG);
        }
    }

    // ------------------------------------------------------------ Fallende Bloecke

    /** "Sand"/"Kies": Bloecke fallen auf dich (kein Schaden, aber du wirst verschuettet). */
    public void dropBlocks(Player p, Material m, int count) {
        Block f = feet(p);
        int top = freeAbove(p, 3 + count);
        for (int i = 0; i < count; i++) {
            int y = top - i;
            if (y <= f.getY() + 1) {
                break;
            }
            Location at = new Location(f.getWorld(), f.getX() + 0.5, y, f.getZ() + 0.5);
            if (link.isPlayWorld(at.getWorld())) {
                f.getWorld().spawnFallingBlock(at, m.createBlockData());
            }
        }
    }

    /** "Amboss": faellt aus ca. 8 Bloecken auf dich (etwa 6-7 Herzen Schaden). */
    public void anvil(Player p) {
        Block f = feet(p);
        int y = freeAbove(p, 7);
        FallingBlock fb = f.getWorld().spawnFallingBlock(
                new Location(f.getWorld(), f.getX() + 0.5, y, f.getZ() + 0.5), Material.ANVIL.createBlockData());
        fb.setHurtEntities(true);
        fb.setDamagePerBlock(2f);
        fb.setMaxDamage(40);
    }

    /** "Minecraft": zufaelliger Block faellt vom Himmel auf dich. */
    public void randomFallingBlock(Player p) {
        Block f = feet(p);
        World w = f.getWorld();
        if (fallingBlocks == null) {
            fallingBlocks = new ArrayList<>();
            for (Material m : Material.values()) {
                if (!m.isLegacy() && m.isBlock() && m.isItem() && m.isSolid() && m.isOccluding()
                        && w.isEnabled(m.asItemType()) && !blocked(m)) {
                    fallingBlocks.add(m);
                }
            }
        }
        if (fallingBlocks.isEmpty()) {
            return;
        }
        Material m = fallingBlocks.get(random.nextInt(fallingBlocks.size()));
        int y = freeAbove(p, 15);
        FallingBlock fb = w.spawnFallingBlock(new Location(w, f.getX() + 0.5, y, f.getZ() + 0.5), m.createBlockData());
        fb.setHurtEntities(true);
        fb.setDamagePerBlock(1f);
        fb.setMaxDamage(10);
    }

    private static boolean blocked(Material m) {
        String n = m.name();
        return n.contains("COMMAND") || n.contains("STRUCTURE") || n.contains("JIGSAW") || n.contains("BEDROCK")
                || n.contains("SPAWNER") || n.contains("REINFORCED") || n.contains("BARRIER") || n.startsWith("TEST")
                || n.contains("VAULT") || n.contains("INFESTED");
    }
}
