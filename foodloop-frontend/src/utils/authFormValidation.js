import { ORGANISATION_TYPES } from '../constants/apiConfig.js';

const EMAIL_PATTERN = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;

export function validateLoginForm({ email = '', password = '' } = {}) {
  const errors = {};
  const trimmedEmail = String(email).trim();

  if (!trimmedEmail) {
    errors.email = 'Email is required';
  } else if (!EMAIL_PATTERN.test(trimmedEmail)) {
    errors.email = 'Invalid email format';
  }

  if (!String(password).trim()) {
    errors.password = 'Password is required';
  }

  return errors;
}

export function validateRegistrationForm(values = {}) {
  const errors = {};

  const firstName = String(values.firstName || '').trim();
  const lastName = String(values.lastName || '').trim();
  const email = String(values.email || '').trim();
  const password = String(values.password || '');
  const phoneNumber = String(values.phoneNumber || '').trim();

  const organisationName = String(values.organisationName || '').trim();
  const organisationType = String(values.organisationType || '').trim();
  const organisationEmail = String(values.organisationEmail || '').trim();
  const organisationPhone = String(values.organisationPhone || '').trim();
  const registrationNumber = String(values.registrationNumber || '').trim();
  const address = String(values.address || '').trim();
  const description = String(values.description || '').trim();

  if (!firstName) {
    errors.firstName = 'First name is required';
  } else if (firstName.length > 100) {
    errors.firstName = 'First name cannot exceed 100 characters';
  }

  if (!lastName) {
    errors.lastName = 'Last name is required';
  } else if (lastName.length > 100) {
    errors.lastName = 'Last name cannot exceed 100 characters';
  }

  if (!email) {
    errors.email = 'User email is required';
  } else if (!EMAIL_PATTERN.test(email)) {
    errors.email = 'Invalid email format';
  } else if (email.length > 255) {
    errors.email = 'User email cannot exceed 255 characters';
  }

  if (!password.trim()) {
    errors.password = 'Password is required';
  } else if (password.length < 8 || password.length > 100) {
    errors.password = 'Password must be between 8 and 100 characters';
  }

  if (phoneNumber.length > 50) {
    errors.phoneNumber = 'Phone number cannot exceed 50 characters';
  }

  if (!organisationName) {
    errors.organisationName = 'Organisation name is required';
  } else if (organisationName.length < 2 || organisationName.length > 255) {
    errors.organisationName = 'Organisation name must be between 2 and 255 characters';
  }

  if (
    organisationType !== ORGANISATION_TYPES.PROVIDER &&
    organisationType !== ORGANISATION_TYPES.NGO
  ) {
    errors.organisationType = 'Organisation type is required';
  }

  if (!organisationEmail) {
    errors.organisationEmail = 'Organisation email is required';
  } else if (!EMAIL_PATTERN.test(organisationEmail)) {
    errors.organisationEmail = 'Invalid organisation email format';
  } else if (organisationEmail.length > 255) {
    errors.organisationEmail = 'Organisation email cannot exceed 255 characters';
  }

  if (organisationPhone.length > 50) {
    errors.organisationPhone = 'Organisation phone cannot exceed 50 characters';
  }

  if (!registrationNumber) {
    errors.registrationNumber = 'Registration number is required';
  } else if (registrationNumber.length > 100) {
    errors.registrationNumber = 'Registration number cannot exceed 100 characters';
  }

  if (address.length > 500) {
    errors.address = 'Address cannot exceed 500 characters';
  }

  if (description.length > 1000) {
    errors.description = 'Description cannot exceed 1000 characters';
  }

  return errors;
}

export function buildRegisterPayload(values = {}) {
  const optional = (val) => {
    const trimmed = String(val || '').trim();
    return trimmed ? trimmed : null;
  };

  return {
    firstName: String(values.firstName || '').trim(),
    lastName: String(values.lastName || '').trim(),
    email: String(values.email || '').trim(),
    password: String(values.password || ''),
    phoneNumber: optional(values.phoneNumber),
    organisationName: String(values.organisationName || '').trim(),
    organisationType: String(values.organisationType || '').trim(),
    organisationEmail: String(values.organisationEmail || '').trim(),
    organisationPhone: optional(values.organisationPhone),
    registrationNumber: String(values.registrationNumber || '').trim(),
    address: optional(values.address),
    description: optional(values.description),
  };
}
