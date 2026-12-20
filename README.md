<div align="center">

<img src="assets/logo-adapted.svg" alt="Horizon Travel Times logo" width="140" />

# Horizon Travel Times (Android)

---

A live London bus and rail times app built with **Kotlin** and **Jetpack Compose**, featuring an interactive **OpenStreetMap** explorer, **OLED Dark** departure board, real-time **TfL Unified API** tracking, and a dedicated **Journey Planner**.

</div>

> [!NOTE]
> **Live Data Sources:** Bus stops, live arrivals, route sequences, service statuses, and journey planning are powered by the free **Transport for London (TfL) Unified API** (with OpenStreetMap Overpass fallback outside London). For live **National Rail** departures (e.g. Southeastern, Thameslink), add your free **OpenLDBWS** token inside **Options**.

## Features
- **Live OpenStreetMap (`osmdroid`)** centered on your GPS location with Light and OLED Dark map modes.
- **Directional Stop Pins** showing TfL stop letters (`A`, `F`, `H`, `J`, `L`, …) and bus travel headings, plus indigo `T` markers for nearby train stations.
- **Real-Time TfL Bus Departures** with 1-second local countdowns, automatic 30-second lifecycle-aware sync, real `Due` clock times, stop disruption notice boxes, and manual/pull-to-refresh.
- **Exact `vehicleId` Live Bus Tracking** — tap **Track Bus** to display only your selected bus moving between its real previous and next stops along the direction-matched TfL road polyline.
- **Interactive Per-Stop Route Filters** — tap route chips (e.g. `229`, `602`, `669`) to filter and persist your preferred routes per stop.
- **Upcoming Stops Popup** — tap any stop title to view a vertical timeline of every remaining stop along the route.
- **Live Service Status (`Times` tab)** — Tube, Elizabeth line, Overground, DLR, and Tram status pills with disrupted lines sorted first.
- **Journey Planner (`Plan` tab)** — door-to-door London bus & rail routes using your GPS location or TfL live search autocomplete.
- **Saved Stops (`Saved` tab)** — persistent bookmarks showing the next 3 live buses inline with pull-to-refresh and one-tap **Refresh All**.
- **Battery Optimised** — cached map marker bitmaps with overlay diffing, lifecycle-aware polling & 1s ticker, and scoped GPS (15s / 25m on the Map tab only).

## Build
```bash
./gradlew assembleDebug
```
> **Note:** Requires JDK 17+ (`-Dorg.gradle.java.home=/usr/lib/jvm/java-21-openjdk` if your default `java` is a JRE without `javac`) and Android SDK Platform 36.

## Downloads
Grab the latest signed APK from the [Releases](https://github.com/darkside281/HorizonTravelTimes/releases) page.
