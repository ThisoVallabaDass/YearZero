package com.yearzero.app

import com.yearzero.app.feature.library.LibraryFrame
import com.yearzero.app.feature.library.LibraryMesh
import com.yearzero.app.feature.library.paginate
import org.junit.Assert.*
import org.junit.Test

class LibraryTest {
    @Test fun preserveTheOriginalTextAndStartHeadingsOnNewPages() {
        val text="## Mast\nA sail.\n\n## Helm\n"+"A".repeat(28)+"🌊"+"B".repeat(92)
        val pages=paginate(text,29)
        assertEquals(text,pages.joinToString(""))
        assertTrue(pages[1].startsWith("## Helm"))
        assertTrue(pages.all { it.isNotEmpty() && it.length<=29 && !it.last().isHighSurrogate() })
        assertEquals(listOf(""),paginate(""))
        assertEquals(listOf("one"),paginate("one"))
    }

    @Test fun sharedGeometryAndVisibleShelves() {
        val scene=LibraryMesh()
        val data=scene.room()
        assertTrue(data.isNotEmpty() && data.size%30==0 && data.all {it.isFinite()})
        assertEquals(36*10,scene.book().size)
        val camera=LibraryFrame()
        for ((width,height) in listOf(1080f to 2090f,320f to 520f,800f to 310f,720f to 900f)) {
            val left=camera.project(-1.55f,2.36f,.27f,width,height)
            val right=camera.project(1.55f,2.36f,.27f,width,height)
            assertTrue(left.x>0 && right.x<width && right.x>left.x+86f)
            assertTrue(left.y in 0f..height)
            assertTrue(camera.project(.24f,1.14f,2.27f,width,height).y<height)
        }
    }
}
