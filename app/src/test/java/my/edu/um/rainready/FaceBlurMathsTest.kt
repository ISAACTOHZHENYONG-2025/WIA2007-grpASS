package my.edu.um.rainready

import my.edu.um.rainready.faceblur.BlurMaths
import my.edu.um.rainready.faceblur.Box
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The sizes behind the face blur (FR5.2): face box padding, block count and photo size. */
class FaceBlurMathsTest {

    @Test
    fun faceBox_growsByAFifthOnEverySide() {
        val area = BlurMaths.paddedArea(Box(100, 100, 200, 250), imageWidth = 1000, imageHeight = 1000)
        assertEquals(Box(80, 70, 220, 280), area)
    }

    @Test
    fun faceBox_atThePhotoEdge_staysInsideThePhoto() {
        val area = BlurMaths.paddedArea(Box(-10, 0, 50, 60), imageWidth = 100, imageHeight = 64)
        assertEquals(Box(0, 0, 62, 64), area)
    }

    @Test
    fun faceBox_outsideThePhoto_givesNoArea() {
        assertNull(BlurMaths.paddedArea(Box(200, 200, 300, 300), imageWidth = 100, imageHeight = 100))
    }

    @Test
    fun anyFace_becomesEightBlocksAcross() {
        // A big face close to the camera gets the same 8 blocks as a small one, so it is no easier to recognise.
        assertEquals(8 to 10, BlurMaths.blockGrid(800, 1000))
        assertEquals(8 to 10, BlurMaths.blockGrid(80, 100))
        assertEquals(8 to 1, BlurMaths.blockGrid(800, 20))
    }

    @Test
    fun tinyFace_hasOneBlockPerPixelAtMost() {
        assertEquals(5 to 5, BlurMaths.blockGrid(5, 5))
        assertEquals(1 to 1, BlurMaths.blockGrid(1, 1))
    }

    @Test
    fun bigPhotos_areDecodedAtAPowerOfTwoStep_thatKeepsAtLeastTheLimit() {
        assertEquals(2, BlurMaths.sampleSizeFor(4000, 3000, 1600)) // 12 MP
        assertEquals(4, BlurMaths.sampleSizeFor(8000, 6000, 1600)) // 48 MP
        assertEquals(2, BlurMaths.sampleSizeFor(1500, 3200, 1600)) // portrait, long side exactly 2x
        assertEquals(1, BlurMaths.sampleSizeFor(1600, 1200, 1600))
        assertEquals(1, BlurMaths.sampleSizeFor(640, 480, 1600))
    }

    @Test
    fun photoSize_isShrunkToTheLimit_keepingItsShape() {
        assertEquals(1600 to 1200, BlurMaths.fitInside(2000, 1500, 1600))
        assertEquals(900 to 1600, BlurMaths.fitInside(1800, 3200, 1600))
        assertEquals(1600 to 1, BlurMaths.fitInside(3200, 1, 1600))
    }

    @Test
    fun smallPhotos_areNotEnlarged() {
        assertEquals(640 to 480, BlurMaths.fitInside(640, 480, 1600))
        assertEquals(1600 to 1600, BlurMaths.fitInside(1600, 1600, 1600))
    }
}
