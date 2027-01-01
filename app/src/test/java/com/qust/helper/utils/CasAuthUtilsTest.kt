package com.qust.helper.utils

import okhttp3.HttpUrl.Companion.toHttpUrl
import okio.ByteString
import okio.ByteString.Companion.decodeBase64
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.KeyPairGenerator
import javax.crypto.Cipher

class CasAuthUtilsTest {

	@Test
	fun parseCasFm1_handlesAttributeOrdersAndLongExecutionAndRsaPrefix() {
		val longExecution = "8d7487fc-" + "a".repeat(14084)
		val html = """
			<html>
			<body>
				<form id="fm9" method="post" action="login">
					<input type="hidden" name="execution" value="wrong-form-exec" />
				</form>
				<form method="post" id='fm1' action="login">
					<input type="hidden" name="username" id="username" />
					<input value="2" name="currentMenu" type="hidden" />
					<input name="failN" type="hidden" value="0" />
					<input name="mfaState" type="hidden" value="pending" />
					<input value="$longExecution" type='hidden' name='execution' />
					<input type="hidden" name="_eventId" value="submit" />
					<input type="hidden" name="trustAgent" value="ta-1" />
					<input type="submit" name="submit1" value="Login1" />
				</form>
				<script>
					var encodedPassword = "__RSA__" + encrypt.encrypt(password);
				</script>
			</body>
			</html>
		""".trimIndent()

		val params = CasAuthUtils.parseCasFm1(html)
		assertNotNull(params)
		params!!
		assertEquals(longExecution, params.execution)
		assertEquals(14093, params.execution.length)
		assertEquals("2", params.currentMenu)
		assertEquals("0", params.failN)
		assertEquals("pending", params.mfaState)
		assertEquals("submit", params.eventId)
		assertEquals("ta-1", params.trustAgent)
		assertEquals("Login1", params.submit1)
		assertTrue(params.useRsaPrefix)
	}

	@Test
	fun parseCasFm1_returnsNullWhenExecutionMissing() {
		val html = """<form id="fm1"><input name="username" type="text" /></form>"""
		assertNull(CasAuthUtils.parseCasFm1(html))
	}

	@Test
	fun parseCasFm1_detectsAbsenceOfRsaPrefixAndAppliesDefaults() {
		val html = """
			<form id="fm1" method="post" action="login">
				<input type="hidden" name="execution" value="exec-123" />
			</form>
		""".trimIndent()
		val params = CasAuthUtils.parseCasFm1(html)!!
		assertEquals("exec-123", params.execution)
		assertEquals("1", params.currentMenu)
		assertEquals("-1", params.failN)
		assertEquals("", params.mfaState)
		assertEquals("submit", params.eventId)
		assertEquals("", params.trustAgent)
		assertEquals("Login1", params.submit1)
		assertFalse(params.useRsaPrefix)
	}

	@Test
	fun buildCasPublicKeyUrl_preservesWrdvpnPrefixAndStripsQuery() {
		val loginUrl = (
			"https://wvpn.qust.edu.cn/https/" +
				"77726476706e69737468656265737421f3f652d236257b44300d8db9d6562d" +
				"/cas/login?service=https%3A%2F%2Fwvpn.qust.edu.cn%2Flogin%3Fcas_login%3Dtrue"
			).toHttpUrl()
		val expected = (
			"https://wvpn.qust.edu.cn/https/" +
				"77726476706e69737468656265737421f3f652d236257b44300d8db9d6562d" +
				"/cas/jwt/publicKey"
			)
		assertEquals(expected, CasAuthUtils.buildCasPublicKeyUrl(loginUrl).toString())
	}

	@Test
	fun encryptCasPassword_roundTripsWithAndWithoutPrefixAndNoNewlines() {
		val keyGen = KeyPairGenerator.getInstance("RSA")
		keyGen.initialize(2048)
		val keyPair = keyGen.generateKeyPair()
		val b64Key = ByteString.of(*keyPair.public.encoded).base64()
		val pemKey = "-----BEGIN PUBLIC KEY-----\n" +
			b64Key.chunked(64).joinToString("\n") +
			"\n-----END PUBLIC KEY-----"

		val plain = "Qust@2027!#测试密码"

		val withPrefix = CasAuthUtils.encryptCasPassword(plain, pemKey, useRsaPrefix = true)
		assertTrue(withPrefix.startsWith("__RSA__"))
		assertFalse(withPrefix.contains('\n'))
		assertFalse(withPrefix.contains('\r'))

		val withoutPrefix = CasAuthUtils.encryptCasPassword(plain, b64Key, useRsaPrefix = false)
		assertFalse(withoutPrefix.startsWith("__RSA__"))
		assertFalse(withoutPrefix.contains('\n'))

		val cipher = Cipher.getInstance("RSA/ECB/PKCS1Padding")
		cipher.init(Cipher.DECRYPT_MODE, keyPair.private)

		val dec1 = String(cipher.doFinal(withPrefix.removePrefix("__RSA__").decodeBase64()!!.toByteArray()), Charsets.UTF_8)
		val dec2 = String(cipher.doFinal(withoutPrefix.decodeBase64()!!.toByteArray()), Charsets.UTF_8)
		assertEquals(plain, dec1)
		assertEquals(plain, dec2)
	}

	@Test
	fun generateFpVisitorId_returns32LowercaseHexChars() {
		val fp = CasAuthUtils.generateFpVisitorId("qust-helper-android-v3")
		assertEquals(32, fp.length)
		assertTrue(fp.matches(Regex("^[0-9a-f]{32}$")))
		assertEquals(fp, CasAuthUtils.generateFpVisitorId("qust-helper-android-v3"))
	}
}
