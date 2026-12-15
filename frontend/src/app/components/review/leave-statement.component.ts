import { Component, computed, DestroyRef, inject, OnInit, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { DecimalPipe } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { DdMmYyyyPipe } from '../../core/date/dd-mm-yyyy.pipe';
import { LanguageService, TranslatePipe } from '../../core/i18n';
import { Employee, LeaveStatement, StatementAccount } from '../../core/models/models';
import { ApiService } from '../../core/services/api.service';
import { AuthService } from '../../core/services/auth.service';
import { createErrorToast } from '../../core/services/error-toast.service';

export function csvCell(value: string | number | null): string {
  if (typeof value === 'number') return String(value);
  const text = value ?? '';
  return '"' + (/^[\s\u0000-\u001f]*[=+@-]/.test(text) ? "'" : '') + text.replaceAll('"', '""') + '"';
}

@Component({
  selector: 'app-leave-statement',
  imports: [DecimalPipe, FormsModule, DdMmYyyyPipe, TranslatePipe, RouterLink],
  templateUrl: './leave-statement.component.html',
  styleUrls: ['./review.scss', './insights.scss']
})
export class LeaveStatementComponent implements OnInit {
  private readonly api = inject(ApiService);
  private readonly destroy = inject(DestroyRef);
  readonly auth = inject(AuthService);
  readonly language = inject(LanguageService);
  readonly employees = signal<Employee[]>([]);
  readonly busy = signal(false);
  readonly data = signal<LeaveStatement | null>(null);
  readonly code = signal('');
  readonly account = computed(() => this.data()?.accounts.find(account => account.code === this.code()));
  private readonly error = createErrorToast();
  number = '';
  year = Number(new Intl.DateTimeFormat('en', {timeZone: 'Asia/Kuwait', year: 'numeric'}).format(new Date()));

  ngOnInit(): void {
    const ownNumber = this.auth.currentUser()?.empNo?.trim() ?? '';
    if (!this.auth.isFullAdmin()) {
      this.number = ownNumber;
      if (this.number) this.load();
      return;
    }

    // An administrator's login can exist without a matching Employee Master record.
    this.busy.set(true);
    this.api.getEmployees().pipe(takeUntilDestroyed(this.destroy)).subscribe({
      next: rows => {
        this.employees.set(rows);
        this.busy.set(false);
        if (ownNumber && rows.some(employee => employee.empNo === ownNumber)) {
          this.number = ownNumber;
          this.load();
        }
      },
      error: () => {
        this.busy.set(false);
        this.error.show('Could not load employee details.');
      }
    });
  }

  load(): void {
    this.data.set(null);
    if (!this.number || !this.year || !Number.isInteger(this.year) || this.year < 1900 || this.year > 9999) return;
    this.busy.set(true);
    this.error.clear();
    this.api.leaveStatement(this.year, this.number).pipe(takeUntilDestroyed(this.destroy)).subscribe({
      next: data => {
        this.data.set(data);
        this.code.set(data.accounts[0]?.code ?? '');
        this.busy.set(false);
      },
      error: () => { this.busy.set(false); this.error.show('Could not load the leave statement.'); }
    });
  }

  name(account: StatementAccount): string {
    return this.language.language() === 'ar' && account.arabicName ? account.arabicName : this.language.translate(account.name);
  }

  movement(event: string): string {
    const label = this.language.translate(event);
    if (label !== event || !/^[A-Z_]+$/.test(event)) return label;
    return event[0] + event.slice(1).toLowerCase().replaceAll('_', ' ');
  }

  download(): void {
    const data = this.data(), account = this.account();
    if (!data || !account) return;
    const translate = (key: string) => this.language.translate(key);
    const header = ['Employee No', 'Employee Name', 'Year', 'Leave Type', 'Date', 'Movement', 'Accrual month',
      'Doc #', 'From Date', 'To Date', 'Used change', 'Pending change', 'Friday credit', 'Above cap',
      'Net change', 'Running balance', 'Earlier history reconstructed'];
    const rows = account.lines.map(line => [data.number, data.name, data.year, this.name(account), line.at,
      this.movement(line.event), line.month, line.document, line.from, line.to, line.used, line.pending,
      line.fridayCredit, line.ignored, line.change, line.running, translate(account.reconstructed ? 'Yes' : 'No')]);
    const csv = [header.map(translate), ...rows].map(row => row.map(csvCell).join(',')).join('\r\n');
    const url = URL.createObjectURL(new Blob(['\ufeff',csv], {type: 'text/csv;charset=utf-8'}));
    const a = document.createElement('a');
    a.href = url;
    a.download = ['Leave',data.number,account.code,data.year].join('_') + '.csv';
    a.click();
    setTimeout(() => URL.revokeObjectURL(url), 1000);
  }
}
