package com.traveltogether.ingest.progress;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

/**
 * Reads and writes collect_progress.
 */
@Repository
public class CollectProgressRepository {

    private static final RowMapper<CollectProgress> ROW_MAPPER = (rs, rowNum) -> new CollectProgress(
            rs.getString("source"),
            rs.getString("target"),
            rs.getInt("next_page"),
            rs.getObject("total_count", Long.class),
            rs.getObject("total_pages", Integer.class),
            rs.getString("status"),
            rs.getString("last_error"));

    private final JdbcTemplate jdbcTemplate;

    public CollectProgressRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    /** Returns the progress row, creating it (page 1, IN_PROGRESS) if it does not exist. */
    public CollectProgress findOrCreate(String source, String target) {
        jdbcTemplate.update("""
                INSERT INTO collect_progress (source, target) VALUES (?, ?)
                ON CONFLICT (source, target) DO NOTHING
                """, source, target);
        return jdbcTemplate.queryForObject("""
                SELECT source, target, next_page, total_count, total_pages, status, last_error
                FROM collect_progress WHERE source = ? AND target = ?
                """, ROW_MAPPER, source, target);
    }

    /** Back to page 1 to collect again from the start. */
    public void reset(String source, String target) {
        jdbcTemplate.update("""
                UPDATE collect_progress
                SET next_page = 1, total_count = NULL, total_pages = NULL,
                    status = 'IN_PROGRESS', last_error = NULL, updated_at = now()
                WHERE source = ? AND target = ?
                """, source, target);
    }

    /** Records that a page was saved. */
    public void savePage(String source, String target, int nextPage, long totalCount, int totalPages, String status) {
        jdbcTemplate.update("""
                UPDATE collect_progress
                SET next_page = ?, total_count = ?, total_pages = ?, status = ?, last_error = NULL, updated_at = now()
                WHERE source = ? AND target = ?
                """, nextPage, totalCount, totalPages, status, source, target);
    }

    /** Records an error. next_page stays, so the same page is requested next time. */
    public void markError(String source, String target, String message) {
        jdbcTemplate.update("""
                UPDATE collect_progress
                SET status = 'ERROR', last_error = ?, updated_at = now()
                WHERE source = ? AND target = ?
                """, message, source, target);
    }
}
