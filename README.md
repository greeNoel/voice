# Voice-Challenge

Minecraft-Challenge für Paper 26.3: **Was ihr ins Mikro sagt, passiert.**
Simple Voice Chat liefert das Audio, Vosk erkennt die 204 Wörter offline auf dem Server.
Aktiv nur, solange der Timer vom Challenge-System läuft, und nur in der Spielwelt (inkl. Nether/End).

## 1. Plugin bauen (GitHub)

1. Neues Repository **Voice-Challenge** anlegen.
2. `pom.xml`, `README.md` und den Ordner `src` hochladen (**Add file → Upload files**).
3. Den Workflow anlegen: **Add file → Create new file**, als Namen `.github/workflows/build.yml` eintippen
   und den Inhalt der gleichnamigen Datei aus dem Projekt einfügen, dann **Commit changes**.
   (Ordner, die mit einem Punkt anfangen, lassen sich beim Hochladen oft nicht mitziehen.)
4. Unter **Actions** den neuesten Lauf öffnen. Ist er grün, liegt unten unter **Artifacts**
   die `Voice-Challenge-1.0.0.jar`, direkt als Jar und nicht als ZIP.

## 2. Auf den Server

1. `Voice-Challenge-1.0.0.jar` nach `plugins/` legen. Voraussetzungen: **Simple Voice Chat** und **Challenge-System**.
2. Server einmal starten. Danach gibt es den Ordner `plugins/Voice-Challenge/model/`.
3. **Sprachmodell:** Auf https://alphacephei.com/vosk/models die Datei **vosk-model-small-de-0.15.zip**
   herunterladen (ca. 45 MB) und am PC entpacken. Den **Inhalt** nach `plugins/Voice-Challenge/model/` hochladen,
   sodass dort die Ordner `am`, `conf`, `graph`, `ivector` … liegen.
   Liegt dort stattdessen der ganze Ordner `vosk-model-small-de-0.15`, findet das Plugin ihn auch.
4. Server neu starten. Im Log steht dann `Spracherkennung bereit: … von 204 Woertern`
   und, falls vorhanden, die Liste der Wörter, die das Modell nicht kennt.
   Diese Wörter lösen per Sprache nie aus und sollten ausgetauscht werden.

Fehlt das Modell, schreibt das Plugin eine Meldung ins Log und die Spracherkennung bleibt aus.
Der Server läuft trotzdem normal, und der Chat-Test (siehe unten) funktioniert weiterhin.

Eine Warnung wie `A restricted method in java.lang.System has been called` beim Start ist harmlos.
So meldet Java 25 das Laden nativer Bibliotheken (Vosk).

## 3. Arbeitsspeicher

Das Modell braucht **ca. 300–500 MB zusätzlich**. Dieser Speicher liegt **außerhalb** des Java-Speichers (`-Xmx`).
Plane also etwa 0,5 GB Luft ein: Entweder das Paket entsprechend vergrößern oder `-Xmx` um 0,5 GB kleiner
als das Paket-RAM setzen. Sonst kann der Host den Server wegen Speichermangel beenden.

## 4. Voice Chat einstellen (jeder Spieler)

Im Voice-Chat-Menü (Taste **V**) die Aktivierung auf **Sprachaktivierung** statt **Push-to-Talk** stellen.
Die Schwelle so einstellen, dass normales Sprechen sicher erkannt wird.
Bei Push-to-Talk hört der Server nur zu, solange die Taste gedrückt ist.

## 5. Spielen

- `/timer start` startet die Challenge, `/timer pause` pausiert sie, `/timer resume` setzt sie fort. Einen eigenen Ein/Aus-Befehl gibt es nicht.
- Auslösen können nur Spieler im Survival- oder Abenteuermodus in der Spielwelt. In der Wartelobby und der Hauptwelt passiert nie etwas.
- Jedes ausgelöste Wort steht im Chat (`… hat „Wort“ gesagt.`). Die Hotbar-Zeile bleibt für den Timer frei.
- Bei Pause, Reset, Tod und Plugin-Stopp wird das Spieltempo wieder auf 20 TPS und die Größe wieder auf 1 gesetzt.
  Einfrieren und Abenteuermodus enden ebenfalls.
- Ein mit „Drache“ gerufener Enderdrache verschwindet nach 90 Sekunden. Er zählt nie als besiegter Enderdrache,
  sonst würde das Challenge-System die Challenge sofort als geschafft werten.

## 6. config.yml

| Eintrag | Bedeutung |
| --- | --- |
| `target` | `BOTH` = alle (Standard), `SELF` = nur der Sprecher, `OTHER` = alle außer dem Sprecher. Wetter, Uhrzeit und Tempo gelten immer einmal für alle. |
| `cooldown-seconds` | Dasselbe Wort vom selben Spieler höchstens alle X Sekunden (Standard 3) |
| `disabled-words` | Ausgeschaltete Wörter, z. B. `[ "Boss", "Drache" ]` |
| `debug-log` | `true` = erkannter Text kommt ins Server-Log, zum Prüfen der Erkennung |
| `chat-trigger` | `true` = Wörter lösen auch im Chat aus, nur zum Testen ohne Mikro |

Texte und Farben stehen in `messages.yml`. Nach Änderungen den Server neu starten (es gibt keinen Reload-Befehl).

## Technik

- `speech/` – Spracherkennung: Pro Spieler ein Opus-Decoder (48 kHz) und ein Vosk-Recognizer (16 kHz, Grammatik aus
  den aktiven Wörtern plus `[unk]`). Läuft auf einem eigenen Thread-Pool. Teil- und Endergebnisse werden pro
  Äußerung gezählt, damit kein Wort doppelt auslöst.
- `game/WordRegistry` – alle 204 Wörter mit ihrer Wirkung (ein Lambda pro Wort), ausgeführt auf dem Main-Thread.
- `ChallengeLink` – liest den Timer des Challenge-Systems per Reflection (`timer.isRunning()`) und kennt die Spielwelten.
- `Settings` / `Messages` – config.yml und messages.yml.
