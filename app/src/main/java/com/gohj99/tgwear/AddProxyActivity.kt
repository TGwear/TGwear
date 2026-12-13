/*
 * Copyright (c) 2025 gohj99. Lorem ipsum dolor sit amet, consectetur adipiscing elit.
 * Morbi non lorem porttitor neque feugiat blandit. Ut vitae ipsum eget quam lacinia accumsan.
 * Etiam sed turpis ac ipsum condimentum fringilla. Maecenas magna.
 * Proin dapibus sapien vel ante. Aliquam erat volutpat. Pellentesque sagittis ligula eget metus.
 * Vestibulum commodo. Ut rhoncus gravida arcu.
 */

package com.gohj99.tgwear

import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gohj99.tgwear.ui.CustomButton
import com.gohj99.tgwear.ui.InputBar
import com.gohj99.tgwear.ui.InputIntBar
import com.gohj99.tgwear.ui.main.MainCard
import com.gohj99.tgwear.ui.theme.TGwearTheme
import com.gohj99.tgwear.ui.verticalRotaryScroll
import com.gohj99.tgwear.utils.MtprotoSecretUtils
import com.gohj99.tgwear.utils.telegram.TgApi
import com.gohj99.tgwear.utils.telegram.addProxy
import org.drinkless.tdlib.TdApi

fun parseProxyUrl(url: String): Map<String, String> =
    MtprotoSecretUtils.parseProxyQueryParams(url)

class AddProxyActivity : BaseActivity() {
    private var tgApi: TgApi? = null
    private var proxyUrl: String? = null
    private var isSubmitting by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        tgApi = TgApiManager.tgApi
        if (tgApi == null) {
            finish()
            return
        }


        // 获取传参
        var parseServer = ""
        var parsePort: Int? = null
        var parsePassword = ""
        var useProxy = ""
        proxyUrl = intent.getStringExtra("proxyUrl")?.takeIf { it.isNotBlank() }
        proxyUrl?.let { url ->
            val parsedParams = parseProxyUrl(url)
            parseServer = parsedParams["server"].orEmpty().trim()
            parsePort = parsedParams["port"]?.trim()?.toIntOrNull()?.takeIf { it in 1..65535 }
            parsePassword = parsedParams["secret"].orEmpty().trim()
            if (parseServer.isNotEmpty() || parsePort != null || parsePassword.isNotEmpty()) {
                useProxy = "MTPROTO"
            }
        }

        setContent {
            TGwearTheme {
                SplashAddProxyScreen(
                    add = { server, port, type ->
                        if (isSubmitting) return@SplashAddProxyScreen
                        val api = tgApi ?: return@SplashAddProxyScreen
                        isSubmitting = true
                        api.addProxy(server, port, type) { success, errorMessage ->
                            Handler(Looper.getMainLooper()).post {
                                if (!isFinishing && !isDestroyed) {
                                    if (success) {
                                        Toast.makeText(this, getString(R.string.Successful), Toast.LENGTH_SHORT).show()
                                        finish()
                                    } else {
                                        isSubmitting = false
                                        val msg = if (!errorMessage.isNullOrBlank()) {
                                            "${getString(R.string.Add_proxy_failed)}: $errorMessage"
                                        } else {
                                            getString(R.string.Add_proxy_failed)
                                        }
                                        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
                                    }
                                }
                            }
                        }
                    },
                    parseServer = parseServer,
                    parsePort = parsePort,
                    parsePassword = parsePassword,
                    useProxy = useProxy,
                    isSubmitting = isSubmitting
                )
            }
        }
    }
}

