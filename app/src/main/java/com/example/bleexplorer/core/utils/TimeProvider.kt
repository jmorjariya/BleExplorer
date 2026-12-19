package com.example.bleexplorer.core.utils

import javax.inject.Inject
import javax.inject.Singleton

/**
 * Source of wall-clock time, injectable so scan throttling, device staleness and timestamps
 * can be tested deterministically.
 */
interface TimeProvider {
    /**
     * Returns the current time.
     *
     * @return milliseconds since the Unix epoch.
     */
    fun nowMillis(): Long
}

/** [TimeProvider] backed by [System.currentTimeMillis]. */
@Singleton
class SystemTimeProvider @Inject constructor() : TimeProvider {
    /** Returns [System.currentTimeMillis]. */
    override fun nowMillis(): Long = System.currentTimeMillis()
}
