# 🌧️ Regen Radar (RainRadar)

Eine moderne, performante Android-Wetterradar-App mit Echtzeit-Niederschlagsradar, offiziellen **DWD-Wetterdaten (Deutscher Wetterdienst)**, amtlichen Unwetterwarnungen und einer aufgeräumten Zwei-Zustands-UI.

---

## ✨ Features

* **Live-Regenradar (`osmdroid` + `RainViewer`)**
  * Interaktive Dark-Mode-Karte auf Basis von *Esri World Dark Gray Canvas*.
  * Umschaltbare Ansicht zwischen **NAT** (Deutschland/National) und **INT** (Europa/International).
  * Symmetrischer **13-Schritte-Zeitslider** (`-1h` bis `+1h` in 10-Minuten-Intervallen), der stets exakt auf die aktuelle Uhrzeit zentriert startet.
* **Präzise Wetterdaten & amtliche Warnungen**
  * **Primärquelle (Deutschland):** [BrightSky API](https://brightsky.dev/) für offizielle DWD-Stationsdaten (`current_weather`), Niederschlagsprognosen und amtliche DWD-Unwetterwarnungen (`alerts`).
  * **Globaler Fallback & Geocoding:** [Open-Meteo API](https://open-meteo.com/) für weltweite Wetterdaten (`minutely_15`-Auflösung) und die direkte Ortssuche.
* **Intelligente Zwei-Zustands-UI**
  * **Trockener Normalzustand:** Großes Vektor-Wettericon, aktuelle Temperatur und klare Statusmeldung (*„Es bleibt vorerst trocken“*).
  * **Regen- / Prognosezustand:** Zweigeteilte Ansicht mit Icon, Temperatur, Niederschlagsmenge (in `mm`) sowie exaktem Countdown bis zum Regenbeginn oder -ende (*z. B. „Regen in 20min“*).
  * **Warnungs-Banner:** Separates Hinweis-Element mit Warndreieck bei aktiven DWD-Unwetterwarnungen.
* **Präzise Tag-/Nacht-Erkennung**
  * Astronomische Sonnenstandsberechnung (NOAA-Formel) direkt anhand der GPS-Koordinaten für einen minutengenauen Wechsel zwischen Tag- und Nacht-Icons.
* **Eigene Vektor-Drawables & Typografie**
  * Scharfe SVG/XML-Wettericons (`ic_weather_...`) für alle Wetterzustände ohne veraltete System-Emojis.
  * Einheitliche Schriftgestaltung mit der *Garet*-Schriftfamilie.
* **Hintergrund-Benachrichtigungen**
  * Stündlicher Check über `WorkManager` (`RainNotificationWorker`), der zwischen `07:00` und `19:00 Uhr` vor einsetzendem Niederschlag oder amtlichen DWD-Warnungen warnt.

---

## 🛠️ Verwendete Technologien & APIs

* **Sprache:** Kotlin
* **UI:** Android XML Views (`CardView`, `LinearLayout`, `SeekBar`, `EditText`)
* **Karten & Radar:** `osmdroid` + `Esri Dark Gray Canvas` + `RainViewer Public API`
* **Standort:** Google Play Services (`FusedLocationProviderClient`)
* **Hintergrundaufgaben:** Android Jetpack `WorkManager`
* **Wetter-APIs:**
  * [BrightSky (DWD Open Data)](https://api.brightsky.dev/)
  * [Open-Meteo Forecast & Geocoding API](https://open-meteo.com/)
  * [RainViewer Weather Maps API](https://www.rainviewer.com/api.html)

---

## 📂 Projektstruktur

```text
RainRadar/
├── app/
│   └── src/
│       └── main/
│           ├── java/com/example/rainradar/
│           │   ├── MainActivity.kt            # Hauptlogik, Karte, Slider, APIs & UI
│           │   └── RainNotificationWorker.kt  # Hintergrund-Check für Warnungen (DWD)
│           ├── res/
│           │   ├── drawable/                  # Vektor-Icons (ic_weather_*.xml, ic_warning_triangle.xml, ...)
│           │   ├── font/                      # Garet Schriftarten
│           │   └── layout/
│           │       └── activity_main.xml      # Zwei-Zustands-Layout
│           └── AndroidManifest.xml            # Berechtigungen (Standort, Internet, Notifications)
└── README.md
```

---

## 🚀 Installation & Einrichtung

1. **Repository klonen:**

   ```bash
   git clone https://github.com/smarthomemaxi14h-svg/RainRadar.git
   ```
2. **In Android Studio öffnen:**
   * Starte Android Studio und wähle **Open** -> den geklonten Ordner `RainRadar`.
3. **Gradle Sync abwarten:**
   * Android Studio lädt automatisch alle benötigten Abhängigkeiten (`osmdroid`, `work-runtime`, `play-services-location`).
4. **App starten:**
   * Auf einem Emulator oder echten Android-Gerät ausführen.
   * Beim ersten Start die Berechtigungen für **Standort** und **Benachrichtigungen** erlauben.

---

## 🔑 Berechtigungen

Die App benötigt folgende Android-Berechtigungen:

* `INTERNET` – Zum Laden von Radar-Kacheln, DWD-Daten und Kartenmaterial.
* `ACCESS_FINE_LOCATION` / `ACCESS_COARSE_LOCATION` – Für die automatische Standortbestimmung auf der Karte und lokale Wetterwarnungen.
* `POST_NOTIFICATIONS` – Für Push-Warnungen bei Regen oder Unwetter (ab Android 13).

---

*Entwickelt mit Liebe und KI.*