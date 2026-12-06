package com.example.ERPsystem;

import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import static com.example.ERPsystem.Data.*;
import com.example.ERPsystem.Access.User;

@Service
@Transactional
class OperationsService {
    final Data db;
    final Access access;

    OperationsService(Data db, Access access) {
        this.db = db;
        this.access = access;
    }

    static final String NOTICE = "select n.*,e.employee_name author_name from notice n join employee e on e.employee_id=n.author_id ";

    List<Map<String, Object>> notices(Map<String, String> q) {
        String term = q.getOrDefault("q", q.getOrDefault("keyword", "")).toLowerCase(Locale.ROOT);
        return db.rows(NOTICE + "order by n.is_pinned desc,n.created_at desc,n.notice_id desc").stream()
                .filter(r -> (str(r, "subject") + " " + str(r, "body")).toLowerCase(Locale.ROOT).contains(term))
                .toList();
    }

    Object board(Map<String, String> q) {
        return page(notices(q), q);
    }

    Object read(User user, long n) {
        db.update("update notice set view_count=view_count+1 where notice_id=?", n);
        var r = db.one(NOTICE + "where notice_id=?", n);
        var author = access.person(id(r, "authorId"));
        r.put("canEdit", user.can("NOTICE_UPDATE", author));
        r.put("canDelete", user.can("NOTICE_DELETE", author));
        return r;
    }

    Object create(User user, Map<String, Object> b) {
        allow(user.all("NOTICE_CREATE"));
        boolean pin = b.containsKey("pinned") && flag(b, "pinned");
        allow(!pin || user.all("NOTICE_PIN"));
        long n = db.insert(
                "insert into notice(author_id,subject,body,is_pinned,view_count,created_at,updated_at) values(?,?,?,?,0,?,?)",
                user.number(), required(b, "subject", 200), required(b, "body", 65535), pin, now(), now());
        return Map.of("noticeId", n);
    }

    Object change(User user, long n, String action, Map<String, Object> b) {
        var r = db.one("select * from notice where notice_id=? for update", n);
        var author = access.person(id(r, "authorId"));
        if (action.equals("delete")) {
            allow(user.can("NOTICE_DELETE", author));
            db.update("delete from notice where notice_id=?", n);
        } else if (action.equals("pin")) {
            allow(user.all("NOTICE_PIN"));
            valid(b != null);
            db.update("update notice set is_pinned=?,updated_at=? where notice_id=?", flag(b, "isPinned"), now(),
                    n);
        } else {
            allow(user.can("NOTICE_UPDATE", author));
            valid(b != null);
            boolean pin = flag(r, "isPinned");
            if (b.containsKey("pinned") && flag(b, "pinned") != pin) {
                allow(user.all("NOTICE_PIN"));
                pin = !pin;
            }
            db.update("update notice set subject=?,body=?,is_pinned=?,updated_at=? where notice_id=?",
                    required(b, "subject", 200), required(b, "body", 65535), pin, now(), n);
        }
        return Map.of("noticeId", n);
    }

    Object options(User user) {
        if (user.all("INVENTORY_READ"))
            return items(user, Map.of());
        return db.rows("select item_id,item_name,category_name,unit_price from item order by item_id");
    }

    List<Map<String, Object>> items(User user, Map<String, String> q) {
        allow(user.all("INVENTORY_READ"));
        boolean low = "true".equals(q.getOrDefault("lowStockOnly", q.get("lowStock")));
        return db
                .rows("select * from item " + (low ? "where stock_qty<=reorder_level " : "") + "order by item_id");
    }

    List<Map<String, Object>> orders(User user, Map<String, String> q) {
        allow(user.has("PURCHASE_READ"));
        var rows = db.rows(
                "select p.*,i.item_name,e.employee_id,e.department_id,e.team_id,e.employee_name ordered_by_name,r.employee_name receiver_name from purchase_order p join item i using(item_id) join employee e on e.employee_id=p.ordered_by left join employee r on r.employee_id=p.received_by order by p.ordered_at desc");
        rows.removeIf(r -> !user.can("PURCHASE_READ", r)
                || (!str(q, "status").isEmpty() && !str(q, "status").equals("ALL")
                        && !str(q, "status").equals(r.get("status")))
                || !str(r, "receivedAt").startsWith(str(q, "receivedMonth")));
        return rows;
    }

    Object orderDetail(User user, long n) {
        var row = db.one(
                "select p.*,i.item_name,e.employee_name ordered_by_name,r.employee_name receiver_name from purchase_order p join item i using(item_id) join employee e on e.employee_id=p.ordered_by left join employee r on r.employee_id=p.received_by where order_id=?",
                n);
        allow(user.can("PURCHASE_READ", access.person(id(row, "orderedBy"))));
        return row;
    }

    Object order(User user, Map<String, Object> b) {
        allow(user.all("PURCHASE_CREATE"));
        return Map.of("orderId", db.insert(
                "insert into purchase_order(ordered_by,item_id,supplier_name,ordered_qty,ordered_unit_price,status,ordered_at) values(?,?,?,?,?,'PENDING',?)",
                user.number(), id(b, "itemId"), required(b, "supplierName", 120), id(b, "orderedQty"),
                num(b, "orderedUnitPrice"), now()));
    }

    Object receive(User user, long n, Map<String, Object> b) {
        var o = db.one("select * from purchase_order where order_id=? for update", n);
        allow(user.can("PURCHASE_RECEIVE", access.person(id(o, "orderedBy"))));
        check("PENDING".equals(o.get("status")), 409, "이미 입고된 발주입니다.");
        db.update("update item set stock_qty=stock_qty+? where item_id=?", o.get("orderedQty"), o.get("itemId"));
        db.update(
                "update purchase_order set status='COMPLETED',received_by=?,received_at=?,received_unit_price=? where order_id=?",
                user.number(), now(), num(b, "receivedUnitPrice"), n);
        return Map.of("orderId", n, "status", "COMPLETED");
    }
}
