import { afterEach, describe, expect, it, vi } from 'vitest';
import { ApiError } from '../../lib/apiError';
import { formatDifficulty, formatMinutes, formatRecipeMeta, formatRelativeDate } from '../../lib/format';
import { genericErrorMessage } from '../../lib/errorMessages';
import { favoriteApi } from '../favorites/api/favoriteApi';
import { recipeApi } from './api/recipeApi';
import {
  emptyRecipeFormValues,
  mapRecipeFormError,
  recipeDetailToFormValues,
  toUpsertInput,
  validateRecipeForm,
} from './schemas/recipeForm';
import { formatIngredient, formatQuantity } from './utils/scaling';
import { categories, jsonResponse, recipeDetail } from '../../test/recipeFixtures';

describe('format helpers', () => {
  it('formats minutes, difficulty, metadata and relative dates', () => {
    expect(formatMinutes(0)).toBe('0 min');
    expect(formatMinutes(45)).toBe('45 min');
    expect(formatMinutes(60)).toBe('1 hr');
    expect(formatMinutes(135)).toBe('2 hr 15 min');
    expect(formatDifficulty('MEDIUM')).toBe('Medium');
    expect(
      formatRecipeMeta({
        totalMinutes: 40,
        difficulty: 'EASY',
        author: { displayName: 'Rafi Ahmed' },
      }),
    ).toBe('40 min · Easy · by Rafi Ahmed');
    const now = new Date('2026-12-30T12:00:00Z');
    expect(formatRelativeDate('2026-12-30T11:59:40Z', now)).toBe('just now');
    expect(formatRelativeDate('2026-12-30T11:55:00Z', now)).toBe('5 minutes ago');
    expect(formatRelativeDate('2026-12-30T11:00:00Z', now)).toBe('1 hour ago');
    expect(formatRelativeDate('2026-12-28T12:00:00Z', now)).toBe('2 days ago');
    expect(formatRelativeDate('2026-12-16T12:00:00Z', now)).toBe('2 weeks ago');
    expect(formatRelativeDate('not-a-date', now)).toBe('');
  });

  it('maps API errors to generic user messages', () => {
    expect(genericErrorMessage(new ApiError(0, 'NETWORK_ERROR', 'offline', []))).toContain('Unable to reach');
    expect(genericErrorMessage(new ApiError(401, 'UNAUTHORIZED', 'no', []))).toContain('session');
    expect(genericErrorMessage(new ApiError(404, 'NOT_FOUND', 'no', []))).toContain('could not be found');
    expect(genericErrorMessage(new Error('boom'), 'Fallback')).toBe('Fallback');
  });
});

describe('ingredient scaling', () => {
  it('formats whole, fractional and decimal quantities', () => {
    expect(formatQuantity(2)).toBe('2');
    expect(formatQuantity(0.25)).toBe('¼');
    expect(formatQuantity(1.5)).toBe('1½');
    expect(formatQuantity(2 / 3)).toBe('⅔');
    expect(formatQuantity(0.1)).toBe('0.10');
    expect(formatQuantity(1.234)).toBe('1¼');
    expect(formatQuantity(1.111)).toBe('1.11');
    expect(formatQuantity(-1)).toBe('');
  });

  it('scales ingredients and leaves null quantities unscaled', () => {
    expect(formatIngredient({ quantity: 1, unit: 'cup', item: 'rice' }, 2, 3)).toBe('1½ cup rice');
    expect(formatIngredient({ quantity: 1, unit: null, item: 'fish' }, 2, 1)).toBe('½ fish');
    expect(formatIngredient({ quantity: null, unit: null, item: 'salt to taste' }, 2, 8)).toBe(
      'salt to taste',
    );
  });
});

describe('recipe API modules', () => {
  afterEach(() => {
    vi.unstubAllGlobals();
    vi.restoreAllMocks();
  });

  it('serializes browse filters and mine queries', async () => {
    const fetchSpy = vi.fn<typeof fetch>(async () => jsonResponse({ content: [], page: 1, size: 9, totalElements: 0, totalPages: 0 }));
    vi.stubGlobal('fetch', fetchSpy);

    await recipeApi.browseRecipes({
      q: '  fish ',
      category: ['dinner', 'lunch'],
      difficulty: ['EASY'],
      cookTime: ['under30'],
      sort: 'quickest',
      page: 2,
      size: 9,
    });
    const browseUrl = String(fetchSpy.mock.calls[0][0]);
    expect(browseUrl).toContain('/recipes?');
    expect(browseUrl).toContain('q=fish');
    expect(browseUrl).toContain('category=dinner&category=lunch');
    expect(browseUrl).toContain('difficulty=EASY');
    expect(browseUrl).toContain('cookTime=under30');
    expect(browseUrl).toContain('sort=quickest');
    expect(browseUrl).toContain('page=2');
    expect(browseUrl).toContain('size=9');

    await recipeApi.getMine({ status: 'DRAFT', sort: 'title', page: 1, size: 10 });
    expect(String(fetchSpy.mock.calls[1][0])).toContain('/recipes/mine?status=DRAFT&sort=title&page=1&size=10');

    await recipeApi.getHome();
    expect(String(fetchSpy.mock.calls[2][0])).toMatch(/\/home$/);

    await recipeApi.getCategories();
    expect(String(fetchSpy.mock.calls[3][0])).toMatch(/\/categories$/);
  });

  it('builds favorite API requests with auth', async () => {
    const fetchSpy = vi.fn<typeof fetch>(async () => jsonResponse(undefined, 204));
    vi.stubGlobal('fetch', fetchSpy);

    await favoriteApi.list(2, 9);
    expect(String(fetchSpy.mock.calls[0][0])).toMatch(/\/favorites\?page=2&size=9$/);

    await favoriteApi.add('recipe/with space');
    expect(String(fetchSpy.mock.calls[1][0])).toMatch(/\/favorites\/recipe%2Fwith%20space$/);
    expect(fetchSpy.mock.calls[1][1]?.method).toBe('PUT');

    await favoriteApi.remove('r1');
    expect(fetchSpy.mock.calls[2][1]?.method).toBe('DELETE');

    await favoriteApi.status(['a', 'b']);
    expect(String(fetchSpy.mock.calls[3][0])).toMatch(/\/favorites\/status\?recipeIds=a%2Cb$/);
  });
});

