import { Component, computed, DestroyRef, ElementRef, inject, signal, viewChild } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { LanguageService, TranslatePipe } from '../../core/i18n';
import { DialogService } from '../../core/services/dialog.service';
import { createErrorToast } from '../../core/services/error-toast.service';
import { SuccessToastService } from '../../core/services/success-toast.service';
import { AdminReviewService, downloadSheet, ImportKind, ImportPreview } from './admin-review.service';

@Component({
  selector:'app-bulk-setup',
  imports:[TranslatePipe],
  templateUrl:'./bulk-setup.component.html',
  styleUrls:['./review.scss','./operations.scss']
})
export class BulkSetupComponent {
  private readonly api = inject(AdminReviewService);
  private readonly destroy = inject(DestroyRef);
  private readonly language = inject(LanguageService);
  private readonly dialog = inject(DialogService);
  private readonly success = inject(SuccessToastService);
  private readonly error = createErrorToast();
  readonly modes = [
    {key:'OPENING', label:'Opening balances', hint:'Annual leave only. Enter a year and 0–90 opening days. Existing balances are protected.'},
    {key:'SHIFT', label:'Shift assignments', hint:'Use an active shift group with configured times and enter the effective date as YYYY-MM-DD.'},
    {key:'WORKFLOW', label:'Approval hierarchy', hint:'Enter approver user IDs in order, separated by commas. Changes apply to new submissions only.'}
  ] as const;
  readonly kind = signal<ImportKind>('OPENING');
  readonly mode = computed(() => this.modes.find(m => m.key === this.kind())!);
  readonly input = viewChild.required<ElementRef<HTMLInputElement>>('fileInput');
  readonly file = signal<File | null>(null);
  readonly busy = signal(false);
  readonly data = signal<ImportPreview | null>(null);
  readonly errors = computed(() => this.data()?.rows.filter(r => r.error).length ?? 0);

  reset(key: ImportKind): void {
    this.kind.set(key);
    this.data.set(null);
    this.file.set(null);
    this.input().nativeElement.value = '';
  }

  choose(): void {
    this.data.set(null);
    const file = this.input().nativeElement.files?.[0] ?? null;
    if (file && (!/\.xlsx$/i.test(file.name) || file.size > 2000000 || !file.size)) {
      this.reset(this.kind());
      this.error.show('Choose an XLSX workbook up to 2 MB.');
    } else this.file.set(file);
  }

  template(): void {
    const key = this.kind();
    this.api.template(key).pipe(takeUntilDestroyed(this.destroy)).subscribe({
      next: blob => downloadSheet(blob,key), error: () => this.error.show('Could not download the template.')
    });
  }

  preview(): void {
    const file = this.file();
    if (!file || this.busy()) return;
    this.busy.set(true);
    this.data.set(null);
    this.api.preview(this.kind(),file).pipe(takeUntilDestroyed(this.destroy)).subscribe({
      next: data => { this.data.set(data); this.busy.set(false); },
      error: err => { this.busy.set(false); this.error.show(err.error?.message || 'Could not preview this workbook.'); }
    });
  }

  async apply(): Promise<void> {
    const file = this.file(), data = this.data();
    if (!file || !data?.token || this.errors() || this.busy()) return;
    const message = this.language.message('Save {0} changes for {1}? Review every row before confirming.',
      data.rows.length,this.language.translate(this.mode().label));
    if (!await this.dialog.confirmChange('save',message) || this.data() !== data || this.busy()) return;
    this.busy.set(true);
    this.api.apply(this.kind(),file,data.token).pipe(takeUntilDestroyed(this.destroy)).subscribe({
      next: result => {
        this.success.show(this.language.message('Imported {0} rows.',result.processed));
        this.reset(this.kind());
        this.busy.set(false);
      },
      error: err => {
        this.busy.set(false);
        this.data.set(null);
        this.error.show(err.error?.message || 'Check Audit Logs and preview the workbook again.');
      }
    });
  }
}
