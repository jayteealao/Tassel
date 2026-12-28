package xyz.graphitenerd.tassel

import com.google.android.gms.tasks.Task
import com.google.android.gms.tasks.TaskCompletionSource
import com.google.firebase.firestore.CollectionReference
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.FirebaseFirestoreException.Code
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.QuerySnapshot
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.Transaction
import com.google.firebase.firestore.util.CustomClassMapper
import java.util.Collections
import java.util.IdentityHashMap
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger
import org.mockito.ArgumentMatchers.any
import org.mockito.ArgumentMatchers.anyLong
import org.mockito.ArgumentMatchers.anyString
import org.mockito.Mockito.mock
import org.mockito.Mockito.`when`
import org.mockito.Mockito.withSettings

/**
 * An in-memory stand-in for the cloud store, under StorageServiceImpl: the app's own reading and
 * writing of documents runs, and nothing reaches Firebase. Several phones can share it. It holds the
 * account "uid-1", and [OTHER_ACCOUNT] apart from it.
 * It can be offline, slow, refuse a read or a write, fail to read a collection and drop half way, and
 * like Firestore it can run a transaction whose commit failed again, some time later.
 */
class FakeCloud {
    private val lock = Any()

    /** What runs in the background, here and on the phones of this cloud. */
    val work = BackgroundWork()

    private val stored = mapOf(
        "Bookmarks" to LinkedHashMap<String, Map<String, Any?>>(),
        "Folders" to LinkedHashMap(),
        "$OTHER_ACCOUNT/Bookmarks" to LinkedHashMap(),
        "$OTHER_ACCOUNT/Folders" to LinkedHashMap()
    )
    private val background = Executors.newCachedThreadPool {
        Thread(it, "cloud").apply {
            isDaemon =
                true
        }
    }

    /** The documents of the account now, by name. */
    val bookmarks: Map<String, Map<String, Any?>> get() = synchronized(lock) {
        stored.getValue("Bookmarks").toMap()
    }
    val folders: Map<String, Map<String, Any?>> get() = synchronized(lock) {
        stored.getValue("Folders").toMap()
    }

    /** The bookmarks and folders of [OTHER_ACCOUNT]. */
    val otherBookmarks: Map<String, Map<String, Any?>> get() = synchronized(lock) {
        stored.getValue("$OTHER_ACCOUNT/Bookmarks").toMap()
    }
    val otherFolders: Map<String, Map<String, Any?>> get() = synchronized(lock) {
        stored.getValue("$OTHER_ACCOUNT/Folders").toMap()
    }

    /** No connection: a read fails, and a write does not arrive. */
    @Volatile var offline = false

    /** The collection whose documents cannot be read. */
    @Volatile var unreadable: String? = null

    /** Why [unreadable] cannot be read. */
    @Volatile var unreadableCode = Code.INTERNAL

    /** The documents that the cloud refuses to read one by one, as each upload and delete does. */
    @Volatile var refusedReads: Set<String> = emptySet()

    /** Whether the cloud refuses to look for the documents of a link. */
    @Volatile var refusesLinkQueries = false

    /** The documents that the cloud refuses to write. */
    @Volatile var refused: Set<String> = emptySet()

    /** How many more writes arrive before the connection drops. */
    @Volatile var writesUntilDrop = Int.MAX_VALUE

    /** Whether the next write arrives, but the connection drops before its answer. */
    @Volatile var losesAnswer = false

    /** While set, a write that has begun waits for it before it arrives. */
    @Volatile var slow: CountDownLatch? = null

    private val failing = ConcurrentHashMap<String, CountDownLatch>()

    /**
     * The next commit that writes document [name] fails. Firestore tells nobody and waits, here for the
     * returned latch, before it runs that transaction again.
     */
    fun failsOnce(name: String) = CountDownLatch(1).also { failing[name] = it }

    /** The writes that have begun, the names of their documents, in order. */
    val begun: MutableList<String> = Collections.synchronizedList(mutableListOf())

    /** The fields by which the app looked for documents, in order, and how many it asked for. */
    val queries: MutableList<Pair<String, Long?>> = Collections.synchronizedList(mutableListOf())

    /** The threads on which the app read the documents of a download. */
    val readOn: MutableSet<Thread> = Collections.synchronizedSet(mutableSetOf())

    fun putBookmark(id: Long, vararg fields: Pair<String, Any?>) =
        put("Bookmarks", id, fields.toMap())

    fun putOtherBookmark(id: Long, vararg fields: Pair<String, Any?>) =
        put("$OTHER_ACCOUNT/Bookmarks", id, fields.toMap())

