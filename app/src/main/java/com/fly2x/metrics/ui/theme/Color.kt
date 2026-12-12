package com.fly2x.metrics.ui.theme

import androidx.compose.ui.graphics.Color

/**
 * 品牌配色：深色玻璃拟态 + 靛蓝→青色渐变。
 * 浅色模式复用同一组强调色，只替换背景与文本。
 */
object Fly2xColors {
    val Indigo = Color(0xFF6366F1)
    val Cyan = Color(0xFF22D3EE)
    val Violet = Color(0xFFA855F7)

    val BgDeep = Color(0xFF0A0D16)
    val BgMid = Color(0xFF141A28)
    val BgCard = Color(0xFF1C2435)
    val LightBg = Color(0xFFF6F7FB)

    val TextPrimary = Color(0xFFF5F7FF)
    val TextSecondary = Color(0xFFA3ADC2)
    val TextMuted = Color(0xFF6B7488)
    val TextOnLight = Color(0xFF10131C)

    val Success = Color(0xFF34D399)
    val Warning = Color(0xFFFBBF24)
    val Danger = Color(0xFFFB7185)

    val BorderDark = Color(0x1FFFFFFF)
    val BorderLight = Color(0x14000000)
}
