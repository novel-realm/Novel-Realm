package com.novelrealm.mobile.core.data.quotecreation

import com.novelrealm.mobile.core.data.session.AccountKey
import kotlinx.coroutines.flow.StateFlow

/** A write can outlive its chapter. The owner is the account at opening, including for a deferred deletion. */
class QuoteOwner(private val accounts: StateFlow<AccountKey?>? = null) {
    private val owner = accounts?.value

    fun current(): Boolean = owner == accounts?.value
}