    fun putFolder(id: Long, name: String, parentId: Long?) =
        put("Folders", id, mapOf("id" to id, "name" to name, "parentId" to parentId))

    fun putOtherFolder(id: Long, name: String, parentId: Long?) = put(
        "$OTHER_ACCOUNT/Folders",
        id,
        mapOf("id" to id, "name" to name, "parentId" to parentId)
    )

    /** Another phone deletes a document. */
    fun remove(collection: String, id: Long) {
        synchronized(lock) { stored.getValue(collection).remove(id.toString()) }
    }

    private fun put(collection: String, id: Long, fields: Map<String, Any?>) {
        synchronized(lock) { stored.getValue(collection)[id.toString()] = plain(fields) }
    }

    /** The fields as Firestore stores them: by its own mapping, with every whole number a Long. */
    private fun plain(data: Any): Map<String, Any?> {
        @Suppress("UNCHECKED_CAST")
        val fields = CustomClassMapper.convertToPlainJavaTypes(data) as Map<String, Any?>
        return fields.mapValues { (_, value) -> if (value is Int) value.toLong() else value }
    }

    /** A new client of this cloud, as each phone has its own; it is refused while not [signedIn]. */
    fun client(signedIn: () -> Boolean): FirebaseFirestore {
        val firestore = stub<FirebaseFirestore>()
        val names = IdentityHashMap<DocumentReference, Pair<String, String>>()
        val root = stub<CollectionReference>()
        `when`(firestore.collection("UserData")).thenReturn(root)
        for ((account, prefix) in listOf("uid-1" to "", OTHER_ACCOUNT to "$OTHER_ACCOUNT/")) {
            val user = stub<DocumentReference>()
            `when`(root.document(account)).thenReturn(user)
            for (name in listOf("Bookmarks", "Folders")) {
                val collection = collection(prefix + name, names, signedIn)
                `when`(user.collection(name)).thenReturn(collection)
            }
        }
        `when`(firestore.runTransaction(any<Transaction.Function<Any?>>())).thenAnswer { call ->
            val function = call.getArgument<Transaction.Function<Any?>>(0)
            later { transaction(function, names, signedIn) }
        }
        return firestore
    }

    private fun collection(
        name: String,
        names: MutableMap<DocumentReference, Pair<String, String>>,
        signedIn: () -> Boolean
    ): CollectionReference {
        val collection = stub<CollectionReference>()
        `when`(collection.document(anyString())).thenAnswer { call ->
            val id = call.getArgument<String>(0)
            val ref = stub<DocumentReference>()
            synchronized(names) { names[ref] = name to id }
            `when`(ref.set(any())).thenAnswer { set ->
                val fields = plain(set.getArgument(0))
                // Without a connection the write stays in the memory of the client.
                if (offline) {
                    TaskCompletionSource<Void>().task
                } else {
                    later<Void?> {
                        begun += id
                        slow?.let(work::holdUntil)
                        check(signedIn)
                        write(name, id, fields)
                        null
                    }
                }
            }
            ref
        }
        `when`(
            collection.orderBy(anyString(), any(Query.Direction::class.java))
        ).thenAnswer { call ->
            val field = call.getArgument<String>(0)
            val down = call.getArgument<Query.Direction>(1) == Query.Direction.DESCENDING
            val query = stub<Query>()
            `when`(query.get(Source.SERVER)).thenAnswer {
                later {
                    check(signedIn)
                    read(name, field, down)
                }
            }
            query
        }
        `when`(collection.whereEqualTo(anyString(), any())).thenAnswer { call ->
            val field = call.getArgument<String>(0)
            val value = call.getArgument<Any?>(1)
            val query = stub<Query>()
            fun answers(query: Query, limit: Long?) {
                `when`(query.get(Source.SERVER)).thenAnswer {
                    later {
                        check(signedIn)
                        queries += field to limit
                        if (refusesLinkQueries) throw failure(Code.PERMISSION_DENIED)
                        read(name, field, down = false, limit = limit) { it == value }
                    }
                }
            }
            answers(query, limit = null)
            `when`(query.limit(anyLong())).thenAnswer { limited ->
                stub<Query>().also { answers(it, limited.getArgument<Long>(0)) }
            }
            query
        }
        return collection
    }

