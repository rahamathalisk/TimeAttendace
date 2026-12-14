import { DialogService } from '../../core/services/dialog.service';
import { createErrorToast } from '../../core/services/error-toast.service';
import { TranslatePipe } from '../../core/i18n';
import { Component, DestroyRef, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormBuilder, ReactiveFormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { finalize } from 'rxjs';
import { AuthService } from '../../core/services/auth.service';

@Component({
  selector: 'app-change-password',
  imports: [TranslatePipe, ReactiveFormsModule, RouterLink],
  templateUrl: './change-password.component.html',
  styles: [`
    .password-page { max-width: 34rem; margin-inline: auto; }
    .page-header { margin-bottom: 0.85rem; }
    .password-form { display: grid; gap: 0.95rem; padding: 1.2rem; }
    .password-form p { margin: 0; color: #485d73; font-size: 0.86rem; }
    .password-actions { display: flex; flex-wrap: wrap; justify-content: flex-end; gap: 0.5rem; }
    .password-actions button:disabled { opacity: 0.65; cursor: default; }
  `]
})
export class ChangePasswordComponent {
  private readonly auth = inject(AuthService);
  private readonly destroyRef = inject(DestroyRef);
  readonly form = inject(FormBuilder).nonNullable.group({
    currentPassword: '',
    newPassword: '',
    confirmation: ''
  });
  readonly saving = signal(false);
  private readonly error = createErrorToast();
  private readonly dialog = inject(DialogService);

  async save(): Promise<void> {
    if (this.saving()) return;
    const { currentPassword, newPassword, confirmation } = this.form.getRawValue();
    if (!currentPassword.trim()) {
      this.error.show('Enter your current password.');
      return;
    }
    if (!/^(?=.*[A-Za-z])(?=.*\d).{8,}$/.test(newPassword.trim())) {
      this.error.show('Password must be at least 8 characters and include a letter and a number.');
      return;
    }
    if (newPassword !== confirmation) {
      this.error.show('The new passwords do not match.');
      return;
    }
    if (currentPassword.trim() === newPassword.trim()) {
      this.error.show('Choose a different new password.');
      return;
    }
    if (!await this.dialog.confirmChange('update', 'Change your password and sign out?')) return;
    this.error.clear();
    this.saving.set(true);
    this.auth.changeOwnPassword(currentPassword, newPassword).pipe(
      takeUntilDestroyed(this.destroyRef),
      finalize(() => this.saving.set(false))
    ).subscribe({
      error: response => this.error.show(response.error?.message || 'Could not change your password. Please try again.')
    });
  }
}
