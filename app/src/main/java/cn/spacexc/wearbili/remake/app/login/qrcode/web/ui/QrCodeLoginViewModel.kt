package cn.spacexc.wearbili.remake.app.login.qrcode.web.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.asImageBitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import cn.spacexc.bilibilisdk.data.DataManager
import cn.spacexc.wearbili.common.domain.log.logd
import cn.spacexc.wearbili.common.domain.qrcode.QRCodeUtil
import cn.spacexc.wearbili.remake.app.login.qrcode.web.domain.remote.qrcode.QrCodeKey
import cn.spacexc.wearbili.remake.app.login.qrcode.web.domain.remote.state.QrCodeScanState
import cn.spacexc.wearbili.remake.common.networking.CookiesManager
import cn.spacexc.wearbili.remake.common.networking.KtorNetworkUtils
import cn.spacexc.wearbili.remake.common.networking.NetworkResponse
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

/**
 * Created by XC-Qan on 2023/4/2.
 * I'm very cute so please be nice to my code!
 * 给！爷！写！注！释！
 * 给！爷！写！注！释！
 * 给！爷！写！注！释！
 */

@HiltViewModel
class QrCodeLoginViewModel @Inject constructor(
    private val networkUtils: KtorNetworkUtils,
    private val qrCodeUtil: QRCodeUtil,
    private val dataManager: DataManager,
    private val cookiesManager: CookiesManager
) : ViewModel() {

    /** 选择“暂不登录”，后续启动直接以游客身份进入首页 */
    fun enableGuestMode() {
        viewModelScope.launch {
            dataManager.saveString("guest_mode", "true")
        }
    }

    /** 登录成功后关闭游客模式标记 */
    private suspend fun disableGuestMode() {
        dataManager.saveString("guest_mode", "false")
    }

    /** 导入 Cookie 的结果提示 */
    var importMessage by mutableStateOf<String?>(null)
        private set

    /**
     * 用剪贴板里的 Cookie 直接登录，跳过扫码
     */
    fun loginWithCookie(cookieString: String, onSuccess: () -> Unit) {
        if (cookieString.isBlank()) {
            importMessage = "剪贴板里没有内容"
            return
        }
        viewModelScope.launch {
            val uid = withContext(Dispatchers.IO) {
                cookiesManager.importCookieString(cookieString)
            }
            if (uid == null) {
                importMessage = "Cookie 无效，需包含 SESSDATA 与 DedeUserID"
            } else {
                importMessage = null
                disableGuestMode()
                onSuccess()
            }
        }
    }
    var screenState by mutableStateOf(
        QrCodeLoginScreenState(
            qrCodeBitmap = null,
            currentLoginStatus = QrCodeLoginStatus.Loading
        )
    )

    suspend fun startLogin(onFinishedLogin: () -> Unit) {
        screenState = screenState.copy(currentLoginStatus = QrCodeLoginStatus.Loading)
        //val qrCode = networkUtils.get<QrCode>("https://passport.bilibili.com/qrcode/getLoginUrl")
        val qrCode: NetworkResponse<QrCodeKey> =
            networkUtils.get("https://passport.bilibili.com/x/passport-login/web/qrcode/generate")
        if (qrCode.code != 0) {
            screenState = screenState.copy(currentLoginStatus = QrCodeLoginStatus.Failed)
            return
        }
        val qrCodeKey = qrCode.data?.data?.qrcodeKey
        val url = qrCode.data?.data?.url
        val bitmap = qrCodeUtil.createQRCodeBitmap(
            url, 512, 512,
            cn.spacexc.wearbili.common.domain.qrcode.ERROR_CORRECTION_M
        )
        screenState = screenState.copy(
            qrCodeBitmap = bitmap?.asImageBitmap(),
            currentLoginStatus = QrCodeLoginStatus.Pending
        )
        while (true) {
            val authState =
                networkUtils.get<QrCodeScanState>("https://passport.bilibili.com/x/passport-login/web/qrcode/poll?qrcode_key=$qrCodeKey")

            if (authState.code != 0) {
                screenState = screenState.copy(currentLoginStatus = QrCodeLoginStatus.Failed)
                return
            }
            authState.data.logd()
            if (authState.data?.data?.refreshToken.isNullOrEmpty()) {
                when (authState.data?.code) {
                    QrCodeLoginStatus.Pending.code -> {
                        screenState =
                            screenState.copy(currentLoginStatus = QrCodeLoginStatus.Pending)
                    }

                    QrCodeLoginStatus.Waiting.code -> {
                        screenState =
                            screenState.copy(currentLoginStatus = QrCodeLoginStatus.Waiting)
                    }

                    QrCodeLoginStatus.Timeout.code -> {
                        screenState =
                            screenState.copy(currentLoginStatus = QrCodeLoginStatus.Timeout)
                        break
                    }

                    else -> {}
                }
            } else {
                val refreshToken = authState.data?.data?.refreshToken
                dataManager.saveString("refreshToken", refreshToken ?: "")
                disableGuestMode()
                onFinishedLogin()
                break
            }
            delay(1500)
        }
    }
}