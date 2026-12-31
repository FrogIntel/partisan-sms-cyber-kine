package com.moez.QKSMS.repository

/** What makes two messages the same one when a backup is restored: address, date, type and body. */
data class RestoreKey(val address: String, val date: Long, val type: Int, val body: String) {

    companion object {
        /** Spacing and punctuation in a phone number don't make it a different sender. */
        fun of(address: String?, date: Long, type: Int, body: String?) =
                RestoreKey(address.orEmpty().filterNot { it.isWhitespace() || it in "-()" }, date, type, body.orEmpty())
    }
}
