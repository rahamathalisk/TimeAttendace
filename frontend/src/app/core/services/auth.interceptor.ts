import { HttpInterceptorFn, HttpErrorResponse } from '@angular/common/http';
import { environment } from '../../../environments/environment';
import { inject } from '@angular/core';
import { catchError, throwError } from 'rxjs';
import { AuthService } from './auth.service';

export const authInterceptor: HttpInterceptorFn = (req, next) => {
  const authService = inject(AuthService);
  const isApiRequest = req.url.startsWith(`${environment.apiUrl}/api/`);
  const isPublicAuthUrl = req.url.endsWith('/api/auth/login');
  if (!isApiRequest || isPublicAuthUrl) return next(req);

  const token = authService.getToken();
  let authReq = req;
  if (token && !req.headers.has('Authorization')) {
    authReq = req.clone({
      setHeaders: {
        Authorization: `Bearer ${token}`
      }
    });
  }

  const requestToken = authReq.headers.get('Authorization')?.slice('Bearer '.length);
  return next(authReq).pipe(
    catchError((error: HttpErrorResponse) => {
      if (error.status === 401 && requestToken) {
        authService.expireSession(requestToken);
      }
      return throwError(() => error);
    })
  );
};
