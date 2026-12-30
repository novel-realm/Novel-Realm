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

A post uses 15/20 bold for the author, 13/18 for the time below the name and the action counts, and 16/23 for the words. The feed and the post page share these styles in `core/designsystem/theme/Typography.kt`.

Space follows the steps of `NrSharedTokens.Space`, from 2 to 48 dp. A page has 16 dp side gutters on a phone, 24 dp from 600 dp of available width and 32 dp from 840 dp (`NrLayout.pageGutter`). Grid covers use a 2:3 crop. The spacing names in `NrSpace` and `MaterialTheme.padding` share that scale. `NrShape` takes its corners from the same Material shapes as the theme. A sheet rounds its top corners only. A touch target is at least 48 dp.

## Android foundations

`NovelRealmTheme` resolves the account's mode, theme and motion into an `NrAppearance`, which its content receives and which the components of the kit take as their owner. It uses `MaterialExpressiveTheme` like Mihon. A banner can replace the palette through `SeedTheme` while keeping the parent typography, shapes and motion. Feature screens, shared views in `core/ui` and the app shell use the same controls. To add a variant, extend its family in `core/designsystem` and show it in the debug catalogue. Keep the behaviour specific to a book, account or discussion in its shared view.

The `tonal` package shares sRGB conversion and weighted hue selection between `SeedTheme` and quote cards. A theme uses a single CIE Lab seed and keeps the parent scheme for a nearly gray image. A card uses Oklab samples to choose two hues, then derives its grounds and ink. Its palette stays with the picture across changes to the app theme.

Run `node tools/ci/linters/jvm/check-feature-design.mjs --mode strict --base HEAD` from the repository root to check every feature for direct construction of the controls, colours, shapes and dimensions covered by the inventory. The Weaver check currently reports these calls for review. Its scope is `feature/`. Review shared views and the shell separately. A clean inventory cannot detect every control built with layout primitives. Inspect chains of clipping, backgrounds, touch targets and click handlers, especially when a screen assembles a button from an icon and a label. Check the semantics of each state before replacing such a control.

The kit lives in the subpackages of `core/designsystem/`, one family per package. Most of its components carry the `Nr` prefix, while those adapted from Mihon, such as the preference screens and the app bars, keep Mihon's names. The frame family is the centre: `NrScreen` draws a tab, a detail page, an immersive reader or a sheet body (`NrFrame.Tab`, `Detail`, `Immersive` and `Sheet`). Tabs and details use a fixed bar by default. A profile supplies `NrBarMode.OverCover` or `PastCover` as its banner scrolls under the bar. The immersive frame overlays its controls so that revealing them keeps the chapter in place, and the sheet frame fits its contents, opens partially or expands. The tab shell reserves the measured bottom bar and hands the remaining space to its destination, and content receives `PaddingValues` for the measured chrome, which a lazy list uses as `contentPadding`.

The frame also carries the state of a screen. Loading, empty, error and offline phases (`NrPhase`) share it, and a refresh with retained data leaves the list visible.

Use `namesAndOthers` from `core/designsystem/count` wherever a line names people or novels and counts the rest. It writes one name, two names, or one or two names and how many others, in the language of the app. Pass its result to the sentence as an argument, and let the plural of the sentence agree with the total. `pairOrFirst` picks the names for a line that gives both of two people and only the first of more, as the inbox does.

`compactCount` in the same package writes a public count, short from a thousand on. Use `NrRollingCount` for one that changes while the reader looks at it, such as the votes and the reactions: its digits roll up when it grows and down when it shrinks, and nothing shows at 0.

Use `onRunningLines` from `core/designsystem/excerpt` wherever only a few lines show words that a member wrote or quoted, such as a quote, a message or a bio. Their paragraphs then follow one another, so no line is spent on an empty one. `excerpt` also cuts them after a number of characters.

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

