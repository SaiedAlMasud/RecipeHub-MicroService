const EMAIL_PATTERN = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;

export interface LoginValues {
  email: string;
  password: string;
}

export interface RegisterValues {
  displayName: string;
  email: string;
  avatarUrl: string;
  password: string;
  confirmPassword: string;
}

export type FieldErrors<K extends string> = Partial<Record<K, string>>;

export function validateEmail(value: string): string | undefined {
  const trimmed = value.trim();
  if (!trimmed) return 'Email is required.';
  if (trimmed.length > 320) return 'Email must be at most 320 characters.';
  if (!EMAIL_PATTERN.test(trimmed)) return 'Enter a valid email address.';
  return undefined;
}

export function validateLogin(values: LoginValues): FieldErrors<keyof LoginValues> {
  const errors: FieldErrors<keyof LoginValues> = {};
  const email = validateEmail(values.email);
  if (email) errors.email = email;
  if (!values.password.trim()) errors.password = 'Password is required.';
  return errors;
}

export function validatePasswordBytes(value: string): string | undefined {
  if (!value) return 'Password is required.';
  if (value.trim().length === 0) return 'Password must not be blank.';
  const bytes = new TextEncoder().encode(value).length;
  if (bytes < 8) return 'Password must be at least 8 characters.';
  if (bytes > 72) return 'Password must be at most 72 bytes.';
  return undefined;
}

export function validateAvatarUrl(value: string): string | undefined {
  const trimmed = value.trim();
  if (!trimmed) return undefined;
  if (trimmed.length > 2048) return 'Profile image URL must be at most 2048 characters.';
  try {
    const url = new URL(trimmed);
    if (url.protocol !== 'http:' && url.protocol !== 'https:') {
      return 'Enter an http or https URL.';
    }
    return undefined;
  } catch {
    return 'Enter a valid URL.';
  }
}

export function validateRegister(values: RegisterValues): FieldErrors<keyof RegisterValues> {
  const errors: FieldErrors<keyof RegisterValues> = {};
  const name = values.displayName.trim();
  if (!name) {
    errors.displayName = 'Name is required.';
  } else if (name.length < 2 || name.length > 100) {
    errors.displayName = 'Name must be between 2 and 100 characters.';
  }
  const email = validateEmail(values.email);
  if (email) errors.email = email;
  const avatar = validateAvatarUrl(values.avatarUrl);
  if (avatar) errors.avatarUrl = avatar;
  const password = validatePasswordBytes(values.password);
  if (password) errors.password = password;
  if (!values.confirmPassword) {
    errors.confirmPassword = 'Please confirm your password.';
  } else if (values.confirmPassword !== values.password) {
    errors.confirmPassword = 'Passwords do not match.';
  }
  return errors;
}
