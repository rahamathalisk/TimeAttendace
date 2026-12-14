import { SuccessToastService } from '../../core/services/success-toast.service';
import { Component, DestroyRef, OnInit, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormsModule } from '@angular/forms';
import { finalize } from 'rxjs';
import { toLocalIso } from '../../core/date/date-format';
import { DdMmYyyyDateInputDirective } from '../../core/date/dd-mm-yyyy-date-input.directive';
import { DdMmYyyyPipe } from '../../core/date/dd-mm-yyyy.pipe';
import { TranslatePipe } from '../../core/i18n';
import { AttendanceOutage, AttendanceOutageCause, Employee } from '../../core/models/models';
import { ApiService } from '../../core/services/api.service';
import { DialogService } from '../../core/services/dialog.service';
import { createErrorToast } from '../../core/services/error-toast.service';

@Component({
  selector: 'app-attendance-outages',
  imports: [FormsModule, TranslatePipe, DdMmYyyyDateInputDirective, DdMmYyyyPipe],
  templateUrl: './attendance-outages.component.html',
  styleUrl: './attendance-outages.component.scss'
})
export class AttendanceOutagesComponent implements OnInit {
  private readonly api = inject(ApiService);
  private readonly dialog = inject(DialogService);
  private readonly destroyRef = inject(DestroyRef);
  private readonly error = createErrorToast();
  readonly outages = signal<AttendanceOutage[]>([]);
  readonly employees = signal<Employee[]>([]);
  readonly loading = signal(true);
  readonly busy = signal(false);
  readonly editing = signal<number | null>(null);
  private readonly successToast = inject(SuccessToastService);
  readonly today = toLocalIso(new Date());
  readonly causes: Record<AttendanceOutageCause, string> = {
    NETWORK: 'Network outage', APPLICATION: 'Application outage',
    DEVICE: 'Punch device outage', OTHER: 'Other outage'
  };
  readonly causeOptions = Object.keys(this.causes) as AttendanceOutageCause[];
  scope: '' | 'all' | 'employee' = '';
  date = this.today;
  cause: AttendanceOutageCause | '' = '';
  employeeId: number | null = null;
  remarks = '';

  ngOnInit(): void {
    this.load();
    this.api.getEmployees().pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: employees => this.employees.set(employees.filter(employee => employee.empSeq != null)),
      error: response => this.error.show(response.error?.message || 'Could not load employees.')
    });
  }

  load(): void {
    this.loading.set(true);
    this.api.getAttendanceOutages().pipe(
      takeUntilDestroyed(this.destroyRef), finalize(() => this.loading.set(false))
    ).subscribe({
      next: rows => this.outages.set(rows),
      error: response => this.error.show(response.error?.message || 'Could not load attendance outages.')
    });
  }

  edit(outage: AttendanceOutage): void {
    this.error.clear();
    this.editing.set(outage.id);
    this.date = outage.date;
    this.scope = outage.employeeId === null ? 'all' : 'employee';
    this.employeeId = outage.employeeId;
    this.cause = outage.cause;
    this.remarks = outage.remarks;
    document.getElementById('outage-date')?.focus();
  }

  clearForm(): void {
    this.editing.set(null);
    this.date = this.today;
    this.scope = '';
    this.cause = '';
    this.employeeId = null;
    this.remarks = '';
  }

  async save(): Promise<void> {
    if (this.busy()) return;
    if (!this.date || !this.cause || !this.scope || !this.remarks.trim()
      || (this.scope === 'employee' && this.employeeId === null)) {
      this.error.show('Enter the date, scope, cause and remarks.');
      return;
    }
    this.error.clear();
    if (!await this.dialog.confirmChange(this.editing() === null ? 'save' : 'update')) return;
    this.busy.set(true);
    this.api.saveAttendanceOutage({
      date: this.date, scope: this.scope === 'all' ? 'ALL' : 'EMPLOYEE',
      employeeId: this.scope === 'all' ? null : this.employeeId,
      cause: this.cause, remarks: this.remarks
    }, this.editing()).pipe(takeUntilDestroyed(this.destroyRef), finalize(() => this.busy.set(false))).subscribe({
      next: () => {
        this.clearForm();
        this.successToast.show('Attendance outage saved.');
        this.load();
      },
      error: response => this.error.show(response.error?.message || 'Could not save the attendance outage.')
    });
  }

  async remove(outage: AttendanceOutage): Promise<void> {
    if (this.busy() || !await this.dialog.confirm({
      title: 'Remove attendance outage',
      message: 'Reports will recalculate shortage for the affected date and employees.',
      confirmText: 'Remove'
    }) || this.destroyRef.destroyed) return;
    this.error.clear();
    this.busy.set(true);
    this.api.removeAttendanceOutage(outage.id).pipe(
      takeUntilDestroyed(this.destroyRef), finalize(() => this.busy.set(false))
    ).subscribe({
      next: () => {
        if (this.editing() === outage.id) this.clearForm();
        this.successToast.show('Attendance outage removed.');
        this.load();
      },
      error: response => this.error.show(response.error?.message || 'Could not remove the attendance outage.')
    });
  }
}
