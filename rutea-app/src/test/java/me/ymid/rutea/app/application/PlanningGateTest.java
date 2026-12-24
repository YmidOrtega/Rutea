package me.ymid.rutea.app.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

@Timeout(value = 20, unit = TimeUnit.SECONDS)
class PlanningGateTest {

    private final PlanningGate gate = new PlanningGate();
    private final List<String> planned = new CopyOnWriteArrayList<>();

    @Test
    void onlyTheNewestRequestWaitsWhileAPlanIsRunning() throws Exception {
        CountDownLatch started = new CountDownLatch(1);
        CountDownLatch finish = new CountDownLatch(1);
        FutureTask<String> running = start(() -> gate.run(() -> {
            started.countDown();
            finish.await();
            return plan("primera");
        })).task;
        started.await();
        Request<String> second = request("segunda");
        Request<String> third = request("tercera");

        // La segunda se rinde sin esperar a que termine la primera.
        assertThatThrownBy(second.task::get).isInstanceOf(ExecutionException.class)
                .hasCauseInstanceOf(PlanningGate.SupersededException.class);
        assertThat(planned).isEmpty();

        finish.countDown();
        assertThat(running.get()).isEqualTo("primera");
        assertThat(third.task.get()).isEqualTo("tercera");
        assertThat(planned).containsExactly("primera", "tercera");
    }

    @Test
    void aFailedPlanLetsTheNextOneIn() throws Exception {
        assertThatThrownBy(() -> gate.run(() -> {
            throw new IllegalStateException("sin solución");
        })).hasMessage("sin solución");
        assertThat(gate.run(() -> plan("siguiente"))).isEqualTo("siguiente");
    }

    private String plan(String name) {
        planned.add(name);
        return name;
    }

    private record Request<T>(FutureTask<T> task, Thread thread) {
    }

    private static <T> Request<T> start(Callable<T> call) {
        FutureTask<T> task = new FutureTask<>(call);
        return new Request<>(task, Thread.ofPlatform().daemon().start(task));
    }

    /** Vuelve cuando la petición ya está esperando su turno. */
    private Request<String> request(String name) throws InterruptedException {
        Request<String> request = start(() -> gate.run(() -> plan(name)));
        while (request.thread.getState() != Thread.State.WAITING) {
            Thread.sleep(1);
        }
        return request;
    }
}