Use `NrSnackbarHost` for Material 3 snackbars. The default duration is short, subject to Android accessibility settings. Use `NrNotice.timeoutMillis` for a timed action such as the five seconds to undo a quote deletion. Android may extend this window for accessibility. A prompt that waits for a decision can opt into indefinite duration and an explicit dismiss button. Each pending operation has a distinct ID. Tapping the action completes that operation with `Performed`. Dismissal and expiry both return `Dismissed`.

A removal that offers **Annuler** (undo) hides its row at once and waits in `DeferredCommits`, which sends it when its notice ends. Such a notice carries `endsWithScreen`: `NrSnackbarHost` dismisses it when its screen is left or the app goes to the background, so the removal leaves the phone then. A screen that shows its own notices therefore needs no send of its own when it closes. A removal that already took something away, such as a message that waits for the network, passes `restore` to `stage`, which gives it back on **Annuler**. Give each page of a pager its own host, so that changing the page also ends the notices of the page left.

A gesture drawn before the server answers, such as a like, a vote or a spoiler mark, goes through `ImmediateGestures`. It ignores a second tap on the same item until the first one came back, then keeps the answer of the server or puts the item back and says why, even when the refusal comes after the screen stopped showing the item. When the answer is lost on the way, it sends the gesture once more before it puts the item back, since the server may have done the work.

### Menus and dialogs

Use `NrMenuButton` for standard overflow buttons and `NrMenu` for a custom anchor. Both use Mihon’s 196 dp text dropdown for ordinary actions, with an offset of 8 dp horizontally and -56 dp vertically. The kit owns placement, focus, checked state and destructive colours. Keep a preview panel for actions that need context and a full screen for large type or short windows. Use `NrConfirmDialog` for a destructive decision, with optional choices inside the same dialog. The content scrolls while the Material text actions stay in view. Use the error colour for a destructive action. A dialog to write in is an `NrWritingDialog`, which takes the width of the screen but for the two sides it is given.

On a hardware keyboard, Escape dismisses the top dismissible `NrSheet` in both bottom and centred layouts. Use `Modifier.nrOverlayFocus()` for floating actions in the same window as the page. It moves keyboard focus to the actions and keeps Tab and directional navigation inside the group. Use `Modifier.nrKeyboardTarget` to expose the existing actions of a custom touch target with a visible focus ring. Use `Modifier.nrFocusRing` on an existing focus target that has no indication. The reader groups the selection toolbar and handles and uses a separate group for the quote card, whose width is capped at `NrLayout.sheetWidth`.

`NrFocusMenu` lifts a preview between quick reactions and the menu of actions. Keyboard focus skips the dimmed background and the preview, including any buttons inside the copied message. The arrows move between the reactions and the menu. When restoring an open menu, the kit shows the preview in place without replaying the lift.

Show a sheet through `NrSheetPresence` whenever code can close it: a button, a choice, a state that ends. It keeps the last content on screen until the sheet has slid away, and gives it an `NrSheetExit`. `close()` tells the screen at once and lets the sheet slide away behind the next page; `leave()` slides it away first, as Back does. Use `NrSheetSteps` when a choice leads to another step of the same task: the contents fade into each other and the sheet takes the height of the new one, instead of closing for another to open. A sheet never hides the status bar.

Use `NrSheetActions` inside an untitled `NrSheet` for the handle and scrollable 56 dp menu rows. Its optional header holds the recipients and divider when sharing a quote. `RecipientCell` in `core/ui/sendto` uses `NrAvatarCell` for both a button in the share sheet and a checkbox with delivery status in the send grid. The buttons are 78 dp wide at normal text size, with a 64 dp face and a Meta label 6 dp below it. At larger sizes the row scrolls horizontally.

Set `handled` in the `NrSheetSpec` of a tall list of pictures, as the styles and the paintings of La Forge: the handle stands over the title, which lines up with the first picture.

