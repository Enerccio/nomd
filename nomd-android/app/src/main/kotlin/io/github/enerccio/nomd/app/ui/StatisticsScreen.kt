package io.github.enerccio.nomd.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.enerccio.nomd.app.R
import io.github.enerccio.nomd.app.core.Days
import io.github.enerccio.nomd.app.core.Format
import io.github.enerccio.nomd.app.core.StockText
import io.github.enerccio.nomd.app.core.grams
import io.github.enerccio.nomd.app.core.portion
import io.github.enerccio.nomd.protocol.GapFood
import io.github.enerccio.nomd.protocol.NutrientGaps
import io.github.enerccio.nomd.protocol.NutrientSource
import io.github.enerccio.nomd.protocol.Point
import io.github.enerccio.nomd.protocol.Review
import io.github.enerccio.nomd.protocol.ReviewRequest
import io.github.enerccio.nomd.protocol.Series
import io.github.enerccio.nomd.protocol.Streaks
import io.github.enerccio.nomd.protocol.TrendWeek
import io.github.enerccio.nomd.protocol.Wasted
import io.github.enerccio.nomd.protocol.WeightTrend
import java.time.OffsetDateTime
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlinx.coroutines.launch

/** The statistics of a range of days: streaks, a nutrient, the weight trend and the exercise; the nutrient gaps and the reviews. Two columns on a wide tablet. */
@Composable
fun StatisticsScreen() {
    val nav = remember { Nav() }
    val wide = LocalWide.current
    // what opens from here takes the whole width
    CompositionLocalProvider(LocalWide provides false) { ListAndDetail(nav) { Statistics(wide) } }
}

@Composable
private fun Statistics(wide: Boolean) {
    val model = LocalModel.current
    val navigator = LocalNavigator.current
    var range by rememberSaveable { mutableIntStateOf(30) }
    var nutrient by rememberSaveable { mutableStateOf("energy") }
    var nutrients by remember { mutableStateOf<Series?>(null) }
    var trend by remember { mutableStateOf<WeightTrend?>(null) }
    var burned by remember { mutableStateOf<Series?>(null) }
    var streaks by remember { mutableStateOf<Streaks?>(null) }
    var limit by remember { mutableStateOf<Double?>(null) }
    var wasted by remember { mutableStateOf<Wasted?>(null) }

    suspend fun load() {
        val to = Days.today()
        val from = Days.adding(1 - range, to)
        model.load {
            nutrients = model.api.nutrientStatistics(from, to, listOf(nutrient)).series.firstOrNull()
            streaks = model.api.streaks()
            trend = model.api.weightTrend(from, to)
            burned = model.api.burnedStatistics(from, to)
            // an older server has no inventory
            wasted = model.quiet { model.api.wasted(from, to) }
            if (limit == null) limit = model.quiet { model.api.profile().limit }
        }
    }
    LaunchedEffect(range, nutrient, LocalShown.current) { if (model.signedIn) load() }
    val links = @Composable {
        Section {
            LinkRow(stringResource(R.string.nutrient_gaps), icon = Icons.Outlined.BarChart) { navigator.open { NutrientGapsScreen() } }
            LinkRow(stringResource(R.string.reviews), icon = Icons.Outlined.AutoAwesome) { navigator.open { ReviewsScreen() } }
        }
    }
    val run = @Composable {
        streaks?.let {
            Tiles {
                Row(Modifier.padding(vertical = 14.dp)) {
                    Stat(it.current, stringResource(R.string.days_in_a_row))
                    Stat(it.longest, stringResource(R.string.longest_run))
                    Stat(it.finished, stringResource(R.string.days_finished))
                }
            }
        }
    }
    val eaten = @Composable { NutrientSection(nutrients, nutrient, limit) { nutrient = it } }
    val exercise = @Composable {
        burned?.points?.takeIf { points -> points.any { it.value > 0 } }?.let { points ->
            Section(stringResource(R.string.exercise)) { DayBars(points, "kcal", color = LocalMeaning.current.warning, height = 160.dp) }
        }
    }
    val weight = @Composable { trend?.takeIf { it.trend != null }?.let { WeightTrendSection(it) } }
    val thrownAway = @Composable { wasted?.let { WastedSection(it) } }
    Screen(stringResource(R.string.statistics)) {
        Page(::load, if (wide) 1200.dp else 720.dp) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Segments(listOf(7 to stringResource(R.string.week), 30 to stringResource(R.string.month), 90 to stringResource(R.string.text_3_months), 365 to stringResource(R.string.year)), range, Modifier.widthIn(max = 560.dp)) { range = it }
                    if (wide) Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        Column(Modifier.weight(1f), Arrangement.spacedBy(16.dp)) {
                            run()
                            eaten()
                            exercise()
                        }
                        Column(Modifier.weight(1f), Arrangement.spacedBy(16.dp)) {
                            links()
                            weight()
                            thrownAway()
                        }
                    } else {
                        links()
                        run()
                        eaten()
                        weight()
                        exercise()
                        thrownAway()
                    }
                }
            }
        }
    }
}

