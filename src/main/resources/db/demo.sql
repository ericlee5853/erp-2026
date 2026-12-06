INSERT INTO department VALUES (1,'경영지원부'),(2,'총무부'),(3,'회계부');
INSERT INTO team VALUES (1,1,'인사팀'),(2,2,'총무팀'),(3,3,'회계팀');
INSERT INTO job_grade VALUES (1,'사원'),(2,'대리'),(3,'과장');
INSERT INTO job_title VALUES (1,'팀장'),(2,'팀원');
INSERT INTO role_assignment_rule(role_id,title_id) VALUES (3,1);
INSERT INTO role_assignment_rule(role_id,department_id) VALUES (4,2),(5,3);
INSERT INTO employee VALUES
(1,'20232804','demo','홍준서',1,1,3,1,NULL,true),
(2,'20202020','demo','김김김',3,3,1,2,NULL,true),
(3,'20210002','demo','박박박',2,2,2,2,NULL,true),
(4,'20220005','demo','최최최',3,3,3,1,NULL,true);
INSERT INTO system_admin VALUES (1,1);
INSERT INTO leave_type VALUES (1,'연차',true),(2,'병가',false);
INSERT INTO item VALUES (1,'A4 용지','사무용품',5000,20,5),(2,'볼펜','필기구',1000,2,3);
