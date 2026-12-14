import { createErrorToast } from '../../core/services/error-toast.service';
import { LanguageService, LanguageSwitchComponent, TranslatePipe } from '../../core/i18n';
import { ChangeDetectorRef, Component, inject, OnInit, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { CommonModule } from '@angular/common';
import { DialogService } from '../../core/services/dialog.service';
import { SuccessToastService } from '../../core/services/success-toast.service';
import { FormsModule } from '@angular/forms';
import { Router } from '@angular/router';
import { AuthService } from '../../core/services/auth.service';
import { finalize, Subject, switchMap, timer } from 'rxjs';

@Component({
  selector: 'app-login',
  standalone: true,
  imports: [LanguageSwitchComponent, TranslatePipe, CommonModule, FormsModule],
  templateUrl: './login.component.html',
  styleUrls: ['./login.component.scss']
})
export class LoginComponent implements OnInit {
  private readonly language = inject(LanguageService);
  isLoading = false;
  private readonly dialog = inject(DialogService);
  private readonly errorToast = createErrorToast();
  private readonly successToast = inject(SuccessToastService);
  userId = '';
  password = '';
  passwordMode: 'forgot' | 'change' | null = null;
  challengeId = '';
  code = '';
  currentPassword = '';
  newPassword = '';
  confirmPassword = '';
  readonly accountChanges = signal(false);
  readonly canResend = signal(false);
  private readonly codeRequested = new Subject<void>();

  constructor(
    private authService: AuthService,
    private router: Router,
    private changeDetector: ChangeDetectorRef
  ) {
    this.authService.getCapabilities().pipe(takeUntilDestroyed()).subscribe({
      next: capabilities => this.accountChanges.set(capabilities.accountChanges),
      error: () => this.accountChanges.set(false)
    });
    this.codeRequested.pipe(switchMap(() => timer(60_000)), takeUntilDestroyed())
      .subscribe(() => this.canResend.set(true));
  }

  ngOnInit(): void {
    if (this.authService.isAuthenticated()) {
      this.router.navigate([this.authService.isAdmin() ? '/dashboard' : '/leave']);
    }
  }

  onLogin(): void {
    if (!this.userId || !this.password) {
      this.errorToast.show('Please enter User ID / Employee No and Password.');
      return;
    }

    this.isLoading = true;
    this.errorToast.clear();

    this.authService.login(this.userId, this.password).subscribe({
      next: (res) => {
        this.isLoading = false;
        if (res.role === 2 || res.role === 3 || res.roleName === 'ADMIN' || res.roleName === 'MANAGER') {
          this.router.navigate(['/dashboard']);
        } else {
          this.router.navigate(['/leave']);
        }
      },
      error: (err) => {
        this.isLoading = false;
        this.errorToast.show(err.error?.message || 'Invalid User ID or Password.');
        this.changeDetector.markForCheck();
      }
    });
  }

  openPasswordForm(mode: 'forgot' | 'change' | null): void {
    this.passwordMode = mode;
    this.challengeId = '';
    this.code = this.password = this.currentPassword = this.newPassword = this.confirmPassword = '';
    this.canResend.set(false);
    this.errorToast.clear();
  }

  requestCode(): void {
    if (this.isLoading || !this.passwordMode) return;
    if (!this.userId.trim()) {
      this.errorToast.show('Enter your User ID / Employee No.');
      return;
    }
    this.isLoading = true;
    this.errorToast.clear();
    this.authService.requestPasswordOtp(this.userId.trim(), this.passwordMode === 'change', this.language.language())
      .pipe(finalize(() => this.finishRequest()))
      .subscribe({
        next: result => {
          this.challengeId = result.challengeId;
          this.code = '';
          this.canResend.set(false);
          this.codeRequested.next();
        },
        error: err => this.errorToast.show(err.error?.message || 'Email verification is unavailable. Contact your administrator.')
      });
  }

  async verifyAndSave(): Promise<void> {
    if (this.isLoading || !this.challengeId) return;
    if (!/^[0-9]{6}$/.test(this.code)) {
      this.errorToast.show('Enter the six-digit verification code.');
      return;
    }
    if (this.passwordMode === 'change' && !this.currentPassword.trim()) {
      this.errorToast.show('Enter your current password.');
      return;
    }
    if (!/^(?=.*\p{L})(?=.*\p{Nd}).{8,}$/u.test(this.newPassword.trim())) {
      this.errorToast.show('Password must be at least 8 characters and include a letter and a number.');
      return;
    }
    if (this.newPassword !== this.confirmPassword) {
      this.errorToast.show('The new passwords do not match.');
      return;
    }
    if (!await this.dialog.confirmChange('update', 'Save your new password?')) return;
    this.isLoading = true;
    this.errorToast.clear();
    this.authService.completePasswordOtp(this.challengeId, this.code,
      this.passwordMode === 'change' ? this.currentPassword : null, this.newPassword)
      .pipe(finalize(() => this.finishRequest()))
      .subscribe({
        next: () => {
          this.openPasswordForm(null);
          this.successToast.show('Password changed. Sign in with your new password.');
        },
        error: err => this.errorToast.show(err.error?.message || 'Could not change your password. Please try again.')
      });
  }

  private finishRequest(): void {
    this.isLoading = false;
    this.changeDetector.markForCheck();
  }
}
