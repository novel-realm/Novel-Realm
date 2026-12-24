# Design system

A Novel Realm page starts with its content. A book jacket gives a shelf its colour, a chapter title and its first lines identify a reading session, and the canvas, cards and navigation around them use neutral surfaces. The reader chooses a theme for the app, and a separate paper and type setting for the chapter itself. This page explains the tokens behind that look, the Nr kit that carries them in the Android app, and how the web site follows them; [Navigation](navigation.md) maps the screens.

The tokens of the app are the Kotlin objects of `core/designsystem/theme/NrSharedTokens.kt` and `core/designsystem/elevation/NrElevation.kt`, under `apps/mobile/app/src/main/java/com/novelrealm/mobile/`. The web site keeps its own in `apps/web/src/styles/index.css`. Much of the kit is adapted from Mihon, which [Build the Android app on Mihon](../decisions/0012-build-the-android-app-on-mihon.md) records along with the principles of simplicity the app follows.

## Colour and depth

A flat list sits directly on the canvas, a group of controls has a subtle background, a collapsed bar casts a small shadow over the content moving beneath it, and menus and sheets use the raised surface. Android maps these roles onto Material 3, including its surface container scale, and `NrElevation` gives the five physical elevations: 0, 1, 3, 6 and 8 dp for a flat surface, a raised one, a bar, a menu and a modal. The app opens with the default theme of Mihon, `TachiyomiColorScheme` in `core/designsystem/colorscheme/system`, and the following table gives its main roles:

| Role | Material role | Light | Dark |
|---|---|---|---|
| Canvas and surface | `background`, `surface` | `#FEFBFF` | `#1B1B1F` |
| Subtle surface | `surfaceVariant` | `#F3EDF7` | `#211F26` |
| Raised surface | `surfaceContainerHigh` | `#FCF7FF` | `#292730` |
| Main ink | `onSurface` | `#1B1B1F` | `#E3E2E6` |
| Secondary ink | `onSurfaceVariant` | `#44464F` | `#C5C6D0` |
| Divider | `outlineVariant` | `#C5C6D0` | `#44464F` |
| Functional outline | `outline` | `#757780` | `#8F9099` |
| Accent, for actions and selection | `primary` | `#0058CA` | `#B0C6FF` |

`NrColors` names these roles for the kit, whatever the theme, and `NrSharedTokens` adds the pairs of ink and surface for success and warning, which Material does not have. Links, focused controls and the active navigation label use the accent. A selected tab combines an indicator, a heavier label and a filled icon, and its badge gives the exact number. A counter elsewhere shows up to 99 before it reads 99+, and up to 9 on the bell, which has less room. `NrAppearanceTest` checks that the labels on fills and on neutral surfaces, the status pairs and the button labels under hover and press keep a readable contrast in the default theme.

The **Apparence** screen of the settings offers other themes beside the default one, taken from Mihon too: **Dynamique**, the Material You colours of the wallpaper from Android 12; **À partir de la bannière**, a scheme drawn from the colour of the member's banner; and thirteen fixed schemes, from Catppuccin to Monochrome, in `core/designsystem/colorscheme/`. A **Noir pur** switch turns the dark canvas black. The theme mode, the theme and the black switch are synced preferences, which `UiPreferences` keeps under the keys the server knows them by, so that the sync of a profile carries them from one device to another, as [The Android app](../architecture/mobile.md#the-shared-core) explains.

The palettes are Mihon's, colour for colour, so a control must take the same roles as in Mihon to look right in all of them. A Material role comes in a pair: `onPrimaryContainer` is made to sit on `primaryContainer`, and is nearly black in the dark Catppuccin. A label without a fill is drawn in `primary`, as `buttonPalette` does, never in the ink of a container. `ButtonPaletteTest` goes through every theme, light and dark, and refuses a button whose label disappears.

`NrSharedTokens.Accents` holds six colours apart from the theme, crimson, ember, amber, emerald, azure and violet. A member can give one to their profile, where every visitor sees it, and avatars and covers without a picture take theirs from the same list.

