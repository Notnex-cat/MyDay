package com.notnex.myday.ui.screens.mainactivity

import android.content.Intent
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.Scaffold
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.notnex.myday.R
import com.notnex.myday.auth.AuthViewModel
import com.notnex.myday.data.NOT_RATED
import com.notnex.myday.ui.Settings
import com.notnex.myday.viewmodel.MyDayViewModel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters
import java.time.temporal.WeekFields
import kotlin.math.abs
import kotlin.time.Duration.Companion.seconds

internal const val WEEK_SCROLL_MS = 375

private const val DAY_PAGES = 20_000
private const val TODAY_PAGE = DAY_PAGES / 2

// Полоса недель покрывает те же дни, что листалка дней, текущая неделя — посередине.
// +1: при делении на 7 остаток дней не теряется.
private const val THIS_WEEK_PAGE = TODAY_PAGE / 7 + 1
private const val WEEK_PAGES = 2 * THIS_WEEK_PAGE + 1

/**
 * Главный экран собран из небольших функций. Состояние читается здесь, а вниз уходят
 * готовые значения и лямбды: когда меняется расписание, Compose перерисовывает только
 * список, а не полосу недель и шапку.
 */
@Composable
fun SharedTransitionScope.MainScreen(
    navController: NavController,
    animatedVisibilityScope: AnimatedVisibilityScope,
    myDayViewModel: MyDayViewModel = hiltViewModel(),
    authViewModel: AuthViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)

    val selectedDate by myDayViewModel.selectedDate.collectAsStateWithLifecycle()
    val schedule by myDayViewModel.selectedSchedule.collectAsStateWithLifecycle()
    val authState by authViewModel.authState.collectAsStateWithLifecycle()

    val openSettings = { context.startActivity(Intent(context, Settings::class.java)) }
    val now by produceState(LocalTime.now()) {
        while (true) {
            delay(60.seconds)
            value = LocalTime.now()
        }
    }

    var editingId by rememberSaveable { mutableStateOf<String?>(null) }
    var addItemOpened by rememberSaveable { mutableStateOf<Boolean>(false) }


    // Состояние полосы недели живёт здесь: по её странице шапка пишет месяц
    val locale = LocalConfiguration.current.locales[0]
    val today = remember { LocalDate.now() }
    val weekPager = rememberPagerState(initialPage = THIS_WEEK_PAGE) { WEEK_PAGES }

    val firstWeekStart = remember(today, locale) {
        // previousOrSame верен и там, где неделя начинается с воскресенья.
        today.with(TemporalAdjusters.previousOrSame(WeekFields.of(locale).firstDayOfWeek))
            .minusWeeks(THIS_WEEK_PAGE.toLong())
    }

    val monthFormatter = remember(locale) { DateTimeFormatter.ofPattern("LLLL", locale) }
    val monthTitle by remember(firstWeekStart, monthFormatter) {
        derivedStateOf {
            val thursday = firstWeekStart.plusWeeks(weekPager.currentPage.toLong()).plusDays(3)
            val month = thursday.format(monthFormatter).replaceFirstChar { it.titlecase(locale) }
            if (thursday.year == today.year) month else "$month ${thursday.year}"
        }
    }

    SideMenu(
        drawerState = drawerState,
        onOpenSettings = {
            scope.launch { drawerState.close() }
            openSettings()
        },
    ) {
        Scaffold(topBar = {
            MainTopBar(
                monthTitle,
                avatarUrl = authState.user?.profilePictureUrl,
                onMenuClick = {
                    scope.launch {
                        if (drawerState.isClosed) drawerState.open() else drawerState.close()
                    }
                },
                onAccountClick = openSettings,
                onTitleClick = {},
                onTitleLongClick = {
                    myDayViewModel.setSelectedDate(today)
                    // Если сегодня уже выбрано, а полосу увели листанием, дата не меняется
                    // и полоса сама не вернётся.
                    scope.launch {
                        weekPager.animateScrollToPage(
                            THIS_WEEK_PAGE,
                            animationSpec = tween(WEEK_SCROLL_MS)
                        )
                    }
                },
            )
        }, floatingActionButton = {
            CustomFloatingActionButton(
                onNewItem = { addItemOpened = true },
                navController = navController,
                selectedDate = selectedDate,
                fabIcon = Icons.Default.Add
            )
        }) { innerPadding ->
            val dayPager = rememberPagerState(
                initialPage = TODAY_PAGE + ChronoUnit.DAYS.between(today, selectedDate).toInt()
            ) { DAY_PAGES }
            val pageDate = { page: Int -> today.plusDays((page - TODAY_PAGE).toLong()) }

            // Перелистнул → выбранный день меняется. Только когда лента стоит: в начале каждой
            // прокрутки пейджер переписывает settledPage на день, мимо которого она едет, и нажатие
            // на день, пока лента ещё в пути, выглядело бы как свайп на этот промежуточный день.
            LaunchedEffect(dayPager) {
                snapshotFlow { if (dayPager.isScrollInProgress) null else dayPager.settledPage }
                    .filterNotNull()
                    .collect { page -> myDayViewModel.setSelectedDate(pageDate(page)) }
            }

            // Пока день выбран нажатием, таблетка едет своей анимацией, а не за лентой:
            // лента дальше 3 страниц сначала перескакивает почти к цели, и таблетка прыгала бы с ней.
            val pillAnimation = remember { Animatable(0f) }
            var isPillAnimating by remember { mutableStateOf(false) }

            // Положение ленты в днях от эпохи, дробное: 2.5 — между двумя днями. Лямбда, а не
            // значение: лента двигается каждый кадр без перекомпозиции, и считать нужно в момент вызова.
            val pagerEpochDay = {
                today.toEpochDay() + (dayPager.currentPage - TODAY_PAGE) + dayPager.currentPageOffsetFraction
            }

            // Дату выбрали не свайпом (день в полосе, долгое нажатие на месяц) → лента едет к ней.
            LaunchedEffect(selectedDate) {
                val target = TODAY_PAGE + ChronoUnit.DAYS.between(today, selectedDate).toInt()
                when {
                    // Дату поменял свайп: лента уже на месте, таблетка вместе с ней. Если таблетка
                    // ещё едет своей анимацией, она не на месте, даже когда лента уже доехала.
                    target == dayPager.currentPage && !isPillAnimating -> {}

                    // Дальше недели таблетке незачем проезжать все дни: она идёт за лентой, а та
                    // перескакивает почти к цели. Флаг опускаем и здесь: прошлое нажатие могло
                    // оборваться посреди анимации, оставив его поднятым.
                    abs(target - dayPager.currentPage) > 7 -> {
                        isPillAnimating = false
                        dayPager.animateScrollToPage(target)
                    }
                    else -> {
                        // Нажали другой день, пока таблетка ещё едет, — продолжает с того места, где она
                        // сейчас. Иначе — с места на ленте: в pillAnimation осталось значение прошлой анимации.
                        pillAnimation.snapTo(if (isPillAnimating) pillAnimation.value else pagerEpochDay())
                        isPillAnimating = true
                        try {
                            // Таблетка и лента едут одновременно и с одной длительностью, поэтому
                            // приезжают вместе. Лента — в теле coroutineScope, а не в своём launch:
                            // палец, перехватив ленту, отменяет её анимацию исключением, и рамка
                            // отменяет вместе с ней анимацию таблетки.
                            coroutineScope {
                                launch {
                                    pillAnimation.animateTo(
                                        selectedDate.toEpochDay().toFloat(),
                                        tween(WEEK_SCROLL_MS)
                                    )
                                }
                                dayPager.animateScrollToPage(
                                    target,
                                    animationSpec = tween(WEEK_SCROLL_MS)
                                )
                            }
                        } finally {
                            // Доехали или ленту перехватил палец (эффект при этом жив) — таблетка снова
                            // идёт за лентой. Если эффект отменило новое нажатие, флаг не опускаем:
                            // следующая анимация продолжит с pillAnimation.value, а не прыгнет туда, где лента.
                            if (currentCoroutineContext().isActive) isPillAnimating = false
                        }
                    }
                }
            }

            Column(modifier = Modifier.padding(innerPadding)) {
                WeekStrip(
                    onDateSelected = myDayViewModel::setSelectedDate,
                    pillEpochDay = {
                        if (isPillAnimating) pillAnimation.value else pagerEpochDay()
                    },
                    pagerState = weekPager,
                    firstWeekStart = firstWeekStart
                )
                // Касание у левого края: пока палец не отпустят, дни не листаются, и жест достаётся меню.
                var touchAtEdge by remember { mutableStateOf(false) }
                HorizontalPager(
                    state = dayPager,
                    userScrollEnabled = !touchAtEdge,
                    modifier = Modifier
                        .fillMaxSize()
                        .watchEdgeTouch { touchAtEdge = it },
                ) { page ->
                    DayPage(
                        date = pageDate(page),
                        now = now,
                        myDayViewModel = myDayViewModel,
                        navController = navController,
                        animatedVisibilityScope = animatedVisibilityScope,
                        onItemClick = { editingId = it.id })
                }
            }
        }
    }

    editingId?.let { id ->
        val item = schedule.find { it.id == id }
        if (item != null) {
            ScheduleItemSheet(
                title = stringResource(R.string.edit_schedule_item),
                name = item.scheduleItem,
                initialTime = item.time,
                initialNote = item.note,
                initialScore = item.score,
                onSave = { newName, newTime, newNote, newScore ->
                    myDayViewModel.updateScheduleItem(
                        item.id,
                        newName,
                        newTime,
                        newNote,
                        newScore
                    )
                    editingId = null
                },
                onDismiss = { editingId = null },
                onDelete = {
                    myDayViewModel.deleteScheduleItem(item.id)
                    editingId = null
                }
            )
        }
    }

    if (addItemOpened) {
        ScheduleItemSheet(
            title = stringResource(R.string.new_schedule_item),
            name = "",
            initialTime = LocalTime.now().withSecond(0).withNano(0),
            initialNote = "",
            initialScore = NOT_RATED,
            onDelete = null,
            onSave = { name, time, note, score ->
                myDayViewModel.addScheduleItem(selectedDate, name, time, note, score)
                addItemOpened = false
            },
            onDismiss = { addItemOpened = false },
        )
    }
}

// Доля ширины у левого края, откуда свайп тянет меню, а не листает дни.
private const val MENU_EDGE_FRACTION = 0.15f

/**
 * Сообщает, началось ли текущее касание у левого края, и сбрасывает отметку, как только палец
 * отпустили. Сами события не трогает: смотрит на них раньше всех (проход Initial) и пропускает
 * дальше, поэтому нажатия и прокрутка работают как обычно.
 */
private fun Modifier.watchEdgeTouch(onChange: (Boolean) -> Unit): Modifier =
    pointerInput(Unit) {
        awaitEachGesture {
            val down =
                awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            onChange(down.position.x < size.width * MENU_EDGE_FRACTION)
            do {
                val event = awaitPointerEvent(PointerEventPass.Initial)
            } while (event.changes.any { it.pressed })
            onChange(false)
        }
    }

enum class ItemState { Past, Present, Future }