/** The food of the inventory thrown away in the time shown. */
@Composable
private fun WastedSection(wasted: Wasted) = Section(stringResource(R.string.thrown_away)) {
    if (wasted.items.isEmpty()) return@Section TextLine(stringResource(R.string.nothing_was_thrown_away), secondary)
    val sums = listOfNotNull(Format.grams(wasted.grams).takeIf { wasted.grams > 0 }) + wasted.prices.orEmpty().map { Format.number(it.amount) + " " + it.currency }
    if (sums.isNotEmpty()) TextLine(stringResource(R.string.together, sums.joinToString(", ")))
    wasted.items.take(20).forEach { item ->
        TileRow {
            TitleAndNote(item.name, Days.medium(item.day))
            Text(item.grams?.let { Format.grams(it) } ?: StockText.count(item.amount, item.unit), style = LocalTextStyle.current.digits, color = secondary)
        }
    }
}

@Composable
private fun RowScope.Stat(value: Int, label: String) {
    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value.toString(), style = MaterialTheme.typography.headlineMedium.digits, fontWeight = FontWeight.Bold)
        Text(label, style = MaterialTheme.typography.bodySmall, color = secondary, textAlign = TextAlign.Center)
    }
}

/** A day's value as a bar, a finger on it says it. */
@Composable
private fun DayBars(points: List<Point>, unit: String, limits: List<Double> = emptyList(), color: Color = MaterialTheme.colorScheme.primary, height: Dp = 200.dp) {
    val bars = remember(points) { points.mapNotNull { point -> Days.date(point.day)?.let { ChartPoint(it, point.value) } } }
    DayChart(bars, limits = limits, color = color, height = height) { day -> Days.long(day.toString()) + " · " + Format.number(bars.firstOrNull { it.day == day }?.value) + " " + unit }
}

@Composable
private fun NutrientSection(series: Series?, nutrient: String, limit: Double?, onPick: (String) -> Unit) {
    val model = LocalModel.current
    val points = series?.points.orEmpty()
    val unit = model.nutrientUnit(nutrient)
    val showsLimit = nutrient == "energy" && limit != null
    val average = if (points.isEmpty()) null else stringResource(R.string.average_a_day_logged, Format.number(points.map { it.value }.average()), unit)
    Section(stringResource(R.string.nutrients), average?.let { if (showsLimit) it + "\n" + stringResource(R.string.dashed_the_limit, Format.kcal(limit)) else it }) {
        PickerRow(stringResource(R.string.nutrient), model.catalog?.nutrients.orEmpty().filter { it.own != true }.map { it.code to it.name }, nutrient, onPick = onPick)
        if (points.isEmpty()) TextLine(stringResource(R.string.nothing_logged_in_this_range), secondary) else DayBars(points, unit, listOfNotNull(limit.takeIf { showsLimit }))
    }
}

/** A weight or its change ("+0.25 kg"). */
internal fun kilograms(value: Double?, signed: Boolean = false): String {
    if (value == null) return "–"
    val text = String.format(Locale.getDefault(), if (signed) "%.2f kg" else "%.1f kg", value)
    return if (signed && value > 0.005) "+$text" else text
}

/**
 * The weight trend: the weigh-ins and their trend, the trend today, the change a week, the energy really spent (from the trend and the
 * finished days) next to the equation's, what eating the limit does, the weeks.
 */
