package xyz.graphitenerd.tassel

import androidx.sqlite.SQLiteConnection
import androidx.sqlite.SQLiteDriver
import androidx.sqlite.SQLiteException
import androidx.sqlite.SQLiteStatement
import androidx.sqlite.driver.AndroidSQLiteDriver
import java.util.Collections

/** Android's SQLite, with a list of every statement that ran since the last [clear]. */
class CountingDriver(private val driver: SQLiteDriver = AndroidSQLiteDriver()) :
    SQLiteDriver by driver {
    private val ran: MutableList<String> = Collections.synchronizedList(mutableListOf())

    /** While set, a statement that begins with it fails, as on a full disk. */
    @Volatile var failOn: String? = null

    /** Runs once, right after the first statement that begins with its first part has been read. */
    @Volatile var afterRead: Pair<String, () -> Unit>? = null

    fun clear() = ran.clear()

    /** How many statements that begin with one of [words] ran. */
    fun count(vararg words: String): Int = synchronized(ran) {
        ran.count { sql -> words.any { sql.trimStart().startsWith(it, ignoreCase = true) } }
    }

    override fun open(fileName: String): SQLiteConnection {
        val connection = driver.open(fileName)
        return object : SQLiteConnection by connection {
            override fun prepare(sql: String): SQLiteStatement {
                val statement = connection.prepare(sql)
                return object : SQLiteStatement by statement {
                    private var begun = false

                    override fun step(): Boolean {
                        if (failOn?.let { sql.trimStart().startsWith(it, true) } == true) {
                            throw SQLiteException("the disk is full")
                        }
                        if (!begun) ran += sql
                        begun = true
                        val row = statement.step()
                        afterRead?.takeIf { sql.trimStart().startsWith(it.first, true) }?.let {
                            afterRead = null
                            it.second()
                        }
                        return row
                    }

                    override fun reset() {
                        begun = false
                        statement.reset()
                    }
                }
            }
        }
    }
}
