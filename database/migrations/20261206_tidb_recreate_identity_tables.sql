-- TiDB-safe non-destructive migration to restore PRIMARY KEY and AUTO_INCREMENT on all 30 remaining active tables.
-- customer_detail and customer_login already have PRIMARY KEY + AUTO_INCREMENT.
-- Uses CREATE TABLE *_new -> INSERT INTO *_new SELECT * FROM * -> RENAME TABLE swap (original data preserved in *_backup).

-- 1. admin_audit_logs (max id = 1)
CREATE TABLE `admin_audit_logs_new` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `action` varchar(255) DEFAULT NULL,
  `actor` varchar(255) DEFAULT NULL,
  `reason` text DEFAULT NULL,
  `target_id` varchar(255) DEFAULT NULL,
  `target_type` varchar(255) DEFAULT NULL,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_bin AUTO_INCREMENT=2;
INSERT INTO `admin_audit_logs_new` SELECT * FROM `admin_audit_logs`;
RENAME TABLE `admin_audit_logs` TO `admin_audit_logs_backup`, `admin_audit_logs_new` TO `admin_audit_logs`;

-- 2. booking (max id = 102)
CREATE TABLE `booking_new` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `booking_date` date NOT NULL,
  `booking_time` time NOT NULL,
  `distance` double NOT NULL,
  `distance_charge` double NOT NULL,
  `payment_status` enum('CREATED','FAILED','PAID','PARTIALLY_REFUNDED','PENDING','REFUNDED','REFUND_PENDING','SUCCESS') NOT NULL,
  `recipient_name` varchar(255) DEFAULT NULL,
  `recipient_phone` varchar(255) DEFAULT NULL,
  `service_price` double NOT NULL,
  `status` enum('COMPLETED','CONFIRMED','CUSTOMER_CANCELLED','DISPUTED','DRAFT','IN_PROGRESS','PENDING','PROVIDER_ACCEPTED','PROVIDER_CANCELLED','PROVIDER_EN_ROUTE','PROVIDER_REJECTED','PROVIDER_SELECTED','WAITING_FOR_PROVIDER') NOT NULL,
  `total_amount` double NOT NULL,
  `unique_id` varchar(6) DEFAULT NULL,
  `customer_id` bigint NOT NULL,
  `provider_id` int DEFAULT NULL,
  `service_id` int NOT NULL,
  `booking_address_id` bigint NOT NULL,
  `version` bigint NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `UK_booking_unique_id` (`unique_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_bin AUTO_INCREMENT=103;
INSERT INTO `booking_new` SELECT * FROM `booking`;
RENAME TABLE `booking` TO `booking_backup`, `booking_new` TO `booking`;

-- 3. booking_address (max id = 107)
CREATE TABLE `booking_address_new` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `address_line_1` varchar(255) DEFAULT NULL,
  `address_line_2` varchar(255) DEFAULT NULL,
  `city` varchar(255) DEFAULT NULL,
  `country` varchar(255) DEFAULT NULL,
  `latitude` double NOT NULL,
  `longitude` double NOT NULL,
  `postal_code` varchar(255) DEFAULT NULL,
  `state` varchar(255) DEFAULT NULL,
  `unique_id` varchar(6) DEFAULT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `UK_booking_address_unique_id` (`unique_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_bin AUTO_INCREMENT=108;
INSERT INTO `booking_address_new` SELECT * FROM `booking_address`;
RENAME TABLE `booking_address` TO `booking_address_backup`, `booking_address_new` TO `booking_address`;

-- 4. booking_pricing_detail (max id = 1)
CREATE TABLE `booking_pricing_detail_new` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `booking_id` bigint NOT NULL,
  `pricing_model` varchar(30) DEFAULT NULL,
  `base_charge` decimal(12,2) DEFAULT NULL,
  `options_charge` decimal(12,2) DEFAULT NULL,
  `package_charge` decimal(12,2) DEFAULT NULL,
  `unit_rate` decimal(12,2) DEFAULT NULL,
  `quantity` decimal(12,2) DEFAULT NULL,
  `unit_label` varchar(50) DEFAULT NULL,
  `package_id` bigint DEFAULT NULL,
  `package_name` varchar(150) DEFAULT NULL,
  `pricing_snapshot_json` text NOT NULL,
  `customer_notes` text DEFAULT NULL,
  `quotation_status` varchar(30) DEFAULT NULL,
  `quotation_notes` text DEFAULT NULL,
  `quoted_price` decimal(12,2) DEFAULT NULL,
  `created_at` timestamp NULL DEFAULT NULL,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_bin AUTO_INCREMENT=2;
INSERT INTO `booking_pricing_detail_new` SELECT * FROM `booking_pricing_detail`;
RENAME TABLE `booking_pricing_detail` TO `booking_pricing_detail_backup`, `booking_pricing_detail_new` TO `booking_pricing_detail`;

-- 5. booking_tracking_points (max id = 0)
CREATE TABLE `booking_tracking_points_new` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `latitude` double NOT NULL,
  `longitude` double NOT NULL,
  `recorded_at` datetime(6) DEFAULT NULL,
  `booking_id` bigint NOT NULL,
  `provider_id` int NOT NULL,
  `heading` double DEFAULT NULL,
  `received_at` datetime(6) DEFAULT NULL,
  `speed` double DEFAULT NULL,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_bin AUTO_INCREMENT=1;
INSERT INTO `booking_tracking_points_new` SELECT * FROM `booking_tracking_points`;
RENAME TABLE `booking_tracking_points` TO `booking_tracking_points_backup`, `booking_tracking_points_new` TO `booking_tracking_points`;

-- 6. commission_rules (max id = 0)
CREATE TABLE `commission_rules_new` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `active` bit(1) DEFAULT NULL,
  `calculation_type` varchar(255) DEFAULT NULL,
  `rule_name` varchar(255) DEFAULT NULL,
  `unique_id` varchar(255) DEFAULT NULL,
  `value` double NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `UK_commission_rules_unique_id` (`unique_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_bin AUTO_INCREMENT=1;
INSERT INTO `commission_rules_new` SELECT * FROM `commission_rules`;
RENAME TABLE `commission_rules` TO `commission_rules_backup`, `commission_rules_new` TO `commission_rules`;

-- 7. customer_address (max id = 8)
CREATE TABLE `customer_address_new` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `address_line1` varchar(255) DEFAULT NULL,
  `address_line2` varchar(255) DEFAULT NULL,
  `address_type` enum('HOME','OFFICE','OTHER') DEFAULT NULL,
  `city` varchar(255) DEFAULT NULL,
  `country` varchar(255) DEFAULT NULL,
  `default_address` bit(1) DEFAULT NULL,
  `latitude` double DEFAULT NULL,
  `longitude` double DEFAULT NULL,
  `postal_code` varchar(255) DEFAULT NULL,
  `state` varchar(255) DEFAULT NULL,
  `customer_id` bigint NOT NULL,
  `unique_id` varchar(255) DEFAULT NULL,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_bin AUTO_INCREMENT=9;
INSERT INTO `customer_address_new` SELECT * FROM `customer_address`;
RENAME TABLE `customer_address` TO `customer_address_backup`, `customer_address_new` TO `customer_address`;

-- 8. customer_contact (max id = 2)
CREATE TABLE `customer_contact_new` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `contact_type` enum('ALTERNATE_MOBILE','LANDLINE','MOBILE') DEFAULT NULL,
  `contact_value` varchar(255) DEFAULT NULL,
  `primary_contact` bit(1) DEFAULT NULL,
  `verified` bit(1) DEFAULT NULL,
  `customer_id` bigint NOT NULL,
  `unique_id` varchar(255) DEFAULT NULL,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_bin AUTO_INCREMENT=3;
INSERT INTO `customer_contact_new` SELECT * FROM `customer_contact`;
RENAME TABLE `customer_contact` TO `customer_contact_backup`, `customer_contact_new` TO `customer_contact`;

-- 9. financial_ledger_entries (max id = 3)
CREATE TABLE `financial_ledger_entries_new` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `amount` double NOT NULL,
  `currency` varchar(255) DEFAULT NULL,
  `description` varchar(255) DEFAULT NULL,
  `direction` varchar(255) DEFAULT NULL,
  `entry_type` varchar(255) DEFAULT NULL,
  `unique_id` varchar(255) DEFAULT NULL,
  `booking_id` bigint DEFAULT NULL,
  `provider_id` int DEFAULT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `UK_financial_ledger_unique_id` (`unique_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_bin AUTO_INCREMENT=4;
INSERT INTO `financial_ledger_entries_new` SELECT * FROM `financial_ledger_entries`;
RENAME TABLE `financial_ledger_entries` TO `financial_ledger_entries_backup`, `financial_ledger_entries_new` TO `financial_ledger_entries`;

-- 10. payment (max id = 0)
CREATE TABLE `payment_new` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `amount` double NOT NULL,
  `currency` varchar(3) DEFAULT NULL,
  `paid_at` datetime(6) DEFAULT NULL,
  `payment_method` varchar(30) DEFAULT NULL,
  `razorpay_order_id` varchar(100) DEFAULT NULL,
  `razorpay_payment_id` varchar(100) DEFAULT NULL,
  `razorpay_signature` varchar(255) DEFAULT NULL,
  `status` enum('CREATED','FAILED','PAID','PARTIALLY_REFUNDED','PENDING','REFUNDED','REFUND_PENDING','SUCCESS') NOT NULL,
  `unique_id` varchar(50) DEFAULT NULL,
  `booking_id` bigint NOT NULL,
  `created_at` datetime DEFAULT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `UK_payment_unique_id` (`unique_id`),
  KEY `idx_payment_booking` (`booking_id`),
  KEY `idx_payment_order` (`razorpay_order_id`),
  KEY `idx_payment_status` (`status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_bin AUTO_INCREMENT=1;
INSERT INTO `payment_new` SELECT * FROM `payment`;
RENAME TABLE `payment` TO `payment_backup`, `payment_new` TO `payment`;

-- 11. payouts (max id = 0)
CREATE TABLE `payouts_new` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `amount` double NOT NULL,
  `paid_at` datetime(6) DEFAULT NULL,
  `provider_payout_ref` varchar(255) DEFAULT NULL,
  `status` varchar(255) DEFAULT NULL,
  `unique_id` varchar(255) DEFAULT NULL,
  `provider_id` int NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `UK_payouts_unique_id` (`unique_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_bin AUTO_INCREMENT=1;
INSERT INTO `payouts_new` SELECT * FROM `payouts`;
RENAME TABLE `payouts` TO `payouts_backup`, `payouts_new` TO `payouts`;

-- 12. provider (max id = 11)
CREATE TABLE `provider_new` (
  `id` int NOT NULL AUTO_INCREMENT,
  `email` varchar(255) DEFAULT NULL,
  `name` varchar(255) DEFAULT NULL,
  `phone_number` varchar(255) DEFAULT NULL,
  `unique_id` varchar(255) DEFAULT NULL,
  `availability_status` varchar(255) DEFAULT NULL,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_bin AUTO_INCREMENT=12;
INSERT INTO `provider_new` SELECT * FROM `provider`;
RENAME TABLE `provider` TO `provider_backup`, `provider_new` TO `provider`;

-- 13. provider_address (max id = 7)
CREATE TABLE `provider_address_new` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `address_line_1` varchar(255) DEFAULT NULL,
  `address_line_2` varchar(255) DEFAULT NULL,
  `address_type` varchar(255) DEFAULT NULL,
  `city` varchar(255) DEFAULT NULL,
  `country` varchar(255) DEFAULT NULL,
  `postal_code` varchar(255) DEFAULT NULL,
  `is_primary` bit(1) DEFAULT NULL,
  `state` varchar(255) DEFAULT NULL,
  `provider_id` int NOT NULL,
  `latitude` double DEFAULT NULL,
  `longitude` double DEFAULT NULL,
  `unique_id` varchar(255) DEFAULT NULL,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_bin AUTO_INCREMENT=8;
INSERT INTO `provider_address_new` SELECT * FROM `provider_address`;
RENAME TABLE `provider_address` TO `provider_address_backup`, `provider_address_new` TO `provider_address`;

-- 14. provider_auth (max id = 7)
CREATE TABLE `provider_auth_new` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `email` varchar(255) DEFAULT NULL,
  `last_login_at` datetime(6) DEFAULT NULL,
  `password` varchar(255) DEFAULT NULL,
  `provider_id` int NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `UK_provider_auth_email` (`email`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_bin AUTO_INCREMENT=8;
INSERT INTO `provider_auth_new` SELECT * FROM `provider_auth`;
RENAME TABLE `provider_auth` TO `provider_auth_backup`, `provider_auth_new` TO `provider_auth`;

-- 15. provider_availability (max id = 42)
CREATE TABLE `provider_availability_new` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `end_time` time DEFAULT NULL,
  `is_working_day` bit(1) DEFAULT NULL,
  `start_time` time DEFAULT NULL,
  `weekday` int NOT NULL,
  `provider_id` int NOT NULL,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_bin AUTO_INCREMENT=43;
INSERT INTO `provider_availability_new` SELECT * FROM `provider_availability`;
RENAME TABLE `provider_availability` TO `provider_availability_backup`, `provider_availability_new` TO `provider_availability`;

-- 16. provider_contact (max id = 0)
CREATE TABLE `provider_contact_new` (
  `id` int NOT NULL AUTO_INCREMENT,
  `contact_type_id` bigint DEFAULT NULL,
  `email` varchar(255) DEFAULT NULL,
  `first_name` varchar(255) DEFAULT NULL,
  `last_name` varchar(255) DEFAULT NULL,
  `phone_number` varchar(255) DEFAULT NULL,
  `is_primary` bit(1) DEFAULT NULL,
  `provider_id` int NOT NULL,
  `unique_id` varchar(255) DEFAULT NULL,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_bin AUTO_INCREMENT=1;
INSERT INTO `provider_contact_new` SELECT * FROM `provider_contact`;
RENAME TABLE `provider_contact` TO `provider_contact_backup`, `provider_contact_new` TO `provider_contact`;

-- 17. provider_document (max id = 0)
CREATE TABLE `provider_document_new` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `document_number` varchar(255) DEFAULT NULL,
  `document_type` enum('AADHAAR','DRIVING_LICENSE','GST_CERTIFICATE','INSURANCE','PAN','PASSPORT') DEFAULT NULL,
  `expiry_date` date DEFAULT NULL,
  `file_name` varchar(255) DEFAULT NULL,
  `file_path` text DEFAULT NULL,
  `file_url` text DEFAULT NULL,
  `issue_date` date DEFAULT NULL,
  `status` varchar(255) DEFAULT NULL,
  `provider_id` int NOT NULL,
  `unique_id` varchar(255) DEFAULT NULL,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_bin AUTO_INCREMENT=1;
INSERT INTO `provider_document_new` SELECT * FROM `provider_document`;
RENAME TABLE `provider_document` TO `provider_document_backup`, `provider_document_new` TO `provider_document`;

-- 18. provider_earnings (max id = 1)
CREATE TABLE `provider_earnings_new` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `commission_amount` double NOT NULL,
  `gross_amount` double NOT NULL,
  `net_amount` double NOT NULL,
  `status` varchar(255) DEFAULT NULL,
  `unique_id` varchar(255) DEFAULT NULL,
  `booking_id` bigint NOT NULL,
  `provider_id` int NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `UK_provider_earnings_unique_id` (`unique_id`),
  UNIQUE KEY `UK_provider_earnings_booking_id` (`booking_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_bin AUTO_INCREMENT=2;
INSERT INTO `provider_earnings_new` SELECT * FROM `provider_earnings`;
RENAME TABLE `provider_earnings` TO `provider_earnings_backup`, `provider_earnings_new` TO `provider_earnings`;

-- 19. provider_service_application (max id = 2)
CREATE TABLE `provider_service_application_new` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `admin_notes` text DEFAULT NULL,
  `certifications` text DEFAULT NULL,
  `experience_years` int DEFAULT NULL,
  `notes` text DEFAULT NULL,
  `rejection_reason` text DEFAULT NULL,
  `service_area` varchar(255) DEFAULT NULL,
  `status` varchar(50) DEFAULT NULL,
  `unique_id` varchar(32) DEFAULT NULL,
  `provider_id` int NOT NULL,
  `service_id` int NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `UK_psa_unique_id` (`unique_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_bin AUTO_INCREMENT=3;
INSERT INTO `provider_service_application_new` SELECT * FROM `provider_service_application`;
RENAME TABLE `provider_service_application` TO `provider_service_application_backup`, `provider_service_application_new` TO `provider_service_application`;

-- 20. provider_service_history (max id = 5)
CREATE TABLE `provider_service_history_new` (
  `id` int NOT NULL AUTO_INCREMENT,
  `created_date` datetime(6) DEFAULT NULL,
  `end_date` date DEFAULT NULL,
  `notes` text DEFAULT NULL,
  `service` varchar(100) DEFAULT NULL,
  `start_date` date DEFAULT NULL,
  `status` varchar(255) DEFAULT NULL,
  `updated_date` datetime(6) DEFAULT NULL,
  `provider_id` int NOT NULL,
  `unique_id` varchar(255) DEFAULT NULL,
  `booking_id` bigint DEFAULT NULL,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_bin AUTO_INCREMENT=6;
INSERT INTO `provider_service_history_new` SELECT * FROM `provider_service_history`;
RENAME TABLE `provider_service_history` TO `provider_service_history_backup`, `provider_service_history_new` TO `provider_service_history`;

-- 21. refunds (max id = 0)
CREATE TABLE `refunds_new` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `amount` double NOT NULL,
  `gateway_refund_ref` varchar(255) DEFAULT NULL,
  `reason` varchar(255) DEFAULT NULL,
  `status` varchar(255) DEFAULT NULL,
  `unique_id` varchar(255) DEFAULT NULL,
  `booking_id` bigint NOT NULL,
  `payment_id` bigint NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `UK_refunds_unique_id` (`unique_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_bin AUTO_INCREMENT=1;
INSERT INTO `refunds_new` SELECT * FROM `refunds`;
RENAME TABLE `refunds` TO `refunds_backup`, `refunds_new` TO `refunds`;

-- 22. reviews (max id = 0)
CREATE TABLE `reviews_new` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `comment` text DEFAULT NULL,
  `rating` int NOT NULL,
  `status` varchar(255) DEFAULT NULL,
  `unique_id` varchar(255) DEFAULT NULL,
  `booking_id` bigint NOT NULL,
  `customer_id` bigint NOT NULL,
  `provider_id` int NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `UK_reviews_unique_id` (`unique_id`),
  UNIQUE KEY `UK_reviews_booking_id` (`booking_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_bin AUTO_INCREMENT=1;
INSERT INTO `reviews_new` SELECT * FROM `reviews`;
RENAME TABLE `reviews` TO `reviews_backup`, `reviews_new` TO `reviews`;

-- 23. service (max id = 56)
CREATE TABLE `service_new` (
  `id` int NOT NULL AUTO_INCREMENT,
  `active` bit(1) DEFAULT NULL,
  `description` text DEFAULT NULL,
  `service_charge` double NOT NULL,
  `service_type` varchar(100) DEFAULT NULL,
  `unique_id` varchar(20) DEFAULT NULL,
  `pricing_model` varchar(30) DEFAULT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `UK_service_unique_id` (`unique_id`),
  UNIQUE KEY `UK_service_type` (`service_type`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_bin AUTO_INCREMENT=57;
INSERT INTO `service_new` SELECT * FROM `service`;
RENAME TABLE `service` TO `service_backup`, `service_new` TO `service`;

-- 24. service_guidance (max id = 56)
CREATE TABLE `service_guidance_new` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `active` bit(1) DEFAULT NULL,
  `earning_basis` varchar(100) DEFAULT NULL,
  `eligibility_criteria` text DEFAULT NULL,
  `estimated_duration` varchar(100) DEFAULT NULL,
  `estimated_earning_max` double DEFAULT NULL,
  `estimated_earning_min` double DEFAULT NULL,
  `exclusions` text DEFAULT NULL,
  `inclusions` text DEFAULT NULL,
  `min_experience_years` int DEFAULT NULL,
  `overview` text DEFAULT NULL,
  `responsibilities` text DEFAULT NULL,
  `safety_instructions` text DEFAULT NULL,
  `service_id` int NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `UK_service_guidance_service_id` (`service_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_bin AUTO_INCREMENT=57;
INSERT INTO `service_guidance_new` SELECT * FROM `service_guidance`;
RENAME TABLE `service_guidance` TO `service_guidance_backup`, `service_guidance_new` TO `service_guidance`;

-- 25. service_guidance_item (max id = 202)
CREATE TABLE `service_guidance_item_new` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `item_type` varchar(30) DEFAULT NULL,
  `is_mandatory` bit(1) DEFAULT NULL,
  `name` varchar(255) DEFAULT NULL,
  `notes` varchar(255) DEFAULT NULL,
  `guidance_id` bigint NOT NULL,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_bin AUTO_INCREMENT=203;
INSERT INTO `service_guidance_item_new` SELECT * FROM `service_guidance_item`;
RENAME TABLE `service_guidance_item` TO `service_guidance_item_backup`, `service_guidance_item_new` TO `service_guidance_item`;

-- 26. service_option (max id = 64)
CREATE TABLE `service_option_new` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `group_id` bigint NOT NULL,
  `option_name` varchar(150) DEFAULT NULL,
  `additional_charge` decimal(12,2) DEFAULT NULL,
  `active` tinyint(1) DEFAULT NULL,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_bin AUTO_INCREMENT=65;
INSERT INTO `service_option_new` SELECT * FROM `service_option`;
RENAME TABLE `service_option` TO `service_option_backup`, `service_option_new` TO `service_option`;

-- 27. service_option_group (max id = 48)
CREATE TABLE `service_option_group_new` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `service_id` int NOT NULL,
  `group_name` varchar(150) DEFAULT NULL,
  `selection_type` varchar(20) DEFAULT NULL,
  `is_required` tinyint(1) DEFAULT NULL,
  `min_selections` int DEFAULT NULL,
  `max_selections` int DEFAULT NULL,
  `active` tinyint(1) DEFAULT NULL,
  `input_type` varchar(30) DEFAULT NULL,
  `unit_rate` decimal(12,2) DEFAULT NULL,
  `unit_label` varchar(50) DEFAULT NULL,
  `min_value` decimal(12,2) DEFAULT NULL,
  `max_value` decimal(12,2) DEFAULT NULL,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_bin AUTO_INCREMENT=49;
INSERT INTO `service_option_group_new` SELECT * FROM `service_option_group`;
RENAME TABLE `service_option_group` TO `service_option_group_backup`, `service_option_group_new` TO `service_option_group`;

-- 28. service_package (max id = 18)
CREATE TABLE `service_package_new` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `service_id` int NOT NULL,
  `package_name` varchar(150) DEFAULT NULL,
  `description` varchar(500) DEFAULT NULL,
  `package_price` decimal(12,2) DEFAULT NULL,
  `active` tinyint(1) DEFAULT NULL,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_bin AUTO_INCREMENT=19;
INSERT INTO `service_package_new` SELECT * FROM `service_package`;
RENAME TABLE `service_package` TO `service_package_backup`, `service_package_new` TO `service_package`;

-- 29. support_ticket_messages (max id = 0)
CREATE TABLE `support_ticket_messages_new` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `message_body` text NOT NULL,
  `sender_name` varchar(255) DEFAULT NULL,
  `sender_role` varchar(255) DEFAULT NULL,
  `visibility` varchar(255) DEFAULT NULL,
  `ticket_id` bigint NOT NULL,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_bin AUTO_INCREMENT=1;
INSERT INTO `support_ticket_messages_new` SELECT * FROM `support_ticket_messages`;
RENAME TABLE `support_ticket_messages` TO `support_ticket_messages_backup`, `support_ticket_messages_new` TO `support_ticket_messages`;

-- 30. support_tickets (max id = 0)
CREATE TABLE `support_tickets_new` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `assigned_to_agent` varchar(255) DEFAULT NULL,
  `category` varchar(255) DEFAULT NULL,
  `priority` varchar(255) DEFAULT NULL,
  `resolution_notes` text DEFAULT NULL,
  `resolved_at` datetime(6) DEFAULT NULL,
  `status` varchar(255) DEFAULT NULL,
  `subject` varchar(255) DEFAULT NULL,
  `unique_id` varchar(255) DEFAULT NULL,
  `booking_id` bigint DEFAULT NULL,
  `customer_id` bigint DEFAULT NULL,
  `provider_id` int DEFAULT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `UK_support_tickets_unique_id` (`unique_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_bin AUTO_INCREMENT=1;
INSERT INTO `support_tickets_new` SELECT * FROM `support_tickets`;
RENAME TABLE `support_tickets` TO `support_tickets_backup`, `support_tickets_new` TO `support_tickets`;
