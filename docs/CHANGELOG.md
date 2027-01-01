# Changelog

Notable changes to TermChin (Course Planner), newest first.
Versions are written as `versionName (versionCode)` exactly as they appear in
`app/build.gradle.kts` — the single source of truth also checked by CI.

## [2.26.0] (43) — 2027-01-01 Notification center, widgets, Courses/Schedule polish & floating navigation

Brings together the changes since 2.25.0: a unified local notification center,
four responsive home-screen widgets, smoother Courses and Schedule Builder
flows, and a redesigned floating dark-glass bottom navigation bar. Room schema
stays at v10 and existing backups/imports remain compatible.

- **Notification center** (`NotificationCenter.kt`, `NotificationCenterScreen.kt`,
  `ReminderSchedule.kt`, `ReminderScheduler.kt`, `ReminderAlarmReceiver.kt`):
  centralized local notifications with category gating (master switch,
  per-category switches), quiet hours, sound/vibration policy, persisted
  history with read/unread state, Today/Yesterday/Earlier grouping, mark-all-read,
  clear history and deep links for home, schedule, courses, exams, attendance
  and the notification center. Added attendance, semester and timetable-change
  reminders alongside existing class/exam reminders, with duplicate prevention
  and rescheduling after data or preference changes. Notification preferences
  are included in backups.
- **Home-screen widgets** (`ScheduleWidgetProviders.kt`,
  `ScheduleWidgetUpdater.kt`, `WidgetSnapshots.kt`, `widget_info_*.xml`): four
  native widgets in small/medium/large sizes — «کلاس بعدی», «برنامه امروز»,
  «امتحان بعدی» and «وضعیت ترم» — rendered from real repository data with
  honest empty/completed/not-configured states, refresh on data/preference
  changes and resize, and deep-link tap targets. Cancelled sessions are
  excluded and widgets never poll from the app.
- **Courses & Schedule Builder polish** (`CoursesScreen.kt`,
  `ScheduleSetup.kt`, `CourseRepository.kt`, `CoursePlannerViewModel.kt`):
  compact course picker for the Schedule Builder and single-flow scrolling for
  the Courses page, with supporting ViewModel and UI tests.
- **Floating bottom navigation redesign** (`TermChinBottomBar.kt`,
  `TermChinDesign.kt`): centered dark-glass floating bar with width cap on
  tablet/desktop, RTL-aware sliding blue/indigo active capsule, filled active
  and outlined inactive icons, consistent 230 ms easing, light haptic/press
  feedback, reduced-motion support, bottom safe-area inset handling and ≥48dp
  touch targets. Re-tapping the active destination is a no-op that preserves
  page state, navigation history and Android back behavior.
- **Tests & docs**: notification system, receiver and center UI tests,
  responsive widget tests, Courses/Schedule UI tests, bottom-bar contract
  tests (RTL order, active transitions, animation, reduced motion, touch
  targets, small/large layouts, content clearance, system insets), full-shell
  five-destination/state-preservation/back tests and Roborazzi screenshots
  (`docs/NOTIFICATIONS_AND_WIDGETS.md`).

## [2.25.0] (42) — 2026-12-29 Exam Management Center (امتحانات)

Replaces the «جزوات» bottom-navigation tab with a full Exam Management Center
(«امتحانات»). Syllabus/document files remain intact and are still reachable
from each course's details («جزوه‌ها و سرفصل‌ها»), now with an explicit back
button. The new Room upgrade (v9→v10) is additive: it creates the `exams`
table, keeps every legacy table/document/backup field untouched, and seeds
exam rows from existing legacy section exam dates. ZIP backups move to
`schemaVersion=3`; older schema 1/2 archives still import with defaults.

- **Exam overview & navigation** (`ExamsScreen.kt`, `TermChinBottomBar.kt`):
  header with «افزودن امتحان», compact summary (total, upcoming, nearest exam
  countdown), prominent nearest-exam hero card, chronological upcoming list
  with reminder status, and a separate exam-history section for past exams
  (excluded from upcoming counts, never auto-deleted). Exact empty states for
  no exams, no upcoming exams, and days without exams.
- **Add/Edit/Delete** (`ExamsContract.kt`, `CoursePlannerViewModel.kt`,
  `CourseRepository.kt`): required active-course selection, validated Jalali
  exam date, optional type (midterm/final/quiz/other), time, location and
  notes. Failed validation preserves the draft and shows clear inline errors;
  accidental duplicates (same course + type + date) are rejected while other
  types/dates for the same course are allowed. Deleting always asks for
  confirmation.
- **Calendar & list views**: Jalali monthly calendar with exam-date markers,
  multi-exam day indicators, today/selected-date highlighting, month
  navigation and a selected-day exam list; view mode is persisted across
  restarts. Course colors match the rest of the app and the layout stays
  RTL/mobile-first with no horizontal overflow.
- **Individual exam reminders** (`ExamCenterEngine.kt`,
  `ReminderSchedule.kt`, `ReminderScheduler.kt`): 7/3/1-day reminders enabled
  by default with per-exam toggles and disable-all; effective only when both
  global and per-exam switches are on. Exact Persian copy is used for each
  interval. Expired intervals are skipped for late registration, reminders
  never fire after the exam occurred, keys are unique per
  exam+interval+date (no duplicates), date changes reschedule and
  delete/disable cancels through the existing local AlarmManager notification
  channels. Added a dedicated registration reminder channel.
- **Smart end-of-semester registration reminder**: progress is computed from
  the configured semester start and configured week count (not hardcoded 16
  weeks), handles before/during/after/missing/invalid semester dates, waits
  for the 70% threshold, lists only active (non-archived) courses without any
  exam date, links directly to «ثبت تاریخ امتحانات» for each missing course,
  can be dismissed, allows at most one follow-up around 80%, never repeats
  daily, stops when every active course has an exam, respects global
  notification switches, and explains when semester dates must be configured.
- **Reminder settings & permission handling**: global exam switches (7/3/1
  day, end-of-semester registration, master notifications) are available in
  both the Exams reminder dialog and Settings → Notifications; the Android 13+
  notification permission is requested through the platform flow and denied
  permission is handled gracefully while countdowns/dates continue to work.
- **Persistence, backup & deletion**: exam CRUD persisted in Room (`exams`
  table, unique ids, active-course FK with cascade, timestamps, per-exam
  reminder flags), included in full ZIP backup/restore with course-id remap
  and validation, with `schemaVersion=3` and backward compatibility for
  schema 1/2. Advanced data deletion now has an explicit exam toggle and
  counts; `MY_DATA`/`ALL` presets include exams.
- **Tests**: new pure engine, reminder-schedule, repository, migration
  9→10 seeding, backup schema v3/v2 compatibility, bottom-nav and ViewModel
  scenario tests covering A–K (add, reminders, late registration, date
  change, delete, registration threshold, all/partial registered, dismissal /
  follow-up, missing semester dates, notifications disabled).

## [2.24.0] (41) — 2026-12-28 Lumen redesign, attendance, courses center & smart schedule builder

This release bundles the complete Aurora/Lumen visual and architectural refresh
with four major feature redesigns since 2.23.0: the hybrid attendance system,
the Settings control center with configurable term length, the Courses center
with archive/groups/syllabus/details, and the Smart Schedule Builder with
hard/soft constraints, comparison and safe apply. All Room upgrades
(v7→v8 attendance, v8→v9 course archive) are non-destructive and existing
backups/imports stay compatible (ZIP backup `schemaVersion=2`).

Baseline: **77 suites / 604 tests, 0 failures**.

### Smart Schedule Builder redesign: constraints, comparison & safe apply

«برنامه‌ساز» becomes an intelligent academic scheduling assistant built on the
existing Room models, repository, ViewModel and `ScheduleEngine` — no parallel
scheduling system, invented groups or mock class times. Existing data,
migrations (schema stays v9) and backups stay compatible.

- **Student setup flow** (`ScheduleScreen.kt`, `ui/screens/schedule/`): compact
  header summary (selected courses, units, courses with valid groups, current
  strategy/constraint state), target-course list over all active (non-archived)
  courses with include/exclude toggles, select-all/deselect-all, expandable real
  group/session preview, explicit missing-group flags, four strategy cards and
  a categorized constraints sheet with active-constraint chips and reset.
- **Hard vs soft constraints** (`PlannerConstraints.kt`): hard rules (earliest
  start, latest end, unavailable/blocked days and intervals, max classes per
  day, max daily credits, blocked slots, locked groups, banned instructors,
  max days per week) are never violated; soft preferences (preferred/avoided
  days, max gap, consecutive classes, shorter waits, long-gap allowance,
  preferred free periods, preferred instructors, daily balance) only affect
  ranking and can be traded off with explicit explanations. All controls
  support add/edit/remove, normalization and validation. New fields persist as
  optional root keys in the existing `planner_constraints` JSON; Room stores
  them under the existing `lockedGroups` column as an `"extra"` object, so the
  schema stays v9, legacy rows default cleanly and ZIP backup
  `schemaVersion=2` round-trips them (older archives import with defaults).
- **Engine upgrades** (`ScheduleEngine.kt`): hard pre-filters report removed
  courses and constraint kinds instead of silently dropping them; backtracking
  adds per-day class/credit pruning, cancellation and progress callbacks;
  strategy-specific weights differ for gap/day/early-start factors while the
  legacy scoring path stays exact when new soft fields are unset; gap soft
  rules evaluate real even/odd academic weeks; real-data highlight labels
  («بهترین توازن کلی»، «کمترین گپ»، «کمترین روزها»، «شروع دیرتر»); empty
  results carry a diagnosis (conflicting course pairs, active hard limits,
  relaxation suggestions); `validateSchedule` and `explainSchedule` expose
  verifiable checks and concrete explanations. Generation is deterministic for
  identical inputs.
- **Comparison, explanation & preview**: every generated option shows selected
  groups, class days, weekly hours, idle time, earliest start, latest end,
  daily distribution, unsatisfied soft preferences and computed labels, plus a
  compact RTL weekly timetable using consistent course colors. Users can switch
  options without losing configuration, open a detailed «چرا این برنامه؟»
  explanation sheet, see soft trade-off notices, or adjust a course group
  manually with immediate conflict detection naming conflicting sessions and
  score recalculation. No-valid-schedule state explains the hard blockers and
  suggests relaxations while keeping the existing configuration editable.
- **Safe saving** (`CourseRepository.applySchedule`): «انتخاب و ذخیره برنامه»
  opens an explicit preview sheet showing the full schedule/groups and whether
  the active timetable will be replaced (with existing course names and
  confirmation when overwriting). Saving replaces only courses covered by the
  plan, preserves unrelated enrollments, attendance and history, deduplicates
  sessions, flips enrollment flags, refuses incomplete plans and never
  auto-saves. Generated alternatives remain honestly unsaved until confirmed;
  saved-timetable summary is shown without inventing saved alternatives.
