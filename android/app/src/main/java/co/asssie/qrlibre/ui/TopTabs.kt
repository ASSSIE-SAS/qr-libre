package co.asssie.qrlibre.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp

/**
 * The two tabs that sit above the balance card on Inicio and Portafolio, like
 * the reference fintech's top strip. The strip is split into two equal halves;
 * the tab you are NOT on carries the lime pill and the current tab stays plain
 * text on the card, exactly as the reference app paints it. The pills are as
 * tall as the visible tab strip and the card, drawn on top of them, rounds its
 * corner over the inactive one; the inactive pill rounds its inner bottom
 * corner right where the card begins and keeps only a slim outer extension for
 * the card's corner to cut, so nothing looks sliced by a straight edge. They
 * drive the same root tab as the bottom bar, so the pager animates between the
 * pages.
 */
internal val InicioPortafolioTabs = listOf(RootTab.INICIO, RootTab.PORTAFOLIO)

/** Rounded corner of the tabs and the card top corner. */
internal val TabsCorner = 28.dp

/** Visible tab strip height; the card starts right below it. */
internal val TabsPillHeight = 44.dp

/** How far the card top sits below the pills' top (the merge line). */
internal val TabsCardOverlap = 44.dp

/** Inner bottom rounding of the inactive lime pill at the merge line. */
private val TabsInnerCorner = 16.dp

/** Inner top corner radius: tighter than the outer one, like the reference. */
private val TabsInnerTopCorner = 20.dp

@Composable
internal fun InicioPortafolioTabRow(
    selected: RootTab,
    onSelect: (RootTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    val surface = MaterialTheme.colorScheme.surface
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(TabsCardOverlap + TabsCorner),
    ) {
    Row(
        modifier = Modifier
            .fillMaxSize()
            .selectableGroup(),
        verticalAlignment = Alignment.Top,
    ) {
        InicioPortafolioTabs.forEach { tab ->
            val active = tab == selected
            val isLeft = tab == RootTab.INICIO
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
            ) {
                if (!active) {
                    // Outer extension the card's rounded corner carves into a
                    // slim crescent, flush with the card edge.
                    val extensionShape = if (isLeft) {
                        RoundedCornerShape(topStart = TabsCorner)
                    } else {
                        RoundedCornerShape(topEnd = TabsCorner)
                    }
                    Box(
                        modifier = Modifier
                            .align(if (isLeft) Alignment.TopStart else Alignment.TopEnd)
                            .width(TabsCorner)
                            .fillMaxHeight()
                            .clip(extensionShape)
                            .background(QrLibreColors.Lime),
                    )
                }
                val pillShape = when {
                    active && isLeft -> RoundedCornerShape(
                        topStart = TabsCorner,
                        topEnd = TabsInnerTopCorner,
                    )
                    active -> RoundedCornerShape(
                        topStart = TabsInnerTopCorner,
                        topEnd = TabsCorner,
                    )
                    isLeft -> RoundedCornerShape(
                        topStart = TabsCorner,
                        topEnd = TabsInnerTopCorner,
                        bottomEnd = TabsInnerCorner,
                    )
                    else -> RoundedCornerShape(
                        topStart = TabsInnerTopCorner,
                        topEnd = TabsCorner,
                        bottomStart = TabsInnerCorner,
                    )
                }
                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .height(TabsCardOverlap)
                        .clip(pillShape)
                        .background(
                            if (active) MaterialTheme.colorScheme.surface else QrLibreColors.Lime,
                        )
                        .selectable(
                            selected = active,
                            role = Role.Tab,
                            onClick = { onSelect(tab) },
                        ),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    Text(
                        text = stringResource(tab.labelRes),
                        style = MaterialTheme.typography.titleSmall,
                        color = if (active) QrLibreColors.Text else QrLibreColors.OnLime,
                        modifier = Modifier.padding(top = 12.dp),
                    )
                }
            }
        }
    }
    // The active (white) pill follows the inactive pill's inner curve down to
    // the card line, so the gap between the two pills closes into a white
    // wedge instead of leaving a page-colored hole, like the reference app.
    Canvas(modifier = Modifier.matchParentSize()) {
        val x = size.width / 2f
        val h = TabsCardOverlap.toPx()
        val r = TabsInnerCorner.toPx()
        val path = Path()
        if (selected == RootTab.INICIO) {
            path.moveTo(x, h - r)
            path.arcTo(Rect(x, h - 2 * r, x + 2 * r, h), 180f, -90f, false)
            path.lineTo(x, h)
        } else {
            path.moveTo(x, h - r)
            path.arcTo(Rect(x - 2 * r, h - 2 * r, x, h), 0f, 90f, false)
            path.lineTo(x, h)
        }
        path.close()
        drawPath(path, color = surface)
    }
    }
}

/**
 * A circular ink button with a lime glyph and a caption below, the reference
 * wallet's quick actions on its balance card.
 */
@Composable
internal fun LemonActionButton(
    iconRes: Int,
    label: String,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .clip(MaterialTheme.shapes.extraSmall)
            .clickable(onClickLabel = label, onClick = onClick)
            .padding(4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            modifier = Modifier
                .size(52.dp)
                .clip(CircleShape)
                .background(QrLibreColors.HeroInk),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = null,
                tint = QrLibreColors.HeroSurface,
                modifier = Modifier.size(24.dp),
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = QrLibreColors.Text,
        )
    }
}
