# Design Briefs

Visual identity: original. Primary color deep indigo. Keep the look simple, flat, and recognizable at small sizes. Do not imitate the logos, icons, color schemes, or layouts of any other scanner, barcode, or QR app. Use only original shapes and the QR & Barcode Scanner name (placeholder).

Suggested palette:
- Primary: #2B3A67 (indigo)
- Dark indigo for contrast: #1C2747
- Light surface: #EEF2FA
- Accent (use sparingly): #F5B041 (amber)
- Text on light: #151B2E

## 1. Adaptive app icon

Deliverables:
- Store icon: 512 x 512 px PNG, 32-bit, no transparency, no rounded corners (Play applies its own mask).
- Adaptive icon layers for Android: foreground and background, each 432 x 432 px canvas, with the artwork inside the 288 x 288 px safe zone at the center.
- Monochrome layer for themed icons (Android 13+): single-color silhouette of the foreground, 432 x 432 px.

Concept:
- Background layer: solid indigo #2B3A67, or a very subtle flat gradient to #1C2747.
- Foreground layer: a simple original mark, such as a small grid of square modules with one module highlighted in amber, or a single abstract lens shape over a few bars. Keep it to 2 to 3 shapes.
- Avoid: a generic corner-bracket viewfinder that matches other scanner apps, letters that look like a known brand, and any shape close to a well-known scanner or QR app icon.

Checks:
- Readable at 48 px.
- Works as a single-color monochrome silhouette.
- Passes a test in circle, squircle, and square masks.

## 2. Feature graphic

- Size: 1024 x 500 px, PNG or JPG, no transparency.
- Text: "QR & Barcode Scanner" and a short line: "Scan and create codes. Works offline."
- Layout: indigo background, the icon mark at left, a stylized QR code module pattern at right with an amber highlight.
- Keep important content away from the edges (at least 40 px margin).
- Do not include Play badges, price text, or claims like "fastest" or "100% safe."

## 3. Phone screenshots (4 to 6 required, 1080 x 1920 px or 1080 x 2400 px)

Each screenshot should use the real app UI with a caption bar at the top. Captions are short, plain, and accurate.

1. Caption: "Point the camera at any code." Screen: Scan screen with the camera preview and a sample QR code in frame.
2. Caption: "Scan from your gallery too." Screen: a sample image picked with the photo picker, with the decoded result shown.
3. Caption: "See the domain before you open a link." Screen: link result with the domain shown prominently and a warning about http.
4. Caption: "Add a Wi-Fi network or copy the password." Screen: Wi-Fi result with the actions for adding the network and copying the password.
5. Caption: "Create your own QR codes." Screen: Create screen with a sample QR code and color options.
6. Caption: "Your history stays on your device." Screen: History list with favourites, search, and the export option visible.

Style rules:
- Caption text: dark text on a light surface (#EEF2FA) or white text on indigo (#2B3A67). Minimum 48 px font on the 1080 px wide canvas.
- Use the same caption position and device frame on all screenshots.
- Use sample codes and generic content only. Use fake Wi-Fi names, passwords and contacts, such as "Example Network" and "Jane Sample". Never show real personal data, real Wi-Fi passwords, or real contact details.
- Do not show ads in screenshots.
- Do not show any third-party app names, logos, product brands, or competitor comparisons.

## Accessibility notes for all assets

- Text contrast must meet WCAG AA (4.5:1 for body text, 3:1 for large text).
- Do not rely on color alone to communicate state. For example, the link warning must use an icon and words, not only color.
