# Notifications & home-screen widgets

TermChin's notification system and widgets are implemented natively for Android
(Kotlin/Jetpack Compose, Room, DataStore, AlarmManager and RemoteViews). There is
no iOS target in this repository, so the iOS equivalents of local notification
scheduling, time-sensitive interruption levels, Live Activities and WidgetKit
home-screen widgets are intentionally not provided. The shared behaviour
(categories, reminder rules, deep links and data snapshots) lives in
platform-neutral Kotlin objects so a future iOS client can reuse the same
contracts if one is added.

## Notification pipeline

- `notifications/ReminderSchedule.kt` is the pure planner. It computes class,
  exam, attendance, semester and registration events from real timetable, exam
  and attendance data, with deterministic event keys for duplicate prevention,
  category gating and per-exam/global switches.
- `notifications/ReminderScheduler.kt` persists the planned alarms with
  `AlarmManager`, cancels stale codes, records timetable-change notices and
  loads attendance conditions from the real attendance engine.
- `notifications/ReminderAlarmReceiver.kt` applies `NotificationDeliveryPolicy`
  (master switch, OS `POST_NOTIFICATIONS` permission, quiet hours, sound and
  vibration), records every event in the in-app history, posts the system
  notification only when allowed, then resyncs alarms and refreshes widgets.
- `notifications/NotificationCenter.kt` owns the JSON-backed history store,
  read/unread state, delivery-key store, deep-link encoding and relative time /
  day grouping helpers.
- `ui/screens/NotificationCenterScreen.kt` is the in-app center reachable from
  the home bell and badge (filters, Today/Yesterday/Earlier groups, mark read,
  mark all read, clear history and deep links).
- `ui/screens/SettingsScreen.kt` exposes «اعلان‌ها و یادآوری‌ها», separates the
  internal master switch from the Android permission, explains denial and links
  to system settings. All preferences are persisted in DataStore and included
  in backups.

Deep links are encoded as stable strings (`home`, `schedule`, `exams`,
`exams_add`, `attendance`, `notifications`, `courses`, `course:{id}`,
`exam:{id}`) and handled on both cold start and `onNewIntent`.

## Widgets

Four native `AppWidgetProvider`s render real data through
`widget/WidgetSnapshots.kt` and `widget/ScheduleWidgetUpdater.kt`:

| Widget | Small | Medium | Large |
| --- | --- | --- | --- |
| کلاس بعدی | next/ongoing class | + location, countdown, following class | + today's session preview |
| برنامه امروز | next class + summary | next 2–3 sessions | full timeline with state labels |
| امتحان بعدی | course + countdown | + date, time, type, location, next exam | + upcoming exam list |
| وضعیت ترم | percent + remaining days | + current week and progress | + term start/end dates |

Widgets compute their state at render/refresh time from the same repository
flows that feed the app (courses, timetable, exams, semester settings and
attendance cancellations), refresh after every relevant data/preference change
and on widget resize, and never poll from the app. Tap targets use deep links:
next class opens the timetable, today rows open the related course (or the
timetable), exams open the exam details (or the exams list) and semester opens
the home overview. Empty, completed and not-configured states are calm and
honest; cancelled sessions are excluded and never shown as current.
