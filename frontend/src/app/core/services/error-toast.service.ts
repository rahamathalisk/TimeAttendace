import { DestroyRef, Injectable, inject, signal } from '@angular/core';

interface ErrorToast {
  id: number;
  source: symbol;
  message: string;
}

@Injectable({ providedIn: 'root' })
export class ErrorToastService {
  private readonly active = signal<ErrorToast | null>(null);
  private nextId = 0;
  readonly toast = this.active.asReadonly();

  show(source: symbol, message: string): void {
    this.active.set({ id: ++this.nextId, source, message });
  }

  clear(source: symbol): void {
    if (this.active()?.source === source) this.active.set(null);
  }
}

export function createErrorToast() {
  const service = inject(ErrorToastService);
  const owner = inject(DestroyRef);
  const source = Symbol();
  const clear = () => service.clear(source);
  owner.onDestroy(clear);

  return {
    show(message: string): void {
      if (owner.destroyed) return;
      if (message) service.show(source, message);
      else clear();
    },
    clear
  };
}
