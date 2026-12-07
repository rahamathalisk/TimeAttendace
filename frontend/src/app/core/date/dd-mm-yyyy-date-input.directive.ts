import { Directive, ElementRef, HostListener, OnInit, effect, forwardRef, inject } from '@angular/core';
import { ControlValueAccessor, NG_VALUE_ACCESSOR } from '@angular/forms';
import { LanguageService } from '../i18n';
import { anyToIso, isoToDisplay, parseDisplayToIso } from './date-format';

/**
 * Makes every `<input type="date">` show and accept DD/MM/YYYY.
 *
 * A native date input always renders in the browser/OS locale (mm/dd/yyyy on
 * an en-US machine) and that can't be changed with CSS or attributes. So this
 * directive turns the element into a plain text box at runtime and does the
 * formatting itself — while the bound model value stays the ISO `yyyy-MM-dd`
 * string every component and the backend already use, so no other code changes.
 *
 * Picking a date still goes through the app-wide calendar popover in app.ts,
 * which finds these inputs by the `data-ddmmyyyy` marker set below.
 *
 * Selector matches the template attribute, so it applies to every
 * `<input type="date">` in any component that imports this directive.
 */
@Directive({
  selector: 'input[type=date]',
  standalone: true,
  providers: [
    { provide: NG_VALUE_ACCESSOR, useExisting: forwardRef(() => DdMmYyyyDateInputDirective), multi: true }
  ]
})
export class DdMmYyyyDateInputDirective implements ControlValueAccessor, OnInit {
  /** Last ISO value reported to the model — avoids re-emitting on every keystroke. */
  private lastIso = '';
  private onChange: (value: string) => void = () => {};
  private onTouched: () => void = () => {};

  private readonly language = inject(LanguageService);
  private usesDefaultPlaceholder = false;

  constructor(private readonly el: ElementRef<HTMLInputElement>) {
    effect(() => {
      const placeholder = this.language.translate('DD/MM/YYYY');
      if (this.usesDefaultPlaceholder) this.el.nativeElement.placeholder = placeholder;
    });
  }

  ngOnInit(): void {
    const input = this.el.nativeElement;
    input.type = 'text';
    input.setAttribute('data-ddmmyyyy', '');
    input.setAttribute('autocomplete', 'off');
    input.setAttribute('inputmode', 'numeric');
    input.maxLength = 10;
    if (!input.placeholder) {
      input.placeholder = 'DD/MM/YYYY';
    }
  }

  writeValue(value: unknown): void {
    this.lastIso = anyToIso(value);
    this.el.nativeElement.value = isoToDisplay(value);
  }

  registerOnChange(fn: (value: string) => void): void {
    this.onChange = fn;
  }

  registerOnTouched(fn: () => void): void {
    this.onTouched = fn;
  }

  setDisabledState(isDisabled: boolean): void {
    this.el.nativeElement.disabled = isDisabled;
  }

  @HostListener('input', ['$event'])
  onInput(event: Event): void {
    const input = this.el.nativeElement;
    // Auto-insert slashes while typing digits (1011 -> 10/11, 10112026 -> 10/11/2026).
    // Skipped when deleting, so backspace over a slash behaves normally, and when
    // the value came from the calendar popover (a plain Event, already formatted).
    const normalized = input.value.replace(/[٠-٩۰-۹]/g, digit => String(digit.charCodeAt(0) % 16));
    if (input.value !== normalized) input.value = normalized;
    const typing = event instanceof InputEvent && event.inputType.startsWith('insert');
    if (typing && /^[\d/]*$/.test(input.value)) {
      const digits = input.value.replace(/\D/g, '').slice(0, 8);
      input.value = [digits.slice(0, 2), digits.slice(2, 4), digits.slice(4, 8)].filter(Boolean).join('/');
    }

    const text = input.value.trim();
    if (text === '') {
      this.emit('');
      return;
    }
    const iso = parseDisplayToIso(text);
    if (iso) {
      this.emit(iso);
    }
    // A partially typed date is left alone until it is complete (or blurred).
  }

  @HostListener('blur')
  onBlur(): void {
    // Snap an incomplete/invalid entry back to the last valid date.
    const input = this.el.nativeElement;
    const iso = parseDisplayToIso(input.value.trim());
    input.value = iso ? isoToDisplay(iso) : isoToDisplay(this.lastIso);
    this.onTouched();
  }

  private emit(iso: string): void {
    if (iso === this.lastIso) return;
    this.lastIso = iso;
    this.onChange(iso);
  }
}
