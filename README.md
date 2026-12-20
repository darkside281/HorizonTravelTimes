# Horizon Travel Times (Bus Live Times)

Android Jetpack Compose app combining a **Map-First Explorer** with an **OLED Dark Live Departure Board**, powered by live GPS and the **Transport for London (TfL) Unified API** (with OpenStreetMap Overpass fallback outside London).

## Features
- **Live OpenStreetMap (`osmdroid`)** centered on your GPS location with Light and OLED Dark map modes.
- **Directional Stop Pins** showing TfL stop letters (`A`, `F`, `H`, `J`, `L`, …) and bus travel headings.
- **Real-Time TfL Bus Departures** with 1-second local countdowns, automatic 15-second live sync, real `Due` clock times, and manual refresh.
- **Exact `vehicleId` Live Bus Tracking** — tap **Track Bus** to display only your selected bus moving between its real previous and next stops along the direction-matched TfL road polyline.
- **Interactive Per-Stop Route Filters** — tap route chips (e.g. `229`, `602`, `669`) to filter and persist your preferred routes per stop.
- **Upcoming Stops Popup** — tap any stop title to view a vertical timeline of every remaining stop along the route.
- **Nearby Train Stations** — indigo `T` station markers (Rail, Underground, Overground, Elizabeth line, DLR) toggleable in **Options**.
- **Saved Stops & Persistent Preferences** — saved stops, OLED Dark mode, live bus overlay, train stations toggle, and per-stop route filters all persist across restarts and updates via `SharedPreferences`.

## Build
```bash
./gradlew assembleDebug
```
> **Note:** Requires JDK 17+ (`-Dorg.gradle.java.home=/usr/lib/jvm/java-21-openjdk` if your default `java` is a JRE without `javac`) and Android SDK Platform 36.
