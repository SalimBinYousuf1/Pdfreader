# SaWLim: Master Build Specification

Native Android PDF reader and manager. Kotlin, Jetpack Compose, Material 3 base with a fully custom theme. Matches the five reference images pixel for pixel on a Pixel 8 (412 × 915 dp), and ships as a working, production-grade app.

Give this document to an engineer or AI coding tool as the single source of truth. Where this document and an image disagree, this document wins and the decision is recorded in Section 2.

---

## 0. How to Use This Document

1. Build in the order given in Section 19 (milestones). Do not start a screen before its data and engine dependencies exist.
2. Every dimension is in dp, every text size in sp, unless stated. Do not round values.
3. Every string lives in `res/values/strings.xml`. No hard-coded user-visible text in Kotlin or XML.
4. The Definition of Done is Section 20. A feature is not complete until its acceptance checks pass on a physical device.
5. Do not add features, screens, colors, or copy not described here. Ask before inventing.

---

## 1. Non-Negotiable Rules

- Light theme only. Dark mode is out of scope. The app must ignore the system dark setting.
- No mock data in production code paths. Sample files exist only in Compose `@Preview` functions and in a `debug`-only seeding flag. Release builds show real files or the real empty state.
- No fake purchases, fake cloud sync, fake OCR, or fake conversions. Every button either does real work or shows a clear, honest message explaining the limit (Section 12.13).
- No `Thread.sleep`, no blocking I/O or PDF parsing on the main thread. Strict mode must be clean in debug builds.
- Respect system bars with `WindowInsets` everywhere. The status bar time shown in the reference (9:41) is an artifact and is never hard-coded.
- Never crash on malformed input. Every PDF, text, and file operation is wrapped and reports a typed error to the UI.
- Never write to a user's source file without an explicit save action, except Rotate, which writes only after the user confirms (Section 12.6).

---

## 2. Resolved Decisions (Where References Conflict or Are Silent)

| # | Topic | Decision |
|---|---|---|
| D1 | Device size | Pixel 8 is 412 × 915 dp. (The earlier 411 × 891 figure was incorrect.) |
| D2 | Bottom navigation | Five tabs on every main screen: Home, Files, Tools, Bookmarks, Settings. Reference 1 shows four tabs; the app keeps five so navigation is consistent. This is the single intentional deviation from reference 1. |
| D3 | Splash title | Splash shows "PDF Reader" exactly as reference 2. The app's launcher label and About screen show "SaWLim". |
| D4 | Greeting name | "Hello, Salim" reads the name from DataStore key `user_name`. Default value: `Salim`. Editable in Settings. |
| D5 | Sample files | Reference file names (Physics Notes.pdf, etc.) are used only in previews and in a debug seed. Production shows the user's real files. |
| D6 | Bookmarks screen | Not shown in any reference. Specified in Section 8.14 using the file-row style and the bookmarks empty state. |
| D7 | Settings screen | Not shown in any reference. Specified in Section 8.15 using the same card and list style. |
| D8 | Premium card | Shown exactly as reference 5. Tapping opens the Premium screen (Section 8.16). No purchase is faked. |
| D9 | Word, Excel, PowerPoint | Native conversion is limited. Section 12.11 defines what is real and what is labeled as limited. |
| D10 | Cloud tiles | Drive, Dropbox, OneDrive open the system document picker so the user's installed providers appear. No vendor SDK keys are needed. |
| D11 | Pixel 8 rendering | All tokens below are final. Compare with the references at 412 × 915 dp, 2.625 density (1080 × 2400 px). |

---

## 3. Technology Stack

Pin exact versions in `gradle/libs.versions.toml`. Use the latest stable release available at build time, and record the versions used in the README. Do not use alpha or beta libraries in release.

| Area | Choice |
|---|---|
| Language | Kotlin only, JVM target 17 |
| UI | Jetpack Compose with the Compose BOM, Material 3 components, custom theme |
| Architecture | MVVM. One ViewModel per screen. Single immutable UI state exposed as `StateFlow`. Events go up as sealed classes. |
| DI | Hilt |
| Navigation | Navigation Compose with type-safe routes (`kotlinx.serialization` route objects) |
| Persistence | Room for files, bookmarks, annotation metadata. DataStore (Preferences) for onboarding flag, user name, sort setting, grid/list mode |
| PDF read | `android.graphics.pdf.PdfRenderer` |
| PDF write and edit | PDFBox-Android (`com.tom-roush:pdfbox-android`) |
| Image loading | Coil for thumbnails |
| Concurrency | Coroutines and Flow, `Dispatchers.IO` for file and PDF work |
| Min SDK | 26 |
| Target and compile SDK | 35 |
| File access | Storage Access Framework only: `ACTION_OPEN_DOCUMENT`, `ACTION_CREATE_DOCUMENT`, `ACTION_OPEN_DOCUMENT_TREE`. No broad storage permission. |
| Sharing | `FileProvider` and `Intent.ACTION_SEND` |
| Testing | JUnit 5, MockK, Turbine, Robolectric where needed, Compose UI tests, Macrobenchmark for scroll |
| Static analysis | Detekt and ktlint in CI |

---

## 4. Gradle and Manifest

### 4.1 Module setup
- Single `app` module. Feature packages are internal structure, not Gradle modules.
- `minifyEnabled true` and `shrinkResources true` for `release`, with R8 rules for PDFBox-Android and Hilt.
- `buildConfigField` for `PREMIUM_ENABLED` (default `false`).
- Signing config read from environment variables or `keystore.properties` excluded from git.

### 4.2 AndroidManifest essentials
- `android:label="SaWLim"`, `android:supportsRtl="true"`.
- Single `MainActivity` with `android:configChanges` not set, so the system recreates the activity and state survives via `SavedStateHandle`.
- `android:windowSoftInputMode="adjustResize"`.
- `FileProvider` with `android:exported="false"` and `grantUriPermissions="true"`, paths limited to `cache/shared/` and `files/exports/`.
- No `READ_EXTERNAL_STORAGE`, `WRITE_EXTERNAL_STORAGE`, or `MANAGE_EXTERNAL_STORAGE` permissions.
- `<uses-permission android:name="android.permission.POST_NOTIFICATIONS" />` is not needed in v1.
- `largeHeap` is not set.

### 4.3 Permissions model
- Opening, saving, and picking files uses SAF. No runtime permission is requested for these.
- The "Allow File Access" screen (Section 8.4) explains and triggers the SAF picker for the first file. Its "Allow Access" button launches `ACTION_OPEN_DOCUMENT_TREE` optional granting of a folder, and continues to the next screen whether or not the user picks a folder. The app works without it.
- "Not Now" continues without any permission request.

---

## 5. Package Structure

```
com.sawlim.app
├── SaWLimApp.kt                  // @HiltAndroidApp
├── MainActivity.kt               // setContent { SaWLimRoot() }
├── ui/
│   ├── theme/                    // Color.kt, Type.kt, Shape.kt, Theme.kt, Dimens.kt
│   └── components/               // GradientButton, PdfIconTile, FileRow, ToolTile,
│                                 // FilterChip, SearchBar, CircleIconButton, AppBottomNav,
│                                 // ColorDotPicker, StickyNote, PageCounterPill,
│                                 // SegmentedControl, AuroraBackground, OnboardingDots,
│                                 // EmptyState, SectionHeader, BottomToolbar, KebabMenu,
│                                 // ConfirmDialog, ProgressOverlay
├── navigation/                   // AppNavHost.kt, Routes.kt
├── feature/
│   ├── splash/
│   ├── onboarding/               // Onboarding1, Onboarding2, AllowAccess, AllSet
│   ├── home/
│   ├── files/                    // AllDocuments list and grid
│   ├── viewer/                   // PDF reading mode
│   ├── edit/                     // Edit PDF
│   ├── annotate/                 // Annotations
│   ├── text/                     // Text & Documents, Text viewer
│   ├── tools/                    // PDF Tools grid and each tool flow
│   ├── more/                     // More Files & Tools
│   ├── bookmarks/
│   ├── settings/
│   └── premium/
├── data/
│   ├── local/                    // Room: AppDatabase, DAOs, entities
│   ├── prefs/                    // DataStore: AppPreferences
│   ├── repository/               // FileRepository, BookmarkRepository, AnnotationRepository
│   └── saf/                      // UriResolver, DocumentMetadataReader
├── domain/
│   ├── model/                    // PdfDocumentInfo, FileItem, Bookmark, Annotation, ToolResult
│   ├── usecase/                  // MergePdfs, SplitPdf, CompressPdf, ProtectPdf, UnlockPdf,
│   │                             // RotatePdf, PdfToImages, ImagesToPdf, SavePdfAnnotations,
│   │                             // ConvertDocxToPdf, ConvertTextToPdf
│   └── error/                    // AppError sealed class
├── pdf/                          // PdfRenderEngine, PageBitmapCache, PdfWriter, PdfPasswordStore
└── di/                           // AppModule, DatabaseModule, PrefsModule, DispatcherModule
```

---

## 6. Design Tokens (Theme.kt)

### 6.1 Colors

