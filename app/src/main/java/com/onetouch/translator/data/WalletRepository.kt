package com.onetouch.translator.data

import com.onetouch.translator.cash.PaymentGoal
import com.onetouch.translator.cash.PaymentRecommendation
import com.onetouch.translator.cash.VndDenomination
import com.onetouch.translator.cash.VndWallet
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * Persists the user's VND banknote counts and preferred payment goal via [KeyValueStorage],
 * with single-step undo for applied payments and accidental wallet clears.
 */
class WalletRepository(
    private val storage: KeyValueStorage
) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private var undoSnapshot: VndWallet? = null

    private val _wallet = MutableStateFlow(loadWallet())
    val wallet: StateFlow<VndWallet> = _wallet.asStateFlow()

    private val _selectedGoal = MutableStateFlow(loadGoal())
    val selectedGoal: StateFlow<PaymentGoal> = _selectedGoal.asStateFlow()

    private val _canUndo = MutableStateFlow(false)
    val canUndo: StateFlow<Boolean> = _canUndo.asStateFlow()

    fun setBillCount(denom: VndDenomination, count: Int) {
        val next = _wallet.value.withCount(denom, count)
        persistWallet(next)
    }

    fun adjustBillCount(denom: VndDenomination, delta: Int) {
        val next = _wallet.value.adjustCount(denom, delta)
        persistWallet(next)
    }

    fun setSelectedGoal(goal: PaymentGoal) {
        storage.putString(KEY_SELECTED_GOAL, goal.name)
        _selectedGoal.value = goal
    }

    fun applyPayment(recommendation: PaymentRecommendation) {
        undoSnapshot = _wallet.value
        _canUndo.value = true
        persistWallet(recommendation.remainingWallet)
    }

    fun undoLastPayment(): Boolean {
        val snapshot = undoSnapshot ?: return false
        undoSnapshot = null
        _canUndo.value = false
        persistWallet(snapshot)
        return true
    }

    fun clearWallet() {
        val current = _wallet.value
        if (!current.isEmpty) {
            undoSnapshot = current
            _canUndo.value = true
        }
        persistWallet(VndWallet.EMPTY)
    }

    private fun loadWallet(): VndWallet {
        val raw = storage.getString(KEY_WALLET_COUNTS_JSON, null)
        if (raw.isNullOrBlank()) return VndWallet.EMPTY

        return try {
            val decoded = json.decodeFromString<Map<String, Int>>(raw)
            val counts = linkedMapOf<VndDenomination, Int>()
            decoded.forEach { (name, count) ->
                val denom = VndDenomination.entries.firstOrNull { it.name == name } ?: return@forEach
                counts[denom] = count.coerceIn(0, VndWallet.MAX_STORAGE_BILLS_PER_DENOMINATION)
            }
            VndWallet(counts)
        } catch (_: Exception) {
            VndWallet.EMPTY
        }
    }

    private fun loadGoal(): PaymentGoal {
        return PaymentGoal.fromNameOrDefault(storage.getString(KEY_SELECTED_GOAL, PaymentGoal.CLEANEST.name))
    }

    private fun persistWallet(wallet: VndWallet) {
        val serializedMap = linkedMapOf<String, Int>()
        VndDenomination.DESCENDING.forEach { denom ->
            val count = wallet.countOf(denom)
            if (count > 0) {
                serializedMap[denom.name] = count
            }
        }
        if (serializedMap.isEmpty()) {
            storage.remove(KEY_WALLET_COUNTS_JSON)
        } else {
            storage.putString(KEY_WALLET_COUNTS_JSON, json.encodeToString(serializedMap))
        }
        _wallet.value = wallet
    }

    companion object {
        const val PREFS_NAME = "translator_wallet"
        private const val KEY_WALLET_COUNTS_JSON = "wallet_counts_json"
        private const val KEY_SELECTED_GOAL = "wallet_selected_goal"
    }
}
