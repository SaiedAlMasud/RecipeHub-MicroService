import { useEffect, useRef, useState, type FormEvent } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { Button } from '../../../components/ui/Button';
import { FormField } from '../../../components/ui/FormField';
import { useAuth } from '../AuthContext';
import { mapRegisterError } from '../errorMapping';
import {
  validateRegister,
  type FieldErrors,
  type RegisterValues,
} from '../schemas/authSchemas';

const INITIAL_VALUES: RegisterValues = {
  displayName: '',
  email: '',
  avatarUrl: '',
  password: '',
  confirmPassword: '',
};

const FIELD_ORDER: Array<keyof RegisterValues> = [
  'displayName',
  'email',
  'avatarUrl',
  'password',
  'confirmPassword',
];

export function RegisterPage() {
  const { register } = useAuth();
  const navigate = useNavigate();
  const [values, setValues] = useState<RegisterValues>(INITIAL_VALUES);
  const [errors, setErrors] = useState<FieldErrors<keyof RegisterValues>>({});
  const [formError, setFormError] = useState<string | undefined>();
  const [submitting, setSubmitting] = useState(false);
  const inFlight = useRef(false);
  const alertRef = useRef<HTMLDivElement>(null);

  useEffect(() => {
    if (formError) {
      alertRef.current?.focus();
    }
  }, [formError]);

  const focusFirstError = (fields: FieldErrors<keyof RegisterValues>) => {
    const first = FIELD_ORDER.find((field) => fields[field]);
    if (first) {
      document.getElementById(first)?.focus();
    }
  };

  const updateField = (field: keyof RegisterValues, value: string) => {
    setValues((current) => ({ ...current, [field]: value }));
  };

  const onSubmit = async (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    if (inFlight.current) return;

    const nextErrors = validateRegister(values);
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
      const avatarUrl = values.avatarUrl.trim();
      await register({
        displayName: values.displayName.trim(),
        email: values.email.trim(),
        password: values.password,
        ...(avatarUrl ? { avatarUrl } : {}),
      });
      navigate('/dashboard', { replace: true });
    } catch (error) {
      const mapped = mapRegisterError<keyof RegisterValues>(error);
      setErrors(mapped.fieldErrors);
      setFormError(mapped.formError);
      const hasFieldErrors = Object.keys(mapped.fieldErrors).length > 0;
      if (hasFieldErrors) {
        focusFirstError(mapped.fieldErrors);
      }
      inFlight.current = false;
      setSubmitting(false);
    }
  };

  return (
    <form
      noValidate
      onSubmit={onSubmit}
      className="flex flex-1 flex-col justify-center gap-7 py-8"
      aria-label="Create account"
    >
      <div className="flex flex-col gap-3">
        <h1 className="m-0 font-display text-[clamp(40px,4vw,56px)] leading-none font-medium tracking-[-0.035em] text-ink">
          Create account
        </h1>
        <p className="m-0 text-[17px] leading-[1.5] text-muted">
          Join RecipeHub and share your delicious recipes.
        </p>
      </div>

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

      <div className="flex flex-col gap-5">
        <FormField
          id="displayName"
          name="displayName"
          type="text"
          label="Name"
          placeholder="Your name"
          autoComplete="name"
          value={values.displayName}
          error={errors.displayName}
          disabled={submitting}
          onChange={(event) => updateField('displayName', event.target.value)}
        />
        <FormField
          id="email"
          name="email"
          type="email"
          label="Email"
          placeholder="you@example.com"
          autoComplete="email"
          value={values.email}
          error={errors.email}
          disabled={submitting}
          onChange={(event) => updateField('email', event.target.value)}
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
          disabled={submitting}
          onChange={(event) => updateField('avatarUrl', event.target.value)}
        />
        <FormField
          id="password"
          name="password"
          type="password"
          label="Password"
          placeholder="Create a password"
          autoComplete="new-password"
          value={values.password}
          error={errors.password}
          hint="At least 8 characters."
          disabled={submitting}
          onChange={(event) => updateField('password', event.target.value)}
        />
        <FormField
          id="confirmPassword"
          name="confirmPassword"
          type="password"
          label="Confirm password"
          placeholder="Repeat your password"
          autoComplete="new-password"
          value={values.confirmPassword}
          error={errors.confirmPassword}
          disabled={submitting}
          onChange={(event) => updateField('confirmPassword', event.target.value)}
        />
      </div>

      <div className="flex flex-col gap-5">
        <Button
          type="submit"
          variant="dark"
          size="lg"
          fullWidth
          loading={submitting}
          loadingLabel="Creating account…"
        >
          Create account
        </Button>
        <p className="m-0 text-center text-[15px] text-muted">
          Already have an account?{' '}
          <Link
            to="/login"
            className="font-medium text-ink underline-offset-4 hover:text-accent hover:underline"
          >
            Login
          </Link>
        </p>
      </div>
    </form>
  );
}
