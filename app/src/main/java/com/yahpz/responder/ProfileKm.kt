package com.yahpz.responder

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.yahpz.domain.PROFILE_KM_EMPTY
import com.yahpz.domain.PROFILE_KM_LOAD_FAILED
import com.yahpz.domain.PROFILE_KM_MONTHS_TAB
import com.yahpz.domain.PROFILE_KM_QUARTERS_TAB
import com.yahpz.domain.PROFILE_KM_TITLE
import com.yahpz.domain.ProfileKmBreakdown
import com.yahpz.domain.buildProfileKmBreakdown
import com.yahpz.domain.formatNumber
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/** The person's own kilometres. Everyone sees theirs, by month or by quarter. */
@Composable
fun ProfileKmSection(userId: String) {
    val scope = rememberCoroutineScope()
    var breakdown by remember(userId) { mutableStateOf<ProfileKmBreakdown?>(null) }
    var failed by remember(userId) { mutableStateOf(false) }

    suspend fun load() {
        failed = false
        try {
            breakdown = buildProfileKmBreakdown(YahpazAPI.fetchOwnKmByMonth(userId))
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            failed = true
        }
    }
    LaunchedEffect(userId) { load() }
    ProfileKmCard(breakdown, failed, onRetry = { scope.launch { load() } })
}

@Composable
internal fun ProfileKmCard(breakdown: ProfileKmBreakdown?, failed: Boolean, onRetry: () -> Unit) {
    var byQuarter by rememberSaveable { mutableStateOf(false) }
    FieldCard {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(PROFILE_KM_TITLE, style = TypeScale.section, color = FieldTheme.textPrimary)
            when {
                failed -> {
                    Text(PROFILE_KM_LOAD_FAILED, style = TypeScale.body, color = FieldTheme.textPrimary)
                    GhostButton(title = "ניסיון נוסף", onClick = onRetry)
                }
                breakdown == null -> LoadingBlock("טוען ק״מ…")
                breakdown.months.isEmpty() -> Text(PROFILE_KM_EMPTY, style = TypeScale.body, color = FieldTheme.textSecondary)
                else -> {
                    PeriodChoice(byQuarter, onChange = { byQuarter = it })
                    val periods = if (byQuarter) breakdown.quarters else breakdown.months
                    periods.forEach { period -> LedgerRow(period.label, "${formatNumber(period.km)} ק״מ") }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PeriodChoice(byQuarter: Boolean, onChange: (Boolean) -> Unit) {
    val choices = listOf(false to PROFILE_KM_MONTHS_TAB, true to PROFILE_KM_QUARTERS_TAB)
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
        choices.forEachIndexed { index, (quarters, label) ->
            SegmentedButton(
                selected = byQuarter == quarters,
                onClick = { onChange(quarters) },
                shape = SegmentedButtonDefaults.itemShape(index, choices.size),
                colors = SegmentedButtonDefaults.colors(
                    activeContainerColor = FieldTheme.accentSubtle,
                    activeContentColor = FieldTheme.accent,
                    inactiveContainerColor = FieldTheme.raised,
                    inactiveContentColor = FieldTheme.textPrimary,
                ),
                modifier = Modifier.heightIn(min = 48.dp),
            ) { Text(label, style = TypeScale.bodyStrong) }
        }
    }
}
