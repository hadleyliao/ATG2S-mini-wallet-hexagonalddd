package com.example.mini_wallet_hexagonalddd.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import com.example.mini_wallet_hexagonalddd.domain.exception.InsufficientBalanceException;
import com.example.mini_wallet_hexagonalddd.domain.port.in.CreateWalletCommand;
import com.example.mini_wallet_hexagonalddd.domain.port.in.CreateWalletUseCase;
import com.example.mini_wallet_hexagonalddd.domain.port.in.DebitWalletCommand;
import com.example.mini_wallet_hexagonalddd.domain.port.in.DebitWalletUseCase;
import com.example.mini_wallet_hexagonalddd.domain.port.in.GetWalletUseCase;

/**
 * 併發控制整合測試：連真實 MSSQL，驗證 {@code @Lock(PESSIMISTIC_WRITE)} 是否<b>真的生效</b>。
 * <p>與 Application 層的假實作測試分工明確（design.md §8）：
 * 假實作只能驗「用例有沒有選用加鎖的讀取方式」，本測試驗「鎖有沒有真的擋住併發」。
 * <p>刻意<b>不</b>在測試上掛 {@code @Transactional}——必須讓兩條執行緒各自開啟真正的交易並提交，
 * 否則鎖根本不會被觸發，測試就會變成假保證。
 */
@SpringBootTest
@DisplayName("併發控制（連真實 MSSQL）")
class WalletConcurrencyIntegrationTest {

    private static final String TWD = "TWD";

    @Autowired
    private CreateWalletUseCase createWalletUseCase;
    @Autowired
    private DebitWalletUseCase debitWalletUseCase;
    @Autowired
    private GetWalletUseCase getWalletUseCase;
    @Autowired
    private WalletJpaRepository walletJpaRepository;

    private String walletId;

    @BeforeEach
    void setUp() {
        walletId = "TEST-" + UUID.randomUUID().toString().substring(0, 8);
    }

    /** 測試夾具清理：移除本次測試自己建立的資料列，與「不提供硬刪除錢包」的業務規則無關。 */
    @AfterEach
    void tearDown() {
        walletJpaRepository.findById(walletId).ifPresent(walletJpaRepository::delete);
    }

    @Test
    @DisplayName("AC-02.8 兩個請求同時扣 600（餘額 1000）：只有一筆成功、餘額剛好 400、不出現負餘額")
    void 併發扣款不得超扣() throws Exception {
        createWalletUseCase.create(new CreateWalletCommand(walletId, TWD, new BigDecimal("1000.00")));

        List<Throwable> outcomes = runConcurrently(2, () -> {
            debitWalletUseCase.debit(new DebitWalletCommand(walletId, new BigDecimal("600.00"), TWD));
            return null;
        });

        long successes = outcomes.stream().filter(java.util.Objects::isNull).count();
        List<Throwable> failures = outcomes.stream().filter(java.util.Objects::nonNull).toList();

        assertThat(successes).as("只能有一筆扣款成功").isEqualTo(1);
        assertThat(failures).hasSize(1);
        assertThat(failures.get(0)).isInstanceOf(InsufficientBalanceException.class);

        BigDecimal finalBalance = getWalletUseCase.get(walletId).balance();
        assertThat(finalBalance).as("最終餘額必須等於依序執行的結果").isEqualByComparingTo("400.00");
        assertThat(finalBalance.signum()).as("餘額不得為負").isNotNegative();
    }

    @Test
    @DisplayName("AC-02.8 兩個請求同時扣 400（餘額 1000）：兩筆都該成功、餘額剛好 200，不得發生遺失更新")
    void 併發扣款不得遺失更新() throws Exception {
        createWalletUseCase.create(new CreateWalletCommand(walletId, TWD, new BigDecimal("1000.00")));

        List<Throwable> outcomes = runConcurrently(2, () -> {
            debitWalletUseCase.debit(new DebitWalletCommand(walletId, new BigDecimal("400.00"), TWD));
            return null;
        });

        assertThat(outcomes).as("兩筆扣款都應成功").containsOnlyNulls();
        assertThat(getWalletUseCase.get(walletId).balance())
                .as("1000 - 400 - 400 = 200；若為 600 代表發生遺失更新")
                .isEqualByComparingTo("200.00");
    }

    @Test
    @DisplayName("AC-01.2 兩個請求同時建立同一個錢包：只會成功一次，另一筆以業務錯誤收場（不得是 500）")
    void 併發建立同一錢包只會成功一次() throws Exception {
        List<Throwable> outcomes = runConcurrently(2, () -> {
            createWalletUseCase.create(new CreateWalletCommand(walletId, TWD, new BigDecimal("1000.00")));
            return null;
        });

        long successes = outcomes.stream().filter(java.util.Objects::isNull).count();
        assertThat(successes).isEqualTo(1);

        Throwable failure = outcomes.stream().filter(java.util.Objects::nonNull).findFirst().orElseThrow();
        assertThat(failure).as("重複建立必須是可轉譯成 400 的例外，不能是未預期的系統錯誤")
                .isInstanceOfAny(
                        com.example.mini_wallet_hexagonalddd.domain.exception.WalletAlreadyExistsException.class,
                        org.springframework.dao.DataIntegrityViolationException.class);

        assertThat(getWalletUseCase.get(walletId).balance()).isEqualByComparingTo("1000.00");
    }

    /**
     * 讓 n 條執行緒在同一瞬間起跑，回傳每條執行緒的結果：{@code null} 代表成功，否則為拋出的例外。
     */
    private List<Throwable> runConcurrently(int threads, Callable<Void> action) throws Exception {
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch startSignal = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        List<Future<Throwable>> futures = new ArrayList<>();

        for (int i = 0; i < threads; i++) {
            futures.add(pool.submit(() -> {
                ready.countDown();
                startSignal.await();
                try {
                    action.call();
                    return null;
                } catch (Throwable thrown) {
                    return thrown;
                }
            }));
        }

        assertThat(ready.await(10, TimeUnit.SECONDS)).as("所有執行緒就緒").isTrue();
        startSignal.countDown();
        pool.shutdown();
        assertThat(pool.awaitTermination(60, TimeUnit.SECONDS)).as("所有執行緒結束").isTrue();

        List<Throwable> outcomes = new ArrayList<>();
        for (Future<Throwable> future : futures) {
            outcomes.add(future.get());
        }
        return outcomes;
    }
}
