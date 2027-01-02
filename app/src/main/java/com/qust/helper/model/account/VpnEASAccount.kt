package com.qust.helper.model.account

import com.qust.helper.data.Keys
import com.qust.helper.data.Setting
import com.qust.helper.data.api.QustApi
import okhttp3.Cookie
import okhttp3.RequestBody
import okhttp3.Response
import java.io.IOException
import java.net.HttpURLConnection

class VpnEASAccount: EASAccount(){

	private class VpnEas(host: String, scheme: String) : VpnAccount(host, scheme) {
		override suspend fun afterLogin(): Boolean {
			return getNoCheck("sso/driotlogin").use { resp ->
				resp.code == HttpURLConnection.HTTP_OK && !resp.request.url.encodedPath.contains("login", ignoreCase = true)
			}
		}
	}

	private var vpnAccount: VpnAccount = VpnEas(host, scheme)

	companion object {
		fun getInstance(): VpnEASAccount {
			return Instance.INSTANCE
		}
	}

	private object Instance{
		val INSTANCE = VpnEASAccount()
	}

	override var isLogin: Boolean
		get() = vpnAccount.isLogin
		set(_) {}

	override fun changeHost(index: Int) {
		if(index >= QustApi.EA_HOSTS.size) return
		host = QustApi.EA_HOSTS[index]
		vpnAccount = VpnEas(host, scheme)
		Setting.edit { it.putInt(Keys.EA_HOST, index) }
	}

	override fun getAccount(): String {
		return vpnAccount.getAccount()
	}

	override fun getCookie(): List<Cookie> {
		return vpnAccount.getCookie()
	}

	override suspend fun checkLogin(): Boolean {
		val alreadyReady = !vpnAccount.needLogin
		if(!vpnAccount.checkLogin()) return false
		if(alreadyReady && !absCheckLogin()) {
			vpnAccount.needLogin = true
			return vpnAccount.checkLogin()
		}
		return true
	}

	override suspend fun login(): Boolean {
		return vpnAccount.login()
	}

	override suspend fun login(account: String?, password: String?, saveData: Boolean): Boolean {
		return vpnAccount.login(account, password, saveData)
	}

	@Throws(IOException::class, NeedLoginException::class)
	override suspend fun get(url: String): Response {
		return vpnAccount.get(url)
	}

	@Throws(IOException::class, NeedLoginException::class)
	override suspend fun post(url: String, body: RequestBody): Response {
		return vpnAccount.post(url, body)
	}

	@Throws(IOException::class)
	override suspend fun getNoCheck(url: String): Response {
		return vpnAccount.getNoCheck(url)
	}

	@Throws(IOException::class)
	override suspend fun postNoCheck(url: String, requestBody: RequestBody): Response {
		return vpnAccount.postNoCheck(url, requestBody)
	}

	@Throws(IOException::class)
	override suspend fun getNoRedirect(url: String): Response {
		return vpnAccount.getNoRedirect(url)
	}

	@Throws(IOException::class)
	override suspend fun postNoRedirect(url: String, requestBody: RequestBody): Response {
		return vpnAccount.postNoRedirect(url, requestBody)
	}
}