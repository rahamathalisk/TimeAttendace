# TimeAttendace database release

The source dump reports MySQL 8.0.43. The release was exercised against a local MySQL 8.4.13 restore. Rehearse on staging with the production server version and service account before the cutover. Use the scripts with the target schema selected. The supplied production dump is test input and is never part of the release.

## Apply the release

1. Take a restorable backup with routines and views. Pause writes and scheduled jobs during the cutover to keep the backup and release checks comparable.
2. Check the target database name and run these read-only queries. Investigate duplicate attendance summaries before recalculating the affected dates.

   ```sql
   SELECT DATABASE(), VERSION(), @@lower_case_table_names;
   SELECT EmpSeq, TrntDate, COUNT(*) FROM ta_time_attend_summry
   GROUP BY EmpSeq, TrntDate HAVING COUNT(*) > 1;
   SELECT ROUTINE_NAME, SECURITY_TYPE FROM information_schema.routines
   WHERE ROUTINE_SCHEMA = DATABASE()
     AND ROUTINE_NAME IN ('tap_attendsummry1', 'tap_attendsummry2', 'tap_attendsummry1_release');
   ```

3. Run [01-schema-and-leave.sql](01-schema-and-leave.sql) with a database migration account and stop on the first error. MySQL DDL commits separately. Re-run the script after resolving an error. It creates the five leave tables, adds three nullable fields to legacy tables, and widens the legacy shift work-hours field while preserving its nullability and default. It leaves existing leave catalog entries in place. Confirm the seeded Annual Leave and Unpaid Leave settings against your approved leave policy before opening enrollment.
4. The dump already contains both legacy routines. Use [02-restore-missing-attendance-routines.sql](02-restore-missing-attendance-routines.sql) only if the target is missing either one. It creates missing routines as the executing owner, and existing routine definitions remain available. MySQL 8.0.29 or newer is required for this script and the next one.
5. Attendance reports calculate on demand. The backend account needs read access to the employee, shift and shift history, punch, adjustment, leave, and lookup tables. [03-attendance-release-routine.sql](03-attendance-release-routine.sql) remains available for older deployments. The current app does not call it or write to the legacy summary table.
6. Apply the hierarchy and holiday migrations below before starting the updated app. The app starts with Hibernate DDL disabled. Automatic leave accrual is disabled until configured. Verify a manual accrual before enabling `LEAVE_ACCRUAL_MONTHLY_CRON` or `LEAVE_ACCRUAL_DAILY_CRON` for leave balances. Both schedules use Asia/Kuwait.

### Leave approval hierarchy

Run [04-leave-approval-workflow.sql](04-leave-approval-workflow.sql) before deploying the app version with **Master Setup → Leave Approval Hierarchy**. Give the app account read and write access to the two new workflow tables. The migration creates empty tables and does not rewrite existing leave applications or balances.

Administrators can assign ordered managers and administrators to each employee. Each leave or resumption submission records the hierarchy in effect at submission time. Only the current approver sees the routed request in their approval inbox and can approve or reject it. Leave balances change on final approval or rejection as before. Requests submitted without a configured hierarchy, including existing pending requests, use the shared approval inbox.

### Holiday Master

Run [05-holiday-master.sql](05-holiday-master.sql) and give the app account read and write access to `ta_holiday`. Admins can maintain company-wide holidays under **Master Setup → Holiday Master**. Registered holidays appear in Detail reports and carry no shortage. New leave calculations exclude Fridays and registered holidays once per date. Existing leave charges are retained unless the normal resumption or balance-adjustment workflow changes them.

### Sign-in sessions

Run [06-auth-sessions.sql](06-auth-sessions.sql) before starting the updated app. Grant the app account `SELECT`, `INSERT` and `DELETE` on `ta_auth_session`. Users must sign in again after deployment so the app can register their sessions. Existing accounts and passwords stay in place.

Run [07-user-profile.sql](07-user-profile.sql) before deploying My Profile. Grant the app account `SELECT`, `INSERT`, `UPDATE` and `DELETE` on `ta_user_profile_photo`. The migration creates storage for account avatars and leaves existing accounts and employee photos intact.

### Manual change audit

Run [08-manual-audit.sql](08-manual-audit.sql) before deploying manual auditing. Grant the app account `INSERT` and `SELECT` on `ta_manual_audit`. Grant database read access only to authorized audit readers. The in-app Audit Logs page is restricted to administrators. The app records successful changes with the signed-in user, UTC time, record key, before and after values where applicable, and any supplied reason. Existing business logs remain available. The table tracks changes made through the app after deployment.

### Attendance outages