@Composable
private fun WeightTrendSection(trend: WeightTrend) {
    val navigator = LocalNavigator.current
    Section(stringResource(R.string.weight_trend), stringResource(R.string.the_trend_smooths_the_daily_weigh_ins_each)) {
        if (trend.points.none { it.reading != null }) {
            TextLine(stringResource(R.string.no_weigh_ins_in_this_range), secondary)
        } else {
            val line = remember(trend) { trend.points.mapNotNull { point -> Days.date(point.day)?.let { ChartPoint(it, point.trend) } } }
            val dots = remember(trend) { trend.points.mapNotNull { point -> point.reading?.let { reading -> Days.date(point.day)?.let { ChartPoint(it, reading) } } } }
            val name = stringResource(R.string.trend)
            val dotColor = MaterialTheme.colorScheme.outline
            Column {
                DayChart(line = line, dots = dots, dotColor = dotColor) { day ->
                    listOfNotNull(Days.medium(day.toString()), dots.firstOrNull { it.day == day }?.let { kilograms(it.value) }, line.firstOrNull { it.day == day }?.let { name + " " + kilograms(it.value) }).joinToString(" · ")
                }
                Legend(dotColor to stringResource(R.string.weigh_ins), MaterialTheme.colorScheme.primary to name)
            }
        }
        NotedValue(stringResource(R.string.trend), trend.lastReading?.let { stringResource(R.string.last_weigh_in, Days.medium(it)) }, kilograms(trend.trend))
        NotedValue(stringResource(R.string.change_per_week), if (trend.weeklyChange == null) stringResource(R.string.needs_4_weigh_ins_over_two_weeks_in_the_last) else null, kilograms(trend.weeklyChange, true))
        val estimate = trend.estimate
        NotedValue(
            stringResource(R.string.daily_energy_from_the_trend),
            if (estimate != null) stringResource(R.string.finished_days_eaten_a_day, estimate.finishedDays, Format.kcal(estimate.averageEaten)) else stringResource(R.string.needs_10_finished_days_and_4_weigh_ins_over),
            estimate?.let { Format.kcal(it.dailyEnergy) } ?: "–",
        )
        trend.equationDailyEnergy?.let { ValueRow(stringResource(R.string.daily_energy_by_the_equation), Format.kcal(it)) }
        val limit = trend.limit
        val change = trend.limitWeeklyChange
        if (limit != null && change != null) TextLine(stringResource(R.string.eating_your_limit_of_a_day_changes_your, Format.kcal(limit), kilograms(change, true)), secondary, MaterialTheme.typography.bodySmall)
        if (trend.weeks.isNotEmpty()) LinkRow(stringResource(R.string.weeks)) { navigator.open { TrendWeeksScreen(trend.weeks) } }
    }
}

@Composable
private fun NotedValue(title: String, note: String?, value: String) {
    TileRow {
        TitleAndNote(title, note, 4)
        Text(value, style = LocalTextStyle.current.digits, color = secondary)
    }
}

/** The weeks of the weight trend, the latest first. */
@Composable
private fun TrendWeeksScreen(weeks: List<TrendWeek>) {
    Screen(stringResource(R.string.weeks)) {
        Page {
            tiles(weeks, { it.start }) { week ->
                TileRow {
                    val eaten = week.averageEaten?.let { stringResource(R.string.eaten_a_day, Format.kcal(it)) }
                    val energy = week.dailyEnergy?.let { stringResource(R.string.daily_energy_from_the_trend_2, Format.kcal(it)) }
                    TitleAndNote(Days.medium(week.start), listOfNotNull(listOfNotNull(stringResource(R.string.of_7_days_finished, week.finishedDays), eaten).joinToString(" · "), energy).joinToString("\n"), 4)
                    Column(horizontalAlignment = Alignment.End) {
                        Text(kilograms(week.trend), style = LocalTextStyle.current.digits)
                        week.change?.let { Text(kilograms(it, true), style = MaterialTheme.typography.bodySmall.digits, color = secondary) }
                    }
                }
            }
        }
    }
}

/** "40 g", "2 × 1 slice". */
internal fun usual(food: GapFood): String {
    val portion = food.portion ?: return food.grams?.let(Format::grams) ?: Format.number(food.amount)
    return if (food.amount == 1.0) portion else Format.number(food.amount) + " × " + portion
}

/**
 * The nutrients eaten below their target minimum on the finished days of the last week (or two, or a month), each with the foods the user
 * already eats that have the most of it in their usual amount; a nutrient opens where it came from.
 */
