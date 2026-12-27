package xyz.graphitenerd.tassel.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import xyz.graphitenerd.tassel.screens.SignOutCopy
import xyz.graphitenerd.tassel.ui.components.TasselListItem
import xyz.graphitenerd.tassel.ui.theme.DesignTokens
import xyz.graphitenerd.tassel.ui.theme.tasselColors

/**
 * The content of the navigation drawer: the name of the app, Settings, and, while someone is
 * [signedIn], Sign out. Each destination closes the drawer before it acts.
 */
@Composable
fun NavDrawerContent(
    signedIn: Boolean,
    onSettingsClick: () -> Unit,
    onSignOutClick: () -> Unit,
    onCloseDrawer: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = tasselColors()
    Column(
        modifier = modifier
            .fillMaxHeight()
            .widthIn(max = DRAWER_MAX_WIDTH)
    ) {
        Text(
            text = "Tassel",
            color = colors.text,
            fontSize = DesignTokens.Type.textXl,
            fontWeight = FontWeight.Bold,
            modifier = Modifier
                .padding(
                    horizontal = DesignTokens.Space.gutter,
                    vertical = DesignTokens.Space.space4
                )
                .semantics { heading() }
        )
        TasselListItem(
            headline = "Settings",
            supporting = "Appearance, account",
            leadingIcon = Icons.Outlined.Settings,
            ground = colors.surfaceRaised,
            onClick = {
                onCloseDrawer()
                onSettingsClick()
            }
        )
        if (signedIn) {
            TasselListItem(
                headline = "Sign out",
                supporting = SignOutCopy.ROW,
                leadingIcon = Icons.AutoMirrored.Outlined.Logout,
                ground = colors.surfaceRaised,
                onClick = {
                    onCloseDrawer()
                    onSignOutClick()
                }
            )
        }
    }
}

/** The drawer is at most this wide, inside the Material drawer sheet's own limits. */
private val DRAWER_MAX_WIDTH = 336.dp
