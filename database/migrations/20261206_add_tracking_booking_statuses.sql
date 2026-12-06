-- Expand booking.status ENUM on TiDB Cloud / MySQL to support live tracking milestones.
-- Existing ENUM members are preserved in their exact original order to keep stored ordinals intact.

ALTER TABLE `booking`
MODIFY COLUMN `status` enum(
  'COMPLETED',
  'CONFIRMED',
  'CUSTOMER_CANCELLED',
  'DISPUTED',
  'DRAFT',
  'IN_PROGRESS',
  'PENDING',
  'PROVIDER_ACCEPTED',
  'PROVIDER_CANCELLED',
  'PROVIDER_EN_ROUTE',
  'PROVIDER_REJECTED',
  'PROVIDER_SELECTED',
  'WAITING_FOR_PROVIDER',
  'PROVIDER_NEARBY',
  'PROVIDER_ARRIVED'
) NOT NULL;
