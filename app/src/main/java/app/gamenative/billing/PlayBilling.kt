package app.gamenative.billing

import android.app.Activity
import android.app.Application
import android.content.Context
import androidx.compose.runtime.mutableStateOf

/**
 * Morpheus has no payments. Upstream sold plans through RevenueCat here; this stand-in keeps
 * the old call sites compiling while reporting that billing is off and nothing can be bought.
 * Delete it once the plan and upgrade screens are removed.
 */
object PlayBilling {
    data class Plan(val tier: String, val price: String)

    sealed class PurchaseOutcome {
        data object Success : PurchaseOutcome()
        data object Cancelled : PurchaseOutcome()
        data class Failed(val message: String) : PurchaseOutcome()
    }

    val hasActivePlan = mutableStateOf(false)
    val cachedPlans = mutableStateOf<List<Plan>>(emptyList())

    @Suppress("UNUSED_PARAMETER")
    fun isPlayInstall(context: Context): Boolean = false

    fun isPlayInstall(): Boolean = false

    @Suppress("UNUSED_PARAMETER")
    fun enabled(context: Context): Boolean = false

    @Suppress("UNUSED_PARAMETER")
    fun init(app: Application) = Unit

    suspend fun refresh() = Unit

    suspend fun plans(): List<Plan> = emptyList()

    @Suppress("UNUSED_PARAMETER")
    suspend fun purchase(activity: Activity, plan: Plan): PurchaseOutcome =
        PurchaseOutcome.Failed("Morpheus has no paid plans")

    @Suppress("UNUSED_PARAMETER")
    suspend fun linkAccount(accountId: String) = Unit

    suspend fun unlinkAccount() = Unit
}