- **Responsive, RTL & states**: mobile-first single column with bottom sheet
  for constraints and readable timetable, two-column desktop (`>= 840.dp`),
  48 dp+ touch targets, no horizontal overflow at 320 dp, Vazirmatn RTL,
  loading/generating progress/success/no-valid/missing-groups/saving/
  save-success/save-failure states, and the existing attendance block preserved.
- **Tests & visual baselines**: new `ScheduleScenariosTest` (Scenarios A–H:
  full multi-course generation, overlap rejection, multi-session groups,
  late-start/min-gap/min-days ranking, hard-conflict diagnosis, soft
  trade-offs, hard filters, validation, normalization),
  `ScheduleBuilderViewModelTest` (Scenarios I/J, manual adjust, soft trade-off,
  constraint events, target selection, incomplete guard),
  `ScheduleScreenUiTest` (Scenario K narrow RTL bounds and full flow, overwrite
  warning/cancel/confirm, no-valid state, targets, soft notice), plus extended
  `PlannerConstraintsPersistenceTest`, `BackupCodecTest` and
  `PlannerConstraintsUiTest`; refreshed light/dark Schedule design baselines.

Baseline: **77 suites / 604 tests, 0 failures**.

### Courses center redesign: archive, groups, syllabus & dedicated details

«دروس من» becomes a premium academic course management center in the same
Dark Academic Intelligence visual language as Home, Attendance and Settings,
without adding a second course system or any mock data. Existing Room tables,
repositories, attendance/schedule/syllabus links and backups stay compatible.

- **Archive is a first-class state** (additive `Course.isArchived`, Room
  migration 8→9, schema v9): archiving clears the planner flag and section
  enrollment but preserves groups, sessions, syllabus documents and attendance
  history. A dedicated ARCHIVED scope/«دروس پاس‌شده» row lists name/code/units/
  preserved term with one-tap restore (student explicitly re-adds to timetable/
  planner) and permanent delete only after an explicit confirmation. Active
  lists/counts and catalog re-import skip archived rows; catalog clear keeps
  them; backups serialize `isArchived` (pre-v9 payloads import as active).
- **Header, search and combinable filters** (`CoursesScreen.kt`,
  `CourseFilters.kt`): honest summary chips (active courses, registered units,
  weekly-timetable courses, archived count), prominent Add Course, immediate
  search over name/code/department/degree/instructor/group code/exam/schedule
  with digit/Arabic-Persian normalization, collapsible advanced panel (group
  presence, syllabus presence, units, degree, department, day, sessions-only),
  scope chips (my courses / all / in timetable / not in timetable / archived),
  active-filter summary, reset and matching-count labels.
- **Compact course cards** (`CourseCard.kt`): real-state timetable toggle
  (enrolls the chosen/first group and never duplicates enrollment), planner
  switch, closed-by-default expandable groups with add-group action, syllabus
  chip, one-tap details, and an overflow menu (details, materials, edit, manage
  groups, add group, archive/restore, delete). Archived cards are read-only
  with a restore strip and permanent-delete wording.
- **Dedicated details view** (`CourseDetailsView.kt`): overview badges and
  toggles, weekly schedule derived from enrolled sessions, group management
  with conflict check and explicit delete confirmation, syllabus/materials list
  reusing the real document storage (`AddEditDocumentDialog`/SAF opening) with
  add/edit-replace/bookmark/confirm-delete and an honest empty state, plus an
  attendance summary that links to the Attendance screen instead of duplicating
  it. Archived details are read-only.
- **In-place edit isolation and validated forms**: editing a course/group keeps
  its id, enrollment, documents and attendance; normalized duplicate codes are
  rejected both inline and in the repository (`normalizeCode` now ignores
  spaces and Persian/Arabic digits). `CourseFormFeedback` closes a dialog only
  after matching success and shows repository failures inline while preserving
  user input; `AddEditDocumentDialog` uses a controlled full-width scrollable
  dialog for small screens.
- **Responsive & RTL**: `LazyVerticalGrid` uses 1/2/3 columns based on available
  width (phone/tablet/desktop), scrollable narrow-screen filters, touch-sized
  controls, merged accessibility semantics on summary/error chips and no
  horizontal overflow; loading, empty-catalog, no-results, catalog-only and
  archived-empty states all render explicit actions.
- **Tests & visual baselines**: new `CourseArchiveAndGroupsTest` (archive/
  restore/history, enrollment uniqueness, group/course/document integrity,
  backup round-trip), `CoursesCenterViewModelTest` (Scenarios A–H end-to-end on
  in-memory Room), `CoursesScreenTest` (header/filters/cards/details/dialogs,
  responsive 1/2/3-column RTL layout and 320 dp narrow bounds) and extended
  `CourseFiltersTest` + `BackupCodecTest`; refreshed light/dark Courses design
  baselines.

Baseline: **74 suites / 580 tests, 0 failures**.

### Settings control center redesign & configurable term length

Settings becomes a responsive personal control center without inventing any
account backend or decorative toggles. All existing data, imports/exports,
backups and attendance records stay compatible.

- **Eight-category control center** (`SettingsScreen.kt`): حساب کاربری، ظاهر و
  شخصی‌سازی، تنظیمات آموزشی، برنامه و یادآوری‌ها، اعلان‌ها، حریم خصوصی و
  امنیت، مدیریت داده‌ها، درباره ترم‌چین. A Prism profile summary (initials
  avatar, name/major/semester, week/parity, credit target, term length, local
  badge) sits under the header. Desktop (`>= 840.dp`) gets a right-side
  sidebar with search + category list beside a dedicated panel column; mobile
  uses horizontally scrollable category chips. Only the selected panel is
  composed.
- **Settings search**: normalized Persian/Arabic token matching over category
  titles, subtitles and keywords, auto-selecting the first matching category,
  with an empty state and one-tap clear. Selecting a category clears the query.
- **Real controls, honest copy**: account edits only name, major, semester and
  credit target (10–30, validated); appearance keeps the three theme modes and
  eight palettes with immediate persistence; schedule/reminders and
  notifications expose existing Thursday, density, optimization preference,
  lead-time (10/15/30), master opt-in, real channels and widget hints;
  privacy/security states the local-only facts (no account/password/sessions,
  offline data, Android backup disabled, anonymous GitHub update check only);
  about shows real version/build/developer/MIT links.
- **Configurable semester duration**: new `semesterWeeks` preference (default
  16, range 1–30) stored under `semester_weeks`, editable in Settings, and
  wired into the Home semester timeline and `AttendanceEngine` session
  horizon instead of a hardcoded 16 weeks. Included in ZIP backup/restore
  (legacy archives default to 16; out-of-range values clamp to 1–30) and
  reset to defaults; `HomeDashboard.semesterTimeline` and
  `AttendanceEngine.semesterWindow` are unit-tested across lengths and clamps.
- **Attendance preferences stay non-destructive**: the global absence limit
  (0–20) is a pure preference write; recorded sessions, per-session
  cancellations and per-course policy overrides are untouched and unrecorded
  sessions are never auto-marked absent.
- **Feedback, safety and dialogs** (`SettingsDialogs.kt`): immediate controls
  save via DataStore and show a transient «ذخیره شد» pill only for
  user-initiated writes; multi-field profile, semester-start and term-length
  dialogs validate before explicit save and ignore outside clicks. Destructive
  actions (reset preferences, clear schedule, backup restore, advanced
  selective delete) require confirmation; the message banner is dismissible.
- **Tests & visual baselines**: new `SettingsScreenTest` (mobile/desktop
  category exclusivity, immediate intents, validation, confirmations, search,
  about, configured weeks) and `SettingsPreferencesViewModelTest` (preference
  persistence without attendance mutation, reset to defaults + BALANCED
  optimization); extended `SettingsDialogsTest`, `SettingsNotificationsTest`,
  `PreferencesRestoreTest`, `BackupCodecTest`, `AttendanceEngineTest` and
  `HomeDashboardTest`; re-recorded mobile light/dark and desktop Settings
  screenshots.

Baseline: **71 suites / 542 tests, 0 failures**.

### Hybrid attendance management system

Attendance becomes a hybrid system: sessions are derived from the weekly
timetable for the configured semester length (default 16 weeks, configurable
1–30), while attendance decisions are recorded manually (including
retroactively) and kept separate from sessions. Unrecorded past sessions are
never treated as absences, and future/cancelled sessions never enter statistics
or percentages.

- **Pure attendance engine** (`engine/AttendanceEngine.kt`): generation,
  deduplicated occurrence ids, per-course/overall stats, percentage (recorded
  decisions only), absence limits (`NOT_CONFIGURED`/`SAFE`/`NEAR`/`REACHED`/
  `EXCEEDED`), analytics, simulation and reminder planning, all unit-tested
  (scenarios A–H, policies, limits, simulator isolation, cancelled/future
  exclusion, legacy timetable history).
- **Schema v8** (`MIGRATION_7_8`, exported `8.json`): `createdAt` on
  `attendance_records`, plus `attendance_session_states` (cancelled sessions /
  notes) and `attendance_policies` (optional per-course overrides; null fields
  inherit the global `absenceLimit`, 0 = not set). Backup/restore and selective
  clear include the new tables; older archives remain compatible.
- **Attendance screen redesign**: overall attendance ring with full counters,
  reminders, today's quick actions, «جلسات ثبت‌نشده» backlog with direct
  recording, status distribution chart, course cards, absence simulator,
  collapsible analytics, per-course detail with summary, Jalali monthly
  calendar and editable chronological history, and a course policy editor
  sheet. All states (loading/empty/error/no pending/unconfigured semester/no
  limit) are covered.
- **Retroactive recording**: shared `AttendanceSheet` lets any past session be
  recorded or edited weeks later with an optional note, shows record
  creation/edit timestamps separately from the session date, and allows
  cancelling/restoring a session; cancelling removes its record so it cannot
  count as an absence.
- **Home summary** shows overall percentage, pending notice and per-course
  limit/pending info when the overview is available, preserving legacy
  behavior.
- **Tests & visual baselines** (`AttendanceEngineTest`, `AttendanceScreenTest`,
  `AttendanceRepositoryTest`, `BackupCodecTest`, `AttendanceDesignScreenshotTest`
  and `AppScreensScreenshotTest` attendance light/dark): scenarios A–H,
  policy/limit rules, simulator isolation, retroactive edits, cancellation,
  backup restore and deterministic light/dark screenshots of the dashboard,
  course detail/calendar, simulator, analytics and Home summary.

Baseline: **69 suites / 511 tests, 0 failures**.

### Aurora design system & UDF/MVI presentation refactor

A visual and architectural refresh with no schema, backup, import/export,
reminder or widget behaviour changes.

- **Aurora design system** (`ui/theme/Aurora.kt`): soft gradient page
  background, glass/hero/danger card tones, gradient accent brushes, icon
  badges, section headers, shared radius/spacing tokens, and `AuroraSurface` —
  a drop-in surface that renders layered glass for full-card shapes and
  delegates compact shapes to Material. All screens and components were
  migrated from raw `Surface`/`Card` cards to Aurora surfaces while keeping
  semantic palette roles for WCAG-safe text and icons.
