package com.example.ERPsystem;

import java.util.*;
import java.time.LocalDate;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.core.env.Environment;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.stereotype.Service;
import tools.jackson.databind.ObjectMapper;
import com.example.ERPsystem.Access.User;
import static com.example.ERPsystem.Data.*;
import static com.example.ERPsystem.InvoiceGateway.*;

@Service
class TaxInvoiceService {
    final Data db;
    final Environment env;
    final ObjectMapper json;
    final TransactionTemplate tx;
    final InvoiceGateway gateway;

    TaxInvoiceService(Data db, Environment env, ObjectMapper json, TransactionTemplate tx,
            ObjectProvider<InvoiceGateway> provider) {
        this.db = db;
        this.env = env;
        this.json = json;
        this.tx = tx;
        gateway = provider.getIfAvailable();
    }

    Party party(String key) {
        return new Party(env.getProperty("erp." + key + ".reg-no", ""),
                env.getProperty("erp." + key + ".name", ""), env.getProperty("erp." + key + ".ceo", ""));
    }

    Object init(User user) {
        allow(user.all("TAX_INVOICE_ISSUE"));
        return Map.of("documentKey", UUID.randomUUID().toString().replace("-", "").substring(0, 24), "seller",
                party("seller"), "buyer", party("buyer"), "connected", gateway != null);
    }

    static final String SELECT = "select i.*,e.employee_id,e.team_id,e.department_id,e.employee_name requested_by_name from tax_invoice i join employee e on e.employee_id=i.requested_by ";

    Map<String, Object> present(Map<String, Object> r) {
        var doc = json.readValue(str(r, "issuePayload"), Document.class);
        r.remove("issuePayload");
        r.put("items", doc.items());
        r.put("itemName", doc.items().get(0).name());
        return r;
    }

    List<Map<String, Object>> list(User user, Map<String, String> q) {
        allow(user.has("TAX_INVOICE_READ"));
        return db.rows(SELECT + "order by requested_at desc").stream()
                .filter(r -> user.can("TAX_INVOICE_READ", r) && (str(q, "status").isEmpty()
                        || "ALL".equals(q.get("status")) || str(q, "status").equals(r.get("status"))))
                .map(this::present).toList();
    }

    Object detail(User user, long n) {
        var r = db.one(SELECT + "where invoice_id=?", n);
        allow(user.can("TAX_INVOICE_READ", r));
        return present(r);
    }

    Party verify(Map<String, Object> b, String key) {
        var p = party(key);
        check(p.regNo().matches("[0-9]{10}") && !p.name().isBlank() && !p.ceoName().isBlank(), 503,
                "테스트 사업자 설정이 필요합니다.");
        valid(p.regNo().equals(str(b, key + "RegNo").replace("-", ""))
                && p.name().equals(required(b, key + "Name", 120))
                && p.ceoName().equals(required(b, key + "CeoName", 100)));
        return p;
    }

    Document parse(Map<String, Object> b) {
        String key = required(b, "documentKey", 24);
        valid(key.matches("[a-zA-Z0-9_-]+"));
        long supply = num(b, "supplyAmount"), tax = num(b, "taxAmount");
        Object raw = b.getOrDefault("items", List.of(Map.of("name", str(b, "itemName"), "quantity", 1, "unitPrice",
                supply, "supplyAmount", supply, "taxAmount", tax)));
        valid(raw instanceof List<?>);
        var items = (List<?>) raw;
        valid(!items.isEmpty() && items.size() <= 99);
        var lines = new ArrayList<Line>();
        long s = 0, t = 0;
        for (Object item : items) {
            valid(item instanceof Map);
            Map<String, Object> row = new HashMap<>();
            ((Map<?, ?>) item).forEach((k, v) -> row.put(k.toString(), v));
            long qty = id(row, "quantity"), price = num(row, "unitPrice"), amount = num(row, "supplyAmount"),
                    vat = num(row, "taxAmount");
            valid(Math.multiplyExact(qty, price) == amount && vat == amount / 10);
            lines.add(new Line(required(row, "name", 100), qty, price, amount, vat));
            s += amount;
            t += vat;
        }
        valid(s == supply && t == tax);
        return new Document(key, LocalDate.parse(str(b, "writtenDate")).toString(), verify(b, "seller"),
                verify(b, "buyer"), lines, s, t);
    }

    Object issue(User user, Map<String, Object> b) {
        allow(user.all("TAX_INVOICE_ISSUE"));
        var d = parse(b);
        check(gateway != null || env.matchesProfiles("preview & !mysql"), 503, "팝빌 테스트 연결이 설정되지 않았습니다.");
        // Lock the singleton before checking the key. Only the creator calls the external service after commit.
        long key = tx.execute(status -> {
            db.one("select slot_id from system_admin where slot_id=1 for update");
            var prior = db.rows("select * from tax_invoice where document_key=?", d.documentKey());
            if (!prior.isEmpty()) {
                var r = prior.get(0);
                check(id(r, "requestedBy") == user.number()
                        && json.readValue(str(r, "issuePayload"), Document.class).equals(d), 409,
                        "이미 사용된 문서키입니다.");
                return -id(r, "invoiceId");
            }
            return db.insert(
                    "insert into tax_invoice(document_key,requested_by,written_date,seller_reg_no,seller_name,buyer_reg_no,buyer_name,issue_payload,supply_amount,tax_amount,status,requested_at) values(?,?,?,?,?,?,?,?,?,?,'REQUESTED',?)",
                    d.documentKey(), user.number(), d.writtenDate(), d.seller().regNo(), d.seller().name(),
                    d.buyer().regNo(), d.buyer().name(), json.writeValueAsString(d), d.supplyAmount(),
                    d.taxAmount(), now());
        });
        if (key > 0) {
            Result result;
            if (gateway == null)
                result = new Result("UNKNOWN", null, "미리보기 저장 전용 · 팝빌 미전송");
            else
                try {
                    result = gateway.issue(d);
                } catch (RuntimeException ex) {
                    result = lookup(d.seller().regNo(), d.documentKey());
                }
            save(key, result);
        }
        var r = db.one("select invoice_id,status,result_message from tax_invoice where invoice_id=?",
                Math.abs(key));
        return r;
    }

    Result lookup(String seller, String key) {
        try {
            return gateway.lookup(seller, key);
        } catch (RuntimeException ex) {
            return new Result("UNKNOWN", null, "외부 상태 확인 실패");
        }
    }

    Object refresh(User user, long n) {
        var r = db.one(SELECT + "where invoice_id=?", n);
        allow(user.can("TAX_INVOICE_READ", r));
        check(gateway != null, 503, "팝빌 미연결");
        save(n, lookup(str(r, "sellerRegNo"), str(r, "documentKey")));
        return detail(user, n);
    }

    void save(long n, Result result) {
        tx.executeWithoutResult(s -> {
            var old = db.one("select status,result_message from tax_invoice where invoice_id=? for update", n);
            if (str(old, "resultMessage").startsWith("600")
                    || ("ISSUED".equals(old.get("status")) && "UNKNOWN".equals(result.status())))
                return;
            db.update(
                    "update tax_invoice set status=?,external_ref=coalesce(?,external_ref),result_message=?,issued_at=coalesce(issued_at,?) where invoice_id=?",
                    result.status(), result.reference(), result.message(),
                    "ISSUED".equals(result.status()) ? now() : null, n);
        });
    }
}
