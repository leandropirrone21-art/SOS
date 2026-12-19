# Code-Review SOS Alarm (0.2 → 0.4.0)

## Umstellung auf „ohne Schlüssel, ohne Abo“
Das Firebase-Backend (Function, SMTP-Zugang, API-Schlüssel, Blaze-Abrechnung) ist **komplett entfernt**. Ersatz:
- **SMS** bleibt der Hauptweg (läuft sofort, ohne Internet).
- **Push + E-Mail** laufen optional über **ntfy.sh**: kostenlos, ohne Konto, ohne Schlüssel. Ein zufälliges 24-Zeichen-Thema ersetzt das Passwort. Standardmäßig aus.
- **GitHub Actions** baut die APK und hängt sie als Download an ein Release („latest“). Fester Debug-Schlüssel, damit Updates über die alte Version installierbar sind (sonst erzeugt jeder Lauf einen neuen Schlüssel und Android lehnt das Update ab).

Nebeneffekte: Der API-Schlüssel in der APK, das offene Push-Topic `sos-users` für alle Nutzer und die abgelaufene Node-20-Laufzeit (bei Google Cloud seit 30.10.2026 stillgelegt) entfallen. Neues Risiko dafür: Wer das ntfy-Thema kennt, liest mit; der öffentliche Server hat Mengenlimits und ist ein Dritter.

## Kritisch: im Ernstfall wäre kein oder ein falscher Alarm herausgegangen
| # | Problem | Lösung |
|---|---|---|
| 1 | `getSystemService(SmsManager)` liefert auf Android 8–11 `null`, SMS scheiterte dort immer | Ab API 31 `getSystemService`, darunter `SmsManager.getDefault()` |
| 2 | Standortabfrage ohne Zeitlimit blockierte den ganzen Alarm (kein GPS-Fix im Gebäude) | 8 s Limit, Rückfall auf letzten Standort, sonst Alarm ohne Standort |
| 3 | Nach fehlgeschlagenem Versand blieb die SOS-Taste gesperrt | Zustand hängt am Ergebnis; Wiederholen und „erneut senden“ möglich |
| 4 | Versand lief in der Compose-Composition, Drehen des Geräts brach ihn ab | Prozessweiter `AlarmController` |
| 5 | Standort nur als FINE angefragt, Android 12+ ignoriert das | FINE + COARSE gemeinsam; bei „ungefähr“ passende Priorität |
| 6 | Kamerataste zählte Tastenwiederholungen, ein langes Drücken löste aus | Nur `repeatCount == 0` |
| 7 | Entwarnung konnte stillschweigend scheitern | Alarm bleibt aktiv, Fehlermeldung, Notausgang „ohne Entwarnung beenden“ |

## Wichtig
- Widget: Broadcast → `startActivity` ist ab Android 10 blockiert → direkter Activity-PendingIntent; offener Broadcast-Filter entfernt; Beschriftung „SOS-App öffnen“ statt irreführendem „SOS SENDEN“.
- SMS: Gedankenstrich schaltete auf UCS-2 (halbe Segmentlänge) → nur GSM-7, per Test abgesichert; Koordinaten auf 6 Stellen; Sendebestätigung des Funknetzes wird ausgewertet statt „angestoßen“.
- Benachrichtigung: leiser Kanal statt Pop-up bei jedem Start, Anzeige nach erteilter Berechtigung, `CATEGORY_STATUS`.
- `getSystemService(NotificationManager)` kann null liefern (vom Compiler gefunden) → null-sicher.

## Projekt, Build, Oberfläche
- Gradle-Wrapper 8.9, Workflow (Tests, APK, Release), Dependabot, `.gitignore`/`.gitattributes`
- Launcher-Icon, Strings, Farben, Hell/Dunkel-Themes, Benachrichtigungs-Icon, Java/Kotlin 17, R8 für Release
- Fortschrittsring, Statuskarte, Berechtigungs-Banner mit Link in die Android-Einstellungen, Eingabeprüfung, Dark Mode, Edge-to-Edge, TalkBack-Beschriftung und Live-Statusansage

## Geprüft
- Reine Logik (`Messages`, `Recipients`, `Ntfy`) mit Kotlin 2.0.21 kompiliert: 21 Unit-Tests bestanden
- Alle Nicht-Compose-Klassen gegen das echte Android-API 35 kompiliert (AndroidX/Play-Services durch Platzhalter ersetzt)
- Workflow-, Manifest- und Ressourcen-Dateien auf Syntax geprüft; Git übernimmt den Debug-Schlüssel, sonst keine Binärdateien
- ntfy-Funktionen (JSON-Veröffentlichung mit `topic`, `title`, `message`, `priority`, `tags`, `click`, `email`) gegen die ntfy-Dokumentation abgeglichen

## Nicht geprüft
- **Kein vollständiger Gradle-/Compose-Build** (Android-SDK und Maven waren nicht erreichbar). `MainActivity.kt` wurde nicht kompiliert; der erste GitHub-Actions-Lauf ist der echte Test.
- **Kein Test gegen den echten ntfy.sh-Server** und kein Test auf einem Gerät (SMS-Bestätigung, Standort, Widget, Benachrichtigung).
- Die genauen Tageslimits des öffentlichen ntfy-Servers für Nachrichten und E-Mails habe ich nicht verifiziert; ihre Existenz ist dokumentiert.

## Offene Empfehlungen
1. Offline-Warteschlange (WorkManager): ntfy-Versand nachholen, sobald wieder Netz da ist.
2. Dual-SIM: SIM für den SMS-Versand wählbar machen.
3. Toolchain (AGP 8.7.3, Kotlin 2.0.21, Compose BOM 2024.12) ist konsistent, aber nicht aktuell; nach dem ersten grünen Lauf schrittweise anheben.
4. Mehrsprachigkeit: UI-Texte stehen noch als Literale im Code.
