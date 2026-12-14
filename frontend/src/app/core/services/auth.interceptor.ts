import { HttpInterceptorFn, HttpErrorResponse, HttpResponse } from '@angular/common/http';
import { inject } from '@angular/core';
import { catchError, tap, throwError } from 'rxjs';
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
  const updateIdleDeadline = (response: HttpResponse<unknown> | HttpErrorResponse) => {
    const [responseSession, deadline] = response.headers.get('X-Session-Idle-Expiry')?.split(':') ?? [];
    if (sessionId && responseSession === sessionId) authService.updateIdleDeadline(sessionId, Number(deadline));
  };
  return next(apiReq).pipe(
    tap(event => {
      if (event instanceof HttpResponse) updateIdleDeadline(event);
    }),
    catchError((error: HttpErrorResponse) => {
      if (error.status === 401 && sessionId) {
        authService.expireSession(sessionId);
      } else {
        updateIdleDeadline(error);
      }
      return throwError(() => error);
    })
  );
};
