package com.bharatair.service.alert;

import com.bharatair.entity.PriceAlertEntity;
import com.bharatair.util.StatsMathUtil;

/**
 * Shared abstract base class for alert evaluation rules.
 */
public abstract class AbstractAlertRule implements AlertEvaluationRule {

    protected static String formatInr(int amount) {
        return "₹" + StatsMathUtil.formatCommaInt(amount);
    }

    @Override
    public final EvaluationOutcome evaluate(PriceAlertEntity alert, int observedFare, int baselineFare) {
        if (alert == null || observedFare <= 0) {
            return EvaluationOutcome.notTriggered();
        }
        return doEvaluate(alert, observedFare, baselineFare);
    }

    protected abstract EvaluationOutcome doEvaluate(PriceAlertEntity alert, int observedFare, int baselineFare);
}
