package com.kursbul.app.ui

import com.kursbul.core.api.EquipmentPage
import com.kursbul.core.model.Page
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** The next rows of a list that grows while the person scrolls. */
enum class MoreState { IDLE, LOADING, FAILED }

/**
 * The first [count] pages joined, for reading a grown list again without losing rows. Stops at the end when the list got shorter.
 * [Page.page] of the answer is the last page read (from 0); a row that moved to the next page meanwhile is kept once.
 */
suspend fun <T> readPages(count: Int, key: (T) -> Any, read: suspend (Int) -> Page<T>): Page<T> {
    var last = read(0)
    var items = last.items
    var n = 1
    while (n < count && n < last.totalPages) {
        last = read(n)
        items = items.withMore(last.items, key)
        n++
    }
    return last.copy(items = items, page = n - 1)
}

/** These rows and the next ones; a row that is already here is not repeated. */
fun <T> List<T>.withMore(next: List<T>, key: (T) -> Any): List<T> = (this + next).distinctBy(key)

/** Reads the next rows; [failed] leaves the shown rows as they are. */
fun <T> CoroutineScope.readMore(read: suspend () -> T, failed: () -> Unit, got: (T) -> Unit): Job = launch {
    val next = try {
        read()
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        return@launch failed()
    }
    got(next)
}

/** The equipment lists answer with their own page type. */
fun <T> EquipmentPage<T>.asPage(): Page<T> = Page(items = items, page = page, size = size, totalElements = totalElements, totalPages = pages)
