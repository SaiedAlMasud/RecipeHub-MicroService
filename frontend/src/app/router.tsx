import { createBrowserRouter } from 'react-router-dom';
import { AuthLayout } from '../components/layout/AuthLayout';
import { MainLayout } from '../components/layout/MainLayout';
import { LoginPage } from '../features/auth/pages/LoginPage';
import { RegisterPage } from '../features/auth/pages/RegisterPage';
import { GuestOnly, RequireAuth } from '../features/auth/guards';
import { EditProfilePage } from '../features/profile/pages/EditProfilePage';
import { ProfilePage } from '../features/profile/pages/ProfilePage';
import { MyKitchenPage } from '../features/dashboard/pages/MyKitchenPage';
import { SavedRecipesPage } from '../features/dashboard/pages/SavedRecipesPage';
import { BrowsePage } from '../features/recipes/pages/BrowsePage';
import { HomePage } from '../features/recipes/pages/HomePage';
import { RecipeDetailPage } from '../features/recipes/pages/RecipeDetailPage';
import { RecipeFormPage } from '../features/recipes/pages/RecipeFormPage';
import { NotFoundPage } from './pages/NotFoundPage';

export const routes = [
  {
    path: '/',
    element: <MainLayout />,
    children: [
      { index: true, element: <HomePage /> },
      { path: 'recipes', element: <BrowsePage /> },
      {
        path: 'recipes/new',
        element: (
          <RequireAuth>
            <RecipeFormPage />
          </RequireAuth>
        ),
      },
      {
        path: 'recipes/:id/edit',
        element: (
          <RequireAuth>
            <RecipeFormPage />
          </RequireAuth>
        ),
      },
      { path: 'recipes/:id', element: <RecipeDetailPage /> },
      { path: 'dashboard', element: <RequireAuth><MyKitchenPage /></RequireAuth> },
      {
        path: 'dashboard/saved',
        element: (
          <RequireAuth>
            <SavedRecipesPage />
          </RequireAuth>
        ),
      },
      {
        path: 'dashboard/profile',
        element: (
          <RequireAuth>
            <ProfilePage />
          </RequireAuth>
        ),
      },
      {
        path: 'dashboard/profile/edit',
        element: (
          <RequireAuth>
            <EditProfilePage />
          </RequireAuth>
        ),
      },
      { path: '*', element: <NotFoundPage /> },
    ],
  },
  {
    element: <GuestOnly><AuthLayout /></GuestOnly>,
    children: [
      { path: '/login', element: <LoginPage /> },
      { path: '/register', element: <RegisterPage /> },
    ],
  },
];

export const router = createBrowserRouter(routes);
