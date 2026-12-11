package com.bharatair.service.advisor;

import com.bharatair.config.AppProperties;
import com.bharatair.service.GroqClientService;
import com.bharatair.service.GroqClientService.GroqResult;
import org.springframework.stereotype.Component;

/**
 * Groq LLM-backed explanation strategy when `GROQ_API_KEY` is configured.
 */
@Component
public class GroqAdvisorExplainer extends AbstractAdvisorExplainer {

    private final AppProperties appProperties;
    private final GroqClientService groqClientService;

    public GroqAdvisorExplainer(AppProperties appProperties, GroqClientService groqClientService) {
        this.appProperties = appProperties;
        this.groqClientService = groqClientService;
    }

    @Override
    public boolean isAvailable() {
        return !appProperties.getGroq().getApiKey().isEmpty();
    }

    @Override
    protected ExplanationResult generateExplanation(AdvisorContext context) {
        String provider = "Groq (" + appProperties.getGroq().getModel() + ")";
        GroqResult result = groqClientService.explainAnalytics(context.question(), context.serializedAnalytics());
        if (result.text() != null && !result.text().isBlank()) {
            return new ExplanationResult(result.text(), "groq_llm", true, provider, null);
        }
        return new ExplanationResult(null, "groq_failed", false, provider, result.error());
    }
}
