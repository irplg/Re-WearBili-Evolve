package cn.spacexc.wearbili.remake.app.settings.qqgroup

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import cn.spacexc.wearbili.remake.R
import cn.spacexc.wearbili.remake.common.ui.Card
import cn.spacexc.wearbili.remake.common.ui.TitleBackground
import cn.spacexc.wearbili.remake.common.ui.isRound
import cn.spacexc.wearbili.remake.common.ui.theme.wearbiliFontFamily
import cn.spacexc.wearbili.remake.common.ui.titleBackgroundHorizontalPadding

/**
 * QQ 群信息页
 *
 * 展示群头像、群名、群号与入群二维码，
 * 点击群号可复制，点击二维码可放大以便扫码。
 */

@kotlinx.serialization.Serializable
object QqGroupScreen

private const val QQ_GROUP_NAME = "彳亍的🐷窝"
private const val QQ_GROUP_NUMBER = "1125993222"

@Composable
fun QqGroupScreen(navController: NavController) {
    val context = LocalContext.current
    var isZoomed by remember {
        mutableStateOf(false)
    }

    TitleBackground(
        navController = navController,
        title = "",
        onBack = navController::navigateUp,
        onRetry = { }
    ) {
        if (isZoomed) {
            // 放大模式：白底铺满，二维码最大化，点击任意处退出
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.White)
                    .clickable { isZoomed = false },
                contentAlignment = Alignment.Center
            ) {
                Image(
                    painter = painterResource(id = R.drawable.qq_group_qr),
                    contentDescription = "QQ 群二维码",
                    modifier = Modifier.fillMaxWidth(0.96f)
                )
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = titleBackgroundHorizontalPadding(), vertical = 8.dp),
                horizontalAlignment = if (isRound()) Alignment.CenterHorizontally else Alignment.Start,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "QQ 群",
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp,
                    fontFamily = wearbiliFontFamily,
                    modifier = Modifier.fillMaxWidth(),
                    textAlign = if (isRound()) TextAlign.Center else TextAlign.Start
                )
                Text(
                    text = "加入交流群，反馈问题与建议",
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
                    innerPaddingValues = PaddingValues(10.dp),
                    fillMaxSize = false
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.qq_group_avatar),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(46.dp)
                                .clip(CircleShape)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = QQ_GROUP_NAME,
                                color = Color.White,
                                fontWeight = FontWeight.Medium,
                                fontSize = 14.sp,
                                fontFamily = wearbiliFontFamily,
                                maxLines = 1
                            )
                            Spacer(modifier = Modifier.height(3.dp))
                            Text(
                                text = "群号 $QQ_GROUP_NUMBER",
                                color = Color.White,
                                fontWeight = FontWeight.Normal,
                                fontSize = 10.sp,
                                fontFamily = wearbiliFontFamily,
                                modifier = Modifier
                                    .alpha(0.7f)
                                    .clickable {
                                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                        clipboard.setPrimaryClip(
                                            ClipData.newPlainText("QQ 群号", QQ_GROUP_NUMBER)
                                        )
                                        Toast.makeText(context, "群号已复制", Toast.LENGTH_SHORT).show()
                                    }
                            )
                        }
                    }
                }

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    isClickEnabled = true,
                    onClick = { isZoomed = true },
                    innerPaddingValues = PaddingValues(6.dp),
                    fillMaxSize = false
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.qq_group_qr),
                        contentDescription = "QQ 群二维码",
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(6.dp))
                    )
                }

                Text(
                    text = "扫一扫二维码，加入群聊\n点击二维码可放大，点击群号可复制",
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
}
