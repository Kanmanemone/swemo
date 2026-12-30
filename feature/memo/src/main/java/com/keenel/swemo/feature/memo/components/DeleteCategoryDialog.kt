package com.keenel.swemo.feature.memo.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import com.keenel.swemo.designsystem.icon.SwemoIcons
import androidx.compose.ui.res.stringResource
import com.keenel.swemo.designsystem.theme.SwemoTheme
import com.keenel.swemo.feature.memo.R
import com.keenel.swemo.ui.DevicePreviews

@Composable
internal fun DeleteCategoryDialog(
    categoryName: String,
    onDismissRequest: () -> Unit,
    onConfirmation: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismissRequest,
        confirmButton = {
            TextButton(
                onClick = onConfirmation,
            ) {
                Text(text = stringResource(R.string.memo_action_delete))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismissRequest
            ) {
                Text(text = stringResource(R.string.memo_action_cancel))
            }
        },
        icon = {
            Icon(
                imageVector = SwemoIcons.Delete,
                contentDescription = null
            )
        },
        title = {
            Text(text = stringResource(R.string.memo_delete_category))
        },
        text = {
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stringResource(R.string.memo_delete_category_message, categoryName),
                    textAlign = TextAlign.Center,
                )
            }
        },
    )
}

@DevicePreviews
@Composable
fun DeleteDialogPreview() {
    SwemoTheme {
        DeleteCategoryDialog(
            categoryName = "Example",
            onDismissRequest = {},
            onConfirmation = {},
        )
    }
}