package com.traveltogether.ingest.vworld.repository;

import com.traveltogether.ingest.vworld.dto.VworldItem;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.Arrays;
import java.util.List;

/**
 * Upserts into vworld_place. Receiving the same VWorld id again updates the row.
 */
@Repository
public class VworldPlaceRepository {

    private static final String UPSERT_SQL = """
            INSERT INTO vworld_place (
                vworld_id, title, category, address_road, address_parcel, point_x, point_y, query_category
            ) VALUES (?, ?, ?, ?, ?, ?, ?, ?)
            ON CONFLICT (vworld_id) DO UPDATE SET
                title = EXCLUDED.title,
                category = EXCLUDED.category,
                address_road = EXCLUDED.address_road,
                address_parcel = EXCLUDED.address_parcel,
                point_x = EXCLUDED.point_x,
                point_y = EXCLUDED.point_y,
                query_category = EXCLUDED.query_category,
                updated_at = now()
            """;

    private final JdbcTemplate jdbcTemplate;

    public VworldPlaceRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    /** @return number of rows inserted or updated */
    public int upsertAll(List<VworldItem> items, String queryCategory) {
        List<VworldItem> valid = items.stream()
                .filter(item -> item.id() != null && !item.id().isBlank())
                .toList();
        if (valid.isEmpty()) {
            return 0;
        }
        List<Object[]> args = valid.stream()
                .map(i -> new Object[]{
                        i.id(), i.title(), i.category(),
                        i.address() == null ? null : i.address().road(),
                        i.address() == null ? null : i.address().parcel(),
                        i.point() == null ? null : i.point().x(),
                        i.point() == null ? null : i.point().y(),
                        queryCategory})
                .toList();
        int[] counts = jdbcTemplate.batchUpdate(UPSERT_SQL, args);
        return Arrays.stream(counts).map(c -> Math.max(c, 0)).sum();
    }
}
