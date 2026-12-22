package com.traveltogether.ingest.boundary;

/**
 * One eup/myeon/dong boundary read from a SHP file.
 *
 * @param emdCode 8-digit legal-dong code (sido 2 + sigungu 3 + eup/myeon/dong 3)
 * @param emdName eup/myeon/dong name
 * @param wkb     polygon in EPSG:5186 as WKB
 */
public record EmdBoundaryRow(String emdCode, String emdName, byte[] wkb) {
}
