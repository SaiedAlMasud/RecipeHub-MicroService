import { useEffect, useRef, useState, type FormEvent } from 'react';
import { useNavigate } from 'react-router-dom';
import { Button } from '../../../components/ui/Button';
import { FormField } from '../../../components/ui/FormField';
import type { FieldErrors } from '../../auth/schemas/authSchemas';
import { authApi } from '../../auth/api/authApi';
import { useAuth } from '../../auth/AuthContext';
import { mapPasswordError } from '../errorMapping';
import {
  validatePasswordChange,
  type PasswordValues,
} from '../schemas/profileSchemas';

const INITIAL_VALUES: PasswordValues = {
  currentPassword: '',
  newPassword: '',
  confirmPassword: '',
};

const FIELD_ORDER: Array<keyof PasswordValues> = [
  'currentPassword',
  'newPassword',
  'confirmPassword',
];

export function PasswordChangeForm() {
  const { clearSession } = useAuth();
  const navigate = useNavigate();
  const [values, setValues] = useState<PasswordValues>(INITIAL_VALUES);
  const [errors, setErrors] = useState<FieldErrors<keyof PasswordValues>>({});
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

  const focusFirstError = (fields: FieldErrors<keyof PasswordValues>) => {
    const first = FIELD_ORDER.find((field) => fields[field]);
    if (first) document.getElementById(first)?.focus();
  };

  const updateField = (field: keyof PasswordValues, value: string) => {
    setValues((current) => ({ ...current, [field]: value }));
  };

  const onSubmit = async (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    if (inFlight.current) return;

    const nextErrors = validatePasswordChange(values);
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
      await authApi.changePassword(values.currentPassword, values.newPassword);
      clearSession();
      navigate('/login', { replace: true });
    } catch (error) {
      const mapped = mapPasswordError(error);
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
    <form noValidate onSubmit={onSubmit} className="flex flex-col gap-5" aria-label="Change password">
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
      <FormField
        id="currentPassword"
        name="currentPassword"
        type="password"
        label="Current password"
        autoComplete="current-password"
        value={values.currentPassword}
        error={errors.currentPassword}
        disabled={submitting}
        onChange={(event) => updateField('currentPassword', event.target.value)}
      />
      <FormField
        id="newPassword"
        name="newPassword"
        type="password"
        label="New password"
        autoComplete="new-password"
        value={values.newPassword}
        error={errors.newPassword}
        hint="At least 8 characters."
        disabled={submitting}
        onChange={(event) => updateField('newPassword', event.target.value)}
      />
      <FormField
        id="confirmPassword"
        name="confirmPassword"
        type="password"
        label="Confirm new password"
        autoComplete="new-password"
        value={values.confirmPassword}
        error={errors.confirmPassword}
        disabled={submitting}
        onChange={(event) => updateField('confirmPassword', event.target.value)}
      />
      <div>
        <Button
          type="submit"
          variant="dark"
          size="md"
          loading={submitting}
          loadingLabel="Changing password…"
        >
          Change password
        </Button>
      </div>
    </form>
  );
}
