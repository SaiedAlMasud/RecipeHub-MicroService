import type {
  AuthorSummary,
  Category,
  FavoriteItem,
  RecipeDetail,
  RecipeSummary,
  UserProfile,
} from '../types/api';

export const testUser: UserProfile = {
  id: '11111111-1111-1111-1111-111111111111',
  email: 'cook@example.com',
  displayName: 'Test Cook',
  avatarUrl: null,
  roles: ['ROLE_USER'],
  createdAt: '2026-12-26T10:00:00Z',
};

export const otherAuthor: AuthorSummary = {
  id: '22222222-2222-2222-2222-222222222222',
  displayName: 'Rafi Ahmed',
  avatarUrl: null,
};

export const categories: Category[] = [
  { id: 'c1', name: 'Breakfast', slug: 'breakfast', sortOrder: 1 },
  { id: 'c2', name: 'Lunch', slug: 'lunch', sortOrder: 2 },
  { id: 'c3', name: 'Dinner', slug: 'dinner', sortOrder: 3 },
  { id: 'c4', name: 'Dessert', slug: 'dessert', sortOrder: 4 },
  { id: 'c5', name: 'Vegetarian', slug: 'vegetarian', sortOrder: 5 },
];

export function recipeSummary(overrides: Partial<RecipeSummary> = {}): RecipeSummary {
  const category = categories.find((item) => item.slug === 'dinner') ?? categories[2];
  return {
    id: 'recipe-1',
    title: 'Shorshe Ilish',
    description: 'Mustard hilsa from a Dhaka kitchen.',
    category: { id: category.id, name: category.name, slug: category.slug },
    difficulty: 'MEDIUM',
    prepMinutes: 15,
    cookMinutes: 25,
    totalMinutes: 40,
    servings: 2,
    imageUrl: 'https://images.example.com/ilish.jpg',
    status: 'PUBLISHED',
    author: otherAuthor,
    favoriteCount: 12,
    publishedAt: '2026-12-20T10:00:00Z',
    updatedAt: '2026-12-20T10:00:00Z',
    ...overrides,
  };
}

export function recipeDetail(overrides: Partial<RecipeDetail> = {}): RecipeDetail {
  return {
    ...recipeSummary(),
    cookTip: 'Do not stir too much once the fish is in the pan.',
    ingredients: [
      { position: 1, quantity: 2, unit: 'tbsp', item: 'mustard seeds' },
      { position: 2, quantity: 1, unit: null, item: 'hilsa fish' },
      { position: 3, quantity: null, unit: null, item: 'salt to taste' },
    ],
    steps: [
      { position: 1, instruction: 'Grind the mustard seeds with a little water.' },
      { position: 2, instruction: 'Simmer the fish gently in the mustard sauce.' },
    ],
    createdAt: '2026-12-20T09:00:00Z',
    ...overrides,
  };
}

export function favoriteItem(overrides: Partial<FavoriteItem> = {}): FavoriteItem {
  const recipe = recipeSummary();
  return {
    recipeId: recipe.id,
    favoritedAt: '2026-12-22T10:00:00Z',
    recipe,
    ...overrides,
  };
}

export function authBody(user: UserProfile = testUser) {
  return {
    accessToken: 'access-token',
    tokenType: 'Bearer',
    expiresIn: 900,
    user,
  };
}

export function jsonResponse(body: unknown, status = 200): Response {
  return new Response(body === undefined ? null : JSON.stringify(body), {
    status,
    headers: { 'content-type': 'application/json' },
  });
}

export function errorResponse(status: number, code: string, details: unknown[] = []): Response {
  return jsonResponse({ status, code, message: 'error', details }, status);
}
