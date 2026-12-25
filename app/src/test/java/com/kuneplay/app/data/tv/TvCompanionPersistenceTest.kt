package com.kuneplay.app.data.tv

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetAddress

class TvCompanionPersistenceTest {

    @Test
    fun reconnectDelayMs_followsExpectedBackoffAndCapsAt30Seconds() {
        assertEquals(1_500L, TvCompanionStateHelper.reconnectDelayMs(0))
        assertEquals(3_000L, TvCompanionStateHelper.reconnectDelayMs(1))
        assertEquals(6_000L, TvCompanionStateHelper.reconnectDelayMs(2))
        assertEquals(12_000L, TvCompanionStateHelper.reconnectDelayMs(3))
        assertEquals(25_000L, TvCompanionStateHelper.reconnectDelayMs(4))
        assertEquals(30_000L, TvCompanionStateHelper.reconnectDelayMs(5))
        assertEquals(30_000L, TvCompanionStateHelper.reconnectDelayMs(12))
    }

    @Test
    fun shouldAcceptSocketEvent_rejectsStaleGenerations() {
        assertTrue(TvCompanionStateHelper.shouldAcceptSocketEvent(activeGeneration = 7L, eventGeneration = 7L))
        assertFalse(TvCompanionStateHelper.shouldAcceptSocketEvent(activeGeneration = 7L, eventGeneration = 6L))
        assertFalse(TvCompanionStateHelper.shouldAcceptSocketEvent(activeGeneration = 7L, eventGeneration = 8L))
    }

    @Test
    fun reconcileDiscoveredDeviceWithSaved_updatesHostOnDhcpShiftByTvId() {
        val saved = TvDevice(
            id = "tv-living-room",
            name = "Living Room TV",
            host = "192.168.1.40",
            port = 47831,
            appVersion = "0.5.0-Beta",
            isPaired = true,
            lastSeenMs = 1_000L
        )
        val discovered = TvDevice(
            id = "tv-living-room",
            name = "Living Room TV",
            host = "192.168.1.88",
            port = 47831,
            appVersion = "0.6.0",
            isPaired = false,
            lastSeenMs = 5_000L
        )

        val result = TvCompanionStateHelper.reconcileDiscoveredDeviceWithSaved(discovered, saved)

        assertTrue(result.device.isPaired)
        assertNotNull(result.updatedSavedTv)
        assertEquals("192.168.1.88", result.updatedSavedTv?.host)
        assertEquals("0.6.0", result.updatedSavedTv?.appVersion)
        assertEquals(5_000L, result.updatedSavedTv?.lastSeenMs)
    }

    @Test
    fun reconcileDiscoveredDeviceWithSaved_leavesDifferentTvUnpaired() {
        val saved = TvDevice(
            id = "tv-living-room",
            name = "Living Room TV",
            host = "192.168.1.40",
            port = 47831,
            isPaired = true
        )
        val otherTv = TvDevice(
            id = "tv-bedroom",
            name = "Bedroom TV",
            host = "192.168.1.99",
            port = 47831,
            isPaired = false
        )

        val result = TvCompanionStateHelper.reconcileDiscoveredDeviceWithSaved(otherTv, saved)

        assertFalse(result.device.isPaired)
        assertNull(result.updatedSavedTv)
    }

    @Test
    fun selectPreferredHostAddress_prefersLanIpv4OverLinkLocalIpv6() {
        val linkLocalV6 = InetAddress.getByName("fe80::1234:5678:9abc:def0")
        val lanV4 = InetAddress.getByName("192.168.1.55")
        val loopbackV4 = InetAddress.getByName("127.0.0.1")

        val chosen = TvDiscoveryHelper.selectPreferredHostAddress(listOf(loopbackV4, linkLocalV6, lanV4))

        assertEquals("192.168.1.55", chosen)
    }

    @Test
    fun selectPreferredHostAddress_ignoresLoopbackAndLinkLocalOnlyList() {
        val linkLocalV6 = InetAddress.getByName("fe80::1")
        val loopback = InetAddress.getByName("127.0.0.1")

        assertNull(TvDiscoveryHelper.selectPreferredHostAddress(listOf(loopback, linkLocalV6)))
    }

    @Test
    fun shouldAllowAutoConnect_respectsManualDisconnectAndForegroundState() {
        assertTrue(
            TvCompanionStateHelper.shouldAllowAutoConnect(
                hasSavedTv = true,
                manualDisconnected = false,
                isAppInForeground = true
            )
        )
        assertFalse(
            TvCompanionStateHelper.shouldAllowAutoConnect(
                hasSavedTv = true,
                manualDisconnected = true,
                isAppInForeground = true
            )
        )
        assertFalse(
            TvCompanionStateHelper.shouldAllowAutoConnect(
                hasSavedTv = false,
                manualDisconnected = false,
                isAppInForeground = true
            )
        )
        assertFalse(
            TvCompanionStateHelper.shouldAllowAutoConnect(
                hasSavedTv = true,
                manualDisconnected = false,
                isAppInForeground = false
            )
        )
    }
}
