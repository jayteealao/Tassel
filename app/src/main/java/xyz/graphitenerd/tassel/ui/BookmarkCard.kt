package xyz.graphitenerd.tassel.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import java.net.URI
import xyz.graphitenerd.tassel.R
import xyz.graphitenerd.tassel.model.Bookmark
import xyz.graphitenerd.tassel.ui.search.highlightMatches
import xyz.graphitenerd.tassel.ui.theme.DesignTokens
import xyz.graphitenerd.tassel.ui.theme.TasselTheme
import xyz.graphitenerd.tassel.ui.theme.focusOutline
import xyz.graphitenerd.tassel.ui.theme.tasselColors

/**
 * A bookmark in a list: a flat row with the site tile, a title of up to two lines, the host under
 * it and an ink rule below. The list around it supplies the gutter. Tapping opens, a long press
 * starts selection; in selection mode a check shows and a selected row takes the soft ink ground.
 * In search results, the words of [query] are marked in the title and the host, and
 * [folderLabel] names the folder after the host ("· in Rust / Articles"). A list whose rows swipe
 * passes the same actions as [accessibilityActions], so TalkBack offers them on the row.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun BookmarkCard(
    modifier: Modifier = Modifier,
    bookmark: Bookmark,
    isSelected: Boolean = false,
    selectionEnabled: Boolean = false,
    onClick: () -> Unit = {},
    onLongPress: () -> Unit = {},
    query: String = "",
    folderLabel: String? = null,
    accessibilityActions: List<CustomAccessibilityAction> = emptyList()
) {
    val colors = tasselColors()
    val title = remember(bookmark) { bookmarkRowTitle(bookmark) }
    val host = remember(bookmark) { bookmarkHost(bookmark) }
    // The whole title is marked and the text then cut, so a match is never split by the ellipsis.
    val titleText = remember(title, query) { highlightMatches(title.text, query) }
    val hostText = remember(host, query, folderLabel) {
        buildAnnotatedString {
            append(highlightMatches(host, query))
            if (folderLabel != null) append(" · in $folderLabel")
        }
    }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(if (selectionEnabled && isSelected) colors.accentSoft else colors.surface)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .focusOutline()
                .combinedClickable(onClick = onClick, onLongClick = onLongPress)
                .semantics {
                    if (selectionEnabled) selected = isSelected
                    if (accessibilityActions.isNotEmpty()) customActions = accessibilityActions
                }
                .heightIn(min = ROW_MIN_HEIGHT)
                .padding(vertical = DesignTokens.Space.space3),
            horizontalArrangement = Arrangement.spacedBy(DesignTokens.Space.space3),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AnimatedVisibility(
                visible = selectionEnabled,
                enter = fadeIn(tween(DesignTokens.Motion.durationFast)) +
                    scaleIn(tween(DesignTokens.Motion.durationFast)),
                exit = fadeOut(tween(DesignTokens.Motion.durationFast)) +
                    scaleOut(tween(DesignTokens.Motion.durationFast))
            ) {
                SelectionCheckbox(isSelected = isSelected)
            }
            SiteTile(host = host, favIcon = bookmark.favIcon)
            Column(Modifier.weight(1f)) {
                Text(
                    text = titleText,
                    color = if (title.isFallback) colors.textSecondary else colors.text,
                    fontSize = DesignTokens.Type.textMd,
                    fontWeight = if (title.isFallback) FontWeight.Normal else FontWeight.Medium,
                    fontStyle = if (title.isFallback) FontStyle.Italic else FontStyle.Normal,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = hostText,
                    color = colors.textSecondary,
                    fontSize = DesignTokens.Type.textSm,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Box(
            Modifier
                .fillMaxWidth()
                .height(DesignTokens.Radius.hairlineWidth)
                .background(colors.hairline)
        )
    }
}

/**
 * The 48 dp tile with the site's first letter. A stored favicon draws over the letter; while it
 * loads, or when it fails, the letter stays. The tile is decorative: the row's text names the site.
 */
