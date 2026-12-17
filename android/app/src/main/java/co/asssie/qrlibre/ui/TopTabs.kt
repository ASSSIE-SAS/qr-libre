package co.asssie.qrlibre.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp

/**
 * The two tabs that sit above the balance card on Inicio and Portafolio, like
 * the reference fintech's top strip. The strip is split into two equal halves;
 * the tab you are NOT on carries the lime pill and the current tab stays plain
 * text on the card, exactly as the reference app paints it. Both pills are
 * taller than the visible tab strip and the card, drawn on top of them, rounds
 * its corner over the inactive one so the tabs read as part of the card. They
 * drive the same root tab as the bottom bar, so the pager animates between the
 * pages.
 */
internal val InicioPortafolioTabs = listOf(RootTab.INICIO, RootTab.PORTAFOLIO)

/** Height of the tab pills; the card overlaps their lower part Lemon-style. */
internal val TabsPillHeight = 69.dp

/** How far the card top sits below the pills' top: the overlap height. */
internal val TabsCardOverlap = 44.dp

@Composable
internal fun InicioPortafolioTabRow(
    selected: RootTab,
    onSelect: (RootTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(TabsPillHeight)
            .selectableGroup(),
        verticalAlignment = Alignment.Top,
    ) {
        InicioPortafolioTabs.forEach { tab ->
            val active = tab == selected
            // Lemon fused-tab shape: the current tab is the same surface as
            // the card and only rounds its top corners, so it reads as the
            // card extending upward; the other half is a rounded lime pill.
            val shape = when {
                active -> RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
                // The inactive lime pill keeps its outer side flush with the
                // card edge (square outer bottom corner): only its inner side
                // and top are rounded, and the card's rounded corner cuts it.
                tab == RootTab.INICIO -> RoundedCornerShape(
                    topStart = 28.dp,
                    topEnd = 28.dp,
                    bottomEnd = 28.dp,
                )
                else -> RoundedCornerShape(
                    topStart = 28.dp,
                    topEnd = 28.dp,
                    bottomStart = 28.dp,
                )
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(shape)
                    .background(if (active) MaterialTheme.colorScheme.surface else QrLibreColors.Lime)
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
