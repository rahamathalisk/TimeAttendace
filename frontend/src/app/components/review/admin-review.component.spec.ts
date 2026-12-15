import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { of } from 'rxjs';
import { describe, expect, it, vi } from 'vitest';
import { ApiService } from '../../core/services/api.service';
import { DialogService } from '../../core/services/dialog.service';
import { AdminReviewService, ApprovalTask, MonthReview } from './admin-review.service';
import { ApprovalCoverComponent } from './approval-cover.component';
import { BulkSetupComponent } from './bulk-setup.component';
import { MonthSignoffComponent } from './month-signoff.component';

function setup(api: object) {
  const directory = {getLeaveWorkflowApprovers: () => of(['108','109','110','111'].map(empNo =>
    ({empNo, userId: 'u'+empNo, name: 'Employee '+empNo})))};
  TestBed.configureTestingModule({providers: [provideRouter([]),
    {provide: AdminReviewService, useValue: api}, {provide: ApiService, useValue: directory}]});
  return TestBed.inject(DialogService);
}

describe('Approval cover, month review and bulk setup', () => {
  it('excludes the applicant, approvers and prior substitutes and requires a reason', async () => {
    const task: ApprovalTask = {id: 5, type: 'RESUMPTION', document: 123, employee: 'E', number: '108',
      level: 2, original: 'u110', responsible: 'u110', substitute: null, from: null, to: null,
      since: null, reminded: null, revision: 1, overdue: false, excluded: ['109','110']};
    const api = {approvals: () => of([task]), change: vi.fn(() => of(task))};
    const dialog = setup(api);
    const fix = TestBed.createComponent(ApprovalCoverComponent);
    const page = fix.componentInstance;
    fix.detectChanges();
    page.select(task);
    fix.detectChanges();
    const options = (fix.nativeElement as HTMLElement).querySelectorAll('select option');
    expect(Array.from(options, option => (option as HTMLOptionElement).value)).toEqual(['','u111']);
    page.substitute = 'u111';
    page.reason = ' ';
    await page.act(task,'ASSIGN');
    expect(dialog.activeDialog()).toBeNull();
    page.reason = 'On leave';
    const change = page.act(task,'ASSIGN');
    dialog.accept();
    await change;
    expect(api.change).toHaveBeenCalledExactlyOnceWith(task,'ASSIGN','u111',page.today,page.today,'On leave');
    expect(page.selected()).toBeNull();
  });

  it('discards an approval confirmation when the pending request has changed', async () => {
    const api = {change: vi.fn()};
    const dialog = setup(api);
    const page = TestBed.createComponent(ApprovalCoverComponent).componentInstance;
    const task = {id: 5, document: 123, responsible: 'u110'} as ApprovalTask;
    page.tasks.set([task]);
    const pending = page.act(task,'REMIND');
    page.tasks.set([]);
    dialog.accept();
    await pending;
    expect(api.change).not.toHaveBeenCalled();
  });

  const month: MonthReview = {month:'2026-11', complete:true, employees:10, pending:0, hash:'review',
    changed:false, totals:{attended:500,shortage:30}, exceptions:[], signature:null};

  it('blocks signing with outstanding corrections and requires review of all employees', async () => {
    const api = {month: () => of(month), decide: vi.fn(() => of({}))};
    const dialog = setup(api);
    const fix = TestBed.createComponent(MonthSignoffComponent);
    const page = fix.componentInstance;
    fix.detectChanges();
    page.reason = 'Reviewed';
    await page.decide();
    expect(dialog.activeDialog()).toBeNull();
    page.reviewed = true;
    page.data.set({...month,pending:1});
    await page.decide();
    expect(api.decide).not.toHaveBeenCalled();
    page.data.set(month);
    const decision = page.decide();
    dialog.accept();
    await decision;
    expect(api.decide).toHaveBeenCalledExactlyOnceWith(month,'SIGN',true,'Reviewed');
    expect(page.reviewed).toBe(false);
    expect(page.reason).toBe('');
  });

  it('prevents downloading a superseded sign-off', () => {
    const api = {export: vi.fn()};
    setup(api);
    const page = TestBed.createComponent(MonthSignoffComponent).componentInstance;
    page.data.set({...month,changed:true,signature:{state:'SIGNED',reference:'v1',reviewer:'admin',
      at:'2026-12-01',reason:'Reviewed',revision:1}});
    page.export();
    expect(api.export).not.toHaveBeenCalled();
  });

  it('only imports a valid, confirmed preview and clears the selection on success', async () => {
    const api = {apply: vi.fn(() => of({processed:1}))};
    const dialog = setup(api);
    const fix = TestBed.createComponent(BulkSetupComponent);
    const page = fix.componentInstance;
    fix.detectChanges();
    const file = new File(['sample'], 'test.xlsx');
    const row = {row:2,number:'108',name:'E',before:'',after:'1.50',error:null};
    page.file.set(file);
    page.data.set({rows:[{...row,error:'Duplicate employee'}],token:'preview'});
    await page.apply();
    expect(dialog.activeDialog()).toBeNull();
    page.data.set({rows:[row],token:'preview'});
    const cancelled = page.apply();
    dialog.cancel();
    await cancelled;
    expect(api.apply).not.toHaveBeenCalled();
    const accepted = page.apply();
    dialog.accept();
    await accepted;
    expect(api.apply).toHaveBeenCalledExactlyOnceWith('OPENING',file,'preview');
    expect(page.file()).toBeNull();
    expect(page.data()).toBeNull();
  });
});
