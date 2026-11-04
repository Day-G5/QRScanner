# Architecture

Single-module Android app, manual dependency injection (`AppContainer`), no ViewModels: screens keep UI state in
`rememberSaveable` and read Room/DataStore-style flows directly. Everything with logic lives in plain Kotlin classes
that the JVM unit tests exercise.

```
com.dextral.qrscanner
├── QRScannerApp / AppContainer     creates the database, settings, billing, ads; holds `currentResult`
├── MainActivity                    edge-to-edge, starts billing + consent/ads, applies the theme setting
├── scan/
│   ├── CodeFormat, ParsedCode      domain types (no Android classes)
│   ├── ResultParser                raw text → URL / Wi-Fi / Contact / Phone / SMS / Email / Geo / Event / Product / Text
│   ├── Scanner.kt                  ML Kit client + format mapping, gallery decoding, CameraX composable
│   └── ScanResult                  what the result screen shows
├── generate/
│   ├── CodeGenerator, Payloads     ZXing encoding, validation, check digits, payload builders, colour contrast (pure JVM)
│   └── ImageExport                 PNG via MediaStore / CreateDocument / FileProvider share
├── actions/CodeActions             intents for each result action; clipboard; Wi-Fi suggestions
├── data/                           Room (history), CsvExporter
├── settings/SettingsRepository     SharedPreferences-backed StateFlow
├── ads/                            UMP consent, AdMob init, interstitial + frequency cap, adaptive banner
├── billing/BillingManager          one-time "remove ads" (INAPP), cached entitlement
└── ui/                             Compose screens + navigation
```

## Flows

**Scan**: `CameraScanner` (LifecycleCameraController: preview, pinch-zoom, tap-to-focus, ImageAnalysis) →
ML Kit → first non-empty code → `ScanScreen` locks (one detection per resume) → `AppNav.onScanned` beeps/vibrates,
parses, writes history (if enabled), stores `currentResult`, then opens the result screen (or opens a clean https
link directly when auto-open is on). The lock resets on `ON_RESUME`, so returning from the result screen rescans.

**Result**: `ResultScreen` renders by `ParsedCode` subtype. Leaving it goes through
`AdsManager.onActionFinished`, which counts the action and may show an interstitial before popping back, so ads never
overlay the camera. History reuses the same screen via `currentResult`.

**Create**: form state → payload (`Payloads`) → `CodeGenerator.encode` off the main thread (150 ms debounce) → bitmap
preview. Save/Share record a CREATED history row once per payload.

## Safety decisions

- Only `http(s)` links are ever opened; `javascript:`, `intent:`, `file:` etc. parse as plain text.
- The link result shows the host large, plus warnings (http, IP host, punycode, `user@`, shorteners).
  Auto-open is off by default and skipped whenever any warning applies.
- Wi-Fi passwords are copied with the clipboard "sensitive" flag.
- CSV export neutralises cells that start with `= + - @` (formula injection).
- History is excluded from cloud backup/device transfer (`backup_rules`, `data_extraction_rules`).

## Ads and billing

Same wiring as the sister FileShare project: UMP consent → `MobileAds.initialize` only when `canRequestAds()`;
debug builds use Google test IDs, release IDs come from gradle properties. Banners are shown on History and Create
only. Interstitial cap: at least 4 finished actions since the last ad and 3 minutes apart (`InterstitialPolicy`).
`BillingManager` caches the entitlement in SharedPreferences and refreshes from Play on start ("Restore purchase" re-runs it).
