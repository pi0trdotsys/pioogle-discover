package dev.pioogle.discover

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp

/** The studio's mark and name, shown at the end of the settings. */
@Composable
fun StudioBadge(modifier: Modifier = Modifier, color: Color = LocalContentColor.current) {
    Row(
        modifier.fillMaxWidth().padding(vertical = 24.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painterResource(R.drawable.ic_studio_mark),
            contentDescription = null,
            modifier = Modifier.size(width = 32.dp, height = 24.dp),
            tint = color.copy(alpha = 0.7f),
        )
        Spacer(Modifier.width(10.dp))
        Text("NullPointer Studio", color = color.copy(alpha = 0.7f), style = MaterialTheme.typography.labelLarge)
    }
}
