package de.example.voicechallenge.speech;

import com.sun.jna.Function;
import com.sun.jna.Library;
import com.sun.jna.NativeLibrary;
import com.sun.jna.Platform;
import org.vosk.LibVosk;
import org.vosk.Model;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Collections;

/**
 * Prueft, ob ein Wort im Vokabular des Vosk-Modells steht
 * (C-Funktion vosk_model_find_word - die gleiche Pruefung, nach der Vosk
 * sonst "Ignoring word missing in vocabulary" meldet).
 */
final class VoskWords {

    private final Function findWord;

    private VoskWords(Function findWord) {
        this.findWord = findWord;
    }

    /** null, falls die Funktion in der nativen Bibliothek fehlt. */
    static VoskWords create() {
        try {
            String name = Platform.isWindows() ? "libvosk" : "vosk";
            // Gleiche Optionen wie LibVosk -> JNA liefert dieselbe (schon geladene) Bibliothek
            NativeLibrary lib = NativeLibrary.getInstance(name,
                    Collections.singletonMap(Library.OPTION_CLASSLOADER, LibVosk.class.getClassLoader()));
            return new VoskWords(lib.getFunction("vosk_model_find_word"));
        } catch (Throwable t) {
            return null;
        }
    }

    boolean knows(Model model, String word) {
        // Als UTF-8 mit Null-Byte uebergeben - unabhaengig von der System-Kodierung
        byte[] utf8 = word.getBytes(StandardCharsets.UTF_8);
        byte[] cString = Arrays.copyOf(utf8, utf8.length + 1);
        return findWord.invokeInt(new Object[]{model.getPointer(), cString}) >= 0;
    }
}
