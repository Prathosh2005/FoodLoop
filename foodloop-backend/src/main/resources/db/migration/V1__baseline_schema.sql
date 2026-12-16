-- FoodLoop V1 Baseline PostgreSQL Schema
-- Matches the JPA/Hibernate entity definitions across Modules 1 through 8.7.5B.
-- No cascade deletes are defined on foreign keys to preserve operational and verification audit records.

CREATE TABLE organisations (
    id uuid NOT NULL,
    created_at timestamp(6) NOT NULL,
    updated_at timestamp(6) NOT NULL,
    name varchar(255) NOT NULL,
    type varchar(50) NOT NULL,
    description varchar(1000),
    email varchar(255) NOT NULL,
    phone_number varchar(50),
    registration_number varchar(100) NOT NULL,
    address varchar(500),
    verification_status varchar(50) NOT NULL,
    verified_at timestamp(6),
    reviewed_at timestamp(6),
    reviewed_by_user_id uuid,
    review_reason varchar(500),
    version bigint,
    CONSTRAINT pk_organisations PRIMARY KEY (id),
    CONSTRAINT uk_organisations_email UNIQUE (email),
    CONSTRAINT uk_organisations_reg_num UNIQUE (registration_number)
);

CREATE INDEX idx_organisations_verification_status
    ON organisations (verification_status);

CREATE INDEX idx_organisations_status_type_created
    ON organisations (verification_status, type, created_at);

CREATE TABLE users (
    id uuid NOT NULL,
    created_at timestamp(6) NOT NULL,
    updated_at timestamp(6) NOT NULL,
    first_name varchar(100) NOT NULL,
    last_name varchar(100) NOT NULL,
    email varchar(255) NOT NULL,
    password_hash varchar(255) NOT NULL,
    phone_number varchar(50),
    role varchar(50) NOT NULL,
    status varchar(50) NOT NULL,
    organization_id uuid,
    CONSTRAINT pk_users PRIMARY KEY (id),
    CONSTRAINT uk_users_email UNIQUE (email),
    CONSTRAINT fk_users_organization FOREIGN KEY (organization_id) REFERENCES organisations (id)
);

ALTER TABLE organisations
    ADD CONSTRAINT fk_organisations_reviewed_by_user
    FOREIGN KEY (reviewed_by_user_id) REFERENCES users (id);

CREATE TABLE food_donations (
    id uuid NOT NULL,
    created_at timestamp(6) NOT NULL,
    updated_at timestamp(6) NOT NULL,
    title varchar(200) NOT NULL,
    description varchar(2000),
    food_category varchar(50) NOT NULL,
    quantity numeric(10, 2) NOT NULL,
    quantity_unit varchar(30) NOT NULL,
    prepared_at timestamp(6) NOT NULL,
    available_until timestamp(6) NOT NULL,
    storage_instructions varchar(500),
    allergen_information varchar(500),
    food_safety_confirmed boolean NOT NULL,
    pickup_address varchar(500) NOT NULL,
    status varchar(30) NOT NULL,
    provider_organisation_id uuid NOT NULL,
    version bigint,
    CONSTRAINT pk_food_donations PRIMARY KEY (id),
    CONSTRAINT fk_food_donations_provider_organisation FOREIGN KEY (provider_organisation_id) REFERENCES organisations (id)
);

CREATE INDEX idx_food_donations_provider_org
    ON food_donations (provider_organisation_id);

CREATE INDEX idx_food_donations_status
    ON food_donations (status);

CREATE INDEX idx_food_donations_available_until
    ON food_donations (available_until);

CREATE INDEX idx_food_donations_status_available_until
    ON food_donations (status, available_until);

CREATE TABLE donation_requests (
    id uuid NOT NULL,
    created_at timestamp(6) NOT NULL,
    updated_at timestamp(6) NOT NULL,
    food_donation_id uuid NOT NULL,
    ngo_organisation_id uuid NOT NULL,
    requested_quantity numeric(10, 2) NOT NULL,
    quantity_unit varchar(30) NOT NULL,
    status varchar(30) NOT NULL,
    message varchar(500),
    provider_response varchar(500),
    version bigint,
    CONSTRAINT pk_donation_requests PRIMARY KEY (id),
    CONSTRAINT fk_donation_requests_food_donation FOREIGN KEY (food_donation_id) REFERENCES food_donations (id),
    CONSTRAINT fk_donation_requests_ngo_organisation FOREIGN KEY (ngo_organisation_id) REFERENCES organisations (id)
);

CREATE INDEX idx_donation_requests_donation
    ON donation_requests (food_donation_id);

CREATE INDEX idx_donation_requests_ngo_org
    ON donation_requests (ngo_organisation_id);

CREATE INDEX idx_donation_requests_status
    ON donation_requests (status);

CREATE INDEX idx_donation_requests_donation_status
    ON donation_requests (food_donation_id, status);

CREATE INDEX idx_donation_requests_ngo_status
    ON donation_requests (ngo_organisation_id, status);

CREATE INDEX idx_donation_requests_donation_ngo_status
    ON donation_requests (food_donation_id, ngo_organisation_id, status);

