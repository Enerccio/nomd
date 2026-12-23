package io.github.enerccio.nomd.app.ui

import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.Accessibility
import androidx.compose.material.icons.outlined.Bloodtype
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.Kitchen
import androidx.compose.material.icons.outlined.Medication
import androidx.compose.material.icons.outlined.MonitorHeart
import androidx.compose.material.icons.outlined.MonitorWeight
import androidx.compose.material.icons.outlined.Scale
import androidx.compose.material.icons.outlined.SoupKitchen
import androidx.compose.material.icons.outlined.TrackChanges
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.enerccio.nomd.app.R
import io.github.enerccio.nomd.app.core.AppModel
import io.github.enerccio.nomd.app.core.Days
import io.github.enerccio.nomd.app.core.Format
import io.github.enerccio.nomd.protocol.Choice
import io.github.enerccio.nomd.protocol.Profile
import io.github.enerccio.nomd.protocol.ProfileInput
import io.github.enerccio.nomd.protocol.Target
import io.github.enerccio.nomd.protocol.WeightInput
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** The rest of the app: the kitchen, the bloodwork, sharing, the body, Health Connect and the session. Its screens open beside it on a wide tablet. */
@Composable
fun MoreScreen() {
    val nav = remember { Nav() }
    ListAndDetail(nav, 360.dp, { Hint(stringResource(R.string.pick_something_from_the_list)) }) { MoreList() }
}

@Composable
private fun MoreList() {
    val model = LocalModel.current
    val navigator = LocalNavigator.current
    val health = LocalHealth.current
    var leaving by remember { mutableStateOf(false) }

    @Composable
    fun Link(title: String, icon: ImageVector, badge: Int = 0, screen: @Composable () -> Unit) = LinkRow(title, icon = icon, badge = badge, marked = navigator.marks(title)) { navigator.open(title, screen) }
    Screen(stringResource(R.string.more)) {
        Form {
            Section {
                Link(stringResource(R.string.supplements), Icons.Outlined.Medication) { StacksScreen() }
                Link(stringResource(R.string.kitchenware), Icons.Outlined.SoupKitchen) { CookwareScreen() }
                Link(stringResource(R.string.weighing_calculator), Icons.Outlined.Scale) { WeighToolScreen() }
                Link(stringResource(R.string.stored_food), Icons.Outlined.Kitchen) { StoredFoodScreen() }
                Link(stringResource(R.string.bloodwork), Icons.Outlined.Bloodtype) { BloodworkScreen() }
            }
            Section { Link(stringResource(R.string.sharing), Icons.Outlined.Group, model.offersWaiting) { SharingScreen() } }
            Section {
                Link(stringResource(R.string.body_and_daily_energy), Icons.Outlined.Accessibility) { ProfileScreen() }
                Link(stringResource(R.string.nutrient_targets), Icons.Outlined.TrackChanges) { TargetsScreen() }
                if (health.available) Link("Health Connect", Icons.Outlined.MonitorHeart) { HealthScreen() }
            }
            Section(footer = stringResource(R.string.prompts_labels_meal_groups_and_the)) {
                model.server?.let { ValueRow(stringResource(R.string.server), AppModel.host(it)) }
                ActionRow(stringResource(R.string.log_out), Icons.AutoMirrored.Outlined.Logout, destructive = true) { leaving = true }
            }
        }
    }
    if (leaving) Confirm(stringResource(R.string.log_out_of_the_server), stringResource(R.string.log_out), onClose = { leaving = false }) { model.signOut() }
}

// ---- body and daily energy

private data class ProfileEdit(val input: ProfileInput = ProfileInput(), val manualLimit: Double? = null) {
    /** An empty field clears the setting: the server reads 0 as "none" (a field left out keeps its value). */
    val sent get() = input.copy(manualLimit = manualLimit.takeUnless { input.automaticCalories == true }, waterGoal = input.waterGoal ?: 0.0, waterGlass = input.waterGlass ?: 0.0)

    companion object {
        fun of(profile: Profile) = ProfileEdit(
            ProfileInput(
                sex = profile.sex, age = profile.age, height = profile.height, heightUnit = profile.heightUnit, weightUnit = profile.weightUnit, targetWeight = profile.targetWeight,
                leanMass = profile.leanMass, bmrFormula = profile.bmrFormula, customBmr = profile.customBmr, computeTdee = profile.computeTdee, activityLevel = profile.activityLevel,
                exerciseNotBudgeted = profile.exerciseNotBudgeted, automaticCalories = profile.automaticCalories, calorieChange = profile.calorieChange, waterGoal = profile.waterGoal,
                waterGlass = profile.waterGlass.takeIf { it != 250.0 },
            ),
            profile.limit.takeUnless { profile.automaticCalories },
        )
    }
}

