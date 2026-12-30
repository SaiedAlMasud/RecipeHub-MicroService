import { validateAvatarUrl, type FieldErrors } from '../../auth/schemas/authSchemas';

export interface ProfileValues {
  displayName: string;
  avatarUrl: string;
}

export interface PasswordValues {
  currentPassword: string;
  newPassword: string;
  confirmPassword: string;
}

export function validateDisplayName(value: string): string | undefined {
  const trimmed = value.trim();
  if (!trimmed) return 'Name is required.';
  if (trimmed.length < 2 || trimmed.length > 100) {
    return 'Name must be between 2 and 100 characters.';
  }
  return undefined;
}

export function validateProfile(values: ProfileValues): FieldErrors<keyof ProfileValues> {
  const errors: FieldErrors<keyof ProfileValues> = {};
  const name = validateDisplayName(values.displayName);
  if (name) errors.displayName = name;
  const avatar = validateAvatarUrl(values.avatarUrl);
  if (avatar) errors.avatarUrl = avatar;
  return errors;
}

export function validatePasswordChange(
  values: PasswordValues,
): FieldErrors<keyof PasswordValues> {
  const errors: FieldErrors<keyof PasswordValues> = {};
  if (!values.currentPassword) {
    errors.currentPassword = 'Current password is required.';
  }
  if (!values.newPassword) {
    errors.newPassword = 'New password is required.';
  } else if (values.newPassword.trim().length === 0) {
    errors.newPassword = 'New password must not be blank.';
  } else {
    const bytes = new TextEncoder().encode(values.newPassword).length;
    if (bytes < 8) errors.newPassword = 'New password must be at least 8 characters.';
    else if (bytes > 72) errors.newPassword = 'New password must be at most 72 bytes.';
  }
  if (!values.confirmPassword) {
    errors.confirmPassword = 'Please confirm your new password.';
  } else if (values.confirmPassword !== values.newPassword) {
    errors.confirmPassword = 'Passwords do not match.';
  }
  return errors;
}
