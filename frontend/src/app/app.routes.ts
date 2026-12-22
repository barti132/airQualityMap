import { Routes } from '@angular/router';

export const routes: Routes = [
  {
    path: '',
    loadComponent: () => import('./map/map-page').then((m) => m.MapPage),
  },
  { path: '**', redirectTo: '' },
];