- **UDF/MVI presentation layer** (`ui/mvi`, `ui/presentation`): every screen now
  has an immutable `<Feature>UiState`, a sealed `<Feature>Event` contract, a
  ViewModel `StateFlow` facade (`combine(...).stateIn(WhileSubscribed(5000))`)
  and an event sink. Screens are thin wrappers around internal
  `<Feature>Content(state, onEvent)` composables, so rendering can be tested
  and previewed without a ViewModel. UI-only state (dialogs, scroll, expanded
  rows) stays local.
- **App shell**: `MainActivity` collects `appUiState` and wraps the route
  scaffold in `AuroraBackground`; the bottom bar is a glass pill with gradient
  indicator and border.
- **v3 "Lumen" visual pass**: every screen (Home, Courses, Add Course,
  Schedule, Documents, Attendance, Passed Courses, Academic Records, End Term,
  Settings) plus shared components, dialogs and sheets were redesigned with
  Prism gradient heroes, Glass cards, tonal rows, pill actions and an ExtraBold
  Vazirmatn hierarchy. Home's hero now shows a live **Semester Timeline
  Progress** panel (16 weeks / 112 days) derived from the configured semester
  start date, with animated ring/bar, elapsed and remaining time, a
  before-start countdown, a completed state and a not-configured prompt that
  jumps to Settings.
- **Docs**: see `docs/UI-ARCHITECTURE.md` for the design-system and contract
  conventions.

Baseline: **66 suites / 458 tests, 0 failures**.

## [2.23.0] (40) — 2026-12-18 planner constraints, full ZIP backup, reminders & widgets

Students can now steer the schedule search with hard and soft constraints:
blocked day/time slots, locked groups per course, banned instructors,
preferred instructors, and an optional weekly day limit. Constraints persist in
Room, survive full backups, and the planner immediately re-searches when a
constraint changes. This release also lands the offline reminder and home-screen
widget features, the full transactional ZIP backup, and "Open with TermChin" for
saved portal files.

Baseline: **66 suites / 441 tests, 0 failures**.

### Added

- **Planner constraints.** `engine/PlannerConstraints.kt` defines hard blocked
  slots, per-course locked groups, banned instructors, preferred instructors
  (soft score bonus), and an optional maximum class days per week. Instructor
  names are normalized before compare/store (trim, collapse whitespace, Arabic
  `ي`/`ك` to Persian, strip `دکتر`/`مهندس`/`استاد`, remove ZWNJ) while the
  original display name stays in the UI. Search runs off the main thread on
  `Dispatchers.Default`, filters candidates before search, prunes by max days,
  and returns structured `CourseConstraintRemoval` reasons for zero-candidate
  courses; incomplete results cannot be applied.
- **Persistent constraints.** Room table `planner_constraints` (`SINGLETON_ID
  = 1`) stores the JSON-encoded constraint set; `AppDatabase` moves to v7 with a
  non-destructive `MIGRATION_6_7` and exported `7.json` schema. Repository APIs
  load/replace constraints, and the ViewModel updates state immediately,
  persists writes, rolls back on failure, and re-runs generation if a result is
  already displayed.
- **Full ZIP backup with constraints.** Full backup export/import includes
  planner constraints and bumps the manifest `schemaVersion` to 2 while the
  archive container version stays 1; old backups (missing or version-1
  `schemaVersion`) import with empty constraints. Locked-group IDs are remapped
  on restore, attachment bytes are copied into app-private storage, and the
  whole restore runs atomically in one Room transaction. Legacy JSON/CSV
  import/export remains supported.
- **Persian RTL constraints UI.** A «محدودیت‌ها» bottom sheet on the planner
  covers all constraint sections, active-constraint chips can be removed, and
  the planner/generate button shows an active-count badge. All new strings live
  in `strings.xml` with TalkBack `contentDescription`s and large-font support.
- **Local reminders and widgets.** Offline class/exam reminder notifications
  (10/15/30 minutes before class and an exam eve reminder) on two separate
  channels, an enable switch that requests notification permission only when
  turned on, boot/time-change rescheduling, and two home-screen widgets
  ("Next class" and "Today's schedule").
- **Open portal files with TermChin.** `MainActivity` accepts local
  `content://`/`file://` HTML/MHTML files via `ACTION_VIEW` (`singleTop`) and
  feeds them through the same portal import pipeline and error messages.

### Changed

- Android Gradle Plugin updated to 9.5.3.
- The CI permission gate allow-lists `INTERNET`,
  `REQUEST_INSTALL_PACKAGES`, `POST_NOTIFICATIONS`, and
  `RECEIVE_BOOT_COMPLETED` on the built release APK and still fails on any other
  permission; `android:allowBackup="false"` remains enforced.
- `docs/SECURITY.md` and the README document the four permissions, the full ZIP
  backup scope, attachment restore storage, and Open-with import behavior.

## [2.22.0] (39) — 2026-11-10 in-app update download & home/settings polish

The update prompt is now an actual update. «دانلود» no longer bounces the user to
a browser tab: the APK streams into the app's private cache with a live progress
bar, is verified before anything else happens, and is then handed to Android's
own package installer. One accent, four honest states (idle, downloading, ready,
failed) and one clear reason per failure — no raw exceptions, no silent retries.

The transfer is built to survive real mobile networks: HTTPS-only GitHub hosts
with every redirect re-validated, a 200 MB cap, a resumable `.part` file with
`Range`/`If-Range`, whole-file SHA-256 (using the digest GitHub publishes for the
release asset when present), an APK/ZIP magic check, and a package-name +
strictly-newer `versionCode` check through `PackageManager`. Cancelling or
dismissing the prompt deletes the partial/finished archive. Android still shows
its own install confirmation; the app never installs anything silently.

Baseline: **52 suites / 375 tests, 0 failures**.

### Added

- **In-app download.** `update/ApkDownloader.kt` streams to
  `cacheDir/updates/<name>.apk`, writes `<name>.part` plus URL/ETag/total
  metadata, resumes after a dropped connection, throttles progress samples and
  cancels cleanly. `UpdateDownloadState` (owned by the ViewModel) keeps the
  transfer alive across recomposition and rotation.
- **Verification before install.** `update/ApkVerifier.kt` rejects a non-archive,
  a foreign package or an equal/older `versionCode`; `ApkInspector` keeps that
  check testable offline.
- **Installer hand-off.** `update/UpdateInstaller.kt` exposes exactly one cached
  folder through a non-exported `FileProvider` and opens the system installer
  with a read-only `content://` URI. `REQUEST_INSTALL_PACKAGES` is the only new
  permission; the "install unknown apps" toggle is opened directly for this app
  and re-read on `ON_RESUME`.
- **Dialog states.** Idle → Downloading (percent + MB caption) → Ready (install,
  or grant-permission first) → Failed (one actionable sentence + retry). The
  release-notes well and the version comparison from the previous prompt are
  kept, and the card scrolls instead of clipping on short screens.
- **Six screenshot captures** for the dialog states plus transport/verifier/state
  tests that run without a network or a device, including a seven-test ViewModel
  flow (prompt → download → verify → ready/failed/cancel/dismiss) and the
  once-per-version prompt wiring against a real DataStore.

### Changed

- **`REQUEST_INSTALL_PACKAGES` is now allowed by CI**, alongside `INTERNET`, in
  the built-APK permission gate; anything else still fails the build. The gate
  also fails if either allowed permission disappears.
- **Browser fallback kept**, but only for a release that publishes no APK asset:
  the primary button then becomes «مشاهدهٔ صفحهٔ انتشار».
- **Docs.** `docs/SECURITY.md` and the README describe both permissions, the
  download bounds and the verification order instead of claiming the app never
  downloads an APK.

### Fixed

- **Home weekly calendar.** The date strip no longer scrolls sideways: all six
  days shrink to fit, so «چهارشنبه» is never cut in half and the highlighted
  cell is always the day whose classes are listed below it (on Fridays, or with
  Thursday hidden, the strip used to show no selected cell at all while the list
  showed Saturday). Each cell now prints its class count next to a single accent
  dot instead of three dots that pushed the count out of the 72dp cell, and the
  strip reads «today» from the dashboard's own clock so the Jalali day numbers
  cannot disagree with the rest of the page after midnight.
- **Parity note and week grid.** The wrapped green sentence became a compact
  «هفتهٔ فرد/زوج» pill with a quiet explanation on one line; the whole-week grid
  now pins its hour column (times stay readable while the day columns scroll)
  and marks today's column with the primary wash. Seven section captures (day,
  whole week, rest day, dark, wide) plus two scrolled-home captures cover the
  section; the captures pin the clock so their Jalali day numbers are stable.
