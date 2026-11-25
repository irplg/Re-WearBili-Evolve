package cn.spacexc.wearbili.remake.app.settings.playback

import AutoSizedBiliTextIcon
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import kotlinx.coroutines.launch
import cn.spacexc.wearbili.remake.app.settings.LocalConfiguration
import cn.spacexc.wearbili.remake.app.settings.SettingsManager
import cn.spacexc.wearbili.remake.common.ui.BilibiliPink
import cn.spacexc.wearbili.remake.common.ui.Card
import cn.spacexc.wearbili.remake.common.ui.Switch
import cn.spacexc.wearbili.remake.common.ui.TitleBackground
import cn.spacexc.wearbili.remake.common.ui.isRound
import cn.spacexc.wearbili.remake.common.ui.theme.wearbiliFontFamily
import cn.spacexc.wearbili.remake.common.ui.titleBackgroundHorizontalPadding
import cn.spacexc.wearbili.remake.proto.settings.VideoDecoder
import cn.spacexc.wearbili.remake.proto.settings.copy

/**
 * 播放设置
 *
 * 控制打开视频时的行为、解码方式与播放性能策略。
 */
@kotlinx.serialization.Serializable
object PlaybackSettingsScreen

@Composable
fun PlaybackSettingsScreen(navController: NavController) {
    val configuration = LocalConfiguration.current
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
            AutoSizedBiliTextIcon(
                icon = "EAF7",
                modifier = Modifier.size(26.dp),
                defaultSize = 26.sp
            )
            Text(
                text = "播放设置",
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp,
                fontFamily = wearbiliFontFamily,
                modifier = Modifier.fillMaxWidth(),
                textAlign = if (isRound()) TextAlign.Center else TextAlign.Start
            )
            Text(
                text = "打开视频时怎么播、用什么解码",
                color = Color.White,
                fontWeight = FontWeight.Normal,
                fontSize = 11.sp,
                fontFamily = wearbiliFontFamily,
                modifier = Modifier
                    .fillMaxWidth()
                    .alpha(0.7f),
                textAlign = if (isRound()) TextAlign.Center else TextAlign.Start
            )

            SettingsSwitchCard(
                title = "进入时自动播放",
                description = if (configuration.autoPlay) {
                    "打开视频后立即开始播放"
                } else {
                    "停在首帧，点击播放键后才开始"
                },
                isOn = configuration.autoPlay
            ) { enabled ->
                scope.launch {
                    SettingsManager.updateConfiguration {
                        copy { autoPlay = enabled }
                    }
                }
            }

            SettingsSwitchCard(
                title = "详情页内播放",
                description = if (!configuration.disableInlinePlayback) {
                    "点封面直接在详情页里播放，不用跳转"
                } else {
                    "详情页只显示封面，需跳转播放器才能看"
                },
                isOn = !configuration.disableInlinePlayback
            ) { enabled ->
                scope.launch {
                    SettingsManager.updateConfiguration {
                        copy { disableInlinePlayback = !enabled }
                    }
                }
            }

            SettingsOptionCard(
                title = "解码方式",
                description = if (configuration.videoDecoder == VideoDecoder.Hardware) {
                    "硬件解码更省电，个别视频花屏时可换软解"
                } else {
                    "软件解码兼容性更好，但更耗电"
                },
                options = listOf("硬件解码", "软件解码"),
                selectedIndex = if (configuration.videoDecoder == VideoDecoder.Hardware) 0 else 1
            ) { index ->
                scope.launch {
                    SettingsManager.updateConfiguration {
                        copy {
                            videoDecoder =
                                if (index == 0) VideoDecoder.Hardware else VideoDecoder.Software
                        }
                    }
                }
            }

            SettingsSwitchCard(
                title = "低性能播放",
                description = "允许跳帧并限制到 24 帧，减轻手表压力",
                isOn = configuration.isVideoLowPerformance
            ) { enabled ->
                scope.launch {
                    SettingsManager.updateConfiguration {
                        copy { isVideoLowPerformance = enabled }
                    }
                }
            }

            SettingsOptionCard(
                title = "缓存下载线程数",
                description = "线程越多下载越快，也更耗电；对不支持分段的线路会自动退回单线程",
                options = listOf("1", "2", "4", "8"),
                selectedIndex = when (configuration.downloadThreads) {
                    1 -> 0
                    2 -> 1
                    8 -> 3
                    else -> 2
                }
            ) { index ->
                val threads = listOf(1, 2, 4, 8)[index]
                scope.launch {
                    SettingsManager.updateConfiguration {
                        copy { downloadThreads = threads }
                    }
                }
            }

            Text(
                text = "解码方式与低性能播放在下次打开视频时生效。\n如果播放卡顿、声音画面不同步，可以先试试切换解码方式。",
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
private fun SettingsSwitchCard(
    title: String,
    description: String,
    isOn: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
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
                    text = title,
                    color = Color.White,
                    fontWeight = FontWeight.Medium,
                    fontSize = 13.sp,
                    fontFamily = wearbiliFontFamily
                )
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = description,
                    color = Color.White,
                    fontWeight = FontWeight.Normal,
                    fontSize = 9.sp,
                    fontFamily = wearbiliFontFamily,
                    modifier = Modifier.alpha(0.7f)
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Switch(isOn = isOn, onValueChanged = onCheckedChange)
        }
    }
}

@Composable
private fun SettingsOptionCard(
    title: String,
    description: String,
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        isClickEnabled = false,
        innerPaddingValues = PaddingValues(12.dp),
        fillMaxSize = false
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = title,
                color = Color.White,
                fontWeight = FontWeight.Medium,
                fontSize = 13.sp,
                fontFamily = wearbiliFontFamily
            )
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = description,
                color = Color.White,
                fontWeight = FontWeight.Normal,
                fontSize = 9.sp,
                fontFamily = wearbiliFontFamily,
                modifier = Modifier.alpha(0.7f)
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                options.forEachIndexed { index, option ->
                    val isSelected = index == selectedIndex
                    Text(
                        text = option,
                        color = Color.White,
                        fontWeight = if (isSelected) FontWeight.Medium else FontWeight.Normal,
                        fontSize = 10.sp,
                        fontFamily = wearbiliFontFamily,
                        modifier = Modifier
                            .clip(RoundedCornerShape(20.dp))
                            .background(
                                if (isSelected) BilibiliPink else Color.White.copy(alpha = 0.12f)
                            )
                            .clickable { onSelect(index) }
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }
        }
    }
}
