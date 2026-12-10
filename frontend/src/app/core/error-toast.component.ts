import { Component, computed, inject } from '@angular/core';
import { TranslatePipe } from './i18n';
import { ErrorToastService } from './services/error-toast.service';

@Component({
  selector: 'app-error-toast',
  standalone: true,
  imports: [TranslatePipe],
  template: `
    @for (toast of notifications(); track toast.id) {
      <div class="error-toast">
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
      inset-block-end: max(1rem, env(safe-area-inset-bottom));
      display: grid;
      justify-items: center;
      padding-inline: 1rem;
      pointer-events: none;
    }
    .error-toast {
      display: flex;
      align-items: center;
      gap: 0.75rem;
      width: max-content;
      max-width: min(32rem, 100%);
      padding-block: 0.55rem;
      padding-inline: 0.85rem 0.65rem;
      border: 1px solid #fca5a5;
      border-inline-start: 4px solid #dc2626;
      border-radius: 0.65rem;
      background: #fff5f5;
      color: #991b1b;
      box-shadow: 0 12px 30px rgb(15 23 42 / 18%);
      pointer-events: auto;
    }
    p { margin: 0; overflow-wrap: anywhere; }
    button {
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
    button:hover { background: #fee2e2; }
    button:focus-visible { outline: 2px solid currentColor; }
  `
})
export class ErrorToastComponent {
  protected readonly errors = inject(ErrorToastService);
  protected readonly notifications = computed(() => {
    const toast = this.errors.toast();
    return toast ? [toast] : [];
  });
}
