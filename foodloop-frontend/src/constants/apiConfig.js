export const API_BASE_URL =
  import.meta.env?.VITE_API_BASE_URL || 'http://localhost:8080/api';

export const API_TIMEOUT_MS = 15000;

export const TOKEN_STORAGE_KEY = 'foodloop_access_token';

export const AUTH_ENDPOINTS = Object.freeze({
  REGISTER: '/auth/register',
  LOGIN: '/auth/login',
  ME: '/auth/me',
});

export const DONATION_ENDPOINTS = Object.freeze({
  BASE: '/donations',
  MY: '/donations/my',
  BY_ID: (id) => `/donations/${id}`,
  PUBLISH: (id) => `/donations/${id}/publish`,
  CANCEL: (id) => `/donations/${id}/cancel`,
});

export const NGO_DONATION_ENDPOINTS = Object.freeze({
  DISCOVER: '/ngo/donations',
  BY_ID: (donationId) => `/ngo/donations/${donationId}`,
});

export const NGO_REQUEST_ENDPOINTS = Object.freeze({
  SUBMIT: (donationId) => `/ngo/donations/${donationId}/requests`,
  MY: '/ngo/requests/my',
  BY_ID: (requestId) => `/ngo/requests/${requestId}`,
  CANCEL: (requestId) => `/ngo/requests/${requestId}/cancel`,
});

export const NGO_PICKUP_ENDPOINTS = Object.freeze({
  SCHEDULE: (requestId) => `/ngo/requests/${requestId}/pickup`,
  MY: '/ngo/pickups/my',
  VERIFY_COLLECTION: '/ngo/pickups/verify-collection',
});

export const PROVIDER_PICKUP_ENDPOINTS = Object.freeze({
  MY: '/provider/pickups/my',
  CONFIRM: (pickupId) => `/pickups/${pickupId}/confirm`,
  GENERATE_QR: (pickupId) => `/provider/pickups/${pickupId}/verification-qr`,
});

export const PICKUP_ENDPOINTS = Object.freeze({
  BY_ID: (pickupId) => `/pickups/${pickupId}`,
  RESCHEDULE: (pickupId) => `/pickups/${pickupId}/reschedule`,
  START: (pickupId) => `/pickups/${pickupId}/start`,
  CANCEL: (pickupId) => `/pickups/${pickupId}/cancel`,
  FAIL: (pickupId) => `/pickups/${pickupId}/fail`,
});

export const DONATION_REQUEST_ENDPOINTS = Object.freeze({
  FOR_DONATION: (donationId) => `/donations/${donationId}/requests`,
  APPROVE: (requestId) => `/donation-requests/${requestId}/approve`,
  REJECT: (requestId) => `/donation-requests/${requestId}/reject`,
});

export const ANALYTICS_ENDPOINTS = Object.freeze({
  OVERVIEW: '/analytics/my/overview',
  CATEGORY_BREAKDOWN: '/analytics/my/category-breakdown',
  TRENDS: '/analytics/my/trends',
});

export const NOTIFICATION_ENDPOINTS = Object.freeze({
  MY: '/notifications/my',
  UNREAD_COUNT: '/notifications/my/unread-count',
  MARK_READ: (notificationId) => `/notifications/${notificationId}/read`,
  READ_ALL: '/notifications/my/read-all',
});

export const ADMIN_ORGANISATION_ENDPOINTS = Object.freeze({
  LIST: '/admin/organisations',
  BY_ID: (organisationId) => `/admin/organisations/${organisationId}`,
  APPROVE: (organisationId) => `/admin/organisations/${organisationId}/approve`,
  REJECT: (organisationId) => `/admin/organisations/${organisationId}/reject`,
});

/**
 * Matches backend {@code com.foodloop.backend.user.entity.UserRole}.
 */
export const USER_ROLES = Object.freeze({
  PLATFORM_ADMIN: 'PLATFORM_ADMIN',
  ORGANIZATION_ADMIN: 'ORGANIZATION_ADMIN',
  ORGANIZATION_MEMBER: 'ORGANIZATION_MEMBER',
});

/**
 * Matches backend {@code com.foodloop.backend.organization.entity.OrganisationType}.
 */
export const ORGANISATION_TYPES = Object.freeze({
  PROVIDER: 'PROVIDER',
  NGO: 'NGO',
});

/**
 * Matches backend {@code com.foodloop.backend.organization.entity.OrganisationVerificationStatus}.
 */
export const ORGANISATION_VERIFICATION_STATUSES = Object.freeze({
  PENDING: 'PENDING',
  VERIFIED: 'VERIFIED',
  REJECTED: 'REJECTED',
  SUSPENDED: 'SUSPENDED',
});

/**
 * Matches backend {@code com.foodloop.backend.donation.entity.FoodCategory}.
 */
