package me.rerere.rikkahub.ui.pages.home

import android.annotation.SuppressLint
import android.content.Intent
import android.net.Uri
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import me.rerere.hugeicons.HugeIcons
import me.rerere.hugeicons.stroke.Delete02
import me.rerere.hugeicons.stroke.Message01
import me.rerere.rikkahub.R
import me.rerere.rikkahub.Screen
import me.rerere.rikkahub.ui.components.nav.BackButton
import me.rerere.rikkahub.ui.context.LocalNavController
import org.koin.androidx.compose.koinViewModel
import kotlin.uuid.Uuid

/**
 * Sandboxed viewer for agent-generated panels. Security rules (plan: Known Risks):
 *  - loads ONLY the local file:// panel asset written by `generate_panel`;
 *  - JS is on (panels are apps), but every non-file navigation is pushed OUT to the system
 *    browser instead of loading in-app, and remote subresources never render here;
 *  - universal file access stays off, so a panel cannot read other app files.
 */
@OptIn(ExperimentalMaterial3Api::class)
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun PanelViewerPage(panelId: String, vm: HomeViewModel = koinViewModel()) {
    val context = LocalContext.current
    val navController = LocalNavController.current
    val state by vm.uiState.collectAsStateWithLifecycle()
    val panel = state.panels.firstOrNull { it.id == panelId }
    val title = panel?.title ?: stringResource(R.string.home_title)
    var confirmDelete by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(title) },
                navigationIcon = { BackButton() },
                actions = {
                    if (panel != null) {
                        val askPrompt = stringResource(R.string.home_panel_ask_prompt, panel.title)
                        IconButton(
                            onClick = {
                                navController.navigate(
                                    Screen.Chat(id = Uuid.random().toString(), text = askPrompt),
                                )
                            },
                        ) {
                            Icon(
                                imageVector = HugeIcons.Message01,
                                contentDescription = stringResource(R.string.home_panel_ask),
                            )
                        }
                        IconButton(onClick = { confirmDelete = true }) {
                            Icon(
                                imageVector = HugeIcons.Delete02,
                                contentDescription = stringResource(R.string.home_panel_delete),
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                ),
            )
        },
    ) { contentPadding ->
        if (panel == null) {
            Text(
                text = stringResource(R.string.home_panel_missing),
                modifier = Modifier
                    .padding(contentPadding)
                    .padding(16.dp),
            )
            return@Scaffold
        }
        AndroidView(
            factory = { ctx ->
                WebView(ctx).apply {
                    settings.javaScriptEnabled = true
                    settings.allowFileAccess = true
                    settings.allowUniversalAccessFromFileURLs = false
                    settings.allowContentAccess = false
                    settings.mediaPlaybackRequiresUserGesture = false
                    webViewClient = object : WebViewClient() {
                        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                            val url = request.url
                            // http(s) and other schemes leave the app; file:// is the panel itself.
                            if (url.scheme == "file") return false
                            runCatching {
                                ctx.startActivity(Intent(Intent.ACTION_VIEW, url))
                            }
                            return true
                        }
                    }
                    loadUrl("file://" + panel.filePath)
                }
            },
            modifier = Modifier
                .fillMaxSize()
                .padding(contentPadding),
        )
    }

    if (confirmDelete && panel != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(R.string.home_panel_delete)) },
            text = { Text(stringResource(R.string.home_panel_delete_confirm)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        vm.deletePanel(panel.id)
                        confirmDelete = false
                        navController.popBackStack()
                    },
                ) {
                    Text(
                        text = stringResource(R.string.home_delete),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) {
                    Text(stringResource(R.string.home_cancel))
                }
            },
        )
    }
}
