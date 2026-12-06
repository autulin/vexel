package com.example.data.network

import android.webkit.CookieManager
import com.example.data.local.PreferencesRepository
import com.example.data.model.StoredCookie
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import java.util.concurrent.ConcurrentHashMap

class PersistentCookieJar(
    private val preferencesRepository: PreferencesRepository
) : CookieJar {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val cookieStore = ConcurrentHashMap<String, Cookie>()

    @Volatile
    private var loaded = false

    private fun ensureLoaded() {
        if (loaded) return
        synchronized(this) {
            if (loaded) return
            val stored = runBlocking(Dispatchers.IO) { preferencesRepository.loadCookies() }
            val now = System.currentTimeMillis()
            stored.filter { it.expiresAt > now }.forEach { sc ->
                val builder = Cookie.Builder()
                    .name(sc.name)
                    .value(sc.value)
                    .path(sc.path)
                    .expiresAt(sc.expiresAt)
                if (sc.hostOnly) builder.hostOnlyDomain(sc.domain) else builder.domain(sc.domain)
                if (sc.secure) builder.secure()
                if (sc.httpOnly) builder.httpOnly()
                val cookie = runCatching { builder.build() }.getOrNull()
                if (cookie != null) {
                    cookieStore[cookieKey(cookie)] = cookie
                }
            }
            loaded = true
        }
    }

    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
        ensureLoaded()
        val now = System.currentTimeMillis()
        var changed = false
        cookies.forEach { cookie ->
            val key = cookieKey(cookie)
            if (cookie.expiresAt < now || cookie.value.isEmpty()) {
                if (cookieStore.remove(key) != null) changed = true
            } else {
                cookieStore[key] = cookie
                changed = true
            }
        }
        if (changed) {
            persistAsync()
        }
    }

    override fun loadForRequest(url: HttpUrl): List<Cookie> {
        ensureLoaded()
        val now = System.currentTimeMillis()
        val valid = mutableListOf<Cookie>()
        val expiredKeys = mutableListOf<String>()
        cookieStore.forEach { (key, cookie) ->
            if (cookie.expiresAt < now) {
                expiredKeys.add(key)
            } else if (cookie.matches(url)) {
                valid.add(cookie)
            }
        }
        if (expiredKeys.isNotEmpty()) {
            expiredKeys.forEach { cookieStore.remove(it) }
            persistAsync()
        }
        return valid
    }

    fun hasAuthCookie(): Boolean {
        ensureLoaded()
        val now = System.currentTimeMillis()
        return cookieStore.values.any { cookie ->
            cookie.name == "A2" && cookie.value.isNotBlank() && cookie.expiresAt > now
        }
    }

    fun importFromWebView(url: String = "https://www.v2ex.com") {
        ensureLoaded()
        val rawHeader = runCatching { CookieManager.getInstance().getCookie(url) }.getOrNull() ?: return
        if (rawHeader.isBlank()) return
        val oneYearFromNow = System.currentTimeMillis() + 365L * 24L * 3600L * 1000L
        rawHeader.split(";").map { it.trim() }.filter { it.contains("=") }.forEach { pair ->
            val idx = pair.indexOf('=')
            val name = pair.substring(0, idx).trim()
            val value = pair.substring(idx + 1).trim()
            if (name.isNotBlank() && value.isNotBlank()) {
                val cookie = Cookie.Builder()
                    .name(name)
                    .value(value)
                    .domain("v2ex.com")
                    .path("/")
                    .expiresAt(oneYearFromNow)
                    .secure()
                    .build()
                cookieStore[cookieKey(cookie)] = cookie
            }
        }
        persistAsync()
    }

    fun clearAll() {
        cookieStore.clear()
        loaded = true
        runCatching {
            CookieManager.getInstance().removeAllCookies(null)
            CookieManager.getInstance().flush()
        }
        scope.launch {
            preferencesRepository.saveCookies(emptyList())
        }
    }

    private fun persistAsync() {
        val snapshot = cookieStore.values.map { c ->
            StoredCookie(
                name = c.name,
                value = c.value,
                domain = c.domain,
                path = c.path,
                expiresAt = c.expiresAt,
                secure = c.secure,
                httpOnly = c.httpOnly,
                hostOnly = c.hostOnly
            )
        }
        scope.launch {
            preferencesRepository.saveCookies(snapshot)
        }
    }

    private fun cookieKey(cookie: Cookie): String = "${cookie.domain}|${cookie.path}|${cookie.name}"
}
