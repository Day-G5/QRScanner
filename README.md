# QR & Barcode Scanner (working name)

Android app to scan and create QR codes and barcodes. Kotlin + Jetpack Compose, minSdk 26, target/compile SDK 37.
Free with ads (AdMob banner + occasional interstitial) and a one-time "Remove ads" in-app purchase.

The brand name and package `com.dextral.qrscanner` are placeholders. To rename the package, change
`namespace`/`applicationId` in `app/build.gradle.kts` and move the source folders (Android Studio:
right-click package → Refactor → Rename).

## Features

- **Scan** with CameraX + ML Kit (bundled model, works offline): QR, EAN/UPC, Code 128/39/93, Codabar, ITF,
  Data Matrix, PDF417, Aztec. Torch, pinch-to-zoom, tap-to-focus, and scanning from a gallery image through the
  system photo picker (no storage permission).
- **Smart results**: link (domain shown large, warnings for http / raw IP / punycode / `user@` tricks / link shorteners),
  Wi-Fi (system "add network" dialog on Android 11+, `WifiNetworkSuggestion` on 10, copy password otherwise), contact
  (vCard and MeCard → add contact), phone, SMS, email, geo, calendar event, product barcode (web search), text.
- **Create** QR codes (text, link, Wi-Fi, contact, email, phone) and barcodes (Code 128/39, EAN-13/8, UPC-A, ITF,
  Data Matrix, PDF417, Aztec) with colour options and a contrast warning; save to Pictures/QR Scanner (MediaStore,
  Android 10+; "create document" picker on 8–9) or share.
- **History** in Room (scanned + created), favourites, search, delete, CSV export through the system file picker.
- **Settings**: beep, vibrate, auto-open links (off by default, never for suspicious links), save scans, theme.
- Camera is the only runtime permission.

## Build

Windows (Git Bash). The JDK and SDK are not on PATH, so set them per shell:

```bash
export JAVA_HOME="/c/Program Files/Android/Android Studio/jbr"
export ANDROID_HOME="$LOCALAPPDATA/Android/Sdk"
./gradlew test            # JVM unit tests
./gradlew assembleDebug   # app/build/outputs/apk/debug/app-debug.apk
```

PowerShell: `$env:JAVA_HOME="C:\Program Files\Android\Android Studio\jbr"; .\gradlew.bat assembleDebug`.
`local.properties` (git-ignored) holds `sdk.dir`; Android Studio creates it automatically.
`gradle.properties` has longer network timeouts and more retries for flaky connections.

## Testing

### Automated (JVM, `./gradlew test`)

| Suite | Covers |
|---|---|
| `ResultParserTest` | URL (domain extraction + warnings, unsafe schemes stay text), Wi-Fi (escapes, WPA/WPA3/WEP/open, hidden), vCard + MeCard, phone, SMS, mailto/MATMSG, geo, calendar events (UTC/TZID/all-day), EAN/UPC/ISBN, text, malformed input never throws |
| `CodeGeneratorTest` | Every creatable format is encoded then decoded again with ZXing's reader; EAN/UPC check digits; input validation; payload builders round-trip through the parser; colour contrast warnings |
| `CsvExporterTest` | RFC 4180 quoting, spreadsheet formula-injection guard, LIKE-escaping for history search |
| `InterstitialPolicyTest` | Ad frequency cap |

### On a device (not covered by unit tests)

```bash
"$ANDROID_HOME/platform-tools/adb" devices
"$ANDROID_HOME/platform-tools/adb" install -r app/build/outputs/apk/debug/app-debug.apk
```

Checklist (print or display these on a second screen / use a free online QR generator):

1. First launch: camera permission prompt; deny → explanation + "Open app settings" + gallery scan still works.
2. Scan a QR code of each kind: link, Wi-Fi, vCard, phone, SMS, email, geo, calendar event, plain text. Check the
   result screen and each action (open, add contact, add to calendar, map, connect Wi-Fi).
