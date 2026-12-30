package com.recve.app.data.repository

import com.recve.app.data.remote.NvdCpe

/** A product/version resolved from the NVD CPE dictionary, ready to watch or scan. */
data class CpeMatch(
    val cpeName: String,
    val title: String,
    val vendor: String,
    val product: String,
    val version: String?,
) {
    val display: String
        get() = buildString {
            append(title.ifBlank { "$vendor $product".replace('_', ' ') })
            if (version != null) {
                append("  ")
                append(version)
            }
        }
}

object Cpe {
    /** Parse `cpe:2.3:a:vendor:product:version:...` into a [CpeMatch], or null if malformed. */
    fun parse(cpe: NvdCpe): CpeMatch? {
        val parts = cpe.cpeName.split(':')
        // 0:cpe 1:2.3 2:part 3:vendor 4:product 5:version ...
        if (parts.size < 6 || parts[0] != "cpe") return null
        val vendor = parts[3]
        val product = parts[4]
        val rawVersion = parts[5]
        val version = rawVersion.takeUnless { it == "*" || it == "-" }?.let { unescape(it) }
        val title = cpe.titles.firstOrNull { it.lang == "en" }?.title
            ?: cpe.titles.firstOrNull()?.title
            ?: ""
        return CpeMatch(
            cpeName = cpe.cpeName,
            title = title,
            vendor = unescape(vendor),
            product = unescape(product),
            version = version,
        )
    }

    private fun unescape(value: String): String = value.replace("\\", "")
}
