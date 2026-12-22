@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)
package com.givemeameal.network

import kotlinx.cinterop.*
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import platform.CoreFoundation.*
import platform.Security.*

/** Device-only Keychain item; never synchronizes or enters app preferences/backups. */
internal class DeviceKeychainItem(private val accountName: String) {
    private fun <T> query(block: (CFMutableDictionaryRef) -> T): T {
        val dictionary = CFDictionaryCreateMutable(null, 0, null, null) ?: error("Keychain unavailable")
        val service = CFStringCreateWithCString(null, "com.givemeameal.pantry", kCFStringEncodingUTF8)!!
        val account = CFStringCreateWithCString(null, accountName, kCFStringEncodingUTF8)!!
        try {
            CFDictionarySetValue(dictionary, kSecClass, kSecClassGenericPassword)
            CFDictionarySetValue(dictionary, kSecAttrService, service)
            CFDictionarySetValue(dictionary, kSecAttrAccount, account)
            return block(dictionary)
        } finally { CFRelease(service); CFRelease(account); CFRelease(dictionary) }
    }
    fun save(value: String) {
        val bytes = value.encodeToByteArray()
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
    fun load(allowLocked: Boolean = false): String? = query { dictionary ->
        CFDictionarySetValue(dictionary, kSecReturnData, kCFBooleanTrue)
        CFDictionarySetValue(dictionary, kSecMatchLimit, kSecMatchLimitOne)
        memScoped {
            val result = alloc<CFTypeRefVar>()
            val status = SecItemCopyMatching(dictionary, result.ptr)
            if (status == errSecItemNotFound || (allowLocked && status == errSecInteractionNotAllowed)) return@memScoped null
            check(status == errSecSuccess)
            val data = result.value ?: return@memScoped null
            try {
                val bytes = CFDataGetBytePtr(data.reinterpret())!!.reinterpret<ByteVar>()
                    .readBytes(CFDataGetLength(data.reinterpret()).toInt())
                bytes.decodeToString()
            } finally { CFRelease(data) }
        }
    }
    fun clear() = query { dictionary ->
        val status = SecItemDelete(dictionary)
        check(status == errSecSuccess || status == errSecItemNotFound)
    }
}

class IosTokenStore : TokenStore {
    private val item = DeviceKeychainItem("session.v1")

    override fun save(credentials: SessionCredentials) {
        credentials.session()
        item.save(Json.encodeToString(credentials))
    }

    override fun load(): SessionCredentials? = item.load(allowLocked = true)?.let {
        try { Json.decodeFromString<SessionCredentials>(it).also { credentials -> credentials.session() } }
        catch (_: IllegalArgumentException) { clear(); null }
    }

    override fun clear() = item.clear()
}
