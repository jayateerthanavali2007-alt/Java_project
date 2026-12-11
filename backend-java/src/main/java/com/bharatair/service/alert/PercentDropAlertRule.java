package com.bharatair.service.alert;

import com.bharatair.entity.PriceAlertEntity;
import com.bharatair.model.AlertType;
import java.util.Locale;
import org.springframework.stereotype.Component;

/**
 * Triggers when observed fare falls by at least the configured percentage below baseline.
 */
@Component
public class PercentDropAlertRule extends AbstractAlertRule {

    @Override
    public AlertType supportedType() {
        return AlertType.PERCENT_DROP;
    }

    @Override
    protected EvaluationOutcome doEvaluate(PriceAlertEntity alert, int observedFare, int baselineFare) {
        Double reqPct = alert.percentDrop();
        if (reqPct == null || baselineFare <= 0) {
            return EvaluationOutcome.notTriggered();
        }
        double actualPct = ((baselineFare - observedFare) / (double) baselineFare) * 100.0;
        if (actualPct < reqPct) {
            return EvaluationOutcome.notTriggered();
        }
        String reason = String.format(
                Locale.US,
                "Fare dropped %.1f%% from %s to %s (target >= %.1f%%)",
                actualPct,
                formatInr(baselineFare),
                formatInr(observedFare),
                reqPct
        );
        return EvaluationOutcome.triggered(reason);
    }
}
