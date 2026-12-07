package com.example.ace.data.repository

import com.example.ace.data.model.UserWorkspace
import com.example.ace.data.model.VideoFormat

data class CostEstimate(
    val llmUsd: Double,
    val voiceUsd: Double,
    val imageUsd: Double,
    val renderUsd: Double,
    val publishingUsd: Double
) {
    val totalUsd: Double get() = llmUsd + voiceUsd + imageUsd + renderUsd + publishingUsd
}

sealed interface BudgetDecision {
    data class Approved(val remainingUsd: Double) : BudgetDecision
    data class ExceedsBudget(
        val spentTodayUsd: Double,
        val estimatedCostUsd: Double,
        val dailyLimitUsd: Double
    ) : BudgetDecision
}

class CostGovernanceEngine {

    fun estimateVideoCost(
        format: VideoFormat,
        aiProvider: String,
        voiceProvider: String,
        sceneCount: Int = 4
    ): CostEstimate {
        val llmUsd = when (aiProvider) {
            "FIREBASE_AI_LOGIC" -> 0.00 // Covered under Firebase project quota unless Blaze image/pro
            "OPENAI" -> if (format == VideoFormat.YOUTUBE_LANDSCAPE) 0.09 else 0.03
            "ANTHROPIC" -> if (format == VideoFormat.YOUTUBE_LANDSCAPE) 0.11 else 0.04
            else -> 0.02
        }
        val voiceUsd = when (voiceProvider) {
            "ELEVENLABS" -> if (format == VideoFormat.YOUTUBE_LANDSCAPE) 0.30 else 0.08
            "OPENAI_TTS" -> if (format == VideoFormat.YOUTUBE_LANDSCAPE) 0.12 else 0.03
            else -> 0.00 // On-device TTS synthesis
        }
        val imageUsd = when (aiProvider) {
            "OPENAI" -> sceneCount * 0.04
            "FIREBASE_AI_LOGIC" -> sceneCount * 0.02
            else -> sceneCount * 0.02
        }
        // Media3 Transformer renders on-device at $0 external server cost
        return CostEstimate(
            llmUsd = llmUsd,
            voiceUsd = voiceUsd,
            imageUsd = imageUsd,
            renderUsd = 0.0,
            publishingUsd = 0.0
        )
    }

    fun evaluateBudget(workspace: UserWorkspace, estimatedRunCostUsd: Double): BudgetDecision {
        val remaining = (workspace.dailyBudgetUsd - workspace.spentTodayUsd).coerceAtLeast(0.0)
        return if (workspace.spentTodayUsd + estimatedRunCostUsd <= workspace.dailyBudgetUsd + 0.0001) {
            BudgetDecision.Approved(remainingUsd = (remaining - estimatedRunCostUsd).coerceAtLeast(0.0))
        } else {
            BudgetDecision.ExceedsBudget(
                spentTodayUsd = workspace.spentTodayUsd,
                estimatedCostUsd = estimatedRunCostUsd,
                dailyLimitUsd = workspace.dailyBudgetUsd
            )
        }
    }
}
