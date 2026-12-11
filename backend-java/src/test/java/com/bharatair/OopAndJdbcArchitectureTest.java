package com.bharatair;

import com.bharatair.entity.PriceAlertEntity;
import com.bharatair.exception.BadRequestException;
import com.bharatair.model.AlertType;
import com.bharatair.model.HighlightType;
import com.bharatair.model.NotificationStatus;
import com.bharatair.repository.AbstractJdbcRepository.DatabaseMetadataInfo;
import com.bharatair.repository.RouteRepository;
import com.bharatair.service.alert.AlertEvaluationRule;
import com.bharatair.service.alert.PercentDropAlertRule;
import com.bharatair.service.alert.TargetFareAlertRule;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
@ActiveProfiles("test")
class OopAndJdbcArchitectureTest {

    @Autowired
    private RouteRepository routeRepository;

    @Test
    void polymorphicAlertRulesEvaluateBothAlertTypes() {
        List<AlertEvaluationRule> rules = List.of(new TargetFareAlertRule(), new PercentDropAlertRule());

        PriceAlertEntity targetAlert = new PriceAlertEntity(
                1L, "client-123456", "user@example.com", "BLR-DEL", "BLR", "DEL",
                LocalDate.of(2026, 12, 6), AlertType.TARGET_FARE.code(),
                6000, null, 7500, true, null, null, null, null, NotificationStatus.PENDING.code(), null
        );
        PriceAlertEntity percentAlert = new PriceAlertEntity(
                2L, "client-123456", "user@example.com", "DEL-BOM", "DEL", "BOM",
                LocalDate.of(2026, 12, 6), AlertType.PERCENT_DROP.code(),
                null, 20.0, 10000, true, null, null, null, null, NotificationStatus.PENDING.code(), null
        );

        var targetOutcome = rules.get(0).evaluate(targetAlert, 5500, 7500);
        assertTrue(targetOutcome.triggered());
        assertTrue(targetOutcome.reason().contains("5,500"));

        var pctOutcome = rules.get(1).evaluate(percentAlert, 7500, 10000);
        assertTrue(pctOutcome.triggered());
        assertTrue(pctOutcome.reason().contains("25.0%"));
    }

    @Test
    void enumsAndValidationRejectUnsupportedCodes() {
        assertEquals(AlertType.TARGET_FARE, AlertType.fromCode("target_fare"));
        assertEquals(HighlightType.HIGHEST, HighlightType.fromCode("highest"));
        assertThrows(BadRequestException.class, () -> AlertType.fromCode("invalid"));
    }

    @Test
    void jdbcMetadataInspectsEmbeddedH2Driver() {
        DatabaseMetadataInfo meta = routeRepository.inspectDatabaseMetadata();
        assertTrue(meta.productName().toLowerCase().contains("h2"));
        assertFalse(meta.driverName().isBlank());
    }
}
