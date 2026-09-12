# Trail

The hiking sub-app for **omni_outdoors**. Native Android — Kotlin, Jetpack
Compose, Room, MapLibre.

Built against a survey of what AllTrails, Gaia GPS, onX Backcountry, Komoot and
FarOut ship in 2026, and — more usefully — against what their users complain
about.

## Why native

The two features that decide this category are multi-hour background GPS with
real battery control, and offline tile storage. Both are exactly where
cross-platform frameworks fight the OS. A foreground service with a declared
`location` type, `WorkManager`, and MapLibre's native offline store give control
that a JS or Dart bridge does not.

## Table stakes — what a competitive trail app must have

| # | Feature | Where |
|---|---------|-------|
| 1 | Offline maps, by region **and** by route corridor | `offline/OfflineMapManager.kt`, `offline/TileDownloader.kt` |
| 2 | True GPS track recording, survives screen-off and swipe-away | `record/TrackingService.kt`, `record/TrackRecorder.kt` |
| 3 | Elevation profile with live position on it | `geo/Elevation.kt`, `ui/common/ElevationProfileChart.kt` |
| 4 | Off-route alerts, audible, debounced | `geo/Routing.kt`, `TrackingService.raiseOffRouteAlert` |
| 5 | Battery profiles with honest hour estimates | `record/BatteryProfile.kt` |
| 6 | Categorised waypoints with photos | `data/db/Entities.kt` → `WaypointEntity` |
| 7 | Multiple base layers incl. slope shading | `geo/TileMath.kt`, layer ids in `OfflineMapManager` |
| 8 | Weather at the walk's hour, at the trail's coordinates | `weather/WeatherClient.kt` |
| 9 | Dated trail conditions | `data/model/ConditionFreshness.kt` |
| 10 | Live location share to contacts | `safety/LifelineManager.kt` |
| 11 | Wear OS app | `wear/` |
| 12 | Search and filter on the things people choose on | `data/repo/TrailRepository.kt` |
| 13 | Route builder, snap **and** direct modes | `TrailRepository.saveRoute`, `Routing.snapToPath` |
| 14 | Share a route by link | deep link in `AndroidManifest.xml` |
| 15 | Trip log with totals | `ui/trips/TripLogScreen.kt` |
| — | GPX/KML import and export | `gpx/GpxIo.kt` |

## Where this deliberately beats the incumbents

**A dead-man switch, not just a panic button.** Live sharing is table stakes.
The half nobody ships is the half that works when you cannot: stop moving for
45 minutes, miss a check-in, or fail to return by your stated time, and your
contacts are told automatically. Someone who has fallen is by definition not in
a position to tap SOS. Survives reboot (`safety/BootRecoveryReceiver.kt`) and
app death (`WorkManager`), because those are the scenarios, not the edge cases.

**Conditions that age honestly.** Stale crowdsourced data is the loudest
complaint against every competitor. Reports decay exponentially with a half-life
that depends on what was reported — trees across a path stay there for months,
mud dries in days. Nothing recent enough surviving yields *"no recent reports"*
rather than a confident status invented from one comment last spring.

**GPS-verified reports.** A report is marked verified only if the reporter's own
recorded track put them on that trail around the time they say. The prompt fires
at the *end of a walk*, when memory is minutes old and GPS can confirm it —
rather than waiting for people to volunteer a report days later from home, which
is precisely why incumbent condition data is both stale and unverifiable.

**Destructive actions kept away from the record button.** AllTrails puts save
and clear beside the recording control and users report losing walks to it. Here
there is no discard anywhere near stop; deletion lives in the trip log behind a
confirmation that names what is being lost.

**A watch face that will give you the whole screen.** `DataDensity.NONE` exists
because the recurring complaint about every competitor's watch app is stat rows
shrinking the map to a postage stamp.

**"No offline map here", while you still have signal.** Checked on the trail
page, not discovered at the trailhead.

**Freezing level against the trail's own high point.** The single most useful
derived number for a hill walk. No mainstream app surfaces it.

**One waypoint store across the suite.** `WaypointEntity.app` is what makes
omni_outdoors a suite rather than four apps in a trench coat — the spring logged
while fishing is still a water source when you walk through in August. onX has
the sibling apps and keeps them siloed as separate paid products.

## The elevation filter is measured, not guessed

Summing every positive delta between raw GPS fixes invents hundreds of metres of
climb on a flat walk — the classic way a hiking app loses credibility, because
the user knows the towpath was flat.

The smoothing window and threshold were swept against simulated tracks rather
than chosen by taste. `WINDOW = 9, THRESHOLD_M = 4.0` is the loosest pair that
reports **zero** phantom climb on a flat walk under 2 m of altimeter jitter,
while recovering 796 m of a true 800 m ascent. A 5-sample window at 3 m leaks
tens of metres of invented climb over a few hours.

## Tests

```sh
./gradlew :app:testDebugUnitTest
```

The `geo` package is deliberately free of Android types so the hard logic runs
on the JVM with no emulator — distance, elevation filtering, off-route
debouncing, simplification, tile arithmetic and the polyline codec. **55 tests,
all passing.**

> **Note:** only the pure-Kotlin core has been executed. The Android-framework
> code (service, Room, MapLibre, Compose) is written but has not been compiled
> here — this environment has no Android SDK. Run a real `./gradlew assembleDebug`
> before trusting it.

## Configuration

No tile server is hardcoded. Bulk downloading is against the terms of most
public tile services, so the style URL is a build input:

```sh
./gradlew assembleDebug -Ptrail.styleUrl=https://your-tile-source/style.json
```

Weather defaults to Open-Meteo; override with `-Ptrail.weatherUrl=`.

## Merging into omni_outdoors

Dependency injection is a hand-rolled container (`TrailGraph.kt`), not Hilt, so
it drops in beside sibling sub-apps with their own DI without a second
annotation processor arguing about the application class. The Gradle version
catalogue is self-contained for the same reason.
