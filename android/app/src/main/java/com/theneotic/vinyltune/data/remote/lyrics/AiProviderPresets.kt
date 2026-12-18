package com.theneotic.vinyltune.data.remote.lyrics

/**
 * Bring-Your-Own-Key (BYOK) AI provider presets for multi-language lyrics translation,
 * romanization, and contextual liner-note enrichment.
 */
data class AiProviderPreset(
    val id: String,
    val displayName: String,
    val baseUrl: String,
    val defaultModel: String,
    val models: List<String>,
)

object AiProviderPresets {
    val all: List<AiProviderPreset> = listOf(
        AiProviderPreset(
            id = "gemini",
            displayName = "Google Gemini",
            baseUrl = "https://generativelanguage.googleapis.com/v1beta/openai/",
            defaultModel = "gemini-2.5-flash",
            models = listOf("gemini-2.5-flash", "gemini-2.5-pro", "gemini-2.0-flash"),
        ),
        AiProviderPreset(
            id = "openai",
            displayName = "OpenAI",
            baseUrl = "https://api.openai.com/v1/",
            defaultModel = "gpt-4o-mini",
            models = listOf("gpt-4o-mini", "gpt-4.1-mini", "gpt-4o"),
        ),
        AiProviderPreset(
            id = "openrouter",
            displayName = "OpenRouter",
            baseUrl = "https://openrouter.ai/api/v1/",
            defaultModel = "google/gemini-2.5-flash",
            models = listOf("google/gemini-2.5-flash", "anthropic/claude-3.5-haiku", "meta-llama/llama-3.3-70b-instruct"),
        ),
        AiProviderPreset(
            id = "anthropic",
            displayName = "Anthropic Claude",
            baseUrl = "https://api.anthropic.com/v1/",
            defaultModel = "claude-3-5-haiku-latest",
            models = listOf("claude-3-5-haiku-latest", "claude-sonnet-4-0"),
        ),
        AiProviderPreset(
            id = "groq",
            displayName = "Groq",
            baseUrl = "https://api.groq.com/openai/v1/",
            defaultModel = "llama-3.3-70b-versatile",
            models = listOf("llama-3.3-70b-versatile", "mixtral-8x7b-32768"),
        ),
        AiProviderPreset(
            id = "deepseek",
            displayName = "DeepSeek",
            baseUrl = "https://api.deepseek.com/v1/",
            defaultModel = "deepseek-chat",
            models = listOf("deepseek-chat", "deepseek-reasoner"),
        ),
        AiProviderPreset(
            id = "mistral",
            displayName = "Mistral AI",
            baseUrl = "https://api.mistral.ai/v1/",
            defaultModel = "mistral-small-latest",
            models = listOf("mistral-small-latest", "mistral-medium-latest"),
        ),
        AiProviderPreset(
            id = "ollama",
            displayName = "Custom / Local Ollama",
            baseUrl = "http://127.0.0.1:11434/v1/",
            defaultModel = "llama3.2",
            models = listOf("llama3.2", "qwen2.5:7b", "gemma3:4b"),
        ),
    )

    fun byId(id: String?): AiProviderPreset =
        all.firstOrNull { it.id == id } ?: all.first()
}
