package com.example.ace.di

import android.content.Context
import com.example.R
import com.example.ace.agents.CentralOrchestrator
import com.example.ace.agents.ContentIntelligenceAgent
import com.example.ace.agents.CreativeDirectorAgent
import com.example.ace.agents.FactCheckingAgent
import com.example.ace.agents.PerformanceAnalyticsAgent
import com.example.ace.agents.PublishingAgent
import com.example.ace.agents.ScriptwritingAgent
import com.example.ace.agents.SelfImprovementAgent
import com.example.ace.agents.ThumbnailMetadataAgent
import com.example.ace.agents.VideoEditingAgent
import com.example.ace.agents.VisualAssetGenerationAgent
import com.example.ace.agents.VoiceGenerationAgent
import com.example.ace.agents.YouTubeResearchAgent
import com.example.ace.data.local.AceDatabase
import com.example.ace.data.local.KeystoreVault
import com.example.ace.data.remote.AiProviderRouter
import com.example.ace.data.remote.SocialPublishingClient
import com.example.ace.data.remote.VoiceProviderClient
import com.example.ace.data.remote.YouTubeApiClient
import com.example.ace.data.repository.AceFirestoreRepository
import com.example.ace.data.repository.CostGovernanceEngine
import com.example.ace.media.Media3VideoEditor
import com.google.firebase.firestore.FirebaseFirestore

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
class AceContainer(appContext: Context) {
    private val context = appContext.applicationContext

    val databaseId: String by lazy {
        context.getString(R.string.firestore_database_id)
    }
    val firestore: FirebaseFirestore by lazy {
        FirebaseFirestore.getInstance(databaseId)
    }
    val firestoreRepo: AceFirestoreRepository by lazy {
        AceFirestoreRepository(firestore)
    }
    val localDb: AceDatabase by lazy {
        AceDatabase.getInstance(context)
    }
    val aceDao by lazy { localDb.aceDao() }
    val vault: KeystoreVault by lazy { KeystoreVault(context) }
    val costEngine: CostGovernanceEngine by lazy { CostGovernanceEngine() }

    val aiRouter: AiProviderRouter by lazy { AiProviderRouter(vault) }
    val voiceClient: VoiceProviderClient by lazy { VoiceProviderClient(context, vault) }
    val youTubeClient: YouTubeApiClient by lazy { YouTubeApiClient(vault) }
    val socialClient: SocialPublishingClient by lazy { SocialPublishingClient(context, vault) }
    val videoEditor: Media3VideoEditor by lazy { Media3VideoEditor(context) }

    val researchAgent by lazy { YouTubeResearchAgent(youTubeClient, aiRouter, aceDao) }
    val contentIntelAgent by lazy { ContentIntelligenceAgent(aiRouter) }
    val scriptAgent by lazy { ScriptwritingAgent(aiRouter) }
    val factCheckAgent by lazy { FactCheckingAgent(aiRouter) }
    val creativeDirectorAgent by lazy { CreativeDirectorAgent(aiRouter) }
    val voiceAgent by lazy { VoiceGenerationAgent(voiceClient) }
    val visualAgent by lazy { VisualAssetGenerationAgent(aiRouter, videoEditor) }
    val videoEditingAgent by lazy { VideoEditingAgent(videoEditor) }
    val thumbnailMetaAgent by lazy { ThumbnailMetadataAgent(aiRouter, videoEditor) }
    val publishingAgent by lazy { PublishingAgent(youTubeClient, socialClient, aceDao) }
    val analyticsAgent by lazy { PerformanceAnalyticsAgent(youTubeClient) }
    val selfImprovementAgent by lazy { SelfImprovementAgent(aiRouter) }

    val orchestrator: CentralOrchestrator by lazy {
        CentralOrchestrator(
            context = context,
            firestoreRepo = firestoreRepo,
            aceDao = aceDao,
            costEngine = costEngine,
            researchAgent = researchAgent,
            contentIntelAgent = contentIntelAgent,
            scriptAgent = scriptAgent,
            factCheckAgent = factCheckAgent,
            creativeDirectorAgent = creativeDirectorAgent,
            voiceAgent = voiceAgent,
            visualAgent = visualAgent,
            videoEditingAgent = videoEditingAgent,
            thumbnailMetaAgent = thumbnailMetaAgent,
            publishingAgent = publishingAgent,
            analyticsAgent = analyticsAgent,
            selfImprovementAgent = selfImprovementAgent
        )
    }

    companion object {
        @Volatile
        private var INSTANCE: AceContainer? = null

        fun get(context: Context): AceContainer =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: AceContainer(context).also { INSTANCE = it }
            }
    }
}
