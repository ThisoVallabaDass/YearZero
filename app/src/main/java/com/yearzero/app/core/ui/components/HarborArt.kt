package com.yearzero.app.core.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.yearzero.app.core.ui.cabin.CabinPlaque
import com.yearzero.app.core.ui.cabin.CabinWindowPanel
import com.yearzero.app.core.ui.cabin.LocalCabinHeader
import com.yearzero.app.core.ui.cabin.cabinDepth

/** What shows outside the stern windows for each part of the app. */
enum class HarborScene { SHIP, BEACON, MAP, LIGHTHOUSE, TREASURE }

/**
 * A page header. Inside the main app the cabin's stern windows are drawn behind the page, so the
 * header leaves them clear and puts the title on a brass nameplate under the sill; the window shows
 * the current tab's scene. Elsewhere (block screen, water break, impulse popup) the header brings
 * its own window showing [scene].
 */
@Composable
fun HarborBanner(title: String, subtitle: String, scene: HarborScene, modifier: Modifier = Modifier, detail: String? = null) {
    if (LocalCabinHeader.current) {
        Column(modifier.fillMaxWidth()) {
            Spacer(Modifier.height(134.dp))
            CabinPlaque(title, subtitle, detail, Modifier.cabinDepth())
        }
    } else {
        Column(modifier.fillMaxWidth()) {
            CabinWindowPanel(scene, Modifier.fillMaxWidth().height(150.dp))
            CabinPlaque(title, subtitle, detail, Modifier.padding(horizontal = 10.dp).offset(y = (-18).dp))
        }
    }
}
