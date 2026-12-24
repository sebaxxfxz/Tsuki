package com.example.tsuki.network

object ImageUrlPolicy {

    private val ytLowResThumbRegex = Regex("/(default|mqdefault)\\.jpg")
    private val ytHighResThumbRegex = Regex("/(hqdefault|sddefault|maxresdefault)\\.jpg")
    private val gcuSizeRegex = Regex("=w(\\d+)-h(\\d+)")
    private val gcuSquareRegex = Regex("=s(\\d+)")

    fun normalizeImageUrl(url: String?): String? {
        val trimmed = url?.trim()
        if (trimmed.isNullOrEmpty()) return null
        return if (trimmed.startsWith("//")) "https:$trimmed" else trimmed
    }

    fun isValidChannelAvatarUrl(url: String?, artworkUrl: String? = null): Boolean {
        val norm = normalizeImageUrl(url) ?: return false
        val normArt = normalizeImageUrl(artworkUrl)
        if (normArt != null && norm == normArt) return false
        val lower = norm.lowercase()
        return !(lower.contains("/vi/") ||
            lower.contains("/vi_webp/") ||
            lower.contains("/default.") ||
            lower.contains("mqdefault") ||
            lower.contains("hqdefault") ||
            lower.contains("sddefault") ||
            lower.contains("maxresdefault"))
    }

    fun optimizeVideoCardThumbnail(url: String?, dataSaver: Boolean): String? {
        val norm = normalizeImageUrl(url) ?: return null
        var result = norm
        if (result.contains("i.ytimg.com/vi/")) {
            result = if (dataSaver) {
                result.replace(ytHighResThumbRegex, "/mqdefault.jpg")
            } else {
                result.replace(ytLowResThumbRegex, "/hqdefault.jpg")
            }
        }
        if (result.contains("googleusercontent.com") || result.contains("ggpht.com")) {
            result = if (dataSaver) {
                result.replace(gcuSizeRegex, "=w360-h202").replace(gcuSquareRegex, "=s360")
            } else {
                result.replace(gcuSizeRegex, "=w640-h360").replace(gcuSquareRegex, "=s640")
            }
        }
        return result
    }

    fun optimizeBannerUrl(url: String?): String? = normalizeImageUrl(url)

    fun escapeSubscriptionField(value: String): String = value.replace("|", "%7C")

    fun unescapeSubscriptionField(value: String): String = value.replace("%7C", "|")
}
