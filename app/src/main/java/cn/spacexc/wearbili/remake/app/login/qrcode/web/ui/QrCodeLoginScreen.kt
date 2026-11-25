package cn.spacexc.wearbili.remake.app.login.qrcode.web.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavController
import cn.spacexc.wearbili.remake.R
import cn.spacexc.wearbili.remake.app.main.ui.HomeScreen
import cn.spacexc.wearbili.remake.app.splash.ui.SplashScreen
import cn.spacexc.wearbili.remake.common.ui.BilibiliPink
import cn.spacexc.wearbili.remake.common.ui.Card
import cn.spacexc.wearbili.remake.common.ui.TitleBackground
import cn.spacexc.wearbili.remake.common.ui.rememberMutableInteractionSource
import cn.spacexc.wearbili.remake.common.ui.theme.wearbiliFontFamily
import kotlinx.coroutines.launch

/**
 * Created by XC-Qan on 2023/4/2.
 * I'm very cute so please be nice to my code!
 * 给！爷！写！注！释！
 * 给！爷！写！注！释！
 * 给！爷！写！注！释！
 */

@kotlinx.serialization.Serializable
object QrCodeLoginScreen

@Composable
fun LoginScreen(
    viewModel: QrCodeLoginViewModel = hiltViewModel(),
    navController: NavController
) {
    val context = LocalContext.current
    TitleBackground(
        navController = navController,
        title = "登录",
        onRetry = { /*TODO*/ },
        //登录页右上角不再显示时间/音频胶囊
        isTimeShowing = false,
        onBack = {
            if (navController.previousBackStackEntry != null) {
                navController.navigateUp()
            } else {
                //未登录也能使用：记下游客选择，之后启动不再拦登录页
                viewModel.enableGuestMode()
                navController.navigate(HomeScreen(null)) {
                    popUpTo(0)
                }
            }
        }
    ) {
        var job = remember {
            viewModel.viewModelScope.launch {
                viewModel.startLogin {
                    navController.navigate(SplashScreen) {
                        popUpTo(0)
                    }
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    //.aspectRatio(1f)
                    .fillMaxSize(0.7f)
                    .aspectRatio(1f)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color.White)
                    .padding(4.dp)
            ) {
                Crossfade(targetState = viewModel.screenState.currentLoginStatus, label = "") {
                    when (it) {
                        QrCodeLoginStatus.Loading, QrCodeLoginStatus.GettingKey -> {
                            Image(
                                painter = painterResource(id = R.drawable.img_loading_2233),
                                contentDescription = "加载中...",
                                modifier = Modifier
                                    .fillMaxSize()
                            )
                        }

                        QrCodeLoginStatus.Failed, QrCodeLoginStatus.Timeout, QrCodeLoginStatus.FailedGettingKey -> {
                            Image(
                                painter = painterResource(id = R.drawable.img_loading_2233_error),
                                contentDescription = "加载失败",
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clickable(
                                        interactionSource = rememberMutableInteractionSource(),
                                        indication = null
                                    ) {
                                        job.cancel()
                                        job = viewModel.viewModelScope.launch {
                                            viewModel.startLogin {
                                                navController.navigate(SplashScreen) {
                                                    popUpTo(0)
                                                }
                                            }
                                        }
                                    }
                            )
                        }

                        QrCodeLoginStatus.Pending, QrCodeLoginStatus.Waiting -> {
                            viewModel.screenState.qrCodeBitmap?.let { bitmap ->
                                Image(
                                    bitmap = bitmap,
                                    contentDescription = "登录二维码",
                                    contentScale = ContentScale.FillBounds,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(6.dp)
                                        .clickable(
                                            interactionSource = rememberMutableInteractionSource(),
                                            indication = null
                                        ) {
                                            job.cancel()
                                            job = viewModel.viewModelScope.launch {
                                                viewModel.startLogin {
                                                    navController.navigate(SplashScreen) {
                                                        popUpTo(0)
                                                    }
                                                }
                                            }
                                        }
                                )
                            }
                        }

                        QrCodeLoginStatus.Success -> {
                            Text(text = "登录成功")
                        }
                    }
                }

            }
            Crossfade(targetState = viewModel.screenState.currentLoginStatus, label = "") {
                when (it) {
                    QrCodeLoginStatus.Loading -> {
                        Text(
                            text = "二维码加载中",
                            modifier = Modifier.fillMaxWidth(),
                            textAlign = TextAlign.Center
                        )
                    }

                    QrCodeLoginStatus.Failed -> {
                        Text(
                            text = "加载失败啦",
                            modifier = Modifier.fillMaxWidth(),
                            textAlign = TextAlign.Center
                        )
                    }

                    QrCodeLoginStatus.Timeout -> {
                        Text(
                            text = "二维码失效啦",
                            modifier = Modifier.fillMaxWidth(),
                            textAlign = TextAlign.Center
                        )
                    }

                    QrCodeLoginStatus.Pending -> {
                        Text(
                            text = "使用手机客户端扫描二维码",
                            modifier = Modifier.fillMaxWidth(),
                            textAlign = TextAlign.Center
                        )
                    }

                    QrCodeLoginStatus.Waiting -> {
                        Text(
                            text = "请在手机上轻触确认",
                            modifier = Modifier.fillMaxWidth(),
                            textAlign = TextAlign.Center
                        )
                    }

                    QrCodeLoginStatus.Success -> {
                        Text(
                            text = "登录成功",
                            modifier = Modifier.fillMaxWidth(),
                            textAlign = TextAlign.Center
                        )
                    }

                    QrCodeLoginStatus.FailedGettingKey -> {
                        Text(
                            text = "跳转失败, 点击重新登录",
                            modifier = Modifier.fillMaxWidth(),
                            textAlign = TextAlign.Center
                        )
                    }

                    QrCodeLoginStatus.GettingKey -> {
                        Text(
                            text = "登录成功, 正在跳转",
                            modifier = Modifier.fillMaxWidth(),
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }

            //扫码之外的另一条路：把剪贴板里的 Cookie 直接写进登录态
            Card(
                modifier = Modifier.fillMaxWidth(),
                innerPaddingValues = PaddingValues(vertical = 9.dp),
                fillMaxSize = false,
                backgroundColor = BilibiliPink,
                isGradient = false,
                borderColor = BilibiliPink,
                onClick = {
                    viewModel.loginWithCookie(readClipboardCookie(context)) {
                        navController.navigate(SplashScreen) {
                            popUpTo(0)
                        }
                    }
                }
            ) {
                Text(
                    text = "导入 Cookie 登录",
                    color = Color.White,
                    fontWeight = FontWeight.Medium,
                    fontSize = 12.sp,
                    fontFamily = wearbiliFontFamily,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            viewModel.importMessage?.let {
                Text(
                    text = it,
                    color = Color.White,
                    fontWeight = FontWeight.Medium,
                    fontSize = 9.sp,
                    fontFamily = wearbiliFontFamily,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .alpha(0.9f)
                )
            }

            Text(
                text = "未登录也可以看视频，返回即可退出登录页",
                color = Color.White,
                fontWeight = FontWeight.Normal,
                fontSize = 9.sp,
                fontFamily = wearbiliFontFamily,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .alpha(0.6f)
            )
        }
    }
}

private fun readClipboardCookie(context: Context): String {
    val manager = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    val clip = manager.primaryClip ?: return ""
    if (clip.itemCount == 0) return ""
    return clip.getItemAt(0).coerceToText(context)?.toString().orEmpty()
}