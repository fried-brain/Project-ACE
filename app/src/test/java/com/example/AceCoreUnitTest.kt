package com.example

import com.example.ace.data.model.EngineState
import com.example.ace.data.model.ScheduleFrequency
import com.example.ace.data.model.UserWorkspace
import com.example.ace.data.model.VideoFormat
import com.example.ace.data.repository.BudgetDecision
import com.example.ace.data.repository.CostGovernanceEngine
import com.example.ace.scheduler.AceScheduler
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AceCoreUnitTest {

    @Test
    fun `cost governance approves within daily cap and blocks overage`() {
        val engine = CostGovernanceEngine()
        val ws = UserWorkspace(
            userId = "u1",
            dailyBudgetUsd = 1.00,
            spentTodayUsd = 0.90
        )
        val ok = engine.evaluateBudget(ws, 0.08)
        assertTrue(ok is BudgetDecision.Approved)

        val blocked = engine.evaluateBudget(ws, 0.25)
        assertTrue(blocked is BudgetDecision.ExceedsBudget)
    }

    @Test
    fun `media3 video cost estimation has zero server render cost`() {
        val engine = CostGovernanceEngine()
        val est = engine.estimateVideoCost(
            format = VideoFormat.YOUTUBE_SHORTS,
            aiProvider = "FIREBASE_AI_LOGIC",
            voiceProvider = "ON_DEVICE_TTS"
        )
        assertEquals(0.0, est.renderUsd, 0.0001)
        assertEquals(0.0, est.voiceUsd, 0.0001)
    }

    @Test
    fun `scheduler computes valid positive delay`() {
        val delayMs = AceScheduler.computeDelayUntilNextRunMs("07:30")
        assertTrue(delayMs >= 60_000L)
        assertTrue(delayMs <= 24L * 60 * 60 * 1000L + 60_000L)
    }

    @Test
    fun `workspace firestore map avoids is-prefixed booleans`() {
        val ws = UserWorkspace(
            userId = "u1",
            onboardingComplete = true,
            killSwitchActive = false,
            frequency = ScheduleFrequency.DAILY.name,
            engineState = EngineState.RUNNING.name
        )
        val map = ws.toCreateMap()
        assertFalse(map.keys.any { it.startsWith("is") })
        assertTrue(map["onboardingComplete"] == true)
    }
}
