package cn.spacexc.bilibilisdk.network

import cn.spacexc.bilibilisdk.utils.EncryptUtils
import java.net.URLEncoder
import java.util.TreeMap

/**
 * Bilibili WBI 签名
 *
 * 2023 年 3 月起，B 站 web 端大部分查询接口都接入了 WBI 风控，
 * 缺少或错误的签名会返回 -403 / v_voucher。
 *
 * 实现依据公开文档项目 bilibili-API-collect（docs/misc/sign/wbi.md）的最新规范：
 * 1. 参数追加 wts（**秒级**时间戳）；
 * 2. 参数按 key 升序排序；
 * 3. value 过滤掉 !'()* 字符，并按 RFC3986 编码（空格编码为 %20 而非 +）；
 * 4. w_rid = md5(query + mixin_key)。
 */
object WbiSignatureUtils {

    private const val FILTERED_CHARS = "!'()*"

    /**
     * @param origParams 未签名的原始参数串，形如 "bvid=BV1xx&cid=123"
     * @param mixinKey 已混淆并截取前 32 位的 mixin key
     */
    fun sign(origParams: String, mixinKey: String): String {
        val params = TreeMap<String, String>()
        origParams.split("&").forEach { pair ->
            val index = pair.indexOf('=')
            if (index > 0) {
                params[pair.substring(0, index)] = pair.substring(index + 1)
            }
        }
        // wts 必须为秒级时间戳，此前使用毫秒会导致签名校验失败
        params["wts"] = (System.currentTimeMillis() / 1000).toString()

        val query = params.entries.joinToString("&") { (key, value) ->
            "$key=${encode(value)}"
        }
        val wRid = EncryptUtils.md5(query + mixinKey)
        return "$query&w_rid=$wRid"
    }

    private fun encode(value: String): String {
        val filtered = value.filterNot { FILTERED_CHARS.contains(it) }
        return URLEncoder.encode(filtered, "UTF-8").replace("+", "%20")
    }
}
