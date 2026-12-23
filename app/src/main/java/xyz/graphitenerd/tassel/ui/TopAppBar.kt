package xyz.graphitenerd.tassel.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import xyz.graphitenerd.tassel.screens.recents.RecentsEvent
import xyz.graphitenerd.tassel.screens.recents.SearchScreenState
import xyz.graphitenerd.tassel.ui.theme.DesignTokens
import xyz.graphitenerd.tassel.ui.theme.focusOutline
import xyz.graphitenerd.tassel.ui.theme.tasselColors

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
            // Every bar kind is one height, so beside a nested bar on a wide window the rules align.
            expandedHeight = DesignTokens.Size.sizeControl + DesignTokens.Space.space3,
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
internal fun BarIconButton(icon: ImageVector, label: String, onClick: () -> Unit) {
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
 * The top bar of a screen below the first level: Back (spoken as [backLabel], "Back to Rust" in a
 * folder), the screen's title on one line, the [actions] after it, and a 1 dp ink rule under it
 * inside the gutter. With no [onBack] there is no Back, and the title starts at the gutter: the
 * detail pane of a wide window, whose folder list beside it is the way back.
 */
@Composable
fun NestedTopBar(
    title: String,
    onBack: (() -> Unit)?,
    modifier: Modifier = Modifier,
    backLabel: String = "Back",
    actions: @Composable RowScope.() -> Unit = {}
) {
    val colors = tasselColors()
    Column(modifier.fillMaxWidth().background(colors.surface)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = DesignTokens.Size.sizeControl + DesignTokens.Space.space3)
                .padding(horizontal = DesignTokens.Space.space1),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (onBack != null) {
                IconButton(onClick = onBack, modifier = Modifier.focusOutline()) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = backLabel,
                        tint = colors.text,
                        modifier = Modifier.size(DesignTokens.Size.sizeIcon)
                    )
                }
            }
            Text(
                text = title,
                color = colors.text,
                fontSize = DesignTokens.Type.textXl,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .padding(
                        // Without Back, the row's own inset plus this lands on the gutter.
                        start = if (onBack != null) {
                            DesignTokens.Space.space2
                        } else {
                            DesignTokens.Space.space4
                        }
                    )
            )
            actions()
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
 * The top bar of a form such as Add or Edit bookmark: Close (a 48 dp button that leaves the form
 * without saving), the form's [title] at the start, and a 1 dp ink rule under it inside the gutter.
 */
@Composable
fun FormTopBar(title: String, onClose: () -> Unit, modifier: Modifier = Modifier) {
    val colors = tasselColors()
    Column(modifier.fillMaxWidth().background(colors.surface)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = DesignTokens.Size.sizeControl + DesignTokens.Space.space3)
                .padding(horizontal = DesignTokens.Space.space1),
            verticalAlignment = Alignment.CenterVertically
        ) {
            BarIconButton(Icons.Filled.Close, "Close", onClose)
            Text(
                text = title,
                color = colors.text,
                fontSize = DesignTokens.Type.textLg,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = DesignTokens.Space.space2)
                    .semantics { heading() }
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
 * The search pill: an ink-outlined field. Results follow the typing, so nothing submits: the
 * keyboard's search key only closes the keyboard.
 *
 * On the search screen [onClear] is given, and the button at the end is × "Clear search", shown
 * while there is a query. Elsewhere the button is the glass "Search bookmarks", which opens search.
 * With [onOpen] (Recents) the pill is one button that opens search when tapped or activated: it
 * takes no typing and moving focus onto it changes nothing. [focusRequester] lets a screen give the
 * field the focus.
 */
@Composable
fun TasselSearchBar(
    searchScreenState: SearchScreenState = SearchScreenState(),
    onEvent: (RecentsEvent) -> Unit = {},
    modifier: Modifier = Modifier,
    onClear: (() -> Unit)? = null,
    focusRequester: FocusRequester? = null,
    onOpen: (() -> Unit)? = null
) {
    if (onOpen != null) {
        Box(modifier.fillMaxWidth()) {
            // The pill only opens search, so it never shows a query: the list under it is
            // unfiltered, and a kept query would read as a filter that is not applied.
            SearchField(SearchScreenState(), onEvent, Modifier.clearAndSetSemantics { }, null, null)
            Box(
                Modifier
                    .matchParentSize()
                    .clip(RoundedCornerShape(DesignTokens.Radius.radiusFull))
                    .focusOutline(RoundedCornerShape(DesignTokens.Radius.radiusFull))
                    .clickable(role = Role.Button, onClick = onOpen)
                    .semantics { contentDescription = SEARCH_LABEL }
            )
        }
    } else {
        SearchField(
            searchScreenState,
            onEvent,
            modifier,
            onClear,
            focusRequester
        )
    }
}

@Composable
private fun SearchField(
    searchScreenState: SearchScreenState,
    onEvent: (RecentsEvent) -> Unit,
    modifier: Modifier,
    onClear: (() -> Unit)?,
    focusRequester: FocusRequester?
) {
    val colors = tasselColors()
    val keyboard = LocalSoftwareKeyboardController.current
    val showClear = onClear != null && searchScreenState.searchQuery.isNotBlank()
    OutlinedTextField(
        value = searchScreenState.searchQuery,
        onValueChange = { onEvent(RecentsEvent.QueryChanged(it)) },
        placeholder = {
            Text(text = SEARCH_LABEL, fontSize = DesignTokens.Type.textMd)
        },
        trailingIcon = when {
            showClear -> {
                { SearchBarButton(Icons.Filled.Close, "Clear search") { onClear?.invoke() } }
            }

            onClear == null -> {
                {
                    SearchBarButton(Icons.Filled.Search, SEARCH_LABEL) {
                        onEvent(RecentsEvent.ShowSearchResults(true))
                    }
                }
            }

            else -> null
        },
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }),
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = OutlinedTextFieldDefaults.MinHeight)
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            // The placeholder goes once the person types, so the field keeps its name here.
            .semantics { contentDescription = SEARCH_LABEL },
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

/** The 48 dp button at the end of the search pill; [label] is its spoken name. */
@Composable
private fun SearchBarButton(icon: ImageVector, label: String, onClick: () -> Unit) {
    IconButton(
        onClick = onClick,
        modifier = Modifier
            .size(DesignTokens.Size.sizeTarget)
            .focusOutline()
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            modifier = Modifier.size(DesignTokens.Size.sizeIcon)
        )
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

private const val SEARCH_LABEL = "Search bookmarks"
