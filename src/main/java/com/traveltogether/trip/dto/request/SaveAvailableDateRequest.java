package com.traveltogether.trip.dto.request;

import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;
import java.util.List;

public record SaveAvailableDateRequest(@NotNull List<@NotNull LocalDate> dates) {

}
