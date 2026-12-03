import { Component, OnInit, computed, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Employee } from '../../core/models/models';
import { ApiService, LeaveWorkflowApprover } from '../../core/services/api.service';

@Component({
  selector: 'app-leave-workflow',
  standalone: true,
  imports: [FormsModule],
  template: `
    <div class="page-header"><h1 class="page-title">Leave Approval Hierarchy</h1></div>

    <section class="card">
      <div class="card-header"><h2 class="card-title">Employee workflow</h2></div>
      <div class="card-body">
        <p>Set the approval order for leave and return-to-duty requests. New submissions use the saved order.</p>
        <label for="workflow-employee">Employee</label>
        <select id="workflow-employee" [ngModel]="selectedEmployee()" (ngModelChange)="open($event)"
          [disabled]="busy()">
          <option [ngValue]="null">Select an employee</option>
          @for (employee of employees(); track employee.empSeq) {
            <option [ngValue]="employee.empSeq">{{ employee.empNo }} · {{ employee.empName }}</option>
          }
        </select>

        @if (busy()) { <p role="status">Loading workflow…</p> }
        @if (error()) { <p class="alert alert-danger" role="alert">{{ error() }}</p> }
        @if (success()) { <p class="alert alert-success" role="status">{{ success() }}</p> }

        @if (ready()) {
          <ol class="levels">
            @for (userId of levels(); track $index; let i = $index) {
              <li>
                <div class="level-field">
                  <label [for]="'workflow-level-' + i">Level {{ i + 1 }} approver</label>
                  <select [id]="'workflow-level-' + i" [ngModel]="userId" (ngModelChange)="setLevel(i, $event)"
                    [disabled]="busy()">
                    <option value="">Select an approver</option>
                    @if (userId && !eligibleIds().has(userId)) {
                      <option [value]="userId" disabled>{{ userId }} (unavailable)</option>
                    }
                    @for (approver of eligibleApprovers(); track approver.userId) {
                      <option [value]="approver.userId" [disabled]="userId !== approver.userId && levels().includes(approver.userId)">
                        {{ approver.name }} · {{ approver.empNo }}
                      </option>
                    }
                  </select>
                </div>
                <div class="level-actions">
                  <button type="button" class="btn btn-secondary btn-sm" (click)="move(i, -1)"
                    [disabled]="busy() || i === 0" [attr.aria-label]="'Move level ' + (i + 1) + ' up'">Up</button>
                  <button type="button" class="btn btn-secondary btn-sm" (click)="move(i, 1)"
                    [disabled]="busy() || i === levels().length - 1"
                    [attr.aria-label]="'Move level ' + (i + 1) + ' down'">Down</button>
                  <button type="button" class="btn btn-secondary btn-sm" (click)="remove(i)"
                    [disabled]="busy()" [attr.aria-label]="'Remove level ' + (i + 1)">Remove</button>
                </div>
              </li>
            }
          </ol>
          @if (!levels().length) { <p>Requests use the shared approval inbox when the employee has no levels.</p> }
          <div class="level-actions">
            <button type="button" class="btn btn-secondary" (click)="add()"
              [disabled]="busy() || levels().length >= eligibleApprovers().length || levels().length >= 20">
              Add approval level
            </button>
            <button type="button" class="btn btn-primary" (click)="save()"
              [disabled]="busy() || !canSave()">Save hierarchy</button>
          </div>
        }
      </div>
    </section>
  `,
  styles: [`
    .card { max-width: 52rem; }
    .card-body { display: grid; gap: 0.75rem; }
    .card-body p { margin: 0; }
    .levels { display: grid; gap: 0.75rem; list-style: none; padding: 0; margin: 0; }
    .levels li { display: flex; flex-wrap: wrap; align-items: end; gap: 0.6rem; }
    .level-field { flex: 1 1 17rem; display: grid; gap: 0.35rem; }
    label { font-weight: 600; }
    .level-actions { display: flex; gap: 0.4rem; flex-wrap: wrap; }
  `]
})
export class LeaveWorkflowComponent implements OnInit {
  readonly employees = signal<Employee[]>([]);
  readonly approvers = signal<LeaveWorkflowApprover[]>([]);
  readonly selectedEmployee = signal<number | null>(null);
  readonly levels = signal<string[]>([]);
  readonly ready = signal(false);
  readonly busy = signal(false);
  readonly error = signal('');
  readonly success = signal('');
  readonly eligibleApprovers = computed(() => {
    const employee = this.employees().find(e => e.empSeq === this.selectedEmployee());
    return this.approvers().filter(a => a.empNo.toLowerCase() !== employee?.empNo.toLowerCase());
  });
  readonly eligibleIds = computed(() => new Set(this.eligibleApprovers().map(a => a.userId)));
  readonly canSave = computed(() => {
    const levels = this.levels();
    return levels.every(id => this.eligibleIds().has(id)) && new Set(levels).size === levels.length;
  });

  constructor(private api: ApiService) {}

  ngOnInit(): void {
    this.api.getEmployees().subscribe({
      next: employees => this.employees.set(employees.filter(e => e.empSeq && e.status === 'A')),
      error: () => this.error.set('Could not load employees.')
    });
    this.api.getLeaveWorkflowApprovers().subscribe({
      next: approvers => this.approvers.set(approvers),
      error: () => this.error.set('Could not load available approvers.')
    });
  }

  open(empSeq: number | null): void {
    this.selectedEmployee.set(empSeq);
    this.levels.set([]);
    this.ready.set(false);
    this.success.set('');
    this.error.set('');
    if (empSeq == null) return;
    this.busy.set(true);
    this.api.getLeaveWorkflow(empSeq).subscribe({
      next: config => {
        this.levels.set(config.approverUserIds);
        this.ready.set(true);
        this.busy.set(false);
      },
      error: () => {
        this.error.set('Could not load this employee’s workflow.');
        this.busy.set(false);
      }
    });
  }

  add(): void { this.levels.update(levels => [...levels, '']); }
  remove(index: number): void { this.levels.update(levels => levels.filter((_, i) => i !== index)); }
  setLevel(index: number, userId: string): void {
    this.levels.update(levels => levels.map((value, i) => i === index ? userId : value));
  }

  move(index: number, offset: number): void {
    const levels = [...this.levels()];
    const adjacent = index + offset;
    [levels[index], levels[adjacent]] = [levels[adjacent], levels[index]];
    this.levels.set(levels);
  }

  save(): void {
    const empSeq = this.selectedEmployee();
    if (empSeq == null || this.busy() || !this.canSave()) return;
    this.busy.set(true);
    this.error.set('');
    this.success.set('');
    this.api.saveLeaveWorkflow(empSeq, this.levels()).subscribe({
      next: config => {
        this.levels.set(config.approverUserIds);
        this.success.set('Approval hierarchy saved.');
        this.busy.set(false);
      },
      error: err => {
        this.error.set(err.error?.message || 'Could not save the approval hierarchy.');
        this.busy.set(false);
      }
    });
  }
}
