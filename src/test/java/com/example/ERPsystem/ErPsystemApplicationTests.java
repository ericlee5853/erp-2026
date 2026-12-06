package com.example.ERPsystem;

import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.*;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.web.context.WebApplicationContext;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.junit.jupiter.api.Assertions.*;
import java.time.*;
import java.util.*;
import java.util.zip.*;
import java.io.*;

@SpringBootTest
@ActiveProfiles("preview")
class ErPsystemApplicationTests {
    @Autowired
    WebApplicationContext context;
    @Autowired
    org.springframework.jdbc.core.JdbcTemplate sql;
    MockMvc mvc;

    @BeforeEach
    void init() {
        mvc = MockMvcBuilders.webAppContextSetup(context).build();
    }

    String call(MockHttpSession s, String url, String body, int expected) throws Exception {
        var req = body == null ? get(url)
                : post(url).contentType("application/json").content(body).header("X-CSRF-TOKEN",
                        Objects.toString(s.getAttribute("_csrf"), ""));
        var res = mvc.perform(req.session(s)).andReturn().getResponse();
        String text = res.getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
        assertEquals(expected, res.getStatus(), url + " " + text.substring(0, Math.min(240, text.length())));
        return text;
    }

    MockHttpSession login(String no) throws Exception {
        var s = new MockHttpSession();
        String html = call(s, "/login", null, 200);
        assertTrue(html.contains(s.getAttribute("_csrf").toString()));
        String old = s.getId();
        call(s, "/api/login", "{\"employeeNumber\":\"" + no + "\",\"password\":\"1234\"}", 200);
        assertNotEquals(old, s.getId());
        assertTrue(call(s, "/", null, 200).contains(s.getAttribute("_csrf").toString()));
        return s;
    }

    @Test
    void authentication() throws Exception {
        var s = new MockHttpSession();
        call(s, "/api/me", null, 401);
        call(s, "/api/login", "{}", 401);
        s = login("20202020");
        call(s, "/api/employee/1", null, 403);
        call(s, "/employees/1", null, 403);
        call(s, "/api/admin/permissions/meta", null, 403);
        assertFalse(call(s, "/api/me", null, 200).contains("annualSalary"));
        assertEquals(403, mvc.perform(post("/api/logout").session(s)).andReturn().getResponse().getStatus());
        call(s, "/api/logout", "{}", 200);
    }

    @Test
    void pages() throws Exception {
        var s = login("20232804");
        for (String p : List.of("employees", "employees/new", "employees/1", "employees/1/edit", "mypage",
                "permissions/rules", "permissions/employees/1", "board/list", "board/new", "board/1",
                "board/1/edit", "leave/list", "leave/new", "leave/1", "asset/list", "asset/new", "asset/1",
                "items", "purchase/list", "purchase/new", "purchase/1", "tax-invoice/list", "tax-invoice/issue",
                "tax-invoice/1"))
            call(s, "/" + p, null, 200);
        for (String p : List.of("dashboard", "me", "org/codes", "employee/list", "admin/permissions/meta",
                "admin/permissions/employee/1", "board/list", "items", "leave/my", "leave/list", "asset/my",
                "purchase/orders", "finance/tax-invoices", "finance/tax-invoices/new"))
            call(s, "/api/" + p, null, 200);
    }

    @Test
    void stockAndApproval() throws Exception {
        var s = login("20202020");
        var lead = login("20220005");
        long before = sql.queryForObject("select stock_qty from item where item_id=1", Long.class);
        call(s, "/api/asset/new", "{\"itemId\":1,\"quantity\":2,\"reason\":\"출력\"}", 200);
        long n = sql.queryForObject("select max(asset_request_id) from asset_request", Long.class);
        String url = "/api/asset/" + n + "/approve";
        call(s, url, "{}", 403);
        call(lead, url, "{}", 200);
        call(lead, url, "{}", 409);
        assertEquals(before - 2, sql.queryForObject("select stock_qty from item where item_id=1", Long.class));
        var buyer = login("20210002");
        call(buyer, "/api/purchase/orders/new",
                "{\"itemId\":1,\"orderedQty\":2,\"orderedUnitPrice\":100,\"supplierName\":\"문구점\"}", 200);
        String receive = "/api/purchase/orders/"
                + sql.queryForObject("select max(order_id) from purchase_order", Long.class) + "/receive";
        call(buyer, receive, "{\"receivedUnitPrice\":120}", 200);
        call(buyer, receive, "{}", 409);
        assertEquals(before, sql.queryForObject("select stock_qty from item where item_id=1", Long.class));
    }

