# Sereno

A weather app for Android that is honest about uncertainty.

Most weather apps show you one number and hope you don't ask where it came from.
Sereno runs several of the world's numerical weather models side by side, blends
them according to which one deserves to be trusted at that range, and then tells
you how much the models actually agree — in a sentence, not just a score.

**Simple when you want it. Deep when you need it.**

---

## Install and update

Download the APK from the
[latest release](https://github.com/StefanoNevePsy/WoWeather/releases/latest)
and open it on the phone. From version 2.0 on, Sereno updates itself from there:
it checks the latest release, downloads the APK on Wi-Fi, and installs it only
if the SHA-256 matches the one GitHub publishes, the package is the same, the
version is higher and the signing certificate is the one already installed.
Automatic checks can be turned off in Settings.

To publish a version: raise `versionCode` and `versionName` in
`app/build.gradle.kts`, commit, then publish a release on GitHub with a new tag
such as `v2.1`. `.github/workflows/release.yml` tests, builds and attaches the APK.

To build by hand: `./gradlew :app:assembleRelease` with `ANDROID_HOME` set.

**The signing key is public.** `keystore/sereno-dev.jks` and its password are in
this repository, so anyone can sign an APK that Android accepts as an update.
The app only installs files from this repository's releases, but do not install a
Sereno APK that comes from anywhere else.

## Requirements

- JDK 17 or newer
- Android SDK with platform 36 and build-tools 36.0.0
- Gradle 8.13+ (a wrapper is included)
- minSdk 26 (Android 8.0), targetSdk 36

| Sky | Papercut | Poster | Dials |
|---|---|---|---|
| ![](docs/screenshots/sky.jpg) | ![](docs/screenshots/papercut.jpg) | ![](docs/screenshots/poster.jpg) | ![](docs/screenshots/dials.jpg) |

| Phosphor | Watercolour | Neon | Pixel |
|---|---|---|---|
| ![](docs/screenshots/phosphor.jpg) | ![](docs/screenshots/watercolour.jpg) | ![](docs/screenshots/neon.jpg) | ![](docs/screenshots/pixel.jpg) |

| Radar | Days | Satellite | Models |
|---|---|---|---|
| ![](docs/screenshots/map-radar.jpg) | ![](docs/screenshots/days.jpg) | ![](docs/screenshots/map-satellite.jpg) | ![](docs/screenshots/lab.jpg) |

---

## Where the forecast comes from

| Provider | Used for |
|---|---|
| **Open-Meteo** | Gateway to ten models, current conditions, 15-minute precipitation, ensemble, air quality and pollen, place search. CC BY 4.0. |
| **ItaliaMeteo · ARPAE** | ICON-2I, 2.2 km, Italy |
| **MeteoSwiss, Météo-France, DWD, Met Office** | Regional models around the Alps and Europe |
| **ECMWF** | IFS at 9 km, AIFS, and the 51-member ensemble behind the ranges |
| **NOAA** | GFS, kept at low weight as the model to disagree with |
| **Protezione Civile** | National radar, 1 km, every 5 minutes. CC BY-SA 4.0. |
| **MeteoAlarm** | Official warnings |
| **EUMETSAT** | Meteosat Third Generation cloud imagery and lightning |
| **RainViewer** | Radar outside Italy |
| **Esri Gray Canvas** | Basemap tiles, no API key |

### How they are combined

The blend is a lead-time-weighted mean, per field, per hour, skipping nulls. The
weighting encodes one idea — **resolution wins early, physics wins late**:

- a 2.2 km regional model resolves Apennine convection that a 25 km global model
  can only smear, so **ICON-2I dominates the first two days** — then stops
  existing, because it does not run past 72 h;
- **ECMWF IFS climbs** as the regional models drop out and peaks from day 5;
- **AIFS** sits just below its deterministic sibling;
- **GFS** stays at a low flat weight throughout, so that when it is the odd one
  out you can see it.

A model that returns nothing for your location simply never votes — no bounding
boxes required.

### Confidence

The confidence score weighs temperature spread, whether the models agree it
rains *at all* (the heaviest term, because that is the disagreement that ruins
an afternoon), the spread in amounts, wind spread, and how many models answered.
That is then multiplied by a predictability ceiling that falls with lead time,
so unanimity at day 9 still cannot read as certainty. Too few models imposes a
hard cap: one deterministic run can never reach "high".

Every score is accompanied by a generated sentence naming the models and what
they do or do not agree about. It is produced deterministically, offline, from
the numbers — there is no language model involved, by design, because the output
has to be reproducible, auditable and correct in two languages.

---

## What it does

- Current conditions, hourly forecast and 16 days, blended from ten models
- Confidence with plain-language explanations, and ranges from a real ensemble
- "Rain in 35 to 50 min", from the radar where there is one: always a range
- Advice for the day: best time outdoors, umbrella, clothing, strong sun
- Animated map: radar, satellite, lightning, and the model forecast as its own layer
- Official and derived warnings, never confused with one another
- Sun and moon, pollen, comparison with yesterday
- Models screen: every model as its own line, with the weights in force
- Widget, notifications, saved places, offline use, Italian and English
- Updates itself from GitHub

## Design

Eight languages, chosen in Settings, that share the facts and nothing else. Each
has its own scene, typeface, navigation, charts, controls and transitions:

- **Sky**: the real sky, lit by where the sun or moon actually is
- **Papercut**: a theatre of cut card and hanging clouds
- **Poster**: one flat idea per kind of weather, set in huge type
- **Dials**: aviation instruments, with needles that overshoot and settle
- **Phosphor**: a pocket LCD by day, a glowing terminal by night
- **Watercolour**: a painter's notebook, where every quantity is an amount of pigment
- **Neon**: the weather as a glass sign above a wet street
- **Pixel**: a side-scroller whose hero carries an umbrella when it rains

There is no Material component anywhere; everything is drawn on
`compose-foundation`. Continuous motion comes from a single throttled clock read
only while drawing, and stops with reduced motion or battery saver. Scenes are made of
pictures prepared once; `FrameCostTest` fails if a style starts drawing outlines
on every frame.

---

## Architecture

Single module, deliberately.

```
design/     tokens, atmospheres, typography, motion, primitives, drawn icons
domain/     pure Kotlin: models, synthesis, confidence, nowcast, narrative, severe
data/       providers behind capability interfaces, HTTP, cache, prefs, location
ui/         screens, charts, components
widget/     RemoteViews home-screen widget
work/       background refresh and notifications
```

The domain layer has no Android dependencies, which is why the part most likely
to be quietly wrong is the part that is directly unit-tested.

Providers sit behind `ForecastProvider`, `GeocodingProvider`,
`AirQualityProvider`, `AlertProvider` and `RadarProvider`. Adding Meteoblue or
Meteomatics means implementing an interface; nothing above the repository knows
a vendor's name.

**Sereno never invents a value.** Every field is nullable end to end; a quantity
no model supplied renders as a dash. The one exception is precipitation
probability, which is derived from weighted model agreement when no model
publishes it — and is tagged `Provenance.Derived` so the UI can say so.

### Tests

```bash
./gradlew :app:testDebugUnitTest   # engine + narrative + formatting
./gradlew :app:lintDebug
```

Without an emulator, the screens are rendered to PNG on the JVM through
Robolectric. `SHOTS` is a regular expression choosing which ones; `MAP` draws the
map from the live services:

```bash
SHOTS="poster-" ./gradlew :app:testDebugUnitTest --tests "*PhoneShots"
MAP="Sky:Radar" ./gradlew :app:testDebugUnitTest --tests "*LiveMapShots"
# -> app/build/screenshots/*.png
```

---

## Limitations

- Regional models and the national radar cover Italy and its surroundings. Farther
  away fewer models answer, and confidence falls accordingly.
- Satellite images arrive about 25 minutes after the scan.
- Every source is a free public service: any of them can change its terms or stop.
  Each layer says so when it does not answer, and the rest keeps working.
- The forecast layer of the map samples a 10 by 10 grid, coarser than the radar.
- R8 is off, so the APK is larger than it needs to be.
- Built without a device at hand: verified by unit tests, a full start-up test,
  lint and rendered screens.

---

## Licence and attribution

Weather data by [Open-Meteo](https://open-meteo.com) (CC BY 4.0), from ECMWF,
DWD, NOAA, Météo-France, MeteoSwiss, Met Office and ItaliaMeteo/ARPAE; air quality
and pollen from CAMS. Radar: Radar-DPC, Dipartimento della Protezione Civile
(CC BY-SA 4.0). Warnings: MeteoAlarm. Satellite and lightning: EUMETSAT. Radar
outside Italy: RainViewer. Basemap © Esri, © OpenStreetMap contributors.
Icons by [Lucide](https://lucide.dev) (ISC). Inter, Instrument Serif, Caprasimo,
Nunito, Archivo, B612, VT323, Caveat, Alegreya Sans, Tilt Neon, Barlow and Jersey
are under the SIL Open Font License.
