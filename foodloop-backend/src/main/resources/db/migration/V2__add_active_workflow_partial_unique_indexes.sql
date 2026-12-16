-- FoodLoop V2 Active Workflow Partial Unique Indexes
-- Enforces database-level uniqueness invariants alongside service-layer pessimistic locking:
--   1. At most one active (PENDING or APPROVED) request per (food_donation_id, ngo_organisation_id).
--      REJECTED and CANCELLED requests remain historical and allow future replacement requests.
--   2. At most one blocking pickup per donation_request_id (SCHEDULED, CONFIRMED, IN_PROGRESS, COMPLETED).
--      CANCELLED and FAILED pickups permit replacement scheduling; COMPLETED permanently blocks replacement.

CREATE UNIQUE INDEX IF NOT EXISTS uk_donation_requests_active_ngo
    ON donation_requests (food_donation_id, ngo_organisation_id)
    WHERE status IN ('PENDING', 'APPROVED');

CREATE UNIQUE INDEX IF NOT EXISTS uk_pickups_active_request
    ON pickups (donation_request_id)
    WHERE status IN ('SCHEDULED', 'CONFIRMED', 'IN_PROGRESS', 'COMPLETED');
