import { HttpInterceptorFn, HttpErrorResponse } from '@angular/common/http';
import { inject } from '@angular/core';
import { catchError, throwError } from 'rxjs';
import { environment } from '../../../environments/environment';
import { AuthService } from './auth.service';

export const authInterceptor: HttpInterceptorFn = (req, next) => {
  const authService = inject(AuthService);
  const isApiRequest = req.url.startsWith(`${environment.apiUrl}/api/`);
  if (!isApiRequest) return next(req);

  // The session token lives in an HttpOnly cookie. The custom header lets the server reject cross-site form posts.
  const apiReq = req.clone({
    withCredentials: true,
    setHeaders: { 'X-Requested-With': 'XMLHttpRequest' }
  });
  if (req.url.endsWith('/api/auth/login')) return next(apiReq);

  const sessionId = authService.getSessionId();
  return next(apiReq).pipe(
    catchError((error: HttpErrorResponse) => {
      if (error.status === 401 && sessionId) {
        authService.expireSession(sessionId);
      }
      return throwError(() => error);
    })
  );
};
