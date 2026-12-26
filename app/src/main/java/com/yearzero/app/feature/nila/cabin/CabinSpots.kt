package com.yearzero.app.feature.nila.cabin

import com.yearzero.app.core.ui.scene.CloseUp
import com.yearzero.app.core.ui.scene.DeckSound
import com.yearzero.app.core.ui.scene.Pose
import com.yearzero.app.core.ui.scene.Standpoint
import com.yearzero.app.core.ui.scene.Station
import com.yearzero.app.feature.deck.captain.Bounds

/**
 * The things in the Captain's Cabin that do something; each opens a part of Nila's page or leads to
 * another page the app already has. Scene metres: x to the right, y up, z from the windows (-6) to
 * the door (+1). [bounds] come from the model and are checked against it by the unit tests.
 */
enum class CabinObject(val title: String, val bounds: Bounds, val station: Station, val sound: DeckSound) {
    DESK(
        "Captain's desk", Bounds(-.20f, .78f, -3.68f, .25f, 1.24f, -3.36f),
        CloseUp(.02f, 1.00f, -3.45f, 0f, -20f, .84f, .66f, fov = 50f), DeckSound.STEP
    ),
    JOURNAL(
        "Captain's journal", Bounds(.34f, .78f, -3.38f, .69f, .86f, -2.92f),
        CloseUp(.365f, .82f, -3.145f, 4f, -66f, .60f, .42f, fov = 44f, nearest = .5f, aside = true), DeckSound.BOOK
    ),
    DRAWER(
        "Desk drawer", Bounds(-.39f, .60f, -2.96f, .39f, .745f, -2.87f),
        CloseUp(0f, .66f, -2.78f, 0f, -48f, .82f, .52f, fov = 48f, aside = true), DeckSound.DRAWER
    ),
    BOOKSHELF(
        "Bookshelf", Bounds(-1.95f, .55f, -5.70f, -1.12f, 2.46f, -4.50f),
        CloseUp(-1.50f, 1.55f, -5.05f, -34f, -4f, 1.02f, 1.30f, fov = 54f, farthest = 2.5f, turn = 9f, nod = 6f), DeckSound.PAPER
    ),
    GLOBE(
        "Terrestrial globe", Bounds(.73f, .52f, -4.44f, 1.51f, 1.30f, -3.66f),
        CloseUp(1.12f, .93f, -4.05f, 24f, -15f, .92f, .80f, fov = 48f), DeckSound.COMPASS
    ),
    CHEST(
        "Berry chest", Bounds(-.92f, 0f, -2.52f, -.22f, .46f, -1.95f),
        CloseUp(-.56f, .36f, -2.24f, -20f, -42f, .78f, .74f, fov = 50f, aside = true), DeckSound.CHEST
    )
}

/** Where the camera can stand in the cabin, and the way in and out. */
object CabinStations {
    const val HOME_LENS = 74f

    /** Inside the door: the desk before the stern windows. */
    val HOME = Standpoint(0f, 1.72f, .35f, 0f, -11f, HOME_LENS, half = .33f, turn = 40f, nod = 10f, needs = .87f)

    /** On deck before the closed door; the first entrance of a day starts here. */
    val OUTSIDE = Pose(0f, 1.56f, 3.15f, 0f, -2f, 60f)
}
