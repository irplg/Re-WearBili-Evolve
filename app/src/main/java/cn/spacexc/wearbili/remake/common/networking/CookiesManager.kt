package cn.spacexc.wearbili.remake.common.networking

import cn.spacexc.bilibilisdk.data.CookiesManager
import cn.spacexc.bilibilisdk.utils.UserUtils
import cn.spacexc.wearbili.common.CryptoManager
import cn.spacexc.wearbili.remake.common.networking.db.CookieEntity
import cn.spacexc.wearbili.remake.common.networking.db.CookiesRepository
import cn.spacexc.wearbili.remake.common.networking.db.toKtorCookie
import io.ktor.client.statement.HttpResponse
import io.ktor.http.Cookie
import io.ktor.http.CookieEncoding
import io.ktor.http.Url
import kotlinx.coroutines.sync.Mutex
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class CookiesManager(
    val repository: CookiesRepository,
    private val cryptoManager: CryptoManager
) : CookiesManager {
    private val mutex = Mutex()
    override suspend fun getCookieByName(name: String): Cookie? {
        return repository.dao.getCookieByName(name, UserUtils.mid())?.toKtorCookie(cryptoManager)
    }

    override suspend fun deleteAllCookies() {
        UserUtils.mid()?.let { repository.dao.deleteAll(it) }
    }

    override suspend fun addCookie(requestUrl: Url, cookie: Cookie) {
        //不在这里保存
        /*if (cookie.name.isEmpty()) return
        mutex.withLock {
            if (cookie.name == "DedeUserID") {   //其实我觉得这里并不是很优雅的说
                UserUtils.addUser(cookie.value.toLong())
                UserUtils.setCurrentUid(cookie.value.toLong())
                val cookiesWithNoUid = repository.dao.getCookiesWithNoUid()
                cookiesWithNoUid.forEach { cookieEntity ->
                    repository.dao.updateCookie(cookieEntity.copy(uid = cookie.value.toLong()))
                }
            }
            repository.dao.addCookie(cookie.toCookieEntity(cryptoManager))
        }*/
    }

    override suspend fun HttpResponse.interceptAndSaveCookies() {
        val cookies = buildList {
            headers.getAll("set-cookie")?.forEach {
                add(parseCookie(it))
            }
        }.filter { it.name.isNotBlank() && it.value.isNotBlank() }
        if (cookies.isEmpty()) return

        //响应里带 DedeUserID 说明是登录态，否则沿用当前 uid；都没有则是游客 Cookie
        val cookieUid = cookies.find { it.name == "DedeUserID" }?.value?.toLongOrNull()
        if (cookieUid != null) {
            UserUtils.addUser(cookieUid)
            UserUtils.setCurrentUid(cookieUid)
        }
        val uid = cookieUid ?: UserUtils.mid()
        cookies.forEach {
            it.uid = uid
            saveOrUpdate(it)
        }
    }

    /** 同名的 Cookie 覆盖旧值，避免数据库里堆出一堆重复凭证 */
    private suspend fun saveOrUpdate(cookie: CookieEntity) {
        val existing = if (cookie.uid == null) {
            repository.dao.getGuestCookieByName(cookie.name)
        } else {
            repository.dao.getCookieByName(cookie.name, cookie.uid)
        }
        if (existing == null) {
            repository.dao.addCookie(cookie)
        } else {
            repository.dao.updateCookie(
                existing.copy(
                    value = cookie.value,
                    domain = cookie.domain ?: existing.domain,
                    path = cookie.path ?: existing.path,
                    expires = cookie.expires ?: existing.expires
                )
            )
        }
    }

    /**
     * 保存游客 Cookie（buvid3 / buvid4 等设备标识）
     *
     * 这类 Cookie 不隶属于任何账号，未登录访问接口时也必须带上，
     * 否则 B 站会按“无设备标识”直接风控（-352 / -10403）。
     */
    suspend fun saveGuestCookie(name: String, value: String) {
        if (name.isBlank() || value.isBlank()) return
        val existing = repository.dao.getGuestCookieByName(name)
        if (existing == null) {
            repository.dao.addCookie(
                CookieEntity(
                    name = name,
                    value = value,
                    encoding = CookieEncoding.RAW,
                    domain = ".bilibili.com",
                    path = "/",
                    uid = null
                )
            )
        } else if (existing.value != value) {
            repository.dao.updateCookie(existing.copy(value = value))
        }
    }

    /** 已经有游客设备标识了吗 */
    suspend fun hasGuestIdentity(): Boolean =
        !repository.dao.getGuestCookieByName("buvid3")?.value.isNullOrBlank()

    private fun parseCookie(str: String): CookieEntity {
        val items = str.split("; ")
        val cookie = items[0].split("=")
        val name = cookie[0]
        val value = cookie[1]
        val cookieEntity =
            CookieEntity(name = name, value = value, encoding = CookieEncoding.RAW, uid = null)
        for (index in 1..<items.size) {
            val currentItem = items[index]
            if (currentItem.contains("=")) {
                val (key, itemValue) = currentItem.split("=")
                when (key.lowercase()) {
                    "domain" -> cookieEntity.domain = itemValue
                    "path" -> cookieEntity.path = itemValue
                    "expires" -> {
                        val dateString = "Sat, 04 Jan 2025 03:41:20 GMT"
                        val dateFormat =
                            SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss z", Locale.CHINA)

                        cookieEntity.expires = try {
                            val date: Date = dateFormat.parse(dateString)!!
                            val timestamp: Long = date.time
                            timestamp
                        } catch (e: Exception) {
                            e.printStackTrace()
                            null
                        }
                    }
                }
            } else {
                if (currentItem.lowercase() == "httponly") {
                    cookieEntity.httpOnly = true
                }
                if (currentItem.lowercase() == "secure") {
                    cookieEntity.secure = true
                }
            }
        }
        return cookieEntity
    }

    /**
     * 导出当前账号的 Cookie 串（形如 `SESSDATA=xxx; bili_jct=yyy`）
     *
     * 常见登录凭证排在前面，方便直接粘贴到其他客户端使用。
     */
    suspend fun exportCookieString(): String {
        val cookies = repository.dao.getCookieByUid(UserUtils.mid())
        if (cookies.isEmpty()) return ""
        val priority = listOf(
            "SESSDATA", "bili_jct", "DedeUserID", "DedeUserID__ckMd5", "sid", "buvid3"
        )
        return cookies.sortedBy {
            val index = priority.indexOf(it.name)
            if (index >= 0) index else priority.size
        }.joinToString(separator = "; ") { "${it.name}=${it.value}" }
    }

    /**
     * 从 Cookie 串导入登录态
     *
     * 支持 `a=1; b=2` 与换行分隔两种格式，必须包含 SESSDATA 与 DedeUserID。
     * @return 导入成功返回对应 mid，失败返回 null
     */
    suspend fun importCookieString(cookieString: String): Long? {
        val pairs = cookieString
            .split(";", "\n")
            .mapNotNull { item ->
                val index = item.indexOf('=')
                if (index <= 0) return@mapNotNull null
                item.substring(0, index).trim() to item.substring(index + 1).trim()
            }
            .filter { it.first.isNotEmpty() && it.second.isNotEmpty() }
        if (pairs.isEmpty()) return null
        if (pairs.none { it.first == "SESSDATA" }) return null
        val uid = pairs.find { it.first == "DedeUserID" }?.second?.toLongOrNull() ?: return null
        //覆盖该账号原有凭证，避免新旧 Cookie 混杂导致鉴权异常
        repository.dao.deleteAll(uid)
        pairs.forEach { (name, value) ->
            repository.dao.addCookie(
                CookieEntity(
                    name = name,
                    value = value,
                    encoding = CookieEncoding.RAW,
                    domain = ".bilibili.com",
                    path = "/",
                    uid = uid
                )
            )
        }
        UserUtils.addUser(uid)
        UserUtils.setCurrentUid(uid)
        return uid
    }

    override fun close() {}

    override suspend fun get(requestUrl: Url): List<Cookie> {
        //账号 Cookie 在前，游客 Cookie 在后：同名字段以账号为准
        val list = (repository.dao.getCookieByUid(UserUtils.mid()) + repository.dao.getCookiesWithNoUid())
            .filter { it.name.isNotBlank() && it.value.isNotBlank() }
            .distinctBy { it.name }
            .map { it.toKtorCookie(cryptoManager) }
        return list
    }
}