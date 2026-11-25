package cn.spacexc.wearbili.remake.app.settings.performance

import androidx.compose.foundation.Image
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import kotlinx.coroutines.launch
import cn.spacexc.wearbili.remake.R
import cn.spacexc.wearbili.remake.app.settings.LocalConfiguration
import cn.spacexc.wearbili.remake.app.settings.SettingsManager
import cn.spacexc.wearbili.remake.common.ui.Card
import cn.spacexc.wearbili.remake.common.ui.Switch
import cn.spacexc.wearbili.remake.common.ui.TitleBackground
import cn.spacexc.wearbili.remake.common.ui.isRound
import cn.spacexc.wearbili.remake.common.ui.theme.wearbiliFontFamily
import cn.spacexc.wearbili.remake.common.ui.titleBackgroundHorizontalPadding
import cn.spacexc.wearbili.remake.proto.settings.copy

/**
 * 低性能设备适配
 *
 * 开启后会关闭界面模糊、发光背景与各类动画效果，
 * 用最小的渲染开销换取最流畅的使用体验。
 */
@kotlinx.serialization.Serializable
object LowPerformanceScreen

@Composable
fun LowPerformanceScreen(navController: NavController) {
    val configuration = LocalConfiguration.current
    val isLowPerformanceEnabled = configuration.isLowPerformanceMode
    val scope = rememberCoroutineScope()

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
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Image(
                painter = painterResource(id = R.drawable.icon_low_performance),
                contentDescription = null,
                modifier = Modifier.size(28.dp)
            )
            Text(
                text = "低性能适配",
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp,
                fontFamily = wearbiliFontFamily,
                modifier = Modifier.fillMaxWidth(),
                textAlign = if (isRound()) TextAlign.Center else TextAlign.Start
            )
            Text(
                text = "为低性能手表准备的精简模式",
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
                isClickEnabled = false,
                innerPaddingValues = PaddingValues(12.dp),
                fillMaxSize = false
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "低性能设备模式",
                            color = Color.White,
                            fontWeight = FontWeight.Medium,
                            fontSize = 13.sp,
                            fontFamily = wearbiliFontFamily
                        )
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = "关闭界面模糊与动画效果",
                            color = Color.White,
                            fontWeight = FontWeight.Normal,
                            fontSize = 9.sp,
                            fontFamily = wearbiliFontFamily,
                            modifier = Modifier.alpha(0.7f)
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Switch(isOn = isLowPerformanceEnabled) { enabled ->
                        scope.launch {
                            SettingsManager.updateConfiguration {
                                copy { isLowPerformanceMode = enabled }
                            }
                        }
                    }
                }
            }

            Card(
                modifier = Modifier.fillMaxWidth(),
                isClickEnabled = false,
                innerPaddingValues = PaddingValues(12.dp),
                fillMaxSize = false
            ) {
                Column {
                    Text(
                        text = if (isLowPerformanceEnabled) "已开启，以下效果已关闭" else "开启后将关闭以下效果",
                        color = Color.White,
                        fontWeight = FontWeight.Medium,
                        fontSize = 11.sp,
                        fontFamily = wearbiliFontFamily
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    LowPerformanceEffectItem("页面转场与列表增删动画")
                    LowPerformanceEffectItem("按钮、卡片的按压缩放与渐变反馈")
                    LowPerformanceEffectItem("背景呼吸光效与圆形光晕")
                    LowPerformanceEffectItem("封面取色、模糊背景与渐变边框")
                    LowPerformanceEffectItem("播放器与音频页的模糊封面")
                }
            }

            Text(
                text = "如果你的手表运行卡顿、掉帧或发热明显，建议开启此模式。\n关闭后界面观感会有所简化，但操作与滚动会更加顺畅。",
                color = Color.White,
                fontWeight = FontWeight.Normal,
                fontSize = 9.sp,
                fontFamily = wearbiliFontFamily,
                modifier = Modifier
                    .fillMaxWidth()
                    .alpha(0.6f),
                textAlign = if (isRound()) TextAlign.Center else TextAlign.Start
            )
        }
    }
}

@Composable
private fun LowPerformanceEffectItem(text: String) {
    Row(
        modifier = Modifier.padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "·",
            color = Color.White,
            fontSize = 10.sp,
            fontFamily = wearbiliFontFamily,
            modifier = Modifier.alpha(0.6f)
        )
        Spacer(modifier = Modifier.width(5.dp))
        Text(
            text = text,
            color = Color.White,
            fontSize = 9.sp,
            fontFamily = wearbiliFontFamily,
            modifier = Modifier.alpha(0.8f)
        )
    }
}
