package com.kakum.apitests.support;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.function.IntFunction;

/** Releases several calls at the same moment, to provoke race conditions. */
public final class Concurrency {
    private Concurrency() {}

    public static <T> List<T> runTogether(int clients, IntFunction<T> call) throws Exception {
        var pool = Executors.newFixedThreadPool(clients);
        try {
            var go = new CountDownLatch(1);
            List<Future<T>> calls = new ArrayList<>();
            for (int i = 0; i < clients; i++) {
                int client = i;
                calls.add(pool.submit(() -> {
                    go.await();
                    return call.apply(client);
                }));
            }
            go.countDown();
            List<T> results = new ArrayList<>();
            for (var future : calls) {
                results.add(future.get());
            }
            return results;
        } finally {
            pool.shutdown();
        }
    }
}