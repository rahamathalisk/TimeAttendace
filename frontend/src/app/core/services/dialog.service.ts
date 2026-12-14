import { Injectable, signal, WritableSignal } from '@angular/core';

export type DialogVariant = 'danger' | 'warning' | 'primary' | 'success';

type ConfirmChange = 'save' | 'update' | 'approve' | 'reject' | 'submit' | 'delete';

const changePrompts: Record<ConfirmChange, { title: string; message: string; confirmText: string; variant: DialogVariant }> = {
  save: { title: 'Confirm Save', message: 'Save this record?', confirmText: 'Save', variant: 'primary' },
  update: { title: 'Confirm Update', message: 'Save these changes?', confirmText: 'Update', variant: 'primary' },
  approve: { title: 'Confirm Approval', message: 'Approve this request?', confirmText: 'Approve', variant: 'success' },
  reject: { title: 'Confirm Rejection', message: 'Reject this request?', confirmText: 'Reject', variant: 'danger' },
  submit: { title: 'Confirm Submission', message: 'Submit this request?', confirmText: 'Submit', variant: 'primary' },
  delete: { title: 'Confirm Deletion', message: 'Remove this item?', confirmText: 'Delete', variant: 'danger' }
};

export interface DialogOptions {
  title: string;
  message: string;
  confirmText?: string;
  cancelText?: string;
  variant?: DialogVariant;
  icon?: string;
  isAlert?: boolean;
  comment?: { value: WritableSignal<string>; required: boolean };
}

interface ActiveDialog extends Required<Omit<DialogOptions, 'comment'>> {
  comment?: DialogOptions['comment'];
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
        comment: opts.comment,
        resolve
      });
    });
  }

  confirmChange(action: ConfirmChange, message?: string): Promise<boolean> {
    const prompt = changePrompts[action];
    return this.confirm({ ...prompt, message: message ?? prompt.message });
  }

  async confirmDecision(action: 'approve' | 'reject', message: string): Promise<string | null> {
    const value = signal('');
    const confirmed = await this.confirm({ ...changePrompts[action], message,
      comment: { value, required: action === 'reject' } });
    return confirmed ? value().trim() : null;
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
    if (current && (!current.comment?.required || current.comment.value().trim())) {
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

