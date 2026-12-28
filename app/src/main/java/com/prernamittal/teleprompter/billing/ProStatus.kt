package com.prernamittal.teleprompter.billing

import android.app.Activity
import kotlinx.coroutines.flow.StateFlow

/** Result of asking Google Play to restore an earlier purchase. */
enum class RestoreResult { RESTORED, NOTHING_TO_RESTORE, STORE_UNAVAILABLE }

/**
 * Whether the creator has Pro, and how to buy it. The app only talks to this interface, so it
 * builds and runs without a Play Console product, and tests can swap in a fake.
 */
interface ProStatus {
    val isPro: StateFlow<Boolean>

    /** Price as Google Play formats it ("₹499.00"), or null while it is not known. */
    val price: StateFlow<String?>

    /** A short message for the user after a purchase attempt; null when there is none. */
    val message: StateFlow<String?>

    fun clearMessage()

    /** Loads the price and checks earlier purchases. Safe to call often. */
    fun refresh()

    /** Opens Google Play's purchase sheet. The result arrives through [isPro] or [message]. */
    fun buy(activity: Activity)

    suspend fun restore(): RestoreResult
}
