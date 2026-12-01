package com.example

import com.example.data.local.TrialDecision
import com.example.model.MembershipStatusDocument
import com.example.model.TrialEntitlementCalculator
import com.example.model.TrialEntitlementState
import com.google.firebase.Timestamp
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

    @Test
    fun `undecided new user with null doc gets FreeAdSupported awaiting trial choice`() {
        val state = TrialEntitlementCalculator.evaluate(
            doc = null,
            isCuratorAdmin = false,
            isSignedIn = true,
            trialDecision = TrialDecision.UNDECIDED,
            nowMillis = baseStartMs
        )
        assertTrue(state is TrialEntitlementState.FreeAdSupported)
        val free = state as TrialEntitlementState.FreeAdSupported
        assertTrue(free.awaitingTrialChoice)
        assertFalse(free.hasAcceptedTrialBefore)
        assertFalse(free.hasPremiumAccess)
    }

    @Test
    fun `undecided existing user with active trial doc gets FreeAdSupported awaiting confirmation`() {
        val doc = MembershipStatusDocument(
            userId = "uid_existing",
            planStatus = MembershipStatusDocument.PLAN_TRIAL,
            trialStartedAt = Timestamp(baseStartMs / 1000L, 0)
        )
        val state = TrialEntitlementCalculator.evaluate(
            doc = doc,
            isCuratorAdmin = false,
            isSignedIn = true,
            trialDecision = TrialDecision.UNDECIDED,
            nowMillis = baseStartMs + 2L * dayMs
        )
        assertTrue(state is TrialEntitlementState.FreeAdSupported)
        val free = state as TrialEntitlementState.FreeAdSupported
        assertTrue(free.awaitingTrialChoice)
        assertTrue(free.hasAcceptedTrialBefore)
        assertFalse(free.hasPremiumAccess)
    }

    @Test
    fun `declined user gets FreeAdSupported without re-prompt and without premium access`() {
        val state = TrialEntitlementCalculator.evaluateFields(
            planStatus = MembershipStatusDocument.PLAN_TRIAL,
            trialStartedAtMillis = baseStartMs,
            paidUntilMillis = null,
            isCuratorAdmin = false,
            isSignedIn = true,
            trialDecision = TrialDecision.DECLINED_AD_SUPPORTED,
            nowMillis = baseStartMs + 1L * dayMs
        )
        assertTrue(state is TrialEntitlementState.FreeAdSupported)
        val free = state as TrialEntitlementState.FreeAdSupported
        assertFalse(free.awaitingTrialChoice)
        assertFalse(free.hasPremiumAccess)
    }

    @Test
    fun `undecided paid user and expired trial user are not re-prompted`() {
        val paidState = TrialEntitlementCalculator.evaluateFields(
            planStatus = MembershipStatusDocument.PLAN_ACTIVE_PAID,
            trialStartedAtMillis = baseStartMs,
            paidUntilMillis = baseStartMs + 30L * dayMs,
            paymentProvider = "mtn_momo",
            isCuratorAdmin = false,
            isSignedIn = true,
            trialDecision = TrialDecision.UNDECIDED,
            nowMillis = baseStartMs + 5L * dayMs
        )
        assertTrue(paidState is TrialEntitlementState.ActiveSubscription)
        assertTrue(paidState.hasPremiumAccess)

        val expiredState = TrialEntitlementCalculator.evaluateFields(
            planStatus = MembershipStatusDocument.PLAN_TRIAL,
            trialStartedAtMillis = baseStartMs,
            paidUntilMillis = null,
            isCuratorAdmin = false,
            isSignedIn = true,
            trialDecision = TrialDecision.UNDECIDED,
            nowMillis = baseStartMs + 8L * dayMs
        )
        assertTrue(expiredState is TrialEntitlementState.TrialExpired)
        assertFalse(expiredState.hasPremiumAccess)
    }
}
