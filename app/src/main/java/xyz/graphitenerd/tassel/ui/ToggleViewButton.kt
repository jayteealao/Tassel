package xyz.graphitenerd.tassel.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Button
import androidx.compose.material.ButtonDefaults.buttonColors
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Info
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import compose.icons.FontAwesomeIcons
import compose.icons.fontawesomeicons.Solid
import compose.icons.fontawesomeicons.solid.Folder
import compose.icons.fontawesomeicons.solid.History
import xyz.graphitenerd.tassel.ui.components.tasselColors
import xyz.graphitenerd.tassel.ui.theme.ClearColor
import xyz.graphitenerd.tassel.ui.theme.DesignTokens

@Composable
fun IconButton(icon: ImageVector, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        modifier = Modifier
            .width(150.dp)
            .height(48.dp)
            .background(ClearColor),
        shape = RoundedCornerShape(DesignTokens.Radius.radiusSm),
        colors = buttonColors(
            backgroundColor = tasselColors().accent,
            contentColor = tasselColors().textOnAccent
        )
    ) {
        Icon(
            imageVector = icon,
            contentDescription = "",
            tint = tasselColors().textOnAccent,
            modifier = Modifier.size(48.dp)
        )
    }
}

@Composable
fun TextButton(onClick: () -> Unit, text: @Composable () -> Unit) {
    Button(
        onClick = onClick,
        modifier = Modifier
            .width(150.dp)
            .height(48.dp)
            .background(ClearColor),
        shape = RoundedCornerShape(DesignTokens.Radius.radiusSm),
        colors = buttonColors(
            backgroundColor = tasselColors().surface,
            contentColor = tasselColors().text
        ),
        border = BorderStroke(DesignTokens.Radius.borderWidth, tasselColors().border)
    ) {
        text()
    }
}

@Composable
fun ToggleButton(icon: ImageVector, text: String, onClick: () -> Unit, selected: Boolean) {
//    var toggle by remember { mutableStateOf(selected) }

    when (selected) {
        true -> {
            IconButton(
                icon = icon,
                onClick = {}
            )
        }

        false -> {
            TextButton(
                onClick = onClick
            ) {
                Text(text = text)
            }
        }
    }
}

enum class ToggleButtonState {
    FOLDERS,
    RECENTS
}

@Composable
fun BottomNavButton(state: ToggleButtonState, onClick: (state: ToggleButtonState) -> Unit = {}) {
    var toggleButtonState by remember { mutableStateOf(state) }

    Row(modifier = Modifier.wrapContentSize()) {
        ToggleButton(
            icon = FontAwesomeIcons.Solid.History,
            text = "Recents",
            onClick = {
                toggleButtonState = ToggleButtonState.RECENTS
                onClick(toggleButtonState)
            },
            selected = toggleButtonState == ToggleButtonState.RECENTS
        )

        ToggleButton(
            icon = FontAwesomeIcons.Solid.Folder,
            text = "Folders",
            onClick = {
                toggleButtonState = ToggleButtonState.FOLDERS
                onClick(toggleButtonState)
            },
            selected = toggleButtonState == ToggleButtonState.FOLDERS
        )
    }
}

/** The bottom bar of Recents and Folders; [current] is the one on screen. */
@Composable
fun BottomNavButton(current: ToggleButtonState, onRecents: () -> Unit, onFolders: () -> Unit) {
    Row(modifier = Modifier.wrapContentSize()) {
        ToggleButton(
            icon = FontAwesomeIcons.Solid.History,
            text = "Recents",
            onClick = onRecents,
            selected = current == ToggleButtonState.RECENTS
        )

        ToggleButton(
            icon = FontAwesomeIcons.Solid.Folder,
            text = "Folders",
            onClick = onFolders,
            selected = current == ToggleButtonState.FOLDERS
        )
    }
}

@Preview
@Composable
fun prevIB() {
    IconButton(icon = Icons.Default.Info, onClick = {})
}

@Preview
@Composable
fun prevTB() {
    TextButton(onClick = {}) {
        Text(text = "Folders")
    }
}

@Preview
@Composable
fun prevToggle() {
    var toggle by remember { mutableStateOf(false) }

    ToggleButton(
        icon = Icons.Default.Email,
        text = "Folder",
        onClick = {
            toggle = !toggle
        },
        selected = toggle == true
    )
}

@Preview
@Composable
fun prevBNB() {
    BottomNavButton(ToggleButtonState.RECENTS)
}
