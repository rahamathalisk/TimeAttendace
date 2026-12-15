# TimeAttendace database release

The source dump reports MySQL 8.0.43. The release was exercised against a local MySQL 8.4.13 restore. Rehearse on staging with the production server version and service account before the cutover. Use the scripts with the target schema selected. The supplied production dump is test input and is never part of the release.

Use the numbered scripts in this directory for a standalone deployment. For a portal sharing the legacy database, first read [Shared production schema](#shared-production-schema). The shared-only scripts live in the shared subdirectory. Never execute every file recursively.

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

Administrators can assign ordered managers and administrators to each employee. Each leave or resumption submission records the hierarchy in effect at submission time. Only the current approver sees the routed request in their approval inbox and can approve or reject it. Leave balances change on final approval or rejection as before. With migration 16 and the matching app, requests without steps, including older pending requests, go to independent administrators. An employee cannot decide their own leave or resumption. Configure an independent approver in advance for administrators who would otherwise have no reviewer.

### Holiday Master

Run [05-holiday-master.sql](05-holiday-master.sql) and give the app account read and write access to `ta_holiday`. Admins can maintain company-wide holidays under **Master Setup → Holiday Master**. Registered holidays appear in Detail reports and carry no shortage. New leave calculations exclude Fridays and registered holidays once per date. Existing leave charges are retained unless the normal resumption or balance-adjustment workflow changes them.

### Sign-in sessions

Run [06-auth-sessions.sql](06-auth-sessions.sql) before starting the updated app. Grant the app account `SELECT`, `INSERT`, `UPDATE` and `DELETE` on `ta_auth_session`. Authenticated requests extend the idle window (default 15 minutes via `SESSION_IDLE_TIMEOUT_MS`) up to the sign-in deadline (default 4 hours via `JWT_EXPIRATION_MS`). Update any existing 24-hour environment override when deploying. Users must sign in again after deployment so the app can register their sessions. Existing accounts and passwords stay in place.

Run [07-user-profile.sql](07-user-profile.sql) before deploying My Profile. Grant the app account `SELECT`, `INSERT`, `UPDATE` and `DELETE` on `ta_user_profile_photo`. The migration creates storage for account avatars and leaves existing accounts and employee photos intact.

### Manual change audit

Run [08-manual-audit.sql](08-manual-audit.sql) before deploying manual auditing. Grant the app account `INSERT` and `SELECT` on `ta_manual_audit`. Grant database read access only to authorized audit readers. The in-app Audit Logs page is restricted to administrators. The app records successful changes with the signed-in user, UTC time, record key, before and after values where applicable, and any supplied reason. Existing business logs remain available. The table tracks changes made through the app after deployment.

### Attendance outages

Run [09-attendance-outage.sql](09-attendance-outage.sql) before deploying the outage page and updated TA reports. Grant the app account `SELECT`, `INSERT`, `UPDATE` and `DELETE` on `ta_attendance_outage`. The migration adds one empty table. It leaves existing attendance rows untouched.

Under **Time Attendance → Attendance Outages**, an admin can record an outage for all employees or one employee. An employee-specific entry takes precedence over an all-employee entry for the same date. Both TA report types show affected rows with zero shortage and the saved remarks. Editing or removing the outage applies on the next report run. Audit Logs records each change.

### Monthly Annual Leave accrual

Apply [10-leave-accrual-rate.sql](10-leave-accrual-rate.sql) before deploying the rate and schedule controls. It defaults the monthly credit to 2.50 days and creates a table for the last completed automatic run. Grant the app account `UPDATE` on `ta_leave_type` and `SELECT`, `INSERT`, and `UPDATE` on `ta_leave_accrual_schedule`.

Annual Leave uses opening balance plus credited accrual, less used and pending days. The annual entitlement is displayed as a reference. Existing balance fields and accrual logs are preserved. Verify imported opening balances and any prior adjustments before enabling the schedule.

Set `LEAVE_ACCRUAL_MONTHLY_CRON=0 15 0 1 * *` to post the current month on the first day at 00:15 Kuwait time. Leave the value unset to disable the schedule. An administrator can select a missed month under **Leave Tracking & Balances**. A late posting updates the selected year's record. The app updates subsequent system-generated Annual Leave openings. Review imported or manually changed openings separately. Review opening balances before posting any month that may already be included.

The admin page shows the next configured trigger and last completed automatic run. Saving a different rate affects future postings, including missed months first posted after the change. Previously posted months retain their original credit.

### Mobile punch access

Apply [11-mobile-punch-control.sql](11-mobile-punch-control.sql) before deploying **Stop punches** and **Resume punches** under Registered Devices. The migration needs `TRIGGER` permission on `ta_time_attend_data`. The trigger definer needs read access to `ta_employee` and `ta_mobile_punch_block`. Grant the app account `SELECT`, `INSERT`, and `DELETE` on `ta_mobile_punch_block`. Verify both mobile punch directions through the deployed mobile service after application.

The block is per employee and remains effective after device registration changes. Mobile inserts identified by `MOB_ATTEND` in `PROG_ID` or `CRE_PROG_ID` are rejected while blocked. The migration leaves previous punches untouched, and manual corrections still work. Audit Logs records each stop or resume action.

### Employee punch correction requests

Apply [12-punch-correction-requests.sql](12-punch-correction-requests.sql) before deploying the request screen and updated TA reports. Grant the app account `SELECT`, `INSERT` and `UPDATE` on `ta_punch_correction_request`. The migration creates an empty table and preserves existing punches.

Employees request a missing IN or OUT for their own employee record. Managers review requests in their current department, and administrators can review across departments. Reviewers cannot approve or reject their own requests. Approval posts an adjustment in the same transaction as the approval decision. Audit Logs records submission, approval and rejection. Detail and Shortage reports mark approved corrections while the associated adjustment is active.

### Kuwait private-sector leave catalog

Apply [13-kuwait-leave-parameter-catalog.sql](13-kuwait-leave-parameter-catalog.sql) after migration 10 using a UTF-8 MySQL connection. It adds missing leave policies and **Master Setup → Parameter Types → Leave Type (LVTY)** entries. Existing policy IDs, parameter rows, applications, balances, and accrual rates stay in place.

In **Master Setup → Parameters**, select **Leave Type (LVTY)**. The description and Arabic name appear in Apply Leave when the master entry and linked policy are active. **Leave Policy Code** links the entry to its existing policy in `ta_leave_type`. Deactivating a parameter removes it from new applications while retaining its reference on past requests. Annual Leave still uses the existing balance and accrual rules.

The catalog covers the day-based categories in the [Kuwait private-sector labour law](https://www.manpower.gov.kw/docs/LaborLaw/Labor_Law_Eng.pdf), with additional maternity categories from the [Child Rights Law](https://www.nspc.org.kw/uploads/2024-Sep-30--03--39--07pm-7TA1E-Law%20No.%20%7B21%20%202015%29%20on%20the%20Protection%20of%20Children%27s%20Rights.pdf#page=48) and the [disability law](https://www.pada.gov.kw/en/authority-law/law-enforcement-article-no-7). HR reviews eligibility, supporting documents, case-specific limits and pay bands during approval. The new policies have no automatic accrual, and the existing attendance day-count rules still apply. Public holidays are managed in Holiday Master. The substitute day option is for approved time off earned by working on a public holiday.

### Approved leave types and request form

Apply [14-leave-request-form.sql](14-leave-request-form.sql) after migration 13. It activates the six types in the approved company catalog and deactivates the other Kuwait entries while retaining their IDs and history. Grant the app account `SELECT` and `INSERT` on `ta_leave_request_details`. The new table stores optional contact and extension details plus one attachment per request. The application serves these files through the same access check as the leave record.

Annual Leave retains the existing accrual and available-balance calculation. The other active types use the configured yearly limits. Pending and approved Hajj requests count toward the once-in-service check. The request preview estimates the last working day and expected return using the attendance calendar and shows the current balance for the selected leave year.

### Friday credits and request balance history

Apply [15-leave-balance-movements.sql](15-leave-balance-movements.sql) before deploying. Grant the app account `SELECT` and `INSERT` on `ta_leave_balance_movement`. It creates an empty table and makes no changes to existing requests or balances.

New full-day requests temporarily hold one day for each Friday between the leave dates, inclusive. The existing net requested day count continues to exclude Fridays and registered holidays. Leave approval moves held days from pending to used. Final resumption approval releases the Friday hold and applies any early- or late-return adjustment. A rejection or withdrawal of the leave releases its pending hold. Requests submitted before this migration keep their original Friday treatment. Their movement history starts with their first recorded balance action after deployment.

Leave Tracking & Balances shows before and after values for request movements. Its accrual and setup log continues to show monthly accrual, initial setup and manual adjustments. Before an application rollback, reconcile outstanding Friday holds because earlier app versions do not read this movement table.

### Balance integrity, shift history and punch reversals

After migration 15, stop application writes and scheduled jobs, verify a restorable backup, and apply [16-balance-and-punch-integrity.sql](16-balance-and-punch-integrity.sql) with a migration account on the intended database. Allow time for the MySQL generated-column/index rebuild. Deploy the matching backend and frontend together. The runtime account needs read and write access to balances, correction requests, accrual logs and audit records, plus `SELECT` and `INSERT` on `ta_shift_log`. It does not need DDL access.

- Confirm `AUTO_CARRY` and `ROW_VERSION` on `ta_leave_balance` and `reversed_at_utc` and the revised `active_request` expression on `ta_punch_correction_request`. Existing openings default to manual control. The migration does not rewrite employee amounts or infer historical corrections.
- Run the [read-only review queries](../checks/16-review-existing-records.sql) to list opening differences, outstanding Friday holds and approved corrections with no active adjustment. An outstanding hold can be legitimate while a return is pending.
- In **Leave Tracking & Balances**, compare the previous year's closing balance with the opening balance in the editor. For an existing difference, verify outstanding leave and Friday holds, select **Use as opening balance** only after review, add an audit note and confirm. New automatic annual openings follow changes in prior years until a manually set opening. Check the signed carry-forward log entry. Fixed annual allowances reset by year.
- Check historical shifts before and after an effective date and a removal. Deleting an approved correction's adjustment records a reversal and allows a replacement. Review any missing adjustments from before migration separately.
- Before rolling back the app, review post-cutover reversals, carry-forward adjustments and dated shift removals. Older versions cannot interpret those records reliably. Retain the backup and the audit trail.

### Phase 4 leave statements, team calendar and accrual monitoring

For both deployment profiles, apply [17-leave-monitoring.sql](17-leave-monitoring.sql) after migration 16 and before starting the matching application. Use a verified backup and pause automatic accrual during deployment. Check the selected database first. Grant the runtime account `SELECT` and `INSERT` on `ta_leave_accrual_run` and `SELECT`, `INSERT` and `UPDATE` on `ta_leave_staffing`. Migration 17 creates two empty tables without changing existing balances, requests or logs. Verify both definitions if either table already exists.

- Sign in as an employee and reconcile a statement with Leave Tracking & Balances. The starting balance is inferred from recorded changes and the current available balance for the year. Earlier requests may lack individual decisions and timestamps.
- Check the department calendar and an assigned approval. Staffing warnings are advisory. The default minimum is one employee. Administrators can set zero to disable low staffing warnings.
- Open Accrual Monitoring as an administrator. Verify the rate, schedule and outstanding employees. Check historical months against the imported opening balances first. Missing logs alone do not establish that a credit is owed. Do not post credits as a deployment test.
- Resume the configured schedule on one application instance after verification. Run attempts are recorded from deployment onward. Check server logs if the database is unavailable. To roll back the app, pause jobs, keep both new tables and inspect credits already posted before enabling the previous version.

### Phase 5 approval delegation, attendance sign-off and Excel import

After 17, rehearse [18-approval-cover-and-month-review.sql](18-approval-cover-and-month-review.sql) on a verified restore. Pause writes and scheduled jobs for cutover. Check that the deployment account is connected to the intended schema. The script creates two tables without rewriting existing tables. Compare existing data and object definitions after applying it. Grant the app account `SELECT`, `INSERT` and `UPDATE` on both `ta_approval_cover` and `ta_month_review`, in addition to existing application privileges. Deploy frontend and backend together.

- Verify an assigned pending leave and resumption in the current approver's inbox. Reminders appear on the dashboard and inbox when refreshed. The overdue threshold is 24 hours. Legacy tasks use the original request timestamp or resumption update time as an estimate. Delegation covers one level and inclusive Kuwait dates. Unrouted approvals retain the existing independent administrator fallback. Audit Logs record reminders, assignments and revocations.
- Monthly sign-off records the live report fingerprint, reviewer, reason and export reference. A later change invalidates the signed export. Reopen and review again. Archive the approved Excel file separately if a historical copy is needed. The portal does not store daily calculations or freeze source records.
- Bulk Setup accepts the provided single-sheet XLSX templates for up to 200 employees. Import one category per file. Existing openings and subsequent automatic balances are protected. Check all previews and verify the resulting audit entries on a copy before production use. Existing shift and workflow rules still apply.
- Before a rollback revoke active and future delegations and review approvals, sign-offs and imports. Keep both tables and the audit history. An older app has no delegation or export validity checks.

### Shared production schema

Set the Spring profile to `shared-tadb` only for a shared portal. Keep automatic accrual paused until verification finishes. Verify the deployed schema and select only the missing portal migrations on a restored copy first.

1. Confirm that the portal already has the baseline leave, workflow, holiday, session, audit and outage tables. Use [09-portal-leave-lock.sql](shared/09-portal-leave-lock.sql) and [13-shared-tadb-accrual.sql](shared/13-shared-tadb-accrual.sql) for portal locking and rate overrides. Give the runtime account SELECT, INSERT and UPDATE on those portal tables. Preserve legacy department column `ArDeptName`. Skip the standalone mobile trigger (11). Shared approvals use the correction request table directly.
2. Check [12-punch-correction-requests.sql](12-punch-correction-requests.sql) and the common leave catalog, request, movement, integrity, monitoring and review migrations 13–18 above. These are separate from the shared-only scripts with similar numbers. This version requires the current request fields, movement history, balance versions and correction reversal column. Review catalog changes with HR before applying 13 and 14. Do not run standalone legacy schema alterations against a shared database.
3. Review the schema and account names in [14-shared-master-grants.sql](shared/14-shared-master-grants.sql) before granting access. Keep `SHARED_EMPLOYEE_CHANGES=false` to disable Employee Master writes. With grants in place the shared profile allows admin master edits. Account changes, password resets and legacy attendance writes stay disabled.
4. Build with the target base path, configure the reverse proxy to forward its API under the same path, and set `AUTH_COOKIE_PATH` accordingly. Test sign-in, balance review, employee editing, punch corrections and live exports against a copy before release.

Deleting a shared employee marks the employee inactive and keeps their employee number, shifts and attendance history. Referenced companies, departments, locations and lookup entries cannot be deleted. Parameter types can be deleted after their entries have been removed.

Manage portal location coordinates and radius in **Master Setup → Locations**. Department assignments use **Department Locations**. The shared deployment retains the legacy GPS Pins table and uses it only to protect referenced locations and departments from deletion. Consolidation requires no data migration.

## Verify and roll back

- Confirm the leave tables, both seeded leave codes, and the preserved legacy routine definitions. Compare row counts and checksums for pre-existing columns against the backup before enabling writes. Use a fixture account on staging to exercise leave approval, resumption, accrual, and cancellation.
- Compare Detail and Shortage reports and exports for staging dates with known punches. Check split shifts, approved leave, corrections and shortages. Check Friday, Saturday, holidays and overnight shifts across month-end. Completed IN/OUT pairs exclude breaks. Approved permission or outside duty can offset shortage outside the shift. Overlapping time is counted once. IN grace affects the late indicator. An early OUT within grace reduces shortage without increasing attended hours.
- If an external scheduler still calls a legacy attendance procedure, disable it at the scheduler before cutover if its summary writes are no longer required.
- For an application rollback, redeploy the previous app and restore its attendance configuration. Leave the additive tables and columns in place to retain data collected after cutover. For a data rollback, use the verified backup with a plan to preserve post-cutover writes.
