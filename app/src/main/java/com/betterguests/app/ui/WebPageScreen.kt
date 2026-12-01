package com.betterguests.app.ui

import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.Bitmap
import android.view.ViewGroup
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.net.toUri
import com.betterguests.app.R
import com.betterguests.app.data.WebLink
import com.betterguests.app.data.webLink
import com.betterguests.ui.BG
import com.betterguests.ui.BGBrandLoader
import com.betterguests.ui.BGTopBar

private const val HIDE_SITE_CHROME =
    "(function(){var s=document.createElement('style');" +
        "s.textContent='.site-bar,.dock{display:none!important}';" +
        "document.head.appendChild(s);})()"

private const val HTTP_ERRORS_FROM = 400

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun WebPageScreen(
    start: String,
    base: String,
    onBack: () -> Unit,
    onScreen: (String) -> Unit,
    onNotice: (String) -> Unit,
) {
    var address by rememberSaveable(start) { mutableStateOf(start) }
    var loading by remember { mutableStateOf(true) }
    var failed by remember { mutableStateOf(false) }
    var view by remember { mutableStateOf<WebView?>(null) }
    var canReturn by remember { mutableStateOf(false) }
    val screen by rememberUpdatedState(onScreen)
    val notice by rememberUpdatedState(onNotice)
    val goBack = {
        val page = view
        if (canReturn && page != null) page.goBack() else onBack()
    }
    BackHandler(canReturn, goBack)

    Column(Modifier.fillMaxSize().background(BG.colors.ground).statusBarsPadding().navigationBarsPadding()) {
        BGTopBar(Modifier.padding(start = 16.dp, end = 16.dp, top = 10.dp), onBack = goBack)
        Box(Modifier.weight(1f)) {
            AndroidView(
                factory = { context ->
                    WebView(context).apply {
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT,
                        )
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.allowFileAccess = false
                        settings.allowContentAccess = false

                        fun leave(url: String, link: WebLink) {
                            when (link) {
                                is WebLink.Screen -> screen(link.route)
                                WebLink.Outside -> try {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, url.toUri()))
                                } catch (_: ActivityNotFoundException) {
                                    notice("No app can open that link.")
                                }
                                WebLink.Page, WebLink.Blocked -> Unit
                            }
                        }

                        webViewClient = object : WebViewClient() {
                            override fun shouldOverrideUrlLoading(page: WebView, request: WebResourceRequest): Boolean {
                                if (!request.isForMainFrame) return false
                                val url = request.url.toString()
                                val link = webLink(url, base)
                                if (link == WebLink.Page) return false
                                leave(url, link)
                                return true
                            }

                            override fun doUpdateVisitedHistory(page: WebView, url: String, isReload: Boolean) {
                                val link = webLink(url, base)
                                if (link == WebLink.Page) {
                                    address = url
                                } else if (link is WebLink.Screen && page.canGoBack()) {
                                    page.goBack()
                                    leave(url, link)
                                }
                                canReturn = page.canGoBack()
                            }

                            override fun onPageStarted(page: WebView, url: String, favicon: Bitmap?) {
                                failed = false
                            }

                            override fun onPageCommitVisible(page: WebView, url: String) {
                                page.evaluateJavascript(HIDE_SITE_CHROME, null)
                                loading = false
                            }

                            override fun onPageFinished(page: WebView, url: String) {
                                loading = false
                            }

                            override fun onReceivedError(
                                page: WebView,
                                request: WebResourceRequest,
                                error: WebResourceError,
                            ) {
                                if (request.isForMainFrame) failed = true
                            }

                            override fun onReceivedHttpError(
                                page: WebView,
                                request: WebResourceRequest,
                                errorResponse: WebResourceResponse,
                            ) {
                                if (request.isForMainFrame && errorResponse.statusCode >= HTTP_ERRORS_FROM) {
                                    failed = true
                                }
                            }
                        }
                        view = this
                        loadUrl(address)
                    }
                },
                modifier = Modifier.fillMaxSize(),
                onRelease = {
                    view = null
                    it.destroy()
                },
            )
            if (failed) {
                EmptyState(
                    R.drawable.empty_lantern,
                    "This page didn’t load",
                    "Check your connection.",
                    Modifier.fillMaxSize().background(BG.colors.ground),
                    actionLabel = "Try again",
                    onAction = {
                        failed = false
                        loading = true
                        view?.reload()
                    },
                )
            } else if (loading) {
                BGBrandLoader(Modifier.fillMaxSize().background(BG.colors.ground))
            }
        }
    }
}
