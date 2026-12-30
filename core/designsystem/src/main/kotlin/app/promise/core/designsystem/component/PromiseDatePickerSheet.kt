package app.promise.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.promise.core.designsystem.icon.MinimalIcon
import app.promise.core.designsystem.icon.PromiseMinimalIcon
import app.promise.core.designsystem.theme.PromiseLayout
import app.promise.core.designsystem.theme.PromiseLedge
import app.promise.core.designsystem.theme.PromiseTheme
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter

private val MONTH_YEAR_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("MMMM yyyy")
private val CONFIRM_DATE_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("EEE, MMM d")

// Saturday-first weekday labels aligned with Promise's Saturday 04:00 AM weekly reset
private val WEEKDAY_LABELS = listOf("Sat", "Sun", "Mon", "Tue", "Wed", "Thu", "Fri")

/**
 * Pure Foundation Tactile Night monthly calendar picker rendered inside a [PromiseSheetModal].
 * Zero Material / Material 3 dependencies.
 */
@Composable
fun PromiseDatePickerSheet(
    visible: Boolean,
    title: String,
    initialDate: LocalDate,
    todayDate: LocalDate,
    onSelectDate: (LocalDate) -> Unit,
    onDismiss: () -> Unit,
    minDate: LocalDate? = null,
    onClearDate: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    PromiseSheetModal(
        visible = visible,
        onDismiss = onDismiss,
        modifier = modifier,
    ) {
        PromiseDatePickerContent(
            title = title,
            initialDate = initialDate,
            todayDate = todayDate,
            minDate = minDate,
            onSelectDate = onSelectDate,
            onClearDate = onClearDate,
            onClose = onDismiss,
        )
    }
}

/**
 * Inline Tactile Night calendar content reusable inside existing modal hosts without nested sheets.
 */
@Composable
fun PromiseDatePickerContent(
    title: String,
    initialDate: LocalDate,
    todayDate: LocalDate,
    onSelectDate: (LocalDate) -> Unit,
    onClose: () -> Unit,
    minDate: LocalDate? = null,
    onClearDate: (() -> Unit)? = null,
) {
    val colors = PromiseTheme.colors
    val type = PromiseTheme.typography
    var displayedMonth by remember(initialDate) { mutableStateOf(YearMonth.from(initialDate)) }
    var selectedDate by remember(initialDate) { mutableStateOf(initialDate) }

    val minMonth = minDate?.let { YearMonth.from(it) }
    val canGoPrev = minMonth == null || displayedMonth.isAfter(minMonth)

    PromiseSheetHeader(
        title = title,
        onClose = onClose,
    )

    Spacer(Modifier.height(10.dp))

    // Month switcher header
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(PromiseLayout.minTouch)
                .clip(CircleShape)
                .semantics { contentDescription = "Previous month" }
                .clickable(enabled = canGoPrev, role = Role.Button) {
                    displayedMonth = displayedMonth.minusMonths(1)
                },
            contentAlignment = Alignment.Center,
        ) {
            PromiseMinimalIcon(
                icon = MinimalIcon.ChevronRight,
                tint = if (canGoPrev) colors.paper else colors.iconInactive,
                size = 20.dp,
                modifier = Modifier.graphicsLayer { scaleX = -1f },
            )
        }

        PromiseText(
            text = displayedMonth.format(MONTH_YEAR_FORMAT),
            style = type.title,
            color = colors.paper,
        )

        Box(
            modifier = Modifier
                .size(PromiseLayout.minTouch)
                .clip(CircleShape)
                .semantics { contentDescription = "Next month" }
                .clickable(role = Role.Button) {
                    displayedMonth = displayedMonth.plusMonths(1)
                },
            contentAlignment = Alignment.Center,
        ) {
            PromiseMinimalIcon(
                icon = MinimalIcon.ChevronRight,
                tint = colors.paper,
                size = 20.dp,
            )
        }
    }

    Spacer(Modifier.height(8.dp))

    // Weekday headers (Sat .. Fri)
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        WEEKDAY_LABELS.forEach { label ->
            PromiseText(
                text = label,
                style = type.meta.copy(textAlign = TextAlign.Center),
                color = colors.textTertiary,
                modifier = Modifier.weight(1f),
            )
        }
    }

    Spacer(Modifier.height(8.dp))

    // Calendar grid rows
    val firstOfMonth = displayedMonth.atDay(1)
    val leadingBlanks = saturdayFirstOffset(firstOfMonth.dayOfWeek)
    val totalDays = displayedMonth.lengthOfMonth()
    val cells: List<LocalDate?> = buildList {
        repeat(leadingBlanks) { add(null) }
        for (day in 1..totalDays) {
            add(displayedMonth.atDay(day))
        }
        while (size % 7 != 0) {
            add(null)
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        cells.chunked(7).forEach { week ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                week.forEach { date ->
                    if (date == null) {
                        Spacer(modifier = Modifier.weight(1f).height(42.dp))
                    } else {
                        val disabled = minDate != null && date.isBefore(minDate)
                        val isSelected = date == selectedDate
                        val isToday = date == todayDate
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(42.dp)
                                .clip(CircleShape)
                                .then(
                                    when {
                                        isSelected -> Modifier.background(colors.paper)
                                        isToday -> Modifier.border(PromiseLedge.stroke, colors.violet, CircleShape)
                                        else -> Modifier
                                    },
                                )
                                .semantics {
                                    contentDescription = date.format(CONFIRM_DATE_FORMAT)
                                }
                                .clickable(enabled = !disabled, role = Role.Button) {
                                    selectedDate = date
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            PromiseText(
                                text = date.dayOfMonth.toString(),
                                style = type.meta,
                                color = when {
                                    isSelected -> colors.inkNight
                                    disabled -> colors.iconInactive
                                    else -> colors.paper
                                },
                            )
                        }
                    }
                }
            }
        }
    }

    Spacer(Modifier.height(18.dp))

    PromisePrimaryButton(
        text = "Select · ${selectedDate.format(CONFIRM_DATE_FORMAT)}",
        onClick = { onSelectDate(selectedDate) },
    )

    if (onClearDate != null) {
        Spacer(Modifier.height(10.dp))
        Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.Center,
        ) {
            PromiseSecondaryButton(
                text = "Clear deadline",
                onClick = onClearDate,
            )
        }
    }
}

private fun saturdayFirstOffset(dayOfWeek: DayOfWeek): Int = when (dayOfWeek) {
    DayOfWeek.SATURDAY -> 0
    DayOfWeek.SUNDAY -> 1
    DayOfWeek.MONDAY -> 2
    DayOfWeek.TUESDAY -> 3
    DayOfWeek.WEDNESDAY -> 4
    DayOfWeek.THURSDAY -> 5
    DayOfWeek.FRIDAY -> 6
}