Run [09-attendance-outage.sql](09-attendance-outage.sql) before deploying the outage page and updated TA reports. Grant the app account `SELECT`, `INSERT`, `UPDATE` and `DELETE` on `ta_attendance_outage`. The migration adds one empty table. It leaves existing attendance rows untouched.

Under **Time Attendance → Attendance Outages**, an admin can record an outage for all employees or one employee. An employee-specific entry takes precedence over an all-employee entry for the same date. Both TA report types show affected rows with zero shortage and the saved remarks. Editing or removing the outage applies on the next report run. Audit Logs records each change.

### Monthly Annual Leave accrual

Apply [10-leave-accrual-rate.sql](10-leave-accrual-rate.sql) before deploying the rate and schedule controls. It defaults the monthly credit to 2.50 days and creates a table for the last completed automatic run. Grant the app account `UPDATE` on `ta_leave_type` and `SELECT`, `INSERT`, and `UPDATE` on `ta_leave_accrual_schedule`.

Annual Leave uses opening balance plus credited accrual, less used and pending days. The annual entitlement is displayed as a reference. Existing balance fields and accrual logs are preserved. Verify imported opening balances and any prior adjustments before enabling the schedule.

Set `LEAVE_ACCRUAL_MONTHLY_CRON=0 15 0 1 * *` to post the current month on the first day at 00:15 Kuwait time. Leave the value unset to disable the schedule. An administrator can select a missed month under **Leave Tracking & Balances**. A late posting updates the selected year's record. If a later year's opening balance already exists, reconcile it separately when appropriate. Review opening balances before posting any month that may already be included.

The admin page shows the next configured trigger and last completed automatic run. Saving a different rate affects future postings, including missed months first posted after the change. Previously posted months retain their original credit.

### Employee punch correction requests

Apply [12-punch-correction-requests.sql](12-punch-correction-requests.sql) before deploying the request screen and updated TA reports. Grant the app account `SELECT`, `INSERT` and `UPDATE` on `ta_punch_correction_request`. The migration creates an empty table and preserves existing punches.

Employees request a missing IN or OUT for their own employee record. Managers review requests in their current department, and administrators can review across departments. Reviewers cannot approve or reject their own requests. Approval posts an adjustment in the same transaction as the approval decision. Audit Logs records submission, approval and rejection. Detail and Shortage reports mark approved corrections while the associated adjustment is active.

### Shared production schema

For the shared-tadb profile, apply only 09-attendance-outage.sql, 12-punch-correction-requests.sql, and 13-shared-tadb-accrual.sql to an existing portal installation. These add four portal-owned tables and preserve existing table definitions and rows. Give the portal account insert, update, and delete access to outages, insert and update access to requests and accrual settings, and read access to the four tables.

In shared mode, approved corrections contribute to portal reports from the request table. Legacy attendance and mobile history keep using their existing data. Monthly rate overrides use ta_portal_leave_accrual_rate. Password changes and OTP resets are disabled in this profile because both update legacy accounts.

### Shared Employee Master and Master Setup

After testing an isolated copy and taking a fresh production backup, apply [14-shared-master-grants.sql](14-shared-master-grants.sql) to the existing shared portal account before activating the package. The grants allow administrators to manage employee and master records through the portal. The deployment requires no schema migration.

Deleting a shared employee marks the employee inactive and keeps their employee number, shifts and attendance history. Referenced companies, departments, locations and lookup entries cannot be deleted. Parameter types can be deleted after their entries have been removed.

Manage portal location coordinates and radius in **Master Setup → Locations**. Department assignments use **Department Locations**. The shared deployment retains the legacy GPS Pins table and uses it only to protect referenced locations and departments from deletion. Consolidation requires no data migration.

## Verify and roll back

- Confirm the leave tables, both seeded leave codes, and the preserved legacy routine definitions. Compare row counts and checksums for pre-existing columns against the backup before enabling writes. Use a fixture account on staging to exercise leave approval, resumption, accrual, and cancellation.
- Compare Detail and Shortage reports and exports for staging dates with known punches. Check split shifts, approved leave, corrections and shortages. Reports use Friday and Saturday as weekly days off and group punches by their recorded transaction date. Review site-specific holiday and overnight punch rules before relying on shortage totals for payroll.
- If an external scheduler still calls a legacy attendance procedure, disable it at the scheduler before cutover if its summary writes are no longer required.
- For an application rollback, redeploy the previous app and restore its attendance configuration. Leave the additive tables and columns in place to retain data collected after cutover. For a data rollback, use the verified backup with a plan to preserve post-cutover writes.
