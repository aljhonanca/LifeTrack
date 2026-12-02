package com.example.ui.screens

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.components.StatusPillBadge
import com.example.ui.viewmodel.LifeTrackViewModel

private data class QuickBookmark(val label: String, val url: String)

private val QUICK_BOOKMARKS = listOf(
    QuickBookmark("DuckDuckGo", "https://duckduckgo.com"),
    QuickBookmark("Wikipedia", "https://en.wikipedia.org"),
    QuickBookmark("OpenStreetMap", "https://www.openstreetmap.org"),
    QuickBookmark("Android", "https://developer.android.com")
)

private fun normalizeAndValidateHttpUrl(rawInput: String): String? {
    val trimmed = rawInput.trim()
    if (trimmed.isEmpty()) return null
    val lower = trimmed.lowercase()
    if (lower.startsWith("javascript:") || lower.startsWith("file:") || lower.startsWith("data:") || lower.startsWith("content:")) {
        return null
    }
    val withScheme = when {
        lower.startsWith("https://") || lower.startsWith("http://") -> trimmed
        trimmed.contains(".") && !trimmed.contains(" ") -> "https://$trimmed"
        else -> "https://duckduckgo.com/?q=${java.net.URLEncoder.encode(trimmed, "UTF-8")}"
    }
    return if (withScheme.startsWith("https://", ignoreCase = true) || withScheme.startsWith("http://", ignoreCase = true)) {
        withScheme
    } else null
}

@SuppressLint("SetJavaScriptEnabled")
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BrowserScreen(
    viewModel: LifeTrackViewModel,
    initialUrl: String = "https://duckduckgo.com",
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val settings by viewModel.settings.collectAsStateWithLifecycle()

    val startUrl = remember(initialUrl) {
        normalizeAndValidateHttpUrl(initialUrl) ?: "https://duckduckgo.com"
    }
    var urlInput by remember(startUrl) { mutableStateOf(startUrl) }
    var isLoading by remember { mutableStateOf(true) }
    var canGoBack by remember { mutableStateOf(false) }
    var canGoForward by remember { mutableStateOf(false) }
    var lastRecordedUrl by remember { mutableStateOf("") }

    val webView = remember {
        WebView(context).apply {
            this.settings.javaScriptEnabled = true
            this.settings.domStorageEnabled = true
            this.settings.allowFileAccess = false
            this.settings.allowContentAccess = false
            this.settings.setSupportZoom(true)
            this.settings.builtInZoomControls = true
            this.settings.displayZoomControls = false
        }
    }

    DisposableEffect(webView) {
        onDispose {
            webView.stopLoading()
            webView.destroy()
        }
    }

    BackHandler {
        if (webView.canGoBack()) {
            webView.goBack()
        } else {
            onBack()
        }
    }

    fun loadValidatedUrl(raw: String) {
        focusManager.clearFocus()
        val safeUrl = normalizeAndValidateHttpUrl(raw)
        if (safeUrl == null) {
            viewModel.showMessage("Blocked unsafe URL scheme. Only http:// and https:// are allowed.")
            return
        }
        urlInput = safeUrl
        webView.loadUrl(safeUrl)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("LifeTrack Browser") },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("close_browser_button")) {
                        Icon(Icons.Filled.Close, contentDescription = "Close browser")
                    }
                },
                actions = {
                    IconButton(onClick = { if (webView.canGoBack()) webView.goBack() }, enabled = canGoBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                    IconButton(onClick = { if (webView.canGoForward()) webView.goForward() }, enabled = canGoForward) {
                        Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = "Forward")
                    }
                    IconButton(onClick = { webView.reload() }) {
                        Icon(Icons.Filled.Refresh, contentDescription = "Reload page")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            // Explicit Recording Status Banner
            Surface(
                color = if (settings.browserHistoryEnabled) {
                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                } else {
                    MaterialTheme.colorScheme.surfaceVariant
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        StatusPillBadge(
                            text = if (settings.browserHistoryEnabled) "Recording Active" else "Private Pause",
                            dotColor = if (settings.browserHistoryEnabled) Color(0xFF16A34A) else Color(0xFFD97706)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (settings.browserHistoryEnabled) "Saves visits locally" else "Visits not recorded",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = settings.browserHistoryEnabled,
                        onCheckedChange = { enabled ->
                            viewModel.updatePrivacyConfig(browserHistoryEnabled = enabled)
                        },
                        modifier = Modifier.testTag("browser_recording_switch")
                    )
                }
            }

            // Address Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = urlInput,
                    onValueChange = { urlInput = it },
                    placeholder = { Text("Enter URL or search term") },
                    leadingIcon = {
                        Icon(
                            imageVector = if (urlInput.startsWith("https://")) Icons.Filled.Lock else Icons.Filled.Public,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Uri,
                        imeAction = ImeAction.Go
                    ),
                    keyboardActions = KeyboardActions(
                        onGo = { loadValidatedUrl(urlInput) }
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("browser_url_input")
                )
            }

            // Quick Bookmarks
            LazyRow(
                contentPadding = PaddingValues(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(QUICK_BOOKMARKS) { bookmark ->
                    AssistChip(
                        onClick = { loadValidatedUrl(bookmark.url) },
                        label = { Text(bookmark.label) },
                        leadingIcon = {
                            Icon(
                                imageVector = if (settings.browserHistoryEnabled) Icons.Filled.Public else Icons.Filled.VisibilityOff,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    )
                }
            }

            Spacer(Modifier.height(4.dp))

            if (isLoading) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                AndroidView(
                    factory = {
                        webView.webViewClient = object : WebViewClient() {
                            override fun shouldOverrideUrlLoading(
                                view: WebView?,
                                request: WebResourceRequest?
                            ): Boolean {
                                val target = request?.url?.toString().orEmpty()
                                val lower = target.lowercase()
                                return !(lower.startsWith("https://") || lower.startsWith("http://"))
                            }

                            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                                isLoading = true
                                if (!url.isNullOrBlank()) {
                                    urlInput = url
                                }
                                canGoBack = view?.canGoBack() ?: false
                                canGoForward = view?.canGoForward() ?: false
                            }

                            override fun onPageFinished(view: WebView?, url: String?) {
                                isLoading = false
                                canGoBack = view?.canGoBack() ?: false
                                canGoForward = view?.canGoForward() ?: false
                                val finalUrl = url?.trim().orEmpty()
                                if (finalUrl.isNotBlank() &&
                                    (finalUrl.startsWith("https://") || finalUrl.startsWith("http://")) &&
                                    finalUrl != lastRecordedUrl
                                ) {
                                    lastRecordedUrl = finalUrl
                                    urlInput = finalUrl
                                    val pageTitle = view?.title?.takeIf { it.isNotBlank() } ?: finalUrl
                                    viewModel.recordWebsiteVisit(pageTitle, finalUrl)
                                }
                            }
                        }
                        webView.loadUrl(startUrl)
                        webView
                    },
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
    }
}
