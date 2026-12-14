import { Component, computed, inject } from '@angular/core';
import { SuccessToastService } from './services/success-toast.service';
import { TranslatePipe } from './i18n';
import { ErrorToastService } from './services/error-toast.service';

@Component({
  selector: 'app-notification-toasts',
  standalone: true,
  imports: [TranslatePipe],
  template: `
    <div class="success-region" role="status">
      @if (success.toast(); as toast) {
        <div class="notification-toast success-toast">
          <i class="pi pi-check-circle" aria-hidden="true"></i>
          <p>{{ toast.message | tr }}</p>
          <button type="button" [attr.aria-label]="'Close' | tr" (click)="success.dismiss(toast.id)">
            <i class="pi pi-times" aria-hidden="true"></i>
          </button>
        </div>
      }
    </div>
    @for (toast of notifications(); track toast.id) {
      <div class="notification-toast error-toast">
        <i class="pi pi-exclamation-circle" aria-hidden="true"></i>
        <p role="alert">{{ toast.message | tr }}</p>
        <button type="button" [attr.aria-label]="'Close' | tr" (click)="errors.clear(toast.source)">
          <i class="pi pi-times" aria-hidden="true"></i>
        </button>
      </div>
    }
  `,
  styles: `
    :host {
      position: fixed;
      z-index: 100001;
      inset-inline: 0;
      inset-block-start: max(1rem, env(safe-area-inset-top));
      display: grid;
      grid-template-columns: minmax(0, 1fr);
      justify-items: center;
      padding-inline: 1rem;
      pointer-events: none;
    }
    .success-region {
      display: grid;
      grid-template-columns: minmax(0, 1fr);
      justify-self: stretch;
      justify-items: center;
    }
    .success-region:has(.success-toast) + .error-toast { margin-block-start: 0.5rem; }
    .notification-toast {
      display: flex;
      align-items: center;
      gap: 0.75rem;
      box-sizing: border-box;
      width: max-content;
      max-width: min(32rem, 100%);
      padding-block: 0.55rem;
      padding-inline: 0.85rem 0.65rem;
      border: 1px solid;
      border-inline-start-width: 4px;
      border-radius: 0.65rem;
      box-shadow: 0 12px 30px rgb(15 23 42 / 18%);
    }
    .error-toast {
      border-color: #fca5a5;
      border-inline-start-color: #dc2626;
      background: #fff5f5;
      color: #991b1b;
    }
    .success-toast {
      border-color: #a7dcb5;
      border-inline-start-color: #15803d;
      background: #f0fdf4;
      color: #166534;
    }
    @media (prefers-reduced-motion: no-preference) {
      .success-toast { animation: growl-in 160ms ease-out; }
      @keyframes growl-in {
        from { opacity: 0; transform: translateY(-0.35rem); }
      }
    }
    p { min-inline-size: 0; margin: 0; overflow-wrap: anywhere; }
    button {
      pointer-events: auto;
      display: grid;
      place-items: center;
      flex: 0 0 2.25rem;
      height: 2.25rem;
      border: 0;
      border-radius: 0.35rem;
      color: inherit;
      background: transparent;
      cursor: pointer;
    }
    .error-toast button:hover { background: #fee2e2; }
    .success-toast button:hover { background: #dcfce7; }
    button:focus-visible { outline: 2px solid currentColor; }
  `
})
export class NotificationToastsComponent {
  protected readonly success = inject(SuccessToastService);
  protected readonly errors = inject(ErrorToastService);
  protected readonly notifications = computed(() => {
    const toast = this.errors.toast();
    return toast ? [toast] : [];
  });
}
