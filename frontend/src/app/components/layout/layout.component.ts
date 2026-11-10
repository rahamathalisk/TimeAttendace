import { Component, signal, HostListener, ElementRef } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { Router, RouterOutlet } from '@angular/router';
import { AuthService } from '../../core/services/auth.service';

@Component({
  selector: 'app-layout',
  standalone: true,
  imports: [CommonModule, FormsModule, RouterOutlet],
  templateUrl: './layout.component.html',
  styleUrls: ['./layout.component.scss']
})
export class LayoutComponent {
  mobileMenuOpen = signal<boolean>(false);
  openDropdown = signal<string | null>(null);
  userMenuOpen = signal<boolean>(false);

  todayDateFormatted = new Date().toLocaleDateString('en-GB', {
    weekday: 'short',
    day: '2-digit',
    month: '2-digit',
    year: 'numeric'
  }); // e.g. "Tue, 10/11/2026" — en-GB numeric is DD/MM/YYYY

  // Change Password Modal State
  showPasswordModal = signal<boolean>(false);
  pwdLoading = signal<boolean>(false);
  pwdError = signal<string>('');
  pwdSuccess = signal<string>('');
  currentPassword = '';
  newPassword = '';
  confirmNewPassword = '';

  constructor(
    public authService: AuthService,
    public router: Router,
    private elementRef: ElementRef
  ) {}

  toggleMobileMenu(): void {
    this.mobileMenuOpen.update(v => !v);
  }

  closeMobileMenu(): void {
    this.mobileMenuOpen.set(false);
    this.openDropdown.set(null);
  }

  setDropdown(menuName: string | null): void {
    this.openDropdown.set(menuName);
  }

  toggleDropdown(menuName: string, event?: MouseEvent): void {
    if (event) {
      event.stopPropagation();
    }
    this.openDropdown.update(cur => (cur === menuName ? null : menuName));
  }

  navigateTo(path: string, queryParams?: Record<string, any>): void {
    this.openDropdown.set(null);
    this.mobileMenuOpen.set(false);
    if (queryParams && Object.keys(queryParams).length > 0) {
      this.router.navigate([path], { queryParams });
    } else {
      this.router.navigateByUrl(path);
    }
  }

  isRouteActive(paths: string[]): boolean {
    const currentUrl = this.router.url.split('?')[0];
    return paths.some(p => currentUrl.startsWith(p));
  }

  toggleUserMenu(event?: MouseEvent): void {
    if (event) {
      event.stopPropagation();
    }
    this.userMenuOpen.update(v => !v);
  }

  closeUserMenu(): void {
    this.userMenuOpen.set(false);
  }

  @HostListener('document:click', ['$event'])
  onDocumentClick(event: MouseEvent): void {
    const userContainer = this.elementRef.nativeElement.querySelector('.user-dropdown-container');
    if (userContainer && !userContainer.contains(event.target as Node)) {
      this.closeUserMenu();
    }
    const navBar = this.elementRef.nativeElement.querySelector('.top-nav-menu');
    if (navBar && !navBar.contains(event.target as Node)) {
      this.openDropdown.set(null);
    }
  }

  handleMenuChangePassword(): void {
    this.closeUserMenu();
    this.openChangePasswordModal();
  }

  handleMenuLogout(): void {
    this.closeUserMenu();
    this.onLogout();
  }

  onLogout(): void {
    this.authService.logout();
  }

  openChangePasswordModal(): void {
    this.currentPassword = '';
    this.newPassword = '';
    this.confirmNewPassword = '';
    this.pwdError.set('');
    this.pwdSuccess.set('');
    this.pwdLoading.set(false);
    this.showPasswordModal.set(true);
  }

  closeChangePasswordModal(): void {
    this.showPasswordModal.set(false);
  }

  submitChangePassword(): void {
    if (!this.currentPassword || !this.newPassword) {
      this.pwdError.set('Please enter both your current and new password.');
      return;
    }
    if (this.newPassword.length < 6) {
      this.pwdError.set('New password must be at least 6 characters.');
      return;
    }
    if (this.newPassword !== this.confirmNewPassword) {
      this.pwdError.set('New password and confirmation do not match.');
      return;
    }

    this.pwdLoading.set(true);
    this.pwdError.set('');
    this.pwdSuccess.set('');

    this.authService.changePassword({
      currentPassword: this.currentPassword,
      newPassword: this.newPassword
    }).subscribe({
      next: (res) => {
        this.pwdLoading.set(false);
        this.pwdSuccess.set(res.message || 'Password changed successfully!');
        this.currentPassword = '';
        this.newPassword = '';
        this.confirmNewPassword = '';
        setTimeout(() => {
          this.closeChangePasswordModal();
        }, 1800);
      },
      error: (err) => {
        this.pwdLoading.set(false);
        this.pwdError.set(err.error?.message || 'Failed to update password.');
      }
    });
  }
}
