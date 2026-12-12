package com.traveltogether.ingest.tourapi.repository;

import com.traveltogether.ingest.tourapi.dto.TourApiItem;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.Arrays;
import java.util.List;

/**
 * Upserts into tour_api_place. Receiving the same contentid again updates the row.
 */
@Repository
public class TourApiPlaceRepository {

    private static final String UPSERT_SQL = """
            INSERT INTO tour_api_place (
                contentid, contenttypeid, title, addr1, addr2, zipcode, tel, mapx, mapy, mlevel,
                firstimage, firstimage2, cpyrht_div_cd, l_dong_regn_cd, l_dong_signgu_cd,
                lcls_systm1, lcls_systm2, lcls_systm3, createdtime, modifiedtime,
                areacode, sigungucode, cat1, cat2, cat3
            ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            ON CONFLICT (contentid) DO UPDATE SET
                contenttypeid = EXCLUDED.contenttypeid,
                title = EXCLUDED.title,
                addr1 = EXCLUDED.addr1,
                addr2 = EXCLUDED.addr2,
                zipcode = EXCLUDED.zipcode,
                tel = EXCLUDED.tel,
                mapx = EXCLUDED.mapx,
                mapy = EXCLUDED.mapy,
                mlevel = EXCLUDED.mlevel,
                firstimage = EXCLUDED.firstimage,
                firstimage2 = EXCLUDED.firstimage2,
                cpyrht_div_cd = EXCLUDED.cpyrht_div_cd,
                l_dong_regn_cd = EXCLUDED.l_dong_regn_cd,
                l_dong_signgu_cd = EXCLUDED.l_dong_signgu_cd,
                lcls_systm1 = EXCLUDED.lcls_systm1,
                lcls_systm2 = EXCLUDED.lcls_systm2,
                lcls_systm3 = EXCLUDED.lcls_systm3,
                createdtime = EXCLUDED.createdtime,
                modifiedtime = EXCLUDED.modifiedtime,
                areacode = EXCLUDED.areacode,
                sigungucode = EXCLUDED.sigungucode,
                cat1 = EXCLUDED.cat1,
                cat2 = EXCLUDED.cat2,
                cat3 = EXCLUDED.cat3,
                updated_at = now()
            """;

    private final JdbcTemplate jdbcTemplate;

    public TourApiPlaceRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    /** @return number of rows inserted or updated */
    public int upsertAll(List<TourApiItem> items) {
        List<TourApiItem> valid = items.stream()
                .filter(item -> item.contentid() != null && !item.contentid().isBlank())
                .toList();
        if (valid.isEmpty()) {
            return 0;
        }
        List<Object[]> args = valid.stream()
                .map(i -> new Object[]{
                        i.contentid(), i.contenttypeid(), i.title(), i.addr1(), i.addr2(), i.zipcode(), i.tel(),
                        i.mapx(), i.mapy(), i.mlevel(), i.firstimage(), i.firstimage2(), i.cpyrhtDivCd(),
                        i.lDongRegnCd(), i.lDongSignguCd(), i.lclsSystm1(), i.lclsSystm2(), i.lclsSystm3(),
                        i.createdtime(), i.modifiedtime(), i.areacode(), i.sigungucode(), i.cat1(), i.cat2(), i.cat3()})
                .toList();
        int[] counts = jdbcTemplate.batchUpdate(UPSERT_SQL, args);
        return Arrays.stream(counts).map(c -> Math.max(c, 0)).sum();
    }
}
