-- Optional restore for databases missing either routine (MySQL 8.0.29+).
-- Existing routines and their security context are preserved. Run as the intended routine owner.
-- Original calculation bodies from the supplied MySQL 8.0.43 dump.
SET @ta_previous_sql_mode = @@SESSION.sql_mode;
SET SESSION sql_mode = 'ONLY_FULL_GROUP_BY,STRICT_TRANS_TABLES,NO_ZERO_IN_DATE,NO_ZERO_DATE,ERROR_FOR_DIVISION_BY_ZERO,NO_ENGINE_SUBSTITUTION';
DELIMITER ;;
CREATE PROCEDURE IF NOT EXISTS `tap_attendsummry2`(PempSeq Int,PTrntdate date)
BEGIN
   DECLARE  exit_loop      BOOLEAN;
DECLARE  VTrntdate      DATE;
DECLARE  VINTIME        DATETIME;
DECLARE  VOUTTIME       DATETIME;
DECLARE  VGRACEINTIME     INT;
DECLARE  VGRACEOUTIME     INT;
DECLARE  VTOTATTENDHOURS  INT;
DECLARE  VCREBY VARCHAR(15);
declare  VtrntTime        datetime;
declare  vtrnttype        varchar(3);
declare  vempno           varchar(9);
declare  vempseq          int;
declare  vcount           int;
declare  vmaxinoutime     datetime;
declare  vshift1code      int;
declare  vshift2code      int;
declare  vtime01inTime    datetime;
declare  vtime01outTime   datetime;
declare  vtime02InTime    datetime;
declare  vtime02OutTime   datetime;

declare  vShift1from      datetime;
declare  vShift1To        datetime;
declare  vShift2from      datetime;
declare  vShift2To        datetime;
declare  vtotWorkHours    int;
declare  vtotWorkMinutes   int;
declare  vtotWork          int;
DECLARE C1 CURSOR FOR
        SELECT a.trnt_dt,
               a.trnt_time,
               a.trnt_type,
               a.empno,
               a.Empseq,
               s.shiftcode1,
               s.shift1from,
               s.shift1to,
               s.shiftcode2,
               s.shift2from,
               s.shift2To
        FROM   ta_time_attend_data A,
               ta_shift S
        WHERE  DATE(TRNT_DT) =PTrntdate
        AND    S.EMPSEQ=A.EMPSEQ
        AND    S.Empseq=PempSeq
        order by empseq,trnt_time asc;
DECLARE CONTINUE HANDLER FOR NOT FOUND SET exit_loop = TRUE;
SET VCREBY ='AttenDSummry';
   OPEN C1 ;
     -- start looping
   Attendance_loop: LOOP
     SET vtime01inTime =NULL;
     SET vtime01outTime=NULL;
     SET vtime02outTimE=NULL;
     SET vtime02InTime =NULL;
     SET vtotWorkHours =0;
     SET vtotWorkMinutes=0;
     SET vtotWork       =0;
    FETCH C1 INTO  VTrntdate,VtrntTime,vtrnttype,vempno,vempseq,vshift1code,vShift1from,vShift1To,vshift2code,vShift2from,vShift2To;

    -- Calculate No of standared hours from shift
      set vtotWorkHours= ifnull(timediff(DATE_FORMAT(vShift1To, "%T"),DATE_FORMAT(VShift1from, "%T")),0)+iFnull(timediff(DATE_FORMAT(vShift2To, "%T"),DATE_FORMAT(vShift2from, "%T")),0);
      -- select vtotWorkHours;
      set vtotWorkMinutes=minute (ifnull(timediff(DATE_FORMAT(vShift1To, "%T"),DATE_FORMAT(VShift1from, "%T")),0))+minute(iFnull(timediff(DATE_FORMAT(vShift2To, "%T"),DATE_FORMAT(vShift2from, "%T")),0));
      -- select vtotWorkMinutes;
      set  vtotWork=(vtotWorkHours*60)+vtotWorkMinutes;
    -- Straight shift
      IF vshift1code IS NOT NULL AND vshift2CODE IS NULL THEN
           if  vtrnttype=1 then
            Set vtime01inTime=VtrntTime;
           else
            Set vtime01outTime=VtrntTime;
           end if;
      END IF;
      IF vshift1code IS NOT NULL AND vshift2CODE IS NOT NULL THEN
          IF VCOUNT=1 and vtrnttype=1 THEN
            Set vtime01inTime=VtrntTime;
          END IF;
          -- Before second shift
          IF  vtrnttype=2 and   DATE_FORMAT(VtrntTime, "%T") <=  DATE_FORMAT(vShift2from,"%T") then
            set vtime01outTime=VtrntTime;
          END IF;
           IF  vtrnttype=1 and   DATE_FORMAT(VtrntTime, "%T") <=  DATE_FORMAT(vShift2from,"%T") then
            set vtime02InTime=VtrntTime;
           END IF;
            IF  vtrnttype=2 and   DATE_FORMAT(VtrntTime, "%T") >=  DATE_FORMAT(vShift2tO,"%T") then
            set vtime01outTime=VtrntTime;
           END IF;
      END IF;

             UPDATE ta_time_attend_summry
