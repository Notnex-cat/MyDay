package com.notnex.myday.ui.screens.mainactivity

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.notnex.myday.R
import com.notnex.myday.data.NOT_RATED
import com.notnex.myday.data.ScheduleEntity
import com.notnex.myday.data.TIME_FORMAT
import com.notnex.myday.data.isRated
import com.notnex.myday.ui.CARD_EXPLODE_BOUNDS_KEY
import com.notnex.myday.ui.navigation.toDayNoteRoute
import com.notnex.myday.ui.theme.MyDayTheme
import com.notnex.myday.ui.theme.RatingBar
import com.notnex.myday.ui.theme.ratingColor
import com.notnex.myday.viewmodel.MyDayViewModel
import java.time.LocalDate
import java.time.LocalTime

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun SharedTransitionScope.DayPage(
    date: LocalDate,
    now: LocalTime,
    myDayViewModel: MyDayViewModel,
    navController: NavController,
    animatedVisibilityScope: AnimatedVisibilityScope,
    onItemClick: (ScheduleEntity) -> Unit,
) {

    val day by remember(date) { myDayViewModel.observeDay(date) }.collectAsStateWithLifecycle(null)
    val schedule by remember(date) { myDayViewModel.observeSchedule(date) }.collectAsStateWithLifecycle(emptyList())

    // Тема могла смениться, пока экран был в фоне (в настройках). Уже созданные элементы
    // ленивого списка тогда не всегда получают новые цвета — часть карточек оставалась
    // в старой теме. Ключ по палитре пересоздаёт список целиком; цена — прокрутка наверх.
    key(MyDayTheme.palette) {
        LazyColumn(modifier = Modifier.fillMaxSize()) {
            val note = day?.note.orEmpty()
            val aiFeedback = day?.aiFeedback.orEmpty()
            item(key = "rating") {
                MainCard {
                    DayRating(
                        rating = day?.score ?: NOT_RATED,
                        onRatingChanged = {
                            myDayViewModel.setRating(
                                date,
                                it
                            )
                        },
                    )
                }
            }
            item(key = "note") {
                MainCard(
                    // У заголовка titleMedium высокая строка, над буквами уже есть воздух.
                    topPadding = MyDayTheme.spacing.xs,
                    modifier = Modifier
                        .sharedBounds(
                            sharedContentState = rememberSharedContentState(
                                key = CARD_EXPLODE_BOUNDS_KEY
                            ), animatedVisibilityScope = animatedVisibilityScope
                        )
                        .clickable { navController.navigate(date.toDayNoteRoute()) },
                ) {
                    Text(
                        text = stringResource(R.string.day_note_title),
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        text = note.ifEmpty { stringResource(R.string.write_something) },
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (note.isEmpty()) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurface,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = MyDayTheme.spacing.xs),
                    )
                }
            }
            if (aiFeedback.isNotEmpty()) {
                item(key = "assistant") {
                    MainCard(
                        containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                        modifier = Modifier.clickable {
                            navController.navigate(
                                date.toDayNoteRoute()
                            )
                        },
                    ) {
                        Text(
                            text = "✦ " + stringResource(R.string.assistant_title),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                        )
                        Text(
                            text = aiFeedback.withoutMarkdown(),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = MyDayTheme.spacing.xs),
                        )
                    }
                }
            }
            item {
                Text(
                    modifier = Modifier.padding(
                        start = MyDayTheme.spacing.md, end = MyDayTheme.spacing.md
                    ),
                    text = stringResource(R.string.schedule),
                    style = MaterialTheme.typography.titleMedium
                )
            }
            scheduleItems(
                date = date,
                time = now,
                schedule = schedule,
                onItemClick = onItemClick
            )
        }
    }
}