| Token | Hex | Use |
|---|---|---|
| `Background` | #F6F6FA | Screen background |
| `Surface` | #FFFFFF | Cards, bars, tiles |
| `ShadowAmbient` | #1A000000 | Card shadow color |
| `GradientStart` | #FF8A4C | Primary gradient left |
| `GradientEnd` | #E8193C | Primary gradient right |
| `PdfRed` | #E5322D | PDF icon body |
| `PdfRedDark` | #C41E22 | PDF icon bottom edge |
| `TextPrimary` | #111118 | Titles, body emphasis |
| `TextSecondary` | #6B6B7A | Subtitles, metadata, body |
| `TextTertiary` | #9A9AA8 | Placeholders, hints |
| `Divider` | #E6E6EE | Hairlines, inactive strokes, nav top border |
| `SearchFill` | #EEEEF3 | Search bar, inactive chips, segmented track |
| `PermissionFill` | #EFEFF4 | Permission card |
| `Star` | #FFB800 | Favorite active |
| `StarOutline` | #B8B8C4 | Favorite inactive |
| `Ink` | #FF3B30 | Annotation red |
| `InkOrange` | #FF7A2F | Annotation orange (selected ring: 2dp coral) |
| `InkYellow` | #FFC93C | Annotation yellow |
| `InkBlue` | #3A8DFF | Annotation blue |
| `InkBlack` | #111118 | Annotation black |
| `StickyYellow` | #FFE27A | Sticky note |
| `SelectionBlue` | #3B82F6 | Edit bounding box |
| `MergeBlue` | #3D7BFF | Merge tool |
| `CompressViolet` | #7C5CFF | Compress, Unlock, Other files |
| `RotateGreen` | #2EC27E | Rotate, Image to PDF |
| `ProtectOrange` | #FF7A2F | Protect |
| `ImageBlue` | #3D8BFF | PDF to Image, TXT |
| `SplitSlate` | #8E8EA0 | Split |
| `DocxBlue` | #2B6CF0 | DOCX |
| `XlsxGreen` | #1FA463 | XLSX, checkmarks |
| `PptxOrange` | #FF6A2B | PPTX |
| `SuccessCoral` | #FF4A3D | Check badge |
| `PageMuted` | #5A5A66 at 80% | Page counter pill |
| `AuroraPink` | #FFD9D0 | Aurora wash (top) |
| `AuroraCoral` | #FFB59C | Aurora wash accent |
| `Scrim` | #000000 at 40% | Dialog scrim |

### 6.2 Gradient
`Brush.horizontalGradient(listOf(GradientStart, GradientEnd))` for all primary gradient surfaces. For the wave decorations use `Brush.linearGradient` from `GradientStart` at 0% to `GradientEnd` at 100%, angled 30°, with the lighter stop at 40% alpha for the soft layers.

### 6.3 Typography
Font family: Inter, bundled as `res/font/inter_regular.ttf`, `inter_medium.ttf`, `inter_semibold.ttf`, `inter_bold.ttf` (SIL OFL license file included). Mono: JetBrains Mono `jetbrains_mono_regular.ttf` (OFL).

| Token | Size / line height | Weight | Color |
|---|---|---|---|
| `HeroTitle` | 34sp / 40sp | Bold 700 | TextPrimary |
| `LargeTitle` | 32sp / 38sp | Bold 700 | TextPrimary |
| `SectionTitle` | 20sp / 26sp | SemiBold 600 | TextPrimary |
| `TopBarTitle` | 18sp / 24sp | SemiBold 600 | TextPrimary |
| `PromoTitle` | 17sp / 22sp | SemiBold 600 | TextPrimary |
| `CardTitle` | 16sp / 22sp | SemiBold 600 | TextPrimary |
| `ToolTitle` | 16sp / 22sp | SemiBold 600 | TextPrimary |
| `Body` | 16sp / 24sp | Regular 400 | TextSecondary |
| `Subtitle` | 16sp / 22sp | Regular 400 | TextSecondary |
| `ButtonLabel` | 16sp / 20sp | Medium 500 | White |
| `ChipLabel` | 14sp / 20sp | Medium 500 | Chip-dependent |
| `PermissionTitle` | 14sp / 20sp | SemiBold 600 | TextPrimary |
| `Caption` | 13sp / 18sp | Regular 400 | TextSecondary |
| `Link` | 15sp / 20sp | Regular 400, underlined | TextPrimary |
| `ActionLink` | 15sp / 20sp | SemiBold 600 | Crimson (GradientEnd) |
| `NavLabel` | 11sp / 14sp | Medium 500 | Active: GradientEnd, Inactive: TextSecondary |
| `ToolbarLabel` | 12sp / 16sp | Regular 400 | TextPrimary |
| `PillCounter` | 13sp / 18sp | Medium 500 | White |
| `MonoBody` | 16sp / 24sp | Regular, JetBrains Mono | TextPrimary |
| `SplashSubtitle` | 15sp / 20sp | Regular 400 | TextSecondary |

Use `TextStyle` with `includeFontPadding = false`. Text must scale with the system font setting (Section 15).

### 6.4 Shapes and Spacing

| Token | Value |
|---|---|
| Screen horizontal padding | 20dp |
| Card radius | 20dp |
| Tool tile radius | 20dp |
| Type-list card radius | 20dp |
| Small tile radius (More tiles, annotation dots container) | 16dp |
| Search bar radius | 16dp, height 56dp |
| Sticky note radius | 12dp |
| Bottom sheet radius | 24dp top corners |
| Chip and button radius | 50% (pill) |
| Page canvas radius | 8dp |
| Gap between list cards | 12dp |
| Gap between tool tiles | 12dp |
| Primary button height | 56dp |
| Edit "Done" button height | 40dp |
| Filter chip height | 36dp |
| Circular icon button | 44dp, white, shadow |
| Top bar height | 56dp |
| Bottom nav content height | 72dp, plus system nav inset |
| FAB | 56dp |
| Tool icon | 40dp |
| File icon in list rows | 44dp |
| File icon in home card | 56dp |
| Type-list icon | 28dp |
| Color dot | 24dp |
| Palette pill | 56dp height |
| Hero illustration area | 300dp tall on onboarding and permission screens |

### 6.5 Elevation and Shadow
- Standard card: 2dp elevation equivalent. In Compose use `Modifier.shadow(elevation = 6.dp, shape, ambientColor = ShadowAmbient, spotColor = ShadowAmbient)` to match blur 12dp, y-offset 4dp.
- FAB and gradient buttons: coral shadow, `spotColor = Color(0x40FF4A3D)`, elevation 10dp.
- Page canvas: elevation 4dp, same ambient shadow.
- Floating palette and floating toolbar: elevation 8dp.

### 6.6 Theme Setup
- `SaWLimTheme` wraps `MaterialTheme` with custom `colorScheme` built from the tokens above, `typography` from 6.3, and `shapes` from 6.4.
- Set `isAppearanceLightStatusBars = true` and `isAppearanceLightNavigationBars = true` through `WindowInsetsControllerCompat`.
- Status bar and navigation bar colors are transparent (edge-to-edge).
- `Dark` theme is disabled. `isSystemInDarkTheme()` is ignored.

---

## 7. Shared Components

Implement each as a stateless composable with explicit parameters. Previews for each are required.

### 7.1 `GradientButton(text, onClick, modifier, icon, enabled)`
- Height 56dp, pill shape, gradient fill (`GradientStart` to `GradientEnd`), white `ButtonLabel`.
- Optional leading icon 20dp, or trailing arrow "→" 20dp for Next and Let's Go.
- Press effect: scale to 0.97 over 120ms, then back over 120ms. Use `animateFloatAsState` with `interactionSource`.
- Disabled: 40% alpha.
- Minimum touch target: the full 56dp height.

### 7.2 `PdfIconTile(size: Dp, variant: PdfVariant)`
- Red PDF document glyph: page shape with a folded top-right corner, fill `PdfRed`, bottom edge stripe `PdfRedDark`, white "PDF" label bold. Size 44dp (rows) or 56dp (home card).
- Variants: `Pdf`, `Docx`, `Txt`, `Xlsx`, `Pptx`, `Other`. Each variant uses its document color from 6.1.
- Provide as a vector drawable, `res/drawable/ic_file_pdf.xml`, plus Compose-drawn variant for color changes.

### 7.3 `FileRow(file: FileItem, onOpen, onToggleFavorite, onMenu)`
- White card, 20dp radius, height 72dp minimum (may grow with font scale).
- Layout: 16dp start padding. PdfIconTile 44dp. 12dp gap. Column: name (CardTitle, single line, ellipsis) and metadata (Caption, "size • date"). Trailing: favorite star button (44dp touch target, icon 22dp), kebab button (44dp touch target).
- Star filled `Star` when favorite, outline `StarOutline` when not.
- Row ripple clipped to 20dp radius.

### 7.4 `ToolTile(title, subtitle, icon, accent, onClick)`
- White card, 20dp radius, 150dp × 150dp in the 2-column grid, content centered.
- Icon 40dp in accent color. Title ToolTitle. Subtitle Caption.
- Press scale 0.97.

### 7.5 `FilterChip(label, selected, onClick)`
- Height 36dp, horizontal padding 16dp, pill.
- Selected: gradient fill, white ChipLabel text. Animated gradient cross-fade 200ms.
- Unselected: `SearchFill` fill, TextPrimary ChipLabel text.

