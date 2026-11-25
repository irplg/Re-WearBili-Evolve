package cn.spacexc.wearbili.remake.app.video.action.coin.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavController
import cn.spacexc.bilibilisdk.sdk.video.action.VideoAction
import cn.spacexc.wearbili.remake.common.ToastUtils
import cn.spacexc.wearbili.remake.common.UIState
import kotlinx.coroutines.launch

class CoinViewModel : ViewModel() {
    var uiState: UIState by mutableStateOf(UIState.Success)

    /** 投币成功标记，页面据此返回详情页 */
    var isCoinedSuccessfully by mutableStateOf(false)
        private set

    fun coin(count: Int, videoIdType: String, videoId: String, navController: NavController) {
        if (uiState == UIState.Loading) return
        viewModelScope.launch {
            uiState = UIState.Loading
            val response = VideoAction.coinVideo(videoIdType, videoId, count)
            uiState = UIState.Success
            if (response.code != 0) {
                ToastUtils.showText(response.message ?: "投币失败了！")
            } else {
                isCoinedSuccessfully = true
            }
        }
    }
}
