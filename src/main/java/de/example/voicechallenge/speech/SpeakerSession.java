package de.example.voicechallenge.speech;

import de.maxhenkel.voicechat.api.opus.OpusDecoder;
import org.vosk.Recognizer;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Erkennung fuer EINEN Spieler: eigener Opus-Decoder (48 kHz) und eigener
 * Vosk-Recognizer (16 kHz, mit Grammatik). Alle Aufrufe auf Decoder und
 * Recognizer laufen nacheinander ueber einen {@link SerialExecutor}.
 * <p>
 * Doppel-Schutz: Pro Aeusserung wird mitgezaehlt, wie oft jedes Wort schon
 * ausgeloest hat. Teilergebnisse (schnell) und Endergebnis (genau) loesen
 * ein Wort deshalb nie doppelt aus - nur wenn es wirklich oefter gesagt wurde.
 */
final class SpeakerSession {

    /** max. wartende Pakete (je 20 ms) - mehr = Rechner kommt nicht hinterher, dann verwerfen */
    private static final int MAX_QUEUE = 150;
    /** Kein Paket mehr seit ... -> Aeusserung abschliessen (falls das Stopp-Paket fehlt) */
    private static final long SILENCE_NANOS = 800_000_000L;

    private final SpeechService service;
    private final UUID uuid;
    private final String name;
    private final SerialExecutor exec;
    private final AtomicInteger queued = new AtomicInteger();

    private volatile long lastPacket = System.nanoTime();
    private volatile boolean speaking;
    private volatile boolean paused;
    private volatile boolean closed;

    // ---- nur im Session-Thread benutzt ----
    private OpusDecoder decoder;
    private Recognizer recognizer;
    private boolean failed;
    private final UtteranceTracker tracker = new UtteranceTracker();
    private String lastPartial = "";
    /** Audio seit dem letzten Abschluss angenommen (dann lohnt sich ein Endergebnis) */
    private boolean hasAudio;
    private final Downsampler downsampler = new Downsampler();
    private boolean warned;

    SpeakerSession(SpeechService service, UUID uuid, String name) {
        this.service = service;
        this.uuid = uuid;
        this.name = name;
        this.exec = new SerialExecutor(service.pool());
    }

    // ---- Aufrufe von aussen (beliebiger Thread) ----

    void offer(byte[] opus) {
        if (closed) {
            return;
        }
        lastPacket = System.nanoTime();
        if (queued.incrementAndGet() > MAX_QUEUE) {
            queued.decrementAndGet();
            return;
        }
        byte[] data = opus == null ? new byte[0] : opus.clone();
        exec.execute(() -> {
            try {
                process(data);
            } catch (Throwable t) {
                if (!warned) {
                    warned = true;
                    service.log().warning("Spracherkennung fuer " + name + " fehlgeschlagen: " + t);
                }
            } finally {
                queued.decrementAndGet();
            }
        });
    }

    /** Spieler darf gerade nicht ausloesen (Timer pausiert, Lobby ...). */
    void pause() {
        paused = true;
    }

    /** Laengere Stille ohne Stopp-Paket: Aeusserung abschliessen. */
    void sweep(long now) {
        if (speaking && !paused && !closed && now - lastPacket > SILENCE_NANOS) {
            speaking = false;
            exec.execute(this::finishSafely);
        }
    }

    void close() {
        closed = true;
        exec.execute(this::closeNow);
    }

    // ---- ab hier nur im Session-Thread ----

    private void process(byte[] opus) {
        if (closed || !open()) {
            return;
        }
        if (paused) {
            paused = false;
            resetState();
        }
        if (opus.length == 0) {
            // Stopp-Paket: Spieler hat aufgehoert zu sprechen
            finish();
            decoder.resetState();
            return;
        }
        short[] pcm = decoder.decode(opus);
        if (pcm == null || pcm.length == 0) {
            return;
        }
        short[] pcm16k = downsampler.process(pcm);
        if (pcm16k.length == 0) {
            return;
        }
        speaking = true;
        hasAudio = true;
        if (recognizer.acceptWaveForm(pcm16k, pcm16k.length)) {
            // Vosk hat selbst ein Satzende erkannt
            hasAudio = false;
            handle(VoskJson.field(recognizer.getResult(), "text"), false);
        } else {
            String partial = VoskJson.field(recognizer.getPartialResult(), "partial");
            if (!partial.equals(lastPartial)) {
                lastPartial = partial;
                handle(partial, true);
            }
        }
    }

    private boolean open() {
        if (recognizer != null) {
            return true;
        }
        if (failed) {
            return false;
        }
        try {
            decoder = service.voiceApi().createDecoder();
            Recognizer r = new Recognizer(service.model(), 16000f, service.grammar());
            if (r.getPointer() == null) {
                throw new IllegalStateException("Recognizer konnte nicht erstellt werden");
            }
            recognizer = r;
            return true;
        } catch (Throwable t) {
            failed = true;
            service.log().warning("Spracherkennung fuer " + name + " nicht moeglich: " + t);
            if (decoder != null && !decoder.isClosed()) {
                decoder.close();
            }
            decoder = null;
            return false;
        }
    }

    private void finishSafely() {
        if (System.nanoTime() - lastPacket <= SILENCE_NANOS) {
            return; // inzwischen wird wieder gesprochen
        }
        try {
            finish();
        } catch (Throwable ignored) {
            // naechste Aeusserung startet sauber neu
        }
    }

    /** Aeusserung abschliessen: Restaudio auswerten, Zaehler zuruecksetzen. */
    private void finish() {
        if (recognizer == null || closed) {
            return;
        }
        if (hasAudio) {
            hasAudio = false;
            handle(VoskJson.field(recognizer.getFinalResult(), "text"), false);
        }
        tracker.reset();
        lastPartial = "";
        speaking = false;
        downsampler.reset();
    }

    private void resetState() {
        if (recognizer == null) {
            return;
        }
        decoder.resetState();
        recognizer.reset();
        tracker.reset();
        lastPartial = "";
        hasAudio = false;
        speaking = false;
        downsampler.reset();
    }

    /** Wertet einen erkannten Text aus (Doppel-Schutz siehe {@link UtteranceTracker}). */
    private void handle(String text, boolean partial) {
        List<String> fresh = tracker.update(text, service.tokens());
        for (String key : fresh) {
            service.fire(uuid, key);
        }
        boolean any = !fresh.isEmpty();
        if (service.debug()) {
            if (partial && any) {
                service.log().info("[Erkannt] " + name + " (Teil): " + text);
            } else if (!partial && !text.replace("[unk]", "").isBlank()) {
                service.log().info("[Erkannt] " + name + ": " + text);
            }
        }
        if (!partial) {
            tracker.reset();
            lastPartial = "";
        }
    }

    private void closeNow() {
        try {
            if (recognizer != null) {
                recognizer.close();
            }
        } catch (Throwable ignored) {
            // beim Herunterfahren egal
        }
        try {
            if (decoder != null && !decoder.isClosed()) {
                decoder.close();
            }
        } catch (Throwable ignored) {
            // beim Herunterfahren egal
        }
        recognizer = null;
        decoder = null;
    }
}