### 7.6 `SearchBar(query, onQueryChange, placeholder)`
- Height 56dp, radius 16dp, fill `SearchFill`, no border.
- Leading magnifier icon 22dp in TextSecondary. Placeholder TextTertiary, Body size 16sp.
- Trailing clear button appears when query is non-empty.
- Live filter with 200ms debounce handled in the ViewModel, not the composable.

### 7.7 `CircleIconButton(icon, contentDescription, onClick, modifier, size = 44.dp)`
- 44dp circle, white fill, soft shadow (6.5), icon 22dp in TextPrimary.
- Touch target 48dp minimum: the circle plus invisible padding to 48dp.

### 7.8 `AppBottomNav(selectedRoute, onSelect)`
- Content height 72dp, white fill, top hairline `Divider` 1dp.
- Five items equally spaced: Home, Files, Tools, Bookmarks, Settings.
- Icons 24dp, outlined rounded, 1.5dp stroke. Labels NavLabel.
- Active: icon and label `GradientEnd`. A 3dp rounded underline indicator, width 24dp, in gradient, sits 4dp below the label. It slides between tabs over 250ms with ease-out (`FastOutSlowInEasing`).
- Respect `navigationBars` inset below the 72dp content.
- Rule: the nav is hidden inside the PDF viewer, edit, annotate, onboarding, splash, and tool flows. It shows only on Home, Files, Tools, Bookmarks, Settings, and More Files & Tools.

### 7.9 `ColorDotPicker(colors, selected, onSelect, onPen)`
- Floating white pill, 56dp high, 16dp horizontal padding, elevation 8dp.
- Five 24dp dots evenly spaced: Ink, InkOrange (selected: 2dp `SuccessCoral`-tinted ring at 4dp outset), InkYellow, InkBlue, InkBlack.
- Pen icon 22dp at the end, which toggles the ink tool.

### 7.10 `StickyNote(text, rotation = 3f)`
- Background `StickyYellow`, radius 12dp, padding 12dp, rotated 3° clockwise.
- Text uses a handwritten-style font (`res/font/caveat_regular.ttf`, OFL), 20sp, TextPrimary. Underline stroke is a red hand-drawn path under the text.
- Position: top-right of the page canvas, 16dp from the top and right edge of the page.

### 7.11 `PageCounterPill(current, total)`
- Background `PageMuted`, pill, padding 12dp horizontal and 4dp vertical, height 28dp.
- Text "{current} / {total}" PillCounter.
- Centered over the bottom edge of the page canvas, overlapping by 12dp.

### 7.12 `SegmentedControl(options, selected, onSelect)`
- Full width, height 48dp, pill, track `SearchFill`, padding 4dp.
- Selected segment: gradient pill, white text. Unselected: TextSecondary text.
- Cross-fade 200ms.

### 7.13 `OnboardingDots(count, activeIndex)`
- Dots 6dp diameter, 8dp spacing, color `Divider`.
- Active dot: 16dp × 6dp pill in `GradientEnd`.
- Driven by the screen's page index, not a hard-coded value.

### 7.14 `AuroraBackground(modifier)`
- Soft pink-coral wash sitting behind headers on Home, Files, Tools, Splash.
- Implemented with a `Canvas` drawing blurred radial gradients from `AuroraPink` and `AuroraCoral` at low alpha (0.45 to 0.0). Blur uses `RenderEffect` on API 31+, and a pre-rendered radial gradient fallback on API 26 to 30.

### 7.15 `KebabMenu(expanded, items, onDismiss)`
- Anchored dropdown with white surface, 16dp radius, elevation 8dp.
- Items are `DropdownMenuItem` with 16sp Body text and 20dp leading icon.

### 7.16 `EmptyState(illustration, title, body, action?)`
- Illustration 180dp, drawn as a vector in the glossy style (Section 8.17).
- Title SectionTitle centered, body Body centered, optional GradientButton.

### 7.17 `ProgressOverlay(progress: Float?, label)`
- Full-screen scrim `Scrim`. Centered white card with radius 20dp, determinate `CircularProgressIndicator` in gradient color when progress is known, indeterminate otherwise.
- Cancel button text button.

### 7.18 `ConfirmDialog(title, body, confirmText, dismissText, onConfirm, onDismiss)`
- Material 3 AlertDialog restyled: 20dp radius, white surface, gradient confirm text.

---

## 8. Screens

Each screen lists: purpose, layout top to bottom, exact values, states, and behavior. The reference number is in brackets.

### 8.1 Splash [Reference 2, left]

- Background `Background`. Aurora at top-left, pink-coral.
- Hero: Acrobat-style red "A" document icon, 150dp. A red rounded square (radius 28dp) with a white looping curve, layered on two translucent gray-lavender cards offset behind it (cards at 8% and 16% white with lavender tint, offset −10dp and +10dp), with a soft pink glow radius 60dp.
- Hero is centered horizontally, vertically at 40% of screen height.
- Title "PDF Reader" HeroTitle, centered, 24dp below hero.
- Subtitle "Read • Manage • More" SplashSubtitle, centered, 8dp below title. Bullet separators are "•" with 8dp spacing.
- Bottom corners: sweeping wave gradient from `GradientStart` to `GradientEnd` at 20% alpha at bottom-left and bottom-right, height 35% of screen. Drawn as a Canvas path.
- Home indicator is provided by the system.
- Behavior: fade-in of the hero over 400ms. Auto-advance after 1800ms total. Destination: Onboarding 1 if `onboarding_done` is false, else Home. Splash has no back action and is removed from the back stack.
- If the user taps anywhere during splash, advance immediately.

### 8.2 Onboarding 1 [Reference 2, middle]

- Top-right "Skip" Link text, underlined, 15sp, TextPrimary, 20dp from top-right corner, 16dp below status bar. Tapping jumps to Allow File Access.
- Hero area 300dp tall, centered:
  - Soft pink blob behind, 260dp, `AuroraPink` at 60%.
  - White PDF page, 170dp × 220dp, radius 12dp, tilted −8°, elevation 6dp. Top-left red "PDF" badge, 56dp × 24dp, `PdfRed`, radius 6dp, white bold 12sp text, offset 14dp from top-left of page, tilted −8°.
  - Gray placeholder lines: 5 rounded bars, 6dp tall, `Divider` color, spanning 70% of page width, 16dp spacing.
  - Small image-placeholder icon at lower-right: 40dp square, `Divider` tint, with a mountain-and-sun glyph.
  - Glossy pink orbit ring: elliptical stroke 3dp, `AuroraCoral` with a white highlight, passing through the page, tilted −12°.
- Title "Read" newline "Any PDF", HeroTitle, left-aligned, 24dp below hero, 20dp horizontal padding.
- Body "Open and read your PDFs with smooth performance." Body, left-aligned, 12dp below title.
- Page indicator: `OnboardingDots(count = 3, activeIndex = 0)`, centered, 24dp below body. Note: the reference shows the first dot active on this screen. Use index 0.
- Bottom: `GradientButton("Next", trailing arrow)`, full width minus 20dp padding, 32dp above the system nav inset.
- Behavior: Next moves to Onboarding 2 with a horizontal slide and spring (stiffness MediumLow). Swipe left also advances.

### 8.3 Onboarding 2 [Reference 2, right]

- Same chrome: Skip link top-right, dots, button.
- Hero: red folder with a white star, 180dp, with three stacked translucent sheets behind it (white at 60%, lavender at 40%, white at 30%) offset 8dp each. Orbit ring same as 8.2.
- Title "Organize" newline "Your PDFs", HeroTitle.
- Body "Manage, bookmark and access your files easily."
- Dots: `activeIndex = 2`. Note: the reference shows the third dot active on the third screen. This screen uses index 1 for the second onboarding page. The dot strip is three dots, so index 1 is the middle dot. Reference 2 shows the third dot active on this screen. Follow the reference: this screen uses `activeIndex = 2`, and Onboarding 1 uses `activeIndex = 0`. The dot position always matches the page's place in the flow, set by a `pageIndex` constant that maps Onboarding 1 to 0, Onboarding 2 to 1, All Set to 2, and the reference's image shows the active dot at the page position shown.
- Button: `GradientButton("Get Started")`, no arrow. Tapping goes to Allow File Access.

Implementation note on dots: the reference frames are inconsistent (screen 2 of the onboarding series shows the middle dot active; screen 3 shows the last dot active). Implement dot activity from the page's real index: Onboarding 1 = index 0, Onboarding 2 = index 1, Allow File Access and All Set are part of the same three-dot strip, with All Set = index 2. Document this in the README.

### 8.4 Allow File Access [Reference 3, left]

- Skip link top-right, Link style, 20dp from right.
- Hero, 280dp tall: stacked translucent cards with a red-orange folder holding a white padlock (padlock 56dp, white, with keyhole in `PdfRed`). Orbit ring. Soft pink halo radius 140dp.
- Title "Allow File" newline "Access", HeroTitle, left-aligned, 24dp below hero.
- Body "Let us access your files to read and manage PDFs easily." Body, 12dp below title.
- Permission card: `PermissionFill` background, radius 16dp, height 64dp, 16dp padding. Left: folder outline icon 24dp, TextSecondary. Column: "Access to Files" PermissionTitle, "Read PDFs from your device" Caption. Card spans full width minus 20dp padding, 24dp below body.
- `GradientButton("Allow Access")`, 32dp below the card.
- "Not Now" text button, centered, 15sp Medium, TextSecondary, 16dp below the primary button.
- Behavior:
  - "Allow Access" launches `ACTION_OPEN_DOCUMENT_TREE` with the default folder. If the user grants a tree, persist it with `takePersistableUriPermission` and save it as the default browse root. If the user cancels, continue anyway.
  - "Not Now" continues without a request.
  - Both continue to All Set.
  - Skip also continues to All Set.

