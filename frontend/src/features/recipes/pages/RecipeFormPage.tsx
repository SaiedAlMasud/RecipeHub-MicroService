import { useEffect, useRef, useState, type FormEvent } from 'react';
import { Link, useNavigate, useParams } from 'react-router-dom';
import { EmptyState } from '../../../components/ui/EmptyState';
import { ErrorState } from '../../../components/ui/ErrorState';
import { LoadingState } from '../../../components/ui/LoadingState';
import { Button } from '../../../components/ui/Button';
import { ApiError } from '../../../lib/apiError';
import { genericErrorMessage } from '../../../lib/errorMessages';
import type { Category, Difficulty, RecipeStatus } from '../../../types/api';
import { useAuth } from '../../auth/AuthContext';
import { recipeApi } from '../api/recipeApi';
import { RecipeImage } from '../components/RecipeImage';
import {
  emptyRecipeFormValues,
  mapRecipeFormError,
  recipeDetailToFormValues,
  toUpsertInput,
  validateRecipeForm,
  type IngredientDraft,
  type RecipeFormErrors,
  type RecipeFormValues,
} from '../schemas/recipeForm';

const inputBase =
  'min-h-[52px] w-full rounded-input border bg-surface px-4.5 text-[16px] text-ink placeholder:text-muted transition-colors focus:border-ink focus:outline-none focus:ring-3 focus:ring-ink/12 disabled:cursor-not-allowed disabled:opacity-60';
const textareaBase = `${inputBase} resize-y py-3.5 leading-[1.55]`;

function fieldClass(error?: string): string {
  return `${inputBase} ${error ? 'border-accent' : 'border-input-border'}`.trim();
}

function textareaClass(error?: string): string {
  return `${textareaBase} ${error ? 'border-accent' : 'border-input-border'}`.trim();
}

function ErrorMessage({ id, message }: { id: string; message?: string }) {
  if (!message) return null;
  return (
    <p id={id} className="m-0 text-[13px] leading-relaxed text-accent">
      {message}
    </p>
  );
}

function isValidHttpUrl(value: string): boolean {
  try {
    const url = new URL(value);
    return (url.protocol === 'http:' || url.protocol === 'https:') && Boolean(url.host);
  } catch {
    return false;
  }
}

