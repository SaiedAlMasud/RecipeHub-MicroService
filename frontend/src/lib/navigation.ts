export function safeReturnPath(raw: string | null | undefined): string {
  if (!raw) return '/dashboard';
  if (!raw.startsWith('/') || raw.startsWith('//')) return '/dashboard';
  if (raw.includes('\\') || raw.includes('://') || /[\r\n\t]/.test(raw)) {
    return '/dashboard';
  }
  return raw;
}
