package com.traveltogether.trip.dto.response;

import java.time.LocalDate;
import java.util.List;

public record SaveAvailableDateResponse(List<LocalDate> dates) {
    public static SaveAvailableDateResponse of(List<LocalDate> dates) {
        return new SaveAvailableDateResponse(dates);
    }

}

