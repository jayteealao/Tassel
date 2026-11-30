package xyz.graphitenerd.tassel.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import xyz.graphitenerd.tassel.model.Bookmark
import xyz.graphitenerd.tassel.screens.recents.RecentsEvent
import xyz.graphitenerd.tassel.screens.recents.SearchScreenState
import xyz.graphitenerd.tassel.ui.components.focusOutline
import xyz.graphitenerd.tassel.ui.components.tasselColors
import xyz.graphitenerd.tassel.ui.theme.DesignTokens

/**
 * The top bar of a first-level screen: the menu, the screen's [title] centred, one or two named
 * actions, and a 1 dp ink rule under it inside the gutter.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeAppBar(
    title: String,
    actionIcon: ImageVector,
    actionLabel: String,
    onClickActionButton: () -> Unit,
    onClickMenuButton: () -> Unit = {},
    secondaryIcon: ImageVector? = null,
    secondaryLabel: String = "",
    onClickSecondary: () -> Unit = {}
) {
    val colors = tasselColors()
    Column(Modifier.fillMaxWidth().background(colors.ground)) {
        CenterAlignedTopAppBar(
            title = {
                Text(
                    text = title,
                    color = colors.text,
                    fontSize = DesignTokens.Type.textLg,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            },
            navigationIcon = {
                BarIconButton(Icons.Filled.Menu, "Open menu", onClickMenuButton)
            },
            actions = {
                if (secondaryIcon != null) {
                    BarIconButton(secondaryIcon, secondaryLabel, onClickSecondary)
                }
                BarIconButton(actionIcon, actionLabel, onClickActionButton)
            },
            // The frame pads for the status bar already.
            windowInsets = WindowInsets(0),
            colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                containerColor = colors.ground,
                scrolledContainerColor = colors.ground,
                navigationIconContentColor = colors.text,
                titleContentColor = colors.text,
                actionIconContentColor = colors.text
            )
        )
        Box(
            Modifier
                .padding(horizontal = DesignTokens.Space.gutter)
                .fillMaxWidth()
                .height(DesignTokens.Radius.hairlineWidth)
                .background(colors.hairline)
        )
    }
}

/** A 48 dp icon button of a top bar; [label] is its spoken name. */
@Composable
private fun BarIconButton(icon: ImageVector, label: String, onClick: () -> Unit) {
    // The Material button draws 40 dp; the whole 48 dp target is the button here.
    IconButton(
        onClick = onClick,
        modifier = Modifier
            .size(DesignTokens.Size.sizeTarget)
            .focusOutline()
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = tasselColors().text,
            modifier = Modifier.size(DesignTokens.Size.sizeIcon)
        )
    }
}

/**
 * The top bar of a screen below the first level: Back, the screen's title, and a 1 dp ink rule
 * under it inside the gutter.
 */
@Composable
fun NestedTopBar(title: String, onBack: () -> Unit, modifier: Modifier = Modifier) {
    val colors = tasselColors()
    Column(modifier.fillMaxWidth().background(colors.surface)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = DesignTokens.Size.sizeTarget)
                .padding(horizontal = DesignTokens.Space.space1),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack, modifier = Modifier.focusOutline()) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back",
                    tint = colors.text,
                    modifier = Modifier.size(DesignTokens.Size.sizeIcon)
                )
            }
            Text(
                text = title,
                color = colors.text,
                fontSize = DesignTokens.Type.textXl,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(start = DesignTokens.Space.space2)
            )
        }
        Box(
            Modifier
                .padding(horizontal = DesignTokens.Space.gutter)
                .fillMaxWidth()
                .height(DesignTokens.Radius.hairlineWidth)
                .background(colors.hairline)
        )
    }
}

/**
 * The search pill: an ink-outlined field with a named search button at its end. Typing updates
 * the query; the button or the keyboard's search key shows the results.
 */
@Composable
fun TasselSearchBar(
    searchScreenState: SearchScreenState = SearchScreenState(),
    onEvent: (RecentsEvent) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val colors = tasselColors()
    val search = {
        onEvent(RecentsEvent.Search)
        onEvent(RecentsEvent.ShowSearchResults(true))
    }
    OutlinedTextField(
        value = searchScreenState.searchQuery,
        onValueChange = { onEvent(RecentsEvent.QueryChanged(it)) },
        placeholder = {
            Text(text = "Search bookmarks", fontSize = DesignTokens.Type.textMd)
        },
        trailingIcon = {
            IconButton(
                onClick = search,
                modifier = Modifier
                    .size(DesignTokens.Size.sizeTarget)
                    .focusOutline()
            ) {
                Icon(
                    imageVector = Icons.Filled.Search,
                    contentDescription = "Search bookmarks",
                    modifier = Modifier.size(DesignTokens.Size.sizeIcon)
                )
            }
        },
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { search() }),
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = OutlinedTextFieldDefaults.MinHeight),
        textStyle = LocalTextStyle.current.copy(fontSize = DesignTokens.Type.textMd),
        colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = colors.text,
            unfocusedTextColor = colors.text,
            focusedContainerColor = colors.surface,
            unfocusedContainerColor = colors.surface,
            focusedBorderColor = colors.focus,
            unfocusedBorderColor = colors.border,
            cursorColor = colors.text,
            focusedPlaceholderColor = colors.textSecondary,
            unfocusedPlaceholderColor = colors.textSecondary,
            focusedTrailingIconColor = colors.text,
            unfocusedTrailingIconColor = colors.text
        ),
        shape = RoundedCornerShape(DesignTokens.Radius.radiusFull),
        singleLine = true
    )
}

@Composable
fun SearchContent(
    modifier: Modifier = Modifier,
    searchScreenState: SearchScreenState,
    onEvent: (RecentsEvent) -> Unit = {},
    bookmarks: List<Bookmark>
) {
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(horizontal = DesignTokens.Space.gutter)
    ) {
        item {
            Divider(
                color = tasselColors().hairline
            )
            Spacer(modifier = Modifier.height(20.dp))
            TasselSearchBar(searchScreenState, onEvent) // TODO: shared content animation
            Spacer(modifier = Modifier.height(20.dp))
            Divider(
                color = tasselColors().hairline
            )
        }
        items(
            items = bookmarks,
            key = { it.id }
        ) {
            BookmarkCard(bookmark = it)
        }
    }
}

@Preview
@Composable
fun previewAppBar() {
    HomeAppBar(
        title = "Recents",
        actionIcon = Icons.Outlined.BookmarkAdd,
        actionLabel = "Add bookmark",
        onClickActionButton = {}
    )
}

@Preview
@Composable
fun previewSearchBar() {
    TasselSearchBar()
}
