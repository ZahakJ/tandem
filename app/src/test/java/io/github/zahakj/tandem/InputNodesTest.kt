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

    /** The Retroid's own controller and the mouse beside it, as its `dumpsys input` lists them, and a Bluetooth pad. */
    @Test
    fun aBluetoothPadIsKnownAsOne() {
        val nodes = InputNodes.parse("""
Event Hub State:
  Devices:
    11: Pad Over The Air
      Classes: KEYBOARD | GAMEPAD | JOYSTICK | EXTERNAL
      Path: /dev/input/event10
      Descriptor: d3
      Identifier: bus=0x0005, vendor=0x045e, product=0x02fd, version=0x0903, bluetoothAddress=<not set>
      KeyLayoutFile: /system/usr/keylayout/Generic.kl
    10: Retroid Pocket Virtual Mouse
      Classes: CURSOR_ICON | EXTERNAL
      Path: /dev/input/event9
      Descriptor: d2
      Identifier: bus=0x0003, vendor=0x2022, product=0x3001, version=0x00c8, bluetoothAddress=<not set>
      KeyLayoutFile: 
    9: Retroid Pocket Controller
      Classes: KEYBOARD | GAMEPAD | JOYSTICK | EXTERNAL
      Path: /dev/input/event8
      Descriptor: d1
      Identifier: bus=0x0003, vendor=0x2022, product=0x3001, version=0x0000, bluetoothAddress=<not set>
      KeyLayoutFile: /system/usr/keylayout/Vendor_2022_Product_3001.kl
Input Reader State:
""")
        assertEquals(listOf(true, false, false), nodes.map { it.bluetooth })
        assertEquals("/dev/input/event8", InputNodes.find(nodes, "d1", "Retroid Pocket Controller")?.path)
    }

    @Test
    fun noNodeForTheDescriptorIsNull() {
        assertNull(InputNodes.find(listOf(haptic, pad), "d9", "AYANEO Controller"))
    }
}