- **Home greeting card.** The date line now always includes the Jalali day and
  month instead of collapsing to the weekday name: the old fixture fed an
  out-of-range epoch day, so the capture was the only place the bug showed.
  The week/credit chips are laid out with `FlowRow` and wrap instead of being
  squeezed at 200% text, the academic week reads «هفتهٔ ۷، فرد» (no directional
  parentheses), and after «ثبت پایان ترم» the stale week chip is removed while
  the credit fact stays — `InactiveTermCard` owns the explanation. Dark-mode
  chips now blend toward white (Material's elevation convention) so they stay a
  layer *above* the tinted card instead of reading as near-black cut-outs, and
  the greeting is marked as a heading for TalkBack. Five pinned-clock captures
  (light, dark, no profile, term ended, 200%-text on a 320dp window) cover the
  card, and a semantics test locks the term-ended chip behaviour.
- **Settings, section by section.** A new pinned-clock harness captures the whole
  screen in 13 images (top, timetable, selection, profile, data, export,
  cleanup, about; dark where contrast matters), reaching each category
  through the real quick-nav tiles. The review exposed a two-line selected theme
  chip («پیروی از سیستم»), so the modes now read «خودکار / روشن / تاریک» on one
  row; the optimization criteria were a horizontal scroller that clipped
  «فشرده‌ترین روزها» and hid «شروع دیرتر» entirely, and are now a wrapping
  `FlowRow`. The profile summary uses weighted key/value rows so a long name
  wraps instead of pushing its label out, prints the credit target and
  semester-start date in Persian digits, reads «هفتهٔ ۷، فرد» without directional
  parentheses, and gives the absence-limit explanation a full-width line under
  the stepper instead of squeezing it to three tiny lines. The data cards'
  walls of outlined buttons became one tonal language (soft neutral for
  JSON/CSV, `primaryContainer` for portal import and schedule sharing,
  `errorContainer` for advanced deletion), section icons and quick-nav glyphs
  carry the single accent, group subtitles use body text instead of 11sp, the
  build footer is one centred version block, and palette cards expose radio
  semantics. All 13 captures re-record byte-identically.

## [2.21.0] (38) — 2026-11-03 end-of-term archive, academic records, attendance

The term now has a full lifecycle. A finished term is archived in ONE database
transaction: every course gets a final status (passed, failed, withdrawn,
incomplete) and an optional grade, together with its schedule and attendance
snapshot. The student confirms the archive name right before the write, the
current term stops being active, and starting the next term becomes a separate,
deliberate step. The archive is readable on its own «سوابق تحصیلی» page, and
starting a new term never touches the previous term's data.

Alongside the archive, this release adds class attendance, a passed-course
record, scoped data deletion and the design-token cleanup that had been sitting
in the working tree.

Baseline: **41 suites / 282 tests, 0 failures**.

### Added

- **End term.** Review every current course, pick one final status per course,
  optionally enter a grade, see a result summary, then confirm the archive name.
  The archive runs atomically and only clears the active/selected flags — the
  catalog, sections, sessions, documents, attendance and the previous schedule
  stay exactly where they are.
- **Academic records.** A read-only page listing every archived term with its
  courses, statuses, grades and passed credits, reachable from Home.
- **Start new term.** After the archive, create the next term with a name and an
  optional start date; courses can be added now or later.
- **Attendance.** Mark present / absent / late / excused for a class occurrence
  from the timetable and the schedule page, see a per-course summary on Home,
  and configure the absence limit in Settings.
- **Passed courses.** A dedicated page for completed courses, a passed badge on
  course cards, and a shortcut from the courses screen. Re-taking a course never
  overwrites the earlier result.
- **Scoped data deletion.** Replace the single "delete everything" action with
  an explicit selection of the domains to erase (schedule, passed courses,
  attendance, documents, profile), each with its own count.
- **Design tokens.** Shared size/shape tokens, collapsible course groups and an
  eighth colour palette (`AppColors`).

### Changed

- **CI/build.** Gradle 9.6, AGP 9.5, KSP 2.3.6 and a JDK 25 daemon pin; CI now
  runs on JDK 25, installs SDK platform 36.1, uses the current action majors and
  fails when `app/schemas` drifts from Room's export.
- **Home.** A term-management menu (end term / start new term / academic
  records) and a clear "no active term" card after archiving.

### Database

- Schema 5 adds `passed_courses` and `attendance_records`; schema 6 adds
  `academic_terms`, `archived_courses` and `archived_course_sessions`. Both
  migrations are additive, no existing table is modified and
  `fallbackToDestructiveMigration` is not used.

## [2.20.2] (37) — 2026-10-20 flatten the now/next card (kill the gray halo)

The gray band reported around the now/next card was NOT a border — it was the
card's elevation shadow (3dp), which reads as a gray halo ring on light themes.
The card is now flat (0dp): the tonal fill carries the emphasis, with no shadow
and no ring. Verified with a light-theme Roborazzi screenshot comparing
before/after.

Baseline: **34 suites / 246 tests, 0 failures**.

### Changed

- **Flat now/next card.** `NowNextCard` sets card elevation to 0dp and draws no
  border in either theme; emphasis comes from the primaryContainer tint alone.

## [2.20.1] (36) — 2026-10-20 drop the now/next card's colored ring

One visual fix from on-device feedback: the 12%-softened ring introduced in
2.20.0 STILL read as a muddy dark stripe in light themes. The colored border is
now gone in BOTH modes — the card emphasizes itself with the tonal container
fill and elevation only, the standard Material 3 pattern for a highlighted
surface.

Baseline: **34 suites / 246 tests, 0 failures**.

### Changed

- **No ring anywhere.** `NowNextCard` renders without a border in light and dark
  themes; emphasis comes from the primaryContainer tint (30%) + 3dp elevation.

## [2.20.0] (35) — 2026-10-20 honest live countdown, collapsible groups, day-view dedupe

A fix-and-comfort release driven by on-device user feedback: the ongoing card
counts down to the class's REAL end («لحظات پایانی کلاس» can no longer linger
past an invented 90-minute window), each course's groups fold behind one
expander bar in the Courses screen, the daily timetable view no longer paints a
long class in two consecutive buckets, and the now/next card's emphasis ring
stays a hairline in light themes.

Baseline: **34 suites / 246 tests, 0 failures**.

### Changed

- **Honest ongoing countdown.** The invented 90-minute "display window" is gone:
  a live class counts down to its real end time and its progress bar spans the
  real start..end window — a 14–17 class no longer claims «لحظات پایانی کلاس»
  half an hour before it actually ends.
- **Duplicate day view fixed.** The daily (تفکیک روزانه) timetable rendered each
  session in EVERY 2-hour bucket it overlapped, so a 14:00–17:00 class appeared
  twice (14–16 and 16–18). It is now one flat, start-sorted list — every class
  exactly once, carrying its own real time range.
- **Collapsible groups.** The Courses screen folds each course's sections behind
  a single expander bar (group count + chevron; expanded by default only for
  courses with an enrolled group) so long catalogs no longer stretch the list.
- **Calmer light-mode border.** The now/next card's primary ring keeps its
  dark-theme emphasis (35% alpha) but eases to a 12% hairline in light themes,
  where it previously read as a hard dark stripe.

### Removed

- `ScheduleEngine.LIVE_CARD_DISPLAY_MINUTES` and `displayEndMinutes` — the
  invented display window no longer exists anywhere.

## [2.19.0] (34) — 2026-10-16 declutter Home: merged header, unified digits, simpler nav & timetable

A refinement release driven by on-device user feedback: less clutter, clearer
hierarchy, neutral wording, and consistent Persian digits everywhere. No logic
or storage contract changed.

Baseline: **34 suites / 247 tests, 0 failures**.

### Changed

- **Merged header.** The greeting, Jalali date and academic week now share one card instead of two stacked surfaces.
- **De-cluttered timeline.** Dropped the redundant "مشاهده برنامه هفتگی" button and the duplicated per-card time header; time is shown once, inside each card's badge.
- **Overview demoted.** The term overview moved to the very bottom so it never pushes the timetable below the fold; export actions became bare icons beside the timetable title.
- **Neutral gap wording.** "زمان مرده" → "تایم خالی", "بدون گپ" → "ندارد".
- **Consistent Persian digits** in the weekly timetable, Now/Next card, exam list and schedule metrics.
- **Selected day clarity.** The active weekday cell now uses a soft primary wash + 2dp border.
- **Date ordering fixed.** Weekly strip now shows monotonically increasing Jalali days instead of jumping back mid-week.
- **Nav active color** now follows the theme's primary palette.

## [2.18.0] (33) — 2026-10-16 clarity pass: honest empty days, calmer scale, sliding nav, faster settings

A refinement release driven by on-device feedback: the dashboard tells the truth
about a class-free day, the whole type and card scale eases back a notch, and the
shell gains smoother motion and quicker navigation. No logic, storage or string
contract changed.

Baseline: **34 suites / 247 tests, 0 failures**.

### Changed

- **Honest "what's happening today".** On a day with no class the hero now says
  «امروز کلاسی نداری» instead of «کلاس‌های امروز تمام شد», and the next class is
  shown as a dedicated future-dated block with a filled weekday badge — so it no
  longer reads as today's schedule at a glance.
- **Calmer reading scale.** The type ramp eases down one notch from the previous
  release (`headlineLarge` 26→23, `titleLarge` 21→18.5, `titleMedium` 17→15.5,
  `bodyMedium` 15→13.5, `bodySmall` 13→12) and Home's cards tighten
  (padding 18→14dp, rhythm 16→12dp), so the screen feels lighter without losing
  hierarchy.
- **Sliding navigation.** The floating pill bar now marks the active tab with a
  single indicator that *slides* between slots on a spring (direction-aware, so
  it travels correctly in RTL) while icons and labels fade between states.
- **Organised settings.** A «دسترسی سریع» index of the six categories sits under
  the header; tapping a tile animates the page straight to that section.
- **Clearer strategy picker.** The schedule builder's optimization card lists each
  strategy as a selectable row with a check indicator and explains only the
  chosen one inline, instead of a strip of chips plus a detached caption.

### Added

- **Direction-aware slide.** The nav indicator is positioned from the row's real
  layout direction, so the animation mirrors under RTL instead of mis-placing.
- **Quick-nav scroll.** Category offsets are measured from layout, so the jump
  animation targets each section exactly.

## [2.17.0] (32) — 2026-10-16 modern redesign: bolder type, floating nav, colour-block hero

A full visual redesign release: the app reads visibly larger, softer and
livelier without a single logic, storage or string change. The shell gains a
floating pill navigation bar, the dashboard opens on a confident primary-colour
hero, and the surfaces assemble themselves on screen entry.

Baseline: **34 suites / 247 tests, 0 failures**.

### Changed

- **Larger reading scale.** The whole Material type ramp moved up one step —
  `headlineMedium` 20→24, `titleLarge` 18→21, `titleMedium` 15→17,
  `bodyMedium` 13.5→15, `bodySmall` 12→13 — so headings lead and body text is
  comfortable at arm's length. Chips/labels grew only slightly to stay compact.
- **Softer, more modern geometry.** The shared `TermChinDesign` radii step up
  app-wide: cards 16→22dp, rows 12→16dp, pills 14→20dp, controls 10→13dp and
  micro bars 6→8dp. Every screen inherits the rounder look from one token.
- **Floating pill navigation.** The bottom bar is no longer a full-width slab:
  it is a rounded 28dp pill that hovers above the content with a 12dp shadow,
  drawing its own system-navigation inset.
- **Colour-block hero.** The Home header is now a bold `primary` card (onPrimary
  text + a translucent accent circle) instead of a faint tint, and the date card
  goes neutral so the hero leads the hierarchy.
- **Bento overview.** The three term stats each sit on their own tinted tile
  (primary / tertiary / secondary) instead of floating on plain surface.
- **Now/Next is the centerpiece.** Elevation 3, a taller accent bar, the course
  name at `titleLarge` and a larger clock countdown chip, with the credit bar
  thickened to 10dp and Home's rhythm loosened from 12 to 16dp.

### Added

- **Staggered entrance.** Home's blocks fade in and lift a few pixels with a
  45ms cascade (`dashboardEntrance`), assembled once per visit.
- **Animated numbers.** The credit progress bar fills from zero on first paint
  and re-animates on any change; the ongoing-class progress animates smoothly.
- **Modern screen transition.** Tab switches now combine a short directional
  slide with a subtle depth scale and cross-fade (`FastOutSlowInEasing`).
- **Springy selection.** The selected navigation icon scales with a spring.

## [2.16.0] (31) — 2026-10-16 visual consistency pass: one radius, one elevation, 48dp targets

A pure polish release: no logic, stored value, flow or string was removed. Every
screen now draws its corners, elevation and hairline borders from the same
`TermChinDesign` tokens, every interactive control meets the 48dp touch target,
section titles expose heading semantics, and the Documents timestamp renders in
the Jalali (Shamsi) calendar.

Baseline: **34 suites / 247 tests, 0 failures**.

### Changed

