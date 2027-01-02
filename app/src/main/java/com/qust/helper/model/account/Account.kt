package com.qust.helper.model.account

import com.qust.helper.data.Setting
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.Headers
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.Response
import java.io.IOException
import java.net.HttpURLConnection


class NeedLoginException : RuntimeException("需要登录")

class WrongAccountException: RuntimeException("用户名或密码错误")

class WrongLogicException(msg: String) : RuntimeException("逻辑错误: $msg")

/**
 * 请求结果
 */
class RequestResult(
	val code: ResultCode,
	val msg: String
)


enum class ResultCode(code: Int) {
	None(0),

	NeedLogin(1),

	NameOrPwdError(2),

	NetWorkError(3),

	LogicError(4),

	Done(200)
}



/**
 * 自动持久化处理Cookie
 * @param host 网站host
 * @param scheme 协议类型 http / https
 */
class AccountCookieJar(val scheme: String = "http", val host: String, val cookieName: String) : CookieJar {
	private val cookieMap = LinkedHashMap<String, Cookie>()

	val cookiesList: List<Cookie>
		get() = synchronized(cookieMap) { cookieMap.values.toList() }

	init {
		loadCookie(scheme, host)
	}

	private fun cookieKey(cookie: Cookie): String {
		return "${cookie.domain.lowercase()}|${cookie.path}|${cookie.name}"
	}

	fun loadCookie(scheme: String, host: String) {
		val url: HttpUrl = HttpUrl.Builder().host(host).scheme(scheme).build()
		val now = System.currentTimeMillis()
		synchronized(cookieMap) {
			cookieMap.clear()
			for(cookieString in Setting.getStringSet(cookieName, HashSet())) {
				val cookie = Cookie.parse(url, cookieString)
				if(cookie != null && cookie.expiresAt > now && cookie.value.isNotEmpty()) {
					cookieMap[cookieKey(cookie)] = cookie
				}
			}
		}
	}

	/**
	 * 清空所有Cookie
	 */
	fun clearCookies() {
		synchronized(cookieMap) {
			cookieMap.clear()
		}
		Setting.edit { it.remove(cookieName) }
	}

	override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
		val now = System.currentTimeMillis()
		val persisted: HashSet<String>
		synchronized(cookieMap) {
			for(cookie in cookies) {
				val key = cookieKey(cookie)
				if(cookie.expiresAt <= now || cookie.value.isEmpty()) {
					cookieMap.remove(key)
				} else {
					cookieMap[key] = cookie
				}
			}
			persisted = cookieMap.values.map { it.toString() }.toHashSet()
		}
		Setting.edit { it.putStringSet(cookieName, persisted) }
	}

	override fun loadForRequest(url: HttpUrl): List<Cookie> {
		val now = System.currentTimeMillis()
		synchronized(cookieMap) {
			val iterator = cookieMap.entries.iterator()
			while(iterator.hasNext()) {
				val cookie = iterator.next().value
				if(cookie.expiresAt <= now) iterator.remove()
			}
			return cookieMap.values.filter { it.matches(url) }
		}
	}
}


interface IAccount {

	/**
	 * Cookie是否有效
	 */
	var isLogin: Boolean

	/**
	 * 登录，使用储存的用户名和密码
	 */
	@Throws(IOException::class, NeedLoginException::class)
	suspend fun login(): Boolean

	/**
	 * 登录
	 * @param account 账号，为null则使用储存的账号
	 * @param password 密码，为null则使用储存的密码
	 * @param saveData 是否保存数据
	 * @return 登录是否成功，失败的情况下为账号或密码错误
	 * @throws IOException 网络错误
	 */
	@Throws(IOException::class)
	suspend fun login(account: String?, password: String?, saveData: Boolean = true): Boolean

	/**
	 * 检查登陆状态，有账号信息时自动进行登录
	 */
	@Throws(IOException::class, NeedLoginException::class)
	suspend fun checkLogin(): Boolean

	/**
	 * GET请求
	 */
	@Throws(IOException::class, NeedLoginException::class)
	suspend fun get(url: String): Response

	/**
	 * POST请求
	 */
	@Throws(IOException::class, NeedLoginException::class)
	suspend fun post(url: String, body: RequestBody): Response

	/**
	 * GET请求，不检查登录状态
	 */
	@Throws(IOException::class)
	suspend fun getNoCheck(url: String): Response

	/**
	 * POST请求，不检查登录状态
	 */
	@Throws(IOException::class)
	suspend fun postNoCheck(url: String, requestBody: RequestBody): Response

	/**
	 * GET请求，不跟随重定向
	 */
	@Throws(IOException::class)
	suspend fun getNoRedirect(url: String): Response

	/**
	 * POST请求，不跟随重定向
	 */
	@Throws(IOException::class)
	suspend fun postNoRedirect(url: String, requestBody: RequestBody): Response

	/**
	 * 获取账号
	 */
	fun getAccount(): String?

	/**
	 * 获取Cookie
	 */
	fun getCookie(): List<Cookie>

	/**
	 * 退出登录
	 */
	fun logout()

}

/**
 * 自动处理账号信息的类
 */
abstract class Account(host: String, var accountName: String, var passwordName: String, val scheme: String = "http", val cookieName: String): IAccount {

	var host: String = host
		protected set(value){
			cookieJar.loadCookie(scheme, value)
			field = value
		}

	override var isLogin: Boolean = false

	protected val cookieJar: AccountCookieJar = AccountCookieJar(scheme, host, cookieName)

	companion object {
		const val DEFAULT_USER_AGENT = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/137.0.0.0 Safari/537.36"
	}

