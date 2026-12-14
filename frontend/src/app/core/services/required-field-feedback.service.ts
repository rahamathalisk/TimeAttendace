import { DOCUMENT } from '@angular/common';
import { DestroyRef, Injectable, inject } from '@angular/core';

type FormField = HTMLInputElement | HTMLSelectElement | HTMLTextAreaElement;

const fieldSelector = 'input, select, textarea';
const missingAttribute = 'data-required-missing';
const scopeSelector = 'form, [data-required-scope]';

@Injectable({ providedIn: 'root' })
export class RequiredFieldFeedback {
  private readonly originalAria = new WeakMap<FormField, string | null>();

  constructor() {
    const document = inject(DOCUMENT);
    const listeners = new AbortController();
    const options = { capture: true, signal: listeners.signal };
    document.addEventListener('submit', this.onSubmit, options);
    document.addEventListener('click', this.onClick, options);
    document.addEventListener('input', this.onEdit, options);
    document.addEventListener('change', this.onEdit, options);
    document.addEventListener('reset', this.onReset, options);
    inject(DestroyRef).onDestroy(() => listeners.abort());
  }

  private readonly onSubmit = (event: Event): void => {
    if (event.target instanceof HTMLFormElement) this.highlight(event.target);
  };

  private readonly onClick = (event: Event): void => {
    if (!(event.target instanceof Element)) return;
    const button = event.target.closest<HTMLButtonElement>('button[data-check-required], button[data-clear-required]');
    const scope = button?.closest(scopeSelector);
    if (!button || button.disabled || !scope) return;
    if (button.hasAttribute('data-clear-required')) this.clear(scope);
    else this.highlight(scope, button.getAttribute('data-check-required') ?? '');
  };

  private readonly onEdit = (event: Event): void => {
    const target = event.target;
    if (!(target instanceof Element) || !target.matches(fieldSelector)) return;
    // A radio change can also satisfy the other controls of the group.
    const scope = target.closest(scopeSelector);
    if (!scope) return;
    for (const field of scope.querySelectorAll<FormField>(`[${missingAttribute}]`)) {
      if (!this.isEmpty(field, scope)) this.setMissing(field, false);
    }
  };

  private readonly onReset = (event: Event): void => {
    if (event.target instanceof HTMLFormElement) this.clear(event.target);
  };

  private highlight(scope: Element, action = ''): void {
    let first: FormField | undefined;
    for (const field of scope.querySelectorAll<FormField>(fieldSelector)) {
      const requiredFor = field.getAttribute('data-required-for');
      const required = requiredFor === null ? field.required : requiredFor === action;
      const missing = required && this.isEmpty(field, scope);
      this.setMissing(field, missing);
      if (missing) first ??= field;
    }
    queueMicrotask(() => {
      if (first?.isConnected && first.hasAttribute(missingAttribute)) first.focus();
    });
  }

  private isEmpty(field: FormField, scope: Element): boolean {
    if (field.matches(':disabled, [readonly], [type="hidden"]') || field.getClientRects().length === 0
        || getComputedStyle(field).visibility === 'hidden') return false;
    if (field instanceof HTMLInputElement && field.type === 'radio') {
      return !Array.from(scope.querySelectorAll<HTMLInputElement>('input[type="radio"]:checked'))
        .some(radio => radio.name === field.name);
    }
    if (field instanceof HTMLInputElement && field.type === 'checkbox') return !field.checked;
    if (field instanceof HTMLSelectElement && field.selectedOptions[0]?.hasAttribute('data-empty-option')) return true;
    return !field.value.trim();
  }

  private clear(scope: Element): void {
    for (const field of scope.querySelectorAll<FormField>(`[${missingAttribute}]`)) this.setMissing(field, false);
  }

  private setMissing(field: FormField, missing: boolean): void {
    if (missing) {
      if (!this.originalAria.has(field)) this.originalAria.set(field, field.getAttribute('aria-invalid'));
      field.setAttribute(missingAttribute, '');
      field.setAttribute('aria-invalid', 'true');
    } else if (field.hasAttribute(missingAttribute)) {
      field.removeAttribute(missingAttribute);
      const original = this.originalAria.get(field);
      if (original == null) field.removeAttribute('aria-invalid');
      else field.setAttribute('aria-invalid', original);
      this.originalAria.delete(field);
    }
  }
}
