import { DOCUMENT, registerLocaleData } from '@angular/common';
import { Component, Injectable, Pipe, computed, inject, signal } from '@angular/core';
import localeAr from '@angular/common/locales/ar';
import { ARABIC } from './arabic';

registerLocaleData(localeAr);

export type AppLanguage = 'en' | 'ar';

@Injectable({ providedIn: 'root' })
export class LanguageService {
  private readonly document = inject(DOCUMENT);
  private readonly preference = 'timeattendance.language';
  private readonly selected = signal<AppLanguage>(this.restore());
  readonly language = this.selected.asReadonly();

  constructor() {
    this.updateDocument();
  }

  setLanguage(language: AppLanguage): void {
    this.selected.set(language);
    this.updateDocument();
    try {
      this.document.defaultView?.localStorage.setItem(this.preference, language);
    } catch {
      // The in-memory preference still works when storage is unavailable.
    }
  }

  translate(value: string | null | undefined): string {
    if (!value || this.language() === 'en') return value ?? '';
    if (Object.hasOwn(ARABIC, value)) return ARABIC[value];
    if (value.includes(' → ')) {
      return value.split(' → ').map(part => this.translate(part)).join(' ← ');
    }
    for (const delimiter of [' · ', ': ']) {
      const index = value.indexOf(delimiter);
      if (index > 0) {
        const prefix = value.slice(0, index);
        if (Object.hasOwn(ARABIC, prefix)) {
          return ARABIC[prefix] + delimiter + this.translate(value.slice(index + delimiter.length));
        }
      }
    }
    return value;
  }

  message(template: string, ...values: Array<string | number>): string {
    return this.translate(template).replace(/\{(\d+)\}/g, (placeholder, index: string) =>
      values[Number(index)]?.toString() ?? placeholder);
  }

  private restore(): AppLanguage {
    try {
      return this.document.defaultView?.localStorage.getItem(this.preference) === 'ar' ? 'ar' : 'en';
    } catch {
      return 'en';
    }
  }

  private updateDocument(): void {
    this.document.documentElement.lang = this.language();
    this.document.documentElement.dir = this.language() === 'ar' ? 'rtl' : 'ltr';
  }
}

@Pipe({ name: 'tr', standalone: true, pure: false })
export class TranslatePipe {
  private readonly language = inject(LanguageService);

  transform(value: string | null | undefined): string {
    return this.language.translate(value);
  }
}

@Component({
  selector: 'app-language-switch',
  standalone: true,
  template: '<button type="button" [attr.aria-label]="label()" (click)="toggle()"><span [attr.lang]="next()">{{ label() }}</span></button>',
  styles: ['button { border: 1px solid #d5deeb; border-radius: .65rem; padding: .35rem .65rem; color: #173451; background: #fff; font: inherit; cursor: pointer; white-space: nowrap; }']
})
export class LanguageSwitchComponent {
  private readonly language = inject(LanguageService);
  readonly next = computed(() => this.language.language() === 'ar' ? 'en' : 'ar');
  readonly label = computed(() => this.next() === 'ar' ? 'العربية' : 'English');

  toggle(): void {
    this.language.setLanguage(this.next());
  }
}
