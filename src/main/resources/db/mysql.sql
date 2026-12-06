CREATE TABLE department (
  department_id INT UNSIGNED NOT NULL AUTO_INCREMENT PRIMARY KEY,
  department_name VARCHAR(60) NOT NULL UNIQUE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE team (
  team_id INT UNSIGNED NOT NULL AUTO_INCREMENT PRIMARY KEY,
  department_id INT UNSIGNED NOT NULL,
  team_name VARCHAR(50) NOT NULL,
  UNIQUE (department_id, team_name),
  FOREIGN KEY (department_id) REFERENCES department(department_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE job_grade (
  grade_id INT UNSIGNED NOT NULL AUTO_INCREMENT PRIMARY KEY,
  grade_name VARCHAR(20) NOT NULL UNIQUE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE job_title (
  title_id INT UNSIGNED NOT NULL AUTO_INCREMENT PRIMARY KEY,
  title_name VARCHAR(40) NOT NULL UNIQUE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE employee (
  employee_id INT UNSIGNED NOT NULL AUTO_INCREMENT PRIMARY KEY,
  employee_number CHAR(8) NOT NULL UNIQUE,
  password_hash VARCHAR(255) NOT NULL,
  employee_name VARCHAR(80) NOT NULL,
  department_id INT UNSIGNED NOT NULL,
  team_id INT UNSIGNED,
  grade_id INT UNSIGNED NOT NULL,
  title_id INT UNSIGNED,
  phone VARCHAR(20),
  is_active BOOLEAN NOT NULL,
  FOREIGN KEY (department_id) REFERENCES department(department_id),
  FOREIGN KEY (team_id) REFERENCES team(team_id),
  FOREIGN KEY (grade_id) REFERENCES job_grade(grade_id),
  FOREIGN KEY (title_id) REFERENCES job_title(title_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE employee_salary (
  employee_id INT UNSIGNED NOT NULL PRIMARY KEY,
  annual_salary DECIMAL(15,0) NOT NULL,
  FOREIGN KEY (employee_id) REFERENCES employee(employee_id),
  CHECK (annual_salary>=0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE system_admin (
  slot_id TINYINT NOT NULL PRIMARY KEY,
  employee_id INT UNSIGNED NOT NULL UNIQUE,
  FOREIGN KEY (employee_id) REFERENCES employee(employee_id),
  CHECK (slot_id=1)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE app_permission (
  permission_id INT UNSIGNED NOT NULL AUTO_INCREMENT PRIMARY KEY,
  permission_code VARCHAR(80) NOT NULL UNIQUE,
  permission_name VARCHAR(80) NOT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE app_role (
  role_id INT UNSIGNED NOT NULL AUTO_INCREMENT PRIMARY KEY,
  role_code VARCHAR(60) NOT NULL UNIQUE,
  role_name VARCHAR(80) NOT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE role_permission (
  role_id INT UNSIGNED NOT NULL,
  permission_id INT UNSIGNED NOT NULL,
  scope_code VARCHAR(12) NOT NULL,
  PRIMARY KEY (role_id, permission_id, scope_code),
  FOREIGN KEY (role_id) REFERENCES app_role(role_id),
  FOREIGN KEY (permission_id) REFERENCES app_permission(permission_id),
  CHECK (scope_code IN ('SELF','TEAM','DEPARTMENT','ALL'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE role_assignment_rule (
  rule_id INT UNSIGNED NOT NULL AUTO_INCREMENT PRIMARY KEY,
  role_id INT UNSIGNED NOT NULL,
  department_id INT UNSIGNED,
  grade_id INT UNSIGNED,
  title_id INT UNSIGNED,
  FOREIGN KEY (role_id) REFERENCES app_role(role_id),
  FOREIGN KEY (department_id) REFERENCES department(department_id),
  FOREIGN KEY (grade_id) REFERENCES job_grade(grade_id),
  FOREIGN KEY (title_id) REFERENCES job_title(title_id),
  CHECK (department_id IS NOT NULL OR grade_id IS NOT NULL OR title_id IS NOT NULL)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE employee_permission_grant (
  grant_id INT UNSIGNED NOT NULL AUTO_INCREMENT PRIMARY KEY,
  employee_id INT UNSIGNED NOT NULL,
  permission_id INT UNSIGNED NOT NULL,
  scope_code VARCHAR(12) NOT NULL,
  granted_by INT UNSIGNED NOT NULL,
  granted_at DATETIME(6) NOT NULL,
  revoked_by INT UNSIGNED,
  revoked_at DATETIME(6),
  FOREIGN KEY (employee_id) REFERENCES employee(employee_id),
  FOREIGN KEY (permission_id) REFERENCES app_permission(permission_id),
  FOREIGN KEY (granted_by) REFERENCES employee(employee_id),
  FOREIGN KEY (revoked_by) REFERENCES employee(employee_id),
  CHECK (scope_code IN ('SELF','TEAM','DEPARTMENT','ALL'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE notice (
  notice_id INT UNSIGNED NOT NULL AUTO_INCREMENT PRIMARY KEY,
  author_id INT UNSIGNED NOT NULL,
  subject VARCHAR(200) NOT NULL,
  body TEXT NOT NULL,
  is_pinned BOOLEAN NOT NULL,
  view_count INT UNSIGNED NOT NULL,
  created_at DATETIME(6) NOT NULL,
  updated_at DATETIME(6) NOT NULL,
  FOREIGN KEY (author_id) REFERENCES employee(employee_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE leave_type (
  leave_type_id INT UNSIGNED NOT NULL AUTO_INCREMENT PRIMARY KEY,
  type_name VARCHAR(40) NOT NULL UNIQUE,
  uses_allowance BOOLEAN NOT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE leave_allowance (
  allowance_id INT UNSIGNED NOT NULL AUTO_INCREMENT PRIMARY KEY,
  employee_id INT UNSIGNED NOT NULL,
  period_start DATE NOT NULL,
  period_end DATE NOT NULL,
  granted_days SMALLINT UNSIGNED NOT NULL,
  FOREIGN KEY (employee_id) REFERENCES employee(employee_id),
  CHECK (period_end>=period_start)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE leave_request (
  leave_id INT UNSIGNED NOT NULL AUTO_INCREMENT PRIMARY KEY,
  employee_id INT UNSIGNED NOT NULL,
  leave_type_id INT UNSIGNED NOT NULL,
  start_date DATE NOT NULL,
  days INT NOT NULL,
  end_date DATE NOT NULL,
  reason VARCHAR(500) NOT NULL,
  status VARCHAR(12) NOT NULL,
  created_at DATETIME(6) NOT NULL,
  decided_by INT UNSIGNED,
  decided_at DATETIME(6),
  reject_reason VARCHAR(500),
  FOREIGN KEY (employee_id) REFERENCES employee(employee_id),
  FOREIGN KEY (leave_type_id) REFERENCES leave_type(leave_type_id),
  FOREIGN KEY (decided_by) REFERENCES employee(employee_id),
  CHECK (end_date>=start_date AND status IN ('PENDING','APPROVED','REJECTED'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE leave_charge (
  leave_id INT UNSIGNED NOT NULL,
  allowance_id INT UNSIGNED NOT NULL,
  charge_days SMALLINT UNSIGNED NOT NULL,
  PRIMARY KEY (leave_id, allowance_id),
  FOREIGN KEY (leave_id) REFERENCES leave_request(leave_id),
  FOREIGN KEY (allowance_id) REFERENCES leave_allowance(allowance_id),
  CHECK (charge_days>0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE item (
  item_id INT UNSIGNED NOT NULL AUTO_INCREMENT PRIMARY KEY,
  item_name VARCHAR(100) NOT NULL,
  category_name VARCHAR(60) NOT NULL,
  unit_price DECIMAL(15,0) NOT NULL,
  stock_qty INT UNSIGNED NOT NULL,
  reorder_level INT UNSIGNED NOT NULL,
  CHECK (unit_price>=0 AND stock_qty>=0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE asset_request (
  asset_request_id INT UNSIGNED NOT NULL AUTO_INCREMENT PRIMARY KEY,
  employee_id INT UNSIGNED NOT NULL,
  item_id INT UNSIGNED NOT NULL,
  quantity INT UNSIGNED NOT NULL,
  reason VARCHAR(500) NOT NULL,
  status VARCHAR(12) NOT NULL,
  created_at DATETIME(6) NOT NULL,
  decided_by INT UNSIGNED,
  decided_at DATETIME(6),
  reject_reason VARCHAR(500),
  FOREIGN KEY (employee_id) REFERENCES employee(employee_id),
  FOREIGN KEY (item_id) REFERENCES item(item_id),
  FOREIGN KEY (decided_by) REFERENCES employee(employee_id),
  CHECK (quantity>0 AND status IN ('PENDING','APPROVED','REJECTED'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE purchase_order (
  order_id INT UNSIGNED NOT NULL AUTO_INCREMENT PRIMARY KEY,
  ordered_by INT UNSIGNED NOT NULL,
  item_id INT UNSIGNED NOT NULL,
  supplier_name VARCHAR(120) NOT NULL,
  ordered_qty INT UNSIGNED NOT NULL,
  ordered_unit_price DECIMAL(15,0) NOT NULL,
  status VARCHAR(12) NOT NULL,
  ordered_at DATETIME(6) NOT NULL,
  received_by INT UNSIGNED,
  received_at DATETIME(6),
  received_unit_price DECIMAL(15,0),
  FOREIGN KEY (ordered_by) REFERENCES employee(employee_id),
  FOREIGN KEY (item_id) REFERENCES item(item_id),
  FOREIGN KEY (received_by) REFERENCES employee(employee_id),
  CHECK (ordered_qty>0 AND ordered_unit_price>=0 AND received_unit_price>=0 AND status IN ('PENDING','COMPLETED'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE tax_invoice (
  invoice_id INT UNSIGNED NOT NULL AUTO_INCREMENT PRIMARY KEY,
  document_key VARCHAR(24) NOT NULL UNIQUE,
  requested_by INT UNSIGNED NOT NULL,
  written_date DATE NOT NULL,
  seller_reg_no CHAR(10) NOT NULL,
  seller_name VARCHAR(120) NOT NULL,
  buyer_reg_no CHAR(10) NOT NULL,
  buyer_name VARCHAR(120) NOT NULL,
  issue_payload JSON NOT NULL,
  supply_amount DECIMAL(15,0) NOT NULL,
  tax_amount DECIMAL(15,0) NOT NULL,
  status VARCHAR(16) NOT NULL,
  external_ref VARCHAR(80),
  result_message VARCHAR(500),
  requested_at DATETIME(6) NOT NULL,
  issued_at DATETIME(6),
  FOREIGN KEY (requested_by) REFERENCES employee(employee_id),
  CHECK (status IN ('REQUESTED','ISSUED','FAILED','UNKNOWN'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE audit_event (event_id BIGINT AUTO_INCREMENT PRIMARY KEY, actor_id INT UNSIGNED NOT NULL, action_name VARCHAR(80) NOT NULL, target_id BIGINT NOT NULL, occurred_at DATETIME(6) NOT NULL, reason VARCHAR(500));

CREATE INDEX ix_leave_employee_status ON leave_request(employee_id,status,start_date);
CREATE INDEX ix_grant_employee_revoked ON employee_permission_grant(employee_id,revoked_at);
CREATE INDEX ix_order_received ON purchase_order(status,received_at);
ALTER TABLE employee_permission_grant ADD CHECK ((revoked_at IS NULL AND revoked_by IS NULL) OR (revoked_at IS NOT NULL AND revoked_by IS NOT NULL));
ALTER TABLE leave_request ADD CHECK (days > 0);
ALTER TABLE leave_request ADD CHECK ((status='PENDING' AND decided_by IS NULL AND decided_at IS NULL) OR (status<>'PENDING' AND decided_by IS NOT NULL AND decided_by<>employee_id AND decided_at IS NOT NULL));
ALTER TABLE asset_request ADD CHECK ((status='PENDING' AND decided_by IS NULL AND decided_at IS NULL) OR (status<>'PENDING' AND decided_by IS NOT NULL AND decided_by<>employee_id AND decided_at IS NOT NULL));
ALTER TABLE purchase_order ADD CHECK ((status='PENDING' AND received_by IS NULL AND received_at IS NULL AND received_unit_price IS NULL) OR (status='COMPLETED' AND received_by IS NOT NULL AND received_at IS NOT NULL AND received_unit_price IS NOT NULL));
