package xyz.graphitenerd.tassel

import android.content.Context
import android.os.Looper
import androidx.compose.runtime.snapshots.Snapshot
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.room3.Room
import androidx.sqlite.SQLiteDriver
import androidx.sqlite.driver.AndroidSQLiteDriver
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.job
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import org.robolectric.Shadows.shadowOf
import xyz.graphitenerd.tassel.data.AppDatabase
import xyz.graphitenerd.tassel.data.repository.BookmarkRepository
import xyz.graphitenerd.tassel.data.repository.CloudSync
import xyz.graphitenerd.tassel.data.repository.Deletions
import xyz.graphitenerd.tassel.data.repository.FolderMoves
import xyz.graphitenerd.tassel.data.repository.FolderRepository
import xyz.graphitenerd.tassel.model.Bookmark
import xyz.graphitenerd.tassel.model.BookmarkFolder
import xyz.graphitenerd.tassel.screens.AccountViewModel
import xyz.graphitenerd.tassel.screens.SignOutUiState
import xyz.graphitenerd.tassel.screens.folders.FolderEvent
import xyz.graphitenerd.tassel.screens.folders.FolderViewModel
import xyz.graphitenerd.tassel.screens.login.LoginPhase
import xyz.graphitenerd.tassel.screens.recents.BookmarkViewModel
import xyz.graphitenerd.tassel.service.CoilPictureCache
import xyz.graphitenerd.tassel.service.GoogleIdTokenResult
import xyz.graphitenerd.tassel.service.StorageServiceImpl
import xyz.graphitenerd.tassel.ui.DeleteNotice
import xyz.graphitenerd.tassel.ui.foldersheet.FolderSheetController
import xyz.graphitenerd.tassel.ui.foldersheet.MoveRecord