    @Test
    void leave() throws Exception {
        var s = login("20202020");
        var lead = login("20220005");
        var friday = LocalDate.of(Data.today().getYear(), 3, 1)
                .with(java.time.temporal.TemporalAdjusters.next(DayOfWeek.FRIDAY));
        String b = "{\"leaveTypeId\":1,\"reason\":\"휴식\",\"startDate\":\"" + friday + "\",\"endDate\":\""
                + friday.plusDays(3) + "\"}";
        call(s, "/api/leave/new", b, 200);
        call(s, "/api/leave/new", b, 409);
        assertTrue(call(s, "/api/leave/my", null, 200).contains("\"availableDays\":13"));
        long n = sql.queryForObject("select max(leave_id) from leave_request", Long.class);
        call(lead, "/api/leave/" + n + "/status", "{\"decision\":\"APPROVED\"}", 200);
        assertTrue(call(s, "/api/leave/my", null, 200).contains("\"totalUsedDays\":2"));
    }

    @Test
    void export() throws Exception {
        var s = login("20202020");
        var bytes = mvc.perform(get("/api/employee/excel").session(s)).andReturn().getResponse()
                .getContentAsByteArray();
        try (var z = new ZipInputStream(new ByteArrayInputStream(bytes))) {
            int count = 0;
            while (z.getNextEntry() != null) {
                String xml = new String(z.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
                assertFalse(
                        xml.contains("annualSalary") || xml.contains("passwordHash") || xml.contains("20232804"));
                count++;
            }
            assertEquals(5, count);
        }
    }

    @Test
    void hrTransferRevokesSalary() throws Exception {
        var admin = login("20232804");
        call(admin, "/api/employee/new",
                "{\"employeeNumber\":\"00000009\",\"employeeName\":\"인사담당\",\"departmentId\":1,\"teamId\":1,\"gradeId\":1,\"password\":\"1234\"}",
                200);
        long n = sql.queryForObject("select employee_id from employee where employee_number='00000009'",
                Long.class);
        var hr = login("00000009");
        assertTrue(call(hr, "/api/employee/2", null, 200).contains("annualSalary"));
        call(hr, "/api/employee/2/salary", "{\"annualSalary\":120}", 403);
        long permission = sql.queryForObject(
                "select permission_id from app_permission where permission_code='SALARY_UPDATE'", Long.class);
        call(admin, "/api/admin/permissions/grant",
                "{\"employeeId\":" + n + ",\"permissionId\":" + permission + ",\"scopeCode\":\"ALL\"}", 200);
        call(hr, "/api/employee/2/salary", "{\"annualSalary\":120}", 200);
        call(admin, "/api/employee/" + n + "/edit", "{\"departmentId\":3,\"teamId\":3}", 200);
        assertFalse(call(hr, "/api/me", null, 200).contains("SALARY"));
        call(hr, "/api/employee/2", null, 403);
        assertEquals(0, sql.queryForObject(
                "select count(*) from employee_permission_grant where employee_id=? and revoked_at is null",
                Integer.class, n));
    }

    @Test
    void invoiceRetry() throws Exception {
        var s = login("20220005");
        String url = "/api/finance/tax-invoices/issue";
        String b = """
                {"documentKey":"test-1","writtenDate":"2026-12-01","sellerRegNo":"1234567890","sellerName":"(주)팀일레븐ERP","sellerCeoName":"테스트 공급자","buyerRegNo":"9876543210","buyerName":"테스트 거래처","buyerCeoName":"테스트 구매자","itemName":"용지","supplyAmount":100,"taxAmount":10}
                """;
        String result = call(s, url, b, 200);
        assertTrue(result.contains("UNKNOWN"));
        assertEquals(result, call(s, url, b, 200));
        call(s, url, b.replace("용지", "펜"), 409);
        assertTrue(call(s, "/api/finance/tax-invoices", null, 200).contains("용지"));
    }

    @Test
    void simultaneousDecisions() throws Exception {
        var owner = login("20202020");
        var a = login("20232804");
        var b = login("20220005");
        call(owner, "/api/asset/new", "{\"itemId\":2,\"quantity\":1,\"reason\":\"필기\"}", 200);
        String url = "/api/asset/"
                + sql.queryForObject("select max(asset_request_id) from asset_request", Long.class) + "/approve";
        var pool = java.util.concurrent.Executors.newFixedThreadPool(2);
        var gate = new java.util.concurrent.CyclicBarrier(2);
        try {
            var futures = new ArrayList<java.util.concurrent.Future<Integer>>();
            for (var s : List.of(a, b))
                futures.add(pool.submit(() -> {
                    gate.await();
                    return mvc.perform(post(url).session(s).header("X-CSRF-TOKEN", s.getAttribute("_csrf")))
                            .andReturn().getResponse().getStatus();
                }));
            assertEquals(Set.of(200, 409), Set.of(futures.get(0).get(), futures.get(1).get()));
            assertEquals(1, sql.queryForObject("select stock_qty from item where item_id=2", Integer.class));
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void noticeAndForm() throws Exception {
        var s = login("20210002");
        var response = mvc.perform(post("/board/new").session(s).param("_csrf", s.getAttribute("_csrf").toString())
                .param("subject", "공유").param("body", "내용")).andReturn().getResponse();
        assertEquals(303, response.getStatus());
        String path = "/api" + response.getHeader("Location");
        assertTrue(call(s, path, null, 200).contains("공유"));
        call(s, path + "/edit", "{\"subject\":\"수정\",\"body\":\"본문\"}", 200);
        call(s, path + "/delete", "{}", 403);
    }

    @Test
    void yearBoundaryAndRejection() throws Exception {
        var s = login("20202020");
        var lead = login("20220005");
        int y = Data.today().getYear();
        String body = "{\"leaveTypeId\":1,\"reason\":\"연말\",\"startDate\":\"" + y + "-12-28\",\"endDate\":\""
                + (y + 1) + "-01-05\"}";
        call(s, "/api/leave/new", body, 200);
        long n = sql.queryForObject("select max(leave_id) from leave_request", Long.class);
        assertEquals(2,
                sql.queryForObject("select count(*) from leave_charge where leave_id=?", Integer.class, n));
        call(lead, "/api/leave/" + n + "/reject", "{}", 200);
        assertTrue(call(s, "/api/leave/" + n, null, 200).contains("REJECTED"));
        assertTrue(call(s, "/api/leave/my", null, 200).contains("\"pendingDays\":0"));
    }

    @Test
    void insufficientStockRollsBack() throws Exception {
        var s = login("20202020");
        var manager = login("20232804");
        call(s, "/api/asset/new", "{\"itemId\":1,\"quantity\":9999,\"reason\":\"부족 테스트\"}", 200);
        long n = sql.queryForObject("select max(asset_request_id) from asset_request", Long.class);
        call(manager, "/api/asset/" + n + "/approve", "{}", 409);
        assertTrue(call(s, "/api/asset/" + n, null, 200).contains("PENDING"));
    }

    @Test
    void exportsOpenAsXml() throws Exception {
        var s = login("20232804");
        for (String path : List.of("employees", "leave", "asset", "items", "purchase", "tax-invoice", "board",
                "permissions/rules", "permissions/employees/1")) {
            var response = mvc.perform(get("/" + path + "/excel").session(s)).andReturn().getResponse();
            assertEquals(200, response.getStatus(), path);
            try (var zip = new ZipInputStream(new ByteArrayInputStream(response.getContentAsByteArray()))) {
                int count = 0;
                while (zip.getNextEntry() != null) {
                    javax.xml.parsers.DocumentBuilderFactory.newInstance().newDocumentBuilder()
                            .parse(new ByteArrayInputStream(zip.readAllBytes()));
                    count++;
                }
                assertEquals(5, count);
            }
        }
    }
}
