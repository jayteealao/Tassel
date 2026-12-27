package xyz.graphitenerd.tassel

import android.os.Build
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import xyz.graphitenerd.tassel.model.Bookmark
import xyz.graphitenerd.tassel.screens.create.AddBookmarkUiState
import xyz.graphitenerd.tassel.screens.create.BookmarkFormContent
import xyz.graphitenerd.tassel.screens.create.BookmarkFormState
import xyz.graphitenerd.tassel.screens.create.PreviewUi
import xyz.graphitenerd.tassel.screens.create.SaveError
import xyz.graphitenerd.tassel.ui.theme.TasselTheme

/** Add and Edit bookmark as the approved screens draw them, in both themes, against the goldens. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [Build.VERSION_CODES.S], qualifiers = RobolectricDeviceQualifiers.MediumPhone)
class BookmarkFormScreenshotTest {

    private val ardiaTitle = "Ardia · a free Arc alternative for Mac, built on Chromium"
    private val ardia = Bookmark(rawUrl = "https://ardia.dev/", url = "https://ardia.dev/", title = ardiaTitle)

    private val filled = BookmarkFormState(address = "https://ardia.dev/", title = ardiaTitle)

    private val rust = BookmarkFormState(
        address = "https://naftuli.wtf/2019/03/20/rust-the-hard-parts/",
        title = "Rust: The Hard Parts - Part One · naftuli.wtf",
        folderId = 20,
        folderLabel = "Rust",
        editId = 5
    )

    @Composable
    private fun Form(
        form: BookmarkFormState,
        preview: PreviewUi = PreviewUi.Empty,
        clipboardLink: String? = null,
        saveError: SaveError? = null
    ) {
        BookmarkFormContent(
            form = form,
            addressField = remember { TextFieldState(form.address) },
            titleField = remember { TextFieldState(form.title) },
            ui = AddBookmarkUiState(saveError = saveError),
            preview = preview,
            clipboardLink = clipboardLink,
            onPaste = {},
            onFolderClick = {},
            onSave = {},
            onClose = {}
        )
    }

    @Test
    fun addBookmarkLight() {
        captureRoboImage("src/test/screenshots/add_bookmark_light.png") {
            TasselTheme(darkTheme = false) { Form(filled, PreviewUi.Row(ardia)) }
        }
    }

    @Test
    fun addBookmarkDark() {
        captureRoboImage("src/test/screenshots/add_bookmark_dark.png") {
            TasselTheme(darkTheme = true) { Form(filled, PreviewUi.Row(ardia)) }
        }
    }

    @Test
    fun addBookmarkEmptyLight() {
        captureRoboImage("src/test/screenshots/add_bookmark_empty_light.png") {
            TasselTheme(darkTheme = false) {
                Form(BookmarkFormState(), clipboardLink = "https://ardia.dev/")
            }
        }
    }

    @Test
    fun addBookmarkEmptyDark() {
        captureRoboImage("src/test/screenshots/add_bookmark_empty_dark.png") {
            TasselTheme(darkTheme = true) {
                Form(BookmarkFormState(), clipboardLink = "https://ardia.dev/")
            }
        }
    }

    @Test
    fun addBookmarkErrorLight() {
        captureRoboImage("src/test/screenshots/add_bookmark_error_light.png") {
            TasselTheme(darkTheme = false) {
                Form(BookmarkFormState(address = "ardia dev"), PreviewUi.Invalid)
            }
        }
    }

    private val taken = SaveError.LinkTaken(ardia, "Reading for the long winter")

    @Test
    fun addBookmarkSavedLight() {
        captureRoboImage("src/test/screenshots/add_bookmark_saved_light.png") {
            TasselTheme(darkTheme = false) {
                Form(filled, PreviewUi.Row(ardia), saveError = taken)
            }
        }
    }

    @Test
    fun addBookmarkSavedWorstDark() {
        captureRoboImage("src/test/screenshots/add_bookmark_saved_worst_dark.png") {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, 2f)) {
                TasselTheme(darkTheme = true) {
                    Form(filled, PreviewUi.Row(ardia), saveError = taken)
                }
            }
        }
    }

    @Test
    fun addBookmarkMoveFailedLight() {
        captureRoboImage("src/test/screenshots/add_bookmark_move_failed_light.png") {
            TasselTheme(darkTheme = false) {
                Form(filled, PreviewUi.Row(ardia), saveError = taken.copy(moveFailed = true))
            }
        }
    }

    @Test
    fun editBookmarkTakenLight() {
        captureRoboImage("src/test/screenshots/edit_bookmark_taken_light.png") {
            TasselTheme(darkTheme = false) {
                Form(rust, saveError = SaveError.LinkTaken(Bookmark(rawUrl = rust.address), "Rust"))
            }
        }
    }

    @Test
    fun editBookmarkLight() {
        captureRoboImage("src/test/screenshots/edit_bookmark_light.png") {
            TasselTheme(darkTheme = false) { Form(rust) }
        }
    }
}
