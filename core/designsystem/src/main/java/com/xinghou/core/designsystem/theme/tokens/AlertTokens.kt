package com.xinghou.core.designsystem.theme.tokens

import androidx.compose.ui.graphics.Color
import com.xinghou.core.model.AlertSeverity

object AlertTokens {
    fun colorFor(severity: AlertSeverity, colors: XinghouColors): Color = when (severity) {
        AlertSeverity.INFO -> colors.statusInfo
        AlertSeverity.NOTICE -> colors.statusNotice
        AlertSeverity.WARN -> colors.statusWarn
        AlertSeverity.SEVERE -> colors.statusSevere
    }

    fun containerFor(severity: AlertSeverity, colors: XinghouColors): Color = when (severity) {
        AlertSeverity.INFO -> colors.statusContainerInfo
        AlertSeverity.NOTICE -> colors.statusContainerNotice
        AlertSeverity.WARN -> colors.statusContainerWarn
        AlertSeverity.SEVERE -> colors.statusContainerSevere
    }
}
