package io.github.zahakj.tandem

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class InputNodesTest {
    private val haptic = InputNodes.Node("AYANEO Controller aya_haptic", "/dev/input/event9", "d1", null)
    private val pad = InputNodes.Node("AYANEO Controller", "/dev/input/event8", "d1", "/system/usr/keylayout/Generic.kl")
    private val other = InputNodes.Node("8BitDo", "/dev/input/event10", "d2", null)

    @Test
    fun theNodeNamedLikeTheDeviceWinsOverAnotherNodeOfTheSameDescriptor() {
        assertEquals(pad, InputNodes.find(listOf(haptic, pad, other), "d1", "AYANEO Controller"))
    }

    @Test
    fun withoutANameMatchTheFirstNodeOfTheDescriptorIsUsed() {
        assertEquals(haptic, InputNodes.find(listOf(haptic, pad), "d1", "Something else"))
    }

    @Test
    fun noNodeForTheDescriptorIsNull() {
        assertNull(InputNodes.find(listOf(haptic, pad), "d9", "AYANEO Controller"))
    }
}
