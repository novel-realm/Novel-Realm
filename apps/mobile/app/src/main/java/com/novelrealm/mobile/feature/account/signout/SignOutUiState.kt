package com.novelrealm.mobile.feature.account.signout

/**
 * Where a sign-out stands. While [flushing], the changes waiting go to the server, 5 s at most; then [asking] shows how
 * many still wait, [pending], before the member confirms; [done] once the sign-out runs, which tells the server first.
 * [alone] says that no other account keeps data on this phone, so that removing this one's takes the downloads too.
 */
data class SignOutUiState(
    val flushing: Boolean = false,
    val asking: Boolean = false,
    val removeData: Boolean = false,
    val pending: Long = 0,
    val alone: Boolean = true,
    val done: Boolean = false,
) {
    /** The app waits for the server, and the member for the app. */
    val waiting: Boolean get() = flushing || done
}