- **One corner-radius scale.** The ad-hoc `6/8/9/10/12dp` radii scattered across
  Home, Courses, Schedule, Documents, Settings and every add/edit dialog are
  replaced by the shared `MicroShape` / `ChipShape` / `ControlShape` /
  `RowShape` tokens (values unchanged — the geometry is just owned in one place
  now).
- **One card elevation.** The `1.5dp` / `2dp` shadow outliers (Schedule's
  «پیشنهاد برتر» card, Documents, `CourseCard`, Settings, Add Course,
  `ConflictBanner`) collapse to `TermChinDesign.CardElevation` (`1dp`); hierarchy
  stays on tonal surface + hairline, never a second shadow step.
- **One hairline border.** The `1.2dp` / `0.8dp` borders and the `2dp` selected
  date-cell ring fold into a single `1dp`, so no edge reads heavier than another.
- **Controls meet the 48dp target.** Icon buttons, the course checkbox, the
  credit steppers, the segmented week-type / view toggles and small text buttons
  (`افزودن گروه دیگر`) now use `MinTouchHeight` instead of `28–46dp`.
- **No hardcoded colors left in the UI.** The timetable's `#2563EB` selection
  accent reads the active palette (`colorScheme.secondary`) and the Settings
  check glyph uses `palette.light.onPrimary`; dark detection goes through
  `isDarkTheme()`.
- **Home pulse glow removed.** `HomeScreen` drops the animated border pulse and
  the redundant box around the timetable, leaving the calm flat surfaces the
  rest of the app already uses.

### Fixed

- **Documents timestamp is Jalali now.** The card date was a Gregorian
  `yyyy/MM/dd - HH:mm`; it is formatted as a Shamsi date with Persian digits
  («۱۴۰۳/۱۰/۲۵ - ۱۰:۳۰»), matching every other date in the app.

### Accessibility

- `heading()` semantics on the screen/section titles (Home, Courses, Schedule,
  Documents, Settings, timetable) so TalkBack can jump between sections.

## [2.15.0] (30) — 2026-10-15 one countdown, clearer accents, friendlier empty days

The Home "today" card showed two countdown lines for the same fact — one in
bare minutes, one in hours+minutes. Only one survives now, always with a
hours+minutes pair and an explicit direction ("X تا شروع کلاس" / "تا پایان
کلاس"). Course cards gain a leading accent bar for courses you actually take,
the timetable's free-day box becomes an intentional empty state, and the
Midnight theme's tertiary turns a true purple so the triad no longer reads as
"blue twice".

No feature removed, no stored value changed, no flow touched. Baseline:
**34 suites / 247 tests, 0 failures**.

### Changed

- **One countdown in «امروز چه خبر؟».** `countdownFa` reuses
  `formatGapFa`, so a long wait reads «۱ ساعت و ۳۵ دقیقه تا شروع کلاس»
  instead of a bare «۹۵ دقیقه تا شروع کلاس». The duplicate detail line
  (`gapLineFa`, "فرصت تا شروع") is gone; the single line owns the
  `home_now_next_countdown` tag and now renders as a clock-prefixed chip.
- **Ongoing classes say where the time goes.** A running class counts down to
  its end through the new `ongoingRemainingFa` — «۱ ساعت و ۱۰ دقیقه تا پایان
  کلاس» instead of the ambiguous «۷۰ دقیقه مانده». The status pill and the
  accent bar turn the warmer tertiary hue while a class runs, so "now" is
  distinguishable from "next" before reading a word.
- **Midnight theme tertiary is a true purple.** `#7E5AF0 → #9333EA`
  (light) and `#B5A2FF → #A855F7` (dark): the primary/tertiary hue gap grows
  from ~22° to ~39°/43°, matching the separation every other theme enjoys.
  Text contrast on the new fills stays above AA (4.56 / 5.38).
- **Course cards show which courses are yours.** `CourseCard` gains a leading
  accent bar — `primary` when at least one enrolled group exists, a quiet
  hairline otherwise, so the layout never shifts when you enroll.
- **The timetable's free-day box is designed now.** A muted `EventBusy`
  glyph, a «این روز تعطیل است» headline and a «روز استراحت و مطالعه»
  caption replace the bare sentence that used to float in the box.

### Tests

- New `ongoingRemainingFa` expectations and the hours+minutes countdown
  assertion replace the removed `gapLineFa` test; the ongoing Compose test
  now asserts the explicit «تا پایان کلاس» wording.
- The existing palette suite passes untouched against the new Midnight
  tertiary (contrast, chroma, hue separation, uniqueness).

## [2.14.0] (29) — 2026-10-13 nicer copy, calmer documents, better theme names

No logic, stored value, flow or theme removed. A polish pass: the shared
timetable text reads cleanly outside the app, the Documents screen adopts the
same surface language as the rest of the app, theme names become simple and
predictable, and the weekly-timetable section is named only once.

### Changed

- **Share text is paste-friendly.** The timetable export drops the box-drawing
  rules (`═`, `─`) that broke in messengers and instead uses short section
  markers (`▸`) plus bullet separators (`•`). Each session is now one line
  («08:00–10:00  ریاضی عمومی ۱ (گروه ۲) • کلاس ۱۰ • دکتر رضایی») instead of
  two, exam rows read «۱۴۰۳/۱۰/۲۵ • ساعت ۱۰  ریاضی عمومی ۱», and parity notes
  shorten to «(زوج)» / «(فرد)». Same data, same ordering, less noise.
- **Documents screen matches the rest of the app.** The tonal-elevation header
  band is gone, course + category filters move into one outlined card
  (`CardShape`, 1dp `outlineVariant`), the search field adopts `CardShape`,
  and every remaining divider/metadata surface uses `RowShape`. Scrolling and
  card rhythm now feel identical to Courses, Home and Settings.
- **Theme names simplified.** «نیلی دانشگاهی» → «لاجوردی», «زمردی جنگلی» →
  «زمردی», «ارغوانی رویال» → «ارغوانی», «غروب کهربایی» → «کهربایی», «اقیانوسی
  فیروزه‌ای» → «فیروزه‌ای», «یاقوت سرخ» → «گل‌بهی», «نوک‌مدادی مینیمال» →
  «خاکستری», «نیمه‌شب سرمه‌ای» → «نیمه‌شب». The color swatch already names the
  hue, so the poetic suffixes only made the list harder to scan. All 8 ids,
  palettes, `ThemeMode` and saved preferences are untouched.
- **Weekly timetable section named once on Home.** The in-card title row is
  now optional (`showHeader`), and Home sets it to `false` while printing
  «تقویم برنامه هفتگی» with the calendar icon above the card. Schedule keeps
  the in-card header.

### Fixed

- **Neutral student-name placeholder.** The name field hint no longer uses a
  real person's name.

## [2.13.0] (28) — 2026-10-13 calmer surfaces, slimmer settings, one card scale

No logic, stored value, flow or theme removed. A visual de-noising pass:
the ambient glow introduced in 2.12.0 is gone, cards share one radius and
border, the Home header is split around a dedicated date card, and Settings
loses its numbering.

### Changed

- **Ambient glow removed.** The `heroGlow` overlay on the Home header,
  «امروز چه خبر؟» and the selected date cell is deleted; the selected cell is
  now a flat accent tint with a 2dp border and 2dp shadow instead of a
  gradient. Nothing on screen looks "lit up" anymore — selection reads from
  tint + border weight.
- **One card scale across the app.** Every card (Home, Courses, Schedule,
  Settings, weekly timetable) shares `CardShape` (16dp) and a 1dp border; the
  timetable card border drops from 1.2dp to 1dp and unselected date cells
  lose their 1dp shadow. All 8 themes, light + dark, RTL and saved
  preferences unchanged.
- **Home header split into two cards.** `DashboardHeader` keeps identity only
  (greeting, semester • major, credits progress); the new `TodayDateCard`
  (`home_today_date_card`) carries the Jalali date *and* the academic week
  number «هفته X (Y)», since those are two views of one fact. `weekLabel` was
  removed from `NowNextCard`, which no longer duplicates it.
- **Free day cells print nothing** under the Jalali day number — the missing
  class dots already say "no classes today"; the old clipped placeholder is
  gone.

### Removed

- **«واحدهای من» status tab** (`CourseStatusFilter.ENROLLED`). It listed
  enrolled sections while «دروس من» already covers every enrolled course, so
  it was a third copy of the same list. `MY_COURSES` and `ALL` remain; the
  default filter, search, sort and every stored value are unchanged.
- **Settings section numbering** — the ۱…۶ group titles and the numeric badge
  in `SettingsGroupHeader`. Group/card paddings are unified to 12dp and card
  borders to `outlineVariant` at 0.4 alpha.
- **«دروس من» workspace hero header** on Courses. The bottom bar plus the
  count row above the list already orient the user, and the screen now starts
  with the search bar in the thumb zone.

### Tests

- New `TodayDateCard` test plus rewritten `DashboardHeader` date/week test.
  All existing tags (`home_header_card`, `home_now_next_card`,
  `weekly_timetable_day_*`) preserved.
- Baseline: **34 suites / 244 tests, 0 failures**.

## [2.12.0] (27) — 2026-10-13 midnight theme, warmer home, shared tokens

No features removed, no logic or stored values changed. A navy-character
theme inside the repo's own color discipline, a time-aware home greeting, and
token alignment across Home and Courses.

### Added

- **New «نیمه‌شب سرمه‌ای» palette** (8th theme): blue primary, mint
  secondary, lavender tertiary. The navy identity lives in the accents while
  the page chrome stays achromatic per the guarded neutral-chrome rule — a
  full navy wash would fail `page chrome stays neutral`, so it was
  deliberately not applied. Verified by the existing palette suite
  (contrast, chroma, hue separation, uniqueness).
- **Time-aware home greeting** («صبح/ظهر/عصر/شب بخیر، {نام}») from real
  device time via the dashboard clock; boundary-tested, blank names keep
  «ترم‌چین».

### Changed

- System back from the discovery sub-screen returns to «دروس من»
  (Courses) instead of skipping straight to Home; other tabs still return
  to Home first, with the existing double-press exit confirmation on Home.
- Week labels use one format everywhere — «هفته X (Y)» with Persian
  digits — in the hero card, timetable pill, dashboard header and Settings.
- Course and discovery cards use the shared `TermChinDesign` card/row
  shapes — zero visual delta, one source of truth. No field removed, no flow
  touched.
- **Premium date strip:** the day selector inside `WeeklyTimetable` is now a
  horizontal weekly date strip — date cells with weekday + Jalali day number,
  clear selected/today states, class indicator dots, Persian counts and
  animated scrolling. Same selection model, same `weekly_timetable_day_*`
  tags, same timetable sync.

### Tests

- Greeting boundary tests; palette suite now covers 8 themes automatically.
- Baseline: **34 suites / 244 tests, 0 failures**.

## [2.11.0] (26) — 2026-10-13 unified dashboard, navigation & design tokens

Home and the bottom navigation were redesigned as one coherent experience:
a single integrated Today timeline, a shared bottom-bar component,
contextual actions instead of destination duplicates, and shared design
tokens. No capability was removed; schedule/domain logic is untouched.

### Added

- **Unified Today timeline** (`NowNextCard`): every class today in one
  start-time-ordered list; the focused class (ongoing/next) is emphasized
  inline — accent bar, status pill («در حال برگزاری»/«کلاس بعدی»),
  live countdown, teaching-window progress and optional gap detail — and
  appears exactly once (the old hero card + duplicated row is gone).
  LaterDay shows a done-for-today message + weekly-timetable route;
  NoneScheduled shows a clear message + the real setup action.
- **`TermChinBottomBar`**: one component for the five destinations with a
  single restrained selected state (filled icon, semibold theme label, soft
  secondary-container indicator), uniform 24dp icons, theme `labelSmall`
  typography that scales with the system font, and explicit
  `WindowInsets.navigationBars` padding for edge-to-edge. Test tags
  (`main_bottom_nav`, `nav_item_*`) preserved.
- **`TermChinDesign` tokens**: screen margins, section/row spacing,
  card/row/badge radii, icon sizes, focus-bar width and theme-resolved
  status colors shared by Home, its sections and the bottom bar.
- **Contextual setup card** on Home, shown only when an enrolled section
  has no sessions (a real setup gap), plus a quiet documents line that
  appears only when documents exist — both replace destination
  duplicates.

### Changed

- Removed the redundant Home shortcut row (Courses / Schedule Builder) and
  the Documents shortcut card — the bottom navigation owns those
  destinations.
- `MainActivity`'s bottom bar reduced to a single `TermChinBottomBar` call
  (~140 lines of duplicated item code removed).

### Tests

- All pinned dashboard/nav test tags and strings preserved; suite stays
  green at 33 suites / 233 tests, 0 failures. `assembleDebug` green.

## [2.10.0] (25) — 2026-10-13 home dashboard redesign

Home is now a time-aware academic dashboard instead of a card collection. All
time-sensitive rows derive from one clock sample per frame; pure decisions
(state resolution, attention list, progress safety) are unit-tested on a
deterministic clock. No capabilities removed, no stored values touched.

### Added

- **«Now and next» hero** with a live countdown: ongoing («در حال برگزاری»
  + remaining minutes), upcoming today («۳۵ دقیقه تا شروع کلاس»), next class
  on a future day, and an explicit none-scheduled state with a next action.
  Driven by a lifecycle-aware 30s `dashboardTick` (WhileSubscribed: stops in
  background, restarts fresh) — past sessions are never shown as upcoming and
  biweekly sessions respect known parity.
- **Compact header**: greeting, semester/major, Persian date + academic week
  (new `JalaliDate.monthNameFa`/`toFaDigits`), secondary offline pill, and a
  zero-safe credit row (no bar and no NaN when the target is unset).
- **Compact overview** replacing the four colorful metric cards: credits,
  active days, human gap duration, secondary course count, plus a
  «بازبینی در برنامه‌ساز» route only when gaps reach 120 minutes.
- **«Needs attention» card** (rendered only with real issues, most severe
  first): class conflicts → timetable, exam conflicts/warnings → exam
  section, missing semester start → settings. Replaces `ConflictBanner` on
  Home so warnings are never duplicated (the component itself is untouched).
- **Guided first-run**: three numbered steps (import → pick courses → build),
  each mapped to a real destination; no zero-filled metric cards.
- **Timetable preview** keeps the real `WeeklyTimetable` (prefs, dimming,
  scroll interaction) behind a clear heading with the week-parity chip, shown
  only when a program exists.

### Tests

- New `HomeDashboardPureTest` (16 tests: clock coherence, midnight rollover,
  state resolution, parity honesty, countdown/credit/gap formatting,
  attention priority) and `HomeDashboardUiTest` (11 Compose tests: hero
  states, attention visibility, zero-target overview, optimize gating,
  header, empty steps).
- Baseline: **33 suites / 233 tests, 0 failures**.

## [2.9.0] (24) — 2026-10-13 UI polish, RTL stability & settings cleanup

This release matures the 2.8 interface without touching capabilities or stored data:
 the semester-start setting lives in exactly one place, the export dialogs
 stop jumping sides, and the discovery/settings visuals read as one language.

### Changed

- **Single home for semester start.** «شروع ترم و هفته اول» is now managed
  only in «برنامه هفتگی» through a dedicated `EditSemesterStartDialog`
  (date validation + odd/even chips + unset state). `EditProfileDialog` keeps
  only name/major/semester/credit-target. Same DataStore keys, same
  `setSemesterStartEpochDay`/`setFirstWeekIsOdd` setters — stored values and
  even/odd calculations are untouched.
- **RTL-stable export dialogs.** Both JSON and CSV exports now share one
  `ExportTextDialog`: explicit RTL content from the first composition, the
  dialog window's decor pinned to RTL on attach (it otherwise follows the
  system locale while the app forces RTL content — the mismatch behind the
  visible side-jump), identical «کپی/بستن» order, and an LTR preview so bidi
  can never reorder the machine data. Copy still hands over the full raw
  string. No delays, no masking animations, no state hacks.
