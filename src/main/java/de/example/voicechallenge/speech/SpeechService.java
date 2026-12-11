package de.example.voicechallenge.speech;

import de.example.voicechallenge.WordKeys;
import de.maxhenkel.voicechat.api.VoicechatApi;
import org.bukkit.Bukkit;
import org.bukkit.plugin.java.JavaPlugin;
import org.vosk.LibVosk;
import org.vosk.LogLevel;
import org.vosk.Model;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.logging.Logger;
import java.util.stream.Stream;

/**
 * Spracherkennung: laedt das Vosk-Modell (einmal, asynchron), nimmt das
 * Mikrofon-Audio von Simple Voice Chat entgegen und meldet erkannte Woerter.
 * Alles hier laeuft auf einem eigenen Thread-Pool - nie auf dem Main-Thread.
 */
public final class SpeechService {

    /** Wird (auf dem Main-Thread) fuer jedes erkannte Wort aufgerufen. */
    public interface WordListener {
        void heard(UUID speaker, String wordKey);
    }

    private static final String MODEL_NAME = "vosk-model-small-de-0.15";

    private final JavaPlugin plugin;
    private final Logger log;
    private final boolean debug;
    /** aktive Woerter: Schluessel -> Anzeigename */
    private final Map<String, String> words;
    private final WordListener listener;
    private final ScheduledThreadPoolExecutor pool;
    private final Map<UUID, SpeakerSession> sessions = new ConcurrentHashMap<>();

    /** Wer gerade sprechen darf (Spielwelt, Survival/Abenteuer, Timer laeuft): UUID -> Name. */
    private volatile Map<UUID, String> eligible = Map.of();
    private volatile VoicechatApi voiceApi;
    private volatile Model model;
    private volatile String grammar;
    /** Vokabular-Schreibweise des Modells -> Wort-Schluessel */
    private volatile Map<String, String> tokens = Map.of();
    private volatile boolean shuttingDown;

    public SpeechService(JavaPlugin plugin, boolean debug, Map<String, String> words, WordListener listener) {
        this.plugin = plugin;
        this.log = plugin.getLogger();
        this.debug = debug;
        this.words = words;
        this.listener = listener;
        int threads = Math.max(2, Math.min(4, Runtime.getRuntime().availableProcessors()));
        AtomicInteger n = new AtomicInteger();
        this.pool = new ScheduledThreadPoolExecutor(threads, r -> {
            Thread t = new Thread(r, "Voice-Challenge-Erkennung-" + n.incrementAndGet());
            t.setDaemon(true);
            return t;
        });
        this.pool.setRemoveOnCancelPolicy(true);
    }

    // ------------------------------------------------------------------
    // Start / Stopp
    // ------------------------------------------------------------------

    /** Sucht das Modell und laedt es asynchron. Fehlt es, bleibt die Erkennung aus. */
    public void start() {
        Path base = plugin.getDataFolder().toPath().resolve("model");
        try {
            Files.createDirectories(base);
        } catch (IOException ignored) {
            // wird unten gemeldet
        }
        Path dir = findModel(base);
        if (dir == null) {
            log.severe("============================================================");
            log.severe(" Kein Sprachmodell gefunden - die Spracherkennung ist AUS.");
            log.severe(" Lade \"" + MODEL_NAME + ".zip\" von https://alphacephei.com/vosk/models");
            log.severe(" herunter, entpacke es und lade den INHALT nach");
            log.severe("   " + base);
            log.severe(" hoch (dort muessen die Ordner am, conf, graph ... liegen).");
            if (hasZip(base)) {
                log.severe(" Hinweis: Im Ordner liegt eine .zip - bitte erst entpacken!");
            }
            log.severe(" Danach den Server neu starten.");
            log.severe("============================================================");
            return;
        }
        pool.execute(() -> load(dir));
        pool.scheduleWithFixedDelay(this::sweep, 500, 250, TimeUnit.MILLISECONDS);
    }