@Composable
private fun DayRating(
    rating: Double,
    onRatingChanged: (Double) -> Unit,
) {
    Text(
        text = stringResource(R.string.how_day_gone),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = MyDayTheme.spacing.xs),
    ) {
        // weight(1f) у звёзд: они занимают всё свободное место, и цифра уходит к правому краю.
        RatingBar(
            modifier = Modifier.weight(1f),
            rating = rating,
            onRatingChanged = onRatingChanged,
            starsColor = MyDayTheme.palette.ratingColor(rating)
                ?: MaterialTheme.colorScheme.outlineVariant
        )
        Text(
            // Целая оценка без «.0»: «4», а не «4.0»; не оценено — прочерк.
            text = when {
                !rating.isRated -> "—"
                rating % 1.0 == 0.0 -> rating.toInt().toString()
                else -> rating.toString()
            },
            style = MaterialTheme.typography.headlineSmall,
        )
    }
}

private fun LazyListScope.scheduleItems(
    date: LocalDate,
    time: LocalTime,
    schedule: List<ScheduleEntity>,
    onItemClick: (ScheduleEntity) -> Unit
) {
    val today = LocalDate.now()
    val currentIndex = schedule.indexOfLast { !it.time.isAfter(time) }
    if (schedule.isEmpty()) {
        item {
            Text(
                modifier = Modifier.padding(
                    start = MyDayTheme.spacing.md,
                    end = MyDayTheme.spacing.md,
                    top = MyDayTheme.spacing.xs,
                    bottom = MyDayTheme.spacing.xs
                ),
                text = stringResource(R.string.schedule_empty),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    } else {
        itemsIndexed(schedule, key = { index, item -> item.id }) { index, item ->
            val state = when {
                date.isBefore(today) -> ItemState.Past
                date.isAfter(today) -> ItemState.Future
                index < currentIndex -> ItemState.Past
                index == currentIndex -> ItemState.Present
                else -> ItemState.Future
            }

            val dotColor = MyDayTheme.palette.ratingColor(item.score) ?: when (state) {
                ItemState.Past -> MaterialTheme.colorScheme.outlineVariant
                ItemState.Present -> MaterialTheme.colorScheme.primaryContainer
                ItemState.Future -> MaterialTheme.colorScheme.outline
            }
            val dotSize = if (state == ItemState.Present) 14.dp else 10.dp
            val boldTime = if (state == ItemState.Present) FontWeight.Bold else FontWeight.Normal
            val boldText =
                if (state == ItemState.Present) FontWeight.SemiBold else FontWeight.Normal

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .height(IntrinsicSize.Min)
                    .fillMaxWidth()
                    .padding(start = MyDayTheme.spacing.md, end = MyDayTheme.spacing.md)
                    .clickable { onItemClick(item) }) {
                Text(
                    text = item.time.format(TIME_FORMAT),
                    modifier = Modifier.width(56.dp),
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = boldTime,
                    textAlign = TextAlign.Center
                )
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .width(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        Modifier.fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .background(if (index == 0) Color.Transparent else MaterialTheme.colorScheme.outlineVariant)
                                .width(2.dp)


                        )
                        Box(
                            Modifier
                                .size(dotSize)
                                .clip(CircleShape)
                                .background(dotColor)

                        )
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .background(if (index == schedule.lastIndex) Color.Transparent else MaterialTheme.colorScheme.outlineVariant)
                                .width(2.dp)


                        )
                    }
                }
                Text(
                    text = item.scheduleItem,
                    modifier = Modifier
                        .padding(
                            top = MyDayTheme.spacing.sm,
                            bottom = MyDayTheme.spacing.sm,
                            start = MyDayTheme.spacing.xs,
                            end = MyDayTheme.spacing.xs
                        )
                        .weight(1f),
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = boldText
                )
                if (state == ItemState.Present) {
                    Box(
                        Modifier
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.secondaryContainer)
                            .padding(
                                start = MyDayTheme.spacing.sm,
                                end = MyDayTheme.spacing.sm,
                                top = MyDayTheme.spacing.xxs,
                                bottom = MyDayTheme.spacing.xxs
                            )

                    ) {
                        Text(
                            stringResource(R.string.now),
                            textAlign = TextAlign.Center,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                }
            }
        }
    }
}

// Нейросеть отвечает с разметкой Markdown; в превью из трёх строк звёздочки и решётки — мусор.
private fun String.withoutMarkdown(): String =
    replace(Regex("[*_`#]+"), "").replace(Regex("\\s+"), " ").trim()
