package com.prernamittal.teleprompter.billing

import android.app.Activity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * While this is true every feature is free: no time limit, no watermark, 4K and 60 fps for all,
 * and the Pro screen, the crown button and the purchase rows are hidden. Google Play is never
 * contacted. Set it to false to bring the free and Pro split back; nothing else has to change.
 */
const val EVERYTHING_FREE = true

/** A [ProStatus] that treats every creator as Pro and has nothing to sell. */
class FreeProStatus : ProStatus {
    override val isPro: StateFlow<Boolean> = MutableStateFlow(true)
    override val price: StateFlow<String?> = MutableStateFlow(null)
    override val message: StateFlow<String?> = MutableStateFlow(null)

    override fun clearMessage() = Unit

    override fun refresh() = Unit

    override fun buy(activity: Activity) = Unit

    override suspend fun restore(): RestoreResult = RestoreResult.RESTORED
}
