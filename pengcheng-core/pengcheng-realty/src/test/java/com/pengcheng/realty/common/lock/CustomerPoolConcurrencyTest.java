package com.pengcheng.realty.common.lock;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * CustomerPoolLock 并发抢领单胜出测试。
 *
 * <p>无 Redis 时 {@link CustomerPoolLock} 自动降级到本地 {@link java.util.concurrent.locks.ReentrantLock}，
 * 仍能在单 JVM 内保证只有一个线程胜出 — 此测试覆盖该路径。
 *
 * <p>断言：5 个线程并发抢同一 customer，只有 1 个 succeed，其余抛 IllegalStateException。
 */
@DisplayName("CustomerPoolLock 并发抢领")
class CustomerPoolConcurrencyTest {

    @Test
    @DisplayName("5 线程并发抢同一客户 — 仅 1 个胜出")
    void onlyOneClaimerWins() throws InterruptedException {
        // 不注入 RedisTemplate -> 走本地锁路径
        CustomerPoolLock lock = new CustomerPoolLock(null);

        Long customerId = 1001L;
        int threadCount = 5;
        AtomicInteger succeeded = new AtomicInteger(0);
        AtomicInteger rejected = new AtomicInteger(0);

        ExecutorService executor = Executors.newFixedThreadPool(threadCount);
        CountDownLatch readyLatch = new CountDownLatch(threadCount);
        CountDownLatch startLatch = new CountDownLatch(1);
        CountDownLatch doneLatch = new CountDownLatch(threadCount);

        for (int i = 0; i < threadCount; i++) {
            executor.submit(() -> {
                try {
                    readyLatch.countDown();
                    startLatch.await();
                    lock.lockClaim(customerId, () -> {
                        // 模拟业务耗时，强制并发
                        try {
                            Thread.sleep(50);
                        } catch (InterruptedException ignored) {
                            Thread.currentThread().interrupt();
                        }
                        succeeded.incrementAndGet();
                    });
                } catch (IllegalStateException busy) {
                    rejected.incrementAndGet();
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                } finally {
                    doneLatch.countDown();
                }
            });
        }

        readyLatch.await();
        startLatch.countDown();
        assertThat(doneLatch.await(5, TimeUnit.SECONDS))
                .as("所有线程应在超时前完成")
                .isTrue();
        executor.shutdown();

        assertThat(succeeded.get()).as("仅 1 个线程胜出").isEqualTo(1);
        assertThat(rejected.get()).as("其余线程被拒绝").isEqualTo(threadCount - 1);
    }

    @Test
    @DisplayName("不同客户互不阻塞")
    void differentCustomersIndependent() throws InterruptedException {
        CustomerPoolLock lock = new CustomerPoolLock(null);
        AtomicInteger okA = new AtomicInteger(0);
        AtomicInteger okB = new AtomicInteger(0);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch done = new CountDownLatch(2);

        executor.submit(() -> {
            try {
                lock.lockClaim(1L, okA::incrementAndGet);
            } finally {
                done.countDown();
            }
        });
        executor.submit(() -> {
            try {
                lock.lockClaim(2L, okB::incrementAndGet);
            } finally {
                done.countDown();
            }
        });

        assertThat(done.await(2, TimeUnit.SECONDS)).isTrue();
        executor.shutdown();
        assertThat(okA.get()).isEqualTo(1);
        assertThat(okB.get()).isEqualTo(1);
    }
}
