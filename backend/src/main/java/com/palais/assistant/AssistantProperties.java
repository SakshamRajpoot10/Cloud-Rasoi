package com.palais.assistant;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;

@Component
public class AssistantProperties {

    @Value("${cloud-rasoi.ai.mode:mock}")
    private String mode;

    @Value("${cloud-rasoi.ai.enabled:true}")
    private boolean enabled;

    @Value("${cloud-rasoi.ai.live-allowed:false}")
    private boolean liveAllowed;

    @Value("${cloud-rasoi.ai.daily-budget-inr:0}")
    private int dailyBudgetInr;

    @Value("${cloud-rasoi.ai.web-search-enabled:false}")
    private boolean webSearchEnabled;

    @Value("${cloud-rasoi.ai.voice-remote-enabled:false}")
    private boolean voiceRemoteEnabled;

    @Value("${cloud-rasoi.ai.gemini-enabled:false}")
    private boolean geminiEnabled;

    public String getMode() { return mode; }
    public boolean isEnabled() { return enabled; }
    public boolean isLiveAllowed() { return liveAllowed; }
    public int getDailyBudgetInr() { return dailyBudgetInr; }
    public boolean isWebSearchEnabled() { return webSearchEnabled; }
    public boolean isVoiceRemoteEnabled() { return voiceRemoteEnabled; }
    public boolean isGeminiEnabled() { return geminiEnabled; }

    public Map<String, Object> safeStatus() {
        Map<String, Object> providers = new LinkedHashMap<>();
        providers.put("gemini", Map.of("enabled", geminiEnabled && liveAllowed, "configured", hasEnv("GEMINI_API_KEY"), "mode", "mock"));
        providers.put("groq", Map.of("enabled", liveAllowed && hasEnv("GROQ_API_KEY"), "configured", hasEnv("GROQ_API_KEY"), "mode", "mock"));
        providers.put("openrouter", Map.of("enabled", liveAllowed && hasEnv("OPENROUTER_API_KEY"), "configured", hasEnv("OPENROUTER_API_KEY"), "mode", "mock"));
        providers.put("langsearch", Map.of("enabled", webSearchEnabled && liveAllowed && hasEnv("LANGSEARCH_API_KEY"), "configured", hasEnv("LANGSEARCH_API_KEY"), "mode", "mock"));
        providers.put("exa", Map.of("enabled", webSearchEnabled && liveAllowed && hasEnv("EXA_API_KEY"), "configured", hasEnv("EXA_API_KEY"), "mode", "mock"));

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("enabled", enabled);
        out.put("mode", mode);
        out.put("liveAllowed", liveAllowed);
        out.put("dailyBudgetInr", dailyBudgetInr);
        out.put("voiceRemoteEnabled", voiceRemoteEnabled);
        out.put("webSearchEnabled", webSearchEnabled);
        out.put("retrievalMode", "lexical_hybrid_ready");
        out.put("providers", providers);
        return out;
    }

    private boolean hasEnv(String name) {
        String v = System.getenv(name);
        return v != null && !v.isBlank();
    }
}
