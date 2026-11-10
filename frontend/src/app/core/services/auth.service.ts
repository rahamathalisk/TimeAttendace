import { Injectable, signal, computed } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Router } from '@angular/router';
import { Observable, tap } from 'rxjs';
import { AuthResponse, User } from '../models/models';

@Injectable({
  providedIn: 'root'
})
export class AuthService {
  private readonly baseUrl = 'http://localhost:8080/api/auth';
  private readonly USER_KEY = 'attendance_current_user';

  private currentUserSignal = signal<User | null>(this.loadUserFromStorage());
  public currentUser = computed(() => this.currentUserSignal());
  private tokenExpiryTimeout: any = null;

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
      window.addEventListener('storage', (event: StorageEvent) => {
        if (event.key === this.USER_KEY) {
          if (!event.newValue) {
            this.clearExpiryTimer();
            this.currentUserSignal.set(null);
            this.router.navigate(['/login']);
          } else {
            const updatedUser = this.loadUserFromStorage();
            this.currentUserSignal.set(updatedUser);
            if (updatedUser?.token) {
              this.scheduleAutoLogout(updatedUser.token);
            }
          }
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
    if (!this.getToken()) return;
    this.http.get<AuthResponse>(`${this.baseUrl}/me`).subscribe({
      next: (res) => {
        if (res && res.userId) {
          const current = this.currentUserSignal();
          const user: User = {
            userId: res.userId,
            empNo: res.empNo,
            name: res.name,
            role: res.role,
            roleName: res.roleName,
            token: res.accessToken || current?.token || ''
          };
          this.saveUser(user);
        }
      },
      error: (err) => {
        if (err.status === 401) {
          this.logout();
        }
      }
    });
  }

  logout(): void {
    this.clearExpiryTimer();
    localStorage.removeItem(this.USER_KEY);
    this.currentUserSignal.set(null);
    this.router.navigate(['/login']);
  }

  getToken(): string | null {
    return this.currentUserSignal()?.token || null;
  }

  isAuthenticated(): boolean {
    const token = this.getToken();
    if (!token) {
      return false;
    }
    if (this.isTokenExpired(token)) {
      this.clearExpiryTimer();
      localStorage.removeItem(this.USER_KEY);
      this.currentUserSignal.set(null);
      return false;
    }
    return true;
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

  forgotPassword(payload: { userId: string; emailOrMobile: string; newPassword: string }): Observable<any> {
    return this.http.post<any>(`${this.baseUrl}/forgot-password`, payload);
  }

  register(payload: { userId?: string; empNo: string; name: string; email?: string; mobile?: string; password: string; deptCode?: number; locCode?: number }): Observable<any> {
    return this.http.post<any>(`${this.baseUrl}/register`, payload);
  }

  validateEmpForRegistration(empNo: string): Observable<any> {
    return this.http.get<any>(`${this.baseUrl}/validate-emp/${encodeURIComponent(empNo.trim())}`);
  }

  changePassword(payload: { userId?: string; currentPassword: string; newPassword: string }): Observable<any> {
    return this.http.post<any>(`${this.baseUrl}/change-password`, payload);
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
      if (!user?.token || this.isTokenExpired(user.token)) {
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
      return false;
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
      return typeof payload.exp === 'number' ? payload.exp * 1000 : null;
    } catch {
      return null;
    }
  }

  private scheduleAutoLogout(token: string): void {
    this.clearExpiryTimer();
    const expMs = this.getTokenExpirationMs(token);
    if (expMs === null) return;
    const delay = expMs - Date.now();
    if (delay <= 0) {
      this.logout();
      return;
    }
    // Cap setTimeout to max 24.8 days safe 32-bit signed integer
    const safeDelay = Math.min(delay, 2147483647);
    this.tokenExpiryTimeout = setTimeout(() => {
      this.logout();
    }, safeDelay);
  }

  private clearExpiryTimer(): void {
    if (this.tokenExpiryTimeout) {
      clearTimeout(this.tokenExpiryTimeout);
      this.tokenExpiryTimeout = null;
    }
  }
}
