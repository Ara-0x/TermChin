# UI architecture — Aurora design system & UDF/MVI presentation layer

This document explains how screens in TermChin are structured today: the visual
system (`ui/theme/Aurora.kt`) and the unidirectional state/event layer
(`ui/mvi` + `ui/presentation`). Both are additive: Room schema, backups,
imports/exports, reminders, widgets and "Open with TermChin" behaviour are
unchanged.

## 1. Aurora visual system

Aurora is a soft, layered look built on top of the existing Material 3 colour
palettes. It never replaces semantic colour roles with raw decoration:

- **Text, icons and controls** keep using `MaterialTheme.colorScheme` roles so
  light/dark palettes stay WCAG AA. `AppThemePaletteTest` still enforces
  achromatic chrome (chroma ≤ 6), chromatic accents (chroma ≥ 30), hue
  separation (≥ 20°) and contrast.
- **Atmosphere lives in backgrounds, borders and decorative accents**:
  - `AuroraBackground` paints the soft multi-stop page backdrop behind the whole
    app shell (`MainActivity`).
  - `AuroraTone` (`Glass`, `Hero`, `Accent`, `Danger`, `Quiet`) selects the
    tint, border and shadow preset for `AuroraCard` / `AuroraSurface`.
  - `auroraAccentBrush()` / `auroraSoftBrush()` provide directional gradient
    brushes for progress bars, accent rails and indicators.
  - `AuroraIconBadge` gives section icons a tinted rounded container;
    `AuroraSectionHeader` pairs badge + title + optional action.
  - `AuroraTokens` centralises radii, spacing, border alphas and elevation so
    new UI reads from one scale instead of ad-hoc literals.

### Surfaces

`AuroraSurface` is the drop-in replacement for `Surface`:

- **Full-card shapes** (`CardShape`, `HeroShape`, `PlannerShape`, checked by
  `isCardShape`) render the Aurora glass gradient, hairline border and soft
  shadow.
- **Compact shapes** (chips, rows, inputs, `CircleShape`) delegate to stock
  Material `Surface` so contrast and ripple behaviour stay predictable.
- A caller-supplied `border` is preserved verbatim.
- Clickable and non-clickable overloads exist; the clickable one accepts an
  optional `MutableInteractionSource`.

`AuroraCard` bundles the same surface with a default 14 dp content padding for
the hero/dashboard cards. `Theme.kt` wires `TermChinShapes` so components share
the shape scale (`CardShape`, `RowShape`, `ControlShape`, `ChipShape`,
`MicroShape`, `PillShape`).

### v3 "Lumen" refresh

The current visual pass tightens Aurora into a premium dark-plum / charcoal
look with a soft pink → magenta → violet hero gradient:

- `AuroraTone.Prism` is the gradient hero treatment (`lumenHeroBrush`), with
  `AuroraOnPrism` white ink propagated via `LocalContentColor`. It is used for
  the main Home `OverviewCard`, planner results and summary heroes.
- `AuroraTone.Glass` renders an opaque surface with a soft light shadow (or a
  dark vertical highlight wash) and a gradient hairline border; `AuroraCard`
  enforces the correct ink per tone. `Accent`, `Danger` and `Quiet` remain
  borderless tonal fills.
- `Modifier.lumenCanvas()` paints the charcoal/plum page backdrop behind
  scrolling screens.
- Shape tokens grew for a softer feel (Card 24 dp, Hero 28 dp, Row 16 dp,
  Pill fully rounded). The bottom bar is a floating glass capsule, dialogs and
  sheets use 28 dp shapes with `surfaceContainerHigh`, and section headers use
  icon tiles with ExtraBold titles.
- Typography uses static Vazirmatn weights (Regular → ExtraBold) from
  `Type.kt` for sharper hierarchy.
- The Home hero includes a **Semester Timeline Progress** panel computed from
  `AppPreferences.semesterStartEpochDay`, `AppPreferences.semesterWeeks` and
  today's Jalali date over the configured semester length (1–30 weeks, default
  16): animated ring + bar, week X of N, elapsed/remaining weeks and days,
  start/end dates, before-start countdown, completed state and a "not
  configured" state linking to Settings. The pure calculation lives in
  `HomeDashboard.kt` (`semesterTimeline(...)`) and is unit-tested.

### Settings control center

`SettingsScreen.kt` is an adaptive personal control center instead of one long
scroll:

- **Eight categories, one panel at a time**: حساب کاربری، ظاهر و شخصی‌سازی،
  تنظیمات آموزشی، برنامه و یادآوری‌ها، اعلان‌ها، حریم خصوصی و امنیت، مدیریت
  داده‌ها، درباره ترم‌چین. A Prism profile summary sits under the page header
  (initials avatar, name/major/semester, current week/parity, credit target,
  term length, local badge).