/** The body and the daily calorie limit: what the user sets and what it computes (BMR, TDEE, the limit, the target day). */
@Composable
private fun ProfileScreen() {
    val model = LocalModel.current
    var profile by remember { mutableStateOf<Profile?>(null) }
    var saved by remember { mutableStateOf(ProfileEdit()) }
    var edit by remember { mutableStateOf(ProfileEdit()) }
    var weighing by remember { mutableStateOf(false) }

    fun set(now: Profile) {
        profile = now
        saved = ProfileEdit.of(now)
        edit = saved
    }
    LaunchedEffect(Unit) { model.load { model.api.profile() }?.let(::set) }
    LaunchedEffect(edit) {
        if (edit == saved) return@LaunchedEffect
        delay(500)
        model.quiet { model.api.previewProfile(edit.sent) }?.let { profile = it }
    }
    Screen(stringResource(R.string.body_and_energy), {
        BarButton(stringResource(R.string.save), edit != saved) {
            model.load { model.api.saveProfile(edit.sent) }?.let {
                set(it)
                model.diaryChanged()
            }
        }
    }) {
        val shown = profile ?: return@Screen Loading()
        ProfileForm(shown, edit, { edit = it }) { weighing = true }
    }
    if (weighing) Sheet({ weighing = false }) {
        WeightScreen {
            weighing = false
            // only the weight and what comes of it: what is being typed stays
            model.scope.launch { model.load { if (edit == saved) model.api.profile() else model.api.previewProfile(edit.sent) }?.let { profile = it } }
        }
    }
}

@Composable
private fun ProfileForm(profile: Profile, edit: ProfileEdit, onEdit: (ProfileEdit) -> Unit, weigh: () -> Unit) {
    val model = LocalModel.current
    val input = edit.input

    fun change(now: ProfileInput) = onEdit(edit.copy(input = now))

    fun choices(list: List<Choice>?): List<Pair<String?, String>> = listOf<Pair<String?, String>>(null to "–") + list.orEmpty().map { it.code to it.name }
    Form {
        Section(stringResource(R.string.body), stringResource(R.string.lean_body_mass_your_own_from_a_dexa_scan_for)) {
            PickerRow(stringResource(R.string.sex), choices(model.catalog?.sexes), input.sex) { change(input.copy(sex = it)) }
            NumberRow(stringResource(R.string.age), input.age?.toDouble(), stringResource(R.string.years)) { change(input.copy(age = it?.roundToInt())) }
            NumberRow(stringResource(R.string.height), input.height, if (input.heightUnit == "in") "in" else "cm") { change(input.copy(height = it)) }
            ValueRow(stringResource(R.string.weight), profile.weight?.let { Format.number(it) + " kg" } ?: "–")
            profile.bodyFat?.let { ValueRow(stringResource(R.string.body_fat), Format.number(it) + " %") }
            ActionRow(stringResource(R.string.record_the_weight), Icons.Outlined.MonitorWeight, onClick = weigh)
            NumberRow(stringResource(R.string.target_weight), input.targetWeight, "kg") { change(input.copy(targetWeight = it)) }
            NumberRow(stringResource(R.string.lean_body_mass), input.leanMass, "kg") { change(input.copy(leanMass = it)) }
        }
        Section(stringResource(R.string.energy)) {
            PickerRow(stringResource(R.string.bmr_formula), choices(model.catalog?.bmrFormulas), input.bmrFormula) { change(input.copy(bmrFormula = it)) }
            if (input.bmrFormula == "custom") NumberRow(stringResource(R.string.your_bmr), input.customBmr, "kcal") { change(input.copy(customBmr = it)) }
            ToggleRow(stringResource(R.string.count_tdee_from_activity), input.computeTdee == true) { change(input.copy(computeTdee = it)) }
            if (input.computeTdee == true) PickerRow(stringResource(R.string.activity), choices(model.catalog?.activityLevels), input.activityLevel) { change(input.copy(activityLevel = it)) }
            ToggleRow(stringResource(R.string.exercise_is_not_in_the_budget), input.exerciseNotBudgeted == true) { change(input.copy(exerciseNotBudgeted = it)) }
        }
        val automatic = input.automaticCalories == true
        Section(stringResource(R.string.daily_calorie_limit), if (automatic && !profile.automaticPossible) stringResource(R.string.the_automatic_limit_needs_the_weight_the) else null) {
            ToggleRow(stringResource(R.string.limit_from_the_target_weight), automatic) { change(input.copy(automaticCalories = it)) }
            if (automatic) NumberRow(stringResource(R.string.deficit_or_surplus_a_day), input.calorieChange, "kcal") { change(input.copy(calorieChange = it)) }
            else NumberRow(stringResource(R.string.daily_limit), edit.manualLimit, "kcal") { onEdit(edit.copy(manualLimit = it)) }
        }
        val recommended = profile.waterRecommended.takeIf { input.waterGoal == null }
        Section(stringResource(R.string.water), recommended?.let { stringResource(R.string.recommended_for_your_body_ml_a_day_leave_the, Format.number(it, 0)) }) {
            NumberRow(stringResource(R.string.water_goal), input.waterGoal, "ml") { change(input.copy(waterGoal = it)) }
            NumberRow(stringResource(R.string.size_of_a_glass), input.waterGlass, "ml") { change(input.copy(waterGlass = it)) }
        }
        Section(stringResource(R.string.computed)) {
            ValueRow("BMR", Format.kcal(profile.bmr))
            ValueRow("TDEE", Format.kcal(profile.tdee))
            ValueRow(stringResource(R.string.daily_limit), Format.kcal(profile.limit))
            profile.balance?.let { ValueRow(stringResource(R.string.balance), Format.kcal(it)) }
            profile.targetDay?.let { ValueRow(stringResource(R.string.target_weight_on), Days.medium(it)) }
            if (profile.targetUnreachable) TextLine(stringResource(R.string.the_target_cant_be_reached_at_this_pace), LocalMeaning.current.warning)
            profile.equations.forEach { equation -> ValueRow(model.catalog?.bmrFormulas?.firstOrNull { it.code == equation.formula }?.name ?: equation.formula, Format.kcal(equation.kcal)) }
        }
    }
}

