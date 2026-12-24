package co.asssie.qrlibre.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AvatarTransformTest {
    @Test
    fun uprightAndUnknownOrientationsNeedNoTransform() {
        assertNull(avatarTransform(1))
        assertNull(avatarTransform(0))
        assertNull(avatarTransform(99))
    }

    @Test
    fun cameraRotationsAreReadFromTheExifValue() {
        assertEquals(AvatarTransform(90f, false), avatarTransform(6))
        assertEquals(AvatarTransform(180f, false), avatarTransform(3))
        assertEquals(AvatarTransform(-90f, false), avatarTransform(8))
    }

    @Test
    fun mirroredOrientationsFlipHorizontal() {
        assertEquals(AvatarTransform(0f, true), avatarTransform(2))
        assertEquals(AvatarTransform(180f, true), avatarTransform(4))
        assertEquals(AvatarTransform(90f, true), avatarTransform(5))
        assertEquals(AvatarTransform(-90f, true), avatarTransform(7))
    }
}
