package com.example.bleexplorer

import android.app.Application
import android.content.Context
import androidx.test.runner.AndroidJUnitRunner
import dagger.hilt.android.testing.HiltTestApplication

/**
 * Instrumentation runner that swaps the production application for [HiltTestApplication]
 * so instrumented tests can replace BLE bindings with fakes.
 */
class HiltTestRunner : AndroidJUnitRunner() {
    /**
     * Creates the Hilt test application instead of the production one.
     *
     * @return the instantiated [HiltTestApplication].
     */
    override fun newApplication(cl: ClassLoader?, className: String?, context: Context?): Application =
        super.newApplication(cl, HiltTestApplication::class.java.name, context)
}
