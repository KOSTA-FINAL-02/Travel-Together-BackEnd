package com.traveltogether.ingest.vworld.dto;

import java.util.List;

/**
 * One page of the VWorld place search.
 */
public record VworldPage(long totalCount, List<VworldItem> items) {
}