- **Discovery polish.** Top-5 suggestion cards share one tonal wash (same
  accent, no extra badges/shadows); dead `__PARTn__` markers and a duplicate
  import removed.
- **Settings copy.** The duplicated portal-import explainer is trimmed to one
  line; categories and capabilities unchanged.

### Tests

- New `SettingsDialogsTest` (6 Compose tests): RTL button order on first
  composition, order stability across recomposition, full-text copy handoff,
  semester-dialog invalid-date rejection and valid save with parity, profile
  dialog carrying no semester fields.
- Baseline: **31 suites / 206 tests, 0 failures**.

## [2.8.0] (23) — 2026-10-13 smart course discovery + settings regroup

The «افزودن درس» FAB on «دروس من» now opens a smart discovery screen instead
of the manual form: ranked suggestions computed from the real catalog groups,
current enrollments and the active optimization preference, plus the full
searchable catalog below them. Settings is regrouped into six clear
categories; all previous capabilities are kept and CSV export is added.

### Added

- **Smart discovery screen (`AddCourseScreen`):** header with addable-course
  count, offline search (name/code/department/instructor), top-5 compatible
  suggestions with computed reasons, full catalog list, and a group picker
  showing real groups with conflict state and direct enrollment.
- **`CourseSuggestionRanker` (engine, testable):** per-course ranking over
  real groups — conflict-free first, then smallest gap increase, then fewest
  new university days, then late classes only under `NO_EARLY_MORNING`, with a
  deterministic code/name/id tie-break. Incomplete time data is never treated
  as valid; no invented scores.
- **Settings «خروجی و پشتیبان»:** new CSV export (`CourseImporter.exportToCsv`)
  using the exact layout the CSV importer accepts, with a copy button next to
  the JSON export.
- **Settings «برنامه هفتگی»:** now also shows the semester start date and
  first-week parity (the even/odd basis) with a shortcut to edit them; the
  profile dialog remains the single editor.

### Fixed

- Discovery list no longer renders a card twice when every visible course is
  already a top suggestion.
- `AddCourseFlowTest`: three tests were nested inside another test body and
  never executed — flattened so all five flow tests run.

### Tests

- New `CourseSuggestionRankerTest` (18 tests), `AddCourseScreenTest`
  (4 Compose tests) and `CourseImporterCsvExportTest` (3 tests, incl.
  export→import round trip); `AddCourseFlowTest` now runs all 5 tests.
  Baseline: **30 suites / 200 tests, 0 failures**.

## [2.7.5] — 2026-10-05 update-check hotfix (independent audit)

An independent audit of the update system found that the feature could never
work in production: the HTTP-200 success path of `httpGet` had no `return`, so
the loop re-requested the endpoint forever instead of returning the body. No
update dialog could ever appear, and each networked cold start leaked a thread
hammering `api.github.com` until the process died.

### Fixed

- **`httpGet` returns the body after a 200.** One-line fix (`return
  out.toString()`); the success path now performs exactly one request.
- **Cancellation is never swallowed.** Both `UpdateChecker.checkForUpdate` and
  `CoursePlannerViewModel.checkForUpdateOnce` rethrow `CancellationException`
  instead of converting a cancelled check into a silent "no update".
- **Prompt dismissal is durable.** The «بعداً»/«دانلود» handlers suspend until
  DataStore records the version, so a kill-and-relaunch immediately after
  dismissing cannot re-show the same prompt.

### Tests

- **New `HttpGetTransportTest`** (9 tests): the transport layer that once had
  zero coverage — 200-returns-once, trusted redirect, off-host/http/no-Location
  refusals, >5-redirect guard, non-200 statuses, untrusted start URLs, request
  headers.
- **`UpdateCheckerTest`**: cancellation propagation + end-to-end over a fake
  connection asserting exactly one request.
- **New `UpdatePromptWiringTest`** (ViewModel + real `PreferencesManager`):
  prompt → «بعداً» → relaunch quiet → newer release prompts again. New
  baseline: **26 suites / 170 tests, 0 failures**.

## [2.7.4] — 2026-10-04 one-shot update prompt (GitHub-backed)

### Updating

- **One prompt per release, then silence.** On a cold start the app makes a
  single unauthenticated HTTPS request to
  `https://api.github.com/repos/Ara-0x/TermChin/releases/latest` and compares the
  release tag with the installed `versionName`. Only when the release is strictly
  newer does a Persian dialog appear — and it is shown at most **once per
  version**: choosing «بعداً» (Later) records that version, so the dialog never
  nags on later launches. Only a genuinely newer release can prompt again.
- **Download goes through the browser.** «دانلود» opens the APK's
  `browser_download_url` from the release (not a fixed `latest` link — the
  versioned asset name is what the release actually publishes) with a plain
  `ACTION_VIEW` intent. TermChin itself never downloads, stores, verifies or
  installs an APK, so there is no `DownloadManager`, no `FileProvider`, no
  `REQUEST_INSTALL_PACKAGES`, and no install-permission prompt. Android's system
  installer handles the install and shows its own confirmation screen.
- **Any failure is silent.** No network, a rate limit, or a malformed payload
  produces no dialog, no snackbar and no error state — the app behaves as if no
  update exists and retries on the next cold start. The request is also guarded:
  HTTPS-only, GitHub hosts only (redirects re-validated), 8-second timeouts, a
  512 KB response cap.

### Networking

- **`android.permission.INTERNET` is now the app's only permission.** Everything
  else in TermChin remains offline: no account, no analytics, no cookies, and no
  user data (courses, schedule, documents, preferences) ever leaves the device.
  The CI gate flipped with it — from "no INTERNET" to "only INTERNET, anything
  else fails the build" — and `docs/SECURITY.md` plus the release-verification
  checklist were updated to match.
### Tests

