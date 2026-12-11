package com.bharatair.service.alert;

import com.bharatair.entity.PriceAlertEntity;
import com.bharatair.model.AlertType;

/**
 * Polymorphic strategy interface for evaluating whether a price alert condition is satisfied.
 */
public interface AlertEvaluationRule {

    AlertType supportedType();

    EvaluationOutcome evaluate(PriceAlertEntity alert, int observedFare, int baselineFare);

    record EvaluationOutcome(boolean triggered, String reason) {
        public static EvaluationOutcome notTriggered() {
            return new EvaluationOutcome(false, "");
        }

        public static EvaluationOutcome triggered(String reason) {
            return new EvaluationOutcome(true, reason);
        }
    }
}
