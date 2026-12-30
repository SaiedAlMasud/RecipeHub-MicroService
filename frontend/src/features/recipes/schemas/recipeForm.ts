import { ApiError } from '../../../lib/apiError';
import type {
  Difficulty,
  IngredientInput,
  RecipeDetail,
  RecipeStatus,
  RecipeUpsertInput,
} from '../../../types/api';

export interface IngredientDraft {
  quantity: string;
  unit: string;
  item: string;
}

export interface RecipeFormValues {
  title: string;
  description: string;
  categoryId: string;
  difficulty: Difficulty;
  prepMinutes: string;
  cookMinutes: string;
  servings: string;
  cookTip: string;
  imageUrl: string;
  ingredients: IngredientDraft[];
  steps: string[];
}

export type RecipeFormErrors = Record<string, string>;

export function emptyRecipeFormValues(): RecipeFormValues {
  return {
    title: '',
    description: '',
    categoryId: '',
    difficulty: 'MEDIUM',
    prepMinutes: '',
    cookMinutes: '',
    servings: '',
    cookTip: '',
    imageUrl: '',
    ingredients: [{ quantity: '', unit: '', item: '' }],
    steps: [''],
  };
}

function isHttpUrl(value: string): boolean {
  try {
    const url = new URL(value);
    return (url.protocol === 'http:' || url.protocol === 'https:') && Boolean(url.host);
  } catch {
    return false;
  }
}

function parseBoundedInteger(
  raw: string,
  min: number,
  max: number,
): number | null {
  const trimmed = raw.trim();
  if (!/^-?\d+$/.test(trimmed)) return null;
  const value = Number(trimmed);
  if (!Number.isInteger(value) || value < min || value > max) return null;
  return value;
}

function validateQuantity(raw: string): string | null {
  const trimmed = raw.trim();
  if (!trimmed) return null;
  if (!/^\d+(\.\d+)?$/.test(trimmed)) {
    return 'Quantity must be greater than 0 and have at most 2 decimal places.';
  }
  const decimals = trimmed.includes('.') ? trimmed.split('.')[1].length : 0;
  const value = Number(trimmed);
  if (!Number.isFinite(value) || value <= 0 || value > 999999.99 || decimals > 2) {
    return 'Quantity must be greater than 0 and have at most 2 decimal places.';
  }
  return null;
}

export function validateRecipeForm(values: RecipeFormValues): RecipeFormErrors {
  const errors: RecipeFormErrors = {};

  const title = values.title.trim();
  if (title.length < 3 || title.length > 120) {
    errors.title = 'Title must be between 3 and 120 characters.';
  }
  const description = values.description.trim();
  if (description.length < 1 || description.length > 1000) {
    errors.description = 'Description must be between 1 and 1000 characters.';
  }
  if (!values.categoryId.trim()) {
    errors.categoryId = 'Category is required.';
  }
  const prep = parseBoundedInteger(values.prepMinutes, 0, 1440);
  if (prep === null) {
    errors.prepMinutes = 'Prep time must be a whole number between 0 and 1440 minutes.';
  }
  const cook = parseBoundedInteger(values.cookMinutes, 0, 1440);
  if (cook === null) {
    errors.cookMinutes = 'Cook time must be a whole number between 0 and 1440 minutes.';
  }
  if (prep !== null && cook !== null && prep === 0 && cook === 0) {
    errors.cookMinutes = 'Prep and cook time cannot both be 0.';
  }
  const servings = parseBoundedInteger(values.servings, 1, 100);
  if (servings === null) {
    errors.servings = 'Servings must be a whole number between 1 and 100.';
  }
  if (values.cookTip.trim().length > 500) {
    errors.cookTip = 'Cook’s tip must be at most 500 characters.';
  }
  const imageUrl = values.imageUrl.trim();
  if (imageUrl && (imageUrl.length > 2048 || !isHttpUrl(imageUrl))) {
    errors.imageUrl = 'Image URL must be an absolute http or https URL up to 2048 characters.';
  }

  if (values.ingredients.length < 1 || values.ingredients.length > 50) {
    errors.ingredients = 'Add between 1 and 50 ingredients.';
  }
  values.ingredients.forEach((ingredient, index) => {
    const quantityError = validateQuantity(ingredient.quantity);
    if (quantityError) errors[`ingredients.${index}.quantity`] = quantityError;
    if (ingredient.unit.trim().length > 50) {
      errors[`ingredients.${index}.unit`] = 'Unit must be at most 50 characters.';
    }
    const item = ingredient.item.trim();
    if (item.length < 1 || item.length > 200) {
      errors[`ingredients.${index}.item`] = 'Ingredient must be between 1 and 200 characters.';
    }
  });

  if (values.steps.length < 1 || values.steps.length > 50) {
    errors.steps = 'Add between 1 and 50 steps.';
  }
  values.steps.forEach((step, index) => {
    const instruction = step.trim();
    if (instruction.length < 1 || instruction.length > 2000) {
      errors[`steps.${index}`] = 'Step must be between 1 and 2000 characters.';
    }
  });

  return errors;
}

