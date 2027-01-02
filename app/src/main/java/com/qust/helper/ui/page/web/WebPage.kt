package com.qust.helper.ui.page.web

import android.app.Application
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.net.http.SslError
import android.util.Log
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.SslErrorHandler
import android.webkit.URLUtil
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.sharp.ArrowBack
import androidx.compose.material.icons.automirrored.sharp.ArrowForward
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavController
import com.qust.helper.R
import com.qust.helper.data.Keys
import com.qust.helper.data.Page
import com.qust.helper.data.api.QustApi
import com.qust.helper.model.account.Account
import com.qust.helper.model.account.EASAccount
import com.qust.helper.model.account.IPassAccount
import com.qust.helper.model.account.NeedLoginException
import com.qust.helper.model.account.VpnEASAccount
import com.qust.helper.ui.widget.AppWidgets
import com.qust.helper.ui.widget.Toast
import com.qust.helper.utils.VpnEncodeUtils
import com.qust.helper.viewmodel.eas.BaseEasViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume

object WebPage {

	val EasWebPage = Page(Keys.Page.EasWebPage, "教务系统", iconRes = R.drawable.ic_school, enableDrawer = false) { activity, padding, navController, _ ->
		val viewModel by activity.viewModels<EasWebViewModel>()
		AppWidgets.CheckEasLogin(viewModel = viewModel, navController = navController)

		Box(modifier = Modifier.padding(padding)) {
			WebScreen(viewModel = viewModel, mainController = navController, toast = activity.toast)
		}
	}

	val IpassWebPage = Page(Keys.Page.IpassWebPage, "智慧青科大", iconRes = R.drawable.ic_school, enableDrawer = false) { activity, padding, navController, _ ->
		val viewModel by activity.viewModels<IpassWebViewModel>()
		LaunchedEffect(viewModel.needLogin) {
			if(viewModel.needLogin) {
				navController.navigate(Keys.Page.VpnLoginPage)
				viewModel.needLogin = false
			}
		}
		Box(modifier = Modifier.padding(padding)) {
			WebScreen(viewModel = viewModel, mainController = navController, toast = activity.toast)
		}
	}

	@Composable
	fun WebScreen(
		viewModel: WebPageViewModel,
		mainController: NavController,
		toast: Toast,
		onBack: () -> Unit = { mainController.popBackStack() }
	) {
		var webViewRef by remember { mutableStateOf<WebView?>(null) }
		var canGoBack by remember { mutableStateOf(false) }
		var canGoForward by remember { mutableStateOf(false) }

		val webViewClient = remember {
			SimpleWebViewClient(
				onNavigationStateChanged = { back, forward ->
					canGoBack = back
					canGoForward = forward
				},
				fallbackEasUrlProvider = { viewModel.fallbackEasUrl },
				onEasMenuLoaded = { url -> viewModel.onWebViewMenuLoaded(url) }
			)
		}

		LaunchedEffect(Unit) {
			viewModel.checkAccountLogin()
		}

		val handleBack: () -> Unit = {
			val wv = webViewRef
			if(wv != null && wv.canGoBack()) {
				wv.goBack()
			} else {
				onBack()
			}
		}

		BackHandler(enabled = true) {
			handleBack()
		}

		Column(modifier = Modifier.fillMaxSize()) {
			LinearProgressIndicator(
				progress = { viewModel.progress },
				modifier = Modifier
					.fillMaxWidth()
					.height(if(viewModel.progress <= 0f || viewModel.progress >= 1f) 0.dp else 4.dp),
				color = MaterialTheme.colorScheme.primary,
			)

			Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
				if(viewModel.isLogin && viewModel.startUrl.isNotEmpty()) {
					DisposableEffect(viewModel.startUrl) {
						onDispose {
							webViewRef?.let { wv ->
								(wv.parent as? ViewGroup)?.removeView(wv)
								wv.stopLoading()
								wv.destroy()
							}
							webViewRef = null
							canGoBack = false
							canGoForward = false
						}
					}

					AndroidView(
						modifier = Modifier.fillMaxSize(),
						factory = { context ->
							viewModel.createWebView(context, webViewClient).also { webView ->
								webViewRef = webView
								webView.loadUrl(viewModel.startUrl)
							}
						}
					)
				}
			}

			Row(
				modifier = Modifier
					.fillMaxWidth()
					.height(50.dp)
					.background(MaterialTheme.colorScheme.surface)
			) {
				IconButton(onClick = handleBack, modifier = Modifier.weight(1f).fillMaxHeight()) {
					Icon(
						imageVector = Icons.AutoMirrored.Sharp.ArrowBack,
						contentDescription = if(canGoBack) "后退" else "返回"
					)
				}
				IconButton(
					onClick = { webViewRef?.goForward() },
					modifier = Modifier.weight(1f).fillMaxHeight(),
					enabled = canGoForward
				) {
					Icon(imageVector = Icons.AutoMirrored.Sharp.ArrowForward, contentDescription = "前进")
				}
				IconButton(
					onClick = {
						if(!viewModel.isLogin) {
							viewModel.checkAccountLogin()
						} else {
							webViewRef?.reload()
						}
					},
					modifier = Modifier.weight(1f).fillMaxHeight()
				) {
					Icon(imageVector = Icons.Rounded.Refresh, contentDescription = "刷新")
				}
			}
		}

