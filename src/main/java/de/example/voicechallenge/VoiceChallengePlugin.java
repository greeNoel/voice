package de.example.voicechallenge;

import de.example.voicechallenge.game.Fx;
import de.example.voicechallenge.game.LastingEffects;
import de.example.voicechallenge.game.Mobs;
import de.example.voicechallenge.game.Word;
import de.example.voicechallenge.game.WordRegistry;
import de.example.voicechallenge.game.WordTrigger;
import de.example.voicechallenge.speech.SpeechService;
import de.example.voicechallenge.speech.VoiceChatBridge;
import de.maxhenkel.voicechat.api.BukkitVoicechatService;
import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.entity.ComplexEntityPart;
import org.bukkit.entity.EnderDragon;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Firework;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

/**
 * Voice-Challenge: Was ihr ins Mikro sagt, passiert.
 * <p>
 * Simple Voice Chat liefert das Audio, Vosk erkennt die Woerter (offline, eigener
 * Thread-Pool), die Wirkung laeuft auf dem Main-Thread - aber nur, solange der
 * Timer vom Challenge-System laeuft und nur in den Spielwelten.
 */
public final class VoiceChallengePlugin extends JavaPlugin implements Listener {

    private Settings settings;
    private ChallengeLink link;
    private LastingEffects lasting;
    private WordRegistry words;
    private WordTrigger trigger;
    private SpeechService speech;
    private BukkitTask ticker;
    private boolean wasRunning;
    private Map<UUID, String> lastEligible = Map.of();

    @Override
    public void onEnable() {
        saveDefaultConfig();
        settings = Settings.load(getConfig(), getLogger());
        Messages messages = new Messages();
        messages.load(this);

        link = new ChallengeLink(getLogger());
        link.connect();

        Random random = new Random();
        lasting = new LastingEffects(this, link);
        words = new WordRegistry(this, link, lasting, messages, settings, random);
        trigger = new WordTrigger(link, words, messages, settings, getLogger());
        for (String d : settings.disabled) {
            if (words.byNormalized(d) == null) {
                getLogger().warning("disabled-words: \"" + d + "\" steht nicht in der Wortliste.");
            }
        }
        Map<String, String> active = words.activeWords();

        speech = new SpeechService(this, settings.debugLog, active, trigger::heard);
        BukkitVoicechatService voice = getServer().getServicesManager().load(BukkitVoicechatService.class);
        if (voice != null) {
            voice.registerPlugin(new VoiceChatBridge(speech));
        } else {
            getLogger().severe("Simple Voice Chat (voicechat) nicht gefunden - keine Spracherkennung.");
        }
        speech.start();

        getServer().getPluginManager().registerEvents(this, this);
        ticker = getServer().getScheduler().runTaskTimer(this, this::tick, 1L, 1L);
        getLogger().info("Voice-Challenge bereit: " + active.size() + " von " + words.all().size()
                + " Woertern aktiv, Ziel: " + settings.target
                + (settings.chatTrigger ? ", Chat-Test AN" : "") + ".");
    }

    @Override
    public void onDisable() {
        if (ticker != null) {
            ticker.cancel();
        }
        if (lasting != null) {
            lasting.resetAll();
        }
        if (speech != null) {
            speech.shutdown();
        }
    }

    /** Jeden Tick: Timer-Zustand verfolgen und festlegen, wer gerade ausloesen darf. */
    private void tick() {
        boolean running = link.isRunning();
        if (wasRunning && !running) {
            // /timer pause, Reset oder Tod (das Challenge-System pausiert dann)
            lasting.resetAll();
        }
        wasRunning = running;

        Map<UUID, String> eligible = new HashMap<>();
        if (running) {
            for (Player p : trigger.challengePlayers()) {
                eligible.put(p.getUniqueId(), p.getName());
            }
        }
        if (!eligible.equals(lastEligible)) {
            lastEligible = Map.copyOf(eligible);
            speech.setEligible(lastEligible);
        }
    }

    // ------------------------------------------------------------ Listener

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        Player p = event.getPlayer();
        speech.close(p.getUniqueId());
        lasting.reset(p);
        trigger.forget(p.getUniqueId());
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent event) {
        lasting.resetAll();
    }

    /** Nur zum Testen ohne Mikro: Woerter im Chat loesen auch aus. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onChat(AsyncChatEvent event) {
        if (!settings.chatTrigger) {
            return;
        }
        String text = PlainTextComponentSerializer.plainText().serialize(event.message());
        List<String> keys = new ArrayList<>();
        for (String token : WordKeys.tokens(text)) {
            Word w = words.byNormalized(token);
            if (w != null) {
                keys.add(w.key());
            }
        }
        if (keys.isEmpty()) {
            return;
        }
        UUID id = event.getPlayer().getUniqueId();
        Bukkit.getScheduler().runTask(this, () -> keys.forEach(k -> trigger.heard(id, k)));
    }

    /**
     * Gespawnte Drachen ("Drache") sterben nie "echt": Das Challenge-System wuerde
     * sonst jeden toten Enderdrachen als geschaffte Challenge werten.
     */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onDragonDamage(EntityDamageEvent event) {
        Entity e = event.getEntity();
        if (e instanceof ComplexEntityPart part) {
            e = part.getParent();
        }
        if (e instanceof EnderDragon dragon && dragon.getScoreboardTags().contains(Mobs.SUMMONED_TAG)
                && event.getFinalDamage() >= dragon.getHealth()) {
            event.setCancelled(true);
            dragon.remove();
        }
    }

    /** Feuerwerk dieses Plugins ist nur Deko und macht keinen Schaden. */
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onFireworkDamage(EntityDamageByEntityEvent event) {
        if (event.getDamager() instanceof Firework fw && fw.getScoreboardTags().contains(Fx.FIREWORK_TAG)) {
            event.setCancelled(true);
        }
    }
}
