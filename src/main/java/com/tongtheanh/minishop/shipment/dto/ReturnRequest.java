package com.tongtheanh.minishop.shipment.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import java.util.List;

public record ReturnRequest(@NotEmpty List<@Valid @NotNull Item> items) {

    // goodQuantity can be sold again. The rest is damaged or lost.
    public record Item(@NotNull Long productId, @NotNull @PositiveOrZero Integer goodQuantity) {
    }
}
