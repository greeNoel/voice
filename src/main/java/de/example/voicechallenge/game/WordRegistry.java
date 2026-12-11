package de.example.voicechallenge.game;

import de.example.voicechallenge.ChallengeLink;
import de.example.voicechallenge.Messages;
import de.example.voicechallenge.Settings;
import de.example.voicechallenge.WordKeys;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.Bat;
import org.bukkit.entity.Bee;
import org.bukkit.entity.Blaze;
import org.bukkit.entity.Cat;
import org.bukkit.entity.Chicken;
import org.bukkit.entity.Cod;
import org.bukkit.entity.Cow;
import org.bukkit.entity.Enderman;
import org.bukkit.entity.Frog;
import org.bukkit.entity.Goat;
import org.bukkit.entity.Guardian;
import org.bukkit.entity.Horse;
import org.bukkit.entity.IronGolem;
import org.bukkit.entity.Panda;
import org.bukkit.entity.Phantom;
import org.bukkit.entity.Pig;
import org.bukkit.entity.Pillager;
import org.bukkit.entity.Player;
import org.bukkit.entity.PolarBear;
import org.bukkit.entity.Sheep;
import org.bukkit.entity.Silverfish;
import org.bukkit.entity.Skeleton;
import org.bukkit.entity.Slime;
import org.bukkit.entity.Spider;
import org.bukkit.entity.Villager;
import org.bukkit.entity.Vindicator;
import org.bukkit.entity.Warden;
import org.bukkit.entity.Witch;
import org.bukkit.entity.Wither;
import org.bukkit.entity.Wolf;
import org.bukkit.entity.Zombie;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.function.Consumer;

import static de.example.voicechallenge.game.Fx.potion;
import static org.bukkit.potion.PotionEffectType.*;

/**
 * Alle 204 Woerter mit ihrer Wirkung - in der Reihenfolge der Liste.
 * {@code each(...)} wirkt auf jeden getroffenen Spieler, {@code once(...)} genau einmal
 * (Wetter, Uhrzeit, Spieltempo, Tauschen ...).
 */
public final class WordRegistry {

    private final Map<String, Word> words = new LinkedHashMap<>();
    private final Map<String, String> byNormalized = new HashMap<>();
    private final Set<String> disabled;
    private final Random random;
    private final Messages messages;
    private final Plugin plugin;

    private final LastingEffects lasting;
    private final Places places;
    private final Builds builds;
    private final Mobs mobs;
    private final Items items;
    private final Fx fx;

    public WordRegistry(Plugin plugin, ChallengeLink link, LastingEffects lasting, Messages messages,
                        Settings settings, Random random) {
        this.plugin = plugin;
        this.messages = messages;
        this.disabled = settings.disabled;
        this.random = random;
        this.lasting = lasting;
        this.builds = new Builds(link, random);
        this.places = new Places(link, builds, random);
        this.mobs = new Mobs(plugin, random);
        this.items = new Items(random);
        this.fx = new Fx(plugin, link, random);
        registerAll();
    }

    // ------------------------------------------------------------ Zugriff

    public Word get(String key) {
        return words.get(key);
    }

    /** Wort aus Chat/Config (egal ob "Hölle", "hölle" oder "hoelle"). */
    public Word byNormalized(String normalized) {
        String key = byNormalized.get(normalized);
        return key == null ? null : words.get(key);
    }

    public boolean isActive(Word w) {
        return !disabled.contains(WordKeys.normalize(w.name()));
    }

    /** Aktive Woerter: Schluessel -> Name (fuer die Spracherkennung). */
    public Map<String, String> activeWords() {
        Map<String, String> out = new LinkedHashMap<>();
        for (Word w : words.values()) {
            if (isActive(w)) {
                out.put(w.key(), w.name());
            }
        }
        return out;
    }

    public Collection<Word> all() {
        return Collections.unmodifiableCollection(words.values());
    }

    // ------------------------------------------------------------ Aufbau

    private void each(String name, Consumer<Player> action) {
        add(name, false, ctx -> ctx.each(action));
    }

    private void once(String name, Consumer<Ctx> action) {
        add(name, true, action);
    }

    private void add(String name, boolean global, Consumer<Ctx> effect) {
        String key = WordKeys.key(name);
        if (words.put(key, new Word(name, key, global, effect)) != null) {
            throw new IllegalStateException("Wort doppelt: " + name);
        }
        byNormalized.put(WordKeys.normalize(name), key);
    }

