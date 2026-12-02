package org.openlca.app.tools;

import java.time.Instant;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

import org.slf4j.LoggerFactory;

/// The recent calls of a server, e.g. the tool calls of the MCP server or the
/// method calls of the IPC server. Calls are added from the server threads,
/// so this class is thread-safe. See [CallTable] for displaying them.
public class CallHistory {

	static final int MAX_CALLS = 200;

	private final ArrayDeque<Call> calls = new ArrayDeque<>();
	private final List<Consumer<Call>> listeners = new CopyOnWriteArrayList<>();

	/// A call of a server.
	///
	/// @param time    the start time of the call
	/// @param name    the name of the called tool or method
	/// @param isError `true` if the call returned an error
	/// @param millis  the duration of the call in milliseconds
	public record Call(Instant time, String name, boolean isError, long millis) {
	}

	/// Adds a call and notifies the listeners in the calling thread.
	public void add(Call call) {
		synchronized (calls) {
			calls.addLast(call);
			if (calls.size() > MAX_CALLS) {
				calls.removeFirst();
			}
		}
		for (var listener : listeners) {
			try {
				listener.accept(call);
			} catch (Exception e) {
				LoggerFactory.getLogger(getClass())
					.error("call listener failed", e);
			}
		}
	}

	/// Returns the recent calls, oldest first.
	public List<Call> calls() {
		synchronized (calls) {
			return new ArrayList<>(calls);
		}
	}

	public void addListener(Consumer<Call> listener) {
		if (listener != null) {
			listeners.add(listener);
		}
	}

	public void removeListener(Consumer<Call> listener) {
		listeners.remove(listener);
	}
}
