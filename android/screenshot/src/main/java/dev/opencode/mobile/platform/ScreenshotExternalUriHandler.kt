package dev.opencode.mobile.platform

import androidx.compose.runtime.Composable

/**
 * Screenshot-module stand-in. The app keeps the real opener. The shared bottom sheet source only
 * needs this wrapper while Paparazzi is compiling; snapshots never open a link.
 */
@Composable
fun ProvideExternalUriHandler(content: @Composable () -> Unit) = content()