- **Six new suites pin the prompt contract** (`ReleaseVersionTest`,
  `JsonParserTest`, `GitHubReleaseParserTest` — 9 tests incl. twin-asset
  selection and the release-page fallback — `UpdateCheckerTest`,
  `UpdatePromptGateTest`, `UpdateDownloadLauncherTest`): newer/equal/older
  comparisons, malformed payloads as silent no-ops, once-per-version behaviour,
  and the exact browser hand-off. New baseline: **24 suites / 158 tests,
  0 failures**.


## [2.7.3] — 2026-10-04 neutral page chrome (professional colour)

### Theming & colour

- **The page chrome is achromatic in every theme now.** `background`,
  `surface`, `surfaceVariant`, the secondary text (`onSurfaceVariant`) and
  the outline roles used to be tinted with the theme's primary hue: Forest
  tinted 6 of its 7 light-mode chrome roles green (chroma up to 29) and all
  7 dark ones, so selecting it washed the whole screen green while the blue
  and amber accents stayed small islands. All 98 neutral-role literals
  across the 14 schemes are now pure greys **at the same relative
  luminance**, so every WCAG contrast ratio, the light/dark classification
  and the measured card/page separation (~1.11) are mathematically
  unchanged; the screen reads as "neutral canvas + coloured accents"
  instead of a single-hue wash. The accent triads themselves were already
  sound (every pair 36-180 deg apart) and are untouched.
- **New regression guard.** `AppThemePaletteTest` fails if any chrome role
  gains chroma > 6 or an accent drops below chroma 30, in both modes of
  every theme. Suite: 128 tests / 18 suites, 0 failures.

## [2.7.2] — 2026-10-04 seven-theme palette pass (colour polish)

### Messaging

- **Message flag is written before the message text.** `showInfo`/`showError`
  update `_isErrorMessage` first and `_userMessage` second, so no observer can
  ever see a `LaunchedEffect(userMessage, isErrorMessage)` recomposition with
  the new text but the stale flag — the banner and the snackbar always render
  the matching pair.

### Theming & colour

- **Every light theme now separates page, card and chip by the same measured
  steps.** The page tint was deepened so a white card clears it by a consistent
  ~1.11 contrast (was 1.05–1.07; Violet/Ocean were the lowest at 1.053/1.056),
  and the pale tone-100 containers were deepened so selected chips and the
  "even weeks" badge keep a clear fill against the page (`container/page` ≥ 1.09,
  previously as low as 1.044). Dark schemes whose card barely cleared the page
  (~1.07) were lifted to ~1.11.
- **Amber's second accent is finally a second colour.** Its `secondary` was a
  burnt orange only ~9° from the amber primary, so the home metric cards and the
  settings swatch drew one colour twice; it is now a plum (light) / violet
  (dark), giving a gold–plum–teal triad.
- **Ocean's accents were pulled apart.** Teal primary plus royal-blue secondary
  sat only ~25–28° apart (visually close to the indigo theme); the secondary
  moved to indigo and the tertiary to a fuchsia dusk, so every accent pair is now
  46–52° apart.
- **New regression guard.** `AppThemePaletteTest` now fails if any theme's
  primary/secondary/tertiary hues come within 20° of one another; the suite keeps
  re-verifying WCAG contrast for all 14 schemes (light + dark). Suite: 127 tests
  / 18 suites, 0 failures.

## [2.7.1] — 2026-10-04 byte-level .mht parsing (import fix)

### Data import

- **Picking a Chrome/Edge `.mht` no longer fails with "no courses found".**
  The extractor decoded the whole archive as text; raw binary images inside a
  Blink single-file save are not valid UTF-8, so the charset fallback
  corrupted the Persian HTML and the courses table could not match. Parsing is
  now byte-level: headers/boundaries are scanned on a 1:1 ISO-8859-1 view and
  each part body is decoded by its own transfer encoding + charset.
- **Regression tests.** `raw binary image part does not corrupt the courses
  table` reproduces the on-device failure (with a sanity assertion that
  whole-file UTF-8 decoding of the fixture fails), and the real-save fixture
  test now prints `MHT_FIXTURE_USED` so a silently-skipped run cannot pass
  again. Suite: 126 tests / 18 suites, 0 failures; verified against a real
  portal `.mht` (157 courses parsed).

## [2.7.0] — 2026-10-04 MHTML (.mht) portal import, full-line course names & export copy

### Data import

- **Portal picker accepts Chrome/Edge single-file saves (.mht).**
  `SettingsScreen` now reads the picked portal file as bytes and
  `CoursePlannerViewModel.importPortalBytes` sniffs MHTML vs plain HTML:
  MHTML is unwrapped by the new `MhtHtmlExtractor` (RFC 2046 boundary
  splitting, header folding, quoted-printable/base64 decoding, UTF-8 with a
  Windows-1256 fallback), then parsed by the unchanged `PooyaHtmlParser`.
  HTML files behave exactly as before. Copy-paste flows still use the same
  `importPortalHtml` path.
- **Archive-aware errors.** A menu-only save (login page, no courses table)
  no longer parses as "zero courses found": it reports which archive state
  was found (no HTML part / no courses table / unreadable file).
- **Scored table selection.** `PooyaHtmlParser` now scores every `<table>`
  by its header row (شماره درس + نام درس + ظرفیت/استاد + tooltips) instead
  of taking the first match, so the filter-form table (faculty select) on
  full-page saves can no longer win over the courses list.
- **New tests.** `MhtHtmlExtractorTest` (+9, suite green): frame picking,
  QP/base64 decoding, menu-only and html-less archives, malformed input,
  end-to-end MHT→parser, plus an env-gated (`TERMCHIN_MHT_FIXTURE`) check
  against a real Chrome .mht save. Suite is 125 tests / 18 suites, 0 failures.

### Courses UI

- **Course names own the full card line.** `CourseCard` header is now three
  rows: full-width name (wraps to a second line), a chips `FlowRow` (units +
  documents) sharing a row with the fixed action cluster, then a wrapping
  code/department row — long Persian names like «برنامه نویسی مبتنی بر وب»
  no longer lose characters to same-row chips. `CatalogQuickAddCard` got the
  same treatment (full-width two-line name; the add button keeps its slot).
  No colors, paddings, testTags or behaviour changed.

- **Copy button on the JSON export dialog.** The dialog only previewed the
  JSON; it now has a «کپی» button (testTag `export_json_copy_button`) that
  copies the **full** export text via the shared `copyTextToClipboard`
  choke-point in `TimetableExporter` — the schedule copy on Home is
  unchanged and now funnels through the same function.

## [2.6.0] — 2026-09-29 signing-key migration, data-integrity fixes & UI polish

### Security / build

- **Signing key rotated.** The historical key that signed the released APKs
  (v2.0.0–v2.5.0, certificate SHA-256 `fcced2ea…`, `CN=Android Debug`) is
  retired, because its private key had been committed to this public
  repository. Official APKs are now signed with a dedicated release key —
  `CN=TermChin Release`, SHA-256
  `0d38aa655105b0af6a0c0a1d26b37dbb872d20b6b4ab63fbeb9f88aa195adda0` — generated
  outside the Git working tree and handed to the build only through the
  environment / GitHub Actions secrets.
- **No silent fallbacks.** `assembleRelease` now depends on the
  `verifyReleaseSigning` task, which fails the build with an explicit message
  when the keystore or a password is missing: a release is never unsigned and
  never debug-signed. Debug builds keep AGP's local debug keystore.
- **The signing guard validates values, not just their presence.**
  `verifyReleaseSigning` now opens the keystore with
  `RELEASE_KEYSTORE_PASSWORD`, requires `RELEASE_KEY_ALIAS` to be a private-key
  entry in it, and requires `RELEASE_KEY_PASSWORD` to decrypt that entry. A
  typo'd or rotated secret therefore fails in seconds, naming the broken value,
  instead of failing later during packaging (or worse, producing an artifact
  nobody expected). All four failure modes were exercised: no variables, wrong
  alias, wrong keystore password, wrong key password.
- **CI builds the release variant.** `.github/workflows/build-apk.yml` restores
  `RELEASE_KEYSTORE_BASE64` into `$RUNNER_TEMP` (outside the workspace), removes
  it after the job, aborts when any signing secret is missing, assembles
  `assembleRelease`, and its signature gate now pins the NEW fingerprint — a
  debug-signed or otherwise wrong APK fails the run.
- **Stricter CI gates and least privilege.** The workflow requests `contents:
  read` by default and grants `contents: write` only to a separate `release`
  job that runs on `v*` tags and depends on the build job, so a build from a
  branch can never publish a release. A signing pre-flight step runs
  `verifyReleaseSigning` before the test/build steps, the signature gate also
  asserts that the retired fingerprint never appears, and a new **Offline &
  backup gate** inspects the built APK for `android.permission.INTERNET` and
  `android:allowBackup=false`. Both assets (plain and cache-busting name) travel
  to the publish job in one artifact, which is what the release job asserts.
- **Signing interface is deterministic.** Release signing reads exactly the four
  `RELEASE_*` environment variables: the legacy `STORE_PASSWORD` /
  `KEY_PASSWORD` names, the non-secret `gradle.properties` values
  (`KEYSTORE_PATH` / `KEY_ALIAS`) and every `-P` fallback are gone, and an unset
  keystore path resolves to a non-existent placeholder instead of a plausible
  file in the project root.
- **History cleanup.** The compromised blob is removed from every reachable
  branch and tag with `git filter-repo` plus a force-push, so the old commit is
  no longer reachable from repository refs.
- **Breaking change for installs.** Because the certificate changed, Android
  refuses an update over v2.0.0–v2.5.0
  (`INSTALL_FAILED_UPDATE_INCOMPATIBLE`): users must uninstall once and then
  install the new APK. Details and remaining risks: `docs/SECURITY.md`.

### UI / UX polish

- **One card radius app-wide.** Cards, section surfaces and dialogs were using
  14, 16, 18 and 20 dp interchangeably for the same job. They now all use the
  16 dp that the majority already used (Settings sections, the Courses search
  surface, the conflict banner, the FAB). Geometry, spacing and layout are
  untouched — only the corner radius moved.
- **Form labels share one size.** The add/edit course and add/edit group dialogs
  mixed 11 sp and 12 sp field labels; every label now uses the same token
  (`labelMedium`, 11.5 sp) that the filter chips already used.
- **Result metrics follow the type scale.** The “why this schedule?” tiles mixed
  hard-coded 9.5 / 10.5 / 14.5 sp sizes; they now use the typography tokens, so
  the smallest line is no longer below the app's smallest text size.
- **The generator no longer looks frozen.** `runScheduleGenerator` reports a
  busy flag: while it searches, the button is disabled and reads
  «در حال محاسبهٔ برنامه…», and a second tap cannot queue another run. The flag
  is cleared on completion, failure and cancellation, so it can never stick.
- **Dark-mode accents are theme-aware.** The bookmark star and the five
  document-category colours were hard-coded; they now have light/dark variants
  (new tokens in `Color.kt`) so they keep their contrast on both surfaces. The
  “is this palette dark?” rule that the conflict banner used inline moved into a
  shared `isDarkTheme()` helper and is now used by all three call sites.

