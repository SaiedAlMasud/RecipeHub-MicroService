import type { RecipeIngredient } from '../../../types/api';

const FRACTIONS: Array<{ value: number; glyph: string }> = [
  { value: 0.25, glyph: '¼' },
  { value: 1 / 3, glyph: '⅓' },
  { value: 0.5, glyph: '½' },
  { value: 2 / 3, glyph: '⅔' },
  { value: 0.75, glyph: '¾' },
];

export function formatQuantity(value: number): string {
  if (!Number.isFinite(value) || value < 0) return '';
  const nearestInteger = Math.round(value);
  if (Math.abs(value - nearestInteger) < 0.005) {
    return String(nearestInteger);
  }
  const whole = Math.floor(value + 1e-9);
  const fractional = value - whole;
  let best: { value: number; glyph: string } | null = null;
  let bestDistance = Number.POSITIVE_INFINITY;
  for (const candidate of FRACTIONS) {
    const distance = Math.abs(fractional - candidate.value);
    if (distance < bestDistance) {
      bestDistance = distance;
      best = candidate;
    }
  }
  if (best && bestDistance <= 0.02) {
    return whole > 0 ? `${whole}${best.glyph}` : best.glyph;
  }
  return (Math.round(value * 100) / 100).toFixed(2);
}

export function formatIngredient(
  ingredient: Pick<RecipeIngredient, 'quantity' | 'unit' | 'item'>,
  baseServings: number,
  selectedServings: number,
): string {
  const parts: string[] = [];
  if (ingredient.quantity !== null && baseServings > 0) {
    const scaled = (ingredient.quantity * selectedServings) / baseServings;
    parts.push(formatQuantity(scaled));
  }
  if (ingredient.unit) parts.push(ingredient.unit);
  parts.push(ingredient.item);
  return parts.join(' ');
}
