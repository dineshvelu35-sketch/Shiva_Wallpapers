# Sivam - Shiva wallpapers (சிவம்)

A small, fully offline Android app. Every wallpaper is drawn on the phone from hand-built vector shapes, so the app ships no images, needs no internet permission and stays tiny (expected APK well under 1 MB, release under 300 KB).

Package `com.superapps.sivam` · Kotlin, plain Android views, **no libraries** (no AndroidX, no Compose) · minSdk 26, target/compile 36.

## Layout (v1.1, modelled on the Thalapathy Fans wallpapers page)
One page, no bottom tabs: title and date, a Maha Shivaratri countdown sheet, today's wallpaper card with "Set now", category tabs (All, Liked, then the six styles) and a two-column grid. Tapping a tile opens the full-screen viewer with round Like, Set, Save and WhatsApp buttons; swipe for the next one.

## What it does
- **Today's wallpaper**: same picture for everyone on the same date, so a family group can share "today's". Monday (Somavaram) is always the lingam.
- **Six styles**, all drawn in code: Sivakasi calendar print, vibhuti (tripundra), Kailash at night, lingam in the sanctum, rudraksha mala, temple-cloth trishul border.
- **Shake the phone like a damaru** (or tap the drum): drum sound made in code, buzz, and a fresh composition.
- **Lock-screen peek**: tap the picture to see it with a big clock, the way the lock screen will look.
- Set on home, lock or both. Save to Pictures/Sivam. Send on WhatsApp with a line inviting them to get the app.
- **Mornings**: optional auto-change at 6 AM (time is editable) plus a notification with the day's picture. Asked once, right after the first wallpaper is set.
- Tamil and English, switchable in settings. Big rows, 19sp+ text, 56-60dp buttons.

## Files
- `Art.kt` - all the drawing (styles + motifs). Drawing units are 1000 wide.
- `MainActivity.kt` - the one main screen. `SettingsActivity.kt` - settings.
- `Daily.kt` - morning alarm, auto-change, notification, boot rescheduling.
- `Walls.kt` - set, save, share + a tiny share provider (replaces AndroidX FileProvider).
- `Damaru.kt` - shake detection, synthesised drum sound, haptics.
- `styles-preview.png` - the six styles (rendered by a Python port of `Art.kt`).

## Build
Push to GitHub: `.github/workflows/build.yml` builds a debug APK and a release AAB on every push and puts them on a "latest" release for `main`.
Locally: `./gradlew assembleDebug`.

Release signing: create `keystore.properties` in the project root (not committed):
```
storeFile=signing/sivam-upload.jks
storePassword=...
keyAlias=upload
keyPassword=...
```

## Not in v1
- Ads: left out so the app has no internet permission at all. To add later: AdMob banner only under the buttons on the main screen, never on the preview or during set/share.
- Play link in share text points to the future listing (`com.superapps.sivam`).
