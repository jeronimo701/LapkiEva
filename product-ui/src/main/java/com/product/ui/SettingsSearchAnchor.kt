// SPDX-License-Identifier: GPL-3.0-only
package com.product.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp

/** Bring the heading and first controls into view without focusing or changing a setting. */
@Composable
fun SettingsSearchAnchor(active: Boolean, content: @Composable () -> Unit) {
    if (!active) {
        content()
        return
    }
    val requester = remember { BringIntoViewRequester() }
    var size by remember { mutableStateOf(IntSize.Zero) }
    val peek = with(LocalDensity.current) { 180.dp.toPx() }
    Box(Modifier.fillMaxWidth().bringIntoViewRequester(requester).onSizeChanged { size = it }) {
        content()
    }
    val laidOut = size.width > 0 && size.height > 0
    LaunchedEffect(requester, laidOut) {
        if (laidOut) requester.bringIntoView(Rect(0f, 0f, size.width.toFloat(), minOf(peek, size.height.toFloat())))
    }
}