/** Records the weight (kg) and the body fat measured now. */
@Composable
private fun WeightScreen(done: () -> Unit) {
    val model = LocalModel.current
    val focus = remember { FocusRequester() }
    var weight by remember { mutableStateOf<Double?>(null) }
    var fat by remember { mutableStateOf<Double?>(null) }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    Screen(stringResource(R.string.weight), {
        BarButton(stringResource(R.string.save), weight != null) {
            if (model.attempt { model.api.recordWeight(WeightInput(weight!!, fat)) }) {
                model.diaryChanged()
                done()
            }
        }
    }) {
        Form {
            Tiles {
                NumberRow(stringResource(R.string.weight), weight, "kg", focus = focus) { weight = it }
                NumberRow(stringResource(R.string.body_fat), fat, "%") { fat = it }
            }
        }
    }
}

// ---- targets

/** The nutrient targets (set in the web): minimum, maximum and the upper limit. */
@Composable
private fun TargetsScreen() {
    val model = LocalModel.current
    var targets by remember { mutableStateOf<List<Target>?>(null) }

    suspend fun load() {
        model.load { model.api.targets() }?.let { targets = it }
    }
    LaunchedEffect(Unit) { load() }
    Screen(stringResource(R.string.nutrient_targets)) {
        val shown = targets ?: return@Screen Loading()
        if (shown.isEmpty()) return@Screen Hint(stringResource(R.string.no_targets) + "\n" + stringResource(R.string.targets_are_set_in_the_web))
        Page(::load) {
            tiles(shown, { it.nutrient }) { target ->
                val unit = " " + model.nutrientUnit(target.nutrient)
                val limits = listOfNotNull(
                    target.minimum?.let { stringResource(R.string.min, Format.number(it) + unit) }, target.maximum?.let { stringResource(R.string.max, Format.number(it) + unit) },
                    target.upperLimit?.let { stringResource(R.string.upper_limit, Format.number(it) + unit) },
                )
                TileRow { TitleAndNote(model.nutrientName(target.nutrient), limits.joinToString(" · ")) }
            }
        }
    }
}
