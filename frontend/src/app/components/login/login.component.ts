import { ChangeDetectorRef, Component, OnInit } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { Router } from '@angular/router';
import { AuthService } from '../../core/services/auth.service';

@Component({
  selector: 'app-login',
  standalone: true,
  imports: [CommonModule, FormsModule],
  templateUrl: './login.component.html',
  styleUrls: ['./login.component.scss']
})
export class LoginComponent implements OnInit {
  activeView: 'login' | 'forgot' | 'register' | 'change' = 'login';
  isLoading = false;
  errorMessage = '';
  successMessage = '';

  // Login form
  userId = '';
  password = '';

  // Forgot password form
  forgotUserId = '';
  forgotVerification = '';
  forgotNewPassword = '';
  forgotConfirmPassword = '';

  // Change password form (legacy reset-password.xhtml)
  changeUserId = '';
  changeCurrentPassword = '';
  changeNewPassword = '';
  changeConfirmPassword = '';

  // Registration form (legacy create-user.xhtml)
  regEmpNo = '';
  regUserId = '';
  regName = '';
  regEmail = '';
  regMobile = '';
  regPassword = '';
  regConfirmPassword = '';

  constructor(
    private authService: AuthService,
    private router: Router,
    private changeDetector: ChangeDetectorRef
  ) { }

  ngOnInit(): void {
    if (this.authService.isAuthenticated()) {
      this.router.navigate([this.authService.isAdmin() ? '/dashboard' : '/leave']);
    }
  }

  switchView(view: 'login' | 'forgot' | 'register' | 'change'): void {
    this.activeView = view;
    this.errorMessage = '';
    this.successMessage = '';
    this.changeDetector.markForCheck();
  }

  onLogin(): void {
    if (!this.userId || !this.password) {
      this.errorMessage = 'Please enter User ID / Employee No and Password.';
      return;
    }

    this.isLoading = true;
    this.errorMessage = '';
    this.successMessage = '';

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
        this.errorMessage = err.error?.message || 'Invalid User ID or Password.';
        this.changeDetector.markForCheck();
      }
    });
  }

  onChangePassword(): void {
    if (!this.changeUserId || !this.changeCurrentPassword || !this.changeNewPassword) {
      this.errorMessage = 'Please enter User ID / Employee No, Current Password, and New Password.';
      return;
    }
    if (this.changeNewPassword.length < 6) {
      this.errorMessage = 'New password must be at least 6 characters.';
      return;
    }
    if (this.changeNewPassword !== this.changeConfirmPassword) {
      this.errorMessage = 'New password and confirmation do not match.';
      return;
    }

    this.isLoading = true;
    this.errorMessage = '';
    this.successMessage = '';

    this.authService.changePassword({
      userId: this.changeUserId.trim(),
      currentPassword: this.changeCurrentPassword.trim(),
      newPassword: this.changeNewPassword.trim()
    }).subscribe({
      next: (res) => {
        this.isLoading = false;
        this.successMessage = res.message || 'Password changed successfully! You can now sign in.';
        this.userId = this.changeUserId;
        this.password = '';
        this.changeUserId = '';
        this.changeCurrentPassword = '';
        this.changeNewPassword = '';
        this.changeConfirmPassword = '';
        this.changeDetector.markForCheck();
        setTimeout(() => {
          this.switchView('login');
        }, 1800);
      },
      error: (err) => {
        this.isLoading = false;
        this.errorMessage = err.error?.message || 'Unable to change password. Please verify your current password.';
        this.changeDetector.markForCheck();
      }
    });
  }

  onRegEmpNoBlur(): void {
    const empNo = this.regEmpNo.trim();
    if (!empNo) return;
    if (!this.regUserId) {
      this.regUserId = empNo;
    }
    this.authService.validateEmpForRegistration(empNo).subscribe({
      next: (res) => {
        if (this.activeView !== 'register' || this.regEmpNo.trim() !== empNo) return;
        if (res.alreadyRegistered) {
          this.errorMessage = `Employee #${empNo} is already registered. Please sign in or use Forgot Password.`;
        } else {
          this.errorMessage = '';
          if (res.found) {
            if (res.empName && !this.regName) this.regName = res.empName;
            if (res.email && !this.regEmail) this.regEmail = res.email;
            if (res.mobile && !this.regMobile) this.regMobile = res.mobile;
          }
        }
        this.changeDetector.markForCheck();
      },
      error: () => { }
    });
  }

  onForgotPassword(): void {
    if (!this.forgotUserId || !this.forgotVerification || !this.forgotNewPassword) {
      this.errorMessage = 'Please fill in all required fields.';
      return;
    }
    if (this.forgotNewPassword.length < 6) {
      this.errorMessage = 'New password must be at least 6 characters.';
      return;
    }
    if (this.forgotNewPassword !== this.forgotConfirmPassword) {
      this.errorMessage = 'Passwords do not match.';
      return;
    }

    this.isLoading = true;
    this.errorMessage = '';
    this.successMessage = '';

    this.authService.forgotPassword({
      userId: this.forgotUserId.trim(),
      emailOrMobile: this.forgotVerification.trim(),
      newPassword: this.forgotNewPassword.trim()
    }).subscribe({
      next: (res) => {
        this.isLoading = false;
        this.successMessage = res.message || 'Password has been reset successfully! You can now log in.';
        this.userId = this.forgotUserId;
        this.password = '';
        this.forgotUserId = '';
        this.forgotVerification = '';
        this.forgotNewPassword = '';
        this.forgotConfirmPassword = '';
        this.changeDetector.markForCheck();
        setTimeout(() => {
          this.switchView('login');
        }, 2000);
      },
      error: (err) => {
        this.isLoading = false;
        this.errorMessage = err.error?.message || 'Unable to reset password. Please check your details.';
        this.changeDetector.markForCheck();
      }
    });
  }

  onRegister(): void {
    if (!this.regEmpNo || !this.regName || !this.regPassword) {
      this.errorMessage = 'Please enter Employee No, Full Name, and Password.';
      return;
    }
    if (this.regPassword.length < 6) {
      this.errorMessage = 'Password must be at least 6 characters.';
      return;
    }
    if (this.regPassword !== this.regConfirmPassword) {
      this.errorMessage = 'Passwords do not match.';
      return;
    }

    this.isLoading = true;
    this.errorMessage = '';
    this.successMessage = '';

    this.authService.register({
      userId: this.regUserId ? this.regUserId.trim() : this.regEmpNo.trim(),
      empNo: this.regEmpNo.trim(),
      name: this.regName.trim(),
      email: this.regEmail ? this.regEmail.trim() : undefined,
      mobile: this.regMobile ? this.regMobile.trim() : undefined,
      password: this.regPassword.trim()
    }).subscribe({
      next: (res) => {
        this.isLoading = false;
        this.successMessage = res.message || 'Registration successful! You can now sign in.';
        this.userId = this.regUserId ? this.regUserId.trim() : this.regEmpNo.trim();
        this.password = '';
        this.regEmpNo = '';
        this.regUserId = '';
        this.regName = '';
        this.regEmail = '';
        this.regMobile = '';
        this.regPassword = '';
        this.regConfirmPassword = '';
        this.changeDetector.markForCheck();
        setTimeout(() => {
          this.switchView('login');
        }, 2000);
      },
      error: (err) => {
        this.isLoading = false;
        this.errorMessage = err.error?.message || 'Registration failed. Please check your details.';
        this.changeDetector.markForCheck();
      }
    });
  }

  quickLogin(userId: string): void {
    this.userId = userId;
    this.password = '123456';
    this.onLogin();
  }
}