Use `NrSheetForm` inside an untitled `NrSheet` for a grid between a header and an optional footer. The grid scrolls within the remaining height. When the keyboard leaves too little space, the whole form can scroll so the fields and actions keep their height. Use `NrSheetTitle` for the standard title and close button or `NrSheetHeader` for custom actions. The actions move below the title if sharing a line would cut off its text.

For a form that changes windows, keep the draft and `rememberFieldFocus` above the sheet. Bind each editor with `Modifier.nrFieldFocus` and its `NrSheetField` key. The attachment drawer and the send form keep the active editor when a resize replaces the window or lazy grid. A bottom sheet resumes its content once it is in place. A field that opens the keyboard through `nrFieldFocus` or `FocusWhenResumed` waits until then so Back closes the keyboard first.

Use `NrCoverBar` in `core/designsystem/appbar` over a scrolling cover. The bar starts clear, fills when the list moves and shows the title after one bar height. The novel and post pages pass the same list state to the bar and the content. A fixed side-by-side layout omits the list state and keeps the title visible.

Use `Modifier.readWhenReady` to focus text when an overlay has entered or to return to the paragraph that opened it. The reader waits for the quote card to settle before requesting focus and exposes dismissal on the words. A heart that opens a list of likes and a message badge that opens a list of reactions use the modifier and opening action of `rememberSheetAnchor` to return focus when the sheet closes.

The selection bar accepts menu actions directly. In the library it replaces navigation and waits 300 ms for the navigation bar to leave, as in Mihon. Chapter actions expand from the bottom immediately. When motion is reduced or disabled, both bars appear immediately. Holding an action reveals its label for one second or longer if requested by Android accessibility settings.

Choose the text role with `NrTextRole`. `NrText` preserves links and spans in annotated text and marks heading roles for accessibility. Use `NrInlineField` for search, notes, posts and messages embedded in another surface. The message overload keeps the selection and input method composition in the caller's draft. Use `NrTextField` for labelled form fields. `NrSlider` and `NrSeekBar` share keyboard and accessibility actions with the platform controls.

Use `NrSpace` for spacing and the named dimensions of the relevant family for covers, touch targets, reader margins and reaction cells. A surface normally takes a role from `NrSurfaceRole`. A custom surface supplies both background and foreground in `NrSurfaceTint`. `Modifier.overlapping(by)` lays a piece over the foot of the one above it, as the avatar of a profile on its banner and the reactions of a message on its bubble, and `Modifier.ringed(color)` cuts a round piece out of what it covers with a ring in the colour of the page. Fixed colours for artwork and masks live in `NrPigment`, and the four reader palettes live in `NrPaper`. The reader uses `NrColors.selectionOn` for the highlight and its handles. It keeps the accent at 34% opacity unless the highlight disappears into the paper or the text falls below 4.5 to 1 contrast. In either case the paper’s own ink replaces the accent.

Use `NrLayout.rowPadding` for standard rows and the actions immediately above or below a list. Settings items share their own inset. A tappable card can supply a `clickLabel` through `NrSurfaceSpec` so its visible content and accessible action share one target.

| Interaction | Kit component |
|---|---|
| Labelled tool in a composer | `NrToolButton` with a null `checked` value for a button or a Boolean for a switch |
| Action over a picture or quotation | `NrPillButton` with `NrPillStyle.Overlay` for a label or `NrMediaButton` with `NrMediaPlacement.Thumbnail`, `Grid` or `Card` for a corner icon with a 48 dp target |
| Choose a profile accent or the banner | `NrSwatch` with a palette behind its content and `enabled = false` while saving |
| Named actions laid over the passage they act on | `NrActionPill` with an `NrPillItem` for each, the main one `highlighted` |
| Open a conversation profile or the next chapter | `NrSurface` with the action label and the appropriate palette |

`NrActionPill` in `core/designsystem/actionpill` is the thin bar the reader shows above a selection. It is 56 dp high: 4 dp all around its 48 dp touch targets, of which a press lights 40 dp. The names fit the width given to the pill: its sides tighten first, then the names move under their icons, then each action takes its own line, so that a name shows whole on a 320 dp phone with text at twice its size. The caller chooses the place and the width. A `note` appears under the actions, such as the reason one of them is refused.

