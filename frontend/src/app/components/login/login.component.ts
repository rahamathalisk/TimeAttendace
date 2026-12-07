import { LanguageSwitchComponent, TranslatePipe } from '../../core/i18n';
import { ChangeDetectorRef, Component, OnInit } from '@angular/core';
import { CommonModule, Location } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { Router } from '@angular/router';
import { AuthService } from '../../core/services/auth.service';

@Component({
  selector: 'app-login',
  standalone: true,
  imports: [LanguageSwitchComponent, TranslatePipe, CommonModule, FormsModule],
  templateUrl: './login.component.html',
  styleUrls: ['./login.component.scss']
})
export class LoginComponent implements OnInit {
  isLoading = false;
  errorMessage = '';
  passwordChanged = false;
  userId = '';
  password = '';

  constructor(
    private authService: AuthService,
    private router: Router,
    private location: Location,
    private changeDetector: ChangeDetectorRef
  ) { }

  ngOnInit(): void {
    this.passwordChanged = this.router.currentNavigation()?.extras.state?.['passwordChanged'] === true
      || (this.location.getState() as { passwordChanged?: boolean } | null)?.passwordChanged === true;
    if (this.authService.isAuthenticated()) {
      this.router.navigate([this.authService.isAdmin() ? '/dashboard' : '/leave']);
    }
  }

  onLogin(): void {
    if (!this.userId || !this.password) {
      this.errorMessage = 'Please enter User ID / Employee No and Password.';
      return;
    }

    this.isLoading = true;
    this.errorMessage = '';
    this.passwordChanged = false;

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
}
