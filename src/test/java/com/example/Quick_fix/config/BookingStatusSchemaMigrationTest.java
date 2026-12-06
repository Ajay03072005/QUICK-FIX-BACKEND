package com.example.Quick_fix.config;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class BookingStatusSchemaMigrationTest {

    @Test
    void appendsTrackingStatusesAtEndPreservingExistingOrder() {
        String existing = "enum('COMPLETED','CONFIRMED','CUSTOMER_CANCELLED','DISPUTED','DRAFT','IN_PROGRESS','PENDING','PROVIDER_ACCEPTED','PROVIDER_CANCELLED','PROVIDER_EN_ROUTE','PROVIDER_REJECTED','PROVIDER_SELECTED','WAITING_FOR_PROVIDER')";
        String expanded = BookingStatusSchemaMigration.buildExpandedEnumSql(existing);

        assertNotNull(expanded);
        assertEquals(
                "enum('COMPLETED','CONFIRMED','CUSTOMER_CANCELLED','DISPUTED','DRAFT','IN_PROGRESS','PENDING','PROVIDER_ACCEPTED','PROVIDER_CANCELLED','PROVIDER_EN_ROUTE','PROVIDER_REJECTED','PROVIDER_SELECTED','WAITING_FOR_PROVIDER','PROVIDER_NEARBY','PROVIDER_ARRIVED')",
                expanded);
    }

    @Test
    void returnsNullWhenAllStatusesAlreadyPresent() {
        String upToDate = "enum('COMPLETED','CONFIRMED','CUSTOMER_CANCELLED','DISPUTED','DRAFT','IN_PROGRESS','PENDING','PROVIDER_ACCEPTED','PROVIDER_CANCELLED','PROVIDER_EN_ROUTE','PROVIDER_REJECTED','PROVIDER_SELECTED','WAITING_FOR_PROVIDER','PROVIDER_NEARBY','PROVIDER_ARRIVED')";
        assertNull(BookingStatusSchemaMigration.buildExpandedEnumSql(upToDate));
    }
}
