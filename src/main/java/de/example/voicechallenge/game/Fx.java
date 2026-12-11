package de.example.voicechallenge.game;

import de.example.voicechallenge.ChallengeLink;
import io.papermc.paper.registry.RegistryAccess;
import io.papermc.paper.registry.RegistryKey;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.FireworkEffect;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.AbstractArrow;
import org.bukkit.entity.Arrow;
import org.bukkit.entity.EnderDragon;
import org.bukkit.entity.Enemy;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Firework;
import org.bukkit.entity.LargeFireball;
import org.bukkit.entity.Player;
import org.bukkit.entity.TNTPrimed;
import org.bukkit.inventory.meta.FireworkMeta;
import org.bukkit.plugin.Plugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.Set;

/** Traenke, Wetter, Zeit, Feuerwerk, Explosionen und Wurf-Effekte. */
public final class Fx {

    /** Markiert Feuerwerk dieses Plugins (macht keinen Schaden, siehe Plugin-Listener). */
    public static final String FIREWORK_TAG = "voicechallenge_firework";

    /** Effekte, die es als normalen Trank gibt ("trinken"). */
    private static final PotionEffectType[] DRINKABLE = {
            PotionEffectType.SPEED, PotionEffectType.SLOWNESS, PotionEffectType.JUMP_BOOST,
            PotionEffectType.STRENGTH, PotionEffectType.INSTANT_HEALTH, PotionEffectType.INSTANT_DAMAGE,
            PotionEffectType.REGENERATION, PotionEffectType.POISON, PotionEffectType.FIRE_RESISTANCE,
            PotionEffectType.WATER_BREATHING, PotionEffectType.INVISIBILITY, PotionEffectType.NIGHT_VISION,
            PotionEffectType.WEAKNESS, PotionEffectType.SLOW_FALLING, PotionEffectType.LUCK,
            PotionEffectType.OOZING, PotionEffectType.WEAVING, PotionEffectType.WIND_CHARGED,
            PotionEffectType.INFESTED};
    /** Diese "Effekte" loesen Raids/Pruefungen aus - nicht zufaellig vergeben. */
    private static final Set<String> NO_RANDOM = Set.of("bad_omen", "raid_omen", "trial_omen", "hero_of_the_village");

    private final Plugin plugin;
    private final ChallengeLink link;
    private final Random random;
    private List<PotionEffectType> allEffects;

    public Fx(Plugin plugin, ChallengeLink link, Random random) {
        this.plugin = plugin;
        this.link = link;
        this.random = random;
    }

    // ------------------------------------------------------------ Traenke

    /** Effekt fuer Sekunden; amplifier 0 = Stufe I. */
    public static void potion(Player p, PotionEffectType type, int seconds, int amplifier) {
        p.addPotionEffect(new PotionEffect(type, seconds * 20, amplifier));
    }

    /** "trinken": zufaelliger Trank-Effekt (30 s). */
    public void randomPotion(Player p) {
        potion(p, DRINKABLE[random.nextInt(DRINKABLE.length)], 30, 0);
    }

    /** "Zauber", "nein": irgendein Effekt (30 s, Stufe I oder II). */
    public void randomEffect(Player p) {
        if (allEffects == null) {
            allEffects = new ArrayList<>();
            for (PotionEffectType t : RegistryAccess.registryAccess().getRegistry(RegistryKey.MOB_EFFECT)) {
                if (!NO_RANDOM.contains(t.getKey().getKey())) {
                    allEffects.add(t);
                }
            }
        }
        if (!allEffects.isEmpty()) {
            potion(p, allEffects.get(random.nextInt(allEffects.size())), 30, random.nextInt(2));
        }
    }

    /** "heilen": alle Herzen auffuellen. */
    public static void heal(Player p) {
        AttributeInstance max = p.getAttribute(Attribute.MAX_HEALTH);
        p.setHealth(max != null ? max.getValue() : 20);
    }

    /** "Pause": alle Effekte entfernen. */
    public static void clearEffects(Player p) {
        p.clearActivePotionEffects();
    }

    // ------------------------------------------------------------ Bewegung

    /** Geschwindigkeit setzen (Rakete, werfen, Wind ...). */
    public static void launch(Player p, Vector velocity) {
        p.setFallDistance(0);
        p.setVelocity(velocity);
    }

    public Vector randomHorizontal() {
        double a = random.nextDouble() * Math.PI * 2;
        return new Vector(Math.cos(a), 0, Math.sin(a));
    }

    public double spread(double max) {
        return (random.nextDouble() * 2 - 1) * max;
    }

    // ------------------------------------------------------------ Wetter & Zeit (Spielwelt-Overworld)

    public void rain() {
        World w = link.overworld();
        if (w != null) {
            w.setStorm(true);
            w.setThundering(false);
            w.setWeatherDuration(6000);
        }
    }

    public void clearWeather() {
        World w = link.overworld();
        if (w != null) {
            w.setStorm(false);
            w.setThundering(false);
            w.setClearWeatherDuration(12000);
        }
    }

    public void thunder() {
        World w = link.overworld();
        if (w != null) {
            w.setStorm(true);
            w.setThundering(true);
            w.setWeatherDuration(6000);
            w.setThunderDuration(6000);
        }
    }

    public void randomWeather() {
        switch (random.nextInt(3)) {
            case 0 -> clearWeather();
            case 1 -> rain();
            default -> thunder();
        }
    }

    /** Uhrzeit setzen (0 = Morgen, 6000 = Mittag, 12000 = Sonnenuntergang, 18000 = Mitternacht). */
    public void setTime(long time) {
        World w = link.overworld();
        if (w != null && w.getDefaultClock() != null) {
            w.setTime(time);
        }
    }

