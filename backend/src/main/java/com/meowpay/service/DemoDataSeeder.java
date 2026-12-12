package com.meowpay.service;

import com.meowpay.entity.Cat;
import com.meowpay.entity.LedgerEntry;
import com.meowpay.repository.CatRepository;
import com.meowpay.repository.LedgerEntryRepository;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Demo cats so the UI has someone to send treats to. Seeds only a database that has never had a
 * cat: removed cats are soft-deleted and keep their row, so a restart never brings seed cats back
 * or adds them twice. Each starting balance is backed by an OPENING ledger entry, which keeps
 * balance = SUM(ledger_entries.amount) true from the start.
 */
@Component
public class DemoDataSeeder implements ApplicationRunner {

    private static final Map<String, Long> DEMO_CATS = demoCats();

    private final CatRepository catRepository;
    private final LedgerEntryRepository ledgerEntryRepository;
    private final Clock clock;

    public DemoDataSeeder(CatRepository catRepository, LedgerEntryRepository ledgerEntryRepository, Clock clock) {
        this.catRepository = catRepository;
        this.ledgerEntryRepository = ledgerEntryRepository;
        this.clock = clock;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (catRepository.count() > 0) {
            return;
        }
        Instant now = clock.instant();
        DEMO_CATS.forEach((name, balance) -> {
            Cat cat = Cat.named(name);
            cat.credit(balance);
            catRepository.save(cat);
            ledgerEntryRepository.save(LedgerEntry.opening(cat.getId(), balance, now));
        });
    }

    private static Map<String, Long> demoCats() {
        Map<String, Long> cats = new LinkedHashMap<>();
        cats.put("Whiskers", 500L);
        cats.put("Mittens", 300L);
        cats.put("Luna", 250L);
        cats.put("Oliver", 100L);
        cats.put("Shadow", 50L);
        return cats;
    }
}
