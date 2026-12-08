import { Injectable, signal, computed } from '@angular/core';
import { environment } from '../../../environments/environment';
import { HttpClient } from '@angular/common/http';
import { Router } from '@angular/router';
import { finalize, Observable, tap } from 'rxjs';
import { AuthResponse, User, UserProfile } from '../models/models';

@Injectable({
  providedIn: 'root'
})
export class AuthService {
  private readonly baseUrl = `${environment.apiUrl}/api/auth`;
  private readonly USER_KEY = 'attendance_current_user';

  private currentUserSignal = signal<User | null>(this.loadUserFromStorage());
  public currentUser = computed(() => this.currentUserSignal());
  private profilePhotoSignal = signal<{ token: string; photo: string | null } | null>(null);
  readonly profilePhoto = computed(() => {
    const profile = this.profilePhotoSignal();
    const token = this.currentUserSignal()?.token;
    return profile && profile.token === token ? profile.photo : null;
  });
  private profileVersion = 0;
  private tokenExpiryTimeout: ReturnType<typeof setTimeout> | null = null;
  private refreshingToken: string | null = null;

  constructor(
    private http: HttpClient,
    private router: Router
  ) {
    const initialUser = this.currentUserSignal();
    if (initialUser?.token) {
      this.scheduleAutoLogout(initialUser.token);
      setTimeout(() => this.refreshSession(), 0);
    }

    if (typeof window !== 'undefined') {
      window.addEventListener('storage', event => {
        if (event.storageArea !== localStorage || (event.key !== this.USER_KEY && event.key !== null)) return;
        const previous = this.currentUserSignal();
        const updated = this.loadUserFromStorage();
        this.clearExpiryTimer();
        this.currentUserSignal.set(updated);
        if (!updated) {
          void this.router.navigate(['/login'], { replaceUrl: true });
          return;
        }
        this.scheduleAutoLogout(updated.token);
        if (previous && previous.userId !== updated.userId) {
          window.location.replace(this.isAdmin() ? '/dashboard' : '/leave');
        } else if (!previous || previous.role !== updated.role) {
          this.navigateToLanding();
        }
      });
      window.addEventListener('focus', () => {
        if (this.isAuthenticated()) this.refreshSession();
        else if (this.currentUserSignal() === null && !this.router.url.startsWith('/login')) {
          void this.router.navigate(['/login'], { replaceUrl: true });
        }
      });
    }
  }

  login(userId: string, password: string): Observable<AuthResponse> {
    return this.http.post<AuthResponse>(`${this.baseUrl}/login`, { userId, password }).pipe(
      tap(res => {
        const user: User = {
          userId: res.userId,
          empNo: res.empNo,
          name: res.name,
          role: res.role,
          roleName: res.roleName,
          token: res.accessToken
        };
        this.saveUser(user);
      })
    );
  }

  refreshSession(): void {
    const token = this.getToken();
    if (!token || this.refreshingToken === token || !this.isAuthenticated()) return;
    const profileVersion = this.profileVersion;
    this.refreshingToken = token;
    this.http.get<Omit<AuthResponse, 'accessToken'>>(`${this.baseUrl}/me`).pipe(
      finalize(() => {
        if (this.refreshingToken === token) this.refreshingToken = null;
      })
    ).subscribe({
      next: res => {
        const current = this.currentUserSignal();
        if (current?.token !== token || current.userId !== res.userId) return;
        const { userId, empNo, role, roleName } = res;
        const name = this.profileVersion === profileVersion ? res.name : current.name;
        const updated = { userId, empNo, name, role, roleName, token };
        if (current.empNo !== empNo || current.name !== name || current.role !== role || current.roleName !== roleName) {
          this.saveUser(updated);
          if (current.role !== role) this.navigateToLanding();
        }
      },
      error: () => { /* The interceptor handles expired sessions. Keep the session on transient failures. */ }
    });
  }

  getProfile(): Observable<UserProfile> {
    const token = this.getToken();
    const version = this.profileVersion;
    return this.http.get<UserProfile>(`${this.baseUrl}/profile`).pipe(
      tap(profile => {
        if (token && token === this.getToken() && version === this.profileVersion) {
          this.profilePhotoSignal.set({ token, photo: profile.photo });
        }
      })
    );
  }

  updateProfile(details: { name: string; email: string; mobile: string; removePhoto: boolean },
                photo: File | null): Observable<UserProfile> {
    const token = this.getToken();
    const formData = new FormData();
    formData.append('details', new Blob([JSON.stringify(details)], { type: 'application/json' }));
    if (photo) formData.append('photo', photo);
    return this.http.put<UserProfile>(`${this.baseUrl}/profile`, formData).pipe(
      tap(profile => {
        const current = this.currentUserSignal();
        if (!token || current?.token !== token) return;
        this.profileVersion++;
        this.profilePhotoSignal.set({ token, photo: profile.photo });
        if (current.name !== profile.name) this.saveUser({ ...current, name: profile.name });
      })
    );
  }

  changeOwnPassword(currentPassword: string, newPassword: string): Observable<void> {
    const token = this.getToken();
    return this.http.put<void>(`${this.baseUrl}/profile/password`, { currentPassword, newPassword }).pipe(
      tap(() => {
        if (!token || this.getToken() !== token) return;
        this.clearSession();
        void this.router.navigate(['/login'], { replaceUrl: true, state: { passwordChanged: true } });
      })
    );
  }

