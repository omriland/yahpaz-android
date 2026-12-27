package com.yahpz.responder

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import kotlinx.coroutines.launch

internal const val BACK_TO_TOP_LABEL = "חזרה לראש הרשימה"

/** About one phone screen of events. */
private const val ROWS_BEFORE_BACK_TO_TOP = 8

/** From further down the way up would be a long blur, so it starts here. */
private const val ROWS_SCROLLED_ON_THE_WAY_UP = 12

/** A small button over a long list, there only once its top is far behind. */
@Composable
internal fun BackToTopButton(list: LazyListState, modifier: Modifier = Modifier) {
    val scope = rememberCoroutineScope()
    val still = rememberReducedMotion()
    val isFar by remember(list) { derivedStateOf { list.firstVisibleItemIndex >= ROWS_BEFORE_BACK_TO_TOP } }
    AnimatedVisibility(isFar, modifier, enter = fadeIn(), exit = fadeOut()) {
        SmallFloatingActionButton(
            onClick = {
                scope.launch {
                    if (still) {
                        list.scrollToItem(0)
                        return@launch
                    }
                    if (list.firstVisibleItemIndex > ROWS_SCROLLED_ON_THE_WAY_UP) list.scrollToItem(ROWS_SCROLLED_ON_THE_WAY_UP)
                    list.animateScrollToItem(0)
                }
            },
            shape = CircleShape,
            containerColor = FieldTheme.accent,
            contentColor = FieldTheme.textOnAccent,
        ) {
            Icon(YzIcons.Up, contentDescription = BACK_TO_TOP_LABEL)
        }
    }
}