Around the frame, the other families group by purpose. Actions are `NrButton` (primary, secondary, tonal, text and destructive), `NrIconButton` with its checked state, pills, choice rows and segments, menus and the long-press lift; buttons keep their accessible name while busy. Content is drawn by `NrText`, `NrIcon`, `NrSurface`, avatars, badges, rows, grids, charts, skeletons and the spoiler veil. Fields, editors and the preference screens adapted from Mihon serve the settings and the composers, and bars, tabs, pagers and sheets build the chrome. Book identity, account identity and discussion belong to the shared components of `core/ui`, which [The Android app](../architecture/mobile.md#the-shared-core) describes.

The brand family, `core/designsystem/brand`, draws the logo inside the app. `NrQuill` is the quill of the launcher icon, framed alone in `res/drawable/ic_quill.xml` and tinted with the accent of the theme, so that it follows every palette where the launcher keeps its own blue. `NrBrandLockup` sets it above the wordmark, in the heaviest weight of the system font drawn tight, and above a tagline in spaced capitals, as the banner of the project does. Without a session, the app opens on it alone, above the way to the sign-up and to the sign-in (`feature/auth/stage/AuthBrandPage.kt`). `NrBrandTitle` gives those two pages their title in the letters of the wordmark; their fields hang from the top and never move, while their action rests on the keyboard (`feature/auth/form/AuthLayout.kt`).

### Profile alerts

On a member’s profile, `NrOutlinedIconButton` and the compact `FollowPill` use 40 dp outlines with 48 dp touch targets. The bell uses `NrGlyphs.AlertsOn` and `NrGlyphs.AlertsOff`. The alert sheet uses `NrRadioRow` with a prominent `NrChoiceRow` for its 16 sp title, 14 sp description and 22 dp radio mark. The same row grows when its text wraps.

### The card editor

The editor and the catalogue share the dimensions of the tool panel in `NrEditorGeometry`, the preview corners in `NrShape.editorPreview` and the tile, menu and dialog sizes in `NrTileSize`. The dock takes its label height from `Typography.toolName`.

A screen that is always dark, such as the editor of a card, stands in `NrDarkRoom`. The room uses the dark side of the member’s theme. Its default ground is a third darker than the page. The image gallery uses black and the card viewer leaves the ground transparent so the card can move between screens. What is chosen there wears the accent at 29% over that ground, through `secondaryContainer`, so that the Material controls of the room follow. It also asks for light icons on the bars of the phone. Never write a colour of a room as a literal: every one of them comes from the palette.

| Piece of an editor | Kit component |
|---|---|
| The tools at the foot of the screen, each an icon over its name | `NrToolDock` |
| The pages of a tool, then what a card shows or leaves out | `NrToolChips` and `NrToolToggles` |
| A choice shown by its picture, in a row | `NrTile` in a `NrTileRow`, at a size of `NrTileSize` |
| The typefaces, each in its own letters | `NrFontTiles` with optical sizes from `NrFontSampleSize` |
| A value on a line, with its name and what it reads | `NrToolSlider` |
| One place among a few, or settings that are each on or off | `NrToolSegments` and `NrToolSwitches` |
| A colour, and the way to any other | `NrColorRow` and `NrColorPicker` |
| Undo and redo, a line of help, a few words to add | `NrHistoryPair`, `NrHelpLine` and `NrNoteField` |
| What a finger holds on the card, and the middle of the card | `Modifier.nrBounding` and `Modifier.nrCentreGuide` |
| A picture larger over its actions, after a long press | `NrFocusCard` |
| The two actions of a finished card | `NrPillPair` with `NrPillStyle.Glass` and `NrPillStyle.Accent` |

A slider and the picker call `onChange` for each value under the finger and `onSettle` once it has left, so that a whole slide is one step to undo. Keep the `NrHsv` of the picker in the state of the screen rather than its colour: a grey has no hue of its own, and the picker would lose the one it stood on. The ring and the guide line read their state while drawing, so a card follows a finger without composing anything. Give them a lambda and hit the handle with `NrBounding.holdsHandle` from the one pointer input of the card. The dock, the toggles, the switches and the typefaces take a plain list, which Compose compares by instance: remember it, or the whole row composes again at each value of a slider beside it.

A tile that is chosen passes `chosen`, and one that acts leaves it null: a screen reader then hears a button rather than a choice. `NrTileRow` tells the place of each tile among the others. The labels of the dock and of the segments shrink together when one does not fit, and `NrToolSlider` moves its slider under its name above 140% of text size. Two values that go together share a line with `paired`, each slider under its own name. `NrPillPair` puts its two actions one over the other when a label would be cut. A `NrPillSize.Bar` pill with an icon keeps the icon alone when the width it is given does not hold its label, which a screen reader still reads.

### Feed posts

`PostArticle` in `core/ui/activity` draws a whole post, including the divider. Give it `ArticleEvents` with an `open` callback for the feed. Omit that callback on the post page to show the full text. Supply `member` for mention links. A long press on the author’s own caption opens the same actions as the feed. Other captions allow selection. Use `AuthorPostSheet` from `core/ui/postmenu` for the author’s actions in the feed, on the post page and in profile activity. Its menu rows set `NrMenuItemSpec.labelRole` to `Body`. Other menus inherit the label style of the container. The list keys each row by post id. The header and the arrivals pill read scroll offsets during placement so the posts do not depend on the header position.

The 40 dp avatar, name and time sit 14 dp from the top. Words and attachments span the width inside 16 dp margins. The book heading follows the caption and precedes any review text. A quote uses its printed card in place of the book heading. The card, photo grid and GIF reserve their height before the images arrive. The GIF uses its supplied ratio between 1:2 and 3:1, or 4:3 without dimensions. A feed row with a cover keeps its drawing in a graphics layer during scroll if it is at most as tall as it is wide. Taller rows avoid allocating that extra texture.

Use `NrActionPlacement.Post` and `NrActionPlacement.Reply` from `core/designsystem/social` with `NrSocialAction` and `NrHeart`. They pair a 20 dp icon and a 13 sp count on the post, or an 18 dp icon and a 12 sp count under a reply. Both use `compactCount` from `core/designsystem/count`. TalkBack gets the full count and the heart’s checked state. Pass `onShowLikes` on `ArticleEvents` and `DiscussionEvents` to receive the post or comment id and count on a long press. Only an enabled heart with a positive count offers that action. The list it opens and the list of emoji reactions draw their members with `ReactorRow` and their loading and failure with `ReactorsContent`, both in `core/ui/comment/reaction`.

Use `rememberLikeGesture` and `Modifier.likeGestures` on the open article and each live comment. Pass the gesture’s burst counter to the row. Use `likeAction` on the words of an unliked post or reply to offer the same add-only gesture to a screen reader. A new like scales the small heart for 250 ms. Each double tap plays a 450 ms burst centered on that heart, even if it was already on. Reduced motion skips both animations. On a post, `ThreadFeedback.Hearts` pairs the reply and heart with 14 sp text on a 20 sp line and 32 dp faces on nested replies. Chapter and passage threads keep their reading colours, thumbs and emoji controls.

The action row reserves 48 dp targets for replies, heart, send and share. Behind a veil the heart is disabled and the last two slots remain empty. The body expands in place on reveal. The profile’s **Activité** timeline uses `PostBody` and the compact `PostBookCard` inside its rail.

The post components take a `PostDisplay` from `asArticle()` in `core/data/card/shown`. It pairs the post with the same passage and image as the viewer. `CompactPost` in `core/ui/activity` draws the author, time, up to three lines of caption, book and attachments in a message. Tapping the quote image opens the card and tapping the rest of the post opens the post. The feed, messages, profile, quote drawer and composers use `CardPicture` in `core/ui/card/picture` for sizing, loading and accessible text. The image loader tries the print first, then a plain card on the cover or a painting. A fixed cell shows the whole card over a blurred background when the proportions differ.

### Shared books and attachments

`BookBackdrop` in `core/ui/bookcard` puts a cover behind any block. The content sets the size. Use `BookSurface.Novel` for the novel page, `Post` for the whole post including the last 46 dp of plain background under its actions, `Composer` for the expanded editor or `Message` inside a clipped card. The dark opacities are 20%, 30%, 36% and 42% respectively. `Quote` uses the post treatment on the sheet colour. Light mode uses 20% throughout. In dark mode, `Bitmap.softenedIfLight` dims almost white covers to keep small pale words readable. A missing cover leaves the surface plain. All surfaces share a small blurred copy in the [image cache](../architecture/mobile.md#offline-and-cache).

`NrActionRow` in `core/designsystem/row` divides a surface into weighted buttons with a label and an optional icon. It stacks the buttons when the labels would no longer fit. In a short panel it first reduces the horizontal padding and distributes the width by the measured labels and icons. The reader uses it below the cover and up to three lines of Spectral in `ReaderQuoteCard`. A short window limits the preview to leave room for the passage. When the whole passage cannot fit above the card, the reader keeps its last line in view.

`BookHeading` takes a `HeadingBook` and a `BookPlacement`. The model names the book, its cover and author, an optional chapter line and the rating when there is one. The `heading` mappers of posts and messages take the current veil reason. A chapter behind a veil shows its number alone, or the unread label when its source has no number. Pass the same reason to the body and the heading. A review keeps its stars whenever the rating is available.

| Placement | Cover in dp | Line under the title |
|---|---|---|
| `Post` | 84 by 122, or 60 by 87 for a chapter | Author with the person glyph, stars for a review and the library action, or a chapter with the accent dot |
| `Composer` | Same as a post | Author and **Roman entier** or the chosen chapter with a chevron, or author and stars for a review. A separate cross removes the attachment |
| `Message` | 54 by 78, 46 by 67 for a chapter, 40 by 58 when `embedded` | The same information as a post with the shorter **Ajouter** button |
| `Inline` | 36 wide | Compact text for a `BookCardFrame` that opens with a single tap |

`BookLibraryButton` in `core/ui/favorite` takes either `BookLibraryAction.InLibrary` for the quiet label or `Add` for the outlined action. The latter uses `NrPillStyle.AccentRing` and allows the label to wrap at large text sizes. The [library action](../architecture/mobile.md#the-shared-core) supplies the state, dialogs and navigation.

`AttachmentLine` in `core/ui/attachment/line` shows an item in the small composer (`Bubble`) or above a message (`Message`). A book can carry a chapter picker or stars. A quote shows a thumbnail beside the novel and chapter. A GIF uses the same still and animation policy as a comment. Taking back an unsent post shows its author and a removal button on the same line. The photo overload takes ordered `PhotoAttachment` values, returns the index of the photo removed and can offer a tile to add another. A chapter choice, a cross and a photo removal each have their own accessible target. Omit the removal callback for a fixed attachment. The full bubble and the feed share `PostGif`.

### Spoilers and the composer

`NrSpoilerToggle` in `core/designsystem/veil` shows a crossed eye with an optional label. In discussions, `NrSpoilerStyle.Comment` keeps the eye open until the author marks the comment. The checked state lights it in the accent colour and is announced by the control. The composer owns the value. `NrVeilUiState` resolves the reader's side. The author sees their own item. For anyone else the server's `spoilerHidden` takes priority until the content arrives, then a local `spoiler` lasts until `revealed`. Give the resulting `reason` to `NrSpoilerLine` for **Au-delà de votre lecture · Afficher** or **Spoiler · Afficher**. A null reason shows the item.

`NrComposerShape` in `core/designsystem/shape` starts at fraction 0 as a 56 dp disc with a point at the lower trailing edge. At 1 it is a round-ended bar. Give it the same fraction as the width change and leave room for the point to project 2 dp. The point follows the layout direction. Centre a 32 dp `NrQuill` in the disc and give the opening action its accessible name.

Use `rememberDrawerKeyboard` in an editor that opens a separate search window. Apply `Modifier.drawerKeyboardPadding(inset)` before the usual system insets and pass `inset.intValue > 0` to `rememberKeyboardOpening` for the quick emoji row. Both retain their place until the editor regains its keyboard.

The post bubble uses one progress value for the disc, bar, writing and full stops. The feed supplies the disc’s position above the tab bar or snackbar. While the disc is closed, a small graphics layer holds the quill and the shadow of its pointed outline so scrolling can reuse them. The editor follows the safe drawing insets and stays 8 dp from the edges and keyboard. While it owns the keyboard, `NrFrame.Tab.keyboardOverlay` keeps the tabs behind it at their original size. A drag or predictive back can interrupt the motion. Reduced motion moves directly to the selected stop. Place `InlineMentionSuggestions` above the tools in either size. For an edit, use `ComposerContextBar` without an icon above the editor and give its cross the cancel action.

Use `NrGlyphs.Novel` for the open book in the novel picker action, `NrGlyphs.QuoteCard` for all that dresses a quote and `NrGlyphs.Restore` for words put back as they were. Use `NrIconButton` for compact tools and `NrToolButton` for tools with names. The `highlighted` flag colours an action that has an attachment. Reserve `checked` for a switch such as `NrSpoilerToggle`. The tools scroll horizontally when they need more room, keeping **Publier** accessible. `NrCharacterRing` appears for the last 100 characters.

## Movement and touch

Attach `Modifier.nrQuickScroll` from `core/designsystem/hidingheader` to a scrolling page to dismiss controls on a quick drag or fling in either direction. Set `enabled` while the controls are visible and leave the modifier in place so the drag continues after dismissal. It observes the vertical distance the page actually travels between frames and calls back above 1,860 raw pixels per second. It consumes no movement and ignores programmatic positioning and pulls against the ends of the list.

Use `NrImmersiveBar` in `core/designsystem/frame` with `NrBarEdge.Top` or `NrBarEdge.Bottom`. Each bar slides its own height in 200 ms and fades in 150 ms. The quote card uses the same `NrBarEdge.Bottom.exit` with enough travel to clear its bottom margin. With reduced or disabled motion the change is immediate. The bar applies `Modifier.nrImmersiveBarPadding` after the background so it extends behind the system bars and camera cutout throughout the transition. The frame keeps banners and notices within the safe area even when the bars leave.

The bars of the phone have one owner, `NrSystemBars` in `core/designsystem/surface`. The theme of the app asks for dark or light icons, then each screen with a paper of its own while it shows, and the last to ask wins. `NrBarsLook` also says which bars a screen hides. A screen that is always dark stands in `NrDarkRoom`, which calls `NrDarkSystemBars()` for it. Call `NrSystemBars` for another look. The reader asks from its own lifecycle, so its bars wait until the page has settled, and it keeps them until it has left, so they stay hidden while one chapter replaces another. `AppBarsEffect` of the root asks for those of the app again as soon as another screen comes in. Never save what a screen finds to put it back later: two screens overlap during a navigation, and a chapter opened from another one would leave the whole app without its bars.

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

The line under a saved quote uses the ink of the selected paper at 36% opacity. Its thickness is `NrLayout.hairline` and its top sits 5 dp below each baseline of a text of 17 sp, in proportion under any other size, so that it never crosses the tails of the letters.

The identifiers are those the former web reader stored in the same field of the account. [Reading](../features/reading.md#reader-settings) lists the other settings of the reader.

## The web site

The public page of the web site wears the default theme of the app, in its light or dark version after the setting of the device, and offers no other. The tokens of `apps/web/src/styles/index.css` carry the names of shadcn and the values of the table of [Colour and depth](#colour-and-depth): `background` is the canvas, `muted` the subtle surface, `foreground` and `muted-foreground` the two inks, `border` the divider and `primary` the accent. As in the app, a large area is always neutral, and the accent goes to what a visitor can press.

The rift of the hero is the exception. It has tokens of its own, `rift` for its depth and `rift-lit`, `rift-plain` and `rift-shaded` for the faces of its wall, all taken from the blues of the same scheme. [The web site](../architecture/web.md#the-public-page) explains how the page draws it.

The admin space is a tool rather than a page to visit, and its look is its own: a neutral canvas, hairlines instead of cards, one blue for the drawings and the links, figures and dense tables over the whole width. Its tokens are the same names given other values under `[data-space='admin']` in `index.css`, light and dark, plus `sidebar`, `grid`, `series`, `series-past`, `success` and `warning`. Colour never stands alone: a change carries its sign, a count its words. It uses no chip, no coloured dot and no card. Its text is 13.5 pixels, set in Geist with the font of the system behind it.

## Debug catalogue

The debug application holds a catalogue of the kit, `com.novelrealm.mobile.app.catalog.CatalogActivity`, in the debug source set. Its settings control light or dark mode, movement and a compact width. The overview pairs a book grid with a day of reading history, and the family list opens interactive examples of the tokens, the controls, the frames and their states, the galleries adapted from Mihon and a discussion over sepia paper. The examples use local data and jackets of `res/drawable-nodpi`, two of which reproduce public-domain prints by Katsushika Hokusai: [The Great Wave off Kanagawa](https://commons.wikimedia.org/wiki/File:The_Great_Wave_off_Kanagawa.jpg) and [Fine Wind, Clear Morning](https://commons.wikimedia.org/wiki/File:%E3%80%8C%E5%AF%8C%E5%B6%BD%E4%B8%89%E5%8D%81%E5%85%AD%E6%99%AF_%E5%87%B1%E9%A2%A8%E5%BF%AB%E6%99%B4%E3%80%8D-South_Wind%2C_Clear_Sky_%28Gaif%C5%AB_kaisei%29%2C_also_known_as_Red_Fuji%2C_from_the_series_Thirty-six_Views_of_Mount_Fuji_%28Fugaku_sanj%C5%ABrokkei%29_MET_DP141062.jpg).

In **Partages** (route `sharing`), try the headings, chapter picker, library button, removable attachments and spoiler controls in either theme. The catalogue uses local sample books and shows a plain quote through `CardPicture`. It shows the composer shape closed, halfway open and fully open.

In **Boutons**, the editor examples show a labelled switch, an action enabled by that switch and a pill for use over a card.

In **Éditeur de carte** (route `editor`), the pieces of the card editor stand where the editor puts them: each tool of the dock opens its panel, the plus in the row of colours opens the picker, a long press on a style opens its actions, and **Enregistrer** shows the card alone.

In **États et annulation**, open **État de la liste** and choose **Messages et actions** to preview a brief message, a dismissible confirmation, a retry, an offer to add a novel and a system toast. The examples use the production controls with local state.

Each family is one `CatalogFamily` entry, declared in its own file of the `catalog*` packages of the debug source set, so a family owner can extend its example independently. The activity accepts the extras `dark` (boolean), `theme` and `pureBlack` (a palette and its black switch) and `page` (`overview`, `families`, `shell` or the title of a family). The shell page opens the real navigation of the app with the chosen preview palette, while the account keeps its saved appearance. For example, the following command opens the shell in dark mode with the Nord theme:

```bash
adb shell am start -n com.novelrealm.mobile/.app.catalog.CatalogActivity --ez dark true --es theme nord --es page shell
```
