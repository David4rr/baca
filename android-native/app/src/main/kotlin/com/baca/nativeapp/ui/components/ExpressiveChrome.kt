package com.baca.nativeapp.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FloatingToolbarDefaults
import androidx.compose.material3.HorizontalFloatingToolbar
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.baca.nativeapp.data.MainTab

private fun tabIcon(tab: MainTab): ImageVector = when (tab) {
    MainTab.Shelf -> Icons.Rounded.Home
    MainTab.Stats -> Icons.Rounded.BarChart
    MainTab.Explore -> Icons.Rounded.Explore
    MainTab.Settings -> Icons.Rounded.Settings
}

private fun tabLabel(tab: MainTab): String = when (tab) {
    MainTab.Shelf -> "Pustaka"
    MainTab.Stats -> "Statistik"
    MainTab.Explore -> "Jelajah"
    MainTab.Settings -> "Setelan"
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun BacaFloatingToolbar(
    activeTab: MainTab,
    hasUpdateBadge: Boolean,
    onSelect: (MainTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    val spatial = MaterialTheme.motionScheme.fastSpatialSpec<androidx.compose.ui.unit.IntSize>()
    val fade = MaterialTheme.motionScheme.fastEffectsSpec<Float>()

    HorizontalFloatingToolbar(
        expanded = true,
        colors = FloatingToolbarDefaults.vibrantFloatingToolbarColors(
            toolbarContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            toolbarContentColor = MaterialTheme.colorScheme.onSurface,
        ),
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
        modifier = modifier,
    ) {
        MainTab.entries.forEach { tab ->
            val selected = activeTab == tab
            Surface(
                onClick = { onSelect(tab) },
                shape = CircleShape,
                color = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
                contentColor = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = if (selected) 16.dp else 13.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    BadgedBox(
                        badge = {
                            if (tab == MainTab.Settings && hasUpdateBadge) {
                                Badge(containerColor = MaterialTheme.colorScheme.error)
                            }
                        },
                    ) {
                        Icon(tabIcon(tab), contentDescription = tabLabel(tab), modifier = Modifier.size(20.dp))
                    }
                    AnimatedVisibility(
                        visible = selected,
                        enter = fadeIn(fade) + expandHorizontally(spatial),
                        exit = fadeOut(fade) + shrinkHorizontally(spatial),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Spacer(Modifier.width(7.dp))
                            Text(tabLabel(tab), fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun DynamicPillToast(
    message: String?,
    modifier: Modifier = Modifier,
) {
    AnimatedVisibility(
        visible = message != null,
        enter = fadeIn() + androidx.compose.animation.slideInVertically { -it },
        exit = fadeOut() + androidx.compose.animation.slideOutVertically { -it },
        modifier = modifier,
    ) {
        message?.let { msg ->
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.inverseSurface,
                contentColor = MaterialTheme.colorScheme.inverseOnSurface,
                shadowElevation = 8.dp,
            ) {
                Text(msg, fontSize = 13.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp))
            }
        }
    }
}
