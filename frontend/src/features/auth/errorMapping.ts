import { ApiError } from '../../lib/apiError';

export interface MappedAuthError<K extends string> {
  fieldErrors: Partial<Record<K, string>>;
  formError?: string;
}

const FALLBACK_MESSAGE = 'Something went wrong. Please try again.';

export function mapLoginError<K extends string>(error: unknown): MappedAuthError<K> {
  if (!(error instanceof ApiError)) {
    return { fieldErrors: {}, formError: FALLBACK_MESSAGE };
  }
  if (error.status === 0) {
    return {
      fieldErrors: {},
      formError: 'Unable to reach the server. Please try again.',
    };
  }
  if (error.status === 401) {
    return { fieldErrors: {}, formError: 'Invalid email or password.' };
  }
  if (error.status === 400 && error.code === 'VALIDATION_FAILED') {
    return mapValidationDetails<K>(error);
  }
  if (error.status === 429) {
    return {
      fieldErrors: {},
      formError: 'Too many attempts. Please wait a moment and try again.',
    };
  }
  return { fieldErrors: {}, formError: FALLBACK_MESSAGE };
}

export function mapRegisterError<K extends string>(
  error: unknown,
): MappedAuthError<K> {
  if (!(error instanceof ApiError)) {
    return { fieldErrors: {}, formError: FALLBACK_MESSAGE };
  }
  if (error.status === 0) {
    return {
      fieldErrors: {},
      formError: 'Unable to reach the server. Please try again.',
    };
  }
  if (error.status === 409 && error.code === 'EMAIL_ALREADY_EXISTS') {
    return {
      fieldErrors: { email: 'An account with this email already exists.' } as Partial<Record<K, string>>,
    };
  }
  if (error.status === 400 && error.code === 'VALIDATION_FAILED') {
    return mapValidationDetails<K>(error);
  }
  if (error.status === 429) {
    return {
      fieldErrors: {},
      formError: 'Too many attempts. Please wait a moment and try again.',
    };
  }
  return { fieldErrors: {}, formError: FALLBACK_MESSAGE };
}

function mapValidationDetails<K extends string>(
  error: ApiError,
): MappedAuthError<K> {
  const fields: Partial<Record<K, string>> = {};
  const allowed = new Set<string>([
    'displayName',
    'email',
    'avatarUrl',
    'password',
    'confirmPassword',
  ]);
  let mapped = 0;
  for (const detail of error.details) {
    if (allowed.has(detail.field)) {
      fields[detail.field as K] = detail.message || 'Invalid value.';
      mapped += 1;
    }
  }
  if (mapped === 0) {
    return {
      fieldErrors: fields,
      formError: 'Please check the form and try again.',
    };
  }
  return {
    fieldErrors: fields,
    formError: 'Please correct the highlighted fields.',
  };
}
