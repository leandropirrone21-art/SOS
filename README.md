# SOS Alarm – Android-App (Stand 0.4.0)

Notruf-App mit Halte-Auslösung. Sendet Name, Zeit und Standort-Link per SMS und optional zusätzlich als Push und E-Mail.
**Kostenlos: kein Konto, kein API-Schlüssel, kein Abo, kein eigener Server.** Gebaut wird die APK von GitHub Actions.

## Was ohne Kosten läuft
| Baustein | Wie | Kosten |
|---|---|---|
| App bauen | GitHub Actions (öffentliches Repo) | gratis; bei privaten Repos gibt es ein monatliches Gratis-Kontingent |
| APK verteilen | GitHub „Releases“ | gratis |
| SMS | direkt vom Handy | normale SMS-Kosten laut Mobilfunktarif |
| Standort | Google-Standortdienst des Handys, Link zu Google Maps | gratis, kein Schlüssel |
| Push + E-Mail (optional) | öffentlicher Dienst ntfy.sh | gratis, kein Konto, kein Schlüssel |

## APK in 4 Schritten über GitHub
1. Auf github.com ein neues Repository anlegen (leer).
2. Den Inhalt des Ordners `SOSAlarm` hochladen (**Add file → Upload files**, der Ordner `.github` muss mit). Oder per Git:
   ```bash
   cd SOSAlarm && git init && git add -A && git commit -m "SOS Alarm" 
   git branch -M main && git remote add origin https://github.com/DEIN-NAME/DEIN-REPO.git && git push -u origin main
   ```
3. Reiter **Actions** öffnen: Der Lauf „Build“ startet automatisch (dauert einige Minuten).
4. Danach im Repository rechts auf **Releases → „SOS Alarm – neuester Build“ → `SOSAlarm.apk`** tippen, herunterladen, öffnen, Installation aus unbekannten Quellen erlauben.

Jeder weitere Push baut neu und ersetzt die APK im Release. Updates lassen sich über die installierte App drüberinstallieren, weil die APK immer mit demselben Schlüssel (`app/debug.keystore`) signiert wird.
Hinweis: Dieser Debug-Schlüssel ist öffentlich bekannt, das ist für eine private, direkt installierte App in Ordnung. Für den Play Store braucht es einen eigenen, geheimen Schlüssel.

Schlägt der Lauf fehl: Actions → Lauf öffnen → rotes Häkchen → Log kopieren.

## Einrichtung in der App
1. Berechtigungen erlauben (SMS, Standort, Benachrichtigungen).
2. Einstellungen: Name und SMS-Empfänger eintragen, z. B. `+491701234567` (Leerzeichen und `0049` werden bereinigt), speichern.
3. **Wichtig: Einmal mit einer echten SIM und einem Vertrauten testen**, bevor du dich darauf verlässt.
4. Widget: Startbildschirm lange drücken → Widgets → SOS Alarm.

## Push und E-Mail über ntfy (optional)
In den Einstellungen **„Über ntfy.sh senden“** einschalten. Die App erzeugt ein zufälliges, geheimes Thema.
- **Push:** Empfänger installieren die kostenlose App **ntfy** (Android/iOS) und tragen das Thema ein. „Thema teilen“ schickt ihnen die Anleitung.
- **E-Mail:** Adressen im Feld eintragen (höchstens 3). Der öffentliche Server versendet sie ohne Konto, begrenzt aber die Menge pro Tag.
- Wer das Thema kennt, sieht alle Alarme samt Standort. Nur an Vertraute weitergeben; „Neues Thema“ sperrt alle bisherigen Empfänger aus.
- Die Nachrichten laufen über einen fremden öffentlichen Server und unterliegen dessen Limits und Verfügbarkeit. Ein eigener ntfy-Server lässt sich im Feld „ntfy-Server“ eintragen.

## Projektaufbau
| Datei | Aufgabe |
|---|---|
| `MainActivity.kt` | Oberfläche (Compose), Berechtigungen, Kamerataste |
| `AlarmController.kt` | Alarmzustand, läuft prozessweit (überlebt Drehen/Activity-Neustart) |
| `AlarmDispatcher.kt` | Standort → Nachricht → SMS und ntfy parallel |
| `SmsSender.kt`, `NtfyClient.kt`, `LocationProvider.kt` | Versandwege |
| `Messages.kt`, `Recipients.kt`, `Ntfy.kt` | Reine Logik, per Unit-Test geprüft |
| `.github/workflows/android.yml` | Build, Tests, APK-Release |

Lokal bauen: Android Studio (JDK 17) oder `./gradlew assembleDebug` (Gradle-Wrapper 8.9 liegt bei).

## Grenzen
- **Nicht für echte Notfälle zertifiziert.** Ersetzt niemals den Notruf 112.
- Ohne Mobilfunk gibt es keinen Fernversand. GPS ist kein Sender.
- Der Standort kommt über die Google-Dienste des Handys; Geräte ohne Google Play Services liefern ggf. keinen Standort (der Alarm geht dann ohne Standort raus).
- Kamerataste: nur Geräte mit echter CAMERA-Taste, nur bei geöffneter App.
- Sperrbildschirm: Android erlaubt dort keine Widgets; die leise Dauer-Benachrichtigung dient als Schnellzugriff.

Alle Änderungen und Prüfstatus: `REVIEW.md`.
