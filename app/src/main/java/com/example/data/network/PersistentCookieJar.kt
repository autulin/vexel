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

    @Volatile
    private var webViewActiveInProcess = false

    fun markWebViewActive() {
        webViewActiveInProcess = true
    }

    private fun ensureLoaded() {
        if (loaded) return
        synchronized(this) {
            if (loaded) return
            val stored = runBlocking(Dispatchers.IO) { preferencesRepository.loadCookies() }
            val now = System.currentTimeMillis()
            var hadDuplicates = false
            stored.filter { it.expiresAt > now && it.value.isNotEmpty() }.forEach { sc ->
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
                    if (removeSiblingDomainDuplicates(cookie)) {
                        hadDuplicates = true
                    }
                    cookieStore[cookieKey(cookie)] = cookie
                }
            }
            loaded = true
            if (hadDuplicates) {
                persistAsync()
            }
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
                if (removeSiblingDomainDuplicates(cookie)) changed = true
            } else {
                removeSiblingDomainDuplicates(cookie)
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
        val matched = mutableListOf<Cookie>()
        val expiredKeys = mutableListOf<String>()
        cookieStore.forEach { (key, cookie) ->
            if (cookie.expiresAt < now) {
                expiredKeys.add(key)
            } else if (cookie.matches(url)) {
                matched.add(cookie)
            }
        }
        if (expiredKeys.isNotEmpty()) {
            expiredKeys.forEach { cookieStore.remove(it) }
            persistAsync()
        }
        // Deduplicate by cookie name so stale sibling-domain cookies (e.g. v2ex.com vs www.v2ex.com)
        // are never sent twice in the same Cookie header.
        val deduped = LinkedHashMap<String, Cookie>(matched.size)
        matched.forEach { cookie ->
            val existing = deduped[cookie.name]
            if (existing == null ||
                (cookie.hostOnly && !existing.hostOnly) ||
                (cookie.domain.length > existing.domain.length)
            ) {
                deduped[cookie.name] = cookie
            }
        }
        return deduped.values.toList()
    }

    fun hasAuthCookie(): Boolean {
        ensureLoaded()
        val now = System.currentTimeMillis()
        return cookieStore.values.any { cookie ->
            cookie.name == "A2" && cookie.value.isNotBlank() && cookie.expiresAt > now
        }
    }

    fun hasCloudflareClearance(): Boolean {
        ensureLoaded()
        val now = System.currentTimeMillis()
        return cookieStore.values.any { cookie ->
            cookie.name == "cf_clearance" && cookie.value.isNotBlank() && cookie.expiresAt > now
        }
    }

    fun importFromWebView(url: String = "https://www.v2ex.com", force: Boolean = false): Boolean {
        if (!force && !webViewActiveInProcess) return false
        ensureLoaded()
        val urlsToCheck = linkedSetOf(url, "https://www.v2ex.com", "https://v2ex.com")
        val parsedPairs = LinkedHashMap<String, String>()
        urlsToCheck.forEach { target ->
            val rawHeader = runCatching { CookieManager.getInstance().getCookie(target) }.getOrNull()
            if (!rawHeader.isNullOrBlank()) {
                rawHeader.split(";").map { it.trim() }.filter { it.contains("=") }.forEach { pair ->
                    val idx = pair.indexOf('=')
                    val name = pair.substring(0, idx).trim()
                    val value = pair.substring(idx + 1).trim()
                    if (name.isNotBlank() && value.isNotBlank()) {
                        // Avoid forcing mobile view cookie when importing into OkHttp.
                        if (name.equals("V2EX_VIEW", ignoreCase = true) && value.equals("mobile", ignoreCase = true)) {
                            return@forEach
                        }
                        parsedPairs[name] = value
                    }
                }
            }
        }
        if (parsedPairs.isEmpty()) return false

        val oneYearFromNow = System.currentTimeMillis() + 365L * 24L * 3600L * 1000L
        var changed = false
        parsedPairs.forEach { (name, value) ->
            val existingSameValue = cookieStore.values.any {
                it.name == name && it.value == value && it.domain.endsWith("v2ex.com")
            }
            val cookie = runCatching {
                Cookie.Builder()
                    .name(name)
                    .value(value)
                    .domain("v2ex.com")
                    .path("/")
                    .expiresAt(oneYearFromNow)
                    .secure()
                    .build()
            }.getOrNull() ?: return@forEach

            val removedDup = removeSiblingDomainDuplicates(cookie)
            val prev = cookieStore.put(cookieKey(cookie), cookie)
            if (!existingSameValue || removedDup || prev == null || prev.value != value) {
                changed = true
            }
        }
        if (changed) {
            persistAsync()
        }
        return changed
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

    private fun removeSiblingDomainDuplicates(cookie: Cookie): Boolean {
        if (!cookie.domain.endsWith("v2ex.com")) return false
        var removed = false
        val iterator = cookieStore.entries.iterator()
        while (iterator.hasNext()) {
            val entry = iterator.next()
            val existing = entry.value
            if (existing.name == cookie.name &&
                existing.path == cookie.path &&
                existing.domain.endsWith("v2ex.com") &&
                existing.domain != cookie.domain
            ) {
                iterator.remove()
                removed = true
            }
        }
        return removed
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
