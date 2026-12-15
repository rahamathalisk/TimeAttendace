import { inject, Injectable } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { environment } from '../../../environments/environment';
import { AttendanceException } from '../../core/models/models';

export interface ApprovalTask {
  id: number; type: 'LEAVE' | 'RESUMPTION'; document: number; employee: string; number: string;
  level: number; original: string; responsible: string; substitute: string | null;
  from: string | null; to: string | null; since: string | null; reminded: string | null;
  revision: number; overdue: boolean; excluded: string[];
}
export interface MonthReview {
  month: string; complete: boolean; employees: number; pending: number; hash: string; changed: boolean;
  totals: { attended: number; shortage: number }; exceptions: AttendanceException[];
  signature: null | { state: string; reference: string; reviewer: string; at: string; reason: string; revision: number };
}
export interface ImportPreview {
  rows: {row: number; number: string; name: string; before: string; after: string; error: string | null}[];
  token: string | null;
}
export type ImportKind = 'OPENING' | 'SHIFT' | 'WORKFLOW';

export function downloadSheet(blob: Blob, name: string): void {
  const url = URL.createObjectURL(blob);
  const a = document.createElement('a');
  a.href = url;
  a.download = name + '.xlsx';
  a.click();
  setTimeout(() => URL.revokeObjectURL(url), 1000);
}

@Injectable({providedIn: 'root'})
export class AdminReviewService {
  private readonly http = inject(HttpClient);
  private readonly base = environment.apiUrl + '/api/review/';
  approvals() { return this.http.get<ApprovalTask[]>(this.base + 'approvals'); }
  change(task: ApprovalTask, action: string, substitute: string, from: string, to: string, reason: string) {
    const {id,type,level,revision} = task;
    return this.http.post<ApprovalTask>(this.base + 'approvals', {id,type,level,revision,action,reason,
      ...(action === 'ASSIGN' && {substitute,from,to})});
  }
  month(month: string) { return this.http.get<MonthReview>(this.base + 'month', {params: {month}}); }
  decide(view: MonthReview, action: string, reviewed: boolean, reason: string) {
    return this.http.post(this.base + 'month', {month:view.month, hash:view.hash, revision:view.signature?.revision ?? 0, action, reviewed, reason});
  }
  export(month: string, reference: string, lang: string) {
    return this.http.get(this.base+'month/export', {params: {month,reference,lang}, responseType:'blob'});
  }
  template(kind: ImportKind) {
    return this.http.get(this.base+'bulk/template', {params: {kind}, responseType:'blob'});
  }
  private form(kind: ImportKind, file: File) {
    const form = new FormData();
    form.set('file',file);
    form.set('kind',kind);
    return form;
  }
  preview(kind: ImportKind, file: File) {
    return this.http.post<ImportPreview>(this.base+'bulk/preview', this.form(kind,file));
  }
  apply(kind: ImportKind, file: File, token: string) {
    const form = this.form(kind,file);
    form.set('token',token);
    return this.http.post<{processed:number}>(this.base+'bulk/apply',form);
  }
}
