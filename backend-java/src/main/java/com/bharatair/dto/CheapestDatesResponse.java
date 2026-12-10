package com.bharatair.dto;

import com.bharatair.entity.RouteEntity;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.List;

public record CheapestDatesResponse(
        @JsonProperty("route") RouteEntity route,
        @JsonProperty("data_type") String dataType,
        @JsonProperty("data_label") String dataLabel,
        @JsonProperty("available_range") DateRangeDto availableRange,
        @JsonProperty("requested_range") DateRangeDto requestedRange,
        @JsonProperty("selected_date") String selectedDate,
        @JsonProperty("selected_fare_inr") Integer selectedFareInr,
        @JsonProperty("cheapest_date") CheapestDateDetail cheapestDate,
        @JsonProperty("other_low_price_dates") List<LowPriceDateDto> otherLowPriceDates,
        @JsonProperty("potential_savings_inr") Integer potentialSavingsInr,
        @JsonProperty("potential_savings_pct") Double potentialSavingsPct,
        @JsonProperty("calendar_dates") List<CalendarDateCell> calendarDates
) {
    public record DateRangeDto(
            @JsonProperty("start_date") String startDate,
            @JsonProperty("end_date") String endDate
    ) {
    }

    public record CheapestDateDetail(
            @JsonProperty("date") String date,
            @JsonProperty("weekday") String weekday,
            @JsonProperty("fare_inr") int fareInr,
            @JsonProperty("mean_inr") Double meanInr,
            @JsonProperty("flight_count") int flightCount,
            @JsonProperty("airline") String airline,
            @JsonProperty("flight_number") String flightNumber
    ) {
    }

    public record LowPriceDateDto(
            @JsonProperty("date") String date,
            @JsonProperty("weekday") String weekday,
            @JsonProperty("fare_inr") int fareInr,
            @JsonProperty("mean_inr") Double meanInr,
            @JsonProperty("flight_count") int flightCount,
            @JsonProperty("airline") String airline,
            @JsonProperty("savings_vs_selected_inr") Integer savingsVsSelectedInr
    ) {
    }

    public record CalendarDateCell(
            @JsonProperty("date") String date,
            @JsonProperty("weekday") String weekday,
            @JsonProperty("flight_count") int flightCount,
            @JsonProperty("fare_inr") Integer fareInr,
            @JsonProperty("mean_inr") Double meanInr,
            @JsonProperty("airline") String airline,
            @JsonProperty("is_cheapest") boolean isCheapest,
            @JsonProperty("is_selected") boolean isSelected,
            @JsonProperty("is_low_price") boolean isLowPrice,
            @JsonProperty("savings_vs_selected_inr") Integer savingsVsSelectedInr
    ) {
    }
}
