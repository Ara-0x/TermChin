package ir.courseplanner.app.ui.screens

import android.view.View
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import ir.courseplanner.app.data.backup.BackupArchive
import ir.courseplanner.app.data.model.ClassSession
import ir.courseplanner.app.data.preferences.MAX_SEMESTER_WEEKS
import ir.courseplanner.app.data.preferences.MIN_SEMESTER_WEEKS
import ir.courseplanner.app.ui.theme.AuroraSurface
import ir.courseplanner.app.ui.theme.TermChinDesign
import ir.courseplanner.app.util.JalaliDate
import ir.courseplanner.app.util.JalaliYmd

/**
 * Settings dialogs live in their own file so the Settings control center stays
 * readable. Contracts kept stable for tests and callers:
 * - export dialogs are RTL from first composition and hand the FULL text to copy;
 * - semester-start dialog is the sole editor of start date + first-week parity;
 * - profile dialog edits identity/credit target only (no semester-start fields),
 *   validates the credit target inside the same 10..30 range the store clamps to;
 * - multi-field editors do not dismiss on an accidental outside tap.
 */

@Composable
internal fun ExportTextDialog(
    title: String,
    bodyText: String,
    copyTestTag: String,
    onDismiss: () -> Unit,
    onCopy: () -> Unit
) {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        val view = LocalView.current
        DisposableEffect(view) {
            fun pinDialogWindowRtl(v: View) {
                var parent = v.parent
                while (parent != null) {
                    if (parent is DialogWindowProvider) {
                        parent.window?.decorView?.layoutDirection = View.LAYOUT_DIRECTION_RTL
                        break
                    }
                    parent = parent.parent
                }
            }
            // Recomposition path: already attached, pin in the same frame.
            if (view.isAttachedToWindow) pinDialogWindowRtl(view)
            // First-show path: the window attaches after Dialog.show(), still
            // before its first draw.
            val attachListener = object : View.OnAttachStateChangeListener {
                override fun onViewAttachedToWindow(v: View) = pinDialogWindowRtl(v)
                override fun onViewDetachedFromWindow(v: View) = Unit
            }
            view.addOnAttachStateChangeListener(attachListener)
            onDispose { view.removeOnAttachStateChangeListener(attachListener) }
        }
        AlertDialog(
            onDismissRequest = onDismiss,
            shape = RoundedCornerShape(28.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            title = {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold)
                )
            },
            text = {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(300.dp)
                            .clip(TermChinDesign.ChipShape)
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                            .verticalScroll(rememberScrollState())
                            .padding(8.dp)
                    ) {
                        Text(
                            text = bodyText,
                            textAlign = TextAlign.Start,
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontFamily = FontFamily.Monospace,
                                fontSize = 11.sp
                            ),
                            modifier = Modifier.testTag("export_preview_text")
                        )
                    }
                }
            },
            confirmButton = {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = onCopy,
                        modifier = Modifier.testTag(copyTestTag)
                    ) {
                        Text("کپی")
                    }
                    TextButton(onClick = onDismiss) {
                        Text("بستن")
                    }
                }
            }
        )
    }
}

@Composable
internal fun BackupRestoreConfirmDialog(
    archive: BackupArchive,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    val counts = archive.manifest.counts
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(28.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.testTag("restore_backup_dialog"),
        title = {
            Text(
                text = "بازیابی کامل از فایل پشتیبان",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "با تأیید، تمام داده‌های فعلی برنامه با محتوای این فایل ZIP جایگزین می‌شوند. این عملیات قابل بازگشت نیست.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                AuroraSurface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = TermChinDesign.RowShape,
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    border = null
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        BackupCountLine("دروس", counts.courses)
                        BackupCountLine("گروه‌ها", counts.sections)
                        BackupCountLine("جلسات", counts.sessions)
                        BackupCountLine("جزوات", counts.documents)
                        BackupCountLine("پیوست‌ها", counts.attachments)
                        BackupCountLine("دروس پاس‌شده", counts.passedCourses)
                        BackupCountLine("حضور و غیاب", counts.attendanceRecords)
                        BackupCountLine("ترم‌های پایان‌یافته", counts.academicTerms)
                    }
                }
                if (archive.manifest.appVersion.isNotBlank()) {
                    Text(
                        text = "ساخته‌شده با نسخهٔ ${JalaliDate.toFaDigits(archive.manifest.appVersion)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                modifier = Modifier.testTag("restore_backup_confirm_button"),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError
                )
            ) {
                Text("جای‌گزینی داده‌ها")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("restore_backup_cancel_button")
            ) {
                Text("انصراف")
            }
        }
    )
}