    public void shutdown() {
        shuttingDown = true;
        for (SpeakerSession s : sessions.values()) {
            s.close();
        }
        sessions.clear();
        pool.shutdown();
        try {
            if (pool.awaitTermination(3, TimeUnit.SECONDS)) {
                Model m = model;
                model = null;
                if (m != null) {
                    m.close();
                }
            } else {
                pool.shutdownNow();
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private static Path findModel(Path base) {
        if (isModel(base)) {
            return base;
        }
        // haeufig: der entpackte Ordner selbst liegt in model/ (model/vosk-model-small-de-0.15/...)
        try (Stream<Path> s = Files.list(base)) {
            return s.filter(Files::isDirectory).filter(SpeechService::isModel).findFirst().orElse(null);
        } catch (IOException e) {
            return null;
        }
    }

    private static boolean isModel(Path p) {
        return Files.isRegularFile(p.resolve("am").resolve("final.mdl")) && Files.isDirectory(p.resolve("conf"));
    }

    private static boolean hasZip(Path base) {
        try (Stream<Path> s = Files.list(base)) {
            return s.anyMatch(p -> p.getFileName().toString().toLowerCase().endsWith(".zip"));
        } catch (IOException e) {
            return false;
        }
    }

    /** Laeuft auf dem Pool: native Bibliothek + Modell laden, Vokabular pruefen. */
    private void load(Path dir) {
        long t0 = System.nanoTime();
        // Vosk-Texte (Grammatik, Ergebnisse) sind UTF-8. JNA uebernimmt die
        // Kodierung beim Registrieren der Funktionen - nur dafuer kurz setzen.
        String previous = System.getProperty("jna.encoding");
        try {
            System.setProperty("jna.encoding", "UTF-8");
            LibVosk.setLogLevel(LogLevel.WARNINGS);
        } catch (Throwable t) {
            log.severe("Vosk (native Bibliothek) konnte nicht geladen werden - Spracherkennung AUS: " + t);
            return;
        } finally {
            if (previous == null) {
                System.clearProperty("jna.encoding");
            } else {
                System.setProperty("jna.encoding", previous);
            }
        }

        Model m;
        try {
            log.info("Lade Sprachmodell aus " + dir + " ...");
            m = new Model(dir.toAbsolutePath().toString());
        } catch (Throwable t) {
            log.severe("Sprachmodell konnte nicht geladen werden - Spracherkennung AUS: " + t);
            return;
        }

        // Vokabular: welche Woerter kennt das Modell (ggf. in anderer Schreibweise)?
        Map<String, String> tok = new LinkedHashMap<>();
        List<String> missing = new ArrayList<>();
        List<String> respelled = new ArrayList<>();
        boolean unk = true;
        try {
            VoskWords vocab = VoskWords.create();
            if (vocab == null) {
                throw new IllegalStateException("vosk_model_find_word fehlt");
            }
            checkVocabulary(vocab, m, tok, missing, respelled);
            unk = vocab.knows(m, "[unk]");
        } catch (Throwable t) {
            log.warning("Vokabular-Pruefung nicht moeglich - alle Woerter werden versucht: " + t);
            tok.clear();
            missing.clear();
            respelled.clear();
            for (String key : words.keySet()) {
                tok.put(key, key);
            }
        }

        StringBuilder json = new StringBuilder("[");
        for (String t : tok.keySet()) {
            json.append('"').append(t.replace("\\", "\\\\").replace("\"", "\\\"")).append("\",");
        }
        json.append(unk ? "\"[unk]\"" : "").append(']');
        String g = json.toString().replace(",]", "]");

        if (shuttingDown) {
            m.close();
            return;
        }
        tokens = Map.copyOf(tok);
        grammar = g;
        model = m;

        long ms = (System.nanoTime() - t0) / 1_000_000;
        log.info("Spracherkennung bereit: " + tok.size() + " von " + words.size() + " Woertern (" + ms + " ms).");
        if (!respelled.isEmpty()) {
            log.info("Andere Schreibweise im Modell: " + String.join(", ", respelled));
        }
        if (!missing.isEmpty()) {
            log.warning("Diese " + missing.size() + " Woerter kennt das Sprachmodell NICHT (per Sprache nie"
                    + " ausloesbar, bitte austauschen): " + String.join(", ", missing));
        }
        if (!unk) {
            log.warning("Das Modell kennt \"[unk]\" nicht - normale Saetze werden dann oefter als"
                    + " Listenwort erkannt. Empfohlen: " + MODEL_NAME);
        }
    }

    /** Sucht fuer jedes Wort die Schreibweise, die das Modell kennt. */
    private void checkVocabulary(VoskWords vocab, Model m, Map<String, String> tok,
                                 List<String> missing, List<String> respelled) {
        for (Map.Entry<String, String> e : words.entrySet()) {
            String found = null;
            for (String spelling : WordKeys.modelSpellings(e.getKey())) {
                if (vocab.knows(m, spelling)) {
                    found = spelling;
                    break;
                }
            }
            if (found == null) {
                missing.add(e.getValue());
            } else {
                tok.put(found, e.getKey());
                if (!found.equals(e.getKey())) {
                    respelled.add(e.getValue() + " -> " + found);
                }
            }
        }
    }

    // ------------------------------------------------------------------
    // Audio von Simple Voice Chat (laeuft auf dessen Netzwerk-Thread!)
    // ------------------------------------------------------------------

    void setVoiceApi(VoicechatApi api) {
        this.voiceApi = api;
    }

    /** Mikrofon-Paket eines Spielers. Leere Daten = Spieler hoert auf zu sprechen. */
    void onMicrophone(UUID player, byte[] opus) {
        if (model == null || shuttingDown || voiceApi == null) {
            return;
        }
        String name = eligible.get(player);
        SpeakerSession session = sessions.get(player);
        if (name == null) {
            if (session != null) {
                session.pause();
            }
            return;
        }
        if (session == null) {
            session = sessions.computeIfAbsent(player, u -> new SpeakerSession(this, u, name));
        }
        session.offer(opus);
    }

    /** Vom Main-Thread (jeden Tick): wer darf gerade ausloesen. */
    public void setEligible(Map<UUID, String> eligible) {
        this.eligible = eligible;
    }

    /** Spieler hat den Server verlassen: Decoder und Recognizer schliessen. */
    public void close(UUID player) {
        SpeakerSession s = sessions.remove(player);
        if (s != null) {
            s.close();
        }
    }

    private void sweep() {
        long now = System.nanoTime();
        for (SpeakerSession s : sessions.values()) {
            s.sweep(now);
        }
    }

    // ------------------------------------------------------------------
    // fuer SpeakerSession
    // ------------------------------------------------------------------

    ScheduledThreadPoolExecutor pool() {
        return pool;
    }

    VoicechatApi voiceApi() {
        return voiceApi;
    }

    Model model() {
        return model;
    }

    String grammar() {
        return grammar;
    }

    Map<String, String> tokens() {
        return tokens;
    }

    boolean debug() {
        return debug;
    }

    Logger log() {
        return log;
    }

    /** Erkanntes Wort an den Main-Thread uebergeben. */
    void fire(UUID speaker, String key) {
        if (shuttingDown || !plugin.isEnabled()) {
            return;
        }
        try {
            Bukkit.getScheduler().runTask(plugin, () -> listener.heard(speaker, key));
        } catch (RuntimeException ignored) {
            // Plugin wird gerade deaktiviert
        }
    }
}