## Type, space and shape

Android uses the system font family. Each `NrTextRole` selects a style from the active Material typography. The public page of the web site uses Figtree, and its admin space Geist.

| Role | Material style | Where it appears |
|---|---|---|
| Display | displaySmall | The display title that opens a page |
| Headline | headlineMedium | The title of a tab |
| Title | titleLarge | A compact page title |
| Section | titleMedium | A section title |
| Item | titleSmall | The title of a card or a row |
| Body | bodyLarge | Body copy |
| Secondary | bodyMedium | Secondary text |
| Label | labelLarge | The label of an action |
| Meta | labelMedium | Chapter numbers, reading times and counts |

The search field and the count beside a tab use `Typography.searchInput` and `Typography.tabBadge`. Keep these variants with the other text styles in the kit so a change applies to every screen.

The posts of the feed read in one size, 15/20, and the post a page is about in 17/24 (`core/designsystem/theme/Typography.kt`): their hierarchy comes from weight and colour rather than size.

Space follows the steps of `NrSharedTokens.Space`, from 2 to 48 dp. A page has 16 dp side gutters on a phone, 24 dp from 600 dp of available width and 32 dp from 840 dp (`NrLayout.pageGutter`). Grid covers use a 2:3 crop. The spacing names in `NrSpace` and `MaterialTheme.padding` share that scale. `NrShape` takes its corners from the same Material shapes as the theme. A sheet rounds its top corners only. A touch target is at least 48 dp.

## Android foundations

`NovelRealmTheme` resolves the account's mode, theme and motion into an `NrAppearance`, which its content receives and which the components of the kit take as their owner. It uses `MaterialExpressiveTheme` like Mihon. A banner can replace the palette through `SeedTheme` while keeping the parent typography, shapes and motion. Feature screens, shared views in `core/ui` and the app shell use the same controls. To add a variant, extend its family in `core/designsystem` and show it in the debug catalogue. Keep the behaviour specific to a book, account or discussion in its shared view.

Run `node tools/ci/linters/jvm/check-feature-design.mjs --mode strict --base HEAD` from the repository root to check every feature for direct construction of the controls, colours, shapes and dimensions covered by the inventory. The Weaver check currently reports these calls for review. Its scope is `feature/`. Review shared views and the shell separately. A clean inventory cannot detect every control built with layout primitives. Inspect chains of clipping, backgrounds, touch targets and click handlers, especially when a screen assembles a button from an icon and a label. Check the semantics of each state before replacing such a control.

The kit lives in the subpackages of `core/designsystem/`, one family per package. Most of its components carry the `Nr` prefix, while those adapted from Mihon, such as the preference screens and the app bars, keep Mihon's names. The frame family is the centre: `NrScreen` draws a tab, a detail page, an immersive reader or a sheet body (`NrFrame.Tab`, `Detail`, `Immersive` and `Sheet`). A tab title collapses from 96 to 64 dp, a detail page can use a compact back bar or supply the visible height of its hero, the immersive frame overlays its controls so that revealing them keeps the chapter in place, and the sheet frame fits its contents, opens partially or expands. The tab shell reserves the measured bottom bar and hands the remaining space to its destination, and content receives `PaddingValues` for the measured chrome, which a lazy list uses as `contentPadding`.

The frame also carries the state of a screen. Loading, empty, error and offline phases (`NrPhase`) share it, and a refresh with retained data leaves the list visible.

### Feedback on Android