- **Adaptive navigation** via `BoxWithConstraints`: at `>= 840.dp` a
  right-side sidebar (search + category list) and a dedicated panel column are
  composed; below that, category chips scroll horizontally above the panel.
  Only the selected category panel is composed, so off-screen sections cannot
  leak semantics or cost work.
- **Settings search** filters categories by normalized title, subtitle and
  keywords (Persian/Arabic normalization, ZWNJ/space-insensitive, all query
  tokens must match). An active query auto-selects the first matching category,
  shows an empty state with a clear action, and clicking a category clears the
  query.
- **Real controls only**: account edits name/major/semester/credit target
  (10–30); appearance exposes the three theme modes and eight palettes with
  immediate persistence; academic settings configure term start, first-week
  parity, term length (1–30 weeks, driving Home progress and the attendance
  horizon) and the global absence limit (0–20, never mutating records or course
  overrides); schedule/reminders and notification panels expose only existing
  features (Thursday visibility, timetable density, optimization preference,
  lead time 10/15/30, master opt-in, real notification channels and widgets);
  privacy states the local-only facts honestly; data keeps JSON/CSV/portal
  import, ZIP backup/restore, JSON/CSV export, schedule share/clear and
  advanced selective deletion; about reads real `BuildConfig` metadata and
  project links.
- **Feedback and safeguards**: immediate controls save through DataStore and
  show a transient `ذخیره شد` pill only for user-initiated writes (initial
  load, restore and external changes do not flash it); multi-field dialogs in
  `SettingsDialogs.kt` save explicitly, disallow outside-click dismissal and
  validate input before emitting; reset-preferences, clear-schedule, restore
  and delete actions are gated by confirmation dialogs; the message banner has
  its own dismiss action.
- **Schema/backup compatibility**: `semesterWeeks` is stored in DataStore
  (`semester_weeks`) and serialized in ZIP backups; legacy backups without the
  field restore to 16 weeks and out-of-range values normalize to 1..30.

### Hybrid Attendance Management System

Attendance combines **auto-generated course sessions** (derived from the weekly
timetable inside the `semesterWeeks`-week semester window starting at
`UserPreferences.semesterStartEpochDay`; default 16 weeks / 112 days, clamped
to 1–30) with **manual / retroactive attendance
records**. Sessions themselves are never stored: only deviations are persisted
(`attendance_session_states` for cancellations/notes, `attendance_records` for
attendance decisions with a `createdAt` audit time separate from
`dateEpochDay`).

- **Pure engine** (`engine/AttendanceEngine.kt`): `generateSessions`,
  `buildOverview`, `analytics`, `simulate`, `sessionsInJalaliMonth` and
  `AttendanceReminderPolicy` are the single source of truth for every number on
  the Attendance screen, the Home summary and the simulator. Occurrence ids are
  `sectionId:dateEpochDay:startTime`, so a repeated mark updates one record and
  a changed timetable keeps old recorded sessions visible as synthetic rows.
- **Business rules**: unrecorded past sessions stay «ثبت‌نشده» and are never
  treated as absences; future and cancelled sessions are excluded from stats and
  percentages; percentage denominator = recorded decisions only (present,
  absent, late, excused); late counts as present and excused stays outside the
  absence limit by default, overridable per course. A missing or non-positive
  limit means "limit not set" (`AttendanceLimitState.NOT_CONFIGURED`) and never
  invents a number.
- **Persistence**: Room v8 (`MIGRATION_7_8`) adds
  `attendance_records.createdAt`, `attendance_session_states` and
  `attendance_policies`. Per-course policy overrides inherit null fields from
  the existing global `absenceLimit`; all three are included in full backups and
  restored transactionally with id remapping. Older archives without those
  fields still import unchanged.
- **Dashboard** (`ui/screens/AttendanceScreen.kt`): Prism hero with overall
  percentage ring and held/present/absent/late/excused/unrecorded counters,
  non-intrusive reminders (respecting `notificationsEnabled`), today's quick
  actions, the «جلسات ثبت‌نشده» backlog (newest first with direct record), the
  recorded-status distribution chart (excludes Not Recorded and Cancelled),
  course cards (color identity, percentage, counters, progress bar, limit
  state, pending count), the pure absence simulator (never writes records) and
  collapsible analytics (weekly trend, course comparison, absence/late shares).