    private void give(Player p, Material m, int amount) {
        items.give(p, new ItemStack(m, amount));
    }

    private void registerAll() {
        // ============================================================ Bewegung
        each("hoch", p -> {
            potion(p, JUMP_BOOST, 45, 9);
            potion(p, LEVITATION, 45, 4);
        });
        each("runter", p -> places.down(p, 10));
        each("springen", p -> potion(p, JUMP_BOOST, 30, 9));
        once("schnell", c -> lasting.faster());
        once("langsam", c -> lasting.slow());
        each("links", p -> places.shift(p, Places.right(p).multiply(-1), 20));
        each("rechts", p -> places.shift(p, Places.right(p), 20));
        each("vorne", p -> places.shift(p, Places.forward(p), 30));
        each("zurück", p -> places.shift(p, Places.forward(p).multiply(-1), 30));
        each("weg", p -> places.randomTeleport(p, 500));
        each("egal", p -> places.randomTeleport(p, 50));
        each("neu", p -> places.randomTeleport(p, 1000));
        each("Schluss", places::toWorldSpawn);
        each("Bett", places::toBed);
        each("fliegen", p -> places.up(p, 100));
        each("schweben", p -> potion(p, SLOW_FALLING, 30, 0));
        each("fallen", p -> places.up(p, 30));
        each("Rakete", p -> Fx.launch(p, new Vector(fx.spread(0.15), 3.5, fx.spread(0.15))));
        each("werfen", p -> {
            Vector v = p.getLocation().getDirection().multiply(3.0);
            v.setY(Math.max(v.getY(), 0.7));
            Fx.launch(p, v);
        });
        each("los", p -> Fx.launch(p, Places.forward(p).multiply(1.4).setY(0.45)));
        each("drehen", p -> p.setRotation(p.getLocation().getYaw() + 180f, p.getLocation().getPitch()));
        each("stopp", p -> lasting.freeze(p, 5));
        each("warte", p -> lasting.freeze(p, 3));
        each("laufen", p -> potion(p, SPEED, 60, 0));
        each("Hölle", places::toNether);
        each("Höhle", p -> places.cave(p, -40));
        each("Himmel", p -> places.toHeight(p, 300));
        each("Insel", p -> places.island(p, 200));
        once("tauschen", this::swap);
        once("zusammen", this::together);
        each("Wind", p -> Fx.launch(p, fx.randomHorizontal().multiply(2.2).setY(0.5)));
        each("okay", p -> Fx.launch(p, new Vector(0, 0.65, 0)));

        // ============================================================ Mobs
        each("Zombie", p -> mobs.spawn(p, Zombie.class, 3, Mobs.angryAt(p)));
        each("Skelett", p -> mobs.spawn(p, Skeleton.class, 2, Mobs.angryAt(p)));
        each("Spinne", p -> mobs.spawn(p, Spider.class, 3, Mobs.angryAt(p)));
        each("Hexe", p -> mobs.spawn(p, Witch.class, 1, Mobs.angryAt(p)));
        each("Achtung", mobs::creeperBehind);
        each("Kuh", p -> mobs.spawn(p, Cow.class, 5, null));
        each("Schwein", p -> mobs.spawn(p, Pig.class, 5, null));
        each("Huhn", p -> mobs.spawn(p, Chicken.class, 10, null));
        each("Schaf", p -> mobs.spawn(p, Sheep.class, 5, null));
        each("Pferd", p -> mobs.spawn(p, Horse.class, 1, 3, h -> {
            h.setAdult();
            h.setTamed(true);
            h.setOwner(p);
            h.getInventory().setSaddle(new ItemStack(Material.SADDLE));
        }));
        each("Hund", p -> mobs.spawn(p, Wolf.class, 1, w -> {
            w.setTamed(true);
            w.setOwner(p);
        }));
        each("Katze", p -> mobs.spawn(p, Cat.class, 1, c -> {
            c.setTamed(true);
            c.setOwner(p);
        }));
        each("Bienen", p -> mobs.spawnAir(p, Bee.class, 5, b -> {
            b.setAnger(20 * 60);
            b.setTarget(p);
        }));
        each("Wolf", p -> mobs.spawn(p, Wolf.class, 3, w -> {
            w.setAngry(true);
            w.setTarget(p);
        }));
        each("Fisch", p -> mobs.spawn(p, Cod.class, 10, 1, null));
        each("Geist", p -> mobs.spawnAir(p, Phantom.class, 3, Mobs.angryAt(p)));
        each("Drache", mobs::dragon);
        each("Monster", p -> mobs.randomMonsters(p, 5));
        each("heiß", p -> mobs.spawn(p, Blaze.class, 2, Mobs.angryAt(p)));
        each("Schleim", p -> mobs.spawn(p, Slime.class, 1, 3, s -> {
            s.setSize(4);
            s.setTarget(p);
        }));
        each("Golem", p -> mobs.spawn(p, IronGolem.class, 1, 3, g -> {
            g.setPlayerCreated(false);
            g.setTarget(p);
        }));
        each("Dorf", p -> mobs.spawn(p, Villager.class, 3, null));
        each("Händler", mobs::trader);
        each("Ratte", p -> mobs.spawn(p, Silverfish.class, 10, 1, Mobs.angryAt(p)));
        each("Fledermaus", p -> mobs.spawnAir(p, Bat.class, 20, null));
        each("Hai", p -> mobs.spawn(p, Guardian.class, 2, Mobs.angryAt(p)));
        each("Pirat", p -> mobs.spawn(p, Pillager.class, 3, Mobs.angryAt(p)));
        each("Ritter", p -> mobs.spawn(p, Vindicator.class, 2, Mobs.angryAt(p)));
        each("Gespenst", mobs::ghast);
        each("Ziege", p -> mobs.spawn(p, Goat.class, 1, g ->
                Bukkit.getScheduler().runTaskLater(plugin, () -> {
                    if (g.isValid() && p.isOnline()) {
                        g.ram(p);
                    }
                }, 10L)));
        each("Frosch", p -> mobs.spawn(p, Frog.class, 5, 1, null));
        each("Bär", p -> mobs.spawn(p, PolarBear.class, 1, Mobs.angryAt(p)));
        each("Panda", p -> mobs.spawn(p, Panda.class, 1, null));
        each("leise", p -> mobs.spawn(p, Warden.class, 1, 3, null));
        each("Mann", p -> mobs.spawn(p, Enderman.class, 1, 3, null));
        each("Krieg", p -> {
            mobs.spawn(p, Zombie.class, 10, Mobs.angryAt(p));
            mobs.spawn(p, Skeleton.class, 5, Mobs.angryAt(p));
        });
        each("Hilfe", p -> mobs.spawn(p, IronGolem.class, 1, 3, g -> g.setPlayerCreated(true)));
        each("Gefahr", p -> {
            mobs.spawn(p, Blaze.class, 1, Mobs.angryAt(p));
            mobs.spawn(p, Witch.class, 1, Mobs.angryAt(p));
        });
        each("Boss", p -> mobs.spawn(p, Wither.class, 1, 4, null));
        each("irgendwie", p -> p.getWorld().spawn(p.getLocation(), Enderman.class));

        // ============================================================ Effekte
        each("blind", p -> potion(p, BLINDNESS, 10, 0));
        each("dunkel", p -> potion(p, DARKNESS, 15, 0));
        each("hell", p -> potion(p, NIGHT_VISION, 120, 0));
        each("krank", p -> potion(p, NAUSEA, 15, 0));
        each("Gift", p -> potion(p, POISON, 10, 1));
        each("Hunger", p -> potion(p, HUNGER, 30, 2));
        each("essen", p -> mobs.spawn(p, Pig.class, 1, null));
        each("trinken", fx::randomPotion);
        each("müde", p -> potion(p, MINING_FATIGUE, 30, 0));
        each("stark", p -> potion(p, STRENGTH, 30, 1));
        each("schwach", p -> potion(p, WEAKNESS, 30, 0));
        each("heilen", Fx::heal);
        each("Leben", p -> potion(p, ABSORPTION, 120, 1));
        each("sterben", p -> p.setHealth(1.0));
        each("tot", builds::voidHole);
        each("Glück", p -> {
            potion(p, LUCK, 300, 0);
            give(p, Material.DIAMOND, 1);
        });
        each("Pech", p -> {
            potion(p, UNLUCK, 300, 0);
            items.deleteRandom(p);
        });
        each("unsichtbar", p -> potion(p, INVISIBILITY, 30, 0));
        each("leuchten", p -> potion(p, GLOWING, 60, 0));
        each("kalt", p -> lasting.chill(p, 10, true));
        each("warm", p -> potion(p, FIRE_RESISTANCE, 60, 0));
        each("brennen", p -> p.setFireTicks(5 * 20));
        each("schlafen", p -> {
            potion(p, BLINDNESS, 5, 0);
            potion(p, SLOWNESS, 5, 2);
        });
        each("wach", p -> {
            potion(p, SPEED, 15, 0);
            potion(p, HASTE, 15, 0);
        });
        each("Pause", Fx::clearEffects);
        each("Zauber", fx::randomEffect);
        each("atmen", p -> potion(p, WATER_BREATHING, 60, 0));
        each("Herz", p -> p.damage(2.0));
        each("cool", p -> lasting.chill(p, 5, false));
        each("krass", p -> potion(p, SPEED, 5, 3));
        each("Angst", Fx::scare);
        each("lustig", Fx::goatScream);
        each("Spiel", p -> lasting.adventure(p, 10));
        each("klein", p -> lasting.scale(p, -1));
        each("groß", p -> lasting.scale(p, 1));

        // ============================================================ Items
        each("Diamant", p -> give(p, Material.DIAMOND, 1));
        each("Gold", p -> give(p, Material.GOLD_INGOT, 5));
        each("Eisen", p -> give(p, Material.IRON_INGOT, 5));
        each("Holz", p -> give(p, Material.OAK_LOG, 16));
        each("Stein", p -> give(p, Material.COBBLESTONE, 32));
        each("Brot", p -> give(p, Material.BREAD, 5));
        each("Apfel", p -> give(p, Material.GOLDEN_APPLE, 1));
        each("Kuchen", p -> give(p, Material.CAKE, 1));
        each("Pizza", p -> give(p, Material.PUMPKIN_PIE, 3));
        each("Schwert", p -> give(p, Material.IRON_SWORD, 1));
        each("Axt", p -> give(p, Material.STONE_AXE, 1));
        each("Werkzeug", items::randomTool);
        each("Bogen", p -> {
            give(p, Material.BOW, 1);
            give(p, Material.ARROW, 16);
        });
        each("Schild", p -> give(p, Material.SHIELD, 1));
        each("Rüstung", items::randomArmor);
        each("Helm", p -> give(p, Material.LEATHER_HELMET, 1));
        each("Schuhe", p -> give(p, Material.LEATHER_BOOTS, 1));
        each("Boot", p -> give(p, Material.OAK_BOAT, 1));
        each("Eimer", p -> give(p, Material.WATER_BUCKET, 1));
        each("Fackel", p -> give(p, Material.TORCH, 16));
        each("Schatz", items::treasure);
        each("Geschenk", items::randomItem);
        each("Geld", p -> give(p, Material.EMERALD, 5));
        each("Buch", items::enchantedBook);
        each("Karte", p -> give(p, Material.MAP, 1));
        each("Uhr", p -> give(p, Material.CLOCK, 1));
        each("Kompass", p -> give(p, Material.COMPASS, 1));
        each("Perle", p -> give(p, Material.ENDER_PEARL, 1));
        each("Feuerwerk", p -> give(p, Material.FIREWORK_ROCKET, 5));
        each("Milch", p -> give(p, Material.MILK_BUCKET, 1));
        each("Mist", p -> give(p, Material.DIRT, 64));
        each("danke", p -> give(p, Material.GOLDEN_CARROT, 1));
        each("bitte", items::randomFood);
        each("ja", items::randomItem);
        each("Müll", items::deleteRandom);
        each("verlieren", items::dropAll);
        each("Tasche", items::shuffleHotbar);
        each("Hand", items::dropHand);
        each("gewonnen", p -> {
            give(p, Material.EMERALD, 10);
            fx.fireworks(p, 5);
        });
        each("verloren", p -> {
            p.setLevel(0);
            p.setExp(0f);
        });
        each("Level", p -> p.giveExpLevels(5));
        each("Punkte", p -> p.giveExp(100));
        each("farmen", items::starterKit);

        // ============================================================ Welt & Bloecke
        each("Loch", p -> builds.hole(p, 10));
        each("Wand", builds::wall);
        each("Käfig", builds::cage);
        each("Lava", builds::lavaNext);
        each("Sand", p -> builds.dropBlocks(p, Material.SAND, 3));
        each("Kies", p -> builds.dropBlocks(p, Material.GRAVEL, 3));
        each("Baum", builds::tree);
        each("Blume", builds::flowers);
        each("Gras", builds::grass);
        each("Eis", p -> builds.floor(p, Material.ICE, 2));
        each("Schnee", p -> builds.snow(p, 5));
        each("Netz", builds::cobwebs);
        each("Brücke", p -> builds.bridge(p, 20));
        each("Turm", p -> Places.teleport(p, builds.tower(p, 10)));
        each("Glas", p -> builds.floor(p, Material.GLASS, 2));
        each("reich", p -> builds.floor3x3(p, Material.GOLD_BLOCK));
        each("Erz", builds::oreNext);
        each("Kissen", builds::bed);
        each("Licht", p -> builds.torches(p, 6));
        each("Tür", builds::door);
        each("Falle", builds::trap);
        each("Kreis", p -> builds.fireRing(p, 3));
        each("Berg", p -> Places.teleport(p, builds.pillar(p, 10)));
        each("Meer", builds::sea);
        each("Wasser", p -> places.mlg(p, items));
        each("Haus", builds::house);
        each("Minecraft", builds::randomFallingBlock);
        each("Musik", builds::jukebox);
        each("Penis", builds::sculpture);

        // ============================================================ Wetter & Zeit
        once("Regen", c -> fx.rain());
        once("Sonne", c -> fx.clearWeather());
        once("Gewitter", c -> fx.thunder());
        each("Blitz", p -> p.getWorld().strikeLightning(p.getLocation()));
        once("Nacht", c -> fx.setTime(18000));
        once("Tag", c -> fx.setTime(6000));
        once("morgen", c -> fx.setTime(0));
        once("Abend", c -> fx.setTime(12000));
        once("Zeit", c -> fx.addTime(12000));
        once("Sturm", c -> {
            fx.thunder();
            c.each(p -> fx.lightningAround(p, 5));
        });
        once("Wetter", c -> fx.randomWeather());

        // ============================================================ Chaos
        each("Bombe", fx::tnt);
        each("boom", p -> fx.explode(p, 2f, 2));
        each("Explosion", p -> fx.explode(p, 4f, 4));
        each("Feuer", builds::fireAround);
        each("Meteor", fx::meteor);
        each("Pfeil", fx::arrowRain);
        each("Amboss", builds::anvil);
        once("Chaos", this::chaos);
        each("nein", fx::randomEffect);
        each("Vorsicht", p -> places.up(p, 20));
        each("Spaß", p -> fx.fireworks(p, 5));
        each("Party", p -> {
            fx.fireworks(p, 10);
            potion(p, NIGHT_VISION, 60, 0);
        });
        each("Schaden", p -> p.damage(4.0));
        each("Frieden", p -> Fx.removeMonsters(p, 30));
    }

