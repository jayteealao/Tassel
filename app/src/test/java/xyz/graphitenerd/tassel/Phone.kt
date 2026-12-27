package xyz.graphitenerd.tassel

import android.content.Context
import android.os.Looper
import androidx.room3.Room
import androidx.sqlite.SQLiteDriver
import androidx.sqlite.driver.AndroidSQLiteDriver
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.job
import kotlinx.coroutines.runBlocking
import org.robolectric.Shadows.shadowOf
import xyz.graphitenerd.tassel.data.AppDatabase
import xyz.graphitenerd.tassel.data.repository.BookmarkRepository
import xyz.graphitenerd.tassel.data.repository.CloudSync
import xyz.graphitenerd.tassel.data.repository.FolderMoves
import xyz.graphitenerd.tassel.data.repository.FolderRepository
import xyz.graphitenerd.tassel.model.Bookmark
import xyz.graphitenerd.tassel.model.BookmarkFolder
import xyz.graphitenerd.tassel.screens.AccountViewModel
import xyz.graphitenerd.tassel.screens.login.LoginPhase
import xyz.graphitenerd.tassel.service.GoogleIdTokenResult
import xyz.graphitenerd.tassel.service.StorageServiceImpl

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
        ).setDriver(driver).build()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    val accounts = FakeAccountService(signedIn)
    private val tokens = FakeTokenSource()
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
            scope
        )

    /** Each connection that came back, completed once the sync has been told of it. */
    private val connections = Channel<CompletableDeferred<Unit>>()
    val bookmarks = BookmarkRepository(db.bookmarkDao(), sync, scope)
    val folders = FolderRepository(db.folderDao(), sync)
    val account = AccountViewModel(accounts, tokens, bookmarks)
    private var permanent: Set<Job> = emptySet()

    init {
        runBlocking {
            if (db.folderDao().getFolders().isEmpty()) {
                folders.insertFolder(BookmarkFolder(id = 1, name = "home", parentId = null))
            }
        }
        settle()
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

    /** The connection is there again. */
    fun connect() {
        cloud.offline = false
        runBlocking { CompletableDeferred<Unit>().also { connections.send(it) }.await() }
        settle()
    }

    /** Saves [bookmark] as the form does. */
    fun save(bookmark: Bookmark) {
        Thread.sleep(2) // a later change has a later time
        runBlocking { bookmarks.saveBookmark(bookmark) }
        bookmarks.sendToCloud()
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

    /** Waits until this phone has nothing left to do. */
    fun settle() = awaitThat {
        !cloud.busy && scope.coroutineContext.job.children.all { it in permanent }
    }

    fun awaitThat(ready: () -> Boolean) {
        val deadline = System.nanoTime() + 20_000_000_000L
        var held = 0
        while (held < 3) {
            shadowOf(Looper.getMainLooper()).idle()
            held = if (ready()) held + 1 else 0
            check(System.nanoTime() < deadline) { "not ready in 20 s" }
            Thread.sleep(3)
        }
    }

    /** The app is closed: what runs stops, and only the database file stays. */
    fun close() {
        scope.cancel()
        db.close()
    }
}
