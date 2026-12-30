import { useEffect, useRef, useState, type FormEvent } from 'react';
import { Link, useNavigate, useSearchParams } from 'react-router-dom';
import { Button } from '../../../components/ui/Button';
import { FormField } from '../../../components/ui/FormField';
import { safeReturnPath } from '../../../lib/navigation';
import { useAuth } from '../AuthContext';
import { mapLoginError } from '../errorMapping';
import { validateLogin, type FieldErrors, type LoginValues } from '../schemas/authSchemas';

const INITIAL_VALUES: LoginValues = { email: '', password: '' };

const FIELD_ORDER: Array<keyof LoginValues> = ['email', 'password'];

export function LoginPage() {
  const { login } = useAuth();
  const navigate = useNavigate();
  const [searchParams] = useSearchParams();
  const [values, setValues] = useState<LoginValues>(INITIAL_VALUES);
  const [errors, setErrors] = useState<FieldErrors<keyof LoginValues>>({});
  const [formError, setFormError] = useState<string | undefined>();
  const [submitting, setSubmitting] = useState(false);
  const inFlight = useRef(false);
  const alertRef = useRef<HTMLDivElement>(null);

  useEffect(() => {
    if (formError) {
      alertRef.current?.focus();
    }
  }, [formError]);

  const focusFirstError = (fields: FieldErrors<keyof LoginValues>) => {
    const first = FIELD_ORDER.find((field) => fields[field]);
    if (first) {
      document.getElementById(first)?.focus();
    }
  };

  const onSubmit = async (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    if (inFlight.current) return;

    const nextErrors = validateLogin(values);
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
      await login({ email: values.email.trim(), password: values.password });
      navigate(safeReturnPath(searchParams.get('redirect')), { replace: true });
    } catch (error) {
      const mapped = mapLoginError<keyof LoginValues>(error);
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
      aria-label="Login"
    >
      <div className="flex flex-col gap-3">
        <h1 className="m-0 font-display text-[clamp(40px,4vw,56px)] leading-none font-medium tracking-[-0.035em] text-ink">
          Welcome back
        </h1>
        <p className="m-0 text-[17px] leading-[1.5] text-muted">
          Login to continue exploring delicious recipes.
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
          id="email"
          name="email"
          type="email"
          label="Email"
          placeholder="you@example.com"
          autoComplete="email"
          value={values.email}
          error={errors.email}
          disabled={submitting}
          onChange={(event) =>
            setValues((current) => ({ ...current, email: event.target.value }))
          }
        />
        <FormField
          id="password"
          name="password"
          type="password"
          label="Password"
          placeholder="Your password"
          autoComplete="current-password"
          value={values.password}
          error={errors.password}
          disabled={submitting}
          onChange={(event) =>
            setValues((current) => ({ ...current, password: event.target.value }))
          }
        />
      </div>

      <div className="flex flex-col gap-5">
        <Button
          type="submit"
          variant="dark"
          size="lg"
          fullWidth
          loading={submitting}
          loadingLabel="Logging in…"
        >
          Login
        </Button>
        <p className="m-0 text-center text-[15px] text-muted">
          Don’t have an account?{' '}
          <Link
            to="/register"
            className="font-medium text-ink underline-offset-4 hover:text-accent hover:underline"
          >
            Register
          </Link>
        </p>
      </div>
    </form>
  );
}