@Composable
private fun NutrientGapsScreen() {
    val model = LocalModel.current
    val navigator = LocalNavigator.current
    var days by rememberSaveable { mutableIntStateOf(7) }
    var gaps by remember { mutableStateOf<NutrientGaps?>(null) }

    suspend fun load() {
        model.load { model.api.nutrientGaps(days) }?.let { gaps = it }
    }
    LaunchedEffect(days) { load() }
    Screen(stringResource(R.string.nutrient_gaps)) {
        Page(::load) {
            item { Segments(listOf(7 to stringResource(R.string.week), 14 to stringResource(R.string.text_2_weeks), 30 to stringResource(R.string.month)), days) { days = it } }
            val shown = gaps ?: return@Page item { Loading() }
            item {
                Footnote(stringResource(R.string.nutrients_with_a_target_minimum_that_you_ate))
                Footnote(stringResource(R.string.finished_days_from_to, shown.finishedDays, Days.medium(shown.from), Days.medium(shown.to)))
            }
            gap()
            if (shown.finishedDays < 3) item { Tiles { TextLine(stringResource(R.string.finish_at_least_3_days_in_the_diary_to_see), secondary) } }
            else if (shown.gaps.isEmpty()) item { Tiles { TextLine(stringResource(R.string.you_reached_the_minimum_of_every_nutrient), secondary) } }
            items(shown.gaps, { it.nutrient }) { gap ->
                Section(model.nutrientName(gap.nutrient), modifier = Modifier.padding(bottom = 16.dp)) {
                    TileRow({ navigator.open { NutrientSourcesScreen(gap.nutrient, shown.from, shown.to) } }) {
                        Column(Modifier.weight(1f), Arrangement.spacedBy(8.dp)) {
                            Text(stringResource(R.string.a_day_on_average_the_minimum_is, Format.number(gap.average), gap.unit, Format.number(gap.minimum), gap.unit))
                            Bar(gap.average / gap.minimum, MaterialTheme.colorScheme.primary)
                        }
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = secondary)
                    }
                    if (gap.foods.isEmpty()) TextLine(stringResource(R.string.none_of_the_foods_you_ate_in_the_last_90_days), secondary, MaterialTheme.typography.bodySmall)
                    gap.foods.forEach { food -> TileRow { TitleAndNote(food.name, stringResource(R.string.your_usual_adds_eaten_on_days, usual(food), Format.number(food.gives), gap.unit, food.days)) } }
                }
            }
        }
    }
}

/** The foods that gave a nutrient over some days, the most first, with their share of all of it. */
@Composable
private fun NutrientSourcesScreen(nutrient: String, from: String, to: String) {
    val model = LocalModel.current
    var sources by remember { mutableStateOf<List<NutrientSource>?>(null) }
    LaunchedEffect(Unit) { sources = model.load { model.api.nutrientSources(nutrient, from, to) } }
    Screen(model.nutrientName(nutrient)) {
        val shown = sources ?: return@Screen Loading()
        Page {
            if (shown.isEmpty()) item { Tiles { TextLine(stringResource(R.string.nothing_logged_in_this_range), secondary) } }
            tiles(shown.take(20), { it.id }) { source ->
                TileRow {
                    TitleAndNote(source.name, stringResource(R.string.eaten_on_days, source.days))
                    Column(horizontalAlignment = Alignment.End) {
                        Text(Format.number(source.amount) + " " + model.nutrientUnit(nutrient), style = LocalTextStyle.current.digits)
                        Text(Format.number(source.share * 100, 0) + " %", style = MaterialTheme.typography.bodySmall.digits, color = secondary)
                    }
                }
            }
        }
    }
}

// ---- reviews

/** The first and the last day of the week or month a day is in. */
internal fun periodOf(period: String, day: String): Pair<String, String> {
    val date = Days.date(day) ?: return day to day
    if (period == "month") return date.withDayOfMonth(1).toString() to date.withDayOfMonth(date.lengthOfMonth()).toString()
    val monday = date.minusDays(date.dayOfWeek.value - 1L)
    return monday.toString() to monday.plusDays(6).toString()
}

private fun daysText(from: String, to: String) = Days.medium(from) + " – " + Days.medium(to)

/** "Week: 13 Jul 2026 – 19 Jul 2026". */
@Composable
private fun reviewTitle(review: Review): String = when (review.period) {
    "week" -> stringResource(R.string.week)
    "month" -> stringResource(R.string.month)
    else -> stringResource(R.string.days)
} + ": " + daysText(review.from, review.to)

/** When it was written, as the device writes dates and times. */
private fun written(review: Review): String? = review.created?.let { runCatching { Days.moment(OffsetDateTime.parse(it).toInstant()) }.getOrNull() }