@Composable
fun SplashAddProxyScreen(
    add: (String, Int, TdApi.ProxyType) -> Unit,
    parseServer: String = "",
    parsePort: Int? = null,
    parsePassword: String,
    useProxy: String = "",
    isSubmitting: Boolean = false
) {
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        val listState = rememberLazyListState()
        var server by remember { mutableStateOf(parseServer) }
        var port by remember { mutableStateOf<Int?>(parsePort) }
        var useProxy by remember { mutableStateOf(useProxy) }
        var username by remember { mutableStateOf("") }
        var password by remember { mutableStateOf(parsePassword) }

        Column(
            modifier = Modifier
                .fillMaxSize()
        ) {
            // 包含 Row 的 Box
            Box(
                modifier = Modifier
                    .fillMaxWidth() // 只填充宽度
                    .padding(top = 14.dp) // 添加顶部填充
            ) {
                Row(
                    modifier = Modifier
                        .align(Alignment.TopCenter) // 将 Row 对齐到顶部中央
                        .padding(horizontal = 20.dp),
                    verticalAlignment = Alignment.CenterVertically // 垂直方向居中对齐
                ) {
                    Text(
                        text = stringResource(id = R.string.Add_Proxy),
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp
                    )
                }
            }

            Spacer(modifier = Modifier.height(4.dp)) // 添加间距

            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp)
                    .verticalRotaryScroll(listState)
            ) {
                item {
                    Spacer(modifier = Modifier.height(8.dp))
                }
                item {
                    /*Text(
                        text = stringResource(id = R.string.Server),
                        color = Color.White,
                        modifier = Modifier.padding(start = 18.dp),
                        style = MaterialTheme.typography.titleMedium
                    )*/
                    InputBar(
                        query = server,
                        onQueryChange = { server = it },
                        placeholder = stringResource(id = R.string.Server)
                    )
                }
                item {
                    /*Text(
                        text = stringResource(id = R.string.Port),
                        color = Color.White,
                        modifier = Modifier.padding(start = 18.dp),
                        style = MaterialTheme.typography.titleMedium
                    )*/
                    InputIntBar(
                        query = port,
                        onQueryChange = { port = it },
                        placeholder = stringResource(id = R.string.Port),
                        maxQuery = 65535,
                        minQuery = 1
                    )
                }
                item {
                    Spacer(modifier = Modifier.height(24.dp))
                }
                item {
                    // 选择SOCKS5代理
                    MainCard(
                        column = {
                            Text(
                                text = "SOCKS5",
                                color = Color.White,
                                style = MaterialTheme.typography.titleMedium
                            )
                        },
                        item = "SOCKS5",
                        color = if (useProxy == "SOCKS5") Color(0xFF2C323A) else Color(0xFF404953),
                        callback = {
                            useProxy = "SOCKS5"
                        }
                    )
                }
                item {
                    // 选择HTTP代理
                    MainCard(
                        column = {
                            Text(
                                text = "HTTP",
                                color = Color.White,
                                style = MaterialTheme.typography.titleMedium
                            )
                        },
                        item = "HTTP",
                        color = if (useProxy == "HTTP") Color(0xFF2C323A) else Color(0xFF404953),
                        callback = {
                            useProxy = "HTTP"
                        }
                    )
                }
                item {
                    // 选择MTPROTO代理
                    MainCard(
                        column = {
                            Text(
                                text = "MTPROTO",
                                color = Color.White,
                                style = MaterialTheme.typography.titleMedium
                            )
                        },
                        item = "MTPROTO",
                        color = if (useProxy == "MTPROTO") Color(0xFF2C323A) else Color(0xFF404953),
                        callback = {
                            useProxy = "MTPROTO"
                        }
                    )
                }
                item {
                    if (useProxy == "SOCKS5" || useProxy == "HTTP") {
                        Spacer(modifier = Modifier.height(12.dp))
                        InputBar(
                            query = username,
                            onQueryChange = { username = it },
                            modifier = Modifier,
                            placeholder = stringResource(id = R.string.username) + "(${stringResource(id = R.string.Optional)})"
                        )
                        InputBar(
                            query = password,
                            onQueryChange = { password = it },
                            placeholder = stringResource(id = R.string.password) + "(${stringResource(id = R.string.Optional)})"
                        )
                    } else if (useProxy == "MTPROTO") {
                        Spacer(modifier = Modifier.height(12.dp))
                        InputBar(
                            query = password,
                            onQueryChange = { password = it },
                            placeholder = stringResource(id = R.string.Key)
                        )
                        if (password.isNotBlank() && !MtprotoSecretUtils.isValidSecret(password)) {
                            Text(
                                text = stringResource(id = R.string.Invalid_mtproto_secret),
                                color = Color(0xFFFF6B6B),
                                fontSize = 12.sp,
                                modifier = Modifier.padding(start = 8.dp, top = 4.dp)
                            )
                        }
                    }
                }
                item {
                    // 完成添加
                    val trimmedServer = server.trim()
                    val isProxyValid = when (useProxy) {
                        "MTPROTO" -> MtprotoSecretUtils.isValidSecret(password)
                        "SOCKS5", "HTTP" -> true
                        else -> false
                    }
                    if (trimmedServer.isNotEmpty() && port != null && isProxyValid) {
                        Spacer(modifier = Modifier.height(16.dp))
                        Box(
                            modifier = Modifier.fillMaxWidth(),
                            contentAlignment = Alignment.Center
                        ) {
                            CustomButton(
                                onClick = {
                                    if (isSubmitting) return@CustomButton
                                    val currentServer = server.trim()
                                    if (currentServer.isEmpty()) return@CustomButton
                                    port?.let { validPort ->
                                        when (useProxy) {
                                            "SOCKS5" -> add(currentServer, validPort, TdApi.ProxyTypeSocks5(username, password))
                                            "HTTP" -> add(currentServer, validPort, TdApi.ProxyTypeHttp(username, password, false))
                                            "MTPROTO" -> {
                                                val hexSecret = MtprotoSecretUtils.toHexSecret(password) ?: return@let
                                                add(
                                                    currentServer,
                                                    validPort,
                                                    TdApi.ProxyTypeMtproto(hexSecret)
                                                )
                                            }
                                        }
                                    }
                                },
                                text = stringResource(id = R.string.Add),
                                color = if (isSubmitting) Color(0xFF404953) else Color(0xFF2397D3),
                                enabled = !isSubmitting,
                                modifier = Modifier.align(Alignment.Center)
                            )
                        }
                    }
                }
                item {
                    Spacer(modifier = Modifier.height(50.dp))
                }
            }
        }
    }
}
