package com.cooltrickshome;

import java.util.concurrent.Callable;
import java.util.concurrent.CancellationException;
import java.util.function.Consumer;

/** Cancellation is acknowledged only after the worker and any running tool have cleaned up. */
final class Operation {
	record Progress(String stage, int percent) {}
	private static final ThreadLocal<Operation> current = new ThreadLocal<>();
	private final Consumer<Progress> listener;
	private Thread worker;
	private volatile boolean cancelled;
	private boolean sealed;

	Operation(Consumer<Progress> listener) {
		this.listener = listener;
	}

	<T> T execute(Callable<T> action) throws Exception {
		synchronized (this) {
			worker = Thread.currentThread();
		}
		current.set(this);
		try {
			check();
			T result = action.call();
			commit();
			return result;
		} finally {
			synchronized (this) {
				sealed = true;
				worker = null;
			}
			current.remove();
			if (cancelled) Thread.interrupted();
		}
	}

	synchronized boolean cancel() {
		if (sealed) return false;
		cancelled = true;
		if (worker != null) worker.interrupt();
		return true;
	}

	boolean cancelled() {
		return cancelled;
	}

	static void check() {
		Operation op = current.get();
		if (op != null && op.cancelled) throw new CancellationException();
	}

	static void progress(String stage, int percent) {
		check();
		Operation op = current.get();
		if (op != null) op.listener.accept(new Progress(stage, percent));
		check();
	}

	/** Once publication begins, never report an already committed result as cancelled. */
	static void commit() {
		Operation op = current.get();
		if (op != null) {
			synchronized (op) {
				check();
				op.sealed = true;
			}
		}
	}
}
