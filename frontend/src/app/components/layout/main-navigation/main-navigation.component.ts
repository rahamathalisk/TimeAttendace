import { Component, ElementRef, HostListener, inject, input, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { NavigationEnd, Router } from '@angular/router';
import { filter } from 'rxjs';
import { TranslatePipe } from '../../../core/i18n';
import { AuthService } from '../../../core/services/auth.service';

@Component({
  selector: 'app-main-navigation',
  standalone: true,
  imports: [TranslatePipe],
  templateUrl: './main-navigation.component.html',
  styleUrl: './main-navigation.component.scss'
})
export class MainNavigationComponent {
  readonly accountChanges = input(false);
  protected readonly authService = inject(AuthService);
  protected readonly mobileMenuOpen = signal(false);
  protected readonly openDropdown = signal<string | null>(null);
  private readonly element: HTMLElement = inject(ElementRef).nativeElement;
  private readonly router = inject(Router);
  private readonly currentUrl = signal(this.router.url);
  private openedOnHover = false;

  constructor() {
    this.router.events.pipe(
      filter(event => event instanceof NavigationEnd),
      takeUntilDestroyed()
    ).subscribe(event => {
      this.currentUrl.set(event.urlAfterRedirects);
      this.closeMenu();
    });
  }

  protected toggleMobileMenu(): void {
    if (this.mobileMenuOpen()) {
      this.closeMenu();
    } else {
      this.mobileMenuOpen.set(true);
    }
  }

  protected hoverDropdown(menu: string, event: PointerEvent): void {
    if (event.pointerType === 'mouse' && !this.mobileMenuOpen()) {
      this.openedOnHover = true;
      this.openDropdown.set(menu);
    }
  }

  protected leaveDropdown(event: PointerEvent): void {
    if (event.pointerType === 'mouse' && !this.mobileMenuOpen()) {
      this.closeDropdown();
    }
  }

  protected toggleDropdown(menu: string): void {
    if (this.openDropdown() === menu && !this.openedOnHover) {
      this.closeDropdown();
    } else {
      this.openedOnHover = false;
      this.openDropdown.set(menu);
    }
  }

  protected navigateTo(path: string, queryParams?: Record<string, string>): void {
    this.closeMenu();
    if (queryParams) {
      this.router.navigate([path], { queryParams });
    } else {
      this.router.navigateByUrl(path);
    }
  }

  protected isRouteActive(paths: string[]): boolean {
    const currentPath = this.currentUrl().split(/[?#]/)[0];
    return paths.some(path => currentPath === path || currentPath.startsWith(path + '/'));
  }

  @HostListener('document:click', ['$event'])
  protected onDocumentClick(event: MouseEvent): void {
    if (!this.element.contains(event.target as Node)) this.closeMenu();
  }

  @HostListener('keydown.escape')
  protected onEscape(): void {
    if (this.openDropdown()) {
      const trigger = this.element.querySelector<HTMLButtonElement>('.top-nav-link[aria-expanded="true"]');
      this.closeDropdown();
      trigger?.focus();
    } else if (this.mobileMenuOpen()) {
      this.closeMenu();
      this.element.querySelector<HTMLButtonElement>('.mobile-menu-toggle')?.focus();
    }
  }

  private closeMenu(): void {
    this.mobileMenuOpen.set(false);
    this.closeDropdown();
  }

  private closeDropdown(): void {
    this.openedOnHover = false;
    this.openDropdown.set(null);
  }
}
