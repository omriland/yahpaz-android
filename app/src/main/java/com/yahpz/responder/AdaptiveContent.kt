package com.yahpz.responder

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetState
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import com.yahpz.domain.AdaptiveLayout
import com.yahpz.domain.LIST_DETAIL_EMPTY_HINT
import com.yahpz.domain.LIST_PANE_WIDTH_DP
import com.yahpz.domain.SHEET_MAX_WIDTH_DP
import com.yahpz.domain.adaptiveLayoutFor

@Composable
internal fun currentAdaptiveLayout(): AdaptiveLayout =
    LocalConfiguration.current.let { adaptiveLayoutFor(it.screenWidthDp, it.screenHeightDp) }

/** Caps a single-column screen near 600dp and centres it. On a phone the content fills the width. */
@Composable
internal fun AdaptiveContentFrame(
    layout: AdaptiveLayout,
    content: @Composable () -> Unit,
) {
    val maxWidthDp = layout.contentMaxWidthDp
    if (maxWidthDp == null) {
        content()
        return
    }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Box(Modifier.widthIn(max = maxWidthDp.dp).fillMaxHeight()) { content() }
    }
}

/** A bottom sheet that stays [SHEET_MAX_WIDTH_DP] wide on big screens instead of stretching. */
@Composable
internal fun AdaptiveBottomSheet(
    onDismissRequest: () -> Unit,
    sheetState: SheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        modifier = modifier.windowInsetsPadding(topRoom),
        sheetState = sheetState,
        sheetMaxWidth = SHEET_MAX_WIDTH_DP.dp,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = FieldTheme.over,
        contentColor = FieldTheme.textPrimary,
        scrimColor = FieldTheme.scrim,
        dragHandle = {
            Box(
                Modifier
                    .padding(top = 12.dp, bottom = 8.dp)
                    .size(width = 44.dp, height = 5.dp)
                    .background(FieldTheme.strong, CircleShape),
            )
        },
    ) {
        LightClockAboveSheet()
        content()
    }
}

/** A sheet is a window of its own, over a darkened screen: dark clock digits would vanish there. */
@Composable
private fun LightClockAboveSheet() {
    val view = LocalView.current
    val window = (view.parent as? DialogWindowProvider)?.window ?: return
    SideEffect { WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = false }
}

/** What a sheet holds: its name, a line about it, and the content, with the sheet's own margins. */
@Composable
internal fun SheetBody(
    title: String?,
    modifier: Modifier = Modifier,
    sub: String? = null,
    scrolls: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .imePadding()
            .then(if (scrolls) Modifier.verticalScroll(rememberScrollState()) else Modifier)
            .padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        if (title != null) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(title, style = TypeScale.title, color = FieldTheme.textPrimary, modifier = Modifier.semantics { heading() })
                if (!sub.isNullOrBlank()) Text(sub, style = TypeScale.meta, color = FieldTheme.textSecondary)
            }
        }
        content()
    }
}

/** A yes-or-no question over the screen. [danger] marks a step that cannot be taken back. */
@Composable
internal fun ConfirmDialog(
    title: String,
    text: String,
    confirmTitle: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    dismissTitle: String = "ביטול",
    danger: Boolean = false,
    busy: Boolean = false,
    error: String? = null,
) {
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        shape = RoundedCornerShape(28.dp),
        containerColor = FieldTheme.over,
        title = { Text(title, style = TypeScale.title, color = FieldTheme.textPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(text, style = TypeScale.body, color = FieldTheme.textSecondary)
                error?.let { NoteBox(it, tone = NoteTone.BAD) }
            }
        },
        confirmButton = {
            YzButton(confirmTitle, onConfirm, look = if (danger) ButtonLook.DANGER_TEXT else ButtonLook.TEXT, busy = busy, enabled = !busy)
        },
        dismissButton = { YzButton(dismissTitle, onDismiss, look = ButtonLook.TEXT, enabled = !busy) },
    )
}

internal const val LIST_PANE_TAG = "list-pane"
internal const val DETAIL_PANE_TAG = "detail-pane"

/**
 * On expanded width the list keeps [LIST_PANE_WIDTH_DP] at the start and the opened item shows beside it.
 * Otherwise only the list is drawn and the caller opens the item its own way. Back closes the pane first.
 */
@Composable
internal fun ListDetailLayout(
    layout: AdaptiveLayout,
    detailPane: (@Composable () -> Unit)?,
    onCloseDetail: () -> Unit,
    list: @Composable () -> Unit,
) {
    if (!layout.listDetail) {
        list()
        return
    }
    BackHandler(enabled = detailPane != null, onBack = onCloseDetail)
    Row(Modifier.fillMaxSize()) {
        Box(Modifier.width(LIST_PANE_WIDTH_DP.dp).fillMaxHeight().testTag(LIST_PANE_TAG)) { list() }
        Box(
            Modifier
                .weight(1f)
                .fillMaxHeight()
                .background(FieldTheme.sunken)
                .padding(14.dp)
                .clip(RoundedCornerShape(28.dp))
                .background(FieldTheme.page),
        ) {
            if (detailPane == null) {
                Column(
                    Modifier.align(Alignment.Center).padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    LeadIcon(YzIcons.Events)
                    Text(LIST_DETAIL_EMPTY_HINT, style = TypeScale.body, color = FieldTheme.textMuted, textAlign = TextAlign.Center)
                }
            } else {
                Box(Modifier.fillMaxSize().testTag(DETAIL_PANE_TAG)) { detailPane() }
            }
        }
    }
}
