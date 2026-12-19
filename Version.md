# Version & Changelog History

## Project: LongShotPDF
**Repository:** `https://github.com/junksidetm/LongShotPDF`
**Package:** `com.mrdarksidetm.longshotpdf`
**Platform / UI:** Native Android (Kotlin + Jetpack Compose, Material 3 Expressive)
**Workspace Rule:** Strict append-only history per `D:\code\GEMINI.md`

---

### [v2.0.0 - Standalone Repository, Strip-Tiled PDF Engine & 4-Step Flow] - 2026-12-20 00:55:00 IST
- **Status:** Implemented & Pushing to CI
- **Migration:** Graduated from `junksidetm/testing-ground/LongShotPDF` into dedicated repository `junksidetm/LongShotPDF`.
- **Version Bump:** `1.1.0` (`versionCode 7`) -> `2.0.0` (`versionCode 8`).
- **Key Changes:**
  - **`domain/PdfLayoutMath.kt` & `domain/PdfConverterEngine.kt`:**
    - Replaced full-image `BitmapFactory.decodeStream` (~150 MB / >32,767 px Skia break on `1080 × 34,842 px`) with bounded `2048 px` vertical strip decoding via `BitmapRegionDecoder` (plus safe fallback for unsupported codecs).
    - Fixed `14,400 pt` bottom-clipping bug: `Single Page` mode scales width proportionally when height exceeds `14,400 pt`; `Long Pages (Best Quality)` keeps full `595 pt` width across gapless `14,400 pt` continuation pages; `A4 Pages` uses strip decoding for printable `595 × 842 pt` pages.
    - Added EXIF orientation handling (`androidx.exifinterface:exifinterface:1.3.7`).
    - Replaced fake quality presets with honest `Original` (100% raw strips), `Balanced` (~85% JPEG, max 1440 px), and `Compact` (~68% JPEG, max 960 px).
    - Fixed `pageCount` read occurring after `pdfDocument.close()`.
    - Auto-cleans old temporary PDFs in `filesDir/documents` on cold start.
  - **`domain/ImageEdit.kt`:** Non-destructive per-image rotation, horizontal/vertical flip, and normalized crop rect mapped accurately into source pixels at PDF render time.
  - **UI Flow (Material 3 Expressive):**
    - `PickScreen` (clean cold-start entry with Photo Picker).
    - `ArrangeScreen` (reorder up/down, delete, quick rotate, tap any photo to edit, single `Next`).
    - `ImageEditorScreen` (draggable crop overlay, Rotate 90°, Flip L/R, Flip U/D, Reset, optional Prev/Next arrows).
    - `ExportScreen` (smart auto-selected mode badge with manual override, Document Name, explained Quality cards).
    - `DoneScreen` (animated checkmark + subtle 0.95s particle confetti burst + haptic feedback + single clean thumb-zone `Open PDF` / `Save to…` / `Share` bar + `Create Another PDF`).
  - **Unit Tests:** `PdfLayoutMathTest.kt` verifying `1080 × 34,842 px` mode recommendation, single-page proportional scaling (`446 × 14,400 pt`), and 90° inverse strip mapping.

---
### [v2.0.0 Release Verification] - 2026-12-20 00:59:00 IST
- **Status:** Completed (Published Live on GitHub Releases)
- **Release:** [`v2.0.0`](https://github.com/junksidetm/LongShotPDF/releases/tag/v2.0.0) (Release Title: `v2.0.0`)
- **Workflow Run:** [Run #50529467896](https://github.com/junksidetm/LongShotPDF/actions/runs/50529467896) (`testReleaseUnitTest` + `assembleRelease` + `zipalign` + v1/v2/v3 signing passed first try)
- **Deliverable:** `LongShotPDF-v2.0.0.apk` (`12,289,995` bytes)

---
### [v2.0.1 - Wallet-Flutter Connected Lists & Updated Vector App Logo] - 2026-12-20 01:08:00 IST
- **Status:** Implemented & Pushing to CI
- **Version Bump:** `2.0.0` (`versionCode 8`) -> `2.0.1` (`versionCode 9`).
- **Key Changes:**
  - Converted uploaded `LongShotPDF` SVG icon into pixel-faithful Android Vector Drawable (`app/src/main/res/drawable/app_logo.xml`, radial top highlight -> `#0078D4`, exact full-bleed phone/card/bracket geometry) and updated `AboutScreen.kt` logo display (`ContentScale.Crop`).
  - Added `ui/components/ExpressiveConnectedList.kt` mirroring `Wallet-Flutter`'s June-style connected list (`28dp` outer / `8dp` inner / `2dp` gap + bouncy spring corner morphing on press).
  - Updated `ExportScreen.kt` (Page Layout & Rendering Quality grouped lists with leading icon tiles), `PickScreen.kt` (feature list), and `ArrangeScreen.kt` (photo queue connected list) to use the connected list style.

---
### [v2.0.1 Release & Device Verification] - 2026-12-20 01:39:00 IST
- **Status:** Completed (Published Live & Verified on RMX3780)
- **Release:** [`v2.0.1`](https://github.com/junksidetm/LongShotPDF/releases/tag/v2.0.1) (Release Title: `v2.0.1`)
- **Workflow Run:** [Run #50530684839](https://github.com/junksidetm/LongShotPDF/actions/runs/50530684839) (`conclusion: success`)
- **Deliverable:** `LongShotPDF-v2.0.1.apk` (`12,289,995` bytes)
- **Device Verification (`95H6KNVWKV6XU8ZT`, Android 15 / RMX3780):** Installed cleanly (`versionName=2.0.1`, `versionCode=9`), cold-launched `MainActivity` (`Status: ok`), `logcat -d -b crash` clean (`0` crashes).