export function RecipeFormPage() {
  const { id } = useParams<{ id: string }>();
  const isEdit = Boolean(id);
  const navigate = useNavigate();
  const { user } = useAuth();

  const [categories, setCategories] = useState<Category[]>([]);
  const [values, setValues] = useState<RecipeFormValues>(emptyRecipeFormValues);
  const [errors, setErrors] = useState<RecipeFormErrors>({});
  const [formError, setFormError] = useState<string | null>(null);
  const [submitting, setSubmitting] = useState<RecipeStatus | null>(null);
  const [loading, setLoading] = useState(true);
  const [loadError, setLoadError] = useState<{ status: number; message: string } | null>(null);
  const [forbidden, setForbidden] = useState(false);
  const [reloadKey, setReloadKey] = useState(0);
  const busyRef = useRef(false);
  const alertRef = useRef<HTMLDivElement>(null);

  useEffect(() => {
    const controller = new AbortController();
    let alive = true;
    const categoriesPromise = recipeApi.getCategories(controller.signal);
    const recipePromise = id ? recipeApi.getRecipe(id, controller.signal) : Promise.resolve(null);
    Promise.all([categoriesPromise, recipePromise])
      .then(([categoryList, recipe]) => {
        if (!alive) return;
        setCategories(categoryList);
        if (recipe) {
          if (!user || recipe.author.id !== user.id) {
            setForbidden(true);
          } else {
            setForbidden(false);
            setValues(recipeDetailToFormValues(recipe));
          }
        } else {
          setValues(emptyRecipeFormValues());
        }
      })
      .catch((fetchError: unknown) => {
        if (!alive) return;
        setForbidden(false);
        setLoadError({
          status: fetchError instanceof ApiError ? fetchError.status : 0,
          message: genericErrorMessage(fetchError, 'We could not load this page. Please try again.'),
        });
      })
      .finally(() => {
        if (alive) setLoading(false);
      });
    return () => {
      alive = false;
      controller.abort();
    };
  }, [id, reloadKey, user]);

  const retryLoad = () => {
    setLoadError(null);
    setForbidden(false);
    setLoading(true);
    setReloadKey((value) => value + 1);
  };

  useEffect(() => {
    if (formError) alertRef.current?.focus();
  }, [formError]);

  const focusFirstError = (nextErrors: RecipeFormErrors) => {
    const firstKey = Object.keys(nextErrors)[0];
    if (!firstKey) return;
    let elementId: string | null = null;
    if (firstKey === 'title') elementId = 'recipe-title';
    else if (firstKey === 'description') elementId = 'recipe-description';
    else if (firstKey === 'categoryId') elementId = 'recipe-category';
    else if (firstKey === 'prepMinutes') elementId = 'recipe-prep';
    else if (firstKey === 'cookMinutes') elementId = 'recipe-cook';
    else if (firstKey === 'servings') elementId = 'recipe-servings';
    else if (firstKey === 'cookTip') elementId = 'recipe-cook-tip';
    else if (firstKey === 'imageUrl') elementId = 'recipe-image-url';
    else if (firstKey.startsWith('ingredients.')) {
      const parts = firstKey.split('.');
      const index = parts[1];
      const field = parts[2];
      if (field) elementId = `ingredient-${field}-${index}`;
    } else if (firstKey.startsWith('steps.')) {
      elementId = `recipe-step-${firstKey.split('.')[1]}`;
    }
    if (elementId) document.getElementById(elementId)?.focus();
  };

  const handleSubmit = async (status: RecipeStatus) => {
    if (busyRef.current) return;
    const validationErrors = validateRecipeForm(values);
    if (Object.keys(validationErrors).length > 0) {
      setErrors(validationErrors);
      setFormError(null);
      focusFirstError(validationErrors);
      return;
    }
    busyRef.current = true;
    setSubmitting(status);
    setErrors({});
    setFormError(null);
    try {
      const input = toUpsertInput(values, status);
      const saved = isEdit && id
        ? await recipeApi.updateRecipe(id, input)
        : await recipeApi.createRecipe(input);
      navigate(`/recipes/${saved.id}`, { replace: true });
    } catch (submitError) {
      const mapped = mapRecipeFormError(submitError);
      setErrors(mapped.fieldErrors);
      setFormError(mapped.formError ?? null);
      focusFirstError(mapped.fieldErrors);
      busyRef.current = false;
      setSubmitting(null);
    }
  };

  const onSubmit = (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    void handleSubmit('PUBLISHED');
  };

  const updateIngredient = (index: number, patch: Partial<IngredientDraft>) => {
    setValues((current) => ({
      ...current,
      ingredients: current.ingredients.map((ingredient, itemIndex) =>
        itemIndex === index ? { ...ingredient, ...patch } : ingredient,
      ),
    }));
  };

  const addIngredient = () => {
    setValues((current) => ({
      ...current,
      ingredients: [...current.ingredients, { quantity: '', unit: '', item: '' }],
    }));
  };

  const removeIngredient = (index: number) => {
    setValues((current) => ({
      ...current,
      ingredients: current.ingredients.filter((_, itemIndex) => itemIndex !== index),
    }));
  };

  const updateStep = (index: number, instruction: string) => {
    setValues((current) => ({
      ...current,
      steps: current.steps.map((step, stepIndex) => (stepIndex === index ? instruction : step)),
    }));
  };

  const addStep = () => {
    setValues((current) => ({ ...current, steps: [...current.steps, ''] }));
  };

  const removeStep = (index: number) => {
    setValues((current) => ({
      ...current,
      steps: current.steps.filter((_, stepIndex) => stepIndex !== index),
    }));
  };

  if (loading) {
    return (
      <div className="mx-auto max-w-[1280px] px-[clamp(20px,4vw,48px)] py-16">
        <LoadingState variant="page" label="Loading recipe form" />
      </div>
    );
  }

  if (loadError) {
    if (loadError.status === 404) {
      return (
        <div className="mx-auto max-w-[1280px] px-[clamp(20px,4vw,48px)] py-16">
          <EmptyState
            title="Recipe not found"
            description="This recipe may have been removed or is not available to edit."
            action={
              <Link
                to="/dashboard"
                className="inline-flex min-h-11 items-center justify-center rounded-pill bg-ink px-5 text-[15px] font-medium text-page no-underline hover:bg-accent"
              >
                Back to My kitchen
              </Link>
            }
          />
        </div>
      );
    }
    if (loadError.status === 403) {
      return (
        <div className="mx-auto max-w-[1280px] px-[clamp(20px,4vw,48px)] py-16">
          <EmptyState
            title="You can’t edit this recipe"
            description="Only the recipe author can change its details."
            action={
              <Link
                to="/dashboard"
                className="inline-flex min-h-11 items-center justify-center rounded-pill bg-ink px-5 text-[15px] font-medium text-page no-underline hover:bg-accent"
              >
                Back to My kitchen
              </Link>
            }
          />
        </div>
      );
    }
    return (
      <div className="mx-auto max-w-[1280px] px-[clamp(20px,4vw,48px)] py-16">
        <ErrorState
          title="Could not load recipe form"
          message={loadError.message}
          onRetry={retryLoad}
        />
      </div>
    );
  }

  if (forbidden) {
    return (
      <div className="mx-auto max-w-[1280px] px-[clamp(20px,4vw,48px)] py-16">
        <EmptyState
          title="You can’t edit this recipe"
          description="Only the recipe author can change its details."
          action={
            <Link
              to="/dashboard"
              className="inline-flex min-h-11 items-center justify-center rounded-pill bg-ink px-5 text-[15px] font-medium text-page no-underline hover:bg-accent"
            >
              Back to My kitchen
            </Link>
          }
        />
      </div>
    );
  }

  const imageUrl = values.imageUrl.trim();
  const previewUrl = imageUrl && isValidHttpUrl(imageUrl) ? imageUrl : null;

  return (
    <>
      <section className="mx-auto flex max-w-[1280px] flex-wrap items-end justify-between gap-x-8 gap-y-5 px-[clamp(20px,4vw,48px)] pt-10 pb-8">
        <div className="flex flex-col gap-3">
          <Link
            to="/dashboard"
            className="inline-flex min-h-11 items-center gap-2 self-start py-2.5 text-[15px] text-muted no-underline hover:text-ink"
          >
            <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.8" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
              <path d="M19 12H5M11 6l-6 6 6 6" />
            </svg>
            My kitchen
          </Link>
          <h1 className="m-0 font-display text-[clamp(38px,4.8vw,68px)] leading-none font-medium tracking-[-0.035em]">
            {isEdit ? 'Edit recipe' : 'Add a recipe'}
          </h1>
          <p className="m-0 text-[17px] text-muted">Tell the world how you cook it.</p>
        </div>
      </section>

      <form
        noValidate
        onSubmit={onSubmit}
        className="mx-auto flex max-w-[1280px] flex-wrap items-start gap-x-14 px-[clamp(20px,4vw,48px)] pb-24"
      >
        <div className="min-w-0 flex-[1_1_640px]">
          {formError && (
            <div
              ref={alertRef}
              role="alert"
              tabIndex={-1}
              className="mb-6 rounded-input border border-accent/30 bg-accent-tint px-4 py-3 text-[14px] leading-relaxed text-accent-tint-text"
            >
              {formError}
            </div>
          )}

          <div className="flex flex-wrap gap-x-12 gap-y-5 border-t border-line py-10">
            <div className="flex flex-[0_0_200px] flex-col gap-1.5">
              <h2 className="m-0 text-[18px] font-semibold">Basics</h2>
              <p className="m-0 text-[14px] leading-[1.5] text-muted">The name and a short hook.</p>
            </div>
            <div className="flex min-w-0 flex-[1_1_380px] flex-col gap-5">
              <div className="flex flex-col gap-2">
                <label htmlFor="recipe-title" className="text-[14px] font-medium">Recipe title</label>
                <input
                  id="recipe-title"
                  type="text"
                  value={values.title}
                  onChange={(event) => setValues((current) => ({ ...current, title: event.target.value }))}
                  placeholder="e.g. Shorshe Ilish"
                  aria-invalid={errors.title ? true : undefined}
                  aria-describedby={errors.title ? 'recipe-title-error' : undefined}
                  className={fieldClass(errors.title)}
                />
                <ErrorMessage id="recipe-title-error" message={errors.title} />
              </div>
              <div className="flex flex-col gap-2">
                <label htmlFor="recipe-description" className="text-[14px] font-medium">Short description</label>
                <textarea
                  id="recipe-description"
                  rows={3}
                  value={values.description}
                  onChange={(event) => setValues((current) => ({ ...current, description: event.target.value }))}
                  placeholder="One or two sentences about the dish"
                  aria-invalid={errors.description ? true : undefined}
                  aria-describedby={errors.description ? 'recipe-description-error' : undefined}
                  className={textareaClass(errors.description)}
                />
                <ErrorMessage id="recipe-description-error" message={errors.description} />
              </div>
              <div className="flex flex-col gap-2">
                <label htmlFor="recipe-category" className="text-[14px] font-medium">Category</label>
                <select
                  id="recipe-category"
                  value={values.categoryId}
                  onChange={(event) => setValues((current) => ({ ...current, categoryId: event.target.value }))}
                  aria-invalid={errors.categoryId ? true : undefined}
                  aria-describedby={errors.categoryId ? 'recipe-category-error' : undefined}
                  className={fieldClass(errors.categoryId)}
                >
                  <option value="">Select a category</option>
                  {categories.map((category) => (
                    <option key={category.id} value={category.id}>
                      {category.name}
                    </option>
                  ))}
                </select>
                <ErrorMessage id="recipe-category-error" message={errors.categoryId} />
              </div>
              <fieldset className="m-0 flex flex-col gap-2.5 border-0 p-0">
                <legend className="m-0 mb-2.5 p-0 text-[14px] font-medium">Difficulty</legend>
                <div className="flex flex-wrap gap-2.5">
                  {(['EASY', 'MEDIUM', 'HARD'] as Difficulty[]).map((level) => (
                    <label
                      key={level}
                      className={`inline-flex min-h-12 cursor-pointer items-center gap-2.5 rounded-pill border bg-surface px-5 text-[15px] ${
                        values.difficulty === level ? 'border-ink' : 'border-input-border'
                      }`}
                    >
                      <input
                        type="radio"
                        name="difficulty"
                        value={level}
                        checked={values.difficulty === level}
                        onChange={() => setValues((current) => ({ ...current, difficulty: level }))}
                        className="m-0 h-[18px] w-[18px] accent-[#C73E1D]"
                      />
                      {level === 'EASY' ? 'Easy' : level === 'MEDIUM' ? 'Medium' : 'Hard'}
                    </label>
                  ))}
                </div>
              </fieldset>
            </div>
          </div>

          <div className="flex flex-wrap gap-x-12 gap-y-5 border-t border-line py-10">
            <div className="flex flex-[0_0_200px] flex-col gap-1.5">
              <h2 className="m-0 text-[18px] font-semibold">Time and servings</h2>
            </div>
            <div className="flex min-w-0 flex-[1_1_380px] flex-row flex-wrap gap-4">
              <div className="flex min-w-[120px] flex-[1_1_120px] flex-col gap-2">
                <label htmlFor="recipe-prep" className="text-[14px] font-medium">Prep (min)</label>
                <input
                  id="recipe-prep"
                  type="number"
                  min={0}
                  max={1440}
                  value={values.prepMinutes}
                  onChange={(event) => setValues((current) => ({ ...current, prepMinutes: event.target.value }))}
                  placeholder="15"
                  aria-invalid={errors.prepMinutes ? true : undefined}
                  aria-describedby={errors.prepMinutes ? 'recipe-prep-error' : undefined}
                  className={fieldClass(errors.prepMinutes)}
                />
                <ErrorMessage id="recipe-prep-error" message={errors.prepMinutes} />
              </div>
              <div className="flex min-w-[120px] flex-[1_1_120px] flex-col gap-2">
                <label htmlFor="recipe-cook" className="text-[14px] font-medium">Cook (min)</label>
                <input
                  id="recipe-cook"
                  type="number"
                  min={0}
                  max={1440}
                  value={values.cookMinutes}
                  onChange={(event) => setValues((current) => ({ ...current, cookMinutes: event.target.value }))}
                  placeholder="25"
                  aria-invalid={errors.cookMinutes ? true : undefined}
                  aria-describedby={errors.cookMinutes ? 'recipe-cook-error' : undefined}
                  className={fieldClass(errors.cookMinutes)}
                />
                <ErrorMessage id="recipe-cook-error" message={errors.cookMinutes} />
              </div>
              <div className="flex min-w-[120px] flex-[1_1_120px] flex-col gap-2">
                <label htmlFor="recipe-servings" className="text-[14px] font-medium">Serves</label>
                <input
                  id="recipe-servings"
                  type="number"
                  min={1}
                  max={100}
                  value={values.servings}
                  onChange={(event) => setValues((current) => ({ ...current, servings: event.target.value }))}
                  placeholder="4"
                  aria-invalid={errors.servings ? true : undefined}
                  aria-describedby={errors.servings ? 'recipe-servings-error' : undefined}
                  className={fieldClass(errors.servings)}
                />
                <ErrorMessage id="recipe-servings-error" message={errors.servings} />
              </div>
            </div>
          </div>

          <div className="flex flex-wrap gap-x-12 gap-y-5 border-t border-line py-10">
            <div className="flex flex-[0_0_200px] flex-col gap-1.5">
              <h2 className="m-0 text-[18px] font-semibold">Ingredients</h2>
              <p className="m-0 text-[14px] leading-[1.5] text-muted">One line per ingredient.</p>
            </div>
            <div className="flex min-w-0 flex-[1_1_380px] flex-col gap-3">
              {errors.ingredients && <ErrorMessage id="recipe-ingredients-error" message={errors.ingredients} />}
              {values.ingredients.map((ingredient, index) => {
                const quantityError = errors[`ingredients.${index}.quantity`];
                const unitError = errors[`ingredients.${index}.unit`];
                const itemError = errors[`ingredients.${index}.item`];
                return (
                  <div key={index} className="flex flex-col gap-2">
                    <div className="flex flex-wrap items-start gap-3">
                      <label htmlFor={`ingredient-quantity-${index}`} className="sr-only">
                        Quantity {index + 1}
                      </label>
                      <input
                        id={`ingredient-quantity-${index}`}
                        type="text"
                        inputMode="decimal"
                        value={ingredient.quantity}
                        onChange={(event) => updateIngredient(index, { quantity: event.target.value })}
                        placeholder="2"
                        aria-invalid={quantityError ? true : undefined}
                        className={`${fieldClass(quantityError)} min-w-[100px] flex-[0_0_120px]`}
                      />
                      <label htmlFor={`ingredient-unit-${index}`} className="sr-only">
                        Unit {index + 1}
                      </label>
                      <input
                        id={`ingredient-unit-${index}`}
                        type="text"
                        value={ingredient.unit}
                        onChange={(event) => updateIngredient(index, { unit: event.target.value })}
                        placeholder="tbsp"
                        aria-invalid={unitError ? true : undefined}
                        className={`${fieldClass(unitError)} min-w-[90px] flex-[0_0_100px]`}
                      />
                      <label htmlFor={`ingredient-item-${index}`} className="sr-only">
                        Ingredient {index + 1}
                      </label>
                      <input
                        id={`ingredient-item-${index}`}
                        type="text"
                        value={ingredient.item}
                        onChange={(event) => updateIngredient(index, { item: event.target.value })}
                        placeholder="Ingredient"
                        aria-invalid={itemError ? true : undefined}
                        className={`${fieldClass(itemError)} min-w-[180px] flex-[1_1_180px]`}
                      />
                      <button
                        type="button"
                        aria-label={`Remove ingredient ${index + 1}`}
                        disabled={values.ingredients.length <= 1}
                        onClick={() => removeIngredient(index)}
                        className="inline-flex h-11 w-11 flex-none items-center justify-center rounded-full border border-line bg-surface text-ink hover:border-ink disabled:cursor-not-allowed disabled:opacity-40"
                      >
                        <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.8" strokeLinecap="round" aria-hidden="true">
                          <path d="M6 6l12 12M18 6L6 18" />
                        </svg>
                      </button>
                    </div>
                    {(quantityError || unitError || itemError) && (
                      <div className="flex flex-col gap-1">
                        {quantityError && <ErrorMessage id={`ingredient-quantity-${index}-error`} message={quantityError} />}
                        {unitError && <ErrorMessage id={`ingredient-unit-${index}-error`} message={unitError} />}
                        {itemError && <ErrorMessage id={`ingredient-item-${index}-error`} message={itemError} />}
                      </div>
                    )}
                  </div>
                );
              })}
              <button
                type="button"
                onClick={addIngredient}
                className="mt-1 inline-flex min-h-11 items-center gap-2 self-start rounded-pill border border-dashed border-[#B9B3A6] bg-transparent px-5 text-[15px] font-medium text-ink hover:border-ink"
              >
                <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" aria-hidden="true">
                  <path d="M12 5v14M5 12h14" />
                </svg>
                Add ingredient
              </button>
            </div>
          </div>

          <div className="flex flex-wrap gap-x-12 gap-y-5 border-t border-line py-10">
            <div className="flex flex-[0_0_200px] flex-col gap-1.5">
              <h2 className="m-0 text-[18px] font-semibold">Method</h2>
              <p className="m-0 text-[14px] leading-[1.5] text-muted">Write each step clearly.</p>
            </div>
            <div className="flex min-w-0 flex-[1_1_380px] flex-col gap-4">
              {errors.steps && <ErrorMessage id="recipe-steps-error" message={errors.steps} />}
              {values.steps.map((step, index) => {
                const stepError = errors[`steps.${index}`];
                return (
                  <div key={index} className="flex flex-col gap-1.5">
                    <div className="flex items-start gap-4">
                      <span className="mt-1.5 inline-flex h-10 w-10 flex-none items-center justify-center rounded-full bg-ink font-display text-[18px] text-page">
                        {index + 1}
                      </span>
                      <label htmlFor={`recipe-step-${index}`} className="sr-only">
                        Step {index + 1}
                      </label>
                      <textarea
                        id={`recipe-step-${index}`}
                        rows={3}
                        value={step}
                        onChange={(event) => updateStep(index, event.target.value)}
                        placeholder={index === 0 ? 'Describe the first step' : 'Describe the next step'}
                        aria-invalid={stepError ? true : undefined}
                        aria-describedby={stepError ? `recipe-step-${index}-error` : undefined}
                        className={textareaClass(stepError)}
                      />
                      <button
                        type="button"
                        aria-label={`Remove step ${index + 1}`}
                        disabled={values.steps.length <= 1}
                        onClick={() => removeStep(index)}
                        className="mt-1 inline-flex h-11 w-11 flex-none items-center justify-center rounded-full border border-line bg-surface text-ink hover:border-ink disabled:cursor-not-allowed disabled:opacity-40"
                      >
                        <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.8" strokeLinecap="round" aria-hidden="true">
                          <path d="M6 6l12 12M18 6L6 18" />
                        </svg>
                      </button>
                    </div>
                    <ErrorMessage id={`recipe-step-${index}-error`} message={stepError} />
                  </div>
                );
              })}
              <button
                type="button"
                onClick={addStep}
                className="inline-flex min-h-11 items-center gap-2 self-start rounded-pill border border-dashed border-[#B9B3A6] bg-transparent px-5 text-[15px] font-medium text-ink hover:border-ink"
              >
                <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" aria-hidden="true">
                  <path d="M12 5v14M5 12h14" />
                </svg>
                Add step
              </button>
            </div>
          </div>

          <div className="flex flex-wrap items-center justify-end gap-3 border-t border-line pt-8">
            <Button
              type="button"
              variant="outline"
              size="md"
              className="min-h-[52px] px-7"
              disabled={submitting !== null}
              loading={submitting === 'DRAFT'}
              loadingLabel="Saving…"
              onClick={() => void handleSubmit('DRAFT')}
            >
              Save as draft
            </Button>
            <Button
              type="button"
              variant="dark"
              size="md"
              className="min-h-[52px] px-8"
              disabled={submitting !== null}
              loading={submitting === 'PUBLISHED'}
              loadingLabel="Publishing…"
              onClick={() => void handleSubmit('PUBLISHED')}
            >
              Publish recipe
            </Button>
          </div>
        </div>

        <aside className="flex max-w-full flex-[0_0_340px] flex-col gap-6 pt-10">
          <div className="flex flex-col gap-3">
            <span className="text-[14px] font-medium">Photo</span>
            <RecipeImage
              recipeId={id ?? values.title}
              title={values.title.trim() || 'Recipe photo preview'}
              imageUrl={previewUrl}
              variant="preview"
            />
            <p className="m-0 text-[13px] text-muted">Image preview — paste an image URL below.</p>
            <div className="flex flex-col gap-2">
              <label htmlFor="recipe-image-url" className="text-[13px] text-muted">Or paste an image URL</label>
              <input
                id="recipe-image-url"
                type="url"
                value={values.imageUrl}
                onChange={(event) => setValues((current) => ({ ...current, imageUrl: event.target.value }))}
                placeholder="https://"
                aria-invalid={errors.imageUrl ? true : undefined}
                aria-describedby={errors.imageUrl ? 'recipe-image-url-error' : undefined}
                className={fieldClass(errors.imageUrl)}
              />
              <ErrorMessage id="recipe-image-url-error" message={errors.imageUrl} />
            </div>
          </div>

          <div className="flex flex-col gap-2">
            <label htmlFor="recipe-cook-tip" className="text-[14px] font-medium">Cook’s tip (optional)</label>
            <textarea
              id="recipe-cook-tip"
              rows={3}
              value={values.cookTip}
              onChange={(event) => setValues((current) => ({ ...current, cookTip: event.target.value }))}
              placeholder="A small note that helps the dish turn out right"
              aria-invalid={errors.cookTip ? true : undefined}
              aria-describedby={errors.cookTip ? 'recipe-cook-tip-error' : undefined}
              className={textareaClass(errors.cookTip)}
            />
            <ErrorMessage id="recipe-cook-tip-error" message={errors.cookTip} />
          </div>

          <div className="flex flex-col gap-2.5 rounded-[20px] bg-accent-tint p-6">
            <span className="text-eyebrow text-accent-tint-text">Tips</span>
            <p className="m-0 text-[15px] leading-[1.6]">
              A bright photo from above makes a dish easy to love. Keep steps short, and say how long each one takes.
            </p>
          </div>
        </aside>
      </form>
    </>
  );
}