  logout(): void {
    const token = this.getToken();
    if (token) {
      this.http.post<void>(`${this.baseUrl}/logout`, {}, {
        headers: { Authorization: `Bearer ${token}` }
      }).subscribe({ error: () => { /* Local sign-out also works when the server is unreachable. */ } });
    }
    this.clearSession();
    void this.router.navigate(['/login'], { replaceUrl: true });
  }

  expireSession(token: string): void {
    if (this.getToken() !== token) return;
    this.clearSession();
    void this.router.navigate(['/login'], { replaceUrl: true });
  }

  private navigateToLanding(): void {
    void this.router.navigate([this.isAdmin() ? '/dashboard' : '/leave'], { replaceUrl: true });
  }

  getToken(): string | null {
    return this.currentUserSignal()?.token || null;
  }

  isAuthenticated(): boolean {
    const token = this.getToken();
    if (!token) return false;
    if (!this.isTokenExpired(token)) return true;
    this.clearSession();
    return false;
  }

  private clearSession(): void {
    const token = this.getToken();
    this.clearExpiryTimer();
    // A different tab may have signed in since this tab sent its last request.
    if (!token || this.loadUserFromStorage()?.token === token) localStorage.removeItem(this.USER_KEY);
    this.currentUserSignal.set(null);
    this.profilePhotoSignal.set(null);
  }

  isAdmin(): boolean {
    const role = Number(this.currentUserSignal()?.role);
    const roleName = (this.currentUserSignal()?.roleName || '').toUpperCase();
    return role === 2 || role === 3 || roleName === 'ADMIN' || roleName === 'MANAGER';
  }

  isFullAdmin(): boolean {
    const role = Number(this.currentUserSignal()?.role);
    const roleName = (this.currentUserSignal()?.roleName || '').toUpperCase();
    return role === 2 || roleName === 'ADMIN';
  }

  isManager(): boolean {
    const role = Number(this.currentUserSignal()?.role);
    const roleName = (this.currentUserSignal()?.roleName || '').toUpperCase();
    return role === 3 || roleName === 'MANAGER';
  }

  isEmployee(): boolean {
    return !this.isAdmin();
  }

  register(payload: { userId?: string; empNo: string; name: string; email?: string; mobile?: string; password: string; deptCode?: number; locCode?: number }): Observable<any> {
    return this.http.post<any>(`${this.baseUrl}/register`, payload);
  }

  validateEmpForRegistration(empNo: string): Observable<any> {
    return this.http.get<any>(`${this.baseUrl}/validate-emp/${encodeURIComponent(empNo.trim())}`);
  }

  resetPassword(userId: string, newPassword: string): Observable<{ message: string }> {
    return this.http.put<{ message: string }>(`${this.baseUrl}/users/${encodeURIComponent(userId)}/password`, { newPassword });
  }

  private saveUser(user: User): void {
    localStorage.setItem(this.USER_KEY, JSON.stringify(user));
    this.currentUserSignal.set(user);
    if (user.token) {
      this.scheduleAutoLogout(user.token);
    }
  }

  private loadUserFromStorage(): User | null {
    try {
      const data = localStorage.getItem(this.USER_KEY);
      if (!data) return null;
      const user: User = JSON.parse(data);
      if (typeof user?.token !== 'string' || this.isTokenExpired(user.token)) {
        localStorage.removeItem(this.USER_KEY);
        return null;
      }
      return user;
    } catch {
      localStorage.removeItem(this.USER_KEY);
      return null;
    }
  }

  public isTokenExpired(token: string): boolean {
    const expMs = this.getTokenExpirationMs(token);
    if (expMs === null) {
      return true;
    }
    return Date.now() >= expMs;
  }

  private getTokenExpirationMs(token: string): number | null {
    try {
      const parts = token.split('.');
      if (parts.length !== 3) return null;
      const base64 = parts[1].replace(/-/g, '+').replace(/_/g, '/');
      const jsonPayload = decodeURIComponent(
        atob(base64)
          .split('')
          .map(c => '%' + ('00' + c.charCodeAt(0).toString(16)).slice(-2))
          .join('')
      );
      const payload = JSON.parse(jsonPayload);
      return typeof payload.exp === 'number' && Number.isFinite(payload.exp * 1000) ? payload.exp * 1000 : null;
    } catch {
      return null;
    }
  }

  private scheduleAutoLogout(token: string): void {
    this.clearExpiryTimer();
    const expMs = this.getTokenExpirationMs(token);
    const delay = expMs === null ? 0 : expMs - Date.now();
    if (delay <= 0) {
      this.expireSession(token);
      return;
    }
    this.tokenExpiryTimeout = setTimeout(() => {
      if (this.getToken() !== token) return;
      if (this.isTokenExpired(token)) this.expireSession(token);
      else this.scheduleAutoLogout(token);
    }, Math.min(delay, 2147483647));
  }

  private clearExpiryTimer(): void {
    if (this.tokenExpiryTimeout) {
      clearTimeout(this.tokenExpiryTimeout);
      this.tokenExpiryTimeout = null;
    }
  }
}