    /** Uhrzeit vorspulen. */
    public void addTime(long ticks) {
        World w = link.overworld();
        if (w != null && w.getDefaultClock() != null) {
            w.setFullTime(w.getFullTime() + ticks);
        }
    }

    // ------------------------------------------------------------ Knall & Feuer

    /** Echte Blitze in der Naehe (Radius 3 bis 10). */
    public void lightningAround(Player p, int count) {
        World w = p.getWorld();
        Location c = p.getLocation();
        for (int i = 0; i < count; i++) {
            Vector dir = randomHorizontal().multiply(3 + random.nextDouble() * 7);
            int x = (int) Math.floor(c.getX() + dir.getX());
            int z = (int) Math.floor(c.getZ() + dir.getZ());
            int y = Math.min(w.getHighestBlockYAt(x, z) + 1, c.getBlockY() + 12);
            Bukkit.getScheduler().runTaskLater(plugin, () -> w.strikeLightning(new Location(w, x + 0.5, y, z + 0.5)), i * 6L);
        }
    }

    /** "Bombe": gezuendetes TNT neben dir. */
    public void tnt(Player p) {
        Location at = p.getLocation().add(Places.right(p).multiply(1.5));
        p.getWorld().spawn(at, TNTPrimed.class, t -> t.setFuseTicks(60));
    }

    /**
     * "boom", "Explosion": Explosion dicht neben dir (zerstoert Bloecke, nur in der Spielwelt).
     * Der Abstand haelt den Schaden im Rahmen - direkt am Spieler waere schon Staerke 2 toedlich.
     */
    public void explode(Player p, float power, double distance) {
        Location l = p.getLocation().add(randomHorizontal().multiply(distance));
        if (link.isPlayWorld(l.getWorld())) {
            l.getWorld().createExplosion(l, power, false, true, null);
        }
    }

    /** "Meteor": Feuerball faellt von oben auf dich. */
    public void meteor(Player p) {
        Location l = p.getLocation();
        int y = Builds.freeAbove(p, 30);
        Location at = new Location(l.getWorld(), l.getX(), y, l.getZ());
        p.getWorld().spawn(at, LargeFireball.class, f -> {
            f.setYield(2f);
            f.setIsIncendiary(true);
            f.setDirection(new Vector(0, -1, 0));
            f.setVelocity(new Vector(0, -1.2, 0));
        });
    }

    /** "Pfeil": Pfeilregen von oben (20 Pfeile in 4 Wellen). */
    public void arrowRain(Player p) {
        World w = p.getWorld();
        for (int wave = 0; wave < 4; wave++) {
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (!p.isOnline() || !link.isPlayWorld(p.getWorld())) {
                    return;
                }
                Location c = p.getLocation();
                int top = Builds.freeAbove(p, 14);
                for (int i = 0; i < 5; i++) {
                    Location at = new Location(w, c.getX() + spread(1.5), top, c.getZ() + spread(1.5));
                    Arrow arrow = w.spawnArrow(at, new Vector(0, -1, 0), 1.4f, 2f);
                    arrow.setPickupStatus(AbstractArrow.PickupStatus.DISALLOWED);
                }
            }, wave * 5L);
        }
    }

    /** Feuerwerk rund um den Spieler (macht keinen Schaden). */
    public void fireworks(Player p, int count) {
        World w = p.getWorld();
        Location c = p.getLocation();
        FireworkEffect.Type[] types = FireworkEffect.Type.values();
        for (int i = 0; i < count; i++) {
            Vector off = randomHorizontal().multiply(1.5 + random.nextDouble() * 2.5);
            Location at = c.clone().add(off.getX(), 0.5, off.getZ());
            w.spawn(at, Firework.class, fw -> {
                fw.addScoreboardTag(FIREWORK_TAG);
                FireworkMeta meta = fw.getFireworkMeta();
                meta.addEffect(FireworkEffect.builder()
                        .with(types[random.nextInt(types.length)])
                        .withColor(Color.fromRGB(random.nextInt(0x1000000)), Color.fromRGB(random.nextInt(0x1000000)))
                        .withFade(Color.fromRGB(random.nextInt(0x1000000)))
                        .flicker(random.nextBoolean())
                        .trail(random.nextBoolean())
                        .build());
                meta.setPower(1 + random.nextInt(2));
                fw.setFireworkMeta(meta);
            });
        }
    }

    /** "Angst": Warden-Gebruell und Dunkelheit - nur Schreck. */
    public static void scare(Player p) {
        p.playSound(p.getLocation(), Sound.ENTITY_WARDEN_ROAR, SoundCategory.HOSTILE, 1f, 1f);
        p.playSound(p.getLocation(), Sound.ENTITY_WARDEN_HEARTBEAT, SoundCategory.HOSTILE, 1f, 1f);
        potion(p, PotionEffectType.DARKNESS, 10, 0);
    }

    /** "lustig": Ziegenschrei und kurz schweben. */
    public static void goatScream(Player p) {
        p.getWorld().playSound(p.getLocation(), Sound.ENTITY_GOAT_SCREAMING_AMBIENT, SoundCategory.NEUTRAL, 1.5f, 1f);
        p.addPotionEffect(new PotionEffect(PotionEffectType.LEVITATION, 30, 1));
    }

    /** "Frieden": alle Monster im Umkreis verschwinden (der echte Enderdrache bleibt!). */
    public static void removeMonsters(Player p, double radius) {
        Location c = p.getLocation();
        for (Entity e : p.getNearbyEntities(radius, radius, radius)) {
            if (!(e instanceof Enemy) || e.getLocation().distanceSquared(c) > radius * radius) {
                continue;
            }
            if (e instanceof EnderDragon && !e.getScoreboardTags().contains(Mobs.SUMMONED_TAG)) {
                continue;
            }
            e.remove();
        }
    }
}
