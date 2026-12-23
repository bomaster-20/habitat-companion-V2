package com.habitat.companion.core.shizuku

import android.os.Binder
import android.os.Parcel
import kotlin.system.exitProcess

/**
 * Minimal official Shizuku `UserService` template using transaction code `16777114` for `destroy()`.
 * Never uses deprecated `Shizuku.newProcess()`.
 */
class ShizukuUserService : Binder() {

    override fun onTransact(code: Int, data: Parcel, reply: Parcel?, flags: Int): Boolean {
        if (code == DESTROY_TRANSACTION_CODE) {
            destroy()
            reply?.writeNoException()
            return true
        }
        return super.onTransact(code, data, reply, flags)
    }

    fun destroy() {
        exitProcess(0)
    }

    companion object {
        /** Mandatory Shizuku UserService destroy transaction code per official Shizuku-API docs. */
        const val DESTROY_TRANSACTION_CODE = 16777114
    }
}
