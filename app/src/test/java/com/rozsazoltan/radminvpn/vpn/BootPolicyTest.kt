package com.rozsazoltan.radminvpn.vpn

import org.junit.Assert.assertEquals
import org.junit.Test

class BootPolicyTest {
    @Test
    fun disabledOrMissingIdentityDoesNothing() {
        assertEquals(BootAction.NONE, BootPolicy.decide(enabled = false, hasIdentity = true, consentGranted = true))
        assertEquals(BootAction.NONE, BootPolicy.decide(enabled = true, hasIdentity = false, consentGranted = true))
    }

    @Test
    fun startsWhenEnabledIdentityAndConsentArePresent() {
        assertEquals(BootAction.START, BootPolicy.decide(enabled = true, hasIdentity = true, consentGranted = true))
    }

    @Test
    fun asksForConsentWhenPermissionIsMissing() {
        assertEquals(BootAction.ASK_CONSENT, BootPolicy.decide(enabled = true, hasIdentity = true, consentGranted = false))
    }
}
