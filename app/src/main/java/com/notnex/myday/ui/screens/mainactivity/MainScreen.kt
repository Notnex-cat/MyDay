package com.notnex.myday.ui.screens.mainactivity

import android.content.Intent
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import coil.compose.AsyncImage
import com.notnex.myday.R
import com.notnex.myday.auth.AuthViewModel
import com.notnex.myday.data.NOT_RATED
import com.notnex.myday.ui.Settings
import com.notnex.myday.ui.theme.MyDayTheme
import com.notnex.myday.viewmodel.MyDayViewModel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters
import java.time.temporal.WeekFields
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.roundToLong
import kotlin.time.Duration.Companion.seconds

private const val WEEK_SCROLL_MS = 375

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
@OptIn(ExperimentalSharedTransitionApi::class)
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
    val day by myDayViewModel.selectedDay.collectAsStateWithLifecycle()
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

            // Пока день выбран нажатием, таблетка едет своей анимацией (anim), а не за лентой:
            // лента дальше 3 страниц сначала перескакивает почти к цели, и таблетка прыгала бы с ней.
            // going — таблетка сейчас едет своей анимацией.
            val anim = remember { Animatable(0f) }
            var going by remember { mutableStateOf(false) }

            // Положение ленты в днях от эпохи, дробное: 2.5 — между двумя днями. Лямбда, а не
            // значение: лента двигается каждый кадр без перекомпозиции, и считать нужно в момент вызова.
            val pagerPosition = {
                today.toEpochDay() + (dayPager.currentPage - TODAY_PAGE) + dayPager.currentPageOffsetFraction
            }

            // Дату выбрали не свайпом (день в полосе, долгое нажатие на месяц) → лента едет к ней.
            LaunchedEffect(selectedDate) {
                val target = TODAY_PAGE + ChronoUnit.DAYS.between(today, selectedDate).toInt()
                when {
                    // Дату поменял свайп: лента уже на месте, таблетка вместе с ней. Если таблетка
                    // ещё едет своей анимацией, она не на месте, даже когда лента уже доехала.
                    target == dayPager.currentPage && !going -> {}

                    // Дальше недели таблетке незачем проезжать все дни: она идёт за лентой, а та
                    // перескакивает почти к цели. Флаг опускаем и здесь: прошлое нажатие могло
                    // оборваться посреди анимации, оставив его поднятым.
                    abs(target - dayPager.currentPage) > 7 -> {
                        going = false
                        dayPager.animateScrollToPage(target)
                    }
                    else -> {
                        // Нажали другой день, пока таблетка ещё едет, — продолжает с того места, где она
                        // сейчас. Иначе — с места на ленте: в anim осталось значение прошлой анимации.
                        anim.snapTo(if (going) anim.value else pagerPosition())
                        going = true
                        try {
                            // Таблетка и лента едут одновременно и с одной длительностью, поэтому
                            // приезжают вместе. Лента — в теле coroutineScope, а не в своём launch:
                            // палец, перехватив ленту, отменяет её анимацию исключением, и рамка
                            // отменяет вместе с ней анимацию таблетки.
                            coroutineScope {
                                launch {
                                    anim.animateTo(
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
                            // следующая анимация продолжит с anim.value, а не прыгнет туда, где лента.
                            if (currentCoroutineContext().isActive) going = false
                        }
                    }
                }
            }

            Column(modifier = Modifier.padding(innerPadding)) {
                WeekStrip(
                    onDateSelected = myDayViewModel::setSelectedDate,
                    pillPosition = {
                        if (going) anim.value else pagerPosition()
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MainTopBar(
    title: String,
    avatarUrl: String?,
    onMenuClick: () -> Unit,
    onAccountClick: () -> Unit,
    onTitleClick: () -> Unit,
    onTitleLongClick: () -> Unit
) {
    TopAppBar(
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.background
        ), title = {
            Text(
                modifier = Modifier.combinedClickable(
                    onClick = onTitleClick,
                    onLongClick = onTitleLongClick
                ),
                text = title,
                style = MaterialTheme.typography.titleLarge
            )
        }, navigationIcon = { // кнопка бокового меню
            IconButton(onClick = onMenuClick) {
                Icon(Icons.Default.Menu, contentDescription = stringResource(R.string.menu))
            }
        }, actions = { // аккаунт: фото профиля или значок-заглушка
            IconButton(onClick = onAccountClick) {
                if (avatarUrl != null) {
                    AsyncImage(
                        model = avatarUrl,
                        contentDescription = stringResource(R.string.profile_picture),
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape),
                        contentScale = ContentScale.Crop
                    )
                } else {
                    Icon(
                        imageVector = Icons.Outlined.AccountCircle,
                        contentDescription = stringResource(R.string.profile_picture),
                        modifier = Modifier.size(30.dp)
                    )
                }
            }
        })
}

/** Листаемая полоса недель; нажатие на день выбирает его. */
@Composable
private fun WeekStrip(
    onDateSelected: (LocalDate) -> Unit,
    pillPosition: () -> Float,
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
        snapshotFlow { pillPosition().roundToLong() }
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
        val pillIndex: () -> Float? = {
            val index = pillPosition() - weekStartDay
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
                pillIndex()?.let { pillAt(it, pillColor) }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = MyDayTheme.spacing.sm)
            ) {
                for (offset in 0L..6L) {
                    val date = weekStart.plusDays(offset)
                    DayCell(
                        dayOfWeek = date.format(dayOfWeekFormatter),
                        dayOfMonth = date.format(dayOfMonthFormatter),
                        selection = {
                            pillIndex()?.let { (1 - abs(it - offset)).coerceIn(0f, 1f) } ?: 0f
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
    selection: () -> Float, //0f — таблетки нет, 1f — таблетка ровно на этом дне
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
            color = {lerp( colors.onSurfaceVariant, colors.onPrimaryContainer, selection())},
        )
        BasicText(
            text = dayOfMonth,
            style = MaterialTheme.typography.titleMedium,
            color = {lerp(colors.onSurface, colors.onPrimaryContainer, selection())},
            modifier = Modifier.padding(top = MyDayTheme.spacing.xxs),
        )
    }
}

// Зазор между соседними днями: и у ячейки, и у таблетки под ней.
private val DayCellInset = 2.dp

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

