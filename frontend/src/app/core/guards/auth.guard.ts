import { catchError, map, of } from 'rxjs';
import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';
import { AuthService } from '../services/auth.service';

export const authGuard: CanActivateFn = () => {
  const authService = inject(AuthService);
  const router = inject(Router);

  if (authService.isAuthenticated()) {
    return true;
  }

  return router.createUrlTree(['/login']);
};

export const adminGuard: CanActivateFn = () => {
  const authService = inject(AuthService);
  const router = inject(Router);

  if (!authService.isAuthenticated()) {
    return router.createUrlTree(['/login']);
  }

  if (authService.isFullAdmin()) {
    return true;
  }

  return router.createUrlTree([authService.isManager() ? '/dashboard' : '/leave']);
};

export const adminOrManagerGuard: CanActivateFn = () => {
  const authService = inject(AuthService);
  const router = inject(Router);

  if (!authService.isAuthenticated()) {
    return router.createUrlTree(['/login']);
  }

  if (authService.isAdmin() || authService.isManager()) {
    return true;
  }

  return router.createUrlTree(['/leave']);
};

// Shared installations leave account and legacy punch changes to the existing system.
export const legacyWriteGuard: CanActivateFn = () => {
  const auth = inject(AuthService);
  const redirect = inject(Router).createUrlTree([auth.isAdmin() ? '/dashboard' : '/leave']);
  return auth.getCapabilities().pipe(
    map(options => options.accountChanges ? true : redirect),
    catchError(() => of(redirect))
  );
};
