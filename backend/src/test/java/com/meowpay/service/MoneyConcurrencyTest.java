package com.meowpay.service;

import com.meowpay.exception.MeowPayException;
import com.meowpay.service.model.IdempotencyKey;
import com.meowpay.service.model.TopUpCommand;
import com.meowpay.service.model.WithdrawalCommand;
import com.meowpay.service.model.TransferCommand;
import com.meowpay.service.model.TransferOutcome;
import com.meowpay.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.containers.MySQLContainer;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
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
 * Fires many transfers, top-ups and deletes at the real services from parallel threads. If
 * locking were wrong we would see lost updates (treats created or destroyed), negative balances,
 * treats stranded on a deleted cat, or deadlock errors.
 */
class MoneyConcurrencyTest extends IntegrationTest {

    private static final int THREADS = 16;
    private static final int TRANSFERS = 400;
    private static final long MAX_AMOUNT = 60;
    private static final long RANDOM_SEED = 42;
    private static final long TIMEOUT_SECONDS = 60;
    private static final long LOCK_POLL_MILLIS = 20;

    @Autowired
    private TransferService transferService;

    @Autowired
    private TopUpService topUpService;

    @Autowired
    private CatService catService;

    @Autowired
    private WithdrawalService withdrawalService;

    @Autowired
    private TopUpProcessor topUpProcessor;

    @Autowired
    private TransactionTemplate transactionTemplate;

    @Autowired
    private MySQLContainer<?> mysql;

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
    void withdrawalsAndTransfersDrainingOneCatNeverOverspend() throws Exception {
        long shadow = catIdByName("Shadow"); // 50 treats
        long whiskers = catIdByName("Whiskers");
        int attempts = 20;
        long amount = 10;

        List<Callable<Boolean>> tasks = new ArrayList<>();
        for (int i = 0; i < attempts; i++) {
            String key = "drain-mixed-" + i;
            if (i % 2 == 0) {
                tasks.add(() -> !withdrawalService.withdraw(
                        IdempotencyKey.of(key), new WithdrawalCommand(shadow, amount)).declined());
            } else {
                tasks.add(() -> !transferService.transfer(
                        IdempotencyKey.of(key), new TransferCommand(shadow, whiskers, amount)).declined());
            }
        }

        List<Boolean> succeeded = runAllAtOnce(tasks);

        assertThat(succeeded).filteredOn(Boolean::booleanValue).hasSize(5);
        assertThat(balanceOf(shadow)).isZero();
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

    @Test
    void topUpsRacingTransfersAddExactlyTheToppedUpTreats() throws Exception {
        List<Long> catIds = jdbc.queryForList("SELECT id FROM cats ORDER BY id", Long.class);
        long totalBefore = totalBalance();
        Random random = new Random(RANDOM_SEED);
        long toppedUp = 0;

        List<Callable<Object>> tasks = new ArrayList<>();
        for (int i = 0; i < TRANSFERS; i++) {
            long cat = catIds.get(random.nextInt(catIds.size()));
            long amount = 1 + random.nextLong(MAX_AMOUNT);
            String key = "mixed-" + i;
            if (i % 2 == 0) {
                toppedUp += amount;
                tasks.add(() -> topUpService.topUp(IdempotencyKey.of(key), new TopUpCommand(cat, amount)));
            } else {
                long to = otherThan(cat, catIds, random);
                tasks.add(() -> transferService.transfer(IdempotencyKey.of(key), new TransferCommand(cat, to, amount)));
            }
        }

        runAllAtOnce(tasks);

        assertThat(totalBalance()).isEqualTo(totalBefore + toppedUp);
        assertThat(jdbc.queryForObject("SELECT min(balance) FROM cats", Long.class)).isNotNegative();
        assertBalancesReconcileWithLedger();
    }

    /**
     * Holds a top-up to an empty cat open (cat row locked, balance credited, not yet committed),
     * then deletes the cat. The delete must wait for the lock and then see the committed balance;
     * a delete that read the balance without the lock would see 0 and strand the treat.
     */
    @Test
    void deleteWaitsForInFlightTopUpAndThenRefuses() throws Exception {
        long target = createCat("Pending");
        CountDownLatch topUpApplied = new CountDownLatch(1);
        CountDownLatch commitTopUp = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<?> topUp = pool.submit(() -> transactionTemplate.executeWithoutResult(status -> {
                topUpProcessor.process(IdempotencyKey.of("in-flight"), new TopUpCommand(target, 1));
                topUpApplied.countDown();
                await(commitTopUp);
            }));
            assertThat(topUpApplied.await(TIMEOUT_SECONDS, TimeUnit.SECONDS)).isTrue();

            Future<String> delete = pool.submit(() -> outcomeOf(() -> catService.deleteCat(target)));
            awaitLockWait();
            commitTopUp.countDown();

            topUp.get(TIMEOUT_SECONDS, TimeUnit.SECONDS);
            assertThat(delete.get(TIMEOUT_SECONDS, TimeUnit.SECONDS)).isEqualTo("CAT_HAS_BALANCE");
        } finally {
            commitTopUp.countDown();
            pool.shutdownNow();
            pool.awaitTermination(TIMEOUT_SECONDS, TimeUnit.SECONDS);
        }
        assertThat(balanceOf(target)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT deleted_at IS NULL FROM cats WHERE id = ?", Boolean.class, target))
                .isTrue();
        assertBalancesReconcileWithLedger();
    }

    /**
     * Polls InnoDB until some transaction is blocked on a row lock. Reading innodb_trx needs the
     * PROCESS privilege, which the application user rightly lacks, so this uses the container's
     * root account (Testcontainers gives root the same test password).
     */
    private void awaitLockWait() throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(TIMEOUT_SECONDS);
        try (Connection root = DriverManager.getConnection(mysql.getJdbcUrl(), "root", mysql.getPassword());
             PreparedStatement lockWaits = root.prepareStatement(
                     "SELECT count(*) FROM information_schema.innodb_trx WHERE trx_state = 'LOCK WAIT'")) {
            while (true) {
                try (ResultSet rows = lockWaits.executeQuery()) {
                    rows.next();
                    if (rows.getLong(1) > 0) {
                        return;
                    }
                }
                assertThat(System.nanoTime()).as("a transaction waiting for a row lock").isLessThan(deadline);
                Thread.sleep(LOCK_POLL_MILLIS);
            }
        }
    }

    private static void await(CountDownLatch latch) {
        try {
            assertThat(latch.await(TIMEOUT_SECONDS, TimeUnit.SECONDS)).isTrue();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }

    private static String outcomeOf(Runnable action) {
        try {
            action.run();
            return "OK";
        } catch (MeowPayException e) {
            return e.getCode().name();
        }
    }

    /** Releases every task at the same moment and fails on any unexpected exception. */
    private <T> List<T> runAllAtOnce(List<? extends Callable<? extends T>> tasks) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(THREADS);
        CountDownLatch start = new CountDownLatch(1);
        try {
            List<Future<? extends T>> futures = new ArrayList<>();
            for (Callable<? extends T> task : tasks) {
                futures.add(pool.submit(() -> {
                    start.await();
                    return task.call();
                }));
            }
            start.countDown();
            List<T> outcomes = new ArrayList<>();
            for (Future<? extends T> future : futures) {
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
                LEFT JOIN ledger_entries l ON l.cat_id = c.id
                GROUP BY c.id, c.balance
                HAVING c.balance <> COALESCE(SUM(l.amount), 0)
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