export function toUpsertInput(
  values: RecipeFormValues,
  status: RecipeStatus,
): RecipeUpsertInput {
  const ingredients: IngredientInput[] = values.ingredients.map((ingredient) => ({
    quantity: ingredient.quantity.trim() === '' ? null : Number(ingredient.quantity.trim()),
    unit: ingredient.unit.trim() === '' ? null : ingredient.unit.trim(),
    item: ingredient.item.trim(),
  }));
  const cookTip = values.cookTip.trim();
  const imageUrl = values.imageUrl.trim();
  return {
    title: values.title.trim(),
    description: values.description.trim(),
    categoryId: values.categoryId.trim(),
    difficulty: values.difficulty,
    prepMinutes: Number(values.prepMinutes.trim()),
    cookMinutes: Number(values.cookMinutes.trim()),
    servings: Number(values.servings.trim()),
    cookTip: cookTip || null,
    imageUrl: imageUrl || null,
    status,
    ingredients,
    steps: values.steps.map((step) => step.trim()),
  };
}

export function recipeDetailToFormValues(recipe: RecipeDetail): RecipeFormValues {
  return {
    title: recipe.title,
    description: recipe.description,
    categoryId: recipe.category.id,
    difficulty: recipe.difficulty,
    prepMinutes: String(recipe.prepMinutes),
    cookMinutes: String(recipe.cookMinutes),
    servings: String(recipe.servings),
    cookTip: recipe.cookTip ?? '',
    imageUrl: recipe.imageUrl ?? '',
    ingredients: recipe.ingredients.map((ingredient) => ({
      quantity: ingredient.quantity === null ? '' : String(ingredient.quantity),
      unit: ingredient.unit ?? '',
      item: ingredient.item,
    })),
    steps: recipe.steps.map((step) => step.instruction),
  };
}

function normalizeFieldPath(field: string): string {
  return field
    .replace(/\[(\d+)\]/g, '.$1')
    .replace(/\.+/g, '.');
}

export interface MappedRecipeFormError {
  fieldErrors: RecipeFormErrors;
  formError?: string;
}

export function mapRecipeFormError(error: unknown): MappedRecipeFormError {
  if (!(error instanceof ApiError)) {
    return { fieldErrors: {}, formError: 'Something went wrong. Please try again.' };
  }
  if (error.status === 0) {
    return { fieldErrors: {}, formError: 'Unable to reach the server. Please try again.' };
  }
  if (error.status === 401) {
    return { fieldErrors: {}, formError: 'Your session has expired. Please log in again.' };
  }
  if (error.status === 403) {
    return { fieldErrors: {}, formError: 'You do not have permission to edit this recipe.' };
  }
  if (error.status === 404) {
    return { fieldErrors: {}, formError: 'This recipe could not be found.' };
  }
  if (error.status === 503) {
    return { fieldErrors: {}, formError: 'The recipe service is temporarily unavailable. Please try again.' };
  }
  if (error.status === 400 && error.code === 'VALIDATION_FAILED') {
    const fieldErrors: RecipeFormErrors = {};
    for (const detail of error.details) {
      if (detail.field) {
        fieldErrors[normalizeFieldPath(detail.field)] = detail.message || 'Invalid value.';
      }
    }
    if (Object.keys(fieldErrors).length > 0) return { fieldErrors };
    return { fieldErrors: {}, formError: 'Please check the form and try again.' };
  }
  return { fieldErrors: {}, formError: 'Something went wrong. Please try again.' };
}
