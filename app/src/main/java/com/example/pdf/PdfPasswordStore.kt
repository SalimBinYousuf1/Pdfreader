package com.example.pdf

import java.util.concurrent.ConcurrentHashMap

/**
 * Holds session-only PDF passwords in memory. Never persisted to disk or logged.
 */
class PdfPasswordStore {
    private val passwords = ConcurrentHashMap<String, String>()

    fun put(uri: String, password: String) {
        passwords[uri] = password
    }

    fun get(uri: String): String? = passwords[uri]

    fun remove(uri: String) {
        passwords.remove(uri)
    }

    fun clearAll() {
        passwords.clear()
    }
}
