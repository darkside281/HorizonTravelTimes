<div align="center">

<img src="assets/logo-adapted.svg" alt="Horizon Travel Times logo" width="140" />

# Horizon Travel Times (Android)

---

A live London bus and UK rail times app built with **Kotlin** and **Jetpack Compose**, featuring an interactive **OpenStreetMap** explorer, **Horizon / Light / OLED Dark** themes, real-time **TfL Unified API** & **Realtime Trains** tracking, **Live Journey Mode**, a **Home Screen Widget**, and a **Journey Planner**.

</div>

> [!NOTE]
> **Live Data Sources & Credit:**
> - **Buses, Tube, Elizabeth line, Overground, DLR & Tram:** free **Transport for London (TfL) Unified API** (with OpenStreetMap Overpass & Nominatim fallbacks).
> - **Live Vehicle GPS:** optional **bustimes.org** & **UK BODS** (user-supplied key in Options).
> - **UK National Rail (Southeastern, Thameslink, etc.):** powered by **[Realtime Trains](https://www.realtimetrains.co.uk/)** (Next-Generation `data.rtt.io` API — add your personal token in **Options → Data & API Keys**) or optional **OpenLDBWS** token. No API keys or tokens are embedded in this repository.

## Features (v1.9.0)
- **Clean 5-Tab Navigation:** **`Map` | `Plan` | `Status` | `Saved` | `Options`**
- **Live OpenStreetMap (`osmdroid`)** with directional stop arrows, TfL stop letters, merged train station `T` pins, `Search this area` pill, and strict bounds clipping.
- **Official-Style Route Badges & Grouped Countdowns** — London Bus Red (`#DC241F`) pills for buses, official line colours for Tube/Elizabeth/Overground/DLR/Southeastern/Thameslink, and grouped `Due / 1 min — then 11, 16, 26 min` rows.
- **Platform-Grouped Train Boards** — live departures grouped under platform headers (`Platform 1`, `Platform 2`, …) with real carriage counts and a **Coach Formation Strip** (`[1]…[10]`).
- **Live Journey Mode & Get-Off Alerts** — tap any upcoming stop (bus or train) to arm a **250 m GPS proximity alert** and open a full-screen **Live Journey** view with a collapsible mini-map and stop-by-stop progress indicator.
- **Arrival Alerts** — tap `2m`, `3m`, or `5m` on any bus/train detail screen for a local notification before you leave.
- **Exact Live Tracking** — tap **Track Bus / Track Train** to follow your service along the direction-matched TfL road polyline with Early / On-Time / Late badges.
- **Calling Stops & Today's Timetable** — full branch chaining on branching rail lines (e.g. Elizabeth line past Whitechapel) plus real calling stops for National Rail services via Realtime Trains.
- **Journey Planner (`Plan` tab)** — `My GPS` | `Enter Location` toggle, UK **postcodes & landmarks** (Nominatim), Step-free & Depart-at/Arrive-by filters, Saved Trips & Recent searches, grouped **Suggested / Bus Only / Tube & Rail / Wheelchair Accessible** cards with real TfL fares, and full-screen step-by-step **Journey Detail** timeline.
- **Dedicated Live Status (`Status` tab)** — searchable 2-column grid of Tube, Elizabeth line, Overground, DLR, and Tram statuses with expandable disruption details.
- **Saved Stops & Home Screen Widget** — persistent bookmarks with live next departures and one-tap **`Widget`** pinning to the **Horizon Live Stop** Android widget.
- **3 Themes** — **Horizon** (default, logo palette), **Light**, and **OLED Dark** remembered across updates.
- **Manual In-App GitHub Updater** — checks releases only when you tap **Check for Updates** in **Options**, downloads inside the app with progress, launches Android's installer, and auto-cleans the cached APK on next launch.
- **Optional Offline SMS Fallback (`87287`)** — toggleable on/off in **Options → Map & Transit**.

## Build
```bash
./gradlew assembleDebug
```
> **Note:** Requires JDK 17+ (`-Dorg.gradle.java.home=/usr/lib/jvm/java-21-openjdk` if your default `java` is a JRE without `javac`) and Android SDK Platform 36.

## Downloads
Grab the latest signed APK from the [Releases](https://github.com/darkside281/HorizonTravelTimes/releases) page.