3. Scan a retail barcode (EAN-13/UPC-A) → "Search the web". Scan Code 128, Data Matrix and PDF417 samples.
4. Torch button, pinch-to-zoom on a small/far code, rotate the phone, switch tabs and come back (camera resumes).
5. Gallery: pick a screenshot containing a QR code → result; pick an image without a code → message.
6. Links: `http://` and `https://user@host`, an IP URL and a `bit.ly` URL show warnings. With "Open links
   automatically" on, a clean https link opens immediately but suspicious ones still show the result screen.
7. Create: each type; the preview updates; Save → image appears in Photos under "QR Scanner"; Share → a chat app
   receives a PNG. Scan the saved image with another phone to confirm it decodes. Try a low-contrast colour pair (warning).
8. History: entries from scans and created codes, star, search, delete, clear with/without keeping favourites,
   Export CSV → open the file in a spreadsheet.
9. Ads (debug builds use Google's test ads): banner on Create and History only; an interstitial test ad after about
   four finished scans/creations (at most every 3 minutes) and never over the camera. Settings → Remove ads needs a
   Play track (see below); with it bought the banner and interstitials disappear.
10. EU consent: with a test device id set in `AdsManager.debugTestDeviceId` the UMP form appears; Settings shows
    "Privacy and ad choices" when Google requires it.
11. Android 8, 10, 11 and 14+ if possible: Wi-Fi add flow differs (8–9 copy only, 10 suggestion, 11+ system dialog);
    saving an image on 8–9 uses the "create document" picker.

## Signed release AAB

Never commit a keystore. Create one once and keep it backed up outside the repo:

```bash
"$JAVA_HOME/bin/keytool" -genkeypair -v -keystore ~/keys/qrscanner-upload.jks -alias upload -keyalg RSA -keysize 4096 -validity 10000
```

Create `keystore.properties` in the repo root (git-ignored):

```
storeFile=C:/Users/<you>/keys/qrscanner-upload.jks
storePassword=...
keyAlias=upload
keyPassword=...
```

Put real monetization IDs and the hosted privacy-policy URL in `~/.gradle/gradle.properties` (or pass `-P`), never in the repo:

```
ADMOB_APP_ID=ca-app-pub-xxxxxxxx~yyyyyyyy
ADMOB_BANNER_ID=ca-app-pub-xxxxxxxx/zzzzzzzz
ADMOB_INTERSTITIAL_ID=ca-app-pub-xxxxxxxx/wwwwwwww
IAP_REMOVE_ADS_ID=remove_ads
PRIVACY_POLICY_URL=https://your.domain/qrscanner/privacy
```

Without them, release builds fall back to Google test IDs and a placeholder privacy URL (build warnings are printed; add `STRICT_RELEASE=true` to make that a build error). Debug builds always use test ads. Then:

```bash
./gradlew bundleRelease   # app/build/outputs/bundle/release/app-release.aab
```

Without `keystore.properties` the AAB is unsigned (fine for checking that the build works, not uploadable).
Enroll in Play App Signing and upload the signed AAB. Create the in-app product `remove_ads` (one-time,
non-consumable) in Play Console → Monetize → Products before testing billing with a license-tester account on an
internal testing track. Bump `versionCode` for every upload.

## Play Console notes

- Camera is the only dangerous permission; `uses-feature camera` is not required, so tablets without cameras can install (gallery scanning works).
- No storage, location, contacts or microphone permissions. No `QUERY_ALL_PACKAGES`.
- Ads declaration: yes. Data safety answers, listing copy, privacy policy and design briefs: `store/` and `PRIVACY_POLICY.md`
  (host the policy at a public URL and set `PRIVACY_POLICY_URL`).
- Use real AdMob IDs only in release builds; clicking your own live ads can get the account suspended.

Architecture: `docs/ARCHITECTURE.md`.
