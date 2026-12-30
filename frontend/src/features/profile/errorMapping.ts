import { ApiError } from '../../lib/apiError';
import type { FieldErrors } from '../auth/schemas/authSchemas';
import type { PasswordValues, ProfileValues } from './schemas/profileSchemas';

const FALLBACK = 'Something went wrong. Please try again.';

export interface MappedFormError<K extends string> {
  fieldErrors: FieldErrors<K>;
  formError?: string;
}

function baseError<K extends string>(error: unknown): MappedFormError<K> | null {
  if (!(error instanceof ApiError)) {
    return { fieldErrors: {}, formError: FALLBACK };
  }
  if (error.status === 0) {
    return {
      fieldErrors: {},
      formError: 'Unable to reach the server. Please try again.',
    };
  }
  if (error.status === 429) {
    return {
      fieldErrors: {},
      formError: 'Too many attempts. Please wait a moment and try again.',
    };
  }
  if (error.status === 401) {
    return {
      fieldErrors: {},
      formError: 'Your session has expired. Please log in again.',
    };
  }
  return null;
}

export function mapProfileError(
  error: unknown,
): MappedFormError<keyof ProfileValues> {
  const base = baseError<keyof ProfileValues>(error);
  if (base) return base;
  if (error instanceof ApiError && error.status === 400 && error.code === 'VALIDATION_FAILED') {
    const fieldErrors: FieldErrors<keyof ProfileValues> = {};
    for (const detail of error.details) {
      if (detail.field === 'displayName') {
        fieldErrors.displayName = `Name ${detail.message}`.trim();
      } else if (detail.field === 'avatarUrl') {
        fieldErrors.avatarUrl = `Profile image URL ${detail.message}`.trim();
      }
    }
    if (Object.keys(fieldErrors).length > 0) return { fieldErrors };
    return {
      fieldErrors: {},
      formError: 'Please check the form and try again.',
    };
  }
  return { fieldErrors: {}, formError: FALLBACK };
}

export function mapPasswordError(
  error: unknown,
): MappedFormError<keyof PasswordValues> {
  const base = baseError<keyof PasswordValues>(error);
  if (base) return base;
  if (error instanceof ApiError && error.status === 400 && error.code === 'VALIDATION_FAILED') {
    const fieldErrors: FieldErrors<keyof PasswordValues> = {};
    for (const detail of error.details) {
      if (detail.field === 'currentPassword') {
        fieldErrors.currentPassword = 'Current password is incorrect.';
      } else if (detail.field === 'newPassword') {
        fieldErrors.newPassword = `New password ${detail.message}`.trim();
      }
    }
    if (Object.keys(fieldErrors).length > 0) return { fieldErrors };
    return {
      fieldErrors: {},
      formError: 'Please check the form and try again.',
    };
  }
  return { fieldErrors: {}, formError: FALLBACK };
}
