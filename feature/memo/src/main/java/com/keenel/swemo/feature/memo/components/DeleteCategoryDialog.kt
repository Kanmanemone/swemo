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
import com.keenel.swemo.designsystem.theme.SwemoTheme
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
                Text(text = "제거")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismissRequest
            ) {
                Text(text = "취소")
            }
        },
        icon = {
            Icon(
                imageVector = SwemoIcons.Delete,
                contentDescription = null
            )
        },
        title = {
            Text(text = "카테고리 제거")
        },
        text = {
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "$categoryName 카테고리를 제거할까요?",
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