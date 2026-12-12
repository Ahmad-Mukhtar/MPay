package com.meowpay.service;

import com.meowpay.entity.LedgerEntry;
import com.meowpay.repository.LedgerEntryRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
public class LedgerService {

    private final LedgerEntryRepository ledgerEntryRepository;

    public LedgerService(LedgerEntryRepository ledgerEntryRepository) {
        this.ledgerEntryRepository = ledgerEntryRepository;
    }


    @Transactional(propagation = Propagation.MANDATORY)
    public void recordTransfer(UUID transferId, long fromCatId, long toCatId, long amount, Instant at) {
        ledgerEntryRepository.saveAll(List.of(
                LedgerEntry.debit(fromCatId, transferId, amount, at),
                LedgerEntry.credit(toCatId, transferId, amount, at)));
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void recordTopUp(UUID topUpId, long catId, long amount, Instant at) {
        ledgerEntryRepository.save(LedgerEntry.topUp(catId, topUpId, amount, at));
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void recordWithdrawal(UUID withdrawalId, long catId, long amount, Instant at) {
        ledgerEntryRepository.save(LedgerEntry.withdrawal(catId, withdrawalId, amount, at));
    }
}
