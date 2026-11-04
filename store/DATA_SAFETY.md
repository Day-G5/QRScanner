# Google Play Data Safety and Declarations (draft)

Use this as a worksheet when filling in the Play Console forms. Google's definitions take precedence. Recheck the form against the current Play Console help pages before submitting.

Key Play definitions used below:
- "Collected" means data is transmitted off the device to the developer or a third party. Data that stays on the device is not "collected."
- "Shared" means transferred to a third party.

## 1. Data collected and shared

QR & Barcode Scanner itself collects no personal data. Scanning, history and camera images stay on the device. The Google AdMob SDK (ads) collects some data on the device. Answer as follows, following Google's AdMob data-disclosure guidance:

| Data type (Play category) | Collected | Shared | Purpose | Notes |
|---|---|---|---|---|
| Device or other IDs (advertising ID) | Yes | Yes | Advertising or marketing | Collected and shared by AdMob for ads and measurement. Resettable by the user in Android settings. |
| Approximate location | Yes (AdMob, derived from IP address) | Yes | Advertising or marketing | This is the ad SDK only. The app itself does not use location. |
| App interactions | Yes | Yes | Advertising or marketing | Ad interactions as reported by AdMob. |

Data NOT collected by the developer:
- Scanned content, created codes and history (stored only on the device).
- Camera images and gallery images used for scanning (processed on the device).
- Contacts, messages, photos, files, and installed apps.
- Personal info, account info, financial info, health info.
- Purchase details (Google Play Billing processes the "Remove ads" purchase; the developer does not receive payment details).

Declare "No" for the developer collecting personal info. Declare the ad SDK data above, because it is collected by a third-party SDK integrated in the app.

Note on the link feature: when the user opens a link, or taps a product barcode search, the user's browser contacts that website or search page. This is user-initiated browsing, not data collection by the developer. Confirm this reading before submitting.

## 2. Data encrypted in transit

Answer for the data the app transmits off the device: "Yes, all data is encrypted in transit." This is true for the ad SDK traffic, which uses HTTPS.

## 3. Data deletion

- Users can delete individual history items, or clear the history, inside the app at any time.
- Users can turn off saving scans in Settings.
- Uninstalling the app removes its data on the device, including the history database.
- History is excluded from cloud backup.
- CSV files exported by the user are saved to a location the user chose. They are user files and are not deleted by uninstalling the app.
- Developer-side deletion: not applicable, because the developer does not store user data. Advertising data is handled by Google under its own policies, and users can reset or delete their advertising ID in Android settings.

## 4. Account

- Does the app allow account creation? No.
- Does the app provide a way to request account deletion? Not applicable. No accounts exist.

## 5. Play Console declarations

### Ads declaration

- Does the app contain ads? Yes.
- Ads are shown through Google AdMob: banner ads on the History and Create screens, and an occasional full-screen interstitial. Interstitials never appear on the camera screen.
- Google UMP consent is used where required.

### Target audience and content

- Suggested target age group: 13 and over (general audience).
- Do not designate the app as primarily directed at children. Do not opt into the Designed for Families program.
- Keep AdMob child-directed treatment set to "no" (not child-directed).

### In-app purchases

- Contains in-app purchases: Yes. One-time "Remove ads" purchase through Google Play Billing.

### Permissions declarations

Declared and used:
- CAMERA (runtime permission, for scanning codes with the camera).
- INTERNET and ACCESS_NETWORK_STATE (ads, billing).
- VIBRATE (optional vibration on scan).
- ACCESS_WIFI_STATE and CHANGE_WIFI_STATE (adding a scanned Wi-Fi network, only when the user chooses it).
- com.android.vending.BILLING (Remove ads purchase).
- Added by libraries in the merged manifest (verified in the debug build): com.google.android.gms.permission.AD_ID and ACCESS_ADSERVICES_AD_ID / ATTRIBUTION / TOPICS (AdMob; declare the Advertising ID in Play Console's Ads ID question as used for advertising), WAKE_LOCK and FOREGROUND_SERVICE (CameraX / ML Kit / AdMob internals; the app starts no foreground service).

Not used, and must not be declared:
- Storage and media permissions (READ_MEDIA_IMAGES, READ_MEDIA_VIDEO, READ_EXTERNAL_STORAGE). Gallery images are chosen through the Android system photo picker. CSV export uses a location the user picks.
- MANAGE_EXTERNAL_STORAGE ("All files access").
- Location, contacts, microphone, and QUERY_ALL_PACKAGES.

Check the merged manifest before submission. If any "not used" permission is present, remove it or justify it.

## 6. Permissions rationale (for the Play Console and reviewers)

- Camera: the only dangerous permission. Needed to read codes with the live camera preview. The feature is optional: the app declares no required camera feature, and gallery scanning works without camera access. Frames are processed on the device and are not stored or sent.
- Wi-Fi state and change: used only when the user chooses "add network" on a scanned Wi-Fi code.
- Vibrate: used only for the optional vibration on scan.
- Internet and network state: ads (AdMob) and billing. The scanner does not need the internet to read codes.
- Billing: the one-time "Remove ads" purchase.
- No storage permissions: images are picked with the system photo picker, and exports are saved where the user chooses.

## 7. Store listing requirements

- Privacy policy URL: the published version of PRIVACY_POLICY.md. Fill in [CONTACT EMAIL] and [DATE] first.
- App access: no login needed; all features are available without an account.
- Ads: declared (see above).
- Contact details: use the placeholder contact address (support@example.com) until the real one is set.