### Privacy

- **OS backup and device-to-device transfer are disabled.**
  `android:allowBackup="false"`, and the `dataExtractionRules` /
  `fullBackupContent` attributes are removed together with
  `res/xml/backup_rules.xml` and `res/xml/data_extraction_rules.xml`, so Android
  can no longer copy the database or preferences to a cloud account or another
  device. The app's own JSON export remains the only backup path. Documented in
  `README.md` and `docs/SECURITY.md`, and enforced by the CI gate above.

### Fixed (data integrity)

- **Importing a backup twice no longer duplicates data.** JSON/CSV restore wrote
  rows with `insertAll`; it now writes through `syncCourse`, so a course that
  already exists (matched through `normalizeCode`) is updated in place, section
  codes are matched the same way, and enrollment / generator ticks are
  preserved. `RepositoryImportTest` covers re-import, normalized matching and
  tick preservation — all three fail on the previous implementation.

## [2.5.0] — 2026-09-28 integrity pass

### Fixed (critical data safety)

- **Startup database wipe removed.** `CoursePlannerViewModel.init` used to run
  `repository.clearAllData()` whenever the DataStore marker
  `release_clean_courses_v1` was absent — and the marker defaults to *false*, so
  one missing flag (fresh/restored DataStore) erased courses, groups, sessions,
  enrollments and documents on the next launch. The whole mechanism (marker
  API + `init` block) is gone; nothing may delete user data automatically, and
  `StartupDataPreservationTest` now guards that invariant (existing data +
  missing marker + app start ⇒ data intact).
- **Incomplete schedules can no longer be applied.**
  `ScheduleSearchResult.isComplete` / `GenerationState.isComplete` /
  `canApplyCurrent` express the state; the Apply button is disabled with an
  explanatory note and `applyCurrentGeneratedSchedule()` refuses the write, while
  `CourseRepository.applySchedule` independently refuses any candidate that does
  not cover every course selected for generation (`ApplyScheduleResult.Incomplete`
  names the missing courses). The current enrollments are never destroyed by a
  partial plan. `skippedCourses` kept its role (informational report).
- **Duplicate course codes are impossible at the data layer.** Code uniqueness
  is now checked with one canonical normalization (`trim()` + upper-case, see
  `normalizeCode`) in `addManualCourse` **and** `updateCourseDetails`, so
  "MATH101", " math101 " and "Math101" are one course. Refusals return typed
  results the UI turns into messages (`AddCourseResult` /
  `UpdateCourseResult.BlankCode`).
- **Duplicate group codes are impossible inside a course.** Same normalized
  uniqueness per course for `addSectionToCourse` / `updateSectionDetails`; the
  same group number under a *different* course stays valid.
- **Overlapping sessions rejected before persistence.** New
  `engine/SectionSessionValidator` (single implementation shared by the add/edit
  dialogs and the repository) rejects same-day, same-parity, time-overlapping
  sessions of one group, honouring the existing parity rule
  (EVERY×EVERY/ODD/EVEN and ODD×ODD/EVEN×EVEN clash, ODD×EVEN does not) plus
  unparseable/reversed times. Imported catalog data is not run through it (the
  parsers own their format and the import path is unchanged).
- **No synthesized identifiers.** The `CRS-${timestamp%10000}` course code and
  the `ifBlank { "01" }` group code fallbacks are gone: a blank code is an
  explicit validation error in the dialogs and in the repository.
- **Import I/O failures are no longer fake-empty files.**
  `readImportText` now throws when the stream cannot be opened (it used to
  return `""`), and Settings reports four distinct outcomes: file read failed →
  "خواندن فایل ناموفق", file empty → "فایل خالی", read-but-no-courses → the
  parser's message, success → the parser's summary. JSON/CSV pickers got the
  same treatment. Parser behavior untouched.
- **Remaining raw `viewModelScope.launch` writes** (course/generator toggles,
  section enrollment, document bookmarks, manual course/group creation) now go
  through `launchDbWrite`, so a failed write always produces a logged, visible
  error instead of a UI that pretends the write succeeded.

### Changed (scheduler scoring)

- **Parity-aware scoring metrics.** `weeklyActiveDays` /
  `weeklyEarlyMorningCount` charge a biweekly-only day/session 0.5 (the class
  meets every other week) instead of 1.0; the integer `activeDaysCount` /
  `earlyMorningClassCount` stay the *union* view used for display ("days you
  must keep free"). Both rules are documented at their definition and covered
  by tests.
- **Comments now match the weights.** "each day above 3 drops 5 points" was
  wrong (the code always used 6); all weights are named constants with the
  table documented next to `evaluateSchedule`. Scores are unchanged except for
  the intentional parity averaging above.
- **Score breakdown always equals the displayed score.** `ScoredSchedule` gained
  `rawScore`, and when the 0..100 clamp bites, an explicit
  "محدودسازی امتیاز به بازهٔ ۰ تا ۱۰۰" row is added so the rows sum to the
  shown number (tests cover in-range, below-zero and the max case).

### Removed

- `feature/portal/PortalWebViewScreen.kt`: an unreferenced WebView screen with
  no `INTERNET` permission in the manifest (dead code from the abandoned
  in-app-browser idea). The official import workflow remains "save the page as
  HTML → import the file → process locally"; no scraping was added.

### Security / repository hygiene

- Verified (fingerprint compared offline, nothing printed): the distribution
  keystore blob was committed in `e0eb70e` and deleted in `7b2b5a1`, but **at
  that time** it was still in the **public** repository's history and it was the
  very key that signed releases (`fcced2ea…`). Findings and impact are
  documented in `docs/SECURITY.md`; a CI **secret-hygiene gate** fails any
  build that tracks a keystore-like file again. Both remediation options have
  since been carried out — see the `[unreleased]` section at the top.
- README rewritten for accuracy: TermChin repo/URLs, honest offline wording
  (no `INTERNET` permission at all), Top-K + `maxLeaves` truncation instead of
  "all combinations", the 4-step HTML-file import workflow (no automatic portal
  login/scraping), MVVM + Repository (no "Clean Architecture" claim), removed
  the deleted WebView entry, and documented the version history through 2.5.0.

## [2.4.0] — 2026-09-28 audit pass

### Added

- **Global error snackbar.** Repository/DB write failures no longer die
  silently in `viewModelScope`: every write goes through `launchDbWrite`,
  which logs the exception and shows a Persian error snackbar hosted in
  `MainActivity` (info vs. error styling, auto-dismiss).
- **Preference re-run.** Changing the optimization preference now re-runs the
  full schedule search instead of re-ranking only the previous top-12
  retained combinations — the previously "impossible to recover" better
  schedule can win again.
- **Deterministic ranking.** `ScheduleEngine.rankingComparator`
  (score → gaps → active days → early classes → section-id) used by top-K
  insertion, final ordering and `rankSchedules`; covered by the new
  `RankingDeterminismTest`.
- **Gradle wrapper** (`gradlew`, `gradlew.bat`,
  `gradle/wrapper/gradle-wrapper.jar`) pinned to Gradle 9.3.1, so any machine
  and CI build the same way without a preinstalled Gradle.
- **Audit trail:** `docs/AUDIT.md` (+ parts 2–3) and this changelog.

### Changed

- **Courses screen split & de-scanned.** `CoursesScreen.kt` 1550 → 900
  lines; behavior-identical extractions into
  `ui/screens/courses/{CourseCard,CatalogQuickAdd,CoursesEmptyStates}.kt`.
  O(docs) render-path scans replaced by ViewModel-computed maps
  (`sectionsByCourse`, `documentCountByCourse`, `departmentNames`,
  `catalogOnlyCourseCount`).
- **`CoursePlannerViewModel` decomposition** without public-API changes:
  derived `StateFlow`s for the Courses-screen aggregates, shared
  `showInfo/showError/launchDbWrite` error plumbing, single-pass grouping in
  the generator.
- **Score honesty.** `testRealScore_noFakeHundredAndExplainableBreakdown` now
  asserts the real invariant (`sum(deltas) == score`, one positive base row)
  — the engine always scored 60, the old test double-counted the +100 base.
- **Dependency hygiene.** `gradle/libs.versions.toml` dropped ~15 unused
  libraries/plugins (camera, location, Retrofit/Moshi/OkHttp, Coil,
  accompanist, navigation-compose, Firebase, credentials, secrets &
  google-services plugins) and `app/build.gradle.kts` dropped the
  commented-out stubs. The legacy web prototype was out of the Android build
  and is deleted in the "Removed" section below.

### Removed

- **Legacy web prototype deleted.** The pre-Android React/Vite prototype
  (`src/App.tsx`, `src/main.tsx`, `src/index.css`,
  `src/utils/{defaultData,parser}.ts`, `index.html`, `package.json`,
  `tsconfig.json`, `vite.config.ts`, `metadata.json` — ~130 KB) never
  participated in the Gradle build (`settings.gradle.kts` includes only
  `:app`, and no workflow, build script or source file referenced it), so it
  was pure dead weight that made every clone look like a mixed JS/Android
  project. It stays available in git history if it is ever needed again.

### Security / build

- **Keystore hygiene.** `debug.keystore.base64` untracked; `*.jks`,
  `*.keystore`, `*.base64` and `.ci-secrets/` gitignored. Local debug builds
  use AGP's standard auto-generated keystore (fresh clones build with zero
  setup). Release signing reads only non-secret values from
  `gradle.properties` (`KEYSTORE_PATH`, `KEY_ALIAS`) and passwords **only**
  from the environment (`STORE_PASSWORD`/`KEY_PASSWORD`) or `-P` — no
  defaults, no committed file; without them the release APK is unsigned by
  design. Because the released APKs are debug-signed, the debug key *is* the
  distribution key: CI restores it from the `DEBUG_KEYSTORE_BASE64`
  repository secret into `.ci-secrets/debug.keystore` and hands it to the
  build explicitly through `CI_KEYSTORE_PATH` (relying on AGP's implicit
  `~/.android/debug.keystore` silently produced a throwaway key and an APK
  that could not update installed builds).
- **Signature gate.** `build-apk.yml` verifies the built APK's signer
  certificate against the public SHA-256 fingerprint of the historical
  release key and fails the run on any mismatch, so a signature-breaking
  release can never be published again.
- **CI gates.** `build-apk.yml` now (1) runs `testDebugUnitTest` before
  assembling, (2) derives `versionCode`/`versionName` from
  `app/build.gradle.kts` instead of hardcoding them, (3) on `v*` tags fails
  the release when `versionName != tag` or `versionCode` is not strictly
  greater than the previous tag's code.

### Fixed

- Baseline unit-test failure (`expected:<60> but was:<100>`) — see
  "Score honesty" above; `testDebugUnitTest` is green (0 failures).
- `init` cleanup logs instead of crashing; import DB failures surface as an
  error snackbar instead of vanishing.