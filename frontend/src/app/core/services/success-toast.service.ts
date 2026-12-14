import { DestroyRef, Injectable, inject, signal } from '@angular/core';

@Injectable({ providedIn: 'root' })
export class SuccessToastService {
  private readonly active = signal<{ id: number; message: string } | null>(null);
  private nextId = 0;
  private timeout?: ReturnType<typeof setTimeout>;
  readonly toast = this.active.asReadonly();

  constructor() {
    inject(DestroyRef).onDestroy(() => clearTimeout(this.timeout));
  }

  show(message: string): void {
    clearTimeout(this.timeout);
    const id = ++this.nextId;
    this.active.set({ id, message });
    this.timeout = setTimeout(() => this.dismiss(id), 5000);
  }

  dismiss(id: number): void {
    if (this.active()?.id !== id) return;
    clearTimeout(this.timeout);
    this.active.set(null);
  }
}
