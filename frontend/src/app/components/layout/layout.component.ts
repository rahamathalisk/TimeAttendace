import { Component, signal, HostListener, ElementRef } from '@angular/core';
import { CommonModule } from '@angular/common';
import { Router, RouterOutlet } from '@angular/router';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { AuthService } from '../../core/services/auth.service';

@Component({
  selector: 'app-layout',
  standalone: true,
  imports: [CommonModule, RouterOutlet],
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

  constructor(
    public authService: AuthService,
    public router: Router,
    private elementRef: ElementRef
  ) {
    this.authService.getProfile().pipe(takeUntilDestroyed()).subscribe({
      error: () => { /* The account initials are available when the profile cannot be loaded. */ }
    });
  }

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

  handleMenuLogout(): void {
    this.closeUserMenu();
    this.onLogout();
  }

  openProfile(): void {
    this.closeUserMenu();
    this.navigateTo('/profile');
  }

  onLogout(): void {
    this.authService.logout();
  }
}