	private val userAgentInterceptor = Interceptor { chain ->
		val original = chain.request()
		if(original.header("User-Agent") != null) {
			chain.proceed(original)
		} else {
			chain.proceed(original.newBuilder().header("User-Agent", DEFAULT_USER_AGENT).build())
		}
	}

	/**
	 * HTTP请求对象
	 */
	protected val client: OkHttpClient = OkHttpClient.Builder()
		.addInterceptor(userAgentInterceptor)
		.cookieJar(cookieJar)
		.build()

	/**
	 * HTTP请求对象，不跟随重定向
	 */
	protected val clientNoRedirect: OkHttpClient = OkHttpClient.Builder()
		.addInterceptor(userAgentInterceptor)
		.cookieJar(cookieJar)
		.followRedirects(false)
		.build()


	@Throws(IOException::class, NeedLoginException::class)
	override suspend fun login(): Boolean {
		return login(
			Setting.getString(accountName),
			Setting.getString(passwordName),
			saveData = false
		)
	}

	@Throws(IOException::class)
	override suspend fun login(account: String?, password: String?, saveData: Boolean): Boolean {
		isLogin = if(account == null || password == null) false else absLogin(account, password)
		if(saveData && isLogin) Setting.edit { it.putString(accountName, account).putString(passwordName, password) }
		return isLogin
	}

	@Throws(IOException::class, NeedLoginException::class)
	override suspend fun checkLogin(): Boolean{
		isLogin = if(absCheckLogin()) true else login()
		if(!isLogin) throw NeedLoginException()
		return true
	}

	@Throws(IOException::class, NeedLoginException::class)
	override suspend fun get(url: String): Response{
		if(!isLogin) throw NeedLoginException()

		val request = Request.Builder().url("${scheme}://${host}/${url}".toHttpUrl()).build()
		val result = client.newCall(request).execute()
		val code = result.code
		if(code == HttpURLConnection.HTTP_MOVED_PERM || code == HttpURLConnection.HTTP_MOVED_TEMP){
			if(result.header("Location")?.contains("login", ignoreCase = true) == true){
				result.close()
				isLogin = login()
				if(!isLogin) throw NeedLoginException()
				return client.newCall(request).execute()
			}
		}
		return result
	}

	@Throws(IOException::class, NeedLoginException::class)
	override suspend fun post(url: String, body: RequestBody): Response{
		return if(isLogin || checkLogin()) {
			client.newCall(Request.Builder()
				.url("${scheme}://${host}/${url}".toHttpUrl())
				.post(body)
				.build()
			).execute()
		} else {
			throw NeedLoginException()
		}
	}

	@Throws(IOException::class)
	override suspend fun getNoCheck(url: String): Response {
		return client.newCall(Request.Builder()
			.url("${scheme}://${host}/${url}".toHttpUrl())
			.build()
		).execute()
	}

	@Throws(IOException::class)
	suspend fun getNoCheck(url: String, requestHeaders: Headers): Response {
		return client.newCall(Request.Builder()
			.url("${scheme}://${host}/${url}".toHttpUrl())
			.headers(requestHeaders)
			.build()
		).execute()
	}

	@Throws(IOException::class)
	override suspend fun postNoCheck(url: String, requestBody: RequestBody): Response {
		return client.newCall(Request.Builder()
			.url("${scheme}://${host}/${url}".toHttpUrl())
			.post(requestBody)
			.build()
		).execute()
	}

	@Throws(IOException::class)
	suspend fun postNoCheck(url: String, requestBody: RequestBody, requestHeaders: Headers): Response {
		return client.newCall(Request.Builder()
			.url("${scheme}://${host}/${url}".toHttpUrl())
			.headers(requestHeaders)
			.post(requestBody)
			.build()
		).execute()
	}

	@Throws(IOException::class)
	override suspend fun getNoRedirect(url: String): Response {
		return clientNoRedirect.newCall(Request.Builder()
			.url("${scheme}://${host}/${url}".toHttpUrl())
			.build()
		).execute()
	}

	@Throws(IOException::class)
	override suspend fun postNoRedirect(url: String, requestBody: RequestBody): Response {
		return clientNoRedirect.newCall(Request.Builder()
			.url("${scheme}://${host}/${url}".toHttpUrl())
			.post(requestBody)
			.build()
		).execute()
	}


	/**
	 * 获取账号
	 */
	override fun getAccount(): String {
		return Setting.getString(accountName, "")
	}

	override fun getCookie(): List<Cookie> {
		return cookieJar.cookiesList
	}

	fun importCookiesFromWebView(urlStr: String, rawCookieHeader: String?) {
		if(rawCookieHeader.isNullOrBlank()) return
		val httpUrl = try {
			urlStr.toHttpUrl()
		} catch(_: Exception) {
			return
		}
		val cookiePath = if(httpUrl.encodedPath.startsWith("/jwglxt")) "/jwglxt" else "/"
		val parsed = rawCookieHeader.split(";")
			.map { it.trim() }
			.filter { it.contains("=") }
			.mapNotNull { pair ->
				Cookie.parse(httpUrl, "$pair; Path=$cookiePath")
			}
		if(parsed.isNotEmpty()) {
			cookieJar.saveFromResponse(httpUrl, parsed)
			isLogin = true
		}
	}

	override fun logout() {
		cookieJar.clearCookies()
		Setting.edit { it.remove(accountName).remove(passwordName) }
		isLogin = false
	}

	@Throws(IOException::class)
	abstract suspend fun absCheckLogin(): Boolean

	@Throws(IOException::class)
	protected abstract suspend fun absLogin(account: String, password: String): Boolean
}