import { Injectable, signal, computed, inject } from '@angular/core';
import { environment } from '../../../environments/environment';
import { HttpClient } from '@angular/common/http';
import { Router } from '@angular/router';
import { finalize, Observable, tap } from 'rxjs';
import { SuccessToastService } from './success-toast.service';
import { AuthResponse, User, UserProfile } from '../models/models';

@Injectable({
  providedIn: 'root'
})
export class AuthService {
  private readonly successToast = inject(SuccessToastService);
  private readonly baseUrl = `${environment.apiUrl}/api/auth`;
  private readonly USER_KEY = 'attendance_current_user';

  private currentUserSignal = signal<User | null>(this.loadUserFromStorage());
  public currentUser = computed(() => this.currentUserSignal());
  private profilePhotoSignal = signal<{ sessionId: string; photo: string | null } | null>(null);
  readonly profilePhoto = computed(() => {
    const profile = this.profilePhotoSignal();
    const sessionId = this.currentUserSignal()?.sessionId;
    return profile && profile.sessionId === sessionId ? profile.photo : null;
  });
  private profileVersion = 0;
  private tokenExpiryTimeout: ReturnType<typeof setTimeout> | null = null;
  private refreshingToken: string | null = null;

  constructor(
    private http: HttpClient,
    private router: Router
  ) {
    const initialUser = this.currentUserSignal();
    if (initialUser?.sessionId) {
      this.scheduleAutoLogout(initialUser.sessionId);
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
        this.scheduleAutoLogout(updated.sessionId);
        if (previous && previous.userId !== updated.userId) {
          window.location.replace(new URL(this.isAdmin() ? 'dashboard' : 'leave', document.baseURI).href);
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

  getCapabilities(): Observable<{ accountChanges: boolean; employeeMasterChanges: boolean; employeeDeletionDeactivates?: boolean }> {
    return this.http.get<{ accountChanges: boolean; employeeMasterChanges: boolean; employeeDeletionDeactivates?: boolean }>(this.baseUrl + '/capabilities');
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
          sessionId: res.sessionId,
          expiresAt: res.expiresAtMs,
          idleExpiresAt: res.idleExpiresAtMs
        };
        this.saveUser(user);
      })
    );
  }

  refreshSession(): void {
    const token = this.getSessionId();
    if (!token || this.refreshingToken === token || !this.isAuthenticated()) return;
    const profileVersion = this.profileVersion;
    this.refreshingToken = token;
    this.http.get<Omit<AuthResponse, 'accessToken' | 'sessionId' | 'expiresAtMs'>>(`${this.baseUrl}/me`).pipe(
      finalize(() => {
        if (this.refreshingToken === token) this.refreshingToken = null;
      })
    ).subscribe({
      next: res => {
        const current = this.currentUserSignal();
        if (current?.sessionId !== token || current.userId !== res.userId) return;
        const { userId, empNo, role, roleName } = res;
        const name = this.profileVersion === profileVersion ? res.name : current.name;
        const updated = { ...current, userId, empNo, name, role, roleName };
        if (current.empNo !== empNo || current.name !== name || current.role !== role || current.roleName !== roleName) {
          this.saveUser(updated);
          if (current.role !== role) this.navigateToLanding();
        }
      },
      error: () => { /* The interceptor handles expired sessions. Keep the session on transient failures. */ }
    });
  }

  getProfile(): Observable<UserProfile> {
    const token = this.getSessionId();
    const version = this.profileVersion;
    return this.http.get<UserProfile>(`${this.baseUrl}/profile`).pipe(
      tap(profile => {
        if (token && token === this.getSessionId() && version === this.profileVersion) {
          this.profilePhotoSignal.set({ sessionId: token, photo: profile.photo });
        }
      })
    );
  }

  updateProfile(details: { name: string; email: string; mobile: string; removePhoto: boolean },
                photo: File | null): Observable<UserProfile> {
    const token = this.getSessionId();
    const formData = new FormData();
    formData.append('details', new Blob([JSON.stringify(details)], { type: 'application/json' }));
    if (photo) formData.append('photo', photo);
    return this.http.put<UserProfile>(`${this.baseUrl}/profile`, formData).pipe(
      tap(profile => {
        const current = this.currentUserSignal();
        if (!token || current?.sessionId !== token) return;
        this.profileVersion++;
        this.profilePhotoSignal.set({ sessionId: token, photo: profile.photo });
        if (current.name !== profile.name) this.saveUser({ ...current, name: profile.name });
      })
    );
  }

  changeOwnPassword(currentPassword: string, newPassword: string): Observable<void> {
    const token = this.getSessionId();
    return this.http.put<void>(`${this.baseUrl}/profile/password`, { currentPassword, newPassword }).pipe(
      tap(() => {
        if (!token || this.getSessionId() !== token) return;
        this.clearSession();
        this.successToast.show('Password changed. Sign in with your new password.');
        void this.router.navigate(['/login'], { replaceUrl: true });
      })
    );
  }

  requestPasswordOtp(userId: string, change: boolean, language: string): Observable<{ challengeId: string }> {
    return this.http.post<{ challengeId: string }>(`${this.baseUrl}/password-otp/request`, { userId, change, language });
  }

  completePasswordOtp(challengeId: string, code: string, currentPassword: string | null,
                      newPassword: string): Observable<void> {
    return this.http.post<void>(`${this.baseUrl}/password-otp/complete`, {
      challengeId, code, currentPassword, newPassword
    });
  }

  logout(): void {
    if (this.getSessionId()) {
      this.http.post<void>(`${this.baseUrl}/logout`, {})
        .subscribe({ error: () => { /* Local sign-out also works when the server is unreachable. */ } });
    }
    this.clearSession();
    void this.router.navigate(['/login'], { replaceUrl: true });
  }

  updateIdleDeadline(sessionId: string, idleDeadline: number): void {
    const user = this.currentUserSignal();
    if (!user || user.sessionId !== sessionId || !Number.isSafeInteger(idleDeadline)) return;
    const deadline = Math.min(user.expiresAt, idleDeadline);
    if (deadline <= (user.idleExpiresAt ?? 0)) return;
    this.saveUser({ ...user, idleExpiresAt: deadline });
  }

  expireSession(token: string): void {
    if (this.getSessionId() !== token) return;
    this.clearSession();
    void this.router.navigate(['/login'], { replaceUrl: true });
  }

  private navigateToLanding(): void {
    void this.router.navigate([this.isAdmin() ? '/dashboard' : '/leave'], { replaceUrl: true });
  }

  getSessionId(): string | null {
    return this.currentUserSignal()?.sessionId || null;
  }

  isAuthenticated(): boolean {
    const sessionId = this.getSessionId();
    if (!sessionId) return false;
    if (!this.isSessionExpired(this.currentUserSignal())) return true;
    this.clearSession();
    return false;
  }

  private clearSession(): void {
    const token = this.getSessionId();
    this.clearExpiryTimer();
    // A different tab may have signed in since this tab sent its last request.
    if (!token || this.loadUserFromStorage()?.sessionId === token) localStorage.removeItem(this.USER_KEY);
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
    if (user.sessionId) {
      this.scheduleAutoLogout(user.sessionId);
    }
  }

  private loadUserFromStorage(): User | null {
    try {
      const data = localStorage.getItem(this.USER_KEY);
      if (!data) return null;
      const user: User = JSON.parse(data);
      if (typeof user?.sessionId !== 'string' || this.isSessionExpired(user)) {
        localStorage.removeItem(this.USER_KEY);
        return null;
      }
      return user;
    } catch {
      localStorage.removeItem(this.USER_KEY);
      return null;
    }
  }

  private isSessionExpired(user: User | null): boolean {
    return !user || typeof user.expiresAt !== 'number' || Date.now() >= this.sessionDeadline(user);
  }

  private sessionDeadline(user: User): number {
    return Math.min(user.expiresAt, user.idleExpiresAt ?? user.expiresAt);
  }

  private scheduleAutoLogout(sessionId: string): void {
    this.clearExpiryTimer();
    const user = this.currentUserSignal();
    const delay = user && user.sessionId === sessionId ? this.sessionDeadline(user) - Date.now() : 0;
    if (delay <= 0) {
      this.expireSession(sessionId);
      return;
    }
    this.tokenExpiryTimeout = setTimeout(() => {
      if (this.getSessionId() !== sessionId) return;
      if (this.isSessionExpired(this.currentUserSignal())) this.expireSession(sessionId);
      else this.scheduleAutoLogout(sessionId);
    }, Math.min(delay, 2147483647));
  }

  private clearExpiryTimer(): void {
    if (this.tokenExpiryTimeout) {
      clearTimeout(this.tokenExpiryTimeout);
      this.tokenExpiryTimeout = null;
    }
  }
}
