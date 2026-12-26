package com.yearzero.app.core.ui.scene

/** How the ship is shown: the living 3D ship, a painted picture of it, or the plain list of cards. */
enum class SceneStyle { SCENE, PICTURE, LIST }

/** Which light lies over the ship: that of the clock, or always the same. */
enum class SkyMode { CLOCK, DAY, EVENING, NIGHT }

/** [volume] is for the sea and the ship's own sounds, 0..1; [names] shows small name tags on things you can use. */
data class SceneSettings(
    val style: SceneStyle = SceneStyle.SCENE,
    val sky: SkyMode = SkyMode.CLOCK,
    val volume: Float = .6f,
    val names: Boolean = true
)

/** The hour whose light is shown. By the clock it changes in steps of a few minutes, so nothing is redrawn for a second's difference. */
fun SkyMode.hour(minuteOfDay: Int): Float = when (this) {
    SkyMode.CLOCK -> minuteOfDay / 4 * 4 / 60f
    SkyMode.DAY -> 10.5f
    SkyMode.EVENING -> 17.9f
    SkyMode.NIGHT -> 22f
}
