package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.LocalMall
import androidx.compose.material.icons.rounded.ShoppingBag
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.ui.theme.PriceTrackerThemeTokens

@Composable
fun StoreBadge(
    storeName: String,
    modifier: Modifier = Modifier,
) {
    val extended = PriceTrackerThemeTokens.extended
    val (bgColor, fgColor, icon) = when (storeName) {
        "Amazon" -> Triple(extended.amazonBg, extended.amazonOnBg, Icons.Rounded.ShoppingBag)
        "Flipkart" -> Triple(extended.flipkartBg, extended.flipkartOnBg, Icons.Rounded.LocalMall)
        "Apple" -> Triple(extended.appleBg, extended.appleOnBg, Icons.Rounded.Devices)
        else -> Triple(extended.otherStoreBg, extended.otherStoreOnBg, Icons.Rounded.Language)
    }

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(8.dp),
        color = bgColor,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = fgColor,
                modifier = Modifier.size(13.dp),
            )
            Text(
                text = storeName,
                style = MaterialTheme.typography.labelSmall,
                color = fgColor,
            )
        }
    }
}
