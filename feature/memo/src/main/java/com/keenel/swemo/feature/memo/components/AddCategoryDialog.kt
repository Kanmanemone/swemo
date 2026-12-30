package com.keenel.swemo.feature.memo.components

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.keenel.swemo.designsystem.icon.SwemoIcons
import androidx.compose.ui.res.stringResource
import com.keenel.swemo.designsystem.theme.SwemoTheme
import com.keenel.swemo.feature.memo.R
import com.keenel.swemo.ui.DevicePreviews

@Composable
internal fun AddCategoryDialog(
    onDismissRequest: () -> Unit,
    onConfirmation: (String) -> Unit,
) {
    var newCategoryName by rememberSaveable { mutableStateOf("") }
    val isConfirmEnabled = newCategoryName.trim().isNotBlank()

    AlertDialog(
        onDismissRequest = {
            onDismissRequest()
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onConfirmation(newCategoryName)
                },
                enabled = isConfirmEnabled
            ) {
                Text(text = stringResource(R.string.memo_action_add))
            }
        },
        dismissButton = {
            TextButton(
                onClick = {
                    onDismissRequest()
                }
            ) {
                Text(text = stringResource(R.string.memo_action_cancel))
            }
        },
        icon = {
            Icon(
                imageVector = SwemoIcons.Add,
                contentDescription = null
            )
        },
        title = {
            Text(text = stringResource(R.string.memo_add_category_title))
        },
        text = {
            TextField(
                value = newCategoryName,
                onValueChange = { newCategoryName = it },
                placeholder = {
                    Text(stringResource(R.string.memo_add_category_label))
                }
            )
        },
    )
}

@DevicePreviews
@Composable
fun AddDialogPreview() {
    SwemoTheme {
        AddCategoryDialog(
            onDismissRequest = {},
            onConfirmation = {},
        )
    }
}