describe('recipe form schema', () => {
  const validValues = {
    title: 'Shorshe Ilish',
    description: 'Mustard hilsa from a Dhaka kitchen.',
    categoryId: 'c3',
    difficulty: 'MEDIUM' as const,
    prepMinutes: '15',
    cookMinutes: '25',
    servings: '2',
    cookTip: 'Be gentle.',
    imageUrl: 'https://images.example.com/ilish.jpg',
    ingredients: [{ quantity: '1.5', unit: 'tbsp', item: 'mustard seeds' }],
    steps: ['Grind the mustard.', 'Simmer the fish.'],
  };

  it('accepts a valid form and converts it to an API payload', () => {
    expect(validateRecipeForm(validValues)).toEqual({});
    expect(toUpsertInput(validValues, 'DRAFT')).toEqual({
      title: 'Shorshe Ilish',
      description: 'Mustard hilsa from a Dhaka kitchen.',
      categoryId: 'c3',
      difficulty: 'MEDIUM',
      prepMinutes: 15,
      cookMinutes: 25,
      servings: 2,
      cookTip: 'Be gentle.',
      imageUrl: 'https://images.example.com/ilish.jpg',
      status: 'DRAFT',
      ingredients: [{ quantity: 1.5, unit: 'tbsp', item: 'mustard seeds' }],
      steps: ['Grind the mustard.', 'Simmer the fish.'],
    });
  });

  it('reports all field validation issues', () => {
    const errors = validateRecipeForm({
      ...emptyRecipeFormValues(),
      title: 'ab',
      description: '',
      prepMinutes: '0',
      cookMinutes: '0',
      servings: '101',
      imageUrl: 'ftp://example.com/a.png',
      cookTip: 'x'.repeat(501),
      ingredients: [{ quantity: '1.234', unit: 'u'.repeat(51), item: '' }],
      steps: [''],
    });
    expect(errors.title).toBeTruthy();
    expect(errors.description).toBeTruthy();
    expect(errors.categoryId).toBe('Category is required.');
    expect(errors.prepMinutes).toBeUndefined();
    expect(errors.cookMinutes).toBe('Prep and cook time cannot both be 0.');
    expect(errors.servings).toBeTruthy();
    expect(errors.imageUrl).toBeTruthy();
    expect(errors.cookTip).toBeTruthy();
    expect(errors['ingredients.0.quantity']).toBeTruthy();
    expect(errors['ingredients.0.unit']).toBeTruthy();
    expect(errors['ingredients.0.item']).toBeTruthy();
    expect(errors['steps.0']).toBeTruthy();
  });

  it('rejects zero total time and empty ingredient/step lists', () => {
    const errors = validateRecipeForm({
      ...validValues,
      prepMinutes: '0',
      cookMinutes: '0',
      ingredients: [],
      steps: [],
    });
    expect(errors.cookMinutes).toBe('Prep and cook time cannot both be 0.');
    expect(errors.ingredients).toBeTruthy();
    expect(errors.steps).toBeTruthy();
  });

  it('prefills edit values from a recipe detail', () => {
    const values = recipeDetailToFormValues(recipeDetail());
    expect(values.title).toBe('Shorshe Ilish');
    expect(values.categoryId).toBe('c3');
    expect(values.prepMinutes).toBe('15');
    expect(values.ingredients).toEqual([
      { quantity: '2', unit: 'tbsp', item: 'mustard seeds' },
      { quantity: '1', unit: '', item: 'hilsa fish' },
      { quantity: '', unit: '', item: 'salt to taste' },
    ]);
    expect(values.steps).toEqual([
      'Grind the mustard seeds with a little water.',
      'Simmer the fish gently in the mustard sauce.',
    ]);
  });

  it('maps API validation details onto form fields', () => {
    const apiError = new ApiError(400, 'VALIDATION_FAILED', 'invalid', [
      { field: 'ingredients[0].quantity', message: 'Quantity too large.' },
      { field: 'title', message: 'Title taken.' },
    ]);
    expect(mapRecipeFormError(apiError)).toEqual({
      fieldErrors: { 'ingredients.0.quantity': 'Quantity too large.', title: 'Title taken.' },
    });
    expect(mapRecipeFormError(new ApiError(403, 'FORBIDDEN', 'no', []))).toEqual({
      fieldErrors: {},
      formError: 'You do not have permission to edit this recipe.',
    });
    expect(mapRecipeFormError(new Error('network'))).toEqual({
      fieldErrors: {},
      formError: 'Something went wrong. Please try again.',
    });
  });

  it('provides empty form defaults', () => {
    expect(emptyRecipeFormValues()).toMatchObject({
      title: '',
      difficulty: 'MEDIUM',
      ingredients: [{ quantity: '', unit: '', item: '' }],
      steps: [''],
    });
    expect(categories).toHaveLength(5);
  });
});