For a shared action, check the equivalent screen in [Mihon](https://github.com/mihonapp/mihon/tree/6770b880c8097c897ed051b7155287a0562bd3f0) before designing a new interaction. Follow the trigger through to the result, including empty selections, repeated requests and failures. Match the component, wording in each locale, timing, available actions and dismissal behaviour. Compare the result on a device with the reference screen. Keep a difference when the reading format, platform or an existing safeguard requires it and explain the reason in the feature guide.

The library illustrates the distinction between starting work and finishing it. The requesting screen acknowledges an accepted refresh once, even when the worker later skips every novel. If a run is already active, the same screen explains that instead. The [library report](../features/library.md) is available on demand in **Recents** for the current session.

| Action in a shared screen | Feedback |
| --- | --- |
| Refresh a category or the library | A short snackbar in the requesting screen, with one message for the start or an existing run |
| Clear the entire history | A short confirmation after success. Removing one entry stays quiet |
| Save or change a cover | A snackbar above the controls with a dismiss button |
| Download from outside the library | A persistent offer to add the novel, with a dismiss button |
| Load another catalogue page after a failure | A persistent **Retry** action while the existing results remain visible |
| Clear global cookies, WebView data or the chapter cache | A system toast through `NrToast`. Clearing cookies for one site stays quiet |

Apply the same reference check to settings. For example, changing the User-Agent in Novel Realm affects the next request immediately, so it needs no restart prompt.

For features specific to Novel Realm, let the changed screen convey routine results. Accepting a message request, archiving a conversation or following a reader needs no success banner. Reserve a notice for an error, a retry, an action such as viewing a sent message or a chance to reverse an otherwise unrecoverable removal.

Use `NrSnackbarHost` for Material 3 snackbars. The default duration is short, subject to Android accessibility settings. A prompt that waits for a decision can opt into indefinite duration and an explicit dismiss button. Each pending operation has a distinct ID. Tapping the action completes that operation with `Performed`. Dismissal and expiry both return `Dismissed`.

A removal that offers **Annuler** (undo) hides its row at once and waits in `DeferredCommits`, which sends it when its notice ends. Such a notice carries `endsWithScreen`: `NrSnackbarHost` dismisses it when its screen is left or the app goes to the background, so the removal leaves the phone then. A screen that shows its own notices therefore needs no send of its own when it closes. A removal that already took something away, such as a message that waits for the network, passes `restore` to `stage`, which gives it back on **Annuler**. Give each page of a pager its own host, so that changing the page also ends the notices of the page left.

A gesture drawn before the server answers, such as a like, a vote or a spoiler mark, goes through `ImmediateGestures`. It ignores a second tap on the same item until the first one came back, then keeps the answer of the server or puts the item back and says why, even when the refusal comes after the screen stopped showing the item.

### Menus and dialogs

Use `NrMenuButton` for standard overflow buttons and `NrMenu` for a custom anchor. Both use Mihon’s 196 dp text dropdown for ordinary actions, with an offset of 8 dp horizontally and -56 dp vertically. The kit owns placement, focus, checked state and destructive colours. Keep a preview panel for actions that need context and a full screen for large type or short windows. Use `NrConfirmDialog` for a destructive decision, with optional choices inside the same dialog. The content scrolls while the Material text actions stay in view. Use the error colour for a destructive action.

The selection bar accepts menu actions directly. In the library it replaces navigation and waits 300 ms for the navigation bar to leave, as in Mihon. Chapter actions expand from the bottom immediately. When motion is reduced or disabled, both bars appear immediately. Holding an action reveals its label for one second or longer if requested by Android accessibility settings.

Choose the text role with `NrTextRole`. `NrText` preserves links and spans in annotated text and marks heading roles for accessibility. Use `NrInlineField` for search, notes, posts and messages embedded in another surface. The message overload keeps the selection and input method composition in the caller's draft. Use `NrTextField` for labelled form fields. `NrSlider` and `NrSeekBar` share keyboard and accessibility actions with the platform controls.

Use `NrSpace` for spacing and the named dimensions of the relevant family for covers, touch targets, reader margins and reaction cells. A surface normally takes a role from `NrSurfaceRole`. A custom surface supplies both background and foreground in `NrSurfaceTint`. Fixed colours for artwork and masks live in `NrPigment`, and the four reader palettes live in `NrPaper`.

Use `NrLayout.rowPadding` for standard rows and the actions immediately above or below a list. Settings items share their own inset. A tappable card can supply a `clickLabel` through `NrSurfaceSpec` so its visible content and accessible action share one target.

| Interaction | Kit component |
|---|---|
| Labelled tool in a composer | `NrToolButton` with a null `checked` value for a button or a Boolean for a switch |
| Action over a picture or quotation | `NrPillButton` with `NrPillStyle.Overlay` for a label or `NrMediaButton` for an icon |
| Choose a colour or picture | `NrSwatch` with `enabled = false` to lock a choice or `dimmed = true` to keep a retry available |
| Open a conversation profile or the next chapter | `NrSurface` with the action label and the appropriate palette |

Around the frame, the other families group by purpose. Actions are `NrButton` (primary, secondary, tonal, text and destructive), `NrIconButton` with its checked state, pills, choice rows and segments, menus and the long-press lift; buttons keep their accessible name while busy. Content is drawn by `NrText`, `NrIcon`, `NrSurface`, avatars, badges, rows, grids, charts, skeletons and the spoiler veil. Fields, editors and the preference screens adapted from Mihon serve the settings and the composers, and bars, tabs, pagers and sheets build the chrome. Book identity, account identity and discussion belong to the shared components of `core/ui`, which [The Android app](../architecture/mobile.md#the-shared-core) describes.

The brand family, `core/designsystem/brand`, draws the logo inside the app. `NrQuill` is the quill of the launcher icon, framed alone in `res/drawable/ic_quill.xml` and tinted with the accent of the theme, so that it follows every palette where the launcher keeps its own blue. `NrBrandLockup` sets it above the wordmark, in the heaviest weight of the system font drawn tight, and above a tagline in spaced capitals, as the banner of the project does. Without a session, the app opens on it alone, above the way to the sign-up and to the sign-in (`feature/auth/stage/AuthBrandPage.kt`). `NrBrandTitle` gives those two pages their title in the letters of the wordmark; their fields hang from the top and never move, while their action rests on the keyboard (`feature/auth/form/AuthLayout.kt`).

## Movement and touch

`NrMotion` follows Android's animation scale, which the app observes while it is open: at full scale the app animates, an intermediate scale gives brief fades, and zero shows each destination at once. The following table gives the durations of `NrSharedTokens.Duration`:

| Token | Duration | Use |
|---|---|---|
| `fast` | 100 ms | The colour of a press, and every effect in reduced motion |
| `normal` | 180 ms | The default effect |
| `enter` | 240 ms | A screen that comes in |
| `exit` | 160 ms | A screen that leaves |
| `fadeThrough` | 200 ms | A switch of tab |

The kit and Material controls use the same motion scheme. At full motion, controls use the fast Expressive spring, selections the default spring and sheets the slow spring. At reduced motion spatial transitions snap into place and colour changes remain brief. At zero scale both are immediate. Forward and back navigation move along the same horizontal axis in opposite directions, while a switch of tab fades through in place, as in Mihon. Progress indicators and skeletons animate only at full motion and stay still otherwise.

The reader uses `NrMotion` directly. Its selection toolbar and the reaction controls use the shared pop animation. The toolbar follows the selection with `followSpring`. A dismissed drag can return to rest with `returnSpring`, while list rows and headers share `settleSpring`. Keep the sequence of a feature’s actions with that feature and the animation specifications in the kit.

Discrete interactions have distinct tactile feedback in `NrHaptics`: a long press, a text handle crossing a word, a tick, the step of a stepped control, a refusal at the end of a gesture and a confirmation each map to a native feedback type, with a fallback on older versions of Android. The caller emits it at the transition, and ordinary tab navigation uses visual feedback only.

## The reader's ambience

The reader has its own ambience, independent of the theme of the app, and it is a setting of the account like the others. The following table gives the four reader themes of `ReaderTheme` (`core/preference/reader/ReaderSettings.kt`) and their colours (`core/designsystem/color/NrPigment.kt`):

| Reader theme | Identifier | Background | Text |
|---|---|---|---|
| **Clair** (the default) | `clair` | `#FDFDFD` | `#1A1A1E` |
| **Sépia** | `sepia` | `#F4ECD8` | `#433422` |
| **Sombre** | `sombre` | `#17171B` | `#D6D6DB` |
| **Noir profond** (OLED) | `oled` | `#000000` | `#BFBFC6` |

The identifiers are those the former web reader stored in the same field of the account. [Reading](../features/reading.md#reader-settings) lists the other settings of the reader.

## The web site

The public page of the web site wears the default theme of the app, in its light or dark version after the setting of the device, and offers no other. The tokens of `apps/web/src/styles/index.css` carry the names of shadcn and the values of the table of [Colour and depth](#colour-and-depth): `background` is the canvas, `muted` the subtle surface, `foreground` and `muted-foreground` the two inks, `border` the divider and `primary` the accent. As in the app, a large area is always neutral, and the accent goes to what a visitor can press.

The rift of the hero is the exception. It has tokens of its own, `rift` for its depth and `rift-lit`, `rift-plain` and `rift-shaded` for the faces of its wall, all taken from the blues of the same scheme. [The web site](../architecture/web.md#the-public-page) explains how the page draws it.

The admin space is a tool rather than a page to visit, and its look is its own: a neutral canvas, hairlines instead of cards, one blue for the drawings and the links, figures and dense tables over the whole width. Its tokens are the same names given other values under `[data-space='admin']` in `index.css`, light and dark, plus `sidebar`, `grid`, `series`, `series-past`, `success` and `warning`. Colour never stands alone: a change carries its sign, a count its words. It uses no chip, no coloured dot and no card. Its text is 13.5 pixels, set in Geist with the font of the system behind it.

## Debug catalogue

The debug application holds a catalogue of the kit, `com.novelrealm.mobile.app.catalog.CatalogActivity`, in the debug source set. Its settings control light or dark mode, movement and a compact width. The overview pairs a book grid with a day of reading history, and the family list opens interactive examples of the tokens, the controls, the frames and their states, the galleries adapted from Mihon and a discussion over sepia paper. The examples use local data and jackets of `res/drawable-nodpi`, two of which reproduce public-domain prints by Katsushika Hokusai: [The Great Wave off Kanagawa](https://commons.wikimedia.org/wiki/File:The_Great_Wave_off_Kanagawa.jpg) and [Fine Wind, Clear Morning](https://commons.wikimedia.org/wiki/File:%E3%80%8C%E5%AF%8C%E5%B6%BD%E4%B8%89%E5%8D%81%E5%85%AD%E6%99%AF_%E5%87%B1%E9%A2%A8%E5%BF%AB%E6%99%B4%E3%80%8D-South_Wind%2C_Clear_Sky_%28Gaif%C5%AB_kaisei%29%2C_also_known_as_Red_Fuji%2C_from_the_series_Thirty-six_Views_of_Mount_Fuji_%28Fugaku_sanj%C5%ABrokkei%29_MET_DP141062.jpg).

In **Boutons**, the editor examples show a labelled switch, an action enabled by that switch and a pill for use over a card.

In **États et annulation**, open **État de la liste** and choose **Messages et actions** to preview a brief message, a dismissible confirmation, a retry, an offer to add a novel and a system toast. The examples use the production controls with local state.

Each family is one `CatalogFamily` entry, declared in its own file of the `catalog*` packages of the debug source set, so a family owner can extend its example independently. The activity accepts the extras `dark` (boolean), `theme` and `pureBlack` (a palette and its black switch) and `page` (`overview`, `families`, `shell` or the title of a family). The shell page opens the real navigation of the app with the chosen preview palette, while the account keeps its saved appearance. For example, the following command opens the shell in dark mode with the Nord theme:

```bash
adb shell am start -n com.novelrealm.mobile/.app.catalog.CatalogActivity --ez dark true --es theme nord --es page shell
```
