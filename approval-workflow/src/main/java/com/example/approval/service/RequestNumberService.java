package com.example.approval.service;

import java.time.Year;
import java.time.ZoneOffset;
import java.util.UUID;
import org.springframework.stereotype.Service;

/** Generates REQ-YYYY-UUID request numbers backed by a unique index on requests.requestNo. */
@Service
public class RequestNumberService {

    public String next() {
        String uuidPart = UUID.randomUUID().toString().replace("-", "").substring(0, 8).toUpperCase();
        return "REQ-" + Year.now(ZoneOffset.UTC).getValue() + "-" + uuidPart;
    }
}
