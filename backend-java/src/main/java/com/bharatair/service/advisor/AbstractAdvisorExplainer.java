package com.bharatair.service.advisor;

/**
 * Abstract base class providing common validation and fallback helpers for advisor explainers.
 */
public abstract class AbstractAdvisorExplainer implements AdvisorExplanationStrategy {

    @Override
    public final ExplanationResult explain(AdvisorContext context) {
        if (context == null || context.question() == null || context.question().isBlank()) {
            return new ExplanationResult("", "unavailable", false, null, "Question must not be blank.");
        }
        return generateExplanation(context);
    }

    protected abstract ExplanationResult generateExplanation(AdvisorContext context);
}
