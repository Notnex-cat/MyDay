package com.notnex.myday.ui.screens.mainactivity

import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp
import com.notnex.myday.ui.theme.MyDayTheme
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/** Листаемая полоса недель; нажатие на день выбирает его. */
@Composable
internal fun WeekStrip(
    onDateSelected: (LocalDate) -> Unit,
    pillEpochDay: () -> Float,
    pagerState: PagerState,
    firstWeekStart: LocalDate,
    modifier: Modifier = Modifier,
) {
    val locale = LocalConfiguration.current.locales[0]
    val today = LocalDate.now()

    val sidePadding = MyDayTheme.spacing.sm
    val pillColor = MaterialTheme.colorScheme.primaryContainer
    val todayColor = MaterialTheme.colorScheme.secondaryContainer

    // Форматтеры считаются один раз, а не при каждой перерисовке.
    val dayOfWeekFormatter =
        remember(locale) { DateTimeFormatter.ofPattern("E", locale) } // «Пн»
    val dayOfMonthFormatter =
        remember(locale) { DateTimeFormatter.ofPattern("d", locale) } // «26»

    LaunchedEffect(pagerState) {
        // Неделя листается, как только таблетка ближе к дню другой недели, ещё во время свайпа:
        // settledPage пейджера дней меняется только после долгого хвоста его анимации.
        snapshotFlow { pillEpochDay().roundToLong() }
            .map { day ->
                ChronoUnit.WEEKS.between(firstWeekStart, LocalDate.ofEpochDay(day)).toInt()
            }
            .distinctUntilChanged()
            .collectLatest { target ->
                // Пружина по умолчанию проскакивает неделю слишком резко.
                pagerState.animateScrollToPage(target, animationSpec = tween(WEEK_SCROLL_MS))
            }
    }

    HorizontalPager(state = pagerState, modifier = modifier) { page ->
        val weekStart = firstWeekStart.plusWeeks(page.toLong())
        val weekStartDay = weekStart.toEpochDay()
        // Таблетку рисует только её неделя, и не дальше понедельника и воскресенья:
        // иначе на стыке недель видны обрезки с обеих страниц.
        val pillDayInWeek: () -> Float? = {
            val index = pillEpochDay() - weekStartDay
            if (index.roundToInt() in 0..6) index.coerceIn(0f, 6f) else null
        }
        // Равные ячейки (weight) — «таблетка» выбранного дня одной ширины в любом месте недели.
        Box {
            // Фон дней рисуется здесь, а не в ячейках: таблетка выбранного дня едет вслед за
            // пальцем между ячейками. clipToBounds — чтобы таблетка соседней недели не заезжала
            // на эту, пока листается сама неделя.
            Canvas(
                Modifier
                    .matchParentSize()
                    .clipToBounds()
            ) {
                val padding = sidePadding.toPx()
                val inset = DayCellInset.toPx()
                val cellWidth = (size.width - 2 * padding) / 7
                val pillSize = Size(cellWidth - 2 * inset, size.height)
                val corner = CornerRadius(minOf(pillSize.width, pillSize.height) / 2)

                // index дробный: 2.5 — таблетка посередине между средой и четвергом.
                fun pillAt(index: Float, color: Color) = drawRoundRect(
                    color = color,
                    topLeft = Offset(padding + index * cellWidth + inset, 0f),
                    size = pillSize,
                    cornerRadius = corner,
                )

                val todayIndex = today.toEpochDay() - weekStartDay
                if (todayIndex in 0..6) pillAt(todayIndex.toFloat(), todayColor)
                // Выбранный день рисуется вторым и проезжает поверх «сегодня».
                pillDayInWeek()?.let { pillAt(it, pillColor) }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = MyDayTheme.spacing.sm)
            ) {
                for (daysFromMonday in 0L..6L) {
                    val date = weekStart.plusDays(daysFromMonday)
                    DayCell(
                        dayOfWeek = date.format(dayOfWeekFormatter),
                        dayOfMonth = date.format(dayOfMonthFormatter),
                        pillCoverage = {
                            pillDayInWeek()?.let { (1 - abs(it - daysFromMonday)).coerceIn(0f, 1f) } ?: 0f
                        },
                        onClick = { onDateSelected(date) },
                    )
                }
            }
        }
    }
}

@Composable
private fun RowScope.DayCell(
    dayOfWeek: String,
    dayOfMonth: String,
    pillCoverage: () -> Float, //0f — таблетки нет, 1f — таблетка ровно на этом дне
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .weight(1f)
            .padding(horizontal = DayCellInset)
            .clip(CircleShape)
            .clickable(onClick = onClick)
            .padding(vertical = MyDayTheme.spacing.sm),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        BasicText(
            text = dayOfWeek,
            style = MaterialTheme.typography.labelSmall,
            color = {lerp( colors.onSurfaceVariant, colors.onPrimaryContainer, pillCoverage())},
        )
        BasicText(
            text = dayOfMonth,
            style = MaterialTheme.typography.titleMedium,
            color = {lerp(colors.onSurface, colors.onPrimaryContainer, pillCoverage())},
            modifier = Modifier.padding(top = MyDayTheme.spacing.xxs),
        )
    }
}

// Зазор между соседними днями: и у ячейки, и у таблетки под ней.
private val DayCellInset = 2.dp
