package xyz.graphitenerd.tassel

import androidx.lifecycle.ViewModel
import java.lang.reflect.Modifier
import java.lang.reflect.ParameterizedType
import java.lang.reflect.Type
import java.lang.reflect.WildcardType
import org.junit.Assert.assertTrue
import org.junit.Test
import xyz.graphitenerd.tassel.screens.collections.SmartCollectionUiState
import xyz.graphitenerd.tassel.screens.create.AddBookmarkUiState
import xyz.graphitenerd.tassel.screens.create.BookmarkFormState
import xyz.graphitenerd.tassel.screens.folders.FolderListUi
import xyz.graphitenerd.tassel.screens.folders.FolderSelection
import xyz.graphitenerd.tassel.screens.login.LoginUiState
import xyz.graphitenerd.tassel.screens.recents.RecentScreenState
import xyz.graphitenerd.tassel.screens.recents.SearchScreenState
import xyz.graphitenerd.tassel.screens.settings.SettingsUiState
import xyz.graphitenerd.tassel.screens.share.ShareUiState
import xyz.graphitenerd.tassel.ui.foldersheet.FolderSheetUiState
import xyz.graphitenerd.tassel.ui.foldersheet.MoveRecord
import xyz.graphitenerd.tassel.ui.foldersheet.UndoFallback

/**
 * The state screens read is data only: no field holds a callback or a ViewModel, so it can be
 * saved, compared and previewed. Callbacks reach screens as separate parameters.
 */
class UiStateContractTest {

    private val screenStates = listOf(
        RecentScreenState::class.java,
        SearchScreenState::class.java,
        FolderSelection::class.java,
        SmartCollectionUiState::class.java,
        BookmarkFormState::class.java,
        AddBookmarkUiState::class.java,
        FolderSheetUiState::class.java,
        SettingsUiState::class.java,
        FolderListUi::class.java,
        MoveRecord::class.java,
        UndoFallback::class.java,
        ShareUiState::class.java,
        LoginUiState::class.java
    )

    @Test
    fun screen_state_holds_no_callbacks_or_view_models() {
        val offenders = mutableListOf<String>()
        val seen = mutableSetOf<Class<*>>()
        screenStates.forEach { check(it, it.simpleName, seen, offenders) }
        assertTrue("Fields that are callbacks or ViewModels: $offenders", offenders.isEmpty())
        // The walk reached the nested types too, not only the listed ones.
        assertTrue(seen.size > screenStates.size)
    }

    private fun check(
        type: Class<*>,
        path: String,
        seen: MutableSet<Class<*>>,
        offenders: MutableList<String>
    ) {
        if (!type.name.startsWith("xyz.graphitenerd.tassel") || !seen.add(type)) return
        type.declaredFields
            .filter { !Modifier.isStatic(it.modifiers) && !it.isSynthetic }
            .forEach { field ->
                val where = "$path.${field.name}"
                rawTypes(field.genericType).forEach { raw ->
                    if (isCallback(raw) ||
                        ViewModel::class.java.isAssignableFrom(raw)
                    ) {
                        offenders += where
                    }
                    check(raw, where, seen, offenders)
                }
            }
        // Subtypes of a sealed state, such as each mode of the folder sheet.
        type.declaredClasses.forEach { check(it, "$path.${it.simpleName}", seen, offenders) }
    }

    private fun isCallback(type: Class<*>): Boolean =
        kotlin.Function::class.java.isAssignableFrom(type) ||
            type.name.startsWith("java.util.function.") ||
            type == Runnable::class.java

    private fun rawTypes(type: Type): List<Class<*>> = when (type) {
        is Class<*> -> listOf(type)

        is ParameterizedType -> rawTypes(type.rawType) +
            type.actualTypeArguments.flatMap { rawTypes(it) }

        is WildcardType -> type.upperBounds.flatMap { rawTypes(it) }

        else -> emptyList()
    }
}
