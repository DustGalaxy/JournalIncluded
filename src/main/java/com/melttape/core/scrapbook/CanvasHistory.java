package com.melttape.core.scrapbook;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Objects;
import java.util.Optional;

/**
 * Bounded undo/redo snapshot history for scrapbook editing sessions.
 */
public final class CanvasHistory<T> {
	public static final int DEFAULT_MAX_HISTORY = 50;

	private final int maxEntries;
	private final Deque<T> undoStack = new ArrayDeque<>();
	private final Deque<T> redoStack = new ArrayDeque<>();
	private T current;

	public CanvasHistory(T initialState) {
		this(initialState, DEFAULT_MAX_HISTORY);
	}

	public CanvasHistory(T initialState, int maxEntries) {
		if (maxEntries <= 0) {
			throw new IllegalArgumentException("maxEntries must be positive");
		}
		this.current = Objects.requireNonNull(initialState, "initialState must not be null");
		this.maxEntries = maxEntries;
	}

	public T current() {
		return this.current;
	}

	public void record(T nextState) {
		Objects.requireNonNull(nextState, "nextState must not be null");
		this.undoStack.push(this.current);
		while (this.undoStack.size() > this.maxEntries) {
			this.undoStack.removeLast();
		}
		this.current = nextState;
		this.redoStack.clear();
	}

	public boolean canUndo() {
		return !this.undoStack.isEmpty();
	}

	public boolean canRedo() {
		return !this.redoStack.isEmpty();
	}

	public Optional<T> undo() {
		if (this.undoStack.isEmpty()) {
			return Optional.empty();
		}
		this.redoStack.push(this.current);
		this.current = this.undoStack.pop();
		return Optional.of(this.current);
	}

	public Optional<T> redo() {
		if (this.redoStack.isEmpty()) {
			return Optional.empty();
		}
		this.undoStack.push(this.current);
		this.current = this.redoStack.pop();
		return Optional.of(this.current);
	}
}
