package xyz.graphitenerd.tassel

import androidx.sqlite.SQLiteConnection
import androidx.sqlite.SQLiteDriver
import androidx.sqlite.SQLiteStatement
import androidx.sqlite.driver.AndroidSQLiteDriver
import java.util.Collections

/** Android's SQLite, with a list of every statement that ran since the last [clear]. */
class CountingDriver(private val driver: SQLiteDriver = AndroidSQLiteDriver()) :
    SQLiteDriver by driver {
    private val ran: MutableList<String> = Collections.synchronizedList(mutableListOf())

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
                        if (!begun) ran += sql
                        begun = true
                        return statement.step()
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
