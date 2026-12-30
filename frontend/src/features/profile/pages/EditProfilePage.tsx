import { useEffect, useRef, useState, type FormEvent } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { PageContainer } from '../../../components/layout/PageContainer';
import { Button } from '../../../components/ui/Button';
import { FormField } from '../../../components/ui/FormField';
import type { FieldErrors } from '../../auth/schemas/authSchemas';
import { useAuth } from '../../auth/AuthContext';
import { mapProfileError } from '../errorMapping';
import { validateProfile, type ProfileValues } from '../schemas/profileSchemas';

const FIELD_ORDER: Array<keyof ProfileValues> = ['displayName', 'avatarUrl'];

export function EditProfilePage() {
  const { user, updateProfile } = useAuth();
  const navigate = useNavigate();
  const [values, setValues] = useState<ProfileValues>(() => ({
    displayName: user?.displayName ?? '',
    avatarUrl: user?.avatarUrl ?? '',
  }));
  const [errors, setErrors] = useState<FieldErrors<keyof ProfileValues>>({});
  const [formError, setFormError] = useState<string | undefined>();
  const [submitting, setSubmitting] = useState(false);
  const inFlight = useRef(false);
  const alertRef = useRef<HTMLDivElement>(null);

  useEffect(() => {
    if (formError) alertRef.current?.focus();
  }, [formError]);

  useEffect(() => {
    const first = FIELD_ORDER.find((field) => errors[field]);
    if (first) document.getElementById(first)?.focus();
  }, [errors]);

  if (!user) return null;

  const focusFirstError = (fields: FieldErrors<keyof ProfileValues>) => {
    const first = FIELD_ORDER.find((field) => fields[field]);
    if (first) document.getElementById(first)?.focus();
  };

  const updateField = (field: keyof ProfileValues, value: string) => {
    setValues((current) => ({ ...current, [field]: value }));
  };

  const onSubmit = async (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    if (inFlight.current) return;

    const nextErrors = validateProfile(values);
    if (Object.keys(nextErrors).length > 0) {
      setErrors(nextErrors);
      setFormError(undefined);
      focusFirstError(nextErrors);
      return;
    }

    inFlight.current = true;
    setSubmitting(true);
    setErrors({});
    setFormError(undefined);
    try {
      const trimmedName = values.displayName.trim();
      const trimmedAvatar = values.avatarUrl.trim();
      const avatarChanged = trimmedAvatar !== (user?.avatarUrl ?? '');
      const payload: { displayName: string; avatarUrl?: string | null } = {
        displayName: trimmedName,
      };
      if (trimmedAvatar) {
        payload.avatarUrl = trimmedAvatar;
      } else if (avatarChanged || user?.avatarUrl) {
        payload.avatarUrl = null;
      }
      await updateProfile(payload);
      navigate('/dashboard/profile', { replace: true });
    } catch (error) {
      const mapped = mapProfileError(error);
      setErrors(mapped.fieldErrors);
      setFormError(mapped.formError);
      if (Object.keys(mapped.fieldErrors).length > 0) {
        focusFirstError(mapped.fieldErrors);
      }
      inFlight.current = false;
      setSubmitting(false);
    }
  };

  return (
    <PageContainer>
      <section className="py-12 md:py-16">
        <div className="max-w-xl">
          <p className="text-eyebrow m-0 mb-3 text-accent">Account</p>
          <h1 className="m-0 font-display text-[clamp(40px,5vw,64px)] leading-none font-medium tracking-[-0.035em] text-ink">
            Edit profile
          </h1>
          <p className="mt-4 mb-0 text-[17px] leading-relaxed text-muted">
            Update the name and profile image shown on RecipeHub.
          </p>
        </div>

        <form
          noValidate
          onSubmit={onSubmit}
          aria-label="Edit profile"
          className="mt-10 flex max-w-xl flex-col gap-6 rounded-card border border-line bg-surface p-6 md:p-8"
        >
          {formError && (
            <div
              ref={alertRef}
              role="alert"
              tabIndex={-1}
              className="rounded-input border border-accent/30 bg-accent-tint px-4 py-3 text-[14px] leading-relaxed text-accent-tint-text"
            >
              {formError}
            </div>
          )}

          <div>
            <label
              htmlFor="readonly-email"
              className="mb-2 block text-[14px] font-medium text-ink"
            >
              Email
            </label>
            <input
              id="readonly-email"
              value={user.email}
              readOnly
              aria-readonly="true"
              className="min-h-14 w-full rounded-input border border-line bg-page px-5 text-[16px] text-muted"
            />
            <p className="mt-2 mb-0 text-[13px] text-muted">
              Email is read-only and cannot be changed.
            </p>
          </div>

          <FormField
            id="displayName"
            name="displayName"
            type="text"
            label="Name"
            autoComplete="name"
            value={values.displayName}
            error={errors.displayName}
            disabled={submitting}
            onChange={(event) => updateField('displayName', event.target.value)}
          />

          <FormField
            id="avatarUrl"
            name="avatarUrl"
            type="url"
            label="Profile image URL"
            placeholder="https://"
            autoComplete="off"
            value={values.avatarUrl}
            error={errors.avatarUrl}
            hint="Leave blank to remove your profile image."
            disabled={submitting}
            onChange={(event) => updateField('avatarUrl', event.target.value)}
          />

          <div className="flex flex-wrap gap-3">
            <Button
              type="submit"
              variant="dark"
              size="md"
              loading={submitting}
              loadingLabel="Saving…"
            >
              Save changes
            </Button>
            <Link
              to="/dashboard/profile"
              className="inline-flex min-h-12 items-center justify-center rounded-pill border border-line px-6 text-[15px] font-medium text-ink no-underline hover:border-ink"
            >
              Cancel
            </Link>
          </div>
        </form>
      </section>
    </PageContainer>
  );
}