/** The app's data, account and sync on one phone, with [cloud] in place of Firebase. */
class Phone(
    private val cloud: FakeCloud,
    signedIn: Boolean = false,
    file: String? = null,
    driver: SQLiteDriver = AndroidSQLiteDriver()
) {
    private val context: Context = ApplicationProvider.getApplicationContext()
    val db: AppDatabase = (
        if (file == null) {
            Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
        } else {
            Room.databaseBuilder(
                context,
                AppDatabase::class.java,
                context.getDatabasePath(file).path
            )
        }
        ).setDriver(driver).setQueryCoroutineContext(cloud.work).build()
    private val scope = CoroutineScope(SupervisorJob() + cloud.work)
    val accounts = FakeAccountService(signedIn)
    private val tokens = FakeTokenSource()
    private val deletions = Deletions(db, accounts)
    private val sync =
        CloudSync(
            db,
            StorageServiceImpl(
                cloud.client {
                    accounts.hasUser()
                },
                accounts
            ),
            accounts,
            deletions,
            CoilPictureCache(context),
            scope
        )

    /** Each connection that came back, completed once the sync has been told of it. */
    private val connections = Channel<CompletableDeferred<Unit>>()
    val bookmarks = BookmarkRepository(db.bookmarkDao(), sync, deletions, scope)
    val folders = FolderRepository(db.folderDao(), sync)
    val account = AccountViewModel(accounts, tokens, bookmarks)
    private var permanent: Set<Job> = emptySet()

    init {
        runBlocking {
            if (db.folderDao().getFolders().isEmpty()) {
                db.folderDao().insertFolder(BookmarkFolder(id = 1, name = "home", parentId = null))
            }
        }
        // Not until the cloud is quiet: an app that was closed can still have something on its way.
        awaitThat { sendingIsDone() }
        sync.start(
            flow {
                for (told in connections) {
                    emit(Unit)
                    told.complete(Unit)
                }
            }
        )
        permanent = scope.coroutineContext.job.children.toSet()
    }

    /** Signs in as a person does, and waits for the answer of the sign-in and all that follows it. */
    fun signIn(): LoginPhase {
        beginSignIn()
        awaitThat { account.login.value.phase != LoginPhase.SigningIn }
        settle()
        return account.login.value.phase
    }

    fun beginSignIn() {
        tokens.results += GoogleIdTokenResult.Token("t")
        account.signIn(context)
    }

    /** Taps Sign out and waits for the end of it, or for the question. */
    fun signOut(): SignOutUiState? {
        account.signOut()
        return signOutStops()
    }

    /** Waits until the sign-out asks or has ended, and returns where it stands. */
    fun signOutStops(): SignOutUiState? {
        awaitThat { account.signOutState.value != SignOutUiState.Working }
        return account.signOutState.value.also { if (it !is SignOutUiState.Question) settle() }
    }

    /** Answers the question of a sign-out, and waits for what follows. */
    fun answer(lose: Boolean): SignOutUiState? {
        account.answer(lose)
        awaitThat { account.signOutState.value !is SignOutUiState.Question }
        return signOutStops()
    }

    /** Signs in as [uid], up to the question about the bookmarks of the account before. */
    fun signInAs(uid: String): SignOutUiState.Question {
        accounts.uid = uid
        beginSignIn()
        awaitThat { account.signOutState.value is SignOutUiState.Question }
        return account.signOutState.value as SignOutUiState.Question
    }

    /** The answer to that question, and how the sign-in ended. */
    fun answerSignIn(lose: Boolean): LoginPhase {
        account.answer(lose)
        awaitThat { account.login.value.phase != LoginPhase.SigningIn }
        settle()
        return account.login.value.phase
    }

    /** A sign-out gives up sending after [millis]. */
    fun sendsAtMost(millis: Long) {
        sync.sendLimit = millis
    }

    /** The next sending confirms a delete, however soon it comes. */
    fun confirmsAtOnce() {
        sync.confirmAfter = 0
    }

    /** Whether this phone sends nothing, although something can still be on its way in the cloud. */
    fun sendingIsDone() = scope.coroutineContext.job.children.all { it in permanent }

    /** The deletes that still have to reach the cloud, of any account. */
    fun waitingDeletes(): List<Long> = runBlocking {
        listOf("uid-1", FakeCloud.OTHER_ACCOUNT)
            .flatMap { db.waitingDeleteDao().getWaiting(it) }.map { it.id }.distinct()
    }

    /** The connection is there again. */
    fun connect() {
        cloud.offline = false
        started()
    }

    /** The app has started, and tried to send what waits; without a connection nothing arrives. */
    fun started() {
        val told = runBlocking {
            withTimeoutOrNull(20_000) {
                CompletableDeferred<Unit>().also { connections.send(it) }.await()
            }
        }
        checkNotNull(told) { "the start of the sync did not take a connection in 20 s" }
        settle()
    }

    /** Saves [bookmark] as the form does: a new one, made now, or an edit of the one with its id. */
    fun save(bookmark: Bookmark) {
        awaitLaterTime()
        val taken = runBlocking {
            val shown = bookmarks.getBookmarksById(listOf(bookmark.id)).firstOrNull()
            if (shown == null) {
                bookmarks.saveIfFree(
                    bookmark.copy(creationDate = System.currentTimeMillis()),
                    isNew = true
                )
            } else {
                bookmarks.edit(bookmark.id, shown) { bookmark }
            }
        }
        check(taken == null) { "the link is taken" }
        bookmarks.sendToCloud()
    }

    /** Puts [rows] on the phone just as they are, as an earlier version of the app left them. */
    fun put(vararg rows: Bookmark) = runBlocking {
        rows.forEach { db.bookmarkDao().addBookmark(it) }
    }

    fun edit(id: Long, change: (Bookmark) -> Bookmark) = save(change(bookmark(id)))

    fun folder(name: String, parentId: Long = 1): Long = runBlocking {
        folders.createFolder(name, parentId).id
    }

    fun moveFolder(id: Long, to: Long) = runBlocking {
        FolderMoves(bookmarks, folders).move(emptyList(), listOf(id), to)
    }

    fun open(bookmark: Bookmark) = bookmarks.incrementOpenCount(bookmark.rawUrl)

    fun all(): List<Bookmark> = runBlocking {
        bookmarks.getBookmarksById(bookmarks.getAllBookmarkIds())
    }

    fun bookmark(id: Long): Bookmark = all().single { it.id == id }

    fun byLink(link: String): Bookmark = all().single { it.rawUrl == link }

    fun allFolders(): List<BookmarkFolder> = runBlocking { folders.getFolders() }

    fun folderNamed(name: String): BookmarkFolder = allFolders().single { it.name == name }

    // Deletes, as the screens make them

    val recents by lazy {
        BookmarkViewModel(bookmarks, folders, SavedStateHandle(), cloud.work).also { screens += it }
    }
    val folderScreen by lazy {
        FolderViewModel(bookmarks, folders, cloud.work).also { screens += it }
    }
    private val screens = mutableListOf<ViewModel>()
    private var notice: DeleteNotice? = null

    /** Deletes the bookmarks [ids] in Recents, whose message with Undo shows from now on. */
    fun delete(vararg ids: Long) {
        run(recents) { recents.deleteBookmark(ids.toList()) }
        notice = shown()
    }

    /** The message that Recents shows, once it has got to the screen. */
    fun shown(): DeleteNotice? {
        val before = notice
        awaitThat {
            recents.recentScreenState.value.deleteNotice.let { it != null && it !== before }
        }
        return recents.recentScreenState.value.deleteNotice
    }

    /** Deletes [id] and lets the message pass, without waiting for what is on its way. */
    fun deleteAtOnce(id: Long) {
        recents.deleteBookmark(listOf(id))
        notice = shown()
        recents.deleteSnackbarDone(notice!!)
    }

    /** Deletes without a screen, and with no Undo left. It does not wait for the cloud. */
    fun deleteForGood(vararg ids: Long, folderIds: List<Long> = emptyList()) = runBlocking {
        bookmarks.deleteStands(bookmarks.delete(ids.toList(), folderIds))
    }

    fun undo() = run(recents) { recents.undoDelete(notice!!.deletion!!) }

    /** The time of the message is over. */
    fun messageCloses() = run(recents) { recents.deleteSnackbarDone(notice!!) }

    /** Deletes a selection in Folders. */
    fun deleteInFolders(folderIds: List<Long>, bookmarkIds: List<Long> = emptyList()) {
        selectInFolders(folderIds, bookmarkIds)
        run(folderScreen) { folderScreen.deleteSelectedItems() }
    }

    /** Moves the bookmarks [ids] in Recents to [target], a folder of Home, as its sheet does. */
    fun moveInRecents(ids: List<Long>, target: Long): MoveRecord {
        recents.openMoveSheet(ids)
        pick(recents.folderSheet, target)
        run(recents) { recents.confirmMove(ids) }
        awaitThat { recents.recentScreenState.value.lastMove != null }
        return recents.recentScreenState.value.lastMove!!
    }

    /** Moves the folder [id] in Folders to [target], a folder of Home, as its sheet does. */
    fun moveInFolders(id: Long, target: Long): MoveRecord {
        folderScreen.openMoveSheet(emptyList(), "Folders", setOf(id))
        pick(folderScreen.folderSheet, target)
        run(folderScreen) { folderScreen.confirmMove(emptyList(), listOf(id)) {} }
        return folderScreen.lastMove.value!!
    }

    private fun pick(sheet: FolderSheetController, target: Long) {
        awaitThat { sheet.state.value.rows.any { it.id == target } }
        sheet.pick(target)
    }

    fun selectInFolders(folderIds: List<Long>, bookmarkIds: List<Long>) {
        folderScreen.onEvent(FolderEvent.Select(folderIds, bookmarkIds))
        awaitThat {
            folderScreen.selection.value.let {
                it.folders == folderIds.toSet() && it.bookmarks == bookmarkIds.toSet()
            }
        }
    }

    fun undoInFolders() = run(folderScreen) {
        folderScreen.undoDelete(folderScreen.deleteNotice.value!!.deletion!!)
    }

    fun messageClosesInFolders() = run(folderScreen) {
        folderScreen.deleteSnackbarDone(folderScreen.deleteNotice.value!!)
    }

    /** Runs [action] of [screen] and waits until the work that it started is done. */
    fun run(screen: ViewModel, action: () -> Unit) {
        val jobs = screen.viewModelScope.coroutineContext.job
        val before = jobs.children.toSet()
        action()
        awaitThat { jobs.children.all { it in before } && sendingIsDone() }
    }

    /** Waits until this phone has nothing left to do. */
    fun settle() = awaitThat {
        !cloud.busy && sendingIsDone()
    }

    /**
     * Waits until [ready] holds, and still does when all work that could change it is done. [ready]
     * comes first: the app starts some work on a dispatcher of its own, which [FakeCloud.work] does
     * not count, so only after the end of that work is it certain that what follows it is counted.
     */
    fun awaitThat(ready: () -> Boolean) {
        val deadline = System.nanoTime() + 20_000_000_000L
        var held = false
        while (true) {
            val done = cloud.work.isDoneAfter {
                // Nothing else tells the screen states of a change when no screen is there.
                Snapshot.sendApplyNotifications()
                shadowOf(Looper.getMainLooper()).idle()
            }
            val holds = ready()
            if (done && held && holds) break
            held = holds
            check(System.nanoTime() < deadline) { "not ready in 20 s" }
            // With nothing under way, only the time can bring what is missing.
            when {
                !done -> cloud.work.awaitEnd(3)
                !holds -> Thread.sleep(3)
            }
        }
        cloud.work.awaitLaterTime()
    }

    /**
     * The app is closed: what runs stops, and only the database file stays. The work of the app ends
     * before its screens, as the end of a screen answers its open question with a no, and a closed
     * app does nothing with that answer.
     */
    fun close() {
        end(listOf(scope.coroutineContext.job))
        end((screens + account).map { it.viewModelScope.coroutineContext.job })
        db.close()
    }

    /** Cancels [jobs] and waits until what they run has ended; some of it ends on the main looper. */
    private fun end(jobs: List<Job>) {
        jobs.forEach { it.cancel() }
        val deadline = System.nanoTime() + 20_000_000_000L
        while (runBlocking { withTimeoutOrNull(3) { jobs.joinAll() } } == null) {
            check(System.nanoTime() < deadline) { "not closed in 20 s" }
            shadowOf(Looper.getMainLooper()).idle()
        }
    }
}