    // ------------------------------------------------------------ Sonderfaelle

    /** "tauschen": Sprecher tauscht die Position mit einem Mitspieler. */
    private void swap(Ctx c) {
        Player partner = randomOther(c.players(), c.speaker());
        if (partner == null) {
            return;
        }
        Location a = c.speaker().getLocation();
        Location b = partner.getLocation();
        Places.teleport(c.speaker(), b);
        Places.teleport(partner, a);
    }

    /**
     * "zusammen": SELF = Sprecher zu einem Mitspieler,
     * BOTH/OTHER = alle Getroffenen zum Sprecher.
     */
    private void together(Ctx c) {
        if (c.mode() == Settings.Target.SELF) {
            Player other = randomOther(c.players(), c.speaker());
            if (other != null) {
                Places.teleport(c.speaker(), other.getLocation());
            }
            return;
        }
        Location at = c.speaker().getLocation();
        for (Player p : c.targets()) {
            if (!p.equals(c.speaker())) {
                Places.teleport(p, at);
            }
        }
    }

    private Player randomOther(List<Player> players, Player not) {
        List<Player> others = new ArrayList<>();
        for (Player p : players) {
            if (!p.equals(not)) {
                others.add(p);
            }
        }
        return others.isEmpty() ? null : others.get(random.nextInt(others.size()));
    }

    /** "Chaos": 3 zufaellige andere aktive Woerter gleichzeitig. */
    private void chaos(Ctx c) {
        List<Word> pool = new ArrayList<>();
        for (Word w : words.values()) {
            if (isActive(w) && !w.key().equals("chaos")) {
                pool.add(w);
            }
        }
        Collections.shuffle(pool, random);
        List<Word> picked = pool.subList(0, Math.min(3, pool.size()));
        List<String> names = new ArrayList<>();
        for (Word w : picked) {
            names.add("„" + w.name() + "“");
        }
        Bukkit.broadcast(messages.text("chaos", "words", Messages.joinGreen(names)));
        for (Word w : picked) {
            try {
                w.effect().accept(c);
            } catch (RuntimeException e) {
                c.log().warning("Chaos: Fehler bei \"" + w.name() + "\": " + e);
            }
        }
    }
}
