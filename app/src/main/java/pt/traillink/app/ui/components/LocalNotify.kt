package pt.traillink.app.ui.components

import androidx.compose.runtime.staticCompositionLocalOf

typealias Notify = (String) -> Unit

val LocalNotify = staticCompositionLocalOf<Notify> { {} }