SET
    Time01Intime = CASE
        WHEN vtime01InTime IS NOT NULL THEN vtime01InTime
        ELSE Time01Intime
    END,
    Time01OutTime = CASE
        WHEN vtime01OutTime IS NOT NULL THEN vtime01OutTime
        ELSE Time01OutTime
    END,
    Time02Intime = CASE
        WHEN vtime02InTime IS NOT NULL THEN vtime02InTime
        ELSE Time02Intime
    END,
    Time02OutTime = CASE
        WHEN vtime02OutTime IS NOT NULL THEN vtime02OutTime
        ELSE Time02OutTime
    END,
    Time01shiftfrom = vShift1from,
    Time01ShiftTo = Vshift1to,
    Time02Shiftfrom = Vshift2from,
    Time02Shiftto = vShift2To,
    TotWorkHours = vtotWork
WHERE
    empseq = vempseq
        AND DATE(TrntDate) = VTrntdate;
     IF exit_loop ThEN
         CLOSE C1;
         LEAVE Attendance_loop;
     END IF;
   END LOOP Attendance_loop;
   commit;
END ;;
CREATE PROCEDURE IF NOT EXISTS `tap_attendsummry1`(P_TRNT_DATE date)
BEGIN
 DECLARE  exit_loop      BOOLEAN;
DECLARE  VTrntdate      DATE;
DECLARE  vempno         varchar(25);
DECLARE  Vempseq         int;
DECLARE  VCREBY VARCHAR(15);
declare  VtrntTime        datetime;
declare  Vtrntdtfrom      date;
declare  vtrntdtto        date;
declare  vpermissionhours int;
declare  voutdutyHours    int;
DECLARE C1 CURSOR FOR
        SELECT a.empno,
               a.Empseq
        FROM   ta_employee A
        WHERE  Status='A';
DECLARE CONTINUE HANDLER FOR NOT FOUND SET exit_loop = TRUE;
SET  VCREBY ='AttenDSummry';
SET  VTrntdate =P_TRNT_DATE;
   OPEN C1 ;
     -- start looping
   Employee_loop: LOOP
  FETCH C1 INTO  vempno,vempseq;
           set voutdutyHours=0;
           set  vpermissionhours=0;

            DELETE FROM ta_time_attend_summry
WHERE
    EMPSEQ = vempseq
    AND TrntDate = P_TRNT_DATE;

            SELECT
    SUM(TIMESTAMPDIFF(MINUTE,
        Work_Start_time,
        Work_end_time))
INTO vpermissionhours FROM
    ta_time_attend_entry
WHERE
    trnt_type = 'P'
        AND trnt_dt = P_TRNT_DATE
        AND EMPSEQ = vempseq
        AND status <> 'D';

    SELECT
    SUM(TIMESTAMPDIFF(MINUTE,
        Work_Start_time,
        Work_end_time))
INTO voutdutyHours FROM
    ta_time_attend_entry
WHERE
    trnt_type = 'C'
        AND trnt_dt = P_TRNT_DATE
        AND EMPSEQ = vempseq
        AND status <> 'D';

           INSERT INTO ta_time_attend_summry (cntrycd  ,Trntdate     ,Empseq , EmpNo    ,  credate       , creby   ,permissionHours   , OutDutyHours)
                                    VALUES   (1        ,VTrntdate   ,vempseq ,vempno   ,SYSDATE()       , VCREBY   ,vpermissionhours  ,voutdutyHours);
          call tap_attendsummry2 (vempseq,VTrntdate);
            UPDATE ta_time_attend_summry
            SET Time01AttendHours = TIMESTAMPDIFF(MINUTE,Time01Intime,Time01OutTime),
                Time02AttendHours = TIMESTAMPDIFF(MINUTE,Time02Intime,Time02OutTime),
                TotAttendhours = IFNULL(Time01AttendHours, 0) + IFNULL(Time02AttendHours, 0)+ IFNULL(vpermissionhours, 0)+ IFNULL(voutdutyHours, 0)
            WHERE Trntdate = P_TRNT_DATE
             AND   empseq  = vempseq;
     IF exit_loop ThEN
         CLOSE C1;
         LEAVE Employee_loop;
     END IF;
   END LOOP Employee_loop;
END ;;
DELIMITER ;
SET SESSION sql_mode = @ta_previous_sql_mode;
