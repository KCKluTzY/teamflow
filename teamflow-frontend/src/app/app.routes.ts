import { Routes } from '@angular/router';

import { authGuard } from './core/auth/auth.guard';
import { guestGuard } from './core/auth/guest.guard';

export const routes: Routes = [
  { path: '', pathMatch: 'full', redirectTo: 'dashboard' },
  {
    path: 'login',
    title: 'Connexion – TeamFlow',
    canActivate: [guestGuard],
    loadComponent: () => import('./features/auth/login/login').then((m) => m.Login),
  },
  {
    path: 'register',
    title: 'Inscription – TeamFlow',
    canActivate: [guestGuard],
    loadComponent: () => import('./features/auth/register/register').then((m) => m.Register),
  },
  {
    path: 'dashboard',
    title: 'Tableau de bord – TeamFlow',
    canActivate: [authGuard],
    loadComponent: () => import('./features/dashboard/dashboard/dashboard').then((m) => m.Dashboard),
  },
    {
    path: 'organizations',
    title: 'Organisations – TeamFlow',
    canActivate: [authGuard],
    loadComponent: () =>
      import('./features/organizations/organization-list/organization-list').then((m) => m.OrganizationList),
  },
    {
    path: 'organizations/:id/members',
    title: 'Membres – TeamFlow',
    canActivate: [authGuard],
    loadComponent: () =>
      import('./features/organizations/organization-members/organization-members').then((m) => m.OrganizationMembers),
  },
  // Toujours en dernier : "**" attrape tout ce qu'aucune route ci-dessus n'a reconnu
  {
    path: '**',
    title: 'Page introuvable – TeamFlow',
    loadComponent: () => import('./shared/not-found/not-found').then((m) => m.NotFound),
  },
];