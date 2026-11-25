package cn.spacexc.wearbili.remake.app.cache.create.ui

import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForwardIos
import androidx.compose.material.icons.filled.Check
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavController
import cn.spacexc.bilibilisdk.sdk.video.info.remote.info.web.Page
import cn.spacexc.wearbili.remake.app.cache.list.CacheListScreen
import cn.spacexc.wearbili.remake.common.ToastUtils
import cn.spacexc.wearbili.remake.common.ui.Card
import cn.spacexc.wearbili.remake.common.ui.TitleBackground
import cn.spacexc.wearbili.remake.common.ui.WearBiliAnimatedVisibility
import cn.spacexc.wearbili.remake.common.ui.theme.wearbiliFontFamily
import cn.spacexc.wearbili.remake.common.ui.wearBiliAnimateDpAsState
import kotlinx.coroutines.launch

/**
 * Created by XC-Qan on 2023/9/6.
 * I'm very cute so please be nice to my code!
 * 给！爷！写！注！释！
 * 给！爷！写！注！释！
 * 给！爷！写！注！释！
 */

@kotlinx.serialization.Serializable
data class CreateNewCacheScreen(val videoBvid: String)

@Composable
fun CreateNewCacheScreen(
    viewModel: CreateNewCacheViewModel = hiltViewModel(),
    videoBvid: String,
    navController: NavController
) {
    LaunchedEffect(key1 = Unit) {
        viewModel.getVideoParts(videoBvid)
    }
    TitleBackground(
        navController = navController,
        title = "新建缓存",
        onBack = navController::navigateUp,
        uiState = viewModel.uiState,
        onRetry = {}) {
        var selectedPages by remember {
            mutableStateOf(emptyList<Page>())
        }
        // html5 平台的 playurl 只提供这两档，再高就只能走 DASH 音视频分离，手表端没法合流
        var selectedQuality by remember {
            mutableIntStateOf(32)
        }
        val localDensity = LocalDensity.current
        var confirmButtonHeight by remember {
            mutableStateOf(0.dp)
        }
        val lazyColumnButtonContentPadding by wearBiliAnimateDpAsState(
            targetValue = if (selectedPages.isNotEmpty()) confirmButtonHeight else 0.dp
        )
        LazyColumn(
            modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(
                start = 12.dp,
                end = 12.dp,
                top = 6.dp,
                bottom = 6.dp + lazyColumnButtonContentPadding
            )
        ) {
            item {
                Column(modifier = Modifier.padding(bottom = 2.dp)) {
                    Text(
                        text = "缓存清晰度",
                        fontFamily = wearbiliFontFamily,
                        fontSize = 12.sp,
                        color = Color.White,
                        modifier = Modifier.padding(start = 4.dp, bottom = 2.dp)
                    )
                    // DASH 音视频分离下载后会自动合并，高清档需登录，游客最高 480P
                    listOf(
                        listOf(80 to "1080P", 64 to "720P"),
                        listOf(32 to "480P", 16 to "360P")
                    ).forEach { row ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            row.forEach { (qn, label) ->
                                Card(
                                    modifier = Modifier.weight(1f),
                                    isHighlighted = selectedQuality == qn,
                                    onClick = { selectedQuality = qn }
                                ) {
                                    Text(
                                        text = label,
                                        fontFamily = wearbiliFontFamily,
                                        fontSize = 11.sp,
                                        color = Color.White
                                    )
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                    }
                    Text(
                        text = "音视频分离下载后自动合并，高清需登录",
                        fontFamily = wearbiliFontFamily,
                        fontSize = 9.sp,
                        color = Color.White.copy(alpha = 0.6f),
                        modifier = Modifier.padding(start = 4.dp, top = 2.dp)
                    )
                }
            }
            viewModel.videoPages.forEach { page ->
                item {
                    Card(isHighlighted = selectedPages.contains(page), onClick = {
                        val temp = selectedPages.toMutableList()
                        if (selectedPages.contains(page)) {
                            temp.remove(page)
                        } else {
                            temp.add(page)
                        }
                        selectedPages = temp
                    }) {
                        Text(text = page.part, fontFamily = wearbiliFontFamily, fontSize = 13.sp)
                    }
                }
            }
        }

        WearBiliAnimatedVisibility(
            visible = selectedPages.isNotEmpty(),
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter),
            enter = slideInVertically { it / 2 } + fadeIn(),
            exit = slideOutVertically { it / 2 } + fadeOut(),
        ) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .onSizeChanged {
                        confirmButtonHeight = with(localDensity) {
                            it.height.toDp()
                        }
                    },
                outerPaddingValues = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                innerPaddingValues = PaddingValues(12.dp),
                shape = RoundedCornerShape(30),
                onClick = {
                    viewModel.viewModelScope.launch {
                        viewModel.cacheVideos(selectedPages, selectedQuality)
                        ToastUtils.showSnackBar(
                            "缓存任务创建成功！",
                            Icons.Default.Check,
                            Icons.AutoMirrored.Default.ArrowForwardIos
                        ) {
                            navController.navigate(CacheListScreen)
                        }
                        navController.navigateUp()
                    }
                }
            ) {
                androidx.compose.material3.Text(
                    text = "确定",
                    fontSize = 13.sp,
                    fontFamily = wearbiliFontFamily,
                    color = Color.White,
                    modifier = Modifier.fillMaxWidth(),
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}