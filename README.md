# CalnUtility

An all-in-one, offline-first Android utility suite built with **Kotlin**, **Jetpack Compose**, and **Material 3** — combining an expression-editable scientific calculator, multi-output converter, step-by-step date & age calculator, precision compass & 2-axis leveler, festival & reminder calendar, smart link router, permission auditor, and screen-time tracker into a single lightweight app.

[![Android CI](https://github.com/devangdarji/CalnUtility/actions/workflows/android-build.yml/badge.svg)](https://github.com/devangdarji/CalnUtility/actions/workflows/android-build.yml)
[![Release APK](https://github.com/devangdarji/CalnUtility/actions/workflows/release.yml/badge.svg)](https://github.com/devangdarji/CalnUtility/actions/workflows/release.yml)
[![License: GPL v3](https://img.shields.io/badge/License-GPLv3-blue.svg)](#license--attribution)
![Min SDK](https://img.shields.io/badge/Min%20SDK-24%20(Android%207.0)-3DDC84)
![Target SDK](https://img.shields.io/badge/Target%20SDK-35-3DDC84)

---

## Features

### 1. Calculator
- **Editable Expression Input**: Tap anywhere inside an expression to move the cursor and edit digits or operators inline without clearing the calculation.
- **Big Accessible Keypad + Scientific Tray**: Clean 5-row main keypad paired with an expandable top Scientific function tray (`sin`, `cos`, `tan`, `log`, `ln`, `√`, `π`, `e`, `!`, `^`) and **Rad / Deg** toggle.
- **Custom Button Shapes & History**: Choose Circle, Rounded Square, or Squircle button styles in Settings, plus persistent calculation history and live expression preview.

### 2. Multi-Output Unit, Base, Timezone & BMI Converter
- **Category Grid Home**: Visual tile picker covering **Length**, **Mass**, **Volume**, **Temperature**, **Area**, **Speed**, **Data Storage**, **Energy**, **Time**, **Pressure**, **Number Base** (`BIN`, `OCT`, `DEC`, `HEX`), **World Timezones**, and **BMI Calculator**.
- **Simultaneous Multi-Unit Output**: Type once in any source unit and inspect up to 5-decimal-precision results across multiple target units at once.

### 3. Date & Age Calculator
- **Step-by-Step Visual Date Picker & Direct Typing**: Pick dates via 3-column Year -> Month -> Calendar Day grids (with editable breadcrumbs) or switch to direct `DD-MM-YYYY` text entry.
- **Separate Result Tiles**: Dedicated cards for exact age (`Years / Months / Days`), `Total Days`, `Total Hours`, `Next Birthday` countdown, **Date Difference**, and **Add / Subtract Days** (`dd-MM-yyyy`).

### 4. Precision Compass & 2-Axis Leveler
- **Fixed-Pointer Rotating Dial Compass**: Rotating circular rose under a fixed center alignment crosshair, magnetic sensor tilt compensation, heading readout, directional sector green glow, haptic detents, and synthetic watch-click audio feedback on alignment.
- **Dual-Mode Spirit Level**: Separate **Horizontal Edge** (`—`) and **Vertical Plumb** (`|`) alignment modes alongside simultaneous `Vertical (Y)` and `Horizontal (X)` degree readouts, flat surface bubble gauge, and `Calibrate 0°` / `True 0°` controls.

### 5. Calendar n Events (Festivals, Notes & Reminders)
- **Swipeable Month Pager (2025–2030)**: Built-in calendar dataset of Hindu, Indian national, and World observances (`assets/festivals_2025_2030.json`) displayed chronologically from day 1 to end of month (`dd-MM-yyyy`).
- **Inline Month Filters & Date Highlighting**: Switch between **All**, **Festivals**, and **Remember** counts for the active month; tapping any day highlights matching items right in the month list while pinned items stay at the top.
- **Notes, Events & Recurring Alerts**: Create pinned notes or recurring reminders (`One-time`, `Daily`, `Weekly`, `Monthly`, `Yearly`) with scheduled `AlarmManager` notifications (day-before reminders + custom time banner/ringtone).

### 6. Open Link With (Smart Link Router)
- **Android App Chooser Integration**: Intercepts `http` / `https` links (optional) to preview the target URL, strip tracking query parameters (`utm_*`, `fbclid`, `gclid`, `igshid`, etc.), and route cleanly to any installed browser or target app.
- **In-App Router & History**: Paste or edit any URL directly inside the app and view recently routed links.

### 7. Privacy & App Permission Dashboard
- **User / System / All Filter**: Filter installed apps by **User**, **System**, or **All**, search by name/package, and multi-filter by sensitive runtime permissions (Camera, Microphone, Location, Contacts, Storage, Notifications, Usage Stats, etc.).
- **Full-Screen App Inspector**: View granted vs. requested permissions, plain-English explanations of what each permission grants, install/update timestamps, and one-tap jump to Android App Info.

### 8. Screen Time & Wellbeing
- **UsageStats Analytics**: Track daily app usage time, launch/unlock summary, **Pie Chart** top-app breakdown, and **7-Day History Bar Chart** using `UsageStatsManager`.
- **Daily Budget Alerts & Wellbeing Shortcut**: Configure daily usage thresholds monitored periodically by `WorkManager`, plus quick access to system Usage Access settings and Digital Wellbeing.

### 9. Data Usage & Network Insights
- **This Month, Last Month, 7 Days & Today**: Uses Android's `NetworkStatsManager` for accurate combined and split **Mobile Data vs. Wi-Fi** consumption (`Download ↓` / `Upload ↑`, Foreground vs. Background split, Daily Average, Peak Day, and Month-End Projection).
- **Stacked Daily Trend & App Share Graphs**: Daily Mobile + Wi-Fi stacked bar chart, top apps donut share chart, custom monthly mobile plan quota tracker, app-wise drill-down dialog, and shortcut to Android's native Data Usage meter.

### 10. Live System Stats & Resource Monitor
- **Zero-Background Foreground Polling**: Samples live system metrics only while actively viewed (configurable `1s / 2s / 5s` or Pause), with 0% background battery drain.
- **Vital Telemetry + Rolling Sparkline Graphs**: Live **Memory (RAM)**, **Download / Upload Network Speed & Wi-Fi/Cellular link details**, **Per-Core CPU Clock Frequencies** (when permitted by device kernel/SELinux), **Battery Temp / Current / Watts / Thermal Status**, **Internal Storage**, **System Uptime / Deep Sleep**, and **Display Refresh Rate**.

### 11. Storage & Native File Manager Shortcuts
- **Category Breakdown & Visual Bar**: Splits used storage across **Apps & Data**, **Clearable App Cache**, **Videos**, **Photos & Images**, **Audio & Music**, **Docs / Downloads / `Android/data`**, and **Android OS & System**, plus file-system block size and health badge.
- **Top Storage & Cache Hogs**: Lists highest-consuming apps and caches with tap-to-open **App Info**.
- **Native AOSP & OEM File Shortcuts**: Compact header `Files ↗` pill and bottom shortcuts to launch Android's native AOSP `DocumentsUI` file manager (with `Android/data` & OBB access), detected OEM file managers (ColorOS / OxygenOS / Xiaomi / Samsung / Files by Google), and OS Storage Settings.

### 12. Themes & Personalization
- **Light, Dark, AMOLED Black & System Theme Modes**
- **6 Curated Accent Palettes** + Android 12+ Material You Dynamic Color toggle
- Global Haptic Feedback, Sensor Alignment Sound, Keep Screen On (Sensors), Calculator Button Shape, Settings & Notes JSON Backup/Restore, and About App card.

---

## Project Structure

```text
calnutility/
├── .github/workflows/
│   ├── android-build.yml              # CI: unit tests & debug APK build on push/PR
│   └── release.yml                    # Tag-based APK builder & GitHub Release publisher
├── app/
│   ├── build.gradle.kts               # App config + -PversionName / -PversionCode overrides
│   └── src/
│       ├── main/
│       │   ├── AndroidManifest.xml
│       │   ├── assets/festivals_2025_2030.json
│       │   ├── java/com/calnutility/app/
│       │   │   ├── CalnUtilityApp.kt
│       │   │   ├── MainActivity.kt
│       │   │   ├── core/
│       │   │   │   ├── data/{AppPreferences,BackupManager}.kt
│       │   │   │   ├── haptics/HapticHelper.kt
│       │   │   │   ├── theme/{Color,Theme,Type}.kt
│       │   │   │   └── ui/AppIconImage.kt
│       │   │   ├── features/
│       │   │   │   ├── calculator/{CalcHistoryStore,CalculatorScreen,ExpressionEvaluator}.kt
│       │   │   │   ├── calendar/{CalendarDataStore,FestivalCalendarRepository,FestivalCalendarScreen,ReminderScheduler}.kt
│       │   │   │   ├── converter/UnitConverterScreen.kt
│       │   │   │   ├── datausage/{DataUsageRepository,DataUsageScreen}.kt
│       │   │   │   ├── datecalculator/DateCalculatorScreen.kt
│       │   │   │   ├── linkrouter/{LinkRouterActivity,LinkRouterScreen,LinkUrlHelper}.kt
│       │   │   │   ├── privacy/{PermissionDashboardRepository,PermissionDashboardScreen}.kt
│       │   │   │   ├── screentime/{ScreenTimeMonitorWorker,ScreenTimeRepository,ScreenTimeScreen}.kt
│       │   │   │   ├── sensors/{CompassAndLevelScreen,OrientationSensorManager}.kt
│       │   │   │   ├── settings/SettingsScreen.kt
│       │   │   │   ├── stats/{SystemStatsRepository,SystemStatsScreen}.kt
│   │   │   │   │   └── storage/{StorageRepository,StorageScreen}.kt
│       │   │   └── navigation/AppDestination.kt
│       │   └── res/
│       └── test/java/com/calnutility/app/ExpressionEvaluatorTest.kt
├── gradle/libs.versions.toml
├── gradlew / gradlew.bat
└── settings.gradle.kts
```

---

## Tech Stack

- **Language & UI**: Kotlin `2.0.21`, Jetpack Compose (BOM `2024.12.01`), Material 3, Navigation Compose
- **Persistence & Async**: Jetpack DataStore Preferences, Kotlinx Serialization JSON, Kotlin Coroutines, WorkManager
- **Platform APIs**: `SensorManager` (Rotation Vector / Accelerometer + Magnetometer), `UsageStatsManager`, `AlarmManager`, `PackageManager`, `AudioTrack`

---

## Permissions & Privacy

CalnUtility operates **100% offline** with **zero analytics, ads, or network telemetry**.

| Permission | Purpose |
| :--- | :--- |
| `PACKAGE_USAGE_STATS` | Optional user-granted permission for the Screen Time dashboard and usage alerts |
| `QUERY_ALL_PACKAGES` | Lists installed apps in the Privacy & Permissions Auditor and Link Router chooser |
| `POST_NOTIFICATIONS` | Delivers user-scheduled Remember event reminders and optional daily screen-time alerts |
| `SCHEDULE_EXACT_ALARM` | Fires Calendar Remember alerts reliably at the user's chosen time |
| `RECEIVE_BOOT_COMPLETED` | Re-schedules active Remember notifications after device reboot |
| `VIBRATE` | Provides tactile haptic feedback across keypad and compass/level alignment |

---

## Building & Releasing

### Prerequisites
- **JDK 17**
- **Android SDK** (`compileSdk 35`, `minSdk 24`)

### Build Locally
```bash
# Run unit tests
./gradlew testDebugUnitTest

# Build debug APK
./gradlew assembleDebug

# Build with a custom version string & code
./gradlew assembleDebug -PversionName="1.4.0" -PversionCode=10400
```

### Manual Tag-Based GitHub Release Workflow
Trigger [`.github/workflows/release.yml`](.github/workflows/release.yml) manually from **Actions → Release APK → Run workflow** and enter your version/tag (e.g., `v1.4.0` or `1.4.0`):
1. Extracts the version from your entered tag (`v1.4.0` -> `versionName = 1.4.0`, `versionCode = 10400`).
2. Runs unit tests (`testDebugUnitTest`) and builds APKs injecting that version directly into `BuildConfig.VERSION_NAME` & `BuildConfig.VERSION_CODE`.
3. Signs the release APK if repository secrets (`KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`) are configured, or packages an installable `CalnUtility-v<version>.apk`.
4. Creates the tag & GitHub Release and attaches the `.apk` assets with auto-generated release notes.

---

## License & Attribution

- Built with inspiration and open-source reference from:
  - [**Unitto**](https://github.com/sadellie/unitto) (GPL-3.0) — calculator expression architecture & Material 3 converter concepts
  - [**MBCompass**](https://github.com/MubarakNative/MBCompass) (GPL-3.0) — compass & leveler sensor ideas
- Distributed under the **GNU General Public License v3.0 (GPL-3.0)**.
