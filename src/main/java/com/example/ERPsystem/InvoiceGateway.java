package com.example.ERPsystem;

import java.util.List;

interface InvoiceGateway {
    record Line(String name, long quantity, long unitPrice, long supplyAmount, long taxAmount) {
    }

    record Party(String regNo, String name, String ceoName) {
    }

    record Document(String documentKey, String writtenDate, Party seller, Party buyer, List<Line> items,
            long supplyAmount, long taxAmount) {
    }

    record Result(String status, String reference, String message) {
    }

    Result issue(Document doc);

    Result lookup(String seller, String key);
}
