package com.bharatair.service.alert;

import com.bharatair.entity.PriceAlertEntity;
import com.bharatair.model.AlertType;
import org.springframework.stereotype.Component;

/**
 * Triggers when observed fare drops to or below the user's configured target INR threshold.
 */
@Component
public class TargetFareAlertRule extends AbstractAlertRule {

    @Override
    public AlertType supportedType() {
        return AlertType.TARGET_FARE;
    }

    @Override
    protected EvaluationOutcome doEvaluate(PriceAlertEntity alert, int observedFare, int baselineFare) {
        Integer target = alert.targetFareInr();
        if (target == null || observedFare > target) {
            return EvaluationOutcome.notTriggered();
        }
        return EvaluationOutcome.triggered(
                "Observed fare " + formatInr(observedFare) + " met target <= " + formatInr(target)
        );
    }
}
