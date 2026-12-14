import { LanguageSwitchComponent, TranslatePipe } from '../../core/i18n';
import { Component, signal, HostListener, ElementRef } from '@angular/core';
import { CommonModule } from '@angular/common';
import { Router, RouterOutlet } from '@angular/router';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { AuthService } from '../../core/services/auth.service';
import { MainNavigationComponent } from './main-navigation/main-navigation.component';

@Component({
  selector: 'app-layout',
  standalone: true,
  imports: [LanguageSwitchComponent, TranslatePipe, CommonModule, RouterOutlet, MainNavigationComponent],
  templateUrl: './layout.component.html',
  styleUrls: ['./layout.component.scss']
})
export class LayoutComponent {
  userMenuOpen = signal<boolean>(false);
  readonly accountChanges = signal(false);

  constructor(
    public authService: AuthService,
    public router: Router,
    private elementRef: ElementRef
  ) {
    this.authService.getCapabilities().pipe(takeUntilDestroyed()).subscribe({
      next: options => this.accountChanges.set(options.accountChanges),
      error: () => this.accountChanges.set(false)
    });
    this.authService.getProfile().pipe(takeUntilDestroyed()).subscribe({
      error: () => { /* The account initials are available when the profile cannot be loaded. */ }
    });
  }

  navigateTo(path: string): void {
    this.router.navigateByUrl(path);
  }

  toggleUserMenu(): void {
    this.userMenuOpen.update(open => !open);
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
  }

  handleMenuLogout(): void {
    this.closeUserMenu();
    this.onLogout();
  }

  openProfile(path = '/profile'): void {
    this.closeUserMenu();
    this.navigateTo(path);
  }

  onLogout(): void {
    this.authService.logout();
  }
}
