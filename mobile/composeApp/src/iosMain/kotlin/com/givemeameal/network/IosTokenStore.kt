@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)
package com.givemeameal.network

import kotlinx.cinterop.*
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import platform.CoreFoundation.*
import platform.Security.*

/** Device-only Keychain item; never synchronizes or enters app preferences/backups. */
class IosTokenStore : TokenStore {
    private fun <T> query(block: (CFMutableDictionaryRef) -> T): T {
        val dictionary = CFDictionaryCreateMutable(null, 0, null, null) ?: error("Keychain unavailable")
        val service = CFStringCreateWithCString(null, "com.givemeameal.pantry", kCFStringEncodingUTF8)!!
        val account = CFStringCreateWithCString(null, "session.v1", kCFStringEncodingUTF8)!!
        try {
            CFDictionarySetValue(dictionary, kSecClass, kSecClassGenericPassword)
            CFDictionarySetValue(dictionary, kSecAttrService, service)
            CFDictionarySetValue(dictionary, kSecAttrAccount, account)
            return block(dictionary)
        } finally { CFRelease(service); CFRelease(account); CFRelease(dictionary) }
    }
    override fun save(credentials: SessionCredentials) {
        credentials.session()
        val bytes = Json.encodeToString(credentials).encodeToByteArray()
        bytes.usePinned { pinned ->
            val data = CFDataCreate(null, pinned.addressOf(0).reinterpret(), bytes.size.toLong())!!
            try {
                query { dictionary ->
                    val attributes = CFDictionaryCreateMutable(null, 0, null, null)!!
                    try {
                        CFDictionarySetValue(attributes, kSecValueData, data)
                        val updated = SecItemUpdate(dictionary, attributes)
                        if (updated == errSecItemNotFound) {
                            CFDictionarySetValue(dictionary, kSecValueData, data)
                            CFDictionarySetValue(dictionary, kSecAttrAccessible, kSecAttrAccessibleWhenUnlockedThisDeviceOnly)
                            check(SecItemAdd(dictionary, null) == errSecSuccess)
                        } else check(updated == errSecSuccess)
                    } finally { CFRelease(attributes) }
                }
            } finally { CFRelease(data) }
        }
    }
    override fun load(): SessionCredentials? = query { dictionary ->
        CFDictionarySetValue(dictionary, kSecReturnData, kCFBooleanTrue)
        CFDictionarySetValue(dictionary, kSecMatchLimit, kSecMatchLimitOne)
        memScoped {
            val result = alloc<CFTypeRefVar>()
            val status = SecItemCopyMatching(dictionary, result.ptr)
            if (status == errSecItemNotFound || status == errSecInteractionNotAllowed) return@memScoped null
            check(status == errSecSuccess)
            val data = result.value ?: return@memScoped null
            try {
                val bytes = CFDataGetBytePtr(data.reinterpret())!!.reinterpret<ByteVar>()
                    .readBytes(CFDataGetLength(data.reinterpret()).toInt())
                try { Json.decodeFromString<SessionCredentials>(bytes.decodeToString()).also { it.session() } }
                catch (_: IllegalArgumentException) { clear(); null }
            } finally { CFRelease(data) }
        }
    }
    override fun clear() = query { dictionary ->
        val status = SecItemDelete(dictionary)
        check(status == errSecSuccess || status == errSecItemNotFound)
    }
}
