package co.asssie.qrlibre.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp

/**
 * The two tabs that sit above the balance card on Inicio and Portafolio, like
 * the reference fintech's top strip. The strip is split into two equal halves;
 * the tab you are NOT on carries the lime pill and the current tab stays plain
 * text on the card, exactly as the reference app paints it. They drive the
 * same root tab as the bottom bar, so the pager animates between the pages.
 */
internal val InicioPortafolioTabs = listOf(RootTab.INICIO, RootTab.PORTAFOLIO)

@Composable
internal fun InicioPortafolioTabRow(
    selected: RootTab,
    onSelect: (RootTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(46.dp)
            .selectableGroup(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        InicioPortafolioTabs.forEach { tab ->
            val active = tab == selected
            val pill = RoundedCornerShape(50)
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(pill)
                    .background(if (active) MaterialTheme.colorScheme.surface else QrLibreColors.Lime)
                    .border(1.dp, if (active) QrLibreColors.Divider else Color.Transparent, pill)
                    .selectable(
                        selected = active,
                        role = Role.Tab,
                        onClick = { onSelect(tab) },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stringResource(tab.labelRes),
                    style = MaterialTheme.typography.titleSmall,
                    color = if (active) QrLibreColors.Text else QrLibreColors.OnLime,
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
