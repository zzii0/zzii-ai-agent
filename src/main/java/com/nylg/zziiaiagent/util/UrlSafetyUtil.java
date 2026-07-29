package com.nylg.zziiaiagent.util;

import java.net.InetAddress;
import java.net.URI;
import java.net.UnknownHostException;
import java.util.Locale;

/**
 * URL 安全校验：限制协议并拦截内网/链路本地/元数据地址（基础 SSRF 防护）。
 */
public final class UrlSafetyUtil {

    private static final int MAX_REDIRECTS = 5;

    private UrlSafetyUtil() {
    }

    /**
     * @return 校验失败原因；通过时返回 null
     */
    public static String validatePublicHttpUrl(String url) {
        if (url == null || url.isBlank()) {
            return "URL 不能为空";
        }

        final URI uri;
        try {
            uri = URI.create(url.trim());
        } catch (Exception e) {
            return "URL 格式非法";
        }

        return validatePublicHttpUri(uri);
    }

    /**
     * 校验 URI；失败返回原因，成功返回 null。
     */
    public static String validatePublicHttpUri(URI uri) {
        if (uri == null) {
            return "URL 不能为空";
        }

        String scheme = uri.getScheme();
        if (scheme == null || (!scheme.equalsIgnoreCase("http") && !scheme.equalsIgnoreCase("https"))) {
            return "仅允许 http/https 协议";
        }

        String host = uri.getHost();
        if (host == null || host.isBlank()) {
            return "URL 缺少有效主机名";
        }

        String lowerHost = host.toLowerCase(Locale.ROOT);
        if ("localhost".equals(lowerHost) || lowerHost.endsWith(".localhost") || "metadata.google.internal".equals(lowerHost)) {
            return "不允许访问本地或云元数据地址";
        }

        try {
            InetAddress[] addresses = InetAddress.getAllByName(host);
            for (InetAddress address : addresses) {
                if (isPrivateOrLocal(address)) {
                    return "不允许访问内网或保留地址: " + host;
                }
            }
        } catch (UnknownHostException e) {
            return "无法解析主机名: " + host;
        }

        return null;
    }

    /**
     * 将 Location 相对/绝对路径解析为绝对 URL，并做安全校验。
     *
     * @return 安全的下一跳 URL；不合法时返回 null（错误写入 errorOut[0]）
     */
    public static String resolveSafeRedirect(String currentUrl, String location, String[] errorOut) {
        if (location == null || location.isBlank()) {
            if (errorOut != null && errorOut.length > 0) {
                errorOut[0] = "重定向缺少 Location";
            }
            return null;
        }
        try {
            URI base = URI.create(currentUrl);
            URI next = base.resolve(location.trim());
            String error = validatePublicHttpUri(next);
            if (error != null) {
                if (errorOut != null && errorOut.length > 0) {
                    errorOut[0] = "不安全的重定向目标: " + error;
                }
                return null;
            }
            return next.toString();
        } catch (Exception e) {
            if (errorOut != null && errorOut.length > 0) {
                errorOut[0] = "重定向 URL 非法";
            }
            return null;
        }
    }

    public static int maxRedirects() {
        return MAX_REDIRECTS;
    }

    public static boolean isRedirectStatus(int status) {
        return status == 301 || status == 302 || status == 303 || status == 307 || status == 308;
    }

    /**
     * 发起外连前再次校验（缩短 DNS 重绑定窗口）。
     * 完整固定 IP 连接需自定义 HTTP 客户端，此处做二次解析检查。
     */
    public static String revalidateJustBeforeConnect(String url) {
        return validatePublicHttpUrl(url);
    }

    private static boolean isPrivateOrLocal(InetAddress address) {
        if (address.isAnyLocalAddress()
                || address.isLoopbackAddress()
                || address.isLinkLocalAddress()
                || address.isSiteLocalAddress()
                || address.isMulticastAddress()) {
            return true;
        }
        byte[] bytes = address.getAddress();
        if (bytes.length == 4) {
            int b0 = bytes[0] & 0xFF;
            int b1 = bytes[1] & 0xFF;
            // 100.64.0.0/10 (CGNAT)
            if (b0 == 100 && b1 >= 64 && b1 <= 127) {
                return true;
            }
            // 0.0.0.0/8
            if (b0 == 0) {
                return true;
            }
        }
        // IPv6 ULA fc00::/7
        if (bytes.length == 16) {
            int b0 = bytes[0] & 0xFF;
            if ((b0 & 0xFE) == 0xFC) {
                return true;
            }
        }
        return false;
    }
}
