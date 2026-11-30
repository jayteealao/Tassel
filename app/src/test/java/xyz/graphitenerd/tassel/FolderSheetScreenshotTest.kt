package xyz.graphitenerd.tassel

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import xyz.graphitenerd.tassel.ui.FolderSheetContent
import xyz.graphitenerd.tassel.ui.components.tasselColors
import xyz.graphitenerd.tassel.ui.foldersheet.FolderCrumb
import xyz.graphitenerd.tassel.ui.foldersheet.FolderRowUi
import xyz.graphitenerd.tassel.ui.foldersheet.FolderSheetCopy
import xyz.graphitenerd.tassel.ui.foldersheet.FolderSheetMode
import xyz.graphitenerd.tassel.ui.foldersheet.FolderSheetUiState
import xyz.graphitenerd.tassel.ui.theme.TasselTheme

/** The folder sheet moving three bookmarks, in both themes, against the recorded goldens. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [Build.VERSION_CODES.S], qualifiers = RobolectricDeviceQualifiers.MediumPhone)
class FolderSheetScreenshotTest {

    private val state = FolderSheetUiState(
        visible = true,
        mode = FolderSheetMode.Move(3, "Home"),
        folderId = 4,
        path = listOf(FolderCrumb(1, "Home"), FolderCrumb(4, "Programming")),
        rows = listOf(
            FolderRowUi(
                id = 7,
                label = "Kotlin",
                untitled = false,
                countLine = "Empty",
                hasSubfolders = false
            ),
            FolderRowUi(
                id = 8,
                label = "Rust",
                untitled = false,
                countLine = "2 bookmarks · 1 folder",
                hasSubfolders = true
            ),
            FolderRowUi(
                id = 9,
                label = FolderSheetCopy.UNTITLED,
                untitled = true,
                countLine = "Empty",
                hasSubfolders = false
            )
        ),
        pickedId = 8
    )

    /** The sheet's content on the sheet's own raised surface. */
    @Composable
    private fun Sheet() {
        Box(Modifier.background(tasselColors().surfaceRaised)) {
            FolderSheetContent(
                state = state,
                onClose = {},
                onBrowse = {},
                onPick = {},
                onStartCreate = {},
                onNameChange = {},
                onSubmitCreate = {},
                onCancelCreate = {},
                onConfirm = {},
                onRetry = {}
            )
        }
    }

    @Test
    fun moveSheetLight() {
        captureRoboImage("src/test/screenshots/folder_sheet_move_light.png") {
            TasselTheme(darkTheme = false) { Sheet() }
        }
    }

    @Test
    fun moveSheetDark() {
        captureRoboImage("src/test/screenshots/folder_sheet_move_dark.png") {
            TasselTheme(darkTheme = true) { Sheet() }
        }
    }
}
