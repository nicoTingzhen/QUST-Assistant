package com.qust.helper.utils

import okhttp3.HttpUrl
import okio.ByteString
import okio.ByteString.Companion.decodeBase64
import java.security.KeyFactory
import java.security.MessageDigest
import java.security.spec.X509EncodedKeySpec
import java.util.regex.Pattern
import javax.crypto.Cipher

/**
 * 新版树维 CAS（cas.qust.edu.cn）登录表单参数
 */
data class CasFormParams(
	val execution: String,
	val currentMenu: String = "1",
	val failN: String = "-1",
	val mfaState: String = "",
	val eventId: String = "submit",
	val trustAgent: String = "",
	val submit1: String = "Login1",
	val useRsaPrefix: Boolean = true,
)

/**
 * 新版树维 CAS 认证辅助工具（纯 JVM / Okio 实现，兼容 minSdk 21 并支持本地 JUnit 测试）
 */
object CasAuthUtils {

	private val FM1_FORM_PATTERN = Pattern.compile(
		"<form\\b[^>]*\\bid\\s*=\\s*[\"']fm1[\"'][^>]*>([\\s\\S]*?)</form>",
		Pattern.CASE_INSENSITIVE
	)
	private val INPUT_TAG_PATTERN = Pattern.compile("<input\\b([^>]*)>", Pattern.CASE_INSENSITIVE)

	/**
	 * 从 CAS 登录页 HTML 中解析 #fm1 表单隐藏字段及是否使用 __RSA__ 前缀
	 */
	fun parseCasFm1(html: String): CasFormParams? {
		val formMatcher = FM1_FORM_PATTERN.matcher(html)
		val formBody = if(formMatcher.find()) formMatcher.group(1) ?: html else html

		val values = LinkedHashMap<String, String>()
		val inputMatcher = INPUT_TAG_PATTERN.matcher(formBody)
		while(inputMatcher.find()) {
			val attrs = inputMatcher.group(1) ?: continue
			val name = extractAttr(attrs, "name") ?: continue
			if(!values.containsKey(name)) {
				values[name] = extractAttr(attrs, "value") ?: ""
			}
		}

		val execution = values["execution"]
		if(execution.isNullOrBlank()) return null

		return CasFormParams(
			execution = execution,
			currentMenu = values["currentMenu"]?.ifEmpty { "1" } ?: "1",
			failN = values["failN"]?.ifEmpty { "-1" } ?: "-1",
			mfaState = values["mfaState"] ?: "",
			eventId = values["_eventId"]?.ifEmpty { "submit" } ?: "submit",
			trustAgent = values["trustAgent"] ?: "",
			submit1 = values["submit1"]?.ifEmpty { "Login1" } ?: "Login1",
			useRsaPrefix = html.contains("__RSA__"),
		)
	}

	/**
	 * 使用树维 CAS /cas/jwt/publicKey 返回的 RSA 公钥加密密码
	 */
	fun encryptCasPassword(password: String, rawPublicKey: String, useRsaPrefix: Boolean): String {
		val cleanedB64 = rawPublicKey
			.replace("-----BEGIN PUBLIC KEY-----", "")
			.replace("-----END PUBLIC KEY-----", "")
			.replace(Regex("\\s+"), "")
		if(cleanedB64.isEmpty()) throw IllegalArgumentException("CAS 公钥为空")

		val keyBytes = cleanedB64.decodeBase64()?.toByteArray()
			?: throw IllegalArgumentException("CAS 公钥 Base64 格式非法")
		val pubKey = KeyFactory.getInstance("RSA").generatePublic(X509EncodedKeySpec(keyBytes))
		val cipher = Cipher.getInstance("RSA/ECB/PKCS1Padding")
		cipher.init(Cipher.ENCRYPT_MODE, pubKey)
		val encoded = ByteString.of(*cipher.doFinal(password.toByteArray(Charsets.UTF_8))).base64()
		return if(useRsaPrefix) "__RSA__$encoded" else encoded
	}

	/**
	 * 将 CAS 登录页 URL 转换为同路径（含 WRDVPN 代理前缀）的公钥接口 URL
	 */
	fun buildCasPublicKeyUrl(loginUrl: HttpUrl): HttpUrl {
		val path = loginUrl.encodedPath
		val keyPath = if(path.endsWith("/login")) {
			path.removeSuffix("/login") + "/jwt/publicKey"
		} else {
			path.trimEnd('/') + "/jwt/publicKey"
		}
		return loginUrl.newBuilder()
			.encodedPath(keyPath)
			.query(null)
			.fragment(null)
			.build()
	}

	/**
	 * 生成稳定的 32 位小写十六进制设备指纹 ID
	 */
	fun generateFpVisitorId(seed: String = "qust-helper-android-v3"): String {
		val digest = MessageDigest.getInstance("MD5").digest(seed.toByteArray(Charsets.UTF_8))
		return CodeUtils.byteToHexString(digest)
	}

	private fun extractAttr(tagAttrs: String, attrName: String): String? {
		val pattern = Pattern.compile(
			"\\b${Pattern.quote(attrName)}\\s*=\\s*(?:\"([^\"]*)\"|'([^']*)'|([^\\s>]+))",
			Pattern.CASE_INSENSITIVE
		)
		val matcher = pattern.matcher(tagAttrs)
		if(!matcher.find()) return null
		return matcher.group(1) ?: matcher.group(2) ?: matcher.group(3)
	}
}
