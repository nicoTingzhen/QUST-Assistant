package com.qust.helper.model.account

import com.qust.helper.data.Keys
import com.qust.helper.data.api.QustApi
import com.qust.helper.utils.CasAuthUtils
import com.qust.helper.utils.CodeUtils
import com.qust.helper.utils.VpnEncodeUtils
import okhttp3.FormBody
import okhttp3.HttpUrl
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import java.net.HttpURLConnection

class IPassAccount private constructor() : Account(
	QustApi.VPN_HOST,
	Keys.IPASS_ACCOUNT,
	Keys.IPASS_PASSWORD,
	"https",
	"ipassCookie",
){

	companion object {
		fun getInstance(): IPassAccount {
			return Instance.INSTANCE
		}
	}

	private object Instance{
		val INSTANCE = IPassAccount()
	}

	override suspend fun absCheckLogin(): Boolean {
		getNoRedirect("").use { resp ->
			val code: Int = resp.code
			return if(code == HttpURLConnection.HTTP_MOVED_PERM || code == HttpURLConnection.HTTP_MOVED_TEMP || code == HttpURLConnection.HTTP_SEE_OTHER || code == 307){
				val loc = resp.header("Location").orEmpty()
				!loc.contains("login", ignoreCase = true)
			}else{
				code == HttpURLConnection.HTTP_OK && !resp.request.url.encodedPath.contains("login", ignoreCase = true)
			}
		}
	}

	override suspend fun absLogin(account: String, password: String): Boolean {
		cookieJar.clearCookies()

		val html: String
		val loginUrl: HttpUrl

		getNoCheck("").use { resp ->
			html = resp.body?.string() ?: throw IOException("无法获取登录页")
			loginUrl = resp.request.url
		}

		if(isVpnHomeUrl(loginUrl)) return true

		val fm1 = CasAuthUtils.parseCasFm1(html)
		if(fm1 != null) {
			return loginWithSupwisdomCas(account, password, loginUrl, fm1)
		}

		// 兼容旧版 tpass（lt + DES）登录协议
		val lt = CodeUtils.matcher(VpnEncodeUtils.LT_PATTERN, html) ?: throw IOException("无法识别登录页面参数")
		val secret = VpnEncodeUtils.encode(account, password, lt)

		val legacyRequest = Request.Builder()
			.url(loginUrl)
			.header("Referer", loginUrl.toString())
			.post(
				FormBody.Builder()
					.add("rsa", secret)
					.add("ul", account.length.toString())
					.add("pl", password.length.toString())
					.add("lt", lt)
					.add("execution", "e1s1")
					.add("_eventId", "submit")
					.build()
			)
			.build()

		client.newCall(legacyRequest).execute().use { resp ->
			val lastResponse: Response = resp.priorResponse ?: return false
			return lastResponse.code == HttpURLConnection.HTTP_MOVED_PERM || lastResponse.code == HttpURLConnection.HTTP_MOVED_TEMP
		}
	}

	private fun loginWithSupwisdomCas(
		account: String,
		password: String,
		loginUrl: HttpUrl,
		fm1: com.qust.helper.utils.CasFormParams
	): Boolean {
		val publicKeyUrl = CasAuthUtils.buildCasPublicKeyUrl(loginUrl)
		val rawPublicKey = client.newCall(
			Request.Builder()
				.url(publicKeyUrl)
				.header("Referer", loginUrl.toString())
				.header("Accept", "text/plain,application/json,*/*")
				.build()
		).execute().use { resp ->
			if(!resp.isSuccessful) throw IOException("无法获取公钥(${resp.code})")
			val body = resp.body?.string()?.trim().orEmpty()
			if(body.isEmpty()) throw IOException("无法获取公钥")
			body
		}

		val encryptedPassword = try {
			CasAuthUtils.encryptCasPassword(password, rawPublicKey, fm1.useRsaPrefix)
		} catch(e: Exception) {
			throw IOException("密码加密失败: ${e.message}", e)
		}

		val formBody = FormBody.Builder()
			.add("username", account)
			.add("password", encryptedPassword)
			.add("captcha", "")
			.add("currentMenu", fm1.currentMenu)
			.add("failN", fm1.failN)
			.add("mfaState", fm1.mfaState)
			.add("execution", fm1.execution)
			.add("_eventId", fm1.eventId)
			.add("geolocation", "")
			.add("fpVisitorId", CasAuthUtils.generateFpVisitorId())
			.add("trustAgent", fm1.trustAgent)
			.add("submit1", fm1.submit1)
			.build()

		val loginRequest = Request.Builder()
			.url(loginUrl)
			.header("Referer", loginUrl.toString())
			.header("Origin", "https://${QustApi.VPN_HOST}")
			.post(formBody)
			.build()

		client.newCall(loginRequest).execute().use { resp ->
			return isVpnHomeUrl(resp.request.url)
		}
	}

	private fun isVpnHomeUrl(url: HttpUrl): Boolean {
		return url.host.equals(QustApi.VPN_HOST, ignoreCase = true)
			&& !url.encodedPath.contains("/cas/login")
			&& url.encodedPath != "/login"
	}
}