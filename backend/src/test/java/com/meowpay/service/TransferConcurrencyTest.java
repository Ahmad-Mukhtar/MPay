package com.meowpay.service;

import com.meowpay.service.model.IdempotencyKey;
import com.meowpay.service.model.TransferCommand;
import com.meowpay.service.model.TransferOutcome;
import com.meowpay.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Fires many transfers at the real service from parallel threads. If locking were wrong we
 * would see lost updates (treats created or destroyed), negative balances, or deadlock errors.
 */
class TransferConcurrencyTest extends IntegrationTest {

    private static final int THREADS = 16;
    private static final int TRANSFERS = 400;
    private static final long MAX_AMOUNT = 60;
    private static final long RANDOM_SEED = 42;
    private static final long TIMEOUT_SECONDS = 60;

    @Autowired
    private TransferService transferService;

    @Test
    void randomParallelTransfersConserveTreatsAndReconcileWithLedger() throws Exception {
        List<Long> catIds = jdbc.queryForList("SELECT id FROM cats ORDER BY id", Long.class);
        long totalBefore = totalBalance();
        Random random = new Random(RANDOM_SEED);

        List<Callable<TransferOutcome>> tasks = new ArrayList<>();
        for (int i = 0; i < TRANSFERS; i++) {
            long from = catIds.get(random.nextInt(catIds.size()));
            long to = otherThan(from, catIds, random);
            long amount = 1 + random.nextLong(MAX_AMOUNT);
            String key = "concurrency-" + i;
            tasks.add(() -> transferService.transfer(IdempotencyKey.of(key), new TransferCommand(from, to, amount)));
        }

        List<TransferOutcome> outcomes = runAllAtOnce(tasks);

        assertThat(outcomes).hasSize(TRANSFERS);
        assertThat(totalBalance()).as("treats are neither created nor destroyed").isEqualTo(totalBefore);
        assertThat(jdbc.queryForObject("SELECT min(balance) FROM cats", Long.class)).isNotNegative();
        assertThat(countRows("transfers")).isEqualTo(TRANSFERS);
        assertBalancesReconcileWithLedger();
    }

    @Test
    void manyThreadsDrainingOneSenderNeverOverspend() throws Exception {
        long shadow = catIdByName("Shadow"); // 50 treats
        long whiskers = catIdByName("Whiskers");
        int attempts = 20;
        long amount = 10;

        List<Callable<TransferOutcome>> tasks = new ArrayList<>();
        for (int i = 0; i < attempts; i++) {
            String key = "drain-" + i;
            tasks.add(() -> transferService.transfer(IdempotencyKey.of(key), new TransferCommand(shadow, whiskers, amount)));
        }

        List<TransferOutcome> outcomes = runAllAtOnce(tasks);

        assertThat(outcomes).filteredOn(o -> !o.declined()).hasSize(5);
        assertThat(outcomes).filteredOn(TransferOutcome::declined).hasSize(attempts - 5);
        assertThat(balanceOf(shadow)).isZero();
        assertThat(balanceOf(whiskers)).isEqualTo(550);
        assertBalancesReconcileWithLedger();
    }

    @Test
    void sameKeySentInParallelMovesTreatsExactlyOnce() throws Exception {
        long whiskers = catIdByName("Whiskers");
        long luna = catIdByName("Luna");
        TransferCommand command = new TransferCommand(whiskers, luna, 25);

        List<Callable<TransferOutcome>> tasks = new ArrayList<>();
        for (int i = 0; i < THREADS; i++) {
            tasks.add(() -> transferService.transfer(IdempotencyKey.of("double-click"), command));
        }

        List<TransferOutcome> outcomes = runAllAtOnce(tasks);

        assertThat(outcomes).extracting(o -> o.transfer().id()).containsOnly(outcomes.getFirst().transfer().id());
        assertThat(outcomes).filteredOn(o -> !o.replayed()).hasSize(1);
        assertThat(countRows("transfers")).isEqualTo(1);
        assertThat(balanceOf(whiskers)).isEqualTo(475);
        assertThat(balanceOf(luna)).isEqualTo(275);
    }

    /** Releases every task at the same moment and fails on any unexpected exception. */
    private List<TransferOutcome> runAllAtOnce(List<Callable<TransferOutcome>> tasks) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(THREADS);
        CountDownLatch start = new CountDownLatch(1);
        try {
            List<Future<TransferOutcome>> futures = new ArrayList<>();
            for (Callable<TransferOutcome> task : tasks) {
                futures.add(pool.submit(() -> {
                    start.await();
                    return task.call();
                }));
            }
            start.countDown();
            List<TransferOutcome> outcomes = new ArrayList<>();
            for (Future<TransferOutcome> future : futures) {
                // Any exception here (deadlock, lock failure, MeowPayException) fails the test.
                outcomes.add(future.get(TIMEOUT_SECONDS, TimeUnit.SECONDS));
            }
            return outcomes;
        } finally {
            // Wait for stragglers so a failing test cannot keep writing into the next test's data.
            pool.shutdownNow();
            pool.awaitTermination(TIMEOUT_SECONDS, TimeUnit.SECONDS);
        }
    }

    private void assertBalancesReconcileWithLedger() {
        List<Long> mismatches = jdbc.queryForList("""
                SELECT c.id FROM cats c
                JOIN ledger_entries l ON l.cat_id = c.id
                GROUP BY c.id, c.balance
                HAVING c.balance <> SUM(l.amount)
                """, Long.class);
        assertThat(mismatches).as("cats whose balance differs from their ledger").isEmpty();
    }

    private long totalBalance() {
        return jdbc.queryForObject("SELECT sum(balance) FROM cats", Long.class);
    }

    private static long otherThan(long catId, List<Long> catIds, Random random) {
        long other;
        do {
            other = catIds.get(random.nextInt(catIds.size()));
        } while (other == catId);
        return other;
    }
}
