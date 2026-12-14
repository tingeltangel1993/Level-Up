# Level Up

Intelligente Erinnerungs- und Kalender-App für Android (optimiert für das Samsung Galaxy S23 Ultra).
Vollständig lokal – kein Konto, keine Cloud, keine Internetberechtigung.

## Installation
1. Unter **Releases** die neueste `LevelUp-v1.0.X.apk` auf dem Handy herunterladen.
2. Antippen → „Unbekannte Apps installieren“ für den Browser/Dateimanager erlauben → Installieren.
3. Beim ersten Start Benachrichtigungen erlauben.
4. Empfohlen (Samsung): *Einstellungen → Akku → Hintergrundnutzungslimits → Nie schlafende Apps → Level Up*.
   In der App unter ⚙ → „Test in 1 Min.“ prüfen, ob Erinnerungen bei gesperrtem Handy ankommen.

Signierung: Ist das Secret `LEVELUP_KEYSTORE_BASE64` (+ `LEVELUP_KEYSTORE_PASSWORD`) gesetzt, wird jede Version mit demselben Schlüssel signiert und lässt sich direkt über die alte installieren – die Daten bleiben erhalten. Der Schlüssel liegt nie im Repository.

## Technik
Kotlin · Jetpack Compose · Material 3 · Room · MVVM · Coroutines/Flow · AlarmManager (exakte Alarme) · WorkManager

```
app/src/main/java/de/levelup/app
├── data/            Room-Entities (Serie, Termin), DAOs, Repository (Bearbeiten/Löschen mit Umfang)
├── domain/          Wiederholungsberechnung, Serienplanung, Zeit-/Zeitzonenlogik (Android-frei, getestet)
├── notifications/   AlarmManager-Planung, Receiver (Alarm, Neustart, Zeitänderung), WorkManager-Sync
└── ui/              Compose-Screens: Start (Kalender + Tag), Editor + Bestätigung, Detail, Einstellungen
```

### Datenmodell
- `series`: Regel einer Serie (Start, Uhrzeit, Intervall in Tagen, Enddatum, Erinnerung)
- `events`: jeder einzelne Termin als eigene Zeile (auch jede Wiederholung), optional mit `seriesId`

### Wiederholung
Termin *n* = Startdatum + *n* × Intervall (Kalendertage) bis einschließlich Enddatum. Uhrzeit wird als lokale
Wanduhrzeit gespeichert → 09:00 bleibt 09:00, auch über Sommer-/Winterzeit.

### Erinnerungen
Immer die nächsten 100 Erinnerungen sind als exakter Alarm (`setExactAndAllowWhileIdle`, `USE_EXACT_ALARM`) registriert;
nach jedem Alarm, jeder Änderung, App-Start, Neustart, Zeit-/Zeitzonenwechsel und alle 6 Std. (WorkManager) wird nachgeplant.
Doppelte werden durch eindeutige PendingIntents, Benachrichtigungs-ID = Termin-ID und gespeicherten letzten
Auslösezeitpunkt verhindert. Während das Gerät aus war fällige Erinnerungen (≤ 12 Std.) werden nachgeholt.

## Bauen
```
./gradlew testReleaseUnitTest assembleRelease
```