### 8.5 All Set [Reference 3, right]

- Top-right "Get Started" link, underlined, 15sp, `GradientEnd` text color. Tapping sets `onboarding_done = true` and opens Home.
- Hero, 300dp tall: tilted white PDF page (180dp × 230dp, −8°, same as 8.2 but with a larger tilt of −6°), red "PDF" badge, gray lines, glossy coral check badge 64dp, `SuccessCoral`, white check glyph 28dp, overlapping the bottom-right corner of the page by 16dp. Orbit ring. Pink halo.
- Title "All Set!" HeroTitle, left-aligned.
- Body "Start reading, managing and exploring your PDFs."
- Dots: `OnboardingDots` with the third dot active (index 2).
- `GradientButton("Let's Go", trailing arrow)`. Sets `onboarding_done = true` and navigates to Home, clearing the onboarding back stack.

### 8.6 Home [Reference 3, middle]

- Background `Background` with `AuroraBackground` behind the top 320dp.
- Top row (height 56dp, 20dp horizontal padding, aligned center):
  - Left: 44dp rounded square tile (radius 12dp), fill light coral tint `#FFE4DA`, containing the red PDF app icon 28dp.
  - Right: two `CircleIconButton`s, search and more (kebab). 12dp gap.
- Greeting block, 20dp horizontal padding, 16dp below top row:
  - "Hello, {name}" LargeTitle (name from `user_name`).
  - "Your PDF journey starts here" Subtitle, 4dp below.
- Promo banner, 24dp below subtitle, full width minus 20dp padding, height 110dp, radius 20dp:
  - Background: horizontal gradient from `#FFF1EB` to `#FFD9D0`.
  - Swooping darker wave on the right: Canvas path filled with `GradientStart` to `GradientEnd` at 85% alpha, occupying the right 45%.
  - Left column, 20dp padding: "Read. Manage. More." PromoTitle, then "A powerful PDF reader" newline "in your pocket." Caption at 14sp (use `Subtitle` at 14sp).
  - Right: 48dp white circle with arrow "→" 22dp in TextPrimary, centered 20dp from the right edge.
  - Tap anywhere on banner navigates to Tools.
- Section header row, 28dp below banner: "Recent Files" SectionTitle left, "See all →" ActionLink right with 4dp arrow icon. "See all" opens Files.
- Recent files list, 12dp below header, three rows:
  - Each row is `FileRow` with 80dp height, 12dp gap.
  - Home rows show a 56dp PDF icon instead of 44dp, per reference.
  - Shows the three most recently opened files (by `lastOpened`), or most recently modified if none opened. If fewer than three exist, show what exists. If zero, show the Home empty state (8.6.1).
  - Tap opens the viewer. Kebab opens the file menu (Section 12.2).
- Bottom nav: Home selected.

#### 8.6.1 Home Empty State
- When the user has no files at all, replace the recent list with `EmptyState` (no-files illustration, title "No PDFs yet", body "Open a PDF from your device to get started.", GradientButton "Open File"). Button opens SAF.

### 8.7 Files: All Documents [Reference 1, left]

- Top area, 20dp horizontal padding, 16dp top:
  - Row: left column with "All Documents" LargeTitle and "Your PDF collection" Subtitle 4dp below. Right: grid-toggle `CircleIconButton` 44dp, icon shows grid when in list mode and list when in grid mode.
- Search bar, 20dp below subtitle, `SearchBar` placeholder "Search files...".
- Filter chips, 16dp below search, horizontal scroll, 8dp gap: "All", "Recent", "Favorites", "Large Files". "All" selected by default.
- File list, 16dp below chips, LazyColumn, 12dp gap between rows, rows as `FileRow` with 72dp height.
- Grid mode: 2-column LazyVerticalGrid, each cell 12dp gap, card with the 56dp PDF icon centered, name below in CardTitle centered (2 lines max), metadata Caption.
- FAB: 56dp circle, gradient, white "+" 24dp, bottom-right 20dp from edges, 16dp above the bottom nav. Shows a bottom sheet with three actions: "Import from device" (SAF open), "Scan document" (see 12.12), "Create new PDF" (blank one-page PDF saved to app storage, see 12.12).
- Bottom nav: Files selected.
- Sort: a sort control lives in Settings (Section 8.15). The default is Recent first.

#### 8.7.1 Files Empty States
- No files at all: `EmptyState` (no-files illustration, "No PDFs yet", "Tap + to import a PDF from your device.").
- Search with no results: `EmptyState` (search-empty illustration, "No results", "Nothing matches "{query}"." with no action).
- Favorites chip with none: "No favorites yet" with body "Tap the star on a file to add it here."
- Large Files chip with none: "No large files" with body "Files over 5 MB appear here."
- Recent chip with none: "Nothing opened recently" with body "Files you open in the last 7 days appear here."

### 8.8 PDF Viewer [Reference 1, middle; Reference 4, left]

- Top bar, height 56dp, 20dp horizontal padding:
  - Left: back `CircleIconButton`.
  - Center: file name CardTitle, single line, ellipsis. Below it, Caption "{size} • {pages} Pages" once page count is known, otherwise "{size}" only.
  - Right: bookmark `CircleIconButton` (filled icon when page is bookmarked), more `CircleIconButton`.
  - The bar is not a solid surface: it sits on `Background`.
- Page canvas: 20dp horizontal margins, 12dp top gap below top bar, fills to 12dp above the bottom toolbar. White page with radius 8dp and elevation 4dp.
- Rendering: `PdfRenderer` renders each visible page at device density. Use `PageBitmapCache` (LRU, sized at 1/8 of `maxMemory`). Visible page plus one page of buffer on each side.
- Gestures:
  - Vertical swipe pages continuously in a `LazyColumn` of pages (default).
  - Pinch zoom 1x to 4x around the focal point.
  - Double tap toggles between fit-width (1x) and 2x zoom centered on the tap.
  - Fit button resets to fit-width.
- Page counter: `PageCounterPill` centered over the bottom edge of the current page. Updates while scrolling.
- Bottom toolbar: floating white card, 72dp tall, 20dp horizontal margin, radius 20dp, elevation 8dp, 16dp above the navigation inset. Five items equal width, each icon 24dp over ToolbarLabel:
  - Rotate: icon rotates page view 90° clockwise. Persistence per 12.6.
  - Zoom: toggles zoom-controls mode (shows + and − buttons over the page) with a 2-second auto-hide.
  - Fit: resets zoom.
  - Share: system share sheet (12.5).
  - More: bottom sheet with Rename, Add to favorites, Add bookmark, Edit PDF, Annotate, File info.
- Viewer mode switch: the More sheet's Edit PDF opens Edit mode (8.9); Annotate opens Annotations (8.10).
- Modes: reading mode is the default.
- States:
  - Loading: centered 32dp gradient spinner over `Background`.
  - Encrypted: password prompt (12.9).
  - Corrupted: error state (13.2).
- Bookmark button: toggles a bookmark on the current page, persisted in Room, with a 200ms icon cross-fade and a brief Snackbar "Bookmark added" or "Bookmark removed".

### 8.9 Edit PDF [Reference 4, middle]

- Top bar height 56dp: back `CircleIconButton` left, title "Edit PDF" TopBarTitle centered, right: gradient "Done" pill, height 40dp, horizontal padding 20dp, ButtonLabel size 14sp Medium, white.
- Page preview card: white, radius 20dp, 24dp outer margin, page content inset 16dp inside.
- Selection: a 2dp `SelectionBlue` bounding box with eight 10dp white circles with 2dp `SelectionBlue` strokes. Handles at four corners and four edge midpoints. Drag handles to resize. Drag inside the box to move.
- Segmented control, 16dp below the card, 20dp horizontal margin: "Edit" (selected), "Annotate", "Sign".
- Tool grid, 4 columns by 2 rows, 12dp gap, tile height 84dp, radius 16dp, white:
  - Row 1: Text (T), Highlight (highlighter with yellow tip), Underline (U), Strike (S with strike line).
  - Row 2: Draw (squiggle), Shapes (square), Image (picture), Note (speech bubble).
  - Icon 22dp, label ToolbarLabel 12sp, 8dp below icon.
- Behavior:
  - Text: tap on the page to add a text box with a default 14sp font, editable inline.
  - Highlight, Underline, Strike: apply to a selected text region found by the text layer (12.4). If no text layer exists, show message "This PDF has no selectable text."
  - Draw: freehand ink (same as annotations).
  - Shapes: rectangle, ellipse, line, chosen from a small sheet.
  - Image: SAF image picker, placed at the center, scalable with the handles.
  - Note: a sticky note at the tap point.
  - All edits are staged as objects in memory. Done writes them to the PDF with PDFBox (12.4) and then returns to the viewer.
