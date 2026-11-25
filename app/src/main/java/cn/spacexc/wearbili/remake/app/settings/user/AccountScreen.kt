package cn.spacexc.wearbili.remake.app.settings.user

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavController
import cn.spacexc.bilibilisdk.sdk.user.profile.UserProfileInfo
import cn.spacexc.bilibilisdk.sdk.user.profile.remote.info.space.UserSpaceInfo
import cn.spacexc.bilibilisdk.utils.UserUtils
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import cn.spacexc.wearbili.remake.R
import cn.spacexc.wearbili.remake.app.login.qrcode.web.ui.LoginScreen
import cn.spacexc.wearbili.remake.common.ui.Card
import cn.spacexc.wearbili.remake.common.ui.TitleBackground
import cn.spacexc.wearbili.remake.common.ui.UserAvatar
import cn.spacexc.wearbili.remake.common.ui.isRound
import cn.spacexc.wearbili.remake.common.ui.theme.wearbiliFontFamily
import cn.spacexc.wearbili.remake.common.ui.titleBackgroundHorizontalPadding
import javax.inject.Inject

/**
 * 账户页
 *
 * 展示当前登录账号，并提供 Cookie 相关功能入口。
 * 未登录时直接显示登录界面，不再展示空白的账户信息。
 */
@kotlinx.serialization.Serializable
object AccountScreen

@HiltViewModel
class AccountViewModel @Inject constructor() : ViewModel() {
    var uid by mutableStateOf<Long?>(null)
        private set
    var userInfo by mutableStateOf<UserSpaceInfo?>(null)
        private set

    fun load() {
        viewModelScope.launch {
            uid = UserUtils.mid()
            val mid = uid ?: return@launch
            userInfo = try {
                UserProfileInfo.getUserInfoByMid(mid).data
            } catch (e: Exception) {
                e.printStackTrace()
                null
            }
        }
    }
}

@Composable
fun AccountScreen(
    navController: NavController,
    viewModel: AccountViewModel = hiltViewModel()
) {
    // null = 正在检查登录态，false = 未登录，true = 已登录
    var isLoggedIn by remember {
        mutableStateOf<Boolean?>(null)
    }
    LaunchedEffect(key1 = Unit) {
        isLoggedIn = UserUtils.isUserLoggedIn()
    }
    LaunchedEffect(key1 = isLoggedIn) {
        if (isLoggedIn == true) viewModel.load()
    }

    when (isLoggedIn) {
        false -> {
            // 未登录：账户页直接呈现登录界面（含扫码与导入 Cookie）
            LoginScreen(navController = navController)
        }

        null -> {
            // 读取登录态期间给一个占位，避免先闪一帧空白账户页
            TitleBackground(
                navController = navController,
                title = "",
                onBack = navController::navigateUp,
                onRetry = { }
            ) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "加载中…",
                        color = Color.White,
                        fontFamily = wearbiliFontFamily,
                        fontSize = 12.sp
                    )
                }
            }
        }

        true -> {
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
                    Text(
                        text = "账户",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 22.sp,
                        fontFamily = wearbiliFontFamily,
                        modifier = Modifier.fillMaxWidth(),
                        textAlign = if (isRound()) TextAlign.Center else TextAlign.Start
                    )
                    Text(
                        text = "当前登录的账号与登录凭证",
                        color = Color.White,
                        fontWeight = FontWeight.Normal,
                        fontSize = 11.sp,
                        fontFamily = wearbiliFontFamily,
                        modifier = Modifier
                            .fillMaxWidth()
                            .alpha(0.7f),
                        textAlign = if (isRound()) TextAlign.Center else TextAlign.Start
                    )

                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        innerPaddingValues = PaddingValues(10.dp),
                        fillMaxSize = false,
                        onClick = {
                            navController.navigate(SwitchUserScreen)
                        }
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            UserAvatar(
                                avatar = viewModel.userInfo?.data?.face ?: "",
                                pendant = viewModel.userInfo?.data?.pendant?.imageEnhanceFrame ?: "",
                                size = DpSize(34.dp, 34.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = viewModel.userInfo?.data?.name
                                        ?: if (viewModel.uid == null) "未登录" else "加载中…",
                                    color = Color.White,
                                    fontWeight = FontWeight.Medium,
                                    fontSize = 12.sp,
                                    fontFamily = wearbiliFontFamily
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = viewModel.uid?.let { "UID: $it" } ?: "点击登录或切换账号",
                                    color = Color.White,
                                    fontWeight = FontWeight.Normal,
                                    fontSize = 9.sp,
                                    fontFamily = wearbiliFontFamily,
                                    modifier = Modifier.alpha(0.7f)
                                )
                            }
                        }
                    }

                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        innerPaddingValues = PaddingValues(12.dp),
                        fillMaxSize = false,
                        onClick = {
                            navController.navigate(CookieScreen)
                        }
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                painter = painterResource(id = R.drawable.icon_cookie),
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Cookie",
                                    color = Color.White,
                                    fontWeight = FontWeight.Medium,
                                    fontSize = 13.sp,
                                    fontFamily = wearbiliFontFamily
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = "查看登录 Cookie，可导出到剪贴板",
                                    color = Color.White,
                                    fontWeight = FontWeight.Normal,
                                    fontSize = 9.sp,
                                    fontFamily = wearbiliFontFamily,
                                    modifier = Modifier.alpha(0.7f)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
