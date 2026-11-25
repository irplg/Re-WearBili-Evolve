package cn.spacexc.wearbili.remake.app.settings.user

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavController
import cn.spacexc.wearbili.remake.R
import cn.spacexc.wearbili.remake.app.splash.ui.SplashScreen
import cn.spacexc.wearbili.remake.common.networking.CookiesManager
import cn.spacexc.wearbili.remake.common.ui.BilibiliPink
import cn.spacexc.wearbili.remake.common.ui.Card
import cn.spacexc.wearbili.remake.common.ui.TitleBackground
import cn.spacexc.wearbili.remake.common.ui.isRound
import cn.spacexc.wearbili.remake.common.ui.theme.wearbiliFontFamily
import cn.spacexc.wearbili.remake.common.ui.titleBackgroundHorizontalPadding
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

/**
 * 登录 Cookie 页
 *
 * 展示当前账号的完整 Cookie，并支持导出到剪贴板 / 从剪贴板导入登录。
 */
@kotlinx.serialization.Serializable
object CookieScreen

@HiltViewModel
class CookieViewModel @Inject constructor(
    private val cookiesManager: CookiesManager
) : ViewModel() {
    var cookieText by mutableStateOf("")
        private set
    var isLoaded by mutableStateOf(false)
        private set
    var message by mutableStateOf<String?>(null)
        private set

    fun load() {
        viewModelScope.launch {
            cookieText = withContext(Dispatchers.IO) {
                cookiesManager.exportCookieString()
            }
            isLoaded = true
        }
    }

    fun clearMessage() {
        message = null
    }

    /**
     * 用剪贴板里的 Cookie 登录
     * @param onSuccess 导入成功后的回调，参数为对应 mid
     */
    fun loginWithCookieString(cookieString: String, onSuccess: () -> Unit) {
        if (cookieString.isBlank()) {
            message = "剪贴板里没有内容"
            return
        }
        viewModelScope.launch {
            val uid = withContext(Dispatchers.IO) {
                cookiesManager.importCookieString(cookieString)
            }
            when {
                uid == null -> message = "Cookie 无效，需包含 SESSDATA 与 DedeUserID"
                else -> {
                    cookieText = withContext(Dispatchers.IO) {
                        cookiesManager.exportCookieString()
                    }
                    message = "登录成功，UID: $uid"
                    onSuccess()
                }
            }
        }
    }
}

@Composable
fun CookieScreen(
    navController: NavController,
    viewModel: CookieViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var buttonText by remember { mutableStateOf("导出 Cookie") }
    var hasCopied by remember { mutableStateOf(false) }

    LaunchedEffect(key1 = Unit) {
        viewModel.load()
    }

    TitleBackground(
        navController = navController,
        title = "",
        onBack = navController::navigateUp,
        onRetry = { }
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = titleBackgroundHorizontalPadding(), vertical = 8.dp),
            horizontalAlignment = if (isRound()) Alignment.CenterHorizontally else Alignment.Start,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    painter = painterResource(id = R.drawable.icon_cookie),
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "登录 Cookie",
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp,
                    fontFamily = wearbiliFontFamily
                )
            }
            Text(
                text = "Cookie 等同于账号密码，请勿分享给他人",
                color = Color.White,
                fontWeight = FontWeight.Normal,
                fontSize = 9.sp,
                fontFamily = wearbiliFontFamily,
                modifier = Modifier
                    .fillMaxWidth()
                    .alpha(0.7f),
                textAlign = if (isRound()) TextAlign.Center else TextAlign.Start
            )

            Card(
                modifier = Modifier.fillMaxWidth(),
                isClickEnabled = false,
                innerPaddingValues = PaddingValues(10.dp),
                fillMaxSize = false
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "当前登录的 Cookie",
                        color = Color.White,
                        fontWeight = FontWeight.Medium,
                        fontSize = 11.sp,
                        fontFamily = wearbiliFontFamily
                    )
                    Spacer(modifier = Modifier.height(5.dp))
                    Text(
                        text = when {
                            !viewModel.isLoaded -> "读取中…"
                            viewModel.cookieText.isEmpty() -> "当前未登录，没有可导出的 Cookie"
                            else -> viewModel.cookieText
                        },
                        color = Color.White,
                        fontWeight = FontWeight.Normal,
                        fontSize = 8.sp,
                        lineHeight = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        modifier = Modifier
                            .fillMaxWidth()
                            .alpha(0.85f)
                    )
                }
            }

            //主操作：导出并复制到剪贴板
            Card(
                modifier = Modifier.fillMaxWidth(),
                innerPaddingValues = PaddingValues(vertical = 10.dp),
                fillMaxSize = false,
                backgroundColor = BilibiliPink,
                isGradient = false,
                borderColor = BilibiliPink,
                onClick = {
                    val cookie = viewModel.cookieText
                    if (cookie.isEmpty()) {
                        buttonText = "没有可导出的 Cookie"
                    } else {
                        copyToClipboard(context, cookie)
                        hasCopied = true
                        buttonText = "已复制到剪贴板"
                        scope.launch {
                            kotlinx.coroutines.delay(2000)
                            buttonText = "导出 Cookie"
                        }
                    }
                }
            ) {
                Text(
                    text = buttonText,
                    color = Color.White,
                    fontWeight = FontWeight.Medium,
                    fontSize = 12.sp,
                    fontFamily = wearbiliFontFamily,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            //次操作：把剪贴板里的 Cookie 写回本机登录态
            Card(
                modifier = Modifier.fillMaxWidth(),
                innerPaddingValues = PaddingValues(vertical = 10.dp),
                fillMaxSize = false,
                onClick = {
                    viewModel.loginWithCookieString(readClipboard(context)) {
                        navController.navigate(SplashScreen) {
                            popUpTo(0)
                        }
                    }
                }
            ) {
                Text(
                    text = "从剪贴板导入登录",
                    color = Color.White,
                    fontWeight = FontWeight.Medium,
                    fontSize = 12.sp,
                    fontFamily = wearbiliFontFamily,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Text(
                text = if (hasCopied) "已复制，可粘贴到其他设备或客户端" else "导出后可粘贴到其他设备，导入时会覆盖当前账号的登录凭证",
                color = Color.White,
                fontWeight = FontWeight.Normal,
                fontSize = 9.sp,
                fontFamily = wearbiliFontFamily,
                modifier = Modifier
                    .fillMaxWidth()
                    .alpha(0.6f),
                textAlign = if (isRound()) TextAlign.Center else TextAlign.Start
            )
            viewModel.message?.let {
                Text(
                    text = it,
                    color = Color.White,
                    fontWeight = FontWeight.Medium,
                    fontSize = 9.sp,
                    fontFamily = wearbiliFontFamily,
                    modifier = Modifier
                        .fillMaxWidth()
                        .alpha(0.9f),
                    textAlign = if (isRound()) TextAlign.Center else TextAlign.Start
                )
            }
        }
    }
}

private fun copyToClipboard(context: Context, text: String) {
    val manager = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    manager.setPrimaryClip(ClipData.newPlainText("bilibili_cookie", text))
}

private fun readClipboard(context: Context): String {
    val manager = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    val clip = manager.primaryClip ?: return ""
    if (clip.itemCount == 0) return ""
    return clip.getItemAt(0).coerceToText(context)?.toString().orEmpty()
}