/** The language model's reviews of a week, a month or a range of days: asking for one, and the ones written. */
@Composable
private fun ReviewsScreen() {
    val model = LocalModel.current
    val navigator = LocalNavigator.current
    var reviews by remember { mutableStateOf<List<Review>?>(null) }
    var period by rememberSaveable { mutableStateOf("week") }
    var day by rememberSaveable { mutableStateOf(Days.today()) }
    var from by rememberSaveable { mutableStateOf(Days.adding(-13, Days.today())) }
    var to by rememberSaveable { mutableStateOf(Days.today()) }
    var question by rememberSaveable { mutableStateOf("") }
    val (reviewing, run) = rememberBusy()
    val byDays = period == "days"
    val length = if (byDays) ChronoUnit.DAYS.between(Days.date(from), Days.date(to)) else 0

    suspend fun load() {
        model.load { model.api.reviews() }?.let { reviews = it }
    }

    fun open(review: Review) = navigator.open { ReviewScreen(review) { reviews = reviews?.filterNot { it.id == review.id } } }
    LaunchedEffect(Unit) { load() }
    Screen(stringResource(R.string.reviews)) {
        Page(::load) {
            item {
                val footer = if (length >= 92) stringResource(R.string.a_review_covers_at_most_92_days)
                    else stringResource(R.string.the_language_model_reviews_the_period_the)
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SectionHeader(stringResource(R.string.review_a_period))
                    Segments(listOf("week" to stringResource(R.string.week), "month" to stringResource(R.string.month), "days" to stringResource(R.string.days)), period) { period = it }
                    Section(footer = footer) {
                        if (byDays) {
                            DayRow(stringResource(R.string.from), from) {
                                from = it
                                if (to < it) to = it
                            }
                            DayRow(stringResource(R.string.to), to) {
                                to = it
                                if (from > it) from = it
                            }
                        } else {
                            DayRow(if (period == "week") stringResource(R.string.a_day_of_the_week) else stringResource(R.string.a_day_of_the_month), day) { day = it }
                            periodOf(period, day).let { (first, last) -> TextLine(daysText(first, last), secondary) }
                        }
                        TextRow(stringResource(R.string.anything_to_look_at_optional), question, 1..5) { question = it }
                        ActionRow(if (reviewing) stringResource(R.string.reviewing_the_period) else stringResource(R.string.review), Icons.Outlined.AutoAwesome, length < 92, busy = reviewing) {
                            run {
                                val request = ReviewRequest(period, day.takeUnless { byDays }, from.takeIf { byDays }, to.takeIf { byDays }, question.trim().ifEmpty { null })
                                val review = model.load { model.api.review(request) } ?: return@run
                                question = ""
                                load()
                                open(review)
                            }
                        }
                    }
                }
            }
            gap()
            item { SectionHeader(stringResource(R.string.reviews_written)) }
            val shown = reviews ?: return@Page item { Loading() }
            if (shown.isEmpty()) item { Tiles { TextLine(stringResource(R.string.no_reviews_yet), secondary) } }
            tiles(shown, { it.id }) { review -> LinkRow(reviewTitle(review), written(review)) { open(review) } }
        }
    }
}

/** A review in full. */
@Composable
private fun ReviewScreen(review: Review, removed: () -> Unit) {
    val model = LocalModel.current
    val navigator = LocalNavigator.current
    var deleting by remember { mutableStateOf(false) }
    Screen(reviewTitle(review), { IconAction(Icons.Outlined.Delete, stringResource(R.string.delete)) { deleting = true } }) {
        Form {
            Tiles {
                Column(Modifier.fillMaxWidth().padding(16.dp), Arrangement.spacedBy(12.dp)) {
                    listOfNotNull(written(review), review.model).takeIf { it.isNotEmpty() }?.let { Text(it.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = secondary) }
                    review.question?.let { Text(stringResource(R.string.you_asked, it), style = MaterialTheme.typography.bodyMedium, color = secondary) }
                    Markdown(review.text, style = MaterialTheme.typography.bodyLarge)
                }
            }
        }
    }
    if (deleting) Confirm(stringResource(R.string.move_the_review_to_the_trash), stringResource(R.string.delete), onClose = { deleting = false }) {
        model.scope.launch {
            if (model.attempt { model.api.removeReview(review.id) }) {
                removed()
                navigator.close()
            }
        }
    }
}
