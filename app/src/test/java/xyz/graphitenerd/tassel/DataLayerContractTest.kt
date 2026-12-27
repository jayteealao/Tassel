package xyz.graphitenerd.tassel

import androidx.paging.PagingSource
import java.io.File
import java.lang.reflect.Method
import java.lang.reflect.Modifier
import kotlin.coroutines.Continuation
import kotlinx.coroutines.flow.Flow
import org.junit.Assert.assertTrue
import org.junit.Test
import xyz.graphitenerd.tassel.data.BookmarkDao
import xyz.graphitenerd.tassel.data.FolderDao
import xyz.graphitenerd.tassel.data.WaitingDeleteDao

/**
 * Keeps database work off the calling thread: app code never blocks a thread on a coroutine, and
 * every DAO function either suspends or returns something observed (a Flow or a PagingSource).
 */
class DataLayerContractTest {

    @Test
    fun noRunBlockingInAppCode() {
        // Local tests run with the module folder as the working directory.
        val sources = File("src/main/java")
        assertTrue("app sources not found at ${sources.absolutePath}", sources.isDirectory)

        val hits = sources.walkTopDown()
            .filter { it.isFile && it.extension in setOf("kt", "java") }
            .flatMap { file ->
                file.readLines().mapIndexedNotNull { index, line ->
                    if ("runBlocking" in line) "${file.path}:${index + 1}: ${line.trim()}" else null
                }
            }
            .toList()

        assertTrue("runBlocking in app code:\n" + hits.joinToString("\n"), hits.isEmpty())
    }

    @Test
    fun everyDaoFunctionIsSuspendOrObservable() {
        val offenders = listOf(
            BookmarkDao::class.java,
            FolderDao::class.java,
            WaitingDeleteDao::class.java
        ).flatMap { dao ->
            dao.declaredMethods
                .filterNot { it.isSynthetic || Modifier.isStatic(it.modifiers) }
                .filterNot { it.isSuspend() || it.isObservable() }
                .map { "${dao.simpleName}.${it.name} returns ${it.returnType.simpleName}" }
        }

        assertTrue(
            "DAO functions that block the calling thread:\n" + offenders.joinToString("\n"),
            offenders.isEmpty()
        )
    }

    private fun Method.isSuspend(): Boolean =
        parameterTypes.lastOrNull() == Continuation::class.java

    private fun Method.isObservable(): Boolean = Flow::class.java.isAssignableFrom(returnType) ||
        PagingSource::class.java.isAssignableFrom(returnType)
}