- Undo and redo stack, unlimited within the session.
- Done with no changes returns immediately without writing.
- If Done fails, keep the screen open with an error Snackbar and do not lose staged edits.

### 8.10 Annotations [Reference 4, right]

- Top bar height 56dp: back `CircleIconButton` left, title "Annotations" TopBarTitle centered, right: kebab `CircleIconButton`.
- Palette: `ColorDotPicker` floating 12dp below the top bar, 20dp horizontal margin, selected color InkOrange by default.
- Canvas: the page at full width minus 20dp margins, with:
  - A `StickyNote` "Important!" top-right, rotated 3°, handwritten font, with a red underline path.
  - Freehand ink in `Ink` red showing a curved arrow pointing toward "Newton's Laws" and an ellipse around the text. These are sample strokes shown only in previews. In production, the user draws their own.
- Tools: pen (freehand ink), highlighter (semi-transparent yellow 40%), underline, strikethrough, rectangle, text box, sticky note. Tool choice is in the kebab sheet and the pen icon.
- Undo, Redo, Clear, Save bottom bar: a 72dp white bar with top hairline, four equal items, icon 24dp, ToolbarLabel label.
  - Undo and Redo are disabled when their stack is empty.
  - Clear asks for confirmation (ConfirmDialog) and clears only unsaved annotations.
  - Save writes annotations into the PDF (12.4) and stores metadata in Room. After success, show Snackbar "Saved" and stay on the screen.
- Gesture rules: single-finger draws ink, two-finger pans and zooms, long-press on an annotation selects it.

### 8.11 Text & Documents [Reference 5, left]

- Top bar: back `CircleIconButton` left, title "Text & Documents" TopBarTitle centered, right: kebab `CircleIconButton`.
- Hero, 240dp tall: three layered 3D-style documents. A blue "W" Word tile (DocxBlue), a white document, a blue "T" text tile (ImageBlue). Glossy pink orbit ring. Soft pink halo.
- Title "Text Files" newline "& More", HeroTitle, 24dp below hero.
- Body "Read and manage your TXT, DOCX and other files." Body, 12dp below.
- Type list card, 24dp below body, white, radius 20dp, five rows, each 64dp tall:
  - 28dp colored icon at left (DocxBlue "W", TXT ImageBlue lines, XLSX XlsxGreen "X", PPTX PptxOrange "P", Other CompressViolet document).
  - Label CardTitle "DOCX Document", "TXT File", "XLSX Spreadsheet", "PPTX Presentation", "Other Files".
  - Extension Caption below: ".docx", ".txt", ".xlsx", ".pptx", ".pdf, .epub, etc.".
  - Right chevron 20dp TextTertiary.
  - Hairline `Divider` between rows, inset 16dp on the left.
  - Tap a row opens SAF filtered to that type. Other Files opens SAF with PDF, EPUB, and any document MIME type.
- Bottom: `GradientButton("Open File", folder icon)`, 56dp, 20dp horizontal margin, 24dp above nav inset. Opens SAF filtered to supported types: PDF, TXT, DOCX, XLSX, PPTX.
- Bottom nav: Files selected? No. This screen is reached from the Tools hub, so the nav is hidden here; back returns to Tools. Keep the nav hidden on this screen as reference 5 shows it without a nav.

### 8.12 Text Viewer: Notes.txt [Reference 5, middle]

- Top bar height 56dp: back `CircleIconButton`, center file name "Notes.txt" CardTitle, below it Caption "2.4 KB" (actual size). Right: sort icon button, kebab button.
- Content card: white, full width minus 20dp margins, 24dp inner padding, radius 20dp, fills available height.
- Text rendering: MonoBody, JetBrains Mono 16sp, line height 24sp, TextPrimary. Text is read from the file in UTF-8, with BOM detection and fallback to ISO-8859-1 if decoding fails, and never crashes. Files over 5 MB render through a lazy paged text view.
- Feature list in the sample content uses green check glyphs in `XlsxGreen` (use a 16dp check vector, not a text character, so it aligns on all devices).
- Pager at the bottom, 16dp above the toolbar: pill with chevron-left, counter pill "1 / 1", chevron-right. For text files, pages are 2000-line chunks. Single-chunk files show "1 / 1" and both chevrons disabled.
- Bottom toolbar: four items, 72dp, icons 24dp with ToolbarLabel: Edit (opens inline text edit, Save writes the file via SAF `ACTION_CREATE_DOCUMENT` or overwrite with persisted write permission), Select (text selection with copy), Share (system share), More (Rename, File info).
- Edit mode: the text becomes an editable field. Save and Discard in the top bar replace the back button while editing.

### 8.13 Tools: PDF Tools [Reference 1, right]

- Top row: none. Header block, 20dp horizontal padding, 16dp top:
  - Row: "PDF Tools" LargeTitle left, close X `CircleIconButton` right. The X returns to the previous tab; if none, goes to Home.
  - Subtitle "More tools, more control" Subtitle, 4dp below.
- Tool grid, 24dp below subtitle, 2 columns, 12dp gap, 3 rows of 150dp tiles:
  - Merge PDF, "Combine files", MergeBlue, icon: two stacked page merge glyph.
  - Compress PDF, "Reduce size", CompressViolet, icon: down-arrow into a bar.
  - Rotate PDF, "Rotate pages", RotateGreen, icon: crop corners with rotate arrow.
  - Protect PDF, "Add password", ProtectOrange, icon: padlock closed.
  - Unlock PDF, "Remove password", CompressViolet, icon: padlock open.
  - PDF to Image, "Export images", ImageBlue, icon: page with picture.
  - Image to PDF, "Convert images", RotateGreen, icon: picture with page.
  - Split PDF, "Extract pages", SplitSlate, icon: two page halves with a gap.
- Each tile opens its tool flow (Section 12.7).
- Bottom banner, 20dp below grid, full width minus 20dp, height 72dp, radius 20dp, background gradient from `#FFF1EB` to `#FFD9D0`:
  - Yellow lightning-bolt icon 20dp in a 40dp white circle at left, 16dp padding.
  - "Quick & Easy" SectionTitle at 15sp, "All tools are free and easy to use." Caption.
- Bottom nav: Tools selected.

### 8.14 Bookmarks [Specified, not in references: D6]

- Header: "Bookmarks" LargeTitle, "Pages you saved" Subtitle.
- List of bookmarks, each as a `FileRow` variant: PDF icon 44dp, file name CardTitle, metadata "Page {n} • {date}". Tap opens viewer at that page. Kebab: Remove bookmark, Share, File info.
- Empty state: bookmark illustration (glossy bookmark ribbon in `PdfRed`), title "No bookmarks", body "Tap the bookmark icon while reading to save a page here."
- Bottom nav: Bookmarks selected.

### 8.15 Settings [Specified, not in references: D7]

Sections as cards with 20dp radius, rows 56dp, dividers inset 16dp:
- Profile: "Name" row, value from `user_name`. Tap opens a text dialog to edit. Default "Salim".
- Browsing: "Default sort" (Recent, Name, Size), "Show grid by default" switch.
- Data: "Clear recent files" (confirm), "Clear bookmarks" (confirm). These never delete device files.
- About: "Version" (from BuildConfig), "Privacy policy" (opens URL configured in strings), "Rate SaWLim" (Play Store intent), "Open-source licenses" (Google/AOSP license screen).
- Bottom nav: Settings selected.

### 8.16 Premium [Reference 5, right card; D8]

- The "Premium Features" card in 8.17 opens this screen.
- If `PREMIUM_ENABLED` is false or Play Billing is not configured: show a screen titled "Premium" with the list of features that exist in the app today and the message "Premium purchases are not available in this version." No purchase button.
- If enabled: real Play Billing `ProductDetails` flow for one subscription product, with restore purchases. Entitlement is verified on device through the Play Billing library. No feature is locked behind a fake check.

### 8.17 More Files & Tools [Reference 5, right]

- Top bar height 56dp: back `CircleIconButton`, title "More Files & Tools" TopBarTitle centered, right: search `CircleIconButton` 44dp (opens a filter over the tools list).
- Section "File Converters": SectionTitle left, "See all →" ActionLink right, 16dp below the top bar. Four tiles in a row, 12dp gap, each about 88dp wide by 110dp tall, white, radius 16dp:
  - PDF to Word: red PDF icon 28dp, label 12sp two lines.
  - Word to PDF: blue W icon.
  - Excel to PDF: green X icon.
  - Image to PDF: orange image icon.
  - Excel to PDF and Word to PDF are "limited conversion" (12.11). The tile shows a small "Basic" caption under the label, 10sp TextTertiary.
- Section "Utilities": 16dp below, four tiles same size:
  - Compress (CompressViolet icon), Extract (ImageBlue cube icon), Protect (XlsxGreen lock icon), Unlock (CompressViolet open-lock icon).
- Section "Cloud & Share": four tiles:
  - Drive (Google Drive triangle, multicolor), Dropbox (blue diamond logo), OneDrive (blue cloud), Share (dark gray share-nodes icon).
  - Logos are vector drawables provided in `res/drawable`, licensed for use under brand guidelines. The Drive, Dropbox, and OneDrive tiles call SAF `ACTION_OPEN_DOCUMENT` so installed providers appear. Share calls `ACTION_SEND` picker.