		AppWidgets.DialogBar(dialogText = viewModel.dialogText)
		toast.ToastContent(toastContent = viewModel.toastContent)
	}

	class SimpleWebViewClient(
		private val onNavigationStateChanged: (canGoBack: Boolean, canGoForward: Boolean) -> Unit,
		private val fallbackEasUrlProvider: () -> String? = { null },
		private val onEasMenuLoaded: ((url: String) -> Unit)? = null
	) : WebViewClient() {
		override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
			if(view == null || request == null) return false
			val requestUrl = request.url.toString()
			if(!URLUtil.isNetworkUrl(requestUrl)) {
				try {
					view.context.startActivity(Intent(Intent.ACTION_VIEW, request.url))
				} catch(e: Exception) {
					Log.e(this.javaClass.name, e.message.toString())
				}
				return true
			}
			// 拦截教务跳转至旧版蓝色统一认证页 ydxg.qust.edu.cn/cas/login，改道回教务登录/VPN SSO
			if(requestUrl.contains("ydxg.qust.edu.cn/cas/login", ignoreCase = true) && requestUrl.contains("jwglxt", ignoreCase = true)) {
				val fallback = fallbackEasUrlProvider()
				if(!fallback.isNullOrEmpty()) {
					view.loadUrl(fallback)
					return true
				}
			}
			// 放行 http/https 导航给 WebView 自身处理，避免劫持 POST 登录表单为 GET
			return false
		}

		override fun onPageFinished(view: WebView?, url: String?) {
			super.onPageFinished(view, url)
			view?.let { onNavigationStateChanged(it.canGoBack(), it.canGoForward()) }
			if(url != null && url.contains("index_initMenu.html", ignoreCase = true)) {
				onEasMenuLoaded?.invoke(url)
			}
		}

		override fun doUpdateVisitedHistory(view: WebView?, url: String?, isReload: Boolean) {
			super.doUpdateVisitedHistory(view, url, isReload)
			view?.let { onNavigationStateChanged(it.canGoBack(), it.canGoForward()) }
		}

		override fun onReceivedSslError(view: WebView?, handler: SslErrorHandler?, error: SslError?) {
			handler?.proceed()
		}
	}

	class EasWebViewModel(application: Application) : WebPageViewModel(
		application = application,
		accountProvider = { EASAccount.getInstance() },
		urlProvider = { acc ->
			if(acc is VpnEASAccount) {
				"https://${QustApi.VPN_HOST}/${VpnEncodeUtils.encryptUrl(acc.scheme, acc.host, "sso/driotlogin")}"
			} else {
				"${acc.scheme}://${acc.host}/${QustApi.EA_LOGIN}"
			}
		}
	) {
		override val isEasWeb: Boolean = true
	}

	class IpassWebViewModel(application: Application) : WebPageViewModel(
		application = application,
		accountProvider = { IPassAccount.getInstance() },
		urlProvider = { acc -> "${acc.scheme}://${acc.host}/" }
	)

	open class WebPageViewModel(
		application: Application,
		private val accountProvider: () -> Account,
		private val urlProvider: (Account) -> String
	) : BaseEasViewModel(application) {

		protected open val isEasWeb: Boolean = false

		val fallbackEasUrl: String?
			get() = if(isEasWeb && startUrl.isNotEmpty()) startUrl else null

		var startUrl by mutableStateOf("")
		var isLogin by mutableStateOf(false)
		var hasCheck by mutableStateOf(false)
		var progress: Float by mutableFloatStateOf(0f)

		val webChromeClient = object : WebChromeClient() {
			override fun onProgressChanged(view: WebView, newProgress: Int) {
				super.onProgressChanged(view, newProgress)
				progress = (newProgress / 100f).coerceIn(0f, 1f)
			}
		}

		fun onWebViewMenuLoaded(url: String) {
			if(isEasWeb && accountProvider() !is VpnEASAccount) {
				val rawCookies = CookieManager.getInstance().getCookie(url)
				EASAccount.Instance.INSTANCE.importCookiesFromWebView(url, rawCookies)
			}
		}

		fun checkAccountLogin() {
			hasCheck = true
			isLogin = false
			progress = 0f
			viewModelScope.launch {
				showDialog("正在登录")
				try {
					val account = accountProvider()
					val targetUrl = urlProvider(account)
					val ok = withContext(Dispatchers.IO) {
						account.checkLogin()
					}
					if(!ok) throw NeedLoginException()

					// CookieManager 回调必须在主线程上串行等待完成，避免异步 removeAllCookies 覆盖新注入的 Cookie
					val cookieManager = CookieManager.getInstance()
					cookieManager.setAcceptCookie(true)
					clearCookiesAsync(cookieManager)

					val cookieOrigin = if(account is VpnEASAccount) {
						"https://${QustApi.VPN_HOST}"
					} else {
						"${account.scheme}://${account.host}"
					}
					for(cookie in account.getCookie()) {
						val origins = linkedSetOf(cookieOrigin)
						if(account !is VpnEASAccount && cookie.domain.isNotEmpty()) {
							origins.add("https://${cookie.domain}")
							if(!cookie.secure) origins.add("http://${cookie.domain}")
						}
						val cookieStr = cookie.toString()
						for(origin in origins) {
							setCookieAsync(cookieManager, origin, cookieStr)
						}
					}
					cookieManager.flush()

					startUrl = targetUrl
					isLogin = true
				} catch(e: NeedLoginException) {
					hasCheck = false
					isLogin = false
					toastWarning("请先登录")
					needLogin = true
				} catch(e: Exception) {
					hasCheck = false
					isLogin = false
					toastError("网络错误: ${e.message ?: ""}")
				} finally {
					clearDialog()
				}
			}
		}

		private suspend fun clearCookiesAsync(cookieManager: CookieManager) {
			suspendCancellableCoroutine<Unit> { cont ->
				cookieManager.removeAllCookies {
					if(cont.isActive) cont.resume(Unit)
				}
			}
		}

		private suspend fun setCookieAsync(cookieManager: CookieManager, origin: String, value: String) {
			suspendCancellableCoroutine<Unit> { cont ->
				cookieManager.setCookie(origin, value) {
					if(cont.isActive) cont.resume(Unit)
				}
			}
		}

		fun createWebView(context: Context, webViewClient: WebViewClient): WebView {
			val webView = WebView(context)
			webView.setBackgroundColor(Color.TRANSPARENT)
			webView.isVerticalScrollBarEnabled = true
			webView.settings.also { webSettings ->
				webSettings.allowFileAccess = true
				webSettings.cacheMode = WebSettings.LOAD_DEFAULT
				webSettings.domStorageEnabled = true
				webSettings.javaScriptEnabled = true
				webSettings.loadWithOverviewMode = true
				webSettings.setSupportZoom(true)
				webSettings.displayZoomControls = true
				webSettings.useWideViewPort = true
				webSettings.mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
			}
			CookieManager.getInstance().setAcceptThirdPartyCookies(webView, true)

			webView.layoutParams = FrameLayout.LayoutParams(
				ViewGroup.LayoutParams.MATCH_PARENT,
				ViewGroup.LayoutParams.MATCH_PARENT
			)
			webView.webChromeClient = webChromeClient
			webView.webViewClient = webViewClient
			webView.setDownloadListener { downloadUrl, _, _, _, _ ->
				try {
					context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(downloadUrl)).addCategory(Intent.CATEGORY_BROWSABLE))
				} catch(_: Exception) { }
			}

			return webView
		}
	}
}