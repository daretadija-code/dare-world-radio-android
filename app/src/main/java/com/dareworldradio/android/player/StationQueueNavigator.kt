// Dare World Radio — Original software by Darko Tadić – Dare
// Copyright (C) 2026 Darko Tadić – Dare
// SPDX-License-Identifier: GPL-3.0-only
// Do not remove this copyright notice. See LICENSE, COPYRIGHT, and NOTICE.

package com.dareworldradio.android.player

import com.dareworldradio.android.domain.model.RadioStation
import java.util.LinkedHashMap

/**
 * Full-catalog, low-memory station queue navigator supporting both:
 * 1. In-memory playlists (Favorites, Favorite Category, Search, Recent, Custom) of unlimited size.
 * 2. Paged catalog sources (entire 63,000+ catalog, country, city, continent, Ex-YU, Diaspora, etc.)
 *    using a bounded LRU page cache so stepping Next/Previous crosses page 50 -> 51 -> 100 -> 1000 -> N
 *    seamlessly without ever wrapping early at 50 or loading tens of thousands of rows into RAM.
 *
 * Thread-safe via internal lock.
 */
class StationQueueNavigator(
    private val pageSize: Int = DEFAULT_PAGE_SIZE,
    private val maxCachedPages: Int = DEFAULT_MAX_CACHED_PAGES,
) {
    private sealed interface QueueSource {
        data class StaticList(val items: List<RadioStation>) : QueueSource
        data class PagedCatalog(
            val totalCount: Int,
            val fetcher: (offset: Int, limit: Int) -> List<RadioStation>,
        ) : QueueSource
    }

    private val lock = Any()
    private var source: QueueSource = QueueSource.StaticList(emptyList())
    private var currentIdx: Int = -1
    private var currentStationCache: RadioStation? = null

    private val pageCache = object : LinkedHashMap<Int, List<RadioStation>>(maxCachedPages + 2, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Int, List<RadioStation>>?): Boolean {
            return size > maxCachedPages
        }
    }

    fun size(): Int = synchronized(lock) {
        when (val s = source) {
            is QueueSource.StaticList -> s.items.size
            is QueueSource.PagedCatalog -> s.totalCount
        }
    }

    fun hasMultiple(): Boolean = size() > 1

    fun currentIndex(): Int = synchronized(lock) { currentIdx }

    fun currentStation(): RadioStation? = synchronized(lock) { currentStationCache }

    fun isPagedCatalog(): Boolean = synchronized(lock) { source is QueueSource.PagedCatalog }

    fun setStaticList(items: List<RadioStation>, activeStation: RadioStation? = null) {
        val dedupItems = StationAutoSkipCoordinator.deduplicateStations(items)
        synchronized(lock) {
            source = QueueSource.StaticList(dedupItems)
            pageCache.clear()
            if (dedupItems.isEmpty()) {
                currentIdx = -1
                currentStationCache = activeStation
            } else if (activeStation != null) {
                val found = dedupItems.indexOfFirst { it.stationUuid == activeStation.stationUuid }
                currentIdx = if (found >= 0) found else 0
                currentStationCache = if (found >= 0) dedupItems[found] else activeStation
            } else {
                val existingUuid = currentStationCache?.stationUuid
                val found = if (existingUuid != null) {
                    dedupItems.indexOfFirst { it.stationUuid == existingUuid }
                } else -1
                currentIdx = found
                if (found >= 0) currentStationCache = dedupItems[found]
            }
        }
    }

    fun setPagedCatalog(
        totalCount: Int,
        activeStation: RadioStation,
        activeIndex: Int,
        seedOffset: Int = 0,
        seedStations: List<RadioStation> = emptyList(),
        fetcher: (offset: Int, limit: Int) -> List<RadioStation>,
    ) {
        val safeTotal = totalCount.coerceAtLeast(seedStations.size).coerceAtLeast(1)
        val safeIndex = activeIndex.coerceIn(0, safeTotal - 1)
        synchronized(lock) {
            source = QueueSource.PagedCatalog(totalCount = safeTotal, fetcher = fetcher)
            pageCache.clear()
            if (seedStations.isNotEmpty()) {
                seedPageCacheLocked(seedOffset, seedStations)
            }
            currentIdx = safeIndex
            currentStationCache = activeStation
        }
    }

    fun updateActiveStationIfPresent(station: RadioStation) {
        synchronized(lock) {
            currentStationCache = station
            when (val s = source) {
                is QueueSource.StaticList -> {
                    val idx = s.items.indexOfFirst { it.stationUuid == station.stationUuid }
                    if (idx >= 0) currentIdx = idx
                }
                is QueueSource.PagedCatalog -> {
                    for ((pageIdx, rows) in pageCache) {
                        val local = rows.indexOfFirst { it.stationUuid == station.stationUuid }
                        if (local >= 0) {
                            currentIdx = pageIdx * pageSize + local
                            break
                        }
                    }
                }
            }
        }
    }

    fun findByUuid(uuid: String): RadioStation? = synchronized(lock) {
        if (currentStationCache?.stationUuid == uuid) return@synchronized currentStationCache
        when (val s = source) {
            is QueueSource.StaticList -> s.items.firstOrNull { it.stationUuid == uuid }
            is QueueSource.PagedCatalog -> {
                for (rows in pageCache.values) {
                    val hit = rows.firstOrNull { it.stationUuid == uuid }
                    if (hit != null) return@synchronized hit
                }
                null
            }
        }
    }

    fun peekNextIndex(currentStationUuid: String? = null): Int = synchronized(lock) {
        val total = size()
        if (total <= 0) return@synchronized -1
        val base = resolveBaseIndexLocked(currentStationUuid)
        if (base < 0 || base + 1 >= total) 0 else base + 1
    }

    fun peekPreviousIndex(currentStationUuid: String? = null): Int = synchronized(lock) {
        val total = size()
        if (total <= 0) return@synchronized -1
        val base = resolveBaseIndexLocked(currentStationUuid)
        if (base <= 0) total - 1 else base - 1
    }

    /**
     * Advances to the next station across the FULL active source (wrapping total-1 -> 0 only
     * at the true end of the complete list/catalog).
     */
    fun next(currentStationUuid: String? = null): RadioStation? {
        val targetIndex = peekNextIndex(currentStationUuid)
        if (targetIndex < 0) return null
        return loadAndSelectAtIndex(targetIndex)
    }

    /**
     * Steps to the previous station across the FULL active source (wrapping 0 -> total-1 only
     * at the true beginning of the complete list/catalog).
     */
    fun previous(currentStationUuid: String? = null): RadioStation? {
        val targetIndex = peekPreviousIndex(currentStationUuid)
        if (targetIndex < 0) return null
        return loadAndSelectAtIndex(targetIndex)
    }

    /**
     * Walks forward through the active queue (both StaticList and PagedCatalog) to find the next
     * station that has not already failed in the current auto-skip chain and has a non-blank URL.
     * Returns null when all candidate stations in the active queue are excluded (e.g. 1-station queue
     * or every favorite failed), allowing the caller to fall back to the main catalog cleanly.
     */
    fun nextUntried(
        isExcluded: (RadioStation) -> Boolean,
        currentStationUuid: String? = null,
        maxScan: Int = 60,
    ): RadioStation? {
        val total = size()
        if (total <= 0) return null
        val scanLimit = total.coerceAtMost(maxScan.coerceAtLeast(1))
        var probeUuid = currentStationUuid
        repeat(scanLimit) {
            val idx = peekNextIndex(probeUuid)
            if (idx < 0) return null
            val candidate = loadAndSelectAtIndex(idx) ?: return null
            if (candidate.effectiveStreamUrl.isNotBlank() && !isExcluded(candidate)) {
                return candidate
            }
            probeUuid = candidate.stationUuid
        }
        return null
    }

    /**
     * Non-blocking fast check: returns the next/previous station ONLY if it is already cached in memory.
     */
    fun tryStepCached(delta: Int, currentStationUuid: String? = null): RadioStation? = synchronized(lock) {
        val total = size()
        if (total <= 0) return@synchronized null
        val targetIndex = if (delta >= 0) {
            val base = resolveBaseIndexLocked(currentStationUuid)
            if (base < 0 || base + 1 >= total) 0 else base + 1
        } else {
            val base = resolveBaseIndexLocked(currentStationUuid)
            if (base <= 0) total - 1 else base - 1
        }
        val station = getFromCacheOnlyLocked(targetIndex) ?: return@synchronized null
        currentIdx = targetIndex
        currentStationCache = station
        station
    }

    /**
     * Proactively loads adjacent catalog pages on a background IO thread so sequential stepping
     * across boundaries (e.g., 49 -> 50 -> 51) is instantaneous.
     */
    fun prefetchAdjacentPages() {
        val snapshot = synchronized(lock) {
            val s = source as? QueueSource.PagedCatalog ?: return
            if (s.totalCount <= 0 || currentIdx < 0) return
            Triple(s, currentIdx, s.totalCount)
        }
        val (paged, idx, total) = snapshot
        val currentPage = idx / pageSize
        val posInPage = idx % pageSize
        val totalPages = ((total - 1) / pageSize) + 1

        val pagesToEnsure = mutableListOf<Int>()
        if (posInPage >= pageSize - PREFETCH_MARGIN) {
            pagesToEnsure.add((currentPage + 1) % totalPages)
        }
        if (posInPage < PREFETCH_MARGIN) {
            pagesToEnsure.add(if (currentPage <= 0) totalPages - 1 else currentPage - 1)
        }

        for (p in pagesToEnsure) {
            val alreadyCached = synchronized(lock) {
                source === paged && pageCache.containsKey(p)
            }
            if (!alreadyCached) {
                val offset = p * pageSize
                val fetched = runCatching { paged.fetcher(offset, pageSize) }.getOrNull() ?: continue
                if (fetched.isNotEmpty()) {
                    synchronized(lock) {
                        if (source === paged) {
                            pageCache[p] = fetched
                        }
                    }
                }
            }
        }
    }

    private fun loadAndSelectAtIndex(targetIndex: Int): RadioStation? {
        val pagedToFetch: Pair<QueueSource.PagedCatalog, Int>? = synchronized(lock) {
            val cached = getFromCacheOnlyLocked(targetIndex)
            if (cached != null) {
                currentIdx = targetIndex
                currentStationCache = cached
                return cached
            }
            val paged = source as? QueueSource.PagedCatalog ?: return null
            paged to (targetIndex / pageSize)
        }

        if (pagedToFetch == null) return null
        val (paged, pageIndex) = pagedToFetch
        val offset = pageIndex * pageSize
        val fetched = runCatching { paged.fetcher(offset, pageSize) }.getOrDefault(emptyList())

        return synchronized(lock) {
            if (source !== paged) return@synchronized null
            if (fetched.isNotEmpty()) {
                pageCache[pageIndex] = fetched
            }
            val localOffset = targetIndex - offset
            val hit = fetched.getOrNull(localOffset)
                ?: if (targetIndex > 0) {
                    // Safety fallback if catalog shrank slightly between queries: wrap cleanly to 0
                    val firstPage = pageCache[0] ?: runCatching { paged.fetcher(0, pageSize) }.getOrDefault(emptyList()).also {
                        if (it.isNotEmpty()) pageCache[0] = it
                    }
                    if (firstPage.isNotEmpty()) {
                        currentIdx = 0
                        currentStationCache = firstPage.first()
                        return@synchronized firstPage.first()
                    }
                    null
                } else null
            if (hit != null) {
                currentIdx = targetIndex
                currentStationCache = hit
            }
            hit
        }
    }

    private fun resolveBaseIndexLocked(currentStationUuid: String?): Int {
        val uuid = currentStationUuid ?: currentStationCache?.stationUuid
        return when (val s = source) {
            is QueueSource.StaticList -> {
                if (uuid != null) {
                    val idx = s.items.indexOfFirst { it.stationUuid == uuid }
                    if (idx >= 0) return idx
                }
                currentIdx
            }
            is QueueSource.PagedCatalog -> {
                if (currentIdx in 0 until s.totalCount) {
                    return currentIdx
                }
                if (uuid != null) {
                    for ((pageIdx, rows) in pageCache) {
                        val local = rows.indexOfFirst { it.stationUuid == uuid }
                        if (local >= 0) return pageIdx * pageSize + local
                    }
                }
                -1
            }
        }
    }

    private fun getFromCacheOnlyLocked(index: Int): RadioStation? {
        return when (val s = source) {
            is QueueSource.StaticList -> s.items.getOrNull(index)
            is QueueSource.PagedCatalog -> {
                if (index !in 0 until s.totalCount) return null
                val pageIdx = index / pageSize
                val localOffset = index % pageSize
                val page = pageCache[pageIdx] ?: return null
                page.getOrNull(localOffset)
            }
        }
    }

    private fun seedPageCacheLocked(seedOffset: Int, seedStations: List<RadioStation>) {
        // Store full page-aligned chunks from seedStations into pageCache
        if (seedOffset % pageSize != 0) return
        var pos = 0
        while (pos < seedStations.size) {
            val end = (pos + pageSize).coerceAtMost(seedStations.size)
            val chunk = seedStations.subList(pos, end).toList()
            val pageIdx = (seedOffset + pos) / pageSize
            val s = source as? QueueSource.PagedCatalog
            val isLastPage = s != null && (seedOffset + end) >= s.totalCount
            // Only cache complete pages (or the true final page) so partial 50-item UI seed never hides item #51!
            if (chunk.size == pageSize || isLastPage) {
                pageCache[pageIdx] = chunk
            }
            pos = end
        }
    }

    companion object {
        const val DEFAULT_PAGE_SIZE = 50
        const val DEFAULT_MAX_CACHED_PAGES = 10
        private const val PREFETCH_MARGIN = 15
    }
}
