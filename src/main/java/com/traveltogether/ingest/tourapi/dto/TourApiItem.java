package com.traveltogether.ingest.tourapi.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * One item of the areaBasedList2 response. All values arrive as strings.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record TourApiItem(
        String contentid,
        String contenttypeid,
        String title,
        String addr1,
        String addr2,
        String zipcode,
        String tel,
        String mapx,
        String mapy,
        String mlevel,
        String firstimage,
        String firstimage2,
        @JsonProperty("cpyrhtDivCd") String cpyrhtDivCd,
        @JsonProperty("lDongRegnCd") String lDongRegnCd,
        @JsonProperty("lDongSignguCd") String lDongSignguCd,
        @JsonProperty("lclsSystm1") String lclsSystm1,
        @JsonProperty("lclsSystm2") String lclsSystm2,
        @JsonProperty("lclsSystm3") String lclsSystm3,
        String createdtime,
        String modifiedtime,
        String areacode,
        String sigungucode,
        String cat1,
        String cat2,
        String cat3
) {
}
