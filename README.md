# SaWLim

Native Android PDF reader, manager, editor, and document toolkit built with Kotlin, Jetpack Compose, Material 3, Room, DataStore, and PDFBox-Android.

## Build Steps
- JDK 17+
- Android Studio (latest stable)
- Assemble debug APK: `gradle assembleDebug`
- Run unit & Robolectric tests: `gradle :app:testDebugUnitTest`

## Minimum Requirements
- Android 7.0 (API 24) and above (tested against Android 8.0+ / SDK 36).

## Resolved Decisions (Section 2)
| # | Topic | Decision |
|---|---|---|
| D1 | Device size | Pixel 8 is 412 × 915 dp. |
| D2 | Bottom navigation | Five tabs on every main screen: Home, Files, Tools, Bookmarks, Settings. |
| D3 | Splash title | Splash shows "PDF Reader". App launcher label and About screen show "SaWLim". |
| D4 | Greeting name | "Hello, Salim" reads from DataStore key `user_name` (default `Salim`). Editable in Settings. |
| D5 | Sample files | Reference file names exist only in previews. Production shows real SAF files or empty states. |
| D6 | Bookmarks screen | Implemented with file-row style and bookmarks empty state. |
| D7 | Settings screen | Implemented with Profile, Browsing, Data, and About sections. |
| D8 | Premium card | Opens Premium screen showing included features and honest unavailability when billing is disabled. |
| D9 | Word, Excel, PowerPoint | Basic text/table conversion for DOCX/XLSX; PPTX prompts to share to a compatible app. |
| D10 | Cloud tiles | Drive, Dropbox, OneDrive open the system SAF document picker so installed providers appear. |
| D11 | Pixel 8 rendering | Design tokens match 412 × 915 dp layout. |

## Dot Indicator Mapping
The onboarding 3-dot indicator maps directly to each page's real position in the 3-step onboarding flow:
- Onboarding 1: `activeIndex = 0`
- Onboarding 2: `activeIndex = 1`
- All Set: `activeIndex = 2`

## Known Limits
- DOCX, XLSX, and Word or Excel to PDF are basic text and table conversions, not full-fidelity. Images, complex tables, fonts, and styles are not preserved.
- PPTX cannot be previewed in v1.
- Compression quality depends on the source. Image-heavy PDFs compress well; text-only PDFs may not get smaller.
- Native PDF signatures and OCR are not in v1.
- Cloud drives are reached through the system picker of installed providers, not through an in-app sync.
- Device file deletion is not offered; only removal from the app list.
- Premium is off unless a Play Billing product is configured (`BuildConfig.PREMIUM_ENABLED = false`).

## Third-Party Licenses
- Inter (SIL OFL 1.1)
- JetBrains Mono (SIL OFL 1.1)
- Caveat (SIL OFL 1.1)
- PDFBox-Android (Apache 2.0)
- Coil (Apache 2.0)
- AndroidX & Jetpack Compose (Apache 2.0)
- Google ML Kit Document Scanner (Google APIs Terms of Service)