- Bottom card, 24dp below, full width minus 20dp, white, radius 20dp, height 72dp:
  - Gold crown icon in a pale yellow circle 40dp, left.
  - "Premium Features" SectionTitle 15sp, "Unlock more powerful tools" Caption.
  - Right chevron 20dp.
  - Tap opens Premium (8.16).
- Tool tiles route to their flows (12.7).

### 8.18 Illustrations and Vector Assets

Create these as Android `VectorDrawable`s or Compose `ImageVector`s, glossy style with soft gradients and highlights, at the sizes listed:
- `ic_splash_pdf_a` (150dp): red rounded square with white curve, two translucent cards.
- `ill_read_pdf_page` (170dp): tilted page, red badge, lines, image placeholder, pink orbit ring.
- `ill_folder_star` (180dp): red folder, white star, stacked translucent sheets, orbit ring.
- `ill_folder_lock` (280dp): red-orange folder, white padlock, stacked cards, orbit ring.
- `ill_page_check` (300dp): tilted page, coral check badge overlapping corner, orbit ring.
- `ill_text_docs` (240dp): three layered documents with W and T tiles.
- `ill_atom` (200dp): atom with three orbits, red nucleus, orange electron spheres (used in Physics sample and in the viewer preview only).
- `ill_empty_files`, `ill_empty_search`, `ill_empty_bookmarks` (180dp): on-brand glossy illustrations for empty states.
- `ic_pdf_doc` (44dp and 56dp scalable): document glyph with folded corner and "PDF" label, `PdfRed` and `PdfRedDark`.
- Brand logos: Google Drive, Dropbox, OneDrive, share icon.
- Tool and nav icons: outlined rounded, 1.5dp stroke, 24dp viewbox. Full list: search, grid, list, star (filled and outline), more-vertical, back chevron, close, bookmark (filled and outline), rotate, zoom, fit, share, more-horizontal, merge, compress, rotate-page, lock, lock-open, image, split, text-T, highlighter, underline, strike, draw, shapes, image-insert, note, undo, redo, trash, save, folder, chevron-right, arrow-right, plus, pen, check, bolt, crown, settings, home, files, tools, bookmarks.

Each vector must be authored once and reused. Do not use raster PNGs for illustrations.

---

## 9. Navigation

Routes (type-safe, serializable):
- `Splash`, `Onboarding1`, `Onboarding2`, `AllowAccess`, `AllSet`
- `Home`, `Files`, `Tools`, `Bookmarks`, `Settings`
- `Viewer(uri: String, page: Int = 0)`
- `EditPdf(uri: String)`
- `Annotate(uri: String)`
- `TextFiles`, `TextViewer(uri: String)`
- `MoreFilesTools`
- `ToolFlow(tool: ToolType)`
- `Premium`

Rules:
- Start destination `Splash`. After splash, `Home` if onboarding done, else `Onboarding1`. Onboarding finishes with `popUpTo(Splash) { inclusive = true }`.
- Bottom nav tabs use `launchSingleTop = true`, `restoreState = true`, and `popUpTo(Home)`.
- Back from a tab returns to Home. Back from Home exits the app.
- URIs are passed URL-encoded through `Uri.encode` and decoded in the ViewModel via `SavedStateHandle`.
- Deep links are not required in v1. A file opened from another app via `ACTION_VIEW` (PDF MIME) is handled in `MainActivity` and routed to `Viewer`.

Intent filters for external opening: `ACTION_VIEW` with `application/pdf`, `text/plain`, and the Office MIME types. Only PDF and TXT open directly. Office types route to the limited-conversion explanation (12.11).

---

## 10. Data Layer

### 10.1 Room (`AppDatabase`, version 1)

Entities:
- `DocumentEntity`: `uri: String` (primary key), `displayName: String`, `sizeBytes: Long`, `lastModified: Long`, `lastOpened: Long?`, `isFavorite: Boolean`, `pageCount: Int?`, `mimeType: String`, `addedAt: Long`.
- `BookmarkEntity`: `id: Long` (autoincrement), `uri: String` (FK to document, cascade delete), `pageIndex: Int`, `createdAt: Long`. Unique index on (`uri`, `pageIndex`).
- `AnnotationEntity`: `id: Long` (autoincrement), `uri: String` (FK cascade), `pageIndex: Int`, `type: String`, `payloadJson: String`, `createdAt: Long`. Index on `uri`.

DAOs expose `Flow` for lists and queries. Recent is `lastOpened IS NOT NULL ORDER BY lastOpened DESC`. Favorites is `isFavorite = 1`. Large files is `sizeBytes > 5242880`.

Migration: `exportSchema = true`, schema JSON committed. Any future schema change ships a migration and a migration test.

### 10.2 DataStore (`AppPreferences`)

- `onboarding_done: Boolean` (default false)
- `user_name: String` (default "Salim")
- `default_sort: String` (default "RECENT")
- `grid_mode: Boolean` (default false)
- `browse_root_uri: String?` (default null)
- `last_tool_options_json` (optional)

### 10.3 Repositories
- `FileRepository`: import (SAF URI to persisted entry), observe lists, toggle favorite, rename (updates display name only; device file rename uses `DocumentsContract.renameDocument` when the provider supports it, otherwise shows "This location does not allow renaming"), remove from app list, read metadata.
- `BookmarkRepository`: toggle bookmark, observe per document, list all.
- `AnnotationRepository`: save overlay metadata, list by document and page.

### 10.4 Metadata Reading
`DocumentMetadataReader` reads `OpenableColumns.DISPLAY_NAME` and `SIZE` through `ContentResolver.query`. If size is unknown, it reads the stream length on `Dispatchers.IO`. Page count is read via `PdfRenderer` for PDFs and cached in Room.

### 10.5 URI Persistence
- Every imported URI is persisted with `takePersistableUriPermission(FLAG_GRANT_READ_URI_PERMISSION)`. Write-capable operations request `FLAG_GRANT_WRITE_URI_PERMISSION` only when the user explicitly picks a save target.
- On app start, `FileRepository` checks each recent URI for `persistedUriPermissions`. Missing permissions mark the item as "Unavailable" in the list (with a warning icon and tap message "This file is no longer accessible. Remove it from the list?").

---

## 11. Domain Model

```kotlin
data class FileItem(
    val uri: String,
    val name: String,
    val sizeBytes: Long,
    val lastModified: Long,
    val lastOpened: Long?,
    val isFavorite: Boolean,
    val pageCount: Int?,
    val type: DocType, // Pdf, Docx, Txt, Xlsx, Pptx, Other
    val available: Boolean
)

sealed interface AppError {
    data object PasswordRequired : AppError
    data class WrongPassword(val attemptsLeft: Int) : AppError
    data object Corrupted : AppError
    data object NotFound : AppError
    data object PermissionRevoked : AppError
    data object OutOfMemory : AppError
    data object DiskFull : AppError
    data object Unsupported : AppError
    data class Unknown(val cause: Throwable?) : AppError
}
```

`ToolResult`: `Success(outputUri, summary)` or `Failure(AppError)`. Summary example: "Compressed from 6.1 MB to 2.3 MB."

---

## 12. Feature Behavior

### 12.1 Opening a PDF
- Sources: SAF picker, file list tap, `ACTION_VIEW` intent, Home recent, Bookmarks.
- Flow: persist URI permission, upsert `DocumentEntity`, update `lastOpened`, navigate to `Viewer`.
- Ten-second watchdog: if the first page does not render within 10 seconds, show the corrupted-file message with retry.

### 12.2 File Row Kebab Menu
Items in this order:
1. Rename (dialog with current name; device rename only if provider allows, see 10.3)
2. Share (system share sheet with `FileProvider` URI if local, or the original content URI with read grant)
3. Add to favorites / Remove from favorites
4. Delete from app list (removes Room entry only; confirm dialog: "Remove from SaWLim? The file on your device is not deleted.")
5. File info (sheet: name, type, size, pages, last modified, location)

Device file deletion is not offered in v1. This is a deliberate safety decision.

### 12.3 Search and Filters
- Query is trimmed, case-insensitive, matched on `displayName` with `contains`.
- Debounce 200ms in the ViewModel using `debounce(200)` on the query flow.
- Chips combine with search. Filter order: chip, then search.
- "Recent": `lastOpened >= now − 7 days`.
- "Favorites": `isFavorite`.
- "Large Files": `sizeBytes > 5 × 1024 × 1024`.

### 12.4 PDF Engine and Writes
- Reading uses `PdfRenderer` only. One `PdfRenderer` per open document, closed in `onCleared`. Access to `PdfRenderer` is serialized through a single-thread dispatcher because it is not thread-safe.
- Writes use PDFBox-Android. Call `PDFBoxResourceLoader.init(context)` once in `Application.onCreate` on `Dispatchers.IO`.
- Text layer for selection and highlight: use PDFBox `PDFTextStripper` with position data to map text to page rectangles. Pages without text report "no selectable text".
- Annotation save:
  - Ink, rectangle, ellipse, line: PDFBox annotation dictionaries (`PDAnnotationInk`, `PDAnnotationSquare`, `PDAnnotationCircle`, `PDAnnotationLine`).
  - Highlight, underline, strikeout: `PDAnnotationHighlight`, `PDAnnotationUnderline`, `PDAnnotationStrikeOut`, with quad points from the text layer.
  - Sticky note: `PDAnnotationText`.
  - Free text: `PDAnnotationFreeText`.
  - Image insertion: `PDImageXObject` placed into the page content stream.
  - Metadata copy of each annotation also goes to `AnnotationEntity` for quick reload without re-parsing.
