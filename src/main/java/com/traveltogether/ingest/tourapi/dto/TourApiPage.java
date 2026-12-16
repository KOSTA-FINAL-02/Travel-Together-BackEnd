package com.traveltogether.ingest.tourapi.dto;

import java.util.List;

/**
 * One page of areaBasedList2.
 */
public record TourApiPage(int pageNo, int numOfRows, long totalCount, List<TourApiItem> items) {
}