    private fun read(
        name: String,
        field: String,
        down: Boolean,
        limit: Long? = null,
        wanted: (Any?) -> Boolean = { true }
    ): QuerySnapshot {
        if (offline) throw failure(Code.UNAVAILABLE)
        if (unreadable == name) throw failure(unreadableCode)
        val order = compareBy<Map.Entry<String, Map<String, Any?>>> {
            it.value[field] as? Long
                ?: Long.MIN_VALUE
        }
        // Like Firestore, a query leaves out the documents without the field that it sorts by.
        val found = synchronized(lock) {
            stored.getValue(name).entries.filter { field in it.value && wanted(it.value[field]) }
                .sortedWith(if (down) order.reversed() else order)
                .take((limit ?: Long.MAX_VALUE).coerceAtMost(Int.MAX_VALUE.toLong()).toInt())
                .map { snapshot(it.key, it.value) }
        }
        val result = stub<QuerySnapshot>()
        `when`(result.documents).thenAnswer {
            readOn += Thread.currentThread()
            found
        }
        return result
    }

    private fun snapshot(id: String, fields: Map<String, Any?>?): DocumentSnapshot {
        val snapshot = stub<DocumentSnapshot>()
        `when`(snapshot.id).thenReturn(id)
        `when`(snapshot.data).thenReturn(fields)
        `when`(snapshot.exists()).thenReturn(fields != null)
        return snapshot
    }

    /** Runs [function] again when a document that it read has changed before its writes arrive. */
    private fun transaction(
        function: Transaction.Function<Any?>,
        names: Map<DocumentReference, Pair<String, String>>,
        signedIn: () -> Boolean
    ): Any? {
        while (true) {
            check(signedIn)
            if (offline) throw failure(Code.UNAVAILABLE)
            val read = mutableMapOf<Pair<String, String>, Map<String, Any?>?>()
            // What each document becomes; null deletes it.
            val writes = mutableMapOf<Pair<String, String>, Map<String, Any?>?>()
            fun key(ref: DocumentReference) = synchronized(names) { names.getValue(ref) }
            val transaction = stub<Transaction>()
            `when`(transaction.get(any())).thenAnswer { call ->
                val key = key(call.getArgument(0))
                if (key.second in refusedReads) throw failure(Code.PERMISSION_DENIED)
                val fields = synchronized(lock) { stored.getValue(key.first)[key.second] }
                read[key] = fields
                snapshot(key.second, fields)
            }
            `when`(transaction.set(any(), any())).thenAnswer { call ->
                writes[key(call.getArgument(0))] = plain(call.getArgument(1))
                transaction
            }
            `when`(transaction.delete(any())).thenAnswer { call ->
                writes[key(call.getArgument(0))] = null
                transaction
            }
            val result = function.apply(transaction)
            if (writes.isEmpty()) return result
            begun += writes.keys.map { it.second }
            val again = writes.keys.firstNotNullOfOrNull { failing.remove(it.second) }
            if (again != null) {
                work.holdUntil(again)
                continue
            }
            slow?.let(work::holdUntil)
            synchronized(lock) {
                if (read.all { (key, fields) ->
                        stored.getValue(key.first)[key.second] == fields
                    }
                ) {
                    writes.forEach { (key, fields) -> write(key.first, key.second, fields) }
                    answer()
                    return result
                }
            }
        }
    }

    /** Fails when the connection drops after the write; see [losesAnswer]. */
    private fun answer() {
        if (!losesAnswer) return
        losesAnswer = false
        offline = true
        throw failure(Code.UNAVAILABLE)
    }

    private fun check(signedIn: () -> Boolean) {
        if (!signedIn()) throw failure(Code.PERMISSION_DENIED)
    }

    private fun write(collection: String, id: String, fields: Map<String, Any?>?) =
        synchronized(lock) {
            if (writesUntilDrop <= 0) offline = true
            if (offline) throw failure(Code.UNAVAILABLE)
            if (id in refused) throw failure(Code.PERMISSION_DENIED)
            writesUntilDrop--
            val documents = stored.getValue(collection)
            if (fields == null) documents.remove(id) else documents[id] = fields
        }

    private val running = AtomicInteger()

    /** Whether a read or a write of the app is on its way. */
    val busy: Boolean get() = running.get() > 0

    private fun <T> later(act: () -> T): Task<T> {
        val source = TaskCompletionSource<T>()
        running.incrementAndGet()
        work.begin()
        background.execute {
            try {
                source.setResult(act())
            } catch (e: Exception) {
                source.setException(e)
            } finally {
                running.decrementAndGet()
                work.end()
            }
        }
        return source.task
    }

    /** Like a real failure, its message holds what must not reach the log. */
    private fun failure(code: Code) = FirebaseFirestoreException("$PRIVATE: UserData/uid-1", code)

    private inline fun <reified T : Any> stub(): T = mock(T::class.java, withSettings().stubOnly())

    companion object {
        const val PRIVATE = "private text"
        const val OTHER_ACCOUNT = "uid-2"
    }
}
