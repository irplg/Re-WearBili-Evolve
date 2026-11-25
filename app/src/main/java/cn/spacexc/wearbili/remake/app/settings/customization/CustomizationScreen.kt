package cn.spacexc.wearbili.remake.app.settings.customization

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import cn.spacexc.wearbili.remake.app.settings.LocalConfiguration
import cn.spacexc.wearbili.remake.app.settings.SettingsManager
import cn.spacexc.wearbili.remake.common.ui.Card
import cn.spacexc.wearbili.remake.common.ui.Switch
import cn.spacexc.wearbili.remake.common.ui.TitleBackground
import cn.spacexc.wearbili.remake.common.ui.isRound
import cn.spacexc.wearbili.remake.common.ui.theme.wearbiliFontFamily
import cn.spacexc.wearbili.remake.common.ui.titleBackgroundHorizontalPadding
import cn.spacexc.wearbili.remake.proto.settings.Theme
import cn.spacexc.wearbili.remake.proto.settings.copy
import kotlinx.coroutines.launch

/**
 * 个性化
 *
 * 外观相关的开关：封面取色与背景光晕。
 */
@kotlinx.serialization.Serializable
object CustomizationScreen

@Composable
fun CustomizationScreen(navController: NavController) {
    val configuration = LocalConfiguration.current
    val currentCustomization = configuration.customization
    val isCoverColorEnabled = currentCustomization.videoCoverColorAbsorb
    val isGlowEnabled = currentCustomization.theme != Theme.Black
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
            Text(
                text = "个性化",
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp,
                fontFamily = wearbiliFontFamily,
                modifier = Modifier.fillMaxWidth(),
                textAlign = if (isRound()) TextAlign.Center else TextAlign.Start
            )
            Text(
                text = "调整界面的外观与氛围",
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
                            text = "封面取色",
                            color = Color.White,
                            fontWeight = FontWeight.Medium,
                            fontSize = 13.sp,
                            fontFamily = wearbiliFontFamily
                        )
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = "视频详情页的标题背景随封面主色调变化",
                            color = Color.White,
                            fontWeight = FontWeight.Normal,
                            fontSize = 9.sp,
                            fontFamily = wearbiliFontFamily,
                            modifier = Modifier.alpha(0.7f)
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Switch(isOn = isCoverColorEnabled) { enabled ->
                        scope.launch {
                            SettingsManager.updateConfiguration {
                                copy {
                                    customization = currentCustomization.copy {
                                        videoCoverColorAbsorb = enabled
                                    }
                                }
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
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "背景光晕",
                            color = Color.White,
                            fontWeight = FontWeight.Medium,
                            fontSize = 13.sp,
                            fontFamily = wearbiliFontFamily
                        )
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = "关闭后使用纯黑背景，更省电也更纯粹",
                            color = Color.White,
                            fontWeight = FontWeight.Normal,
                            fontSize = 9.sp,
                            fontFamily = wearbiliFontFamily,
                            modifier = Modifier.alpha(0.7f)
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Switch(isOn = isGlowEnabled) { enabled ->
                        scope.launch {
                            SettingsManager.updateConfiguration {
                                copy {
                                    customization = currentCustomization.copy {
                                        theme = if (enabled) Theme.Light else Theme.Black
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Text(
                text = "关闭背景光晕后，页面顶部的粉色光效不再绘制，界面会变成纯黑色。\n开关为即时生效，无需重启应用。",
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
