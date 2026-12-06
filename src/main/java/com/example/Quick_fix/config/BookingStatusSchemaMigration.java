package com.example.Quick_fix.config;

import java.sql.Connection;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.sql.DataSource;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import com.example.Quick_fix.Enums.BookingStatus;

import lombok.RequiredArgsConstructor;

/**
 * Ensures MySQL/TiDB booking.status ENUM includes newer tracking states (PROVIDER_NEARBY, PROVIDER_ARRIVED)
 * without altering the ordinal order of existing enum entries.
 */
@Component
@RequiredArgsConstructor
public class BookingStatusSchemaMigration {

    private static final Logger log = LoggerFactory.getLogger(BookingStatusSchemaMigration.class);
    private static final Pattern ENUM_ITEM_PATTERN = Pattern.compile("'([^']+)'");

    private final DataSource dataSource;
    private final JdbcTemplate jdbcTemplate;

    @EventListener(ApplicationReadyEvent.class)
    public void ensureBookingStatusEnumSupportsTrackingStates() {
        try (Connection connection = dataSource.getConnection()) {
            String product = connection.getMetaData().getDatabaseProductName();
            if (product == null || product.toLowerCase().contains("h2")) {
                return;
            }
        } catch (Exception ex) {
            log.debug("Skipping booking.status enum inspection: {}", ex.getMessage());
            return;
        }

        try {
            String columnType = jdbcTemplate.queryForObject(
                    "SELECT COLUMN_TYPE FROM INFORMATION_SCHEMA.COLUMNS "
                            + "WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'booking' AND COLUMN_NAME = 'status'",
                    String.class);

            if (columnType == null || !columnType.trim().toLowerCase().startsWith("enum(")) {
                return;
            }

            String expandedEnumSql = buildExpandedEnumSql(columnType);
            if (expandedEnumSql == null) {
                return;
            }

            jdbcTemplate.execute("ALTER TABLE booking MODIFY COLUMN status " + expandedEnumSql + " NOT NULL");
            log.info("Updated booking.status ENUM to include live tracking states: {}", expandedEnumSql);
        } catch (Exception ex) {
            log.warn("Could not auto-alter booking.status ENUM (run database/migrations/20261206_add_tracking_booking_statuses.sql manually if needed): {}",
                    ex.getMessage());
        }
    }

    static String buildExpandedEnumSql(String existingColumnType) {
        List<String> ordered = new ArrayList<>();
        Set<String> seen = new LinkedHashSet<>();

        Matcher matcher = ENUM_ITEM_PATTERN.matcher(existingColumnType);
        while (matcher.find()) {
            String literal = matcher.group(1);
            if (seen.add(literal)) {
                ordered.add(literal);
            }
        }

        boolean changed = false;
        for (BookingStatus status : BookingStatus.values()) {
            if (seen.add(status.name())) {
                ordered.add(status.name());
                changed = true;
            }
        }

        if (!changed || ordered.isEmpty()) {
            return null;
        }

        StringBuilder sb = new StringBuilder("enum(");
        for (int i = 0; i < ordered.size(); i++) {
            if (i > 0) sb.append(',');
            sb.append('\'').append(ordered.get(i)).append('\'');
        }
        sb.append(')');
        return sb.toString();
    }
}
