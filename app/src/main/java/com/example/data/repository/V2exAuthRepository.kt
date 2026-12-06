package com.example.data.repository

import com.example.data.local.PreferencesRepository
import com.example.data.model.AuthResult
import com.example.data.model.SignInFormData
import com.example.data.model.UserSession
import com.example.data.network.NetworkClient
import com.example.data.network.PersistentCookieJar
import com.example.data.network.V2exHtmlParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request

class V2exAuthRepository(
    private val okHttpClient: OkHttpClient,
    private val cookieJar: PersistentCookieJar,
    private val preferencesRepository: PreferencesRepository
) {

    val sessionFlow: Flow<UserSession> = preferencesRepository.sessionFlow

    fun hasAuthCookie(): Boolean = cookieJar.hasAuthCookie()

    suspend fun fetchSignInForm(): Result<SignInFormData> = withContext(Dispatchers.IO) {
        runCatching {
            val request = Request.Builder()
                .url("${NetworkClient.V2EX_BASE_URL}signin")
                .get()
                .build()
            val html = okHttpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw IllegalStateException("无法打开登录页面 (${response.code})，请尝试使用网页登录")
                }
                response.body?.string().orEmpty()
            }

            if (html.contains("Just a moment", ignoreCase = true) || html.contains("cf-challenge", ignoreCase = true)) {
                throw IllegalStateException("检测到 Cloudflare 人机校验，请点击下方「使用网页登录」完成验证")
            }

            val parsed = V2exHtmlParser.parseSignInPage(html)
                ?: throw IllegalStateException("未能解析登录表单（可能触发安全验证），请使用网页登录")

            val captchaBytes = parsed.captchaImageUrl?.let { url ->
                runCatching {
                    val imgReq = Request.Builder()
                        .url(url)
                        .header("Referer", "${NetworkClient.V2EX_BASE_URL}signin")
                        .get()
                        .build()
                    okHttpClient.newCall(imgReq).execute().use { resp ->
                        if (resp.isSuccessful) resp.body?.bytes() else null
                    }
                }.getOrNull()
            }

            SignInFormData(
                usernameFieldKey = parsed.usernameFieldKey,
                passwordFieldKey = parsed.passwordFieldKey,
                captchaFieldKey = parsed.captchaFieldKey,
                once = parsed.once,
                captchaBytes = captchaBytes
            )
        }
    }

    suspend fun submitSignIn(
        formData: SignInFormData,
        username: String,
        password: String,
        captcha: String
    ): AuthResult = withContext(Dispatchers.IO) {
        try {
            val bodyBuilder = FormBody.Builder()
                .add(formData.usernameFieldKey, username.trim())
                .add(formData.passwordFieldKey, password)
                .add("once", formData.once)
                .add("next", formData.next)

            if (formData.captchaFieldKey.isNotBlank()) {
                bodyBuilder.add(formData.captchaFieldKey, captcha.trim())
            }

            val request = Request.Builder()
                .url("${NetworkClient.V2EX_BASE_URL}signin")
                .header("Referer", "${NetworkClient.V2EX_BASE_URL}signin")
                .header("Origin", "https://www.v2ex.com")
                .post(bodyBuilder.build())
                .build()

            val (finalUrl, html) = okHttpClient.newCall(request).execute().use { resp ->
                resp.request.url.toString() to resp.body?.string().orEmpty()
            }

            if (finalUrl.contains("/2fa") || html.contains("action=\"/2fa\"")) {
                val twoFactorOnce = V2exHtmlParser.parseTwoFactorOnce(html) ?: formData.once
                return@withContext AuthResult.TwoFactorRequired(
                    once = twoFactorOnce,
                    message = "您的账号已开启两步验证，请输入 6 位动态验证码"
                )
            }

            val session = V2exHtmlParser.parseUserSession(html)
            if (session != null && session.isLoggedIn) {
                preferencesRepository.saveUserSession(session)
                return@withContext AuthResult.Success(session)
            }

            val problem = V2exHtmlParser.parseProblemMessage(html)
                ?: "登录未成功，请检查用户名、密码或图形验证码"
            AuthResult.Failure(problem, needsCaptchaRefresh = true)
        } catch (e: Exception) {
            AuthResult.Failure(e.message ?: "网络请求异常，请稍后重试或改用网页登录")
        }
    }

    suspend fun submitTwoFactorCode(code: String, once: String): AuthResult = withContext(Dispatchers.IO) {
        try {
            val body = FormBody.Builder()
                .add("code", code.trim())
                .add("once", once)
                .build()

            val request = Request.Builder()
                .url("${NetworkClient.V2EX_BASE_URL}2fa")
                .header("Referer", "${NetworkClient.V2EX_BASE_URL}2fa")
                .header("Origin", "https://www.v2ex.com")
                .post(body)
                .build()

            val (finalUrl, html) = okHttpClient.newCall(request).execute().use { resp ->
                resp.request.url.toString() to resp.body?.string().orEmpty()
            }

            val parsedSession = V2exHtmlParser.parseUserSession(html)
            if (parsedSession != null && parsedSession.isLoggedIn) {
                preferencesRepository.saveUserSession(parsedSession)
                return@withContext AuthResult.Success(parsedSession)
            }

            if (!finalUrl.contains("/2fa") && !finalUrl.contains("/signin")) {
                val refreshed = refreshSession().getOrNull()
                if (refreshed != null && refreshed.isLoggedIn) {
                    return@withContext AuthResult.Success(refreshed)
                }
            }

            val problem = V2exHtmlParser.parseProblemMessage(html) ?: "两步验证码错误或已过期，请重试"
            AuthResult.Failure(problem, needsCaptchaRefresh = false)
        } catch (e: Exception) {
            AuthResult.Failure(e.message ?: "两步验证提交失败", needsCaptchaRefresh = false)
        }
    }

    suspend fun syncSessionFromWebView(): Result<UserSession> = withContext(Dispatchers.IO) {
        runCatching {
            cookieJar.importFromWebView("https://www.v2ex.com")
            val session = refreshSession().getOrThrow()
            if (!session.isLoggedIn) {
                throw IllegalStateException("尚未检测到有效登录状态，请在网页内完成登录与两步验证")
            }
            session
        }
    }

    suspend fun refreshSession(): Result<UserSession> = withContext(Dispatchers.IO) {
        runCatching {
            val request = Request.Builder()
                .url(NetworkClient.V2EX_BASE_URL)
                .get()
                .build()
            val html = okHttpClient.newCall(request).execute().use { resp ->
                resp.body?.string().orEmpty()
            }
            val session = V2exHtmlParser.parseUserSession(html)
            if (session != null && session.isLoggedIn) {
                preferencesRepository.saveUserSession(session)
                session
            } else {
                UserSession(isLoggedIn = false)
            }
        }
    }

    suspend fun logout() = withContext(Dispatchers.IO) {
        cookieJar.clearAll()
        preferencesRepository.clearUserSession()
    }
}
