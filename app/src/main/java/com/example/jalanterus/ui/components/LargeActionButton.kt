package com.example.jalanterus.ui.components

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/** UX-04 single-tap action. TODO(UX-04) touch-target size is TBD; 56dp is a placeholder. */
@Composable
fun LargeActionButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    secondary: Boolean = false,
) {
    val m = modifier.fillMaxWidth().heightIn(min = 56.dp)
    if (secondary) OutlinedButton(onClick, m, enabled) { Text(text) }
    else Button(onClick, m, enabled) { Text(text) }
}
