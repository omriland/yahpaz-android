package com.yahpz.responder

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.yahpz.domain.KmPeriod
import com.yahpz.domain.PROFILE_KM_EMPTY
import com.yahpz.domain.PROFILE_KM_LOAD_FAILED
import com.yahpz.domain.PROFILE_KM_MONTHS_TAB
import com.yahpz.domain.PROFILE_KM_QUARTERS_TAB
import com.yahpz.domain.PROFILE_KM_TITLE
import com.yahpz.domain.ProfileKmBreakdown
import com.yahpz.domain.formatNumber
import kotlinx.coroutines.launch

private const val KM_RULE_NOTE =
    "נספרים רק אירועים שתיעדת ויש בהם ק״מ. הק״מ הוא המספר שהאחמ״ש רשם לך בכל אירוע, לא מד האוץ. לפי הסכום הזה מחושב החזר הדלק הרבעוני. הנתונים מתעדכנים פעמיים ביום."

/** The person's own kilometres. Everyone sees theirs, by quarter or by month. */
@Composable
fun MyKmScreen(userId: String?, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    val km = rememberOwnKm(userId)
    Column(Modifier.fillMaxSize().background(FieldTheme.page)) {
        ScreenBar(PROFILE_KM_TITLE, onBack = onBack)
        MyKmContent(km.breakdown, km.failed, onRetry = { if (userId != null) scope.launch { km.load(userId) } })
    }
}

@Composable
internal fun MyKmContent(breakdown: ProfileKmBreakdown?, failed: Boolean, onRetry: () -> Unit) {
    var byMonth by rememberSaveable { mutableStateOf(false) }
    Column(
        Modifier.verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        when {
            failed -> EmptyState(PROFILE_KM_LOAD_FAILED, actionTitle = "ניסיון נוסף", onAction = onRetry)
            breakdown == null -> LoadingBlock("טוען ק״מ…")
            breakdown.months.isEmpty() -> EmptyState(PROFILE_KM_EMPTY)
            else -> {
                Segmented(
                    listOf(PROFILE_KM_QUARTERS_TAB, PROFILE_KM_MONTHS_TAB),
                    selected = if (byMonth) 1 else 0,
                    onSelect = { byMonth = it == 1 },
                )
                KmPeriods(if (byMonth) breakdown.months else breakdown.quarters)
                NoteBox(KM_RULE_NOTE, icon = YzIcons.Fuel)
            }
        }
    }
}

@Composable
private fun KmPeriods(periods: List<KmPeriod>) {
    val most = periods.maxOf { it.km }
    RecordGroup {
        periods.forEach { period ->
            Column(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(period.label, style = TypeScale.body, color = FieldTheme.textPrimary)
                    Text("${formatNumber(period.km)} ק״מ", style = TypeScale.bodyStrong, color = FieldTheme.textPrimary)
                }
                Meter(if (most > 0) (period.km / most).toFloat() else 0f)
            }
        }
    }
}
