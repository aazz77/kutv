package com.kutv.util

import okhttp3.OkHttpClient
import java.net.InetAddress
import java.security.SecureRandom
import java.security.cert.X509Certificate
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLContext
import javax.net.ssl.TrustManager
import javax.net.ssl.X509TrustManager

/**
 * KuTV 统一 OkHttp 客户端工厂.
 *
 * 片源站常有自签名证书、证书链不全或 IDN 中文域名, 因此播放/代理链路采用信任全部证书的
 * 客户端 (与旧版爬虫引擎的 OkHttp 行为一致); 普通数据请求仍走 [com.kutv.data.Http] 的默认校验.
 */
object KutvHttp {

    private val trustAll: X509TrustManager = object : X509TrustManager {
        override fun checkClientTrusted(chain: Array<out X509Certificate>, authType: String) = Unit
        override fun checkServerTrusted(chain: Array<out X509Certificate>, authType: String) = Unit
        override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
    }

    private val sslContext: SSLContext = SSLContext.getInstance("TLS").apply {
        init(null, arrayOf<TrustManager>(trustAll), SecureRandom())
    }

    /** 播放与本机代理使用: 信任所有证书, 允许跨协议重定向, 超时宽松. */
    val player: OkHttpClient = OkHttpClient.Builder()
        .sslSocketFactory(sslContext.socketFactory, trustAll)
        .hostnameVerifier { _, _ -> true }
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .retryOnConnectionFailure(true)
        .build()

    /** 采集站 API 请求使用: 同 trust-all, 读超时更短以配合搜索并发. */
    val cms: OkHttpClient = player.newBuilder()
        .readTimeout(10, TimeUnit.SECONDS)
        .callTimeout(15, TimeUnit.SECONDS)
        .build()

    /** 统一 DNS: 解析失败时回退系统 DNS, 兼容 IDN 域名. */
    val sharedDns: okhttp3.Dns = object : okhttp3.Dns {
        override fun lookup(hostname: String): List<InetAddress> = try {
            InetAddress.getAllByName(hostname).toList()
        } catch (_: Exception) {
            okhttp3.Dns.SYSTEM.lookup(hostname)
        }
    }
}
