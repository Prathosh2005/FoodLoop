import { ADMIN_ORGANISATION_ENDPOINTS } from '../constants/apiConfig.js';
import { ApiClientError } from '../utils/errorUtils.js';
import {
  buildAdminOrganisationListParams,
  validateAdminApprovalNote,
  validateAdminRejectionReason,
} from '../utils/adminOrganisationUtils.js';
import apiClient, { extractApiPayload } from './apiClient.js';

function requireOrganisationId(organisationId) {
  if (typeof organisationId !== 'string' || !organisationId.trim()) {
    throw new Error('Organisation ID is required.');
  }
  return organisationId.trim();
}

function validateAdminOrganisationDetail(payload, responseStatus = 0) {
  if (!payload || typeof payload !== 'object' || !payload.id || !payload.verificationStatus) {
    throw new ApiClientError({
      message: 'Unexpected organisation detail response format from server.',
      status: responseStatus,
    });
  }
  return payload;
}

export async function listAdminOrganisations(filters = {}, client = apiClient) {
  const params = buildAdminOrganisationListParams(filters);
  const response = await client.get(ADMIN_ORGANISATION_ENDPOINTS.LIST, { params });
  const payload = extractApiPayload(response);

  if (!payload || typeof payload !== 'object' || !Array.isArray(payload.content)) {
    throw new ApiClientError({
      message: 'Unexpected paginated organisation list format from server.',
      status: response?.status || 0,
    });
  }

  return {
    content: payload.content,
    page: Number.isInteger(payload.page) ? payload.page : params.page,
    size: Number.isInteger(payload.size) ? payload.size : params.size,
    totalElements:
      typeof payload.totalElements === 'number' ? payload.totalElements : payload.content.length,
    totalPages: Number.isInteger(payload.totalPages) ? payload.totalPages : 0,
    first: Boolean(payload.first),
    last: Boolean(payload.last),
    empty: Boolean(payload.empty),
  };
}

export async function getAdminOrganisationById(organisationId, client = apiClient) {
  const safeId = requireOrganisationId(organisationId);
  const response = await client.get(ADMIN_ORGANISATION_ENDPOINTS.BY_ID(safeId));
  return validateAdminOrganisationDetail(extractApiPayload(response), response?.status || 0);
}

export async function approveAdminOrganisation(
  organisationId,
  payload = {},
  client = apiClient,
) {
  const safeId = requireOrganisationId(organisationId);
  const noteCheck = validateAdminApprovalNote(payload?.reviewNote);
  if (!noteCheck.valid) {
    throw new Error(noteCheck.error);
  }

  const body =
    noteCheck.normalizedReviewNote !== null
      ? { reviewNote: noteCheck.normalizedReviewNote }
      : undefined;

  const response = await client.patch(
    ADMIN_ORGANISATION_ENDPOINTS.APPROVE(safeId),
    body,
  );
  return validateAdminOrganisationDetail(extractApiPayload(response), response?.status || 0);
}

export async function rejectAdminOrganisation(
  organisationId,
  payload = {},
  client = apiClient,
) {
  const safeId = requireOrganisationId(organisationId);
  const reasonCheck = validateAdminRejectionReason(payload?.reason);
  if (!reasonCheck.valid) {
    throw new Error(reasonCheck.error);
  }

  const response = await client.patch(ADMIN_ORGANISATION_ENDPOINTS.REJECT(safeId), {
    reason: reasonCheck.normalizedReason,
  });
  return validateAdminOrganisationDetail(extractApiPayload(response), response?.status || 0);
}
