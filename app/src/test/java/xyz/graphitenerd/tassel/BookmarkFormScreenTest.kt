package xyz.graphitenerd.tassel

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import androidx.lifecycle.SavedStateHandle
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.GraphicsMode
import xyz.graphitenerd.tassel.model.Bookmark
import xyz.graphitenerd.tassel.navigation.TasselRoute
import xyz.graphitenerd.tassel.screens.create.AddBookmarkUiState
import xyz.graphitenerd.tassel.screens.create.BookmarkFormContent
import xyz.graphitenerd.tassel.screens.create.BookmarkFormState
import xyz.graphitenerd.tassel.screens.create.LINK_ERROR
import xyz.graphitenerd.tassel.screens.create.NewBookmarkViewModel
import xyz.graphitenerd.tassel.screens.create.PreviewUi
import xyz.graphitenerd.tassel.screens.create.SaveError
import xyz.graphitenerd.tassel.ui.theme.TasselTheme

/** Add and Edit bookmark as the approved screens draw them, over fixed state. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class BookmarkFormScreenTest {

    @get:Rule
    val compose = createComposeRule()

    private var pastes = 0
    private var saves = 0
    private var closes = 0

    private val ardia = Bookmark(rawUrl = "https://ardia.dev/", url = "https://ardia.dev/", title = "Ardia")

    @Composable
    private fun Form(
        form: BookmarkFormState = BookmarkFormState(),
        ui: AddBookmarkUiState = AddBookmarkUiState(),
        preview: PreviewUi = PreviewUi.Empty,
        clipboardLink: String? = null,
        address: TextFieldState = TextFieldState(form.address),
        title: TextFieldState = TextFieldState(form.title)
    ) {
        TasselTheme(darkTheme = false) {
            BookmarkFormContent(
                form = form,
                addressField = address,
                titleField = title,
                ui = ui,
                preview = preview,
                clipboardLink = clipboardLink,
                onPaste = { pastes++ },
                onFolderClick = {},
                onSave = { saves++ },
                onClose = { closes++ }
            )
        }
    }

    /** A text field by the label it is read with; the label above it is not read separately. */
    private fun field(name: String) =
        compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.EditableText) and hasText(name))

    @Test
    fun anEmptyAddOffersTheClipboardLink() {
        compose.setContent { Form(clipboardLink = "https://ardia.dev/") }

        compose.onNodeWithText("https://ardia.dev/ from your clipboard").assertExists()
        compose.onNodeWithText("Paste link").performClick()

        assertEquals(1, pastes)
    }

    @Test
    fun pasteLinkHidesWithoutAClipboardLinkOrOnceALinkIsTyped() {
        compose.setContent {
            Form(form = BookmarkFormState(address = "https://kotlinlang.org"), clipboardLink = "https://ardia.dev/")
        }
        compose.onAllNodesWithText("Paste link").assertCountEquals(0)
    }

    @Test
    fun addIsNamedNewBookmarkAndClosesWithClose() {
        compose.setContent { Form() }

        compose.onNodeWithText("New bookmark").assertExists()
        field("Title (optional)").assertExists()
        compose.onNodeWithContentDescription("Close").performClick()

        assertEquals(1, closes)
    }

    @Test
    fun saveIsOffForABlankOrABadLinkAndOnForAWebLink() {
        var form by mutableStateOf(BookmarkFormState())
        compose.setContent { Form(form = form) }
        compose.onNodeWithText("Save bookmark").assertIsNotEnabled()

        form = BookmarkFormState(address = "ardia dev")
        compose.onNodeWithText("Save bookmark").assertIsNotEnabled()

        form = BookmarkFormState(address = "https://ardia.dev/")
        compose.onNodeWithText("Save bookmark").assertIsEnabled().performClick()
        assertEquals(1, saves)
    }

    @Test
    fun aBadLinkShowsAndSpeaksTheFieldError() {
        compose.setContent {
            Form(form = BookmarkFormState(address = "ardia dev"), preview = PreviewUi.Invalid)
        }

        // The error is read as the field's error, not again as text of its own.
        field("Link").assert(SemanticsMatcher.expectValue(SemanticsProperties.Error, LINK_ERROR))
        compose.onNodeWithText("No preview until the link works.").assertExists()
    }

    @Test
    fun thePreviewShowsTheRealRowItsNotesAndItsLoadingState() {
        var preview by mutableStateOf<PreviewUi>(PreviewUi.Empty)
        compose.setContent { Form(preview = preview) }
        compose.onNodeWithText("Preview").assertExists()
        compose.onNodeWithText("Paste or type a link to see how it will look.").assertExists()

        preview = PreviewUi.Loading
        compose.onNodeWithContentDescription("Loading").assertExists()

        preview = PreviewUi.Row(ardia)
        compose.onNodeWithText("Ardia").assertExists()
        compose.onNodeWithText("ardia.dev").assertExists()
    }

    @Test
    fun editIsNamedEditBookmarkWithNoPreview() {
        compose.setContent {
            Form(
                form = BookmarkFormState(address = "https://ardia.dev/", title = "Ardia", editId = 5),
                preview = PreviewUi.Row(ardia)
            )
        }

        compose.onNodeWithText("Edit bookmark").assertExists()
        field("Title").assertExists()
        compose.onNodeWithText("Save changes").assertIsEnabled()
        compose.onAllNodesWithText("Preview").assertCountEquals(0)
        compose.onAllNodesWithText("Paste link").assertCountEquals(0)
    }

    @Test
    fun whileTheBookmarkLoadsTheFieldsAndSaveAreOff() {
        compose.setContent {
            Form(form = BookmarkFormState(address = "https://ardia.dev/", editId = 5, loading = true))
        }

        field("Link").assertIsNotEnabled()
        field("Title").assertIsNotEnabled()
        compose.onNodeWithText("Save changes").assertIsNotEnabled()
    }

    @Test
    fun aFailedEditSaysSoAndTriesAgain() {
        compose.setContent {
            Form(
                form = BookmarkFormState(address = "https://ardia.dev/", editId = 5),
                ui = AddBookmarkUiState(saveError = SaveError.NotStored)
            )
        }

        compose.onNodeWithText("Changes not saved").assertExists()
        compose.onNodeWithText("Tassel couldn’t write to this phone’s storage. Try again.").assertExists()
        compose.onNodeWithText("Try again").performClick()

        assertEquals(1, saves)
    }

    @Test
    fun atDoubleFontSizeEveryControlKeepsItsTarget() {
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, 2f)) {
                Form(
                    form = BookmarkFormState(address = "https://ardia.dev/", title = "Ardia"),
                    preview = PreviewUi.Row(ardia),
                    clipboardLink = "https://ardia.dev/"
                )
            }
        }

        val clickable = compose.onAllNodes(hasClickAction()).fetchSemanticsNodes()
        assertTrue(clickable.isNotEmpty())
        clickable.forEachIndexed { index, _ ->
            val bounds = compose.onAllNodes(hasClickAction())[index].getUnclippedBoundsInRoot()
            assertTrue("control $index height ${bounds.height}", bounds.height >= 48.dp)
            assertTrue("control $index width ${bounds.width}", bounds.width >= 48.dp)
        }
    }

    @Test
    fun typingIntoLinkUpdatesTheForm() {
        val repo = FakeRepository()
        val vm = NewBookmarkViewModel(
            repo,
            repo,
            UnconfinedTestDispatcher(),
            SavedStateHandle(),
            TasselRoute.AddBookmark(1L)
        )
        compose.setContent {
            Form(form = vm.form.value, address = vm.addressField, title = vm.titleField)
        }

        field("Link").performTextInput("ardia.dev")

        val deadline = System.nanoTime() + 5_000_000_000L
        while (vm.form.value.address != "ardia.dev" && System.nanoTime() < deadline) {
            Snapshot.sendApplyNotifications()
            compose.waitForIdle()
            Thread.sleep(5)
        }
        assertEquals("ardia.dev", vm.form.value.address)
        // A screen reader reads the field by its label together with the text typed in it.
        field("Link").assert(hasText("ardia.dev"))
        field("Link").assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.ContentDescription))
    }
}