- Save writes to a temp file in `cacheDir`, validates by re-opening with PDFBox, then copies to the destination URI. A failed validation keeps the original untouched.
- Writes never overwrite the original silently. The default is "Save as copy" to a new document chosen with `ACTION_CREATE_DOCUMENT`. "Overwrite original" is offered only when the provider grants write access, with a confirmation dialog.

### 12.5 Share
- Copies the source to `cache/shared/` through `FileProvider` when the source is local, or uses the content URI with `FLAG_GRANT_READ_URI_PERMISSION`.
- `Intent.ACTION_SEND` with `application/pdf` (or the matching MIME), `Intent.createChooser`, title "Share".

### 12.6 Rotate
- The viewer rotation is a display transform: 0, 90, 180, 270, applied immediately.
- Rotate PDF tool and "Save rotation" write the page `/Rotate` attribute through PDFBox, using the same save path as 12.4. Rotation in the viewer alone is not persisted.

### 12.7 Tool Flows
Every tool follows the same flow: pick input (SAF), configure options (sheet or screen), run (ProgressOverlay with determinate progress when the page count is known), result (Save as, Share, Open). Cancel is supported on every long-running step.

- **Merge PDF**: pick two or more PDFs (SAF multi-select). Reorder with drag handles. Output name default "Merged.pdf". Uses `PDFMergerUtility` with `DocumentMergeMode.OPEN`. Progress per input file.
- **Split PDF**: pick one PDF. Options: page ranges (e.g., "1-3, 7") or one file per page. Output to a chosen folder via `ACTION_OPEN_DOCUMENT_TREE` or a single file via `ACTION_CREATE_DOCUMENT`.
- **Compress PDF**: pick one PDF. Quality options: High (lossless re-save with object streams), Medium, Low (embedded JPEG images re-encoded at 70% and 45% quality). Result shows before and after sizes. If the output is not smaller, show "This file is already optimized. No smaller version was created." and offer Save anyway.
- **Protect PDF**: pick one PDF, enter password twice, match confirmation. AES-256 through PDFBox `StandardProtectionPolicy`. Password is never stored. Minimum length 6 characters.
- **Unlock PDF**: pick one PDF. If encrypted, prompt for password. Save an unencrypted copy after validation. Wrong password shows attempts-left feedback when the library reports it, otherwise "Incorrect password".
- **Rotate PDF**: pick one PDF, rotate all pages or chosen pages by 90°, 180°, or 270°. Save as copy.
- **PDF to Image**: pick one PDF, options PNG or JPG, DPI 72, 150, or 300. Renders each page with `PdfRenderer` at chosen scale and writes files to a folder chosen with `ACTION_OPEN_DOCUMENT_TREE`. Determinate progress per page.
- **Image to PDF**: pick one or more images (SAF multi-select). Each image becomes a page sized to the image at 72 pt per inch, or fit to A4. Uses `android.graphics.pdf.PdfDocument`, then saved as a copy.

Result screen for every tool: success icon (RotateGreen check), summary text, buttons "Save", "Share", "Open". Errors show the error message with "Try again".

### 12.8 Annotations Save Flow
Covered by 12.4. The Done and Save buttons show a `ProgressOverlay` while writing. A write that succeeds updates `lastModified` for the document.

### 12.9 Encrypted PDFs
- Opening an encrypted PDF shows a password dialog: title "Password required", field with show/hide toggle, Cancel and Open buttons.
- Wrong password: error text under the field, retry allowed. After 5 failed attempts in a session, lock the input for 30 seconds with a countdown message.
- Password is held in memory only for the session and cleared when the viewer closes.
- Passwords are never written to logs, Room, DataStore, or analytics.

### 12.10 Text and TXT Files
- Read as UTF-8 with BOM detection. On decode failure, fall back to ISO-8859-1 and show a small banner "Showing text with a different encoding."
- Save via `ACTION_CREATE_DOCUMENT` or overwrite through the granted write permission, with the same confirmation rule as 12.4.

### 12.11 DOCX, XLSX, PPTX (Limited Conversion)
Native Office rendering is not reliable on device without a large engine, so these are honest and limited:
- **DOCX to text view**: parse `word/document.xml` with `XmlPullParser` to extract paragraphs, headings (by style name), and line breaks. Display in the text viewer with a banner "Basic text view. Formatting, images, and tables are not shown."
- **Word to PDF**: render extracted paragraphs with PDFBox using a standard font (Inter embedded), A4 page size, 72pt margins, word-wrapped. Output is labeled "Basic conversion" in the result card.
- **Excel to PDF**: parse `xl/worksheets/sheet1.xml` and `xl/sharedStrings.xml` for the first sheet, render as a simple table with wrapped cells, labeled "Basic conversion".
- **PPTX**: viewing is not supported in v1. Tapping shows "Presentations can be opened in a compatible app. Share this file to open it there."

The README must state these limits in plain language.

### 12.12 Scan and Create
- **Create new PDF**: writes a blank A4 single-page PDF to app files (`files/exports/`), adds it to the list, and opens the viewer.
- **Scan document**: uses Google ML Kit Document Scanner (`com.google.android.gms:play-services-mlkit-document-scanner`), which returns a PDF through a Play services intent. If Play services is unavailable, the option is hidden with a Snackbar explaining why.

### 12.13 Premium and Unavailable Features
Any feature not implemented in the build shows the same honest pattern: a message explaining the limit, never a dead button. OCR, cloud sync inside the app, and digital signatures are not in v1 and are not shown as buttons. The "Sign" segment in Edit PDF shows "Signatures are coming in a future update" and keeps the segment selected with no fake actions. This is the only permitted placeholder.

---

## 13. Errors, Edge Cases, and Stability

### 13.1 Input Handling
- Malformed PDFs: all `PdfRenderer` and PDFBox calls are inside `try/catch` on `Dispatchers.IO`. Catch `Throwable` except `CancellationException`, which is rethrown.
- Zero-page PDF: show "This PDF has no pages."
- Huge page size (> 14400 px in either dimension after scaling): scale down to fit the GPU limit.
- Missing file or revoked permission: `AppError.PermissionRevoked` with the Section 10.5 message.
- Disk full on write: `AppError.DiskFull` with "Not enough storage. Free up space and try again."

### 13.2 Corrupted File Screen
- Icon: glossy warning illustration (vector).
- Title "This file can't be opened".
- Body "The file may be damaged or incomplete."
- Buttons: "Try again" (GradientButton) and "Remove from list" (text button).

### 13.3 Memory
- Bitmap cache sized to 1/8 of `Runtime.maxMemory()`.
- Recycle bitmaps on `onCleared` and on page eviction. On API 26 to 31, call `recycle()` explicitly. On API 32+, rely on GC but still drop references.
- `OutOfMemoryError` is caught at render boundaries, the cache is cleared, and the page re-renders at a lower scale once.

### 13.4 Lifecycle
- ViewModels hold `SavedStateHandle` for the current page and zoom.
- Rotation and process death restore the viewer at the same page.
- Long jobs run in `viewModelScope` with cancellation honored by `ProgressOverlay` Cancel. Writes complete or roll back; no half-written files are left in the destination.

### 13.5 Permissions Revocation
- If a persisted URI is no longer readable, the item shows the Unavailable state (10.5), and no crash occurs.

---

## 14. Performance Requirements

- Scrolling a 500-page PDF: 60 fps on a mid-range device (Pixel 6a class). Achieved by lazy rendering, a 2-page buffer, and page thumbnails at 1/4 scale for fast scroll.
- Page first paint under 300 ms on a Pixel 6a for a typical 1 to 5 MB PDF.
- Cold start to Home under 1.5 s on a Pixel 6a, with the Splash visible.
- No frame drops over 16 ms on the Home and Files lists when scrolling 500 items.
- Macrobenchmark test for scroll, startup, and viewer page-turn is in the repo, with thresholds enforced in CI.
- Strict mode enabled in debug: thread policy detects disk and network on main thread; VM policy detects leaked closables.
- ANR: no main-thread work over 5 seconds. Enforced through the strict-mode policy and the code review checklist.

---

## 15. Accessibility

- Every icon button and image has a `contentDescription` from `strings.xml`. Decorative illustrations use `contentDescription = null`.
- Touch targets: minimum 48dp, including icon buttons and chips.
- Text scales with the system font size. Layouts must not clip at 200% font scale. Test at 1.0x, 1.3x, and 2.0x.
- Contrast: all text meets WCAG AA. TextSecondary `#6B6B7A` on white is 5.0:1, passes. TextTertiary `#9A9AA8` on white is 2.9:1, so it is used only for placeholders and hints, never for required information. Gradient buttons use white text at 16sp Medium, which must pass 3:1 for large text; verify on the crimson end of the gradient and fix the end color if it fails.
- Motion respects "Remove animations" system setting: disable press scale, slide, and orbit animations.
- TalkBack: the page viewer announces "Page {n} of {total}" on page change. Color swatches announce their name ("Red", "Orange", "Yellow", "Blue", "Black").
- Focus order follows visual order.

