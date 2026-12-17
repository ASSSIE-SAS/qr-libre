package co.asssie.qrlibre.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

/**
 * Icon-only root navigation drawn as a floating pill: it keeps clear margin
 * from both sides and from the system navigation area, with a soft shadow and
 * a hairline border so it reads as a surface above the page rather than a band
 * glued to the screen edge.
 */
private val FloatingShape = RoundedCornerShape(30.dp)

/**
 * How much vertical room a scrollable root needs below its last row so the
 * content clears the floating bar entirely: the pill (60dp) + its wrapper
 * padding (10dp) + the overflow fade band (64dp) + breathing room (24dp).
 * The navigation inset is added on top at the call site, because only the
 * screen knows its own inset context.
 */
internal val FloatingBarClearance = 158.dp

/**
 * The overflow dissolve behind the floating bar. The three root tabs scroll
 * edge to edge, so their content flows under the pill: this band fades the
 * content into the page color above the bar and keeps the bar's own strip
 * clean. Content visibly dissolving near the bottom edge reads as "there is
 * more below" — the reference fintech look — instead of a hard cut.
 */
@Composable
internal fun FloatingBarOverflow(modifier: Modifier = Modifier) {
    val pageColor = MaterialTheme.colorScheme.background
    val navigationBottom = WindowInsets.navigationBars
        .asPaddingValues()
        .calculateBottomPadding()
    Box(
        modifier
            .drawWithCache {
                // The pill's top edge measured from this box's bottom: the
                // wrapper adds the navigation inset and 10dp of padding, and
                // the pill itself is 60dp tall.
                val solidTop = size.height -
                    with(density) { (navigationBottom + 70.dp).toPx() }
                val fadeTop = solidTop - with(density) { 64.dp.toPx() }
                val fade = Brush.verticalGradient(
                    colors = listOf(Color.Transparent, pageColor),
                    startY = fadeTop,
                    endY = solidTop,
                )
                onDrawBehind {
                    drawRect(fade)
                    // Below the pill's top the strip stays page-colored so
                    // nothing peeks through the 20dp margins beside the pill.
                    drawRect(
                        color = pageColor,
                        topLeft = Offset(x = 0f, y = solidTop),
                        size = Size(size.width, size.height - solidTop),
                    )
                }
            },
    )
}
@Composable
internal fun QrLibreBottomBar(
    selected: () -> RootTab,
    onSelect: (RootTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 10.dp),
    ) {
        val current = selected()
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(60.dp)
                .shadow(elevation = 12.dp, shape = FloatingShape, clip = false)
                .background(MaterialTheme.colorScheme.surface, FloatingShape)
                .border(1.dp, QrLibreColors.Divider, FloatingShape)
                .selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RootTab.entries.forEach { tab ->
                BottomBarItem(
                    tab = tab,
                    selected = tab == current,
                    onClick = { onSelect(tab) },
                )
            }
        }
    }
}

/**
 * One icon-only tab. [selectable] supplies the tab role and the selected
 * semantics; the Spanish description is the only text TalkBack gets, because
 * the bar itself paints no labels.
 */
@Composable
private fun BottomBarItem(
    tab: RootTab,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val label = stringResource(tab.labelRes)
    // The selected tab gets a rounded lime wash, and the ripple is clipped to
    // the same shape so the press feedback is never a grey square.
    Box(
        modifier = Modifier
            .width(56.dp)
            .height(48.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(if (selected) QrLibreColors.LimeSoft else Color.Transparent)
            .selectable(selected = selected, role = Role.Tab, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(tab.iconRes),
            contentDescription = null,
            tint = if (selected) QrLibreColors.Text else QrLibreColors.Muted,
            modifier = Modifier.size(31.dp),
        )
    }
}