CREATE TABLE pickups (
    id uuid NOT NULL,
    created_at timestamp(6) NOT NULL,
    updated_at timestamp(6) NOT NULL,
    donation_request_id uuid NOT NULL,
    scheduled_pickup_at timestamp(6) NOT NULL,
    collection_address varchar(500) NOT NULL,
    pickup_instructions varchar(500),
    status varchar(30) NOT NULL,
    actual_collected_at timestamp(6),
    status_reason varchar(500),
    version bigint,
    CONSTRAINT pk_pickups PRIMARY KEY (id),
    CONSTRAINT fk_pickups_donation_request FOREIGN KEY (donation_request_id) REFERENCES donation_requests (id)
);

CREATE INDEX idx_pickups_donation_request
    ON pickups (donation_request_id);

CREATE INDEX idx_pickups_status
    ON pickups (status);

CREATE INDEX idx_pickups_scheduled_at
    ON pickups (scheduled_pickup_at);

CREATE INDEX idx_pickups_request_status
    ON pickups (donation_request_id, status);

CREATE TABLE pickup_verification_tokens (
    id uuid NOT NULL,
    created_at timestamp(6) NOT NULL,
    updated_at timestamp(6) NOT NULL,
    pickup_id uuid NOT NULL,
    issued_by_user_id uuid NOT NULL,
    token_hash varchar(64) NOT NULL,
    expires_at timestamp(6) NOT NULL,
    status varchar(30) NOT NULL,
    replaced_at timestamp(6),
    consumed_at timestamp(6),
    version bigint,
    CONSTRAINT pk_pickup_verification_tokens PRIMARY KEY (id),
    CONSTRAINT uk_pickup_verification_tokens_hash UNIQUE (token_hash),
    CONSTRAINT fk_pickup_verification_tokens_pickup FOREIGN KEY (pickup_id) REFERENCES pickups (id),
    CONSTRAINT fk_pickup_verification_tokens_issued_by_user FOREIGN KEY (issued_by_user_id) REFERENCES users (id)
);

CREATE INDEX idx_pvt_pickup
    ON pickup_verification_tokens (pickup_id);

CREATE INDEX idx_pvt_pickup_status
    ON pickup_verification_tokens (pickup_id, status);

CREATE INDEX idx_pvt_expires_at
    ON pickup_verification_tokens (expires_at);

CREATE TABLE collection_verifications (
    id uuid NOT NULL,
    created_at timestamp(6) NOT NULL,
    updated_at timestamp(6) NOT NULL,
    pickup_id uuid NOT NULL,
    verification_token_id uuid NOT NULL,
    verified_by_user_id uuid NOT NULL,
    ngo_organisation_id uuid NOT NULL,
    provider_organisation_id uuid NOT NULL,
    verified_at timestamp(6) NOT NULL,
    verification_method varchar(40) NOT NULL,
    token_consumed boolean NOT NULL,
    version bigint,
    CONSTRAINT pk_collection_verifications PRIMARY KEY (id),
    CONSTRAINT uk_collection_verifications_pickup UNIQUE (pickup_id),
    CONSTRAINT uk_collection_verifications_token UNIQUE (verification_token_id),
    CONSTRAINT fk_collection_verifications_pickup FOREIGN KEY (pickup_id) REFERENCES pickups (id),
    CONSTRAINT fk_collection_verifications_token FOREIGN KEY (verification_token_id) REFERENCES pickup_verification_tokens (id),
    CONSTRAINT fk_collection_verifications_verified_by_user FOREIGN KEY (verified_by_user_id) REFERENCES users (id),
    CONSTRAINT fk_collection_verifications_ngo_org FOREIGN KEY (ngo_organisation_id) REFERENCES organisations (id),
    CONSTRAINT fk_collection_verifications_provider_org FOREIGN KEY (provider_organisation_id) REFERENCES organisations (id)
);

CREATE INDEX idx_cv_verified_by_user
    ON collection_verifications (verified_by_user_id);

CREATE INDEX idx_cv_ngo_org
    ON collection_verifications (ngo_organisation_id);

CREATE INDEX idx_cv_provider_org
    ON collection_verifications (provider_organisation_id);

CREATE INDEX idx_cv_verified_at
    ON collection_verifications (verified_at);

CREATE TABLE notifications (
    id uuid NOT NULL,
    created_at timestamp(6) NOT NULL,
    updated_at timestamp(6) NOT NULL,
    recipient_user_id uuid NOT NULL,
    type varchar(50) NOT NULL,
    title varchar(150) NOT NULL,
    message varchar(500) NOT NULL,
    related_entity_type varchar(40),
    related_entity_id uuid,
    read_at timestamp(6),
    version bigint,
    CONSTRAINT pk_notifications PRIMARY KEY (id),
    CONSTRAINT fk_notifications_recipient_user FOREIGN KEY (recipient_user_id) REFERENCES users (id)
);

CREATE INDEX idx_notifications_recipient
    ON notifications (recipient_user_id);

CREATE INDEX idx_notifications_recipient_created
    ON notifications (recipient_user_id, created_at);

CREATE INDEX idx_notifications_recipient_read_created
    ON notifications (recipient_user_id, read_at, created_at);

CREATE INDEX idx_notifications_related_entity
    ON notifications (related_entity_type, related_entity_id);
