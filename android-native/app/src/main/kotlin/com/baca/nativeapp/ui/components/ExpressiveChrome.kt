package com.baca.nativeapp.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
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
    MainTab.Shelf -> "Library"
    MainTab.Stats -> "Stats"
    MainTab.Explore -> "Explore"
    MainTab.Settings -> "Settings"
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun BacaFloatingToolbar(
    activeTab: MainTab,
    hasUpdateBadge: Boolean,
    onSelect: (MainTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    HorizontalFloatingToolbar(
        expanded = true,
        colors = FloatingToolbarDefaults.vibrantFloatingToolbarColors(),
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
        modifier = modifier,
    ) {
        MainTab.entries.forEach { tab ->
            val selected = activeTab == tab
            IconButton(
                onClick = { onSelect(tab) },
                colors = IconButtonDefaults.iconButtonColors(
                    containerColor = if (selected) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0f),
                    contentColor = if (selected) MaterialTheme.colorScheme.onPrimary
                    else MaterialTheme.colorScheme.onPrimaryContainer,
                ),
                modifier = Modifier.size(width = 56.dp, height = 44.dp),
            ) {
                BadgedBox(
                    badge = {
                        if (tab == MainTab.Settings && hasUpdateBadge) {
                            Badge(containerColor = MaterialTheme.colorScheme.error)
                        }
                    },
                ) {
                    Icon(tabIcon(tab), contentDescription = tabLabel(tab), modifier = Modifier.size(22.dp))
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
        enter = fadeIn() + slideInVertically { -it },
        exit = fadeOut() + slideOutVertically { -it },
        modifier = modifier,
    ) {
        message?.let { msg ->
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.inverseSurface,
                contentColor = MaterialTheme.colorScheme.inverseOnSurface,
                shadowElevation = 8.dp,
            ) {
                Text(
                    text = msg,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
                )
            }
        }
    }
}
