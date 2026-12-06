package com.example.ERPsystem;

import com.popbill.api.PopbillException;
import com.popbill.api.taxinvoice.*;
import java.util.ArrayList;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Component
@Profile("mysql & popbill")
class PopbillTestGateway implements InvoiceGateway {
    private final TaxinvoiceServiceImp service = new TaxinvoiceServiceImp();
    private final String user;

    PopbillTestGateway(@Value("${POPBILL_LINK_ID}") String link, @Value("${POPBILL_SECRET_KEY}") String secret,
            @Value("${POPBILL_USER_ID}") String user) {
        service.setLinkID(link);
        service.setSecretKey(secret);
        service.setTest(true);
        this.user = user;
    }

    public Result issue(Document d) {
        Taxinvoice t = new Taxinvoice();
        t.setWriteDate(d.writtenDate().replace("-", ""));
        t.setIssueType("정발행");
        t.setChargeDirection("정과금");
        t.setTaxType("과세");
        t.setPurposeType("청구");
        t.setInvoiceeType("사업자");
        t.setInvoicerMgtKey(d.documentKey());
        t.setInvoicerCorpNum(d.seller().regNo());
        t.setInvoicerCorpName(d.seller().name());
        t.setInvoicerCEOName(d.seller().ceoName());
        t.setInvoiceeCorpNum(d.buyer().regNo());
        t.setInvoiceeCorpName(d.buyer().name());
        t.setInvoiceeCEOName(d.buyer().ceoName());
        t.setSupplyCostTotal("" + d.supplyAmount());
        t.setTaxTotal("" + d.taxAmount());
        t.setTotalAmount("" + (d.supplyAmount() + d.taxAmount()));
        var details = new ArrayList<TaxinvoiceDetail>();
        for (var line : d.items()) {
            var item = new TaxinvoiceDetail();
            item.setSerialNum((short) (details.size() + 1));
            item.setItemName(line.name());
            item.setQty("" + line.quantity());
            item.setUnitCost("" + line.unitPrice());
            item.setSupplyCost("" + line.supplyAmount());
            item.setTax("" + line.taxAmount());
            details.add(item);
        }
        t.setDetailList(details);
        try {
            var response = service.registIssue(d.seller().regNo(), t, false, null, false, null, null, user);
            return new Result("ISSUED", response.getNtsConfirmNum(), "팝빌 테스트 발행 완료");
        } catch (PopbillException ex) {
            var result = lookup(d.seller().regNo(), d.documentKey());
            if (!"UNKNOWN".equals(result.status()))
                return result;
            return new Result("UNKNOWN", null, "발행 응답 " + ex.getCode() + " · 동일 문서키로 상태 확인 필요");
        }
    }

    public Result lookup(String seller, String key) {
        try {
            var info = service.getInfo(seller, MgtKeyType.SELL, key, user);
            int code = info.getStateCode();
            if (code == 600)
                return new Result("FAILED", null, "600 외부 발행취소");
            if (code >= 300 && code <= 305)
                return new Result("ISSUED", info.getNTSConfirmNum(),
                        code + (code == 305 ? " 발행 완료·국세청 전송 실패" : " 발행 확인"));
            return new Result("UNKNOWN", null, code + " 발행 미확인");
        } catch (PopbillException ex) {
            return new Result("UNKNOWN", null, "조회 실패 " + ex.getCode());
        }
    }
}