@Composable
private fun BackupCountLine(label: String, value: Int) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = JalaliDate.toFaDigits(value.toString()),
            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
internal fun ImportTextDialog(
    title: String,
    placeholder: String,
    onDismiss: () -> Unit,
    onImport: (content: String, clearExisting: Boolean) -> Unit
) {
    var text by remember { mutableStateOf("") }
    var clearExisting by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(28.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        title = {
            Text(text = title, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    placeholder = {
                        Text(
                            placeholder,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(220.dp),
                    textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace)
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Checkbox(
                        checked = clearExisting,
                        onCheckedChange = { clearExisting = it }
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "پاک کردن دروس قبلی پیش از بارگذاری",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onImport(text, clearExisting) },
                enabled = text.isNotBlank()
            ) {
                Text("تأیید و بارگذاری")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("انصراف")
            }
        }
    )
}

@Composable
internal fun EditProfileDialog(
    initialName: String,
    initialMajor: String,
    initialSemester: String,
    initialCreditTarget: Int,
    onDismiss: () -> Unit,
    onSave: (
        name: String,
        major: String,
        semester: String,
        target: Int
    ) -> Unit
) {
    var name by remember { mutableStateOf(initialName) }
    var major by remember { mutableStateOf(initialMajor) }
    var semester by remember { mutableStateOf(initialSemester) }
    var creditTarget by remember { mutableStateOf(initialCreditTarget.toString()) }
    var creditTargetError by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(dismissOnClickOutside = false),
        shape = RoundedCornerShape(28.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        title = {
            Text(
                text = "ویرایش اطلاعات دانشجو",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("نام و نام خانوادگی") },
                    placeholder = { Text("مثلاً: زهرا محمدی") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("profile_name_input")
                )

                OutlinedTextField(
                    value = major,
                    onValueChange = { major = it },
                    label = { Text("رشته تحصیلی") },
                    placeholder = { Text("مثلاً: مهندسی کامپیوتر") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("profile_major_input")
                )

                OutlinedTextField(
                    value = semester,
                    onValueChange = { semester = it },
                    label = { Text("نیم‌سال تحصیلی") },
                    placeholder = { Text("مثلاً: نیم‌سال اول ۱۴۰۳-۱۴۰۴") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("profile_semester_input")
                )

                OutlinedTextField(
                    value = creditTarget,
                    onValueChange = { input ->
                        if (input.all { it.isDigit() } && input.length <= 2) {
                            creditTarget = input
                            creditTargetError = null
                        }
                    },
                    label = { Text("سقف واحد هدف (ترم)") },
                    placeholder = { Text("۲۰") },
                    singleLine = true,
                    isError = creditTargetError != null,
                    supportingText = {
                        Text(
                            creditTargetError
                                ?: "عددی بین ۱۰ تا ۳۰ واحد"
                        )
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("profile_credit_target_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val targetInt = creditTarget.normalizeDigitsForNumber().toIntOrNull()
                    if (targetInt == null || targetInt !in 10..30) {
                        creditTargetError = "سقف واحد باید عددی بین ۱۰ تا ۳۰ باشد."
                        return@Button
                    }
                    onSave(name, major, semester, targetInt)
                },
                modifier = Modifier.testTag("profile_save_button")
            ) {
                Text("ذخیره")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("profile_cancel_button")
            ) {
                Text("انصراف")
            }
        }
    )
}

/**
 * Sole editor of the semester start date and first-week parity. These drive
 * the academic even/odd-week calculation (timetable, schedule engine), so
 * they live in «تنظیمات آموزشی» — not in the student identity dialog.
 * An invalid date blocks saving and shows an inline error; it is never
 * persisted.
 */
@Composable
internal fun EditSemesterStartDialog(
    initialSemesterStart: String,
    initialFirstWeekIsOdd: Boolean,
    onDismiss: () -> Unit,
    onSave: (
        semesterStart: JalaliYmd?,
        firstWeekIsOdd: Boolean
    ) -> Unit
) {
    var semesterStartInput by remember { mutableStateOf(initialSemesterStart) }
    var semesterStartError by remember { mutableStateOf<String?>(null) }
    var firstWeekIsOdd by remember { mutableStateOf(initialFirstWeekIsOdd) }
    val parsedStart = remember(semesterStartInput) {
        semesterStartInput.takeIf { it.isNotBlank() }?.let { JalaliDate.parse(it) }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(dismissOnClickOutside = false),
        shape = RoundedCornerShape(28.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        title = {
            Text(
                text = "شروع ترم و هفته اول",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "مبنای محاسبه هفته‌های زوج و فرد و پیشرفت زمانی ترم:",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = semesterStartInput,
                    onValueChange = {
                        semesterStartInput = it
                        semesterStartError = null
                    },
                    label = { Text("تاریخ شروع کلاس‌ها (شمسی)") },
                    placeholder = { Text("مثلاً: ۱۴۰۴/۰۷/۰۵") },
                    singleLine = true,
                    isError = semesterStartError != null,
                    supportingText = {
                        when {
                            semesterStartError != null -> Text(semesterStartError!!)
                            parsedStart != null -> {
                                val epoch = JalaliDate.toEpochDay(
                                    parsedStart.year, parsedStart.month, parsedStart.day
                                )!!
                                val weekday = ClassSession.getDayName(
                                    JalaliDate.appDayIndexOfEpochDay(epoch)
                                )
                                Text("✓ $weekday، ${parsedStart}")
                            }
                            semesterStartInput.isNotBlank() -> Text("قالب درست: سال/ماه/روز، مثل ۱۴۰۴/۰۷/۰۵")
                            else -> Text("خالی بماند یعنی هفته زوج/فرد نامشخص می‌ماند.")
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("semester_start_input")
                )

                Text(
                    text = "هفته اول ترم:",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = firstWeekIsOdd,
                        onClick = { firstWeekIsOdd = true },
                        label = { Text("هفته فرد", fontSize = 11.5.sp) },
                        modifier = Modifier.weight(1f)
                    )
                    FilterChip(
                        selected = !firstWeekIsOdd,
                        onClick = { firstWeekIsOdd = false },
                        label = { Text("هفته زوج", fontSize = 11.5.sp) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (semesterStartInput.isNotBlank() && parsedStart == null) {
                        semesterStartError = "تاریخ معتبر نیست (مثلاً ۱۴۰۴/۰۷/۰۵)."
                        return@Button
                    }
                    onSave(parsedStart, firstWeekIsOdd)
                },
                modifier = Modifier.testTag("semester_start_save_button")
            ) {
                Text("ذخیره")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("انصراف")
            }
        }
    )
}

/**
 * Explicit editor for the configurable term length in weeks. The value is
 * validated inside [MIN_SEMESTER_WEEKS]..[MAX_SEMESTER_WEEKS] (1..30) before
 * it can be saved; the dialog also previews the resulting end date when the
 * semester start is already configured.
 */
@Composable
internal fun EditSemesterWeeksDialog(
    initialWeeks: Int,
    semesterStartEpochDay: Long? = null,
    onDismiss: () -> Unit,
    onSave: (weeks: Int) -> Unit
) {
    var weeksInput by remember { mutableStateOf(initialWeeks.toString()) }
    var weeksError by remember { mutableStateOf<String?>(null) }
    val parsedWeeks = remember(weeksInput) {
        weeksInput.normalizeDigitsForNumber().toIntOrNull()
    }
    val validWeeks = parsedWeeks?.takeIf { it in MIN_SEMESTER_WEEKS..MAX_SEMESTER_WEEKS }

    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(dismissOnClickOutside = false),
        shape = RoundedCornerShape(28.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.testTag("semester_weeks_dialog"),
        title = {
            Text(
                text = "طول ترم (هفته)",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "طول ترم روی پیشرفت زمانی صفحهٔ اصلی و بازهٔ ساخت جلسه‌های حضور و غیاب اثر می‌گذارد.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = weeksInput,
                    onValueChange = { input ->
                        if (input.all { it.isDigit() } && input.length <= 2) {
                            weeksInput = input
                            weeksError = null
                        }
                    },
                    label = { Text("تعداد هفته‌ها") },
                    placeholder = { Text("۱۶") },
                    singleLine = true,
                    isError = weeksError != null,
                    supportingText = {
                        when {
                            weeksError != null -> Text(weeksError!!)
                            validWeeks != null && semesterStartEpochDay != null -> {
                                val endEpochDay = semesterStartEpochDay + validWeeks * 7L
                                Text("پایان ترم: ${formatSemesterDateFa(endEpochDay)}")
                            }
                            else -> Text(
                                "عددی بین ${JalaliDate.toFaDigits(MIN_SEMESTER_WEEKS)} تا " +
                                    "${JalaliDate.toFaDigits(MAX_SEMESTER_WEEKS)} هفته"
                            )
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("semester_weeks_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (validWeeks == null) {
                        weeksError = "طول ترم باید عددی بین ۱ تا ۳۰ هفته باشد."
                        return@Button
                    }
                    onSave(validWeeks)
                },
                modifier = Modifier.testTag("semester_weeks_save_button")
            ) {
                Text("ذخیره")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("semester_weeks_cancel_button")
            ) {
                Text("انصراف")
            }
        }
    )
}

/** Confirmation before restoring every preference to its default value. */
@Composable
internal fun ResetPreferencesConfirmDialog(
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(28.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.testTag("reset_preferences_dialog"),
        title = {
            Text(
                text = "بازگرداندن تنظیمات به پیش‌فرض",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
            )
        },
        text = {
            Text(
                text = "نام و رشته، تم و پالت، تنظیمات ترم، حد غیبت و یادآوری‌ها به مقادیر پیش‌فرض برمی‌گردند. دروس، برنامهٔ هفتگی، جزوات و سوابق حضور و غیاب دست‌نخورده می‌مانند. این کار قابل بازگشت نیست.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                modifier = Modifier.testTag("reset_preferences_confirm_button"),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError
                )
            ) {
                Text("بازگردانی تنظیمات")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("reset_preferences_cancel_button")
            ) {
                Text("انصراف")
            }
        }
    )
}

/** Confirmation before emptying the weekly schedule (courses stay intact). */
@Composable
internal fun ClearScheduleConfirmDialog(
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(28.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.testTag("clear_schedule_dialog"),
        title = {
            Text(
                text = "خالی کردن برنامهٔ هفتگی",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
            )
        },
        text = {
            Text(
                text = "همهٔ گروه‌های انتخاب‌شده از برنامهٔ هفتگی حذف می‌شوند، اما لیست دروس و جزوات باقی می‌مانند. این کار قابل بازگشت نیست.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                modifier = Modifier.testTag("clear_schedule_confirm_button"),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError
                )
            ) {
                Text("خالی کردن برنامه")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("clear_schedule_cancel_button")
            ) {
                Text("انصراف")
            }
        }
    )
}