- **Course detail**: Prism summary with limit usage (max, used, remaining, %,
  warnings near/reached/exceeded), a Jalali monthly calendar
  (`sessionsInJalaliMonth`) whose days show per-status dots and open the
  session sheet, and chronological editable history with session date, status,
  notes and creation/edit timestamps. The policy sheet inherits global settings
  or saves a per-course limit (0 = not set), late and excused rules.
- **Shared recording sheet** (`ui/components/AttendanceSheet.kt`) is reused by
  Home, Schedule and Attendance: one shared bottom sheet reports/edits any past
  session retroactively, supports an optional note, cancels/restores a session
  (cancelling removes its record so it can never count as absence) and confirms
  actions through the existing snackbar API.
- **Home summary** (`ui/components/AttendanceSummaryCard.kt`) receives the
  optional `AttendanceOverview`: it keeps its legacy snapshot-only behavior and
  texts, and adds overall percentage, pending notice and per-course
  percent/pending/limit state when the overview is supplied.

### Migration rule

Screens should not build raw `Surface`/`Card` cards anymore. Use `AuroraSurface`
(or `AuroraCard` for primary dashboard cards). Keep stock Material `Surface`
only for non-card rows/pills where a flat role-coloured background is intended.

## 2. UDF/MVI presentation layer

Each feature screen has a small contract and the ViewModel exposes one state
flow + one event sink:

```
ui/presentation/<feature>/<Feature>Contract.kt
    data class <Feature>UiState(...) : UiState        // immutable snapshot
    sealed interface <Feature>Event : UiEvent         // user intents

CoursePlannerViewModel
    val <feature>UiState: StateFlow<<Feature>UiState> // combine(...).stateIn(WhileSubscribed(5000))
    fun on<Feature>Event(event: <Feature>Event)       // maps event → existing action

ui/screens/<Feature>Screen.kt
    @Composable fun <Feature>Screen(viewModel, modifier) {
        val state by viewModel.<feature>UiState.collectAsStateWithLifecycle()
        <Feature>Content(state, viewModel::on<Feature>Event, modifier)
    }
    @Composable internal fun <Feature>Content(state, onEvent, modifier)
```

Key points:

- **`*Content` is pure UI.** It takes state + `onEvent`, never a ViewModel, so
  it can be previewed, screenshotted or tested with any state snapshot.
- **The wrapper is thin.** `<Feature>Screen` only collects the flow and forwards
  events; existing tests and screenshot harnesses that call `Screen(viewModel)`
  keep working unchanged.
- **UI-only local state stays local.** Dialog visibility, search text fields,
  scroll state, expanded sections and similar ephemeral state remain
  `remember`ed inside `*Content`; only durable domain data goes through the
  contract.
- **Pure queries may read state.** For example conflict previews in group
  pickers use `ScheduleEngine.findConflictWithCurrent(candidate, state.enrolledSections)`
  instead of calling back into the ViewModel.
- **Effects/actions are unchanged.** Event handlers call the exact same
  ViewModel methods as before, so persistence, error messages and tests are
  preserved.

### Base types

`ui/mvi/Mvi.kt` defines the marker interfaces `UiState`, `UiEvent`, `UiEffect`
and the optional `MviStore<S, E>` contract. The current screens use the
StateFlow + event-sink style above; `MviStore` is available for features that
need an encapsulated store later.

### Features covered

Contracts exist for: app shell (`presentation/app`), home
(`presentation/home`), add course (`presentation/addcourse`), courses
(`presentation/courses`), schedule (`presentation/schedule`), documents
(`presentation/documents`), attendance (`presentation/attendance`), passed
courses (`presentation/passedcourses`), academic records
(`presentation/records`), end term (`presentation/endterm`) and settings
(`presentation/settings`).

#### Smart Schedule Builder (`presentation/schedule`)

- **Screen composition**: `ScheduleScreen.kt` owns the responsive shell
  (`BoxWithConstraints`; single column below 840 dp, comparison/preview
  two-column at `>= 840.dp`), collects `scheduleUiState`, and preserves the
  attendance recording block. UI pieces live in `schedule/ScheduleSetup.kt`
  (header summary, target courses, strategy cards, constraints card, generate
  actions, active timetable), `schedule/ScheduleResults.kt` (comparison strip,
  selected-option metrics/daily distribution/soft violations/timetable,
  explanation and apply-preview sheets, no-valid diagnosis, manual adjust) and
  `schedule/ScheduleUi.kt` (Persian number/time helpers, course color map,
  group legend, pills/progress helpers). `PlannerConstraintsSheet.kt` is the
  categorized expandable constraint editor with hard/soft badges and active
  chips.
