import { Injectable, signal } from '@angular/core';

export type DialogVariant = 'danger' | 'warning' | 'primary' | 'success';

export interface DialogOptions {
  title: string;
  message: string;
  confirmText?: string;
  cancelText?: string;
  variant?: DialogVariant;
  icon?: string;
  isAlert?: boolean;
}

interface ActiveDialog extends Required<DialogOptions> {
  resolve: (result: boolean) => void;
}

@Injectable({
  providedIn: 'root'
})
export class DialogService {
  readonly activeDialog = signal<ActiveDialog | null>(null);

  confirm(options: DialogOptions | string): Promise<boolean> {
    const opts: DialogOptions = typeof options === 'string'
      ? { title: 'Confirm Action', message: options }
      : options;

    const variant: DialogVariant = opts.variant ?? 'danger';
    const defaultIcon =
      variant === 'danger' ? 'pi-trash' :
      variant === 'warning' ? 'pi-exclamation-triangle' :
      variant === 'success' ? 'pi-check-circle' :
      'pi-question-circle';

    return new Promise<boolean>((resolve) => {
      // Close any existing dialog as cancelled before opening a new one
      const prev = this.activeDialog();
      if (prev) {
        prev.resolve(false);
      }

      this.activeDialog.set({
        title: opts.title || 'Confirm Action',
        message: opts.message,
        confirmText: opts.confirmText || (variant === 'danger' ? 'Delete' : 'Confirm'),
        cancelText: opts.cancelText || 'Cancel',
        variant,
        icon: opts.icon || defaultIcon,
        isAlert: opts.isAlert ?? false,
        resolve
      });
    });
  }

  alert(options: Omit<DialogOptions, 'cancelText' | 'isAlert'> | string): Promise<void> {
    const opts: DialogOptions = typeof options === 'string'
      ? { title: 'Notice', message: options, variant: 'primary', confirmText: 'OK', isAlert: true }
      : {
          ...options,
          title: options.title || 'Notice',
          variant: options.variant ?? 'primary',
          confirmText: options.confirmText || 'OK',
          isAlert: true
        };

    return this.confirm(opts).then(() => undefined);
  }

  accept(): void {
    const current = this.activeDialog();
    if (current) {
      this.activeDialog.set(null);
      current.resolve(true);
    }
  }

  cancel(): void {
    const current = this.activeDialog();
    if (current) {
      this.activeDialog.set(null);
      current.resolve(false);
    }
  }
}

