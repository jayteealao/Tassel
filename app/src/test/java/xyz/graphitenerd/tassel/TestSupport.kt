package xyz.graphitenerd.tassel

import androidx.paging.LoadState
import androidx.paging.LoadStates

/** The load states of a list whose first page is [refresh] and that has no more pages. */
fun loadStates(refresh: LoadState) = LoadStates(
    refresh = refresh,
    prepend = LoadState.NotLoading(endOfPaginationReached = true),
    append = LoadState.NotLoading(endOfPaginationReached = true)
)

/** The load states of a list that has loaded every row. */
val allLoaded = loadStates(LoadState.NotLoading(endOfPaginationReached = true))
