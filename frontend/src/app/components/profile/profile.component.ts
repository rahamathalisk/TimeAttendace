import { SuccessToastService } from '../../core/services/success-toast.service';
import { DialogService } from '../../core/services/dialog.service';
import { createErrorToast } from '../../core/services/error-toast.service';
import { TranslatePipe } from '../../core/i18n';
import { Component, DestroyRef, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { finalize } from 'rxjs';
import { UserProfile } from '../../core/models/models';
import { AuthService } from '../../core/services/auth.service';

@Component({
  selector: 'app-profile',
  imports: [TranslatePipe, ReactiveFormsModule, RouterLink],
  templateUrl: './profile.component.html',
  styleUrl: './profile.component.scss'
})
export class ProfileComponent {
  readonly auth = inject(AuthService);
  private readonly destroyRef = inject(DestroyRef);
  readonly form = inject(FormBuilder).nonNullable.group({
    name: ['', [Validators.required, Validators.maxLength(100), Validators.pattern(/\S/)]],
    email: ['', [Validators.email, Validators.maxLength(60)]],
    mobile: ['', Validators.pattern(/^(?:0|[1-9][0-9]{0,9})?$/)]
  });
  readonly profile = signal<UserProfile | null>(null);
  readonly loading = signal(false);
  readonly saving = signal(false);
  private readonly error = createErrorToast();
  private readonly dialog = inject(DialogService);
  private readonly successToast = inject(SuccessToastService);
  readonly removePhoto = signal(false);
  private readonly pendingPhoto = signal<{ file: File; preview: string } | null>(null);
  readonly photo = computed(() => this.pendingPhoto()?.preview || (this.removePhoto() ? null : this.profile()?.photo));
  readonly photoChanged = computed(() => !!this.pendingPhoto() || this.removePhoto());

  constructor() {
    this.destroyRef.onDestroy(() => this.clearPendingPhoto());
    this.load();
  }

  load(): void {
    this.error.clear();
    this.loading.set(true);
    this.auth.getProfile().pipe(
      takeUntilDestroyed(this.destroyRef),
      finalize(() => this.loading.set(false))
    ).subscribe({
      next: profile => this.setProfile(profile),
      error: () => this.error.show('Could not load your profile. Please try again.')
    });
  }

  selectPhoto(input: HTMLInputElement): void {
    const file = input.files?.[0];
    input.value = '';
    if (!file) return;
    if (!['image/jpeg', 'image/png'].includes(file.type) || file.size > 2 * 1024 * 1024 || !file.size) {
      this.error.show('Choose a JPG or PNG photo up to 2 MB.');
      return;
    }
    this.error.clear();
    this.clearPendingPhoto();
    this.pendingPhoto.set({ file, preview: URL.createObjectURL(file) });
    this.removePhoto.set(false);
  }

  async discardPhoto(): Promise<void> {
    if (!await this.dialog.confirmChange('delete', 'Remove this photo?')) return;
    this.clearPendingPhoto();
    this.removePhoto.set(!!this.profile()?.photo);
    this.error.clear();
  }

  reset(): void {
    const profile = this.profile();
    if (profile) this.setProfile(profile);
    this.error.clear();
  }

  async save(): Promise<void> {
    if (this.saving()) return;
    this.error.clear();
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      const { name, email } = this.form.controls;
      this.error.show(name.invalid ? 'Enter your display name.' :
        email.invalid ? 'Enter a valid email address.' : 'Use digits only without a leading zero.');
      return;
    }
    const { name, email, mobile } = this.form.getRawValue();
    if (Number(mobile) > 2147483647) {
      this.error.show('Enter a mobile number up to 2,147,483,647.');
      return;
    }
    if (!await this.dialog.confirmChange('update', 'Save changes to your profile?')) return;
    this.saving.set(true);
    this.auth.updateProfile({ name: name.trim(), email: email.trim(), mobile, removePhoto: this.removePhoto() },
      this.pendingPhoto()?.file ?? null).pipe(
      takeUntilDestroyed(this.destroyRef),
      finalize(() => this.saving.set(false))
    ).subscribe({
      next: profile => {
        this.setProfile(profile);
        this.successToast.show('Profile updated.');
      },
      error: response => this.error.show(response.error?.message || 'Could not save your profile. Please try again.')
    });
  }

  private setProfile(profile: UserProfile): void {
    this.profile.set(profile);
    this.form.reset({ name: profile.name, email: profile.email ?? '', mobile: profile.mobile ?? '' });
    this.clearPendingPhoto();
    this.removePhoto.set(false);
  }

  private clearPendingPhoto(): void {
    const pending = this.pendingPhoto();
    if (pending) URL.revokeObjectURL(pending.preview);
    this.pendingPhoto.set(null);
  }
}