@Composable
private fun SiteTile(host: String, favIcon: String?) {
    val colors = tasselColors()
    val shape = RoundedCornerShape(DesignTokens.Radius.radiusSm)
    Box(
        modifier = Modifier
            .clearAndSetSemantics { }
            .size(DesignTokens.Size.sizeTarget)
            .clip(shape)
            .background(colors.surface)
            .border(DesignTokens.Radius.hairlineWidth, colors.border, shape),
        contentAlignment = Alignment.Center
    ) {
        // A favicon with transparent parts would let the letter show through, and the letter
        // grows with the font size while the icon does not, so the letter goes once it loads.
        var iconLoaded by remember(favIcon) { mutableStateOf(false) }
        if (!iconLoaded) {
            Text(
                text = siteLetter(host),
                color = colors.text,
                fontSize = DesignTokens.Type.textLg,
                fontWeight = FontWeight.Black
            )
        }
        if (!favIcon.isNullOrBlank()) {
            BookmarkThumbnail(
                url = favIcon,
                contentDescription = null,
                showPlaceholder = false,
                modifier = Modifier
                    .size(DesignTokens.Size.sizeFavicon),
                onSuccess = { iconLoaded = true }
            )
        }
    }
}

/** The title a row shows, and whether it is the host standing in for a missing title. */
internal data class RowTitle(val text: String, val isFallback: Boolean)

/**
 * The bookmark's title, or, when the title is missing or blank, its host and path (for example
 * `github.com/ctjhoa/rust-learning`), so two untitled pages of one site can be told apart and the
 * line differs from the host line under it.
 */
internal fun bookmarkRowTitle(bookmark: Bookmark): RowTitle {
    val title = bookmark.title
    return if (title.isNullOrBlank()) {
        RowTitle(bookmarkHostAndPath(bookmark), isFallback = true)
    } else {
        RowTitle(title, isFallback = false)
    }
}

/** The host as [bookmarkHost] gives it, then the path without a trailing slash; no query. */
internal fun bookmarkHostAndPath(bookmark: Bookmark): String {
    val host = bookmarkHost(bookmark)
    val raw = (bookmark.url?.takeIf { it.isNotBlank() } ?: bookmark.rawUrl).trim()
    val withScheme = if ("://" in raw) raw else "https://$raw"
    val path = runCatching { URI(withScheme).rawPath }.getOrNull().orEmpty().trimEnd('/')
    return host + path
}

/**
 * The host of the bookmark's link without a leading `www.`, for example `example.com`. A link
 * with no scheme is read as https; text that is no link at all comes back as it is.
 */
internal fun bookmarkHost(bookmark: Bookmark): String {
    val raw = (bookmark.url?.takeIf { it.isNotBlank() } ?: bookmark.rawUrl).trim()
    val withScheme = if ("://" in raw) raw else "https://$raw"
    val host = runCatching { URI(withScheme).host }.getOrNull()
    return host?.removePrefix("www.")?.takeIf { it.isNotBlank() } ?: raw
}

private fun siteLetter(host: String): String =
    host.firstOrNull { it.isLetterOrDigit() }?.uppercase() ?: "#"

/**
 * A bookmark's image. The request carries no fixed size, so Coil decodes it at the size of the
 * box it is drawn in, not larger. A decorative image passes a null [contentDescription]; with
 * [showPlaceholder] false nothing draws until the image loads, so what is under it shows.
 */
@Composable
internal fun BookmarkThumbnail(
    url: String?,
    contentDescription: String?,
    modifier: Modifier,
    showPlaceholder: Boolean = true,
    imageLoader: ImageLoader = SingletonImageLoader.get(LocalPlatformContext.current),
    onSuccess: () -> Unit = {}
) {
    val placeholder = if (showPlaceholder) painterResource(R.drawable.placeholder) else null
    AsyncImage(
        model = url,
        contentDescription = contentDescription,
        imageLoader = imageLoader,
        modifier = modifier,
        placeholder = placeholder,
        fallback = placeholder,
        onSuccess = { onSuccess() },
        contentScale = ContentScale.Fit
    )
}

/** The minimum height of a row; it grows with the text at large font sizes. */
private val ROW_MIN_HEIGHT = 72.dp

@Preview(showBackground = true)
@Composable
fun BookmarkCardPreview() {
    TasselTheme(darkTheme = false) {
        Column(Modifier.padding(horizontal = DesignTokens.Space.gutter)) {
            BookmarkCard(
                bookmark = Bookmark(
                    title = "Compose layout basics | Jetpack Compose | Android Developers",
                    rawUrl = "https://developer.android.com/develop/ui/compose/layouts/basics"
                )
            )
            BookmarkCard(bookmark = Bookmark(rawUrl = "https://www.example.com/a"))
        }
    }
}