---

## 16. Localization

- All strings in `res/values/strings.xml` with plurals where needed ("1 page", "24 pages").
- Date and number formatting uses the device locale.
- Layout is RTL-ready: use `start` and `end` rather than `left` and `right`. Icons that imply direction (chevrons, arrows) flip with `autoMirrored = true`.
- Ship with English only in v1. The structure allows adding languages without code changes.

Formats:
- File size: under 1 MB shows KB with no decimals ("812 KB"). From 1 MB shows MB with one decimal ("2.4 MB"). Base 1024.
- Date: "Today" and "Yesterday" for those days; otherwise `d MMM yyyy` ("2 Dec 2025"), locale-aware.
- Page metadata: "{size} • {n} Pages" (plural rule applies: "1 Page", "24 Pages").

---

## 17. Security and Privacy

- No analytics or crash SDK that transmits document content. If crash reporting is added, it must exclude file names, URIs, and text.
- No network access is needed for core features. Manifest declares no `INTERNET` permission unless Premium billing or the Privacy policy link requires it. Play Billing is added only when Premium is enabled. Opening the privacy policy uses the browser through an intent, not an in-app network call.
- Document contents never leave the device.
- `FileProvider` paths are minimal. No external storage paths.
- Passwords are memory-only (12.9). No logs contain URIs, names, or passwords. Logging uses `Timber` with a release tree that logs errors only, without arguments.
- Data safety form for Play: no data collected, no data shared. Declare that files are processed on device.
- Backup: `android:allowBackup="false"`, or backup rules that exclude Room and DataStore to avoid restoring stale URI permissions.

---

## 18. Testing

### 18.1 Unit Tests (JUnit 5, MockK, Turbine)
- ViewModels: Home, Files, Viewer, Edit, Annotate, Text, each tool, Settings, Bookmarks. Cover loading, success, error, and cancel states.
- Search and filters: debounce timing, chip combinations, empty results.
- Formatters: file size boundaries (1023 B, 1024 B, 1 MB), dates (today, yesterday, older), page plurals.
- PDF utilities: page range parser ("1-3, 7", invalid input, reversed ranges, out-of-range pages), compression level mapping, password policy validation (length, confirmation mismatch), rotation math (0, 90, 180, 270, wrap-around).
- Repositories: Room DAOs tested with in-memory database.
- Migration test for each schema version.

### 18.2 Instrumented and UI Tests (Compose)
- Every screen in Section 8 has a test: renders the title, primary action, and states. Navigation test from splash to Home for both first-run and returning users.
- Onboarding: Next, Skip, Get Started, page indicator active index per screen.
- Files: chip selection changes the list; search filters; favorite toggles and persists across process restart.
- Viewer: open a fixture PDF, page counter updates on scroll, rotate toggles display.
- Tool flows: each tool runs against fixture PDFs and produces an output that re-opens with PdfRenderer.
- Encrypted fixture: password prompt, wrong password, correct password.
- Corrupted fixture: corrupted screen and retry.

### 18.3 Fixtures
Commit a `testFixtures` folder with: 1-page, 24-page, 500-page PDFs; an encrypted PDF (password "test1234"); a corrupted PDF; a zero-page PDF; a DOCX; an XLSX; a TXT with BOM; a 6 MB PDF for large-file tests; a PDF with no text layer (scanned image).

### 18.4 Device Matrix
- Android 8.0 (API 26), 10 (29), 12 (31), 13 (33), 14 (34), 15 (35).
- Phone: Pixel 8 (412 × 915 dp). Small phone: 360 × 780 dp. Foldable: Pixel Fold inner (≈ 673 × 841 dp) and cover screen.
- Font scale: 1.0x, 1.3x, 2.0x.
- Run in Firebase Test Lab or equivalent in CI.

### 18.5 Visual Regression
- Screenshot tests (Paparazzi or Roborazzi) for each screen at Pixel 8 size, light theme, compared against exported reference crops from the five images. Pass threshold: 99% pixel match after aligning status bar and navigation regions, which are excluded from comparison.

---

## 19. Build Order (Milestones)

1. **Foundation**: project, Gradle, Hilt, Room, DataStore, theme tokens, fonts, navigation skeleton, CI with lint and tests.
2. **Components**: all items in Section 7 with previews.
3. **Vectors**: all items in 8.18.
4. **Onboarding flow**: Splash, Onboarding 1, 2, Allow Access, All Set. Persistence of onboarding flag.
5. **Data and SAF**: import, URI persistence, metadata, Room entities, repositories.
6. **Viewer**: PdfRenderer engine, cache, gestures, page counter, bookmarks, rotation display.
7. **Home and Files**: lists, search, chips, favorites, file menu, empty states.
8. **Tools hub and PDF tools**: Merge, Split, Compress, Protect, Unlock, Rotate, PDF to Image, Image to PDF, each with result screen.
9. **Edit and Annotate**: staging, undo and redo, PDFBox write path with validation and safe save.
10. **Text and Office**: TXT viewer and editor, DOCX text view, limited conversions, unavailable messages.
11. **More Files & Tools, Bookmarks, Settings, Premium**.
12. **Polish**: motion, accessibility pass, localization check, performance pass with Macrobenchmark.
13. **Verification**: unit, UI, screenshot, device matrix, release build tests.

---

## 20. Definition of Done

A screen or feature is done only when all of the following are true:

- It matches its reference and this spec at Pixel 8 size, verified by screenshot comparison.
- Every control does its real job or shows the documented honest message.
- Every error path in Section 13 is reachable and tested.
- Works at 1.0x, 1.3x, and 2.0x font scale without clipping.
- TalkBack reads every control with a correct label.
- Unit and UI tests pass in CI. Lint and Detekt report zero errors and zero new warnings.
- No main-thread I/O under StrictMode in debug.
- Runs on the device matrix in 18.4 without crash.

The app is complete when every screen in Section 8 passes this checklist and the release build passes the same tests with R8 enabled.

---

## 21. Release

- Version: `versionName "1.0.0"`, `versionCode 1`.
- Signing: Play App Signing with an upload key. Keystore never committed.
- Release build: R8 on, resource shrinking on, `debuggable false`. Mapping file archived per release.
- Play listing: app name "SaWLim", category Productivity, content rating questionnaire completed, Data Safety form per Section 17, privacy policy URL, target SDK 35.
- Play policy checks: no `MANAGE_EXTERNAL_STORAGE`, no undisclosed permissions, no fake features in screenshots. Screenshots must come from the built app.
- Staged rollout: 10% for 3 days, then 50%, then 100%, with crash rate and ANR monitoring from Play Console vitals.

---

## 22. README Requirements

The project README must include:
1. Build steps: JDK 17, Android Studio (latest stable), `./gradlew assembleDebug`, `./gradlew testDebugUnitTest`, `./gradlew connectedDebugAndroidTest`.
2. Minimum requirements: Android 8.0 (API 26) and above.
3. Screenshot checklist: a table with each screen, its reference image, the screenshot file, and a pass or fail mark.
4. Decisions table from Section 2, copied verbatim.
5. Known limits from Section 23.
6. Dot indicator mapping (8.3) and the reason for it.
7. Third-party licenses: Inter (OFL), JetBrains Mono (OFL), Caveat (OFL), PDFBox-Android (Apache 2.0), Coil (Apache 2.0), ML Kit (Google terms), brand logos (trademark guidelines).

---

## 23. Known Limits (Stated Honestly in the App and README)

- DOCX, XLSX, and Word or Excel to PDF are basic text and table conversions, not full-fidelity. Images, complex tables, fonts, and styles are not preserved.
- PPTX cannot be previewed in v1.
- Compression quality depends on the source. Image-heavy PDFs compress well; text-only PDFs may not get smaller.
- Native PDF signatures and OCR are not in v1.
- Cloud drives are reached through the system picker of installed providers, not through an in-app sync.
- Device file deletion is not offered; only removal from the app list.
- Premium is off unless a Play Billing product is configured.

---

## 24. Final Acceptance Checklist

- [ ] Splash, Onboarding 1, Onboarding 2, Allow File Access, All Set match references 2 and 3 at Pixel 8 size.
- [ ] Home matches reference 3 (middle) with five-tab nav.
- [ ] Files matches reference 1 (left) with five-tab nav (D2) and working chips, search, favorites, FAB sheet.
- [ ] Viewer matches reference 1 (middle) and reference 4 (left), with working zoom, page counter, toolbar, bookmark.
- [ ] Edit PDF matches reference 4 (middle) with working tools and Done.
- [ ] Annotations matches reference 4 (right) with working ink, undo, redo, clear, save.
- [ ] Text & Documents matches reference 5 (left) with working type list and Open File.
- [ ] Text viewer matches reference 5 (middle) with working read and edit.
- [ ] PDF Tools matches reference 1 (right) with all eight tools working end to end.
- [ ] More Files & Tools matches reference 5 (right) with working routes and Premium card.
- [ ] Bookmarks, Settings, and Premium exist and work per Section 8.14 to 8.16.
- [ ] All empty states, error states, and permission states exist and are reachable.
- [ ] Tests, performance targets, accessibility, and device matrix pass.
- [ ] Release build is signed, minified, and passes Play policy checks.
