package com.example.bleexplorer.core.common

import javax.inject.Qualifier

/** Marks the [kotlinx.coroutines.CoroutineDispatcher] used for blocking or Binder-bound work. */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class IoDispatcher

/** Marks the [kotlinx.coroutines.CoroutineDispatcher] used for CPU-bound work such as parsing. */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class DefaultDispatcher

/**
 * Marks the application-wide [kotlinx.coroutines.CoroutineScope].
 *
 * BLE connections and scans are owned by this scope rather than by a ViewModel so that they
 * are not cancelled by configuration changes (rotation, folding, window resizing).
 */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class ApplicationScope
