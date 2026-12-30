import type { Difficulty } from '../types/api';

export function formatMinutes(minutes: number): string {
  if (!Number.isFinite(minutes) || minutes < 0) return '0 min';
  const total = Math.round(minutes);
  if (total < 60) return `${total} min`;
  const hours = Math.floor(total / 60);
  const remainder = total % 60;
  return remainder === 0 ? `${hours} hr` : `${hours} hr ${remainder} min`;
}

export function formatDifficulty(difficulty: Difficulty | string): string {
  const lower = difficulty.toLowerCase();
  return lower.length > 0 ? `${lower[0].toUpperCase()}${lower.slice(1)}` : '';
}

export function formatRecipeMeta(recipe: {
  totalMinutes: number;
  difficulty: Difficulty | string;
  author: { displayName: string };
}): string {
  return `${formatMinutes(recipe.totalMinutes)} · ${formatDifficulty(recipe.difficulty)} · by ${recipe.author.displayName}`;
}

export function formatRecipeBrowseMeta(recipe: {
  category: { name: string };
  totalMinutes: number;
  difficulty: Difficulty | string;
}): string {
  return `${recipe.category.name} · ${formatMinutes(recipe.totalMinutes)} · ${formatDifficulty(recipe.difficulty)}`;
}

export function formatRelativeDate(iso: string, now: Date = new Date()): string {
  const date = new Date(iso);
  if (Number.isNaN(date.getTime())) return '';
  const diffMs = Math.max(0, now.getTime() - date.getTime());
  const minute = 60_000;
  const hour = 60 * minute;
  const day = 24 * hour;
  if (diffMs < minute) return 'just now';
  if (diffMs < hour) {
    const minutes = Math.floor(diffMs / minute);
    return `${minutes} minute${minutes === 1 ? '' : 's'} ago`;
  }
  if (diffMs < day) {
    const hours = Math.floor(diffMs / hour);
    return `${hours} hour${hours === 1 ? '' : 's'} ago`;
  }
  const days = Math.floor(diffMs / day);
  if (days < 7) return `${days} day${days === 1 ? '' : 's'} ago`;
  if (days < 30) {
    const weeks = Math.floor(days / 7);
    return `${weeks} week${weeks === 1 ? '' : 's'} ago`;
  }
  if (days < 365) {
    const months = Math.floor(days / 30);
    return `${months} month${months === 1 ? '' : 's'} ago`;
  }
  const years = Math.floor(days / 365);
  return `${years} year${years === 1 ? '' : 's'} ago`;
}
