-- Optional example for an empty database after roles.sql. Set HR_TEAM_ID=1.
START TRANSACTION;
INSERT INTO department VALUES (1,'경영지원부'),(2,'총무부'),(3,'회계부');
INSERT INTO team VALUES (1,1,'인사팀'),(2,2,'총무팀'),(3,3,'회계팀');
INSERT INTO job_grade VALUES (1,'사원'),(2,'대리'),(3,'과장');
INSERT INTO job_title VALUES (1,'팀장'),(2,'팀원');
INSERT INTO role_assignment_rule(role_id,title_id) VALUES (3,1);
INSERT INTO role_assignment_rule(role_id,department_id) VALUES (4,2),(5,3);
INSERT INTO leave_type VALUES (1,'연차',TRUE),(2,'병가',FALSE),(3,'공가',FALSE);
COMMIT;