- **Contract**: `ScheduleUiState` carries loading/generating progress/saving
  flags, `pendingApply: ScheduleApplyPreview?`, enrolled sections and the
  selected generated option. `ScheduleEvent` covers course targeting
  (`SetCourseSelectedForGeneration`, `SetAllCoursesSelectedForGeneration`),
  all hard/soft constraint edits, `SelectCombination`,
  `RequestApplyGeneratedSchedule` / `ConfirmApplyGeneratedSchedule` /
  `DismissApplyPreview`, and `AdjustCurrentGroup(courseId, sectionId)`.
  Legacy `Generate` / `ApplyGeneratedSchedule` remain compatible.
- **Engine**: `ScheduleEngine.generateTopSchedules` snapshots real sections,
  filters hard rules with removal reporting, runs pruned backtracking with
  optional progress/cancel callbacks, scores per `OptimizationPreference`
  (BALANCED/MIN_GAPS/MIN_DAYS/NO_EARLY_MORNING with distinct gap/day/early
  weights), annotates real-data highlights and produces a `ScheduleDiagnosis`
  for empty results. `validateSchedule` is the single conflict/hard-rule check
  reused by manual group edits; `explainSchedule` renders concrete reasons.
- **Constraints persistence**: `PlannerConstraints` normalizes day sets and
  time windows; `PlannerConstraintsJson` serializes new optional root keys
  (`earliestStartTime`, `latestEndTime`, unavailable/preferred/avoided days,
  max gap/classes/credits, long gaps, free periods, consecutive/shorter-wait/
  balance flags) while `PlannerConstraintsEntity` packs them under an `"extra"`
  key inside the existing `lockedGroups` JSON column. No Room schema bump
  (stays v9); backups keep `schemaVersion=2` and default legacy archives.
- **Saving**: `requestApplyCurrentGeneratedSchedule` builds an explicit
  `ScheduleApplyPreview` from the chosen option versus currently enrolled
  sections (refuses incomplete plans), and `confirmApplyPendingSchedule` calls
  `CourseRepository.applySchedule`, which deduplicates sections, validates
  selected-course coverage, replaces enrollment only for covered courses and
  leaves unrelated courses, attendance and history untouched. Nothing saves
  before confirmation.
- **Tests**: `ScheduleScenariosTest` (A–H engine scenarios plus filters/
  validation/normalization), `ScheduleBuilderViewModelTest` (I/J, manual
  adjust, soft trade-offs, constraint events, target selection),
  `ScheduleScreenUiTest` (K narrow 320 dp RTL flow and bounds, overwrite
  warning/cancel, no-valid diagnosis, missing groups, soft notice), extended
  `PlannerConstraintsPersistenceTest`, `BackupCodecTest` and
  `PlannerConstraintsUiTest`.

#### Courses center (`presentation/courses`)

- `CoursesUiState` carries both active and archived snapshots;
  `filteredCourses` is produced by pure predicates in `ui/CourseFilters.kt`
  (status scope, group/material presence, units, degree, department, day,
  sessions-only) plus `courseMatchesSearch` (normalized multi-token search over
  course/group/session fields). Archived rows live in their own snapshot and
  only enter `filteredCourses` in the `ARCHIVED` scope.
- `CoursesEvent` covers filters/search/sort, manual add, in-place course/group
  edits, group deletion, per-card timetable toggling (`ToggleCourseTimetable`
  enrolls exactly one group), archive/restore, permanent delete, document
  CRUD/bookmark and details navigation (`OpenCourseDetails`/`CloseCourseDetails`,
  attendance link via `Navigate`).
- `CourseFormFeedback` (`id`, `form: CourseFormKind`, `success`, `message`) is
  a one-shot signal: dialogs stay open and show repository failures inline while
  preserving inputs, and `CoursesContent` closes only the matching dialog after
  a success and emits `ClearCourseFormFeedback`.
- Archive is an additive `Course.isArchived` flag (Room v9, migration 8→9).
  `CourseRepository` keeps archived rows out of active queries/catalog import,
  blocks group addition/planner/enrollment on them, preserves them on catalog
  clear/snapshot/backup, and restores them as active with history intact.
- `CourseDetailsView` is a subview of the Courses screen (not a new
  `AppDestination`) rendered when `detailsCourseId` matches an active or
  archived course; it reuses the real document dialog/opener and links to
  `AppDestination.ATTENDANCE` instead of duplicating attendance.

### Adding a new screen or action

1. Add the state fields and events to the feature contract.
2. Extend the `combine(...)` pipeline and `when` mapping in the ViewModel.
3. Consume `state` and emit `Event`s from `*Content`; do not reference
   `viewModel` inside it.
4. Build cards with `AuroraSurface`/`AuroraCard` and semantic Material colours.
