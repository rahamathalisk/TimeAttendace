import { inject } from '@angular/core';
import { Routes } from '@angular/router';
import { LoginComponent } from './components/login/login.component';
import { LayoutComponent } from './components/layout/layout.component';
import { DashboardComponent } from './components/dashboard/dashboard.component';
import { MastersComponent } from './components/masters/masters.component';
import { HolidayMasterComponent } from './components/masters/holiday-master.component';
import { AttendanceComponent } from './components/attendance/attendance.component';
import { ReportsComponent } from './components/reports/reports.component';
import { RolesComponent } from './components/roles/roles.component';
import { authGuard, adminGuard, adminOrManagerGuard, legacyWriteGuard } from './core/guards/auth.guard';
import { AuthService } from './core/services/auth.service';

export const routes: Routes = [
  {
    path: 'login',
    component: LoginComponent,
    title: 'Sign In — Union of Automobile Agents'
  },
  {
    path: '',
    component: LayoutComponent,
    canActivate: [authGuard],
    children: [
      {
        path: 'audit-logs',
        loadComponent: () => import('./components/audit-logs/audit-logs.component').then(m => m.AuditLogsComponent),
        canActivate: [adminGuard],
        title: 'Audit Logs'
      },
      {
        path: 'help',
        loadComponent: () => import('./components/help/help.component').then(m => m.HelpComponent),
        title: 'TimeAttendace Help'
      },
      {
        path: 'profile/password',
        canActivate: [legacyWriteGuard],
        loadComponent: () => import('./components/profile/change-password.component').then(m => m.ChangePasswordComponent),
        title: 'Change Password'
      },
      {
        path: 'profile',
        canActivate: [legacyWriteGuard],
        loadComponent: () => import('./components/profile/profile.component').then(m => m.ProfileComponent),
        title: 'My Profile'
      },
      {
        path: '',
        redirectTo: () => {
          const authService = inject(AuthService);
          return (authService.isAdmin() || authService.isManager()) ? 'dashboard' : 'leave';
        },
        pathMatch: 'full'
      },
      {
        path: 'dashboard',
        component: DashboardComponent,
        canActivate: [adminOrManagerGuard],
        title: 'Dashboard — Union of Automobile Agents'
      },
      {
        path: 'masters',
        component: MastersComponent,
        canActivate: [adminGuard],
        title: 'Master Setup — Union of Automobile Agents'
      },
      {
        path: 'holiday-master',
        component: HolidayMasterComponent,
        canActivate: [adminGuard],
        title: 'Holiday Master'
      },
      {
        path: 'users',
        component: RolesComponent,
        canActivate: [adminGuard, legacyWriteGuard],
        title: 'User Management'
      },
      {
        path: 'roles',
        redirectTo: 'users',
        pathMatch: 'full'
      },
      {
        path: 'assign-role',
        redirectTo: 'users',
        pathMatch: 'full'
      },
      {
        path: 'punch-corrections',
        loadComponent: () => import('./components/attendance/punch-corrections.component').then(m => m.PunchCorrectionsComponent),
        title: 'Punch Correction Requests'
      },
      {
        path: 'attendance-outages',
        loadComponent: () => import('./components/attendance/attendance-outages.component').then(m => m.AttendanceOutagesComponent),
        canActivate: [adminGuard],
        title: 'Attendance Outages'
      },
      {
        path: 'attendance',
        component: AttendanceComponent,
        canActivate: [adminOrManagerGuard, legacyWriteGuard],
        title: 'Time Attendance — Union of Automobile Agents'
      },
      {
        path: 'leave',
        loadComponent: () => import('./components/leave/leave.component').then(m => m.LeaveComponent),
        title: 'Leave Administration — Union of Automobile Agents'
      },
      {
        path: 'leave-workflow',
        loadComponent: () => import('./components/leave/leave-workflow.component')
          .then(module => module.LeaveWorkflowComponent),
        canActivate: [adminGuard],
        title: 'Leave Approval Hierarchy'
      },
      {
        path: 'attendance-exceptions',
        loadComponent: () => import('./components/review/attendance-exceptions.component').then(m => m.AttendanceExceptionsComponent),
        canActivate: [adminOrManagerGuard],
      },
      {
        path: 'approval-cover',
        loadComponent: () => import('./components/review/approval-cover.component').then(m => m.ApprovalCoverComponent),
        canActivate: [adminGuard],
        title: 'Approval Reminders & Delegation'
      },
      {
        path: 'month-signoff',
        loadComponent: () => import('./components/review/month-signoff.component').then(m => m.MonthSignoffComponent),
        canActivate: [adminGuard],
        title: 'Monthly Attendance Sign-off'
      },
      {
        path: 'bulk-setup',
        loadComponent: () => import('./components/review/bulk-setup.component').then(m => m.BulkSetupComponent),
        canActivate: [adminGuard],
        title: 'Bulk Setup'
      },
      {
        path: 'leave-statement',
        loadComponent: () => import('./components/review/leave-statement.component').then(m => m.LeaveStatementComponent),
        title: 'Employee Leave Statement'
      },
      {
        path: 'team-calendar',
        loadComponent: () => import('./components/review/team-calendar.component').then(m => m.TeamCalendarComponent),
        title: 'Team Leave Calendar'
      },
      {
        path: 'accrual-monitor',
        loadComponent: () => import('./components/review/accrual-monitor.component').then(m => m.AccrualMonitorComponent),
        canActivate: [adminGuard],
        title: 'Accrual Monitoring'
      },
      {
        path: 'year-end-leave',
        loadComponent: () => import('./components/review/year-end-leave.component').then(m => m.YearEndLeaveComponent),
        canActivate: [adminGuard],
      },
      {
        path: 'reports',
        component: ReportsComponent,
        title: 'Attendance Reports — Union of Automobile Agents'
      }
    ]
  },
  {
    path: '**',
    redirectTo: () => {
      const authService = inject(AuthService);
      return (authService.isAdmin() || authService.isManager()) ? 'dashboard' : 'leave';
    }
  }
];

