package io.github.raiven4ever.minnow.session;

import java.util.concurrent.atomic.AtomicInteger;

final class LinkApi {
    private final AtomicInteger request = new AtomicInteger();

    LinkApi(Bindings sdk) {
        var host = sdk.practice.parent;
        sdk.command("links.read", a -> {
            var reply = sdk.deliver;
            int number = request.incrementAndGet();
            TrainingJobs.WORKER.execute(() -> {
                if (number != request.get() && "read".equals(a.object(1).text("action"))) return;
                var library = new LinkedLibrary(sdk.practice.store, host.refresh);
                Object value = change(library, a.object(1));
                host.context.postDelayed(() -> {
                    if (number == request.get()) reply.accept(a.n(2), value);
                }, 0);
            });
        });
        sdk.command("links.open", a -> host.library.imports.linked(a.id(1), a.flag(2)));
    }

    private static Object change(LinkedLibrary library, Args args) {
        try {
            return library.change(args);
        } catch (IllegalArgumentException | IllegalStateException failure) {
            return Args.dict("error", failure.getMessage());
        }
    }
}
