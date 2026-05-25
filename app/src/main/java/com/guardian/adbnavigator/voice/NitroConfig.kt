package com.guardian.adbnavigator.voice

/**
 * NitroConfig — Single source of truth for NVIDIA NIM credentials.
 * All NVIDIA-powered services read from here.
 */
object NitroConfig {
    const val NVIDIA_API_KEY = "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"

    // ElevenLabs — Real neural TTS with proven HTTP REST API
    // Adam voice (pNInz6obpgDQGcFmaJgB) - verified working on free tier via terminal test
    const val ELEVENLABS_API_KEY = "sk_f7a7e47555c86711b615a08ed53e42f3be5972b17783fa65"

    const val NIM_CHAT_ENDPOINT = "https://integrate.api.nvidia.com/v1/chat/completions"
    const val NIM_TTS_ENDPOINT = "https://integrate.api.nvidia.com/v1/audio/speech" 
    
    // BRAIN CONFIGURATION: Specialized for Speed vs Intelligence
    const val BRAIN_INTENT  = "meta/llama-3.1-8b-instruct"      // FAST (Intent Resolver)
    const val BRAIN_MISSION = "meta/llama-3.3-70b-instruct"    // SMART (Ralph Loop Agent)
    const val BRAIN_GLM     = "z-ai/glm4.7"                    // USER REQUESTED
    
    // AGENTIC CONFIGURATION
    const val STEP_BUDGET = 20
    const val USE_LOCAL_BYPASS = true
    const val CONTACT_CACHE_TTL_MS = 3600000L // 1 Hour

    /**
     * TACTICAL HYBRID STRATEGY:
     * 1. Local Bypass (CommandResolver) -> 0ms latency for system pulses.
     * 2. Llama 3.1 8B (NIM) -> Chat, ambiguity resolution, results narration.
     * 3. Llama 3.3 70B (NIM) -> Multi-step Ralph Loop missions.
     * 4. ElevenLabs -> Premium neural voice (Adam).
     */
}
