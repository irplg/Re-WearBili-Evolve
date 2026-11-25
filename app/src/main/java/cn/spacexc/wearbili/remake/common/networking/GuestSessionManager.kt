package cn.spacexc.wearbili.remake.common.networking

import com.google.gson.annotations.SerializedName
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 游客身份（设备指纹）管理
 *
 * 未登录访问 B 站接口时，请求必须带上 buvid3 / buvid4 这类设备标识，
 * 否则会被判定为无设备信息的异常流量直接风控（-352 / -10403），
 * 表现为首页推荐空白、视频详情或播放地址取不到。
 *
 * 这里通过公开的 finger/spi 接口领取游客标识，并作为游客 Cookie 持久化，
 * 之后所有请求都会自动携带（见 CookiesManager.get）。
 */
@Singleton
class GuestSessionManager @Inject constructor(
    private val networkUtils: KtorNetworkUtils,
    private val cookiesManager: CookiesManager
) {
    private val mutex = Mutex()
    private var isInitialized = false

    /**
     * 确保游客标识可用
     * @param force 为 true 时忽略本地已有的标识，重新领取
     * @return 是否成功拿到游客标识
     */
    suspend fun ensureGuestIdentity(force: Boolean = false): Boolean = mutex.withLock {
        if (!force) {
            if (isInitialized || cookiesManager.hasGuestIdentity()) {
                isInitialized = true
                return@withLock true
            }
        }
        val response = try {
            networkUtils.get<GuestFingerprintResponse>(GUEST_FINGERPRINT_API)
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
        val fingerprint = response?.data?.data
        if (response?.code == 0 && fingerprint != null) {
            fingerprint.buvid3?.takeIf { it.isNotBlank() }?.let {
                cookiesManager.saveGuestCookie("buvid3", it)
            }
            fingerprint.buvid4?.takeIf { it.isNotBlank() }?.let {
                cookiesManager.saveGuestCookie("buvid4", it)
            }
        }
        isInitialized = cookiesManager.hasGuestIdentity()
        isInitialized
    }

    companion object {
        /** 游客设备指纹（buvid3 / buvid4）领取接口，无需登录 */
        private const val GUEST_FINGERPRINT_API =
            "https://api.bilibili.com/x/frontend/finger/spi"
    }
}

data class GuestFingerprintResponse(
    val code: Int,
    val message: String?,
    val ttl: Int?,
    val data: GuestFingerprint?
)

data class GuestFingerprint(
    @SerializedName("b_3") val buvid3: String?,
    @SerializedName("b_4") val buvid4: String?
)