export const FOOD_CATEGORIES = Object.freeze([
  'COOKED_MEALS',
  'BAKERY',
  'FRUITS',
  'VEGETABLES',
  'DAIRY',
  'PACKAGED_FOOD',
  'BEVERAGES',
  'OTHER',
]);

/**
 * Matches backend {@code com.foodloop.backend.donation.entity.QuantityUnit}.
 */
export const QUANTITY_UNITS = Object.freeze([
  'KG',
  'LITRE',
  'PORTION',
  'PACKET',
  'BOX',
]);

/**
 * Matches backend {@code com.foodloop.backend.donation.entity.DonationStatus}.
 */
export const DONATION_STATUSES = Object.freeze({
  DRAFT: 'DRAFT',
  AVAILABLE: 'AVAILABLE',
  FULLY_RESERVED: 'FULLY_RESERVED',
  EXPIRED: 'EXPIRED',
  CANCELLED: 'CANCELLED',
  COMPLETED: 'COMPLETED',
});

/**
 * Matches backend {@code com.foodloop.backend.request.entity.DonationRequestStatus}.
 */
export const DONATION_REQUEST_STATUSES = Object.freeze({
  PENDING: 'PENDING',
  APPROVED: 'APPROVED',
  REJECTED: 'REJECTED',
  CANCELLED: 'CANCELLED',
});

/**
 * Matches backend {@code com.foodloop.backend.pickup.entity.PickupStatus}.
 */
export const PICKUP_STATUSES = Object.freeze({
  SCHEDULED: 'SCHEDULED',
  CONFIRMED: 'CONFIRMED',
  IN_PROGRESS: 'IN_PROGRESS',
  COMPLETED: 'COMPLETED',
  CANCELLED: 'CANCELLED',
  FAILED: 'FAILED',
});

export const MAX_ADVANCE_PREPARATION_DAYS = 7;
export const MAX_PROVIDER_RESPONSE_LENGTH = 500;
export const MAX_DISCOVERY_KEYWORD_LENGTH = 200;
export const MAX_NGO_REQUEST_MESSAGE_LENGTH = 500;
export const MAX_PICKUP_TEXT_LENGTH = 500;
export const MAX_QR_TOKEN_LENGTH = 512;
export const MAX_ADMIN_REVIEW_TEXT_LENGTH = 500;
export const MAX_ADMIN_KEYWORD_LENGTH = 100;
export const ANALYTICS_DEFAULT_TREND_DAYS = 30;
export const ANALYTICS_MAX_TREND_RANGE_DAYS = 365;
export const NOTIFICATION_DEFAULT_PAGE_SIZE = 20;
export const MAX_NOTIFICATION_PAGE_SIZE = 50;

export const NOTIFICATION_TYPES = Object.freeze({
  DONATION_CANCELLED: 'DONATION_CANCELLED',
  DONATION_REQUEST_CREATED: 'DONATION_REQUEST_CREATED',
  DONATION_REQUEST_APPROVED: 'DONATION_REQUEST_APPROVED',
  DONATION_REQUEST_REJECTED: 'DONATION_REQUEST_REJECTED',
  DONATION_REQUEST_CANCELLED: 'DONATION_REQUEST_CANCELLED',
  PICKUP_SCHEDULED: 'PICKUP_SCHEDULED',
  PICKUP_CONFIRMED: 'PICKUP_CONFIRMED',
  PICKUP_RESCHEDULED: 'PICKUP_RESCHEDULED',
  PICKUP_STARTED: 'PICKUP_STARTED',
  PICKUP_CANCELLED: 'PICKUP_CANCELLED',
  PICKUP_FAILED: 'PICKUP_FAILED',
  PICKUP_COMPLETED: 'PICKUP_COMPLETED',
  ORGANISATION_VERIFIED: 'ORGANISATION_VERIFIED',
  ORGANISATION_REJECTED: 'ORGANISATION_REJECTED',
});

export const NOTIFICATION_ENTITY_TYPES = Object.freeze({
  DONATION: 'DONATION',
  DONATION_REQUEST: 'DONATION_REQUEST',
  PICKUP: 'PICKUP',
  ORGANISATION: 'ORGANISATION',
});

export const ADMIN_ORGANISATION_SORT_FIELDS = Object.freeze({
  CREATED_AT: 'createdAt',
  UPDATED_AT: 'updatedAt',
  NAME: 'name',
});

export const NGO_DISCOVERY_SORT_FIELDS = Object.freeze({
  AVAILABLE_UNTIL: 'availableUntil',
  CREATED_AT: 'createdAt',
  QUANTITY: 'quantity',
});

export const SORT_DIRECTIONS = Object.freeze({
  ASC: 'ASC',
  DESC: 'DESC',
});
