import { useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { PageContainer } from '../../../components/layout/PageContainer';
import { Avatar } from '../../../components/ui/Avatar';
import { Button } from '../../../components/ui/Button';
import { ConfirmDialog } from '../../../components/ui/ConfirmDialog';
import { useAuth } from '../../auth/AuthContext';
import { PasswordChangeForm } from '../components/PasswordChangeForm';

type SessionAction = 'logout' | 'logout-all' | null;

export function ProfilePage() {
  const { user, logout, logoutAll } = useAuth();
  const navigate = useNavigate();
  const [dialog, setDialog] = useState<SessionAction>(null);
  const [working, setWorking] = useState(false);

  if (!user) return null;

  const confirmSessionAction = async () => {
    if (!dialog || working) return;
    const action = dialog === 'logout-all' ? logoutAll : logout;
    setWorking(true);
    // Navigate to a public route first so the auth guard does not race the
    // state clear and bounce the user to the login page.
    navigate('/', { replace: true });
    try {
      await action();
    } catch {
      // Local session state is already cleared by the auth provider.
    } finally {
      setWorking(false);
      setDialog(null);
    }
  };

  return (
    <PageContainer>
      <section className="py-12 md:py-16">
        <div className="flex flex-col gap-3">
          <p className="text-eyebrow m-0 text-accent">Account</p>
          <h1 className="m-0 font-display text-[clamp(40px,5vw,64px)] leading-none font-medium tracking-[-0.035em] text-ink">
            Profile
          </h1>
          <p className="m-0 max-w-2xl text-[17px] leading-relaxed text-muted">
            Manage your account details and password.
          </p>
        </div>

        <div className="mt-10 grid gap-8 lg:grid-cols-[minmax(0,1fr)_minmax(0,1.1fr)]">
          <article className="rounded-card border border-line bg-surface p-6 md:p-8">
            <div className="flex flex-col gap-5 sm:flex-row sm:items-center">
              <Avatar src={user.avatarUrl} name={user.displayName} size="lg" />
              <div className="min-w-0">
                <h2 className="m-0 font-display text-[clamp(26px,3vw,34px)] leading-tight font-medium tracking-[-0.03em] text-ink">
                  {user.displayName}
                </h2>
                <p className="mt-1 mb-0 text-[15px] text-muted">RecipeHub member</p>
              </div>
            </div>

            <dl className="mt-8 flex flex-col gap-5">
              <div>
                <dt className="text-eyebrow m-0 mb-1 text-muted">Name</dt>
                <dd className="m-0 text-[16px] text-ink">{user.displayName}</dd>
              </div>
              <div>
                <dt className="text-eyebrow m-0 mb-1 text-muted">Email</dt>
                <dd className="m-0 break-all text-[16px] text-ink">{user.email}</dd>
                <p className="mt-1 mb-0 text-[13px] text-muted">
                  Email is read-only and cannot be changed.
                </p>
              </div>
              <div>
                <dt className="text-eyebrow m-0 mb-1 text-muted">
                  Profile image URL
                </dt>
                <dd className="m-0 break-all text-[15px] text-ink">
                  {user.avatarUrl ?? 'No profile image set'}
                </dd>
              </div>
            </dl>

            <div className="mt-8 flex flex-wrap gap-3">
              <Link
                to="/dashboard/profile/edit"
                className="inline-flex min-h-11 items-center justify-center rounded-pill bg-ink px-5 text-[15px] font-medium text-page no-underline hover:bg-ink/90"
              >
                Edit profile
              </Link>
              <Link
                to="/dashboard"
                className="inline-flex min-h-11 items-center justify-center rounded-pill border border-line px-5 text-[15px] font-medium text-ink no-underline hover:border-ink"
              >
                Back to My kitchen
              </Link>
            </div>
          </article>

          <div className="flex flex-col gap-8">
            <section className="rounded-card border border-line bg-surface p-6 md:p-8">
              <h2 className="m-0 font-display text-[26px] leading-tight font-medium tracking-[-0.03em] text-ink">
                Change password
              </h2>
              <p className="mt-2 mb-6 text-[15px] leading-relaxed text-muted">
                Changing your password signs you out on all devices. You will
                need to log in again with your new password.
              </p>
              <PasswordChangeForm />
            </section>

            <section className="rounded-card border border-line bg-surface p-6 md:p-8">
              <h2 className="m-0 font-display text-[26px] leading-tight font-medium tracking-[-0.03em] text-ink">
                Sessions
              </h2>
              <p className="mt-2 mb-6 text-[15px] leading-relaxed text-muted">
                Log out of this browser, or everywhere if you used a shared
                device.
              </p>
              <div className="flex flex-wrap gap-3">
                <Button variant="outline" size="md" onClick={() => setDialog('logout')}>
                  Log out
                </Button>
                <Button variant="accent" size="md" onClick={() => setDialog('logout-all')}>
                  Log out everywhere
                </Button>
              </div>
            </section>
          </div>
        </div>
      </section>

      <ConfirmDialog
        open={dialog !== null}
        title={dialog === 'logout-all' ? 'Log out everywhere?' : 'Log out?'}
        description={
          dialog === 'logout-all'
            ? 'This revokes every active refresh session for your account. You will need to log in again on every device.'
            : 'You will be logged out of this browser.'
        }
        confirmLabel={dialog === 'logout-all' ? 'Log out everywhere' : 'Log out'}
        destructive={dialog === 'logout-all'}
        loading={working}
        onConfirm={() => void confirmSessionAction()}
        onCancel={() => setDialog(null)}
      />
    </PageContainer>
  );
}
