package com.example.ERPsystem;

import org.springframework.context.annotation.Profile;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.ApplicationArguments;
import org.springframework.stereotype.Component;

@Component
@Profile("preview & !mysql")
class Demo implements ApplicationRunner {
    final Data db;
    final javax.sql.DataSource source;

    Demo(Data db, javax.sql.DataSource source) {
        this.db = db;
        this.source = source;
    }

    public void run(ApplicationArguments args) throws java.sql.SQLException {
        try (var connection = source.getConnection()) {
            Data.check(connection.getMetaData().getURL().startsWith("jdbc:h2:mem:"), 500,
                    "preview는 메모리 DB에서만 실행할 수 있습니다.");
        }
        db.update("update employee set password_hash=? where password_hash='demo'", Data.hash("1234"));
        int year = Data.today().getYear();
        for (int y = year - 1; y <= year + 1; y++)
            db.update(
                    "insert into leave_allowance(employee_id,period_start,period_end,granted_days) select employee_id,?,?,15 from employee",
                    y + "-01-01", y + "-12-31");
    }
}
