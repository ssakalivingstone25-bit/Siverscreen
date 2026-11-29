package com.example

import com.example.model.MembershipStatusDocument
import com.example.model.TrialEntitlementCalculator
import com.example.model.TrialEntitlementState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TrialEntitlementTest {

    private val dayMs = TrialEntitlementCalculator.DAY_MILLIS
    private val baseStartMs = 1_750_000_000_000L

    @Test
    fun `guest user without sign in gets Guest state without premium access`() {
        val state = TrialEntitlementCalculator.evaluate(
            doc = null,
            isCuratorAdmin = false,
            isSignedIn = false,
            nowMillis = baseStartMs
        )
        assertTrue(state is TrialEntitlementState.Guest)
        assertFalse(state.hasPremiumAccess)
    }

    @Test
    fun `curator admin always gets CuratorUnlimited regardless of trial doc`() {
        val state = TrialEntitlementCalculator.evaluate(
            doc = null,
            isCuratorAdmin = true,
            isSignedIn = true,
            nowMillis = baseStartMs
        )
        assertTrue(state is TrialEntitlementState.CuratorUnlimited)
        assertTrue(state.hasPremiumAccess)
    }

    @Test
    fun `signed in user with null doc gets Loading state`() {
        val state = TrialEntitlementCalculator.evaluate(
            doc = null,
            isCuratorAdmin = false,
            isSignedIn = true,
            nowMillis = baseStartMs
        )
        assertTrue(state is TrialEntitlementState.Loading)
        assertFalse(state.hasPremiumAccess)
    }

    @Test
    fun `day zero trial grants full 7 days and is not expiring soon`() {
        val state = TrialEntitlementCalculator.evaluateFields(
            planStatus = MembershipStatusDocument.PLAN_TRIAL,
            trialStartedAtMillis = baseStartMs,
            paidUntilMillis = null,
            isCuratorAdmin = false,
            isSignedIn = true,
            nowMillis = baseStartMs
        )
        assertTrue(state is TrialEntitlementState.ActiveTrial)
        val active = state as TrialEntitlementState.ActiveTrial
        assertEquals(7, active.daysRemaining)
        assertEquals(7, active.totalTrialDays)
        assertFalse(active.isExpiringSoon)
        assertTrue(active.hasPremiumAccess)
    }

    @Test
    fun `day 3 trial shows 4 days remaining and is not expiring soon`() {
        val state = TrialEntitlementCalculator.evaluateFields(
            planStatus = MembershipStatusDocument.PLAN_TRIAL,
            trialStartedAtMillis = baseStartMs,
            paidUntilMillis = null,
            isCuratorAdmin = false,
            isSignedIn = true,
            nowMillis = baseStartMs + 3L * dayMs
        )
        val active = state as TrialEntitlementState.ActiveTrial
        assertEquals(4, active.daysRemaining)
        assertFalse(active.isExpiringSoon)
        assertTrue(active.hasPremiumAccess)
    }

    @Test
    fun `day 5 trial triggers expiring soon reminder with 2 days remaining`() {
        val state = TrialEntitlementCalculator.evaluateFields(
            planStatus = MembershipStatusDocument.PLAN_TRIAL,
            trialStartedAtMillis = baseStartMs,
            paidUntilMillis = null,
            isCuratorAdmin = false,
            isSignedIn = true,
            nowMillis = baseStartMs + 5L * dayMs
        )
        val active = state as TrialEntitlementState.ActiveTrial
        assertEquals(2, active.daysRemaining)
        assertTrue(active.isExpiringSoon)
        assertTrue(active.hasPremiumAccess)
    }

    @Test
    fun `exact 7 day boundary transitions to TrialExpired`() {
        val state = TrialEntitlementCalculator.evaluateFields(
            planStatus = MembershipStatusDocument.PLAN_TRIAL,
            trialStartedAtMillis = baseStartMs,
            paidUntilMillis = null,
            isCuratorAdmin = false,
            isSignedIn = true,
            nowMillis = baseStartMs + 7L * dayMs
        )
        assertTrue(state is TrialEntitlementState.TrialExpired)
        val expired = state as TrialEntitlementState.TrialExpired
        assertEquals(0, expired.endedDaysAgo)
        assertFalse(expired.hasPremiumAccess)
    }

    @Test
    fun `day 10 trial shows expired 3 days ago`() {
        val state = TrialEntitlementCalculator.evaluateFields(
            planStatus = MembershipStatusDocument.PLAN_TRIAL,
            trialStartedAtMillis = baseStartMs,
            paidUntilMillis = null,
            isCuratorAdmin = false,
            isSignedIn = true,
            nowMillis = baseStartMs + 10L * dayMs
        )
        val expired = state as TrialEntitlementState.TrialExpired
        assertEquals(3, expired.endedDaysAgo)
        assertFalse(expired.hasPremiumAccess)
    }

    @Test
    fun `clock rollback before trial start cannot inflate trial beyond 7 days`() {
        val state = TrialEntitlementCalculator.evaluateFields(
            planStatus = MembershipStatusDocument.PLAN_TRIAL,
            trialStartedAtMillis = baseStartMs,
            paidUntilMillis = null,
            isCuratorAdmin = false,
            isSignedIn = true,
            nowMillis = baseStartMs - 10L * dayMs
        )
        val active = state as TrialEntitlementState.ActiveTrial
        assertEquals(7, active.daysRemaining)
        assertTrue(active.hasPremiumAccess)
    }

    @Test
    fun `active paid subscription unlocks access after trial window ended`() {
        val state = TrialEntitlementCalculator.evaluateFields(
            planStatus = MembershipStatusDocument.PLAN_ACTIVE_PAID,
            trialStartedAtMillis = baseStartMs,
            paidUntilMillis = baseStartMs + 60L * dayMs,
            paymentProvider = "mtn_momo",
            isCuratorAdmin = false,
            isSignedIn = true,
            nowMillis = baseStartMs + 45L * dayMs
        )
        assertTrue(state is TrialEntitlementState.ActiveSubscription)
        val sub = state as TrialEntitlementState.ActiveSubscription
        assertEquals(15, sub.daysRemaining)
        assertEquals("mtn_momo", sub.paymentProvider)
        assertTrue(sub.hasPremiumAccess)
    }

    @Test
    fun `createTrialPayload emits exact 4 rules-compliant keys`() {
        val payload = MembershipStatusDocument.createTrialPayload("uid_abc")
        assertEquals(setOf("userId", "planStatus", "trialStartedAt", "updatedAt"), payload.keys)
        assertEquals("uid_abc", payload["userId"])
        assertEquals(MembershipStatusDocument.PLAN_TRIAL, payload["planStatus"])
    }
